package com.fortitude.sendlater.presentation.ui.recipients

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.ParsedRecipientInput
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.RecipientInputParser
import com.fortitude.sendlater.domain.repository.DeviceContactsRepository
import com.fortitude.sendlater.domain.usecase.ObserveGroupsWithMembers
import com.fortitude.sendlater.domain.usecase.ObservePeopleWithGroups
import com.fortitude.sendlater.domain.usecase.ObserveRecentRecipients
import com.fortitude.sendlater.domain.usecase.PersonDraft
import com.fortitude.sendlater.domain.usecase.RecentRecipient
import com.fortitude.sendlater.domain.usecase.ResolveComposeRecipients
import com.fortitude.sendlater.domain.usecase.ResolvedIndividualRecipient
import com.fortitude.sendlater.domain.usecase.ResolvedSelectedPerson
import com.fortitude.sendlater.domain.usecase.SavePerson
import com.fortitude.sendlater.domain.usecase.SavePersonResult
import com.fortitude.sendlater.domain.usecase.SelectedGroupSummary
import com.fortitude.sendlater.domain.usecase.ValidateMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SelectedChipKind {
    GROUP,
    PERSON,
    DIRECT,
}

enum class AddRecipientTab {
    WHATSAPP,
    TELEGRAM,
    MESSENGER,
}

enum class AddRecipientError {
    INVALID_PHONE,
    INVALID_TELEGRAM,
    INVALID_MESSENGER,
    NAME_REQUIRED_TO_SAVE,
}

data class AddRecipientSheetState(
    val tab: AddRecipientTab = AddRecipientTab.WHATSAPP,
    val useWhatsAppBusiness: Boolean = false,
    val addressInput: String = "",
    val nameInput: String = "",
    val saveToPeople: Boolean = false,
    val saveToPeopleTouched: Boolean = false,
    val error: AddRecipientError? = null,
    val isSaving: Boolean = false,
) {
    val targetPlatform: Platform
        get() = when (tab) {
            AddRecipientTab.WHATSAPP -> if (useWhatsAppBusiness) Platform.WHATSAPP_BUSINESS else Platform.WHATSAPP
            AddRecipientTab.TELEGRAM -> Platform.TELEGRAM
            AddRecipientTab.MESSENGER -> Platform.MESSENGER
        }

    val parsedPreview: ParsedRecipientInput?
        get() = RecipientInputParser.parseUrl(addressInput)?.takeIf { url ->
            when (tab) {
                AddRecipientTab.WHATSAPP -> url.inferredPlatform == Platform.WHATSAPP
                AddRecipientTab.TELEGRAM -> url.inferredPlatform == Platform.TELEGRAM
                AddRecipientTab.MESSENGER -> url.inferredPlatform == Platform.MESSENGER
            }
        }?.copy(inferredPlatform = targetPlatform)
}

data class SelectedChipItem(
    val key: String,
    val label: String,
    val kind: SelectedChipKind,
    val groupId: Long? = null,
    val personId: Long? = null,
    val recipient: Recipient? = null,
    val groupIcon: GroupIcon? = null,
    val platforms: List<Platform> = emptyList(),
    val isCompatible: Boolean = true,
)

data class ManualAddCandidate(
    val recipient: Recipient,
    val isPhoneNumber: Boolean,
    val alreadySelected: Boolean,
    val isProminent: Boolean,
    val inferredPlatform: Platform? = null,
    val fromLink: Boolean = false,
)

sealed interface DuplicatePlatformTarget {
    data class Group(val groupId: Long) : DuplicatePlatformTarget
    data class SavedPerson(val personId: Long) : DuplicatePlatformTarget
    data class Direct(val recipient: Recipient) : DuplicatePlatformTarget
}

data class DuplicatePlatformPrompt(
    val target: DuplicatePlatformTarget,
    val displayName: String,
    val existingPlatforms: List<Platform>,
    val newPlatform: Platform,
)

data class PlatformPageContent(
    val page: SocialPlatformPage = SocialPlatformPage.WHATSAPP,
    val recents: List<RecentRecipient> = emptyList(),
    val groups: List<GroupWithMembers> = emptyList(),
    val savedPeople: List<Person> = emptyList(),
    val contacts: List<DeviceContactCandidate> = emptyList(),
    val allTabContacts: List<DeviceContactCandidate> = emptyList(),
    val selectedRecentKeys: Set<String> = emptySet(),
    val selectedGroupIdsOnPage: Set<Long> = emptySet(),
    val otherPlatformsByGroupId: Map<Long, List<Platform>> = emptyMap(),
    val selectedPersonIdsOnPage: Set<Long> = emptySet(),
    val selectedPlatformByPersonIdOnPage: Map<Long, Platform> = emptyMap(),
    val otherPlatformsByPersonId: Map<Long, List<Platform>> = emptyMap(),
    val selectedContactKeysOnPage: Set<String> = emptySet(),
    val selectedPlatformByContactKeyOnPage: Map<String, Platform> = emptyMap(),
    val otherPlatformsByContactKey: Map<String, List<Platform>> = emptyMap(),
    val totalMatchCount: Int = 0,
)

data class SelectRecipientsUiState(
    val mode: RecipientSelectionMode = RecipientSelectionMode.CREATE,
    val initialPage: SocialPlatformPage = SocialPlatformPage.WHATSAPP,
    val activePage: SocialPlatformPage = SocialPlatformPage.WHATSAPP,
    val activeFilter: RecipientFilterTab = RecipientFilterTab.ALL,
    val query: String = "",
    val hasContactsPermission: Boolean = false,
    val isLoadingContacts: Boolean = false,
    val installedPlatforms: Set<Platform> = emptySet(),
    val recentRecipients: List<RecentRecipient> = emptyList(),
    val groups: List<GroupWithMembers> = emptyList(),
    val savedPeople: List<Person> = emptyList(),
    val deviceContacts: List<DeviceContactCandidate> = emptyList(),
    val pageContents: Map<SocialPlatformPage, PlatformPageContent> = emptyMap(),
    val selectedCountByPage: Map<SocialPlatformPage, Int> = emptyMap(),
    val selectedGroupIds: List<Long> = emptyList(),
    val selectedPersonIds: List<Long> = emptyList(),
    val selectedDirectRecipients: List<Recipient> = emptyList(),
    val individualPlatforms: Map<String, Set<Platform>> = emptyMap(),
    val personPlatforms: Map<Long, Set<Platform>> = emptyMap(),
    val groupPlatforms: Map<Long, Set<Platform>> = emptyMap(),
    val excludedMembersByGroup: Map<Long, Set<Long>> = emptyMap(),
    val selectedGroupSummaries: List<SelectedGroupSummary> = emptyList(),
    val resolvedIndividuals: List<ResolvedIndividualRecipient> = emptyList(),
    val resolvedPeople: List<ResolvedSelectedPerson> = emptyList(),
    val selectedChips: List<SelectedChipItem> = emptyList(),
    val totalSelectedCount: Int = 0,
    val manualAddCandidate: ManualAddCandidate? = null,
    val inspectingGroupId: Long? = null,
    val duplicatePlatformPrompt: DuplicatePlatformPrompt? = null,
    val addSheet: AddRecipientSheetState? = null,
)

@HiltViewModel
class SelectRecipientsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    observeGroupsWithMembers: ObserveGroupsWithMembers,
    observePeopleWithGroups: ObservePeopleWithGroups,
    observeRecentRecipients: ObserveRecentRecipients,
    private val deviceContactsRepository: DeviceContactsRepository,
    private val resolveComposeRecipients: ResolveComposeRecipients,
    private val validateMessage: ValidateMessage,
    private val savePerson: SavePerson,
    private val capabilities: SystemCapabilities,
    private val handoff: RecipientSelectionHandoff,
) : ViewModel() {

    private val mode: RecipientSelectionMode = runCatching {
        RecipientSelectionMode.valueOf(savedStateHandle.get<String>("mode").orEmpty())
    }.getOrDefault(RecipientSelectionMode.CREATE)

    private val _uiState = MutableStateFlow(initialState())
    val uiState: StateFlow<SelectRecipientsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            observeGroupsWithMembers().collect { groups ->
                val validIds = groups.mapTo(hashSetOf()) { it.group.id }
                _uiState.update { state ->
                    val prunedGroupIds = state.selectedGroupIds.filter { it in validIds }
                    recomputeDerived(
                        state.copy(
                            groups = groups,
                            selectedGroupIds = prunedGroupIds,
                            groupPlatforms = state.groupPlatforms.filterKeys { it in validIds },
                            excludedMembersByGroup = state.excludedMembersByGroup.filterKeys { it in validIds },
                        ),
                    )
                }
            }
        }
        viewModelScope.launch {
            observePeopleWithGroups().collect { peopleWithGroups ->
                val people = peopleWithGroups.map { it.person }
                val validPersonIds = people.mapTo(hashSetOf()) { it.id }
                _uiState.update { state ->
                    val (upgradedPersonIds, remainingDirect, upgradedPersonPlatforms) = upgradeMatchingDirectRecipients(
                        selectedPersonIds = state.selectedPersonIds.filter { it in validPersonIds },
                        directRecipients = state.selectedDirectRecipients,
                        individualPlatforms = state.individualPlatforms,
                        personPlatforms = state.personPlatforms,
                        savedPeople = people,
                    )
                    recomputeDerived(
                        state.copy(
                            savedPeople = people,
                            selectedPersonIds = upgradedPersonIds,
                            selectedDirectRecipients = remainingDirect,
                            personPlatforms = upgradedPersonPlatforms,
                        ),
                    )
                }
            }
        }
        viewModelScope.launch {
            observeRecentRecipients().collect { recents ->
                _uiState.update { state ->
                    recomputeDerived(state.copy(recentRecipients = recents))
                }
            }
        }
        if (capabilities.hasContactsPermission()) {
            loadDeviceContacts()
        }
    }

    private fun initialState(): SelectRecipientsUiState {
        val installed = capabilities.installedPlatforms()
        val seeded = if (mode == RecipientSelectionMode.EDIT) {
            handoff.consumeInitialForEdit() ?: RecipientSelection()
        } else {
            RecipientSelection()
        }
        val startPage = computeInitialPage(mode, seeded, installed)
        val base = SelectRecipientsUiState(
            mode = mode,
            initialPage = startPage,
            activePage = startPage,
            hasContactsPermission = capabilities.hasContactsPermission(),
            installedPlatforms = installed,
            selectedGroupIds = seeded.selectedGroupIds.distinct(),
            selectedPersonIds = seeded.selectedPersonIds.distinct(),
            selectedDirectRecipients = deduplicateRecipients(seeded.directRecipients),
            individualPlatforms = seeded.individualPlatforms,
            personPlatforms = seeded.personPlatforms,
            groupPlatforms = seeded.groupPlatforms,
            excludedMembersByGroup = seeded.excludedMembersByGroup,
        )
        return recomputeDerived(base)
    }

    private fun computeInitialPage(
        mode: RecipientSelectionMode,
        seeded: RecipientSelection,
        installed: Set<Platform>,
    ): SocialPlatformPage {
        if (mode == RecipientSelectionMode.EDIT) {
            val firstGroupPlatform = seeded.selectedGroupIds.firstNotNullOfOrNull { id ->
                seeded.groupPlatforms[id]?.minByOrNull { it.ordinal }
            }
            if (firstGroupPlatform != null) return SocialPlatformPage.fromPlatform(firstGroupPlatform)

            val firstPersonPlatform = seeded.selectedPersonIds.firstNotNullOfOrNull { id ->
                seeded.personPlatforms[id]?.minByOrNull { it.ordinal }
            }
            if (firstPersonPlatform != null) return SocialPlatformPage.fromPlatform(firstPersonPlatform)

            val firstDirectPlatform = seeded.directRecipients.firstNotNullOfOrNull { recipient ->
                val key = resolveComposeRecipients.recipientDedupKey(recipient)
                seeded.individualPlatforms[key]?.minByOrNull { it.ordinal }
                    ?: resolveComposeRecipients.supportedPlatformsFor(recipient).firstOrNull()
            }
            if (firstDirectPlatform != null) return SocialPlatformPage.fromPlatform(firstDirectPlatform)
        }
        return SocialPlatformPage.entries.firstOrNull { page ->
            Platform.entries.any { it in installed && page.matches(it) }
        } ?: SocialPlatformPage.WHATSAPP
    }

    fun selectPlatformPage(page: SocialPlatformPage) {
        _uiState.update { state ->
            if (state.activePage == page) state else recomputeDerived(state.copy(activePage = page))
        }
    }

    fun selectFilter(tab: RecipientFilterTab) {
        _uiState.update { state ->
            if (state.activeFilter == tab) state else recomputeDerived(state.copy(activeFilter = tab))
        }
    }

    fun updateQuery(query: String) {
        _uiState.update { state ->
            recomputeDerived(state.copy(query = query))
        }
    }

    fun toggleGroup(groupId: Long, page: SocialPlatformPage = _uiState.value.activePage) {
        _uiState.update { state ->
            val group = state.groups.firstOrNull { it.group.id == groupId } ?: return@update state
            val targetPlatform = page.defaultPlatformFor(state.installedPlatforms)
            if (groupId !in state.selectedGroupIds) {
                return@update recomputeDerived(
                    state.copy(
                        selectedGroupIds = state.selectedGroupIds + groupId,
                        groupPlatforms = state.groupPlatforms + (groupId to setOf(targetPlatform)),
                    ),
                )
            }

            val currentPlatforms = effectiveGroupPlatforms(state, groupId)
            val hasOnPage = currentPlatforms.any(page::matches)
            if (hasOnPage) {
                val remaining = currentPlatforms.filterNotTo(linkedSetOf(), page::matches)
                val memberIds = group.members.mapTo(hashSetOf()) { it.id }
                val standaloneIds = state.selectedPersonIds.toHashSet()
                val cleanedPersonPlatforms = state.personPlatforms.mapValues { (id, platforms) ->
                    if (id in memberIds && id !in standaloneIds) {
                        platforms.filterNotTo(linkedSetOf(), page::matches)
                    } else {
                        platforms
                    }
                }.filterValues { it.isNotEmpty() }

                if (remaining.isEmpty()) {
                    recomputeDerived(
                        state.copy(
                            selectedGroupIds = state.selectedGroupIds - groupId,
                            groupPlatforms = state.groupPlatforms - groupId,
                            personPlatforms = cleanedPersonPlatforms,
                            excludedMembersByGroup = state.excludedMembersByGroup - groupId,
                            inspectingGroupId = if (state.inspectingGroupId == groupId) null else state.inspectingGroupId,
                        ),
                    )
                } else {
                    recomputeDerived(
                        state.copy(
                            groupPlatforms = state.groupPlatforms + (groupId to remaining),
                            personPlatforms = cleanedPersonPlatforms,
                        ),
                    )
                }
            } else {
                state.copy(
                    duplicatePlatformPrompt = DuplicatePlatformPrompt(
                        target = DuplicatePlatformTarget.Group(groupId),
                        displayName = group.group.name,
                        existingPlatforms = Platform.entries.filter { it in currentPlatforms },
                        newPlatform = targetPlatform,
                    ),
                )
            }
        }
    }

    fun removeGroup(groupId: Long) {
        _uiState.update { state ->
            recomputeDerived(
                state.copy(
                    selectedGroupIds = state.selectedGroupIds.filterNot { it == groupId },
                    groupPlatforms = state.groupPlatforms - groupId,
                    excludedMembersByGroup = state.excludedMembersByGroup - groupId,
                    inspectingGroupId = if (state.inspectingGroupId == groupId) null else state.inspectingGroupId,
                ),
            )
        }
    }

    fun inspectGroup(groupId: Long) {
        _uiState.update { it.copy(inspectingGroupId = groupId) }
    }

    fun dismissGroupInspector() {
        _uiState.update { it.copy(inspectingGroupId = null) }
    }

    fun toggleGroupMemberExcluded(groupId: Long, personId: Long) {
        _uiState.update { state ->
            val currentExcluded = state.excludedMembersByGroup[groupId].orEmpty()
            val updatedExcluded = if (personId in currentExcluded) {
                currentExcluded - personId
            } else {
                currentExcluded + personId
            }
            val updatedMap = if (updatedExcluded.isEmpty()) {
                state.excludedMembersByGroup - groupId
            } else {
                state.excludedMembersByGroup + (groupId to updatedExcluded)
            }
            recomputeDerived(state.copy(excludedMembersByGroup = updatedMap))
        }
    }

    fun toggleSavedPerson(personId: Long, page: SocialPlatformPage = _uiState.value.activePage) {
        _uiState.update { state ->
            val person = state.savedPeople.firstOrNull { it.id == personId } ?: return@update state
            val targetPlatform = page.defaultPlatformFor(state.installedPlatforms)
            recomputeDerived(handleToggleSavedPerson(state, person, targetPlatform, page))
        }
    }

    fun toggleDeviceContact(
        contact: DeviceContactCandidate,
        page: SocialPlatformPage = _uiState.value.activePage,
    ) {
        val recipient = Recipient(address = contact.phoneNumber, displayName = contact.displayName)
        _uiState.update { state ->
            val preferred = page.defaultPlatformFor(state.installedPlatforms, contact.availablePlatforms)
            recomputeDerived(
                toggleRecipientOrSavedPerson(
                    state = state,
                    recipient = recipient,
                    preferredPlatform = preferred,
                    page = page,
                ),
            )
        }
    }

    fun toggleRecent(
        recent: RecentRecipient,
        page: SocialPlatformPage = SocialPlatformPage.fromPlatform(recent.lastPlatform),
    ) {
        _uiState.update { state ->
            val preferred = if (page.matches(recent.lastPlatform)) {
                recent.lastPlatform
            } else {
                page.defaultPlatformFor(state.installedPlatforms)
            }
            recomputeDerived(
                toggleRecipientOrSavedPerson(
                    state = state,
                    recipient = recent.recipient,
                    preferredPlatform = preferred,
                    page = page,
                ),
            )
        }
    }

    fun confirmDuplicateSendOnBoth() {
        _uiState.update { state ->
            val prompt = state.duplicatePlatformPrompt ?: return@update state
            val next = when (val target = prompt.target) {
                is DuplicatePlatformTarget.Group -> {
                    val group = state.groups.firstOrNull { it.group.id == target.groupId }
                    val current = effectiveGroupPlatforms(state, target.groupId)
                    val updatedGroupPlatforms = state.groupPlatforms + (target.groupId to (current + prompt.newPlatform))
                    val standaloneIds = state.selectedPersonIds.toHashSet()
                    val updatedPersonPlatforms = if (group == null) {
                        state.personPlatforms
                    } else {
                        state.personPlatforms.toMutableMap().apply {
                            group.members.forEach { member ->
                                if (member.id !in standaloneIds) {
                                    val override = get(member.id)
                                    if (!override.isNullOrEmpty() && member.supports(prompt.newPlatform)) {
                                        put(member.id, override + prompt.newPlatform)
                                    }
                                }
                            }
                        }
                    }
                    state.copy(
                        selectedGroupIds = if (target.groupId in state.selectedGroupIds) state.selectedGroupIds else state.selectedGroupIds + target.groupId,
                        groupPlatforms = updatedGroupPlatforms,
                        personPlatforms = updatedPersonPlatforms,
                        duplicatePlatformPrompt = null,
                    )
                }
                is DuplicatePlatformTarget.SavedPerson -> {
                    val current = effectivePersonPlatforms(state, target.personId)
                    state.copy(
                        selectedPersonIds = if (target.personId in state.selectedPersonIds) state.selectedPersonIds else state.selectedPersonIds + target.personId,
                        personPlatforms = state.personPlatforms + (target.personId to (current + prompt.newPlatform)),
                        duplicatePlatformPrompt = null,
                    )
                }
                is DuplicatePlatformTarget.Direct -> {
                    val key = resolveComposeRecipients.recipientDedupKey(target.recipient)
                    val current = effectiveIndividualPlatforms(state, key)
                    val exists = state.selectedDirectRecipients.any { resolveComposeRecipients.recipientDedupKey(it) == key }
                    state.copy(
                        selectedDirectRecipients = if (exists) state.selectedDirectRecipients else state.selectedDirectRecipients + target.recipient,
                        individualPlatforms = state.individualPlatforms + (key to (current + prompt.newPlatform)),
                        duplicatePlatformPrompt = null,
                    )
                }
            }
            recomputeDerived(next)
        }
    }

    fun confirmDuplicateSwitchPlatform() {
        _uiState.update { state ->
            val prompt = state.duplicatePlatformPrompt ?: return@update state
            val next = when (val target = prompt.target) {
                is DuplicatePlatformTarget.Group -> {
                    val group = state.groups.firstOrNull { it.group.id == target.groupId }
                    val standaloneIds = state.selectedPersonIds.toHashSet()
                    val memberIds = group?.members?.mapTo(hashSetOf()) { it.id }.orEmpty()
                    val cleanedPersonPlatforms = state.personPlatforms.filterKeys { id ->
                        id !in memberIds || id in standaloneIds
                    }
                    state.copy(
                        selectedGroupIds = if (target.groupId in state.selectedGroupIds) state.selectedGroupIds else state.selectedGroupIds + target.groupId,
                        groupPlatforms = state.groupPlatforms + (target.groupId to setOf(prompt.newPlatform)),
                        personPlatforms = cleanedPersonPlatforms,
                        duplicatePlatformPrompt = null,
                    )
                }
                is DuplicatePlatformTarget.SavedPerson -> {
                    state.copy(
                        selectedPersonIds = if (target.personId in state.selectedPersonIds) state.selectedPersonIds else state.selectedPersonIds + target.personId,
                        personPlatforms = state.personPlatforms + (target.personId to setOf(prompt.newPlatform)),
                        duplicatePlatformPrompt = null,
                    )
                }
                is DuplicatePlatformTarget.Direct -> {
                    val key = resolveComposeRecipients.recipientDedupKey(target.recipient)
                    val exists = state.selectedDirectRecipients.any { resolveComposeRecipients.recipientDedupKey(it) == key }
                    state.copy(
                        selectedDirectRecipients = if (exists) state.selectedDirectRecipients else state.selectedDirectRecipients + target.recipient,
                        individualPlatforms = state.individualPlatforms + (key to setOf(prompt.newPlatform)),
                        duplicatePlatformPrompt = null,
                    )
                }
            }
            recomputeDerived(next)
        }
    }

    fun dismissDuplicatePrompt() {
        _uiState.update { it.copy(duplicatePlatformPrompt = null) }
    }

    fun setRecipientPlatform(recipient: Recipient, platform: Platform) {
        val key = resolveComposeRecipients.recipientDedupKey(recipient)
        _uiState.update { state ->
            recomputeDerived(
                state.copy(individualPlatforms = state.individualPlatforms + (key to setOf(platform))),
            )
        }
    }

    fun toggleRecipientPlatform(recipient: Recipient, platform: Platform) {
        val key = resolveComposeRecipients.recipientDedupKey(recipient)
        _uiState.update { state ->
            val current = effectiveIndividualPlatforms(state, key)
            val updated = if (platform in current) {
                if (current.size > 1) current - platform else current
            } else {
                current + platform
            }
            if (updated == current) state else recomputeDerived(
                state.copy(individualPlatforms = state.individualPlatforms + (key to updated)),
            )
        }
    }

    fun setPersonPlatform(personId: Long, platform: Platform) {
        _uiState.update { state ->
            recomputeDerived(
                state.copy(personPlatforms = state.personPlatforms + (personId to setOf(platform))),
            )
        }
    }

    fun togglePersonPlatform(personId: Long, platform: Platform) {
        _uiState.update { state ->
            val current = effectivePersonPlatforms(state, personId)
            val updated = if (platform in current) {
                if (current.size > 1) current - platform else current
            } else {
                current + platform
            }
            if (updated == current) state else recomputeDerived(
                state.copy(personPlatforms = state.personPlatforms + (personId to updated)),
            )
        }
    }

    fun addManualFromQuery() {
        val state = _uiState.value
        val candidate = state.manualAddCandidate ?: return
        if (!candidate.isProminent) {
            openAddRecipientSheet(prefill = state.query.trim(), defaultPage = state.activePage)
            return
        }
        val targetPlatform = candidate.inferredPlatform ?: defaultQueryPlatform(state.activePage, state.installedPlatforms)
        _uiState.update { current ->
            val nextState = if (candidate.alreadySelected) {
                current.copy(query = "")
            } else {
                val added = addRecipientOrPrompt(
                    state = current,
                    recipient = candidate.recipient,
                    preferredPlatform = targetPlatform,
                )
                if (added.duplicatePlatformPrompt != null) added else added.copy(query = "")
            }
            recomputeDerived(nextState)
        }
    }

    fun addPickedSingleContact(recipient: Recipient) {
        val trimmed = recipient.copy(address = recipient.address.trim())
        if (trimmed.address.isEmpty()) return
        _uiState.update { state ->
            val targetPlatform = if (state.activePage == SocialPlatformPage.MESSENGER) {
                SocialPlatformPage.WHATSAPP.defaultPlatformFor(state.installedPlatforms)
            } else {
                state.activePage.defaultPlatformFor(state.installedPlatforms)
            }
            recomputeDerived(
                addRecipientOrPrompt(
                    state = state,
                    recipient = trimmed,
                    preferredPlatform = targetPlatform,
                ),
            )
        }
    }

    fun openAddRecipientSheet(
        prefill: String = "",
        defaultPage: SocialPlatformPage = _uiState.value.activePage,
    ) {
        val trimmed = prefill.trim()
        val urlParsed = RecipientInputParser.parseUrl(trimmed)
        val initialTab: AddRecipientTab
        val defaultSave: Boolean
        when {
            urlParsed != null -> {
                initialTab = urlParsed.inferredPlatform.toAddTab()
                defaultSave = initialTab == AddRecipientTab.MESSENGER ||
                    (initialTab == AddRecipientTab.TELEGRAM && !urlParsed.isPhoneNumber)
            }
            trimmed.startsWith("@") -> {
                initialTab = AddRecipientTab.TELEGRAM
                defaultSave = true
            }
            trimmed.isNotEmpty() && Recipient(address = trimmed).isPhoneNumber -> {
                initialTab = if (defaultPage == SocialPlatformPage.TELEGRAM) {
                    AddRecipientTab.TELEGRAM
                } else {
                    AddRecipientTab.WHATSAPP
                }
                defaultSave = false
            }
            trimmed.isNotEmpty() -> {
                initialTab = defaultPage.toAddTab()
                defaultSave = defaultSaveToPeopleFor(initialTab, trimmed)
            }
            else -> {
                initialTab = defaultPage.toAddTab()
                defaultSave = defaultSaveToPeopleFor(initialTab, "")
            }
        }
        _uiState.update { state ->
            state.copy(
                addSheet = AddRecipientSheetState(
                    tab = initialTab,
                    useWhatsAppBusiness = false,
                    addressInput = trimmed,
                    saveToPeople = defaultSave,
                    saveToPeopleTouched = false,
                ),
            )
        }
    }

    fun dismissAddRecipientSheet() {
        _uiState.update { it.copy(addSheet = null) }
    }

    fun selectAddRecipientTab(tab: AddRecipientTab) {
        _uiState.update { state ->
            val sheet = state.addSheet ?: return@update state
            val nextSave = if (sheet.saveToPeopleTouched) {
                sheet.saveToPeople
            } else {
                defaultSaveToPeopleFor(tab, sheet.addressInput)
            }
            state.copy(
                addSheet = sheet.copy(
                    tab = tab,
                    saveToPeople = nextSave,
                    error = null,
                ),
            )
        }
    }

    fun setAddRecipientWhatsAppBusiness(enabled: Boolean) {
        _uiState.update { state ->
            val sheet = state.addSheet ?: return@update state
            state.copy(addSheet = sheet.copy(useWhatsAppBusiness = enabled))
        }
    }

    fun updateAddRecipientAddress(value: String) {
        _uiState.update { state ->
            val sheet = state.addSheet ?: return@update state
            val urlParsed = RecipientInputParser.parseUrl(value)
            val nextTab = urlParsed?.inferredPlatform?.toAddTab() ?: sheet.tab
            val nextSave = if (sheet.saveToPeopleTouched) {
                sheet.saveToPeople
            } else {
                defaultSaveToPeopleFor(nextTab, value)
            }
            state.copy(
                addSheet = sheet.copy(
                    tab = nextTab,
                    addressInput = value,
                    saveToPeople = nextSave,
                    error = null,
                ),
            )
        }
    }

    fun updateAddRecipientName(value: String) {
        _uiState.update { state ->
            val sheet = state.addSheet ?: return@update state
            val clearedError = if (sheet.error == AddRecipientError.NAME_REQUIRED_TO_SAVE) null else sheet.error
            state.copy(addSheet = sheet.copy(nameInput = value, error = clearedError))
        }
    }

    fun setAddRecipientSaveToPeople(save: Boolean) {
        _uiState.update { state ->
            val sheet = state.addSheet ?: return@update state
            val clearedError = if (!save && sheet.error == AddRecipientError.NAME_REQUIRED_TO_SAVE) null else sheet.error
            state.copy(
                addSheet = sheet.copy(
                    saveToPeople = save,
                    saveToPeopleTouched = true,
                    error = clearedError,
                ),
            )
        }
    }

    fun submitAddRecipient() {
        val sheet = _uiState.value.addSheet ?: return
        if (sheet.isSaving) return
        val targetPlatform = sheet.targetPlatform
        val parsed = RecipientInputParser.parseForPlatform(sheet.addressInput, targetPlatform)
        if (parsed == null) {
            val err = when (sheet.tab) {
                AddRecipientTab.WHATSAPP -> AddRecipientError.INVALID_PHONE
                AddRecipientTab.TELEGRAM -> AddRecipientError.INVALID_TELEGRAM
                AddRecipientTab.MESSENGER -> AddRecipientError.INVALID_MESSENGER
            }
            _uiState.update { it.copy(addSheet = sheet.copy(error = err)) }
            return
        }

        val cleanName = sheet.nameInput.trim()
        if (sheet.saveToPeople) {
            if (cleanName.isEmpty()) {
                _uiState.update { it.copy(addSheet = sheet.copy(error = AddRecipientError.NAME_REQUIRED_TO_SAVE)) }
                return
            }
            _uiState.update { it.copy(addSheet = sheet.copy(isSaving = true, error = null)) }
            val draft = PersonDraft(
                displayName = cleanName,
                phoneNumber = if (parsed.isPhoneNumber) parsed.address else null,
                telegramHandle = if (targetPlatform == Platform.TELEGRAM && !parsed.isPhoneNumber) parsed.address else null,
                messengerHandle = if (targetPlatform == Platform.MESSENGER) parsed.address else null,
            )
            viewModelScope.launch {
                when (val result = savePerson(draft)) {
                    is SavePersonResult.Success -> {
                        _uiState.update { state ->
                            val updatedPersonIds = if (result.id in state.selectedPersonIds) {
                                state.selectedPersonIds
                            } else {
                                state.selectedPersonIds + result.id
                            }
                            val existing = state.personPlatforms[result.id].orEmpty()
                            recomputeDerived(
                                state.copy(
                                    selectedPersonIds = updatedPersonIds,
                                    personPlatforms = state.personPlatforms + (result.id to (existing + targetPlatform)),
                                    query = "",
                                    addSheet = null,
                                ),
                            )
                        }
                    }
                    is SavePersonResult.Invalid -> {
                        val err = when (sheet.tab) {
                            AddRecipientTab.WHATSAPP -> AddRecipientError.INVALID_PHONE
                            AddRecipientTab.TELEGRAM -> AddRecipientError.INVALID_TELEGRAM
                            AddRecipientTab.MESSENGER -> AddRecipientError.INVALID_MESSENGER
                        }
                        _uiState.update { state ->
                            state.copy(addSheet = state.addSheet?.copy(isSaving = false, error = err))
                        }
                    }
                }
            }
        } else {
            val recipient = Recipient(
                address = parsed.address,
                displayName = cleanName.ifEmpty { null },
            )
            _uiState.update { state ->
                val updated = addRecipientOrPrompt(
                    state = state,
                    recipient = recipient,
                    preferredPlatform = targetPlatform,
                )
                recomputeDerived(
                    updated.copy(
                        query = if (updated.duplicatePlatformPrompt == null) "" else state.query,
                        addSheet = null,
                    ),
                )
            }
        }
    }

    fun removeChip(chip: SelectedChipItem) {
        _uiState.update { state ->
            val next = when (chip.kind) {
                SelectedChipKind.GROUP -> state.copy(
                    selectedGroupIds = state.selectedGroupIds.filterNot { it == chip.groupId },
                    groupPlatforms = state.groupPlatforms - listOfNotNull(chip.groupId).toSet(),
                    excludedMembersByGroup = state.excludedMembersByGroup - listOfNotNull(chip.groupId).toSet(),
                    inspectingGroupId = if (state.inspectingGroupId == chip.groupId) null else state.inspectingGroupId,
                )
                SelectedChipKind.PERSON -> state.copy(
                    selectedPersonIds = state.selectedPersonIds.filterNot { it == chip.personId },
                    personPlatforms = state.personPlatforms - listOfNotNull(chip.personId).toSet(),
                )
                SelectedChipKind.DIRECT -> {
                    val targetKey = chip.recipient?.let(resolveComposeRecipients::recipientDedupKey)
                    state.copy(
                        selectedDirectRecipients = state.selectedDirectRecipients.filterNot {
                            resolveComposeRecipients.recipientDedupKey(it) == targetKey
                        },
                        individualPlatforms = if (targetKey != null) {
                            state.individualPlatforms - targetKey
                        } else {
                            state.individualPlatforms
                        },
                    )
                }
            }
            recomputeDerived(next)
        }
    }

    fun onContactsPermissionResult() {
        val granted = capabilities.hasContactsPermission()
        _uiState.update { state ->
            recomputeDerived(state.copy(hasContactsPermission = granted))
        }
        if (granted) {
            loadDeviceContacts()
        }
    }

    fun stageForComposeAndGetSelection(): RecipientSelection {
        val selection = currentSelection()
        handoff.putInitialForCompose(selection)
        return selection
    }

    fun currentSelection(): RecipientSelection {
        val state = _uiState.value
        return RecipientSelection(
            directRecipients = state.selectedDirectRecipients,
            selectedPersonIds = state.selectedPersonIds,
            selectedGroupIds = state.selectedGroupIds,
            individualPlatforms = state.individualPlatforms,
            personPlatforms = state.personPlatforms,
            groupPlatforms = state.groupPlatforms,
            excludedMembersByGroup = state.excludedMembersByGroup,
        )
    }

    private fun handleToggleSavedPerson(
        state: SelectRecipientsUiState,
        person: Person,
        targetPlatform: Platform,
        page: SocialPlatformPage,
    ): SelectRecipientsUiState {
        if (person.id !in state.selectedPersonIds) {
            return state.copy(
                selectedPersonIds = state.selectedPersonIds + person.id,
                personPlatforms = state.personPlatforms + (person.id to setOf(targetPlatform)),
            )
        }
        val currentPlatforms = effectivePersonPlatforms(state, person.id)
        val hasOnPage = currentPlatforms.any(page::matches)
        return if (hasOnPage) {
            val remaining = currentPlatforms.filterNotTo(linkedSetOf(), page::matches)
            if (remaining.isEmpty()) {
                state.copy(
                    selectedPersonIds = state.selectedPersonIds - person.id,
                    personPlatforms = state.personPlatforms - person.id,
                )
            } else {
                state.copy(
                    personPlatforms = state.personPlatforms + (person.id to remaining),
                )
            }
        } else {
            state.copy(
                duplicatePlatformPrompt = DuplicatePlatformPrompt(
                    target = DuplicatePlatformTarget.SavedPerson(person.id),
                    displayName = person.displayName,
                    existingPlatforms = Platform.entries.filter { it in currentPlatforms },
                    newPlatform = targetPlatform,
                ),
            )
        }
    }

    private fun toggleRecipientOrSavedPerson(
        state: SelectRecipientsUiState,
        recipient: Recipient,
        preferredPlatform: Platform,
        page: SocialPlatformPage,
    ): SelectRecipientsUiState {
        val matchingPerson = findMatchingSavedPerson(recipient, state.savedPeople)
        if (matchingPerson != null && matchingPerson.supports(preferredPlatform)) {
            return handleToggleSavedPerson(state, matchingPerson, preferredPlatform, page)
        }
        val trimmed = recipient.copy(address = recipient.address.trim())
        val key = resolveComposeRecipients.recipientDedupKey(trimmed)
        val existingRecipient = state.selectedDirectRecipients.firstOrNull {
            resolveComposeRecipients.recipientDedupKey(it) == key
        }
        if (existingRecipient == null) {
            return state.copy(
                selectedDirectRecipients = state.selectedDirectRecipients + trimmed,
                individualPlatforms = state.individualPlatforms + (key to setOf(preferredPlatform)),
            )
        }
        val currentPlatforms = effectiveIndividualPlatforms(state, key)
        val hasOnPage = currentPlatforms.any(page::matches)
        return if (hasOnPage) {
            val remaining = currentPlatforms.filterNotTo(linkedSetOf(), page::matches)
            if (remaining.isEmpty()) {
                state.copy(
                    selectedDirectRecipients = state.selectedDirectRecipients.filterNot {
                        resolveComposeRecipients.recipientDedupKey(it) == key
                    },
                    individualPlatforms = state.individualPlatforms - key,
                )
            } else {
                state.copy(
                    individualPlatforms = state.individualPlatforms + (key to remaining),
                )
            }
        } else {
            state.copy(
                duplicatePlatformPrompt = DuplicatePlatformPrompt(
                    target = DuplicatePlatformTarget.Direct(existingRecipient),
                    displayName = existingRecipient.label,
                    existingPlatforms = Platform.entries.filter { it in currentPlatforms },
                    newPlatform = preferredPlatform,
                ),
            )
        }
    }

    private fun addRecipientOrPrompt(
        state: SelectRecipientsUiState,
        recipient: Recipient,
        preferredPlatform: Platform,
    ): SelectRecipientsUiState {
        val targetPage = SocialPlatformPage.fromPlatform(preferredPlatform)
        val matchingPerson = findMatchingSavedPerson(recipient, state.savedPeople)
        if (matchingPerson != null && matchingPerson.supports(preferredPlatform)) {
            if (matchingPerson.id !in state.selectedPersonIds) {
                return state.copy(
                    selectedPersonIds = state.selectedPersonIds + matchingPerson.id,
                    personPlatforms = state.personPlatforms + (matchingPerson.id to setOf(preferredPlatform)),
                )
            }
            val currentPlatforms = effectivePersonPlatforms(state, matchingPerson.id)
            return if (currentPlatforms.any(targetPage::matches)) {
                state.copy(
                    personPlatforms = state.personPlatforms + (matchingPerson.id to (currentPlatforms - targetPagePlatforms(currentPlatforms, targetPage) + preferredPlatform)),
                )
            } else {
                state.copy(
                    duplicatePlatformPrompt = DuplicatePlatformPrompt(
                        target = DuplicatePlatformTarget.SavedPerson(matchingPerson.id),
                        displayName = matchingPerson.displayName,
                        existingPlatforms = Platform.entries.filter { it in currentPlatforms },
                        newPlatform = preferredPlatform,
                    ),
                )
            }
        }
        val trimmed = recipient.copy(address = recipient.address.trim())
        val key = resolveComposeRecipients.recipientDedupKey(trimmed)
        val existingRecipient = state.selectedDirectRecipients.firstOrNull {
            resolveComposeRecipients.recipientDedupKey(it) == key
        }
        if (existingRecipient == null) {
            return state.copy(
                selectedDirectRecipients = state.selectedDirectRecipients + trimmed,
                individualPlatforms = state.individualPlatforms + (key to setOf(preferredPlatform)),
            )
        }
        val currentPlatforms = effectiveIndividualPlatforms(state, key)
        return if (currentPlatforms.any(targetPage::matches)) {
            state.copy(
                individualPlatforms = state.individualPlatforms + (key to (currentPlatforms - targetPagePlatforms(currentPlatforms, targetPage) + preferredPlatform)),
            )
        } else {
            state.copy(
                duplicatePlatformPrompt = DuplicatePlatformPrompt(
                    target = DuplicatePlatformTarget.Direct(existingRecipient),
                    displayName = existingRecipient.label,
                    existingPlatforms = Platform.entries.filter { it in currentPlatforms },
                    newPlatform = preferredPlatform,
                ),
            )
        }
    }

    private fun targetPagePlatforms(current: Set<Platform>, page: SocialPlatformPage): Set<Platform> =
        current.filterTo(hashSetOf(), page::matches)

    private fun effectiveGroupPlatforms(state: SelectRecipientsUiState, groupId: Long): Set<Platform> {
        state.groupPlatforms[groupId]?.takeIf { it.isNotEmpty() }?.let { return it }
        val resolved = state.selectedGroupSummaries
            .firstOrNull { it.groupWithMembers.group.id == groupId }
            ?.activePlatforms
            ?.toSet()
        return if (!resolved.isNullOrEmpty()) resolved else setOf(state.activePage.defaultPlatformFor(state.installedPlatforms))
    }

    private fun effectivePersonPlatforms(state: SelectRecipientsUiState, personId: Long): Set<Platform> {
        val resolvedStandalone = state.resolvedPeople
            .firstOrNull { it.person.id == personId }
            ?.platforms
            ?.toSet()
        if (!resolvedStandalone.isNullOrEmpty()) return resolvedStandalone
        val resolvedMember = state.selectedGroupSummaries
            .asSequence()
            .flatMap { it.members.asSequence() }
            .firstOrNull { it.person.id == personId }
            ?.platforms
            ?.toSet()
        if (!resolvedMember.isNullOrEmpty()) return resolvedMember
        return state.personPlatforms[personId].orEmpty()
    }

    private fun effectiveIndividualPlatforms(state: SelectRecipientsUiState, dedupKey: String): Set<Platform> {
        val resolved = state.resolvedIndividuals
            .firstOrNull { resolveComposeRecipients.recipientDedupKey(it.recipient) == dedupKey }
            ?.platforms
            ?.toSet()
        if (!resolved.isNullOrEmpty()) return resolved
        return state.individualPlatforms[dedupKey].orEmpty()
    }

    private fun loadDeviceContacts() {
        _uiState.update { it.copy(isLoadingContacts = true) }
        viewModelScope.launch {
            val loaded = deviceContactsRepository.fetchDeviceContacts()
            _uiState.update { state ->
                recomputeDerived(state.copy(deviceContacts = loaded, isLoadingContacts = false))
            }
        }
    }

    private data class UpgradeResult(
        val personIds: List<Long>,
        val remainingDirect: List<Recipient>,
        val personPlatforms: Map<Long, Set<Platform>>,
    )

    private fun upgradeMatchingDirectRecipients(
        selectedPersonIds: List<Long>,
        directRecipients: List<Recipient>,
        individualPlatforms: Map<String, Set<Platform>>,
        personPlatforms: Map<Long, Set<Platform>>,
        savedPeople: List<Person>,
    ): UpgradeResult {
        if (directRecipients.isEmpty() || savedPeople.isEmpty()) {
            return UpgradeResult(selectedPersonIds, directRecipients, personPlatforms)
        }
        val personIds = selectedPersonIds.toMutableList()
        val updatedPersonPlatforms = personPlatforms.toMutableMap()
        val remaining = ArrayList<Recipient>(directRecipients.size)
        for (recipient in directRecipients) {
            val match = findMatchingSavedPerson(recipient, savedPeople)
            if (match != null) {
                if (match.id !in personIds) {
                    personIds += match.id
                }
                val directKey = resolveComposeRecipients.recipientDedupKey(recipient)
                val chosen = individualPlatforms[directKey].orEmpty().filter { match.supports(it) }.toSet()
                if (chosen.isNotEmpty() && match.id !in updatedPersonPlatforms) {
                    updatedPersonPlatforms[match.id] = chosen
                }
            } else {
                remaining += recipient
            }
        }
        return UpgradeResult(personIds, remaining, updatedPersonPlatforms)
    }

    private fun findMatchingSavedPerson(recipient: Recipient, savedPeople: List<Person>): Person? {
        val key = resolveComposeRecipients.recipientDedupKey(recipient)
        return savedPeople.firstOrNull { person ->
            personDedupKeys(person).any { it == key }
        }
    }

    private fun personDedupKeys(person: Person): List<String> = buildList {
        Platform.entries.forEach { platform ->
            person.recipientFor(platform)?.let { target ->
                add(resolveComposeRecipients.recipientDedupKey(target))
            }
        }
    }

    private fun defaultQueryPlatform(activePage: SocialPlatformPage, installedPlatforms: Set<Platform>): Platform =
        if (activePage == SocialPlatformPage.MESSENGER) {
            SocialPlatformPage.WHATSAPP.defaultPlatformFor(installedPlatforms)
        } else {
            activePage.defaultPlatformFor(installedPlatforms)
        }

    private fun defaultSaveToPeopleFor(tab: AddRecipientTab, rawInput: String): Boolean {
        val urlParsed = RecipientInputParser.parseUrl(rawInput)
        return when (tab) {
            AddRecipientTab.WHATSAPP -> false
            AddRecipientTab.MESSENGER -> true
            AddRecipientTab.TELEGRAM -> {
                val isPhone = urlParsed?.isPhoneNumber ?: Recipient(address = rawInput.trim()).isPhoneNumber
                !isPhone
            }
        }
    }

    private fun Platform?.toAddTab(): AddRecipientTab = when (this) {
        Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS, null -> AddRecipientTab.WHATSAPP
        Platform.TELEGRAM -> AddRecipientTab.TELEGRAM
        Platform.MESSENGER -> AddRecipientTab.MESSENGER
    }

    private fun SocialPlatformPage.toAddTab(): AddRecipientTab = when (this) {
        SocialPlatformPage.WHATSAPP -> AddRecipientTab.WHATSAPP
        SocialPlatformPage.TELEGRAM -> AddRecipientTab.TELEGRAM
        SocialPlatformPage.MESSENGER -> AddRecipientTab.MESSENGER
    }

    private fun deduplicateRecipients(recipients: List<Recipient>): List<Recipient> {
        val seen = hashSetOf<String>()
        val out = ArrayList<Recipient>(recipients.size)
        for (recipient in recipients) {
            val trimmed = recipient.copy(address = recipient.address.trim())
            if (trimmed.address.isEmpty()) continue
            if (seen.add(resolveComposeRecipients.recipientDedupKey(trimmed))) {
                out += trimmed
            }
        }
        return out
    }

    private fun recomputeDerived(state: SelectRecipientsUiState): SelectRecipientsUiState {
        val trimmedQuery = state.query.trim()
        val groupById = state.groups.associateBy { it.group.id }
        val personById = state.savedPeople.associateBy { it.id }

        val personIdsByDedupKey = hashMapOf<String, MutableSet<Long>>()
        for (person in state.savedPeople) {
            for (key in personDedupKeys(person)) {
                personIdsByDedupKey.getOrPut(key) { hashSetOf() }.add(person.id)
            }
        }

        val selectedGroupIdSet = state.selectedGroupIds.toHashSet()
        val selectedPersonIdSet = state.selectedPersonIds.toHashSet()

        val selectedGroups = state.selectedGroupIds.mapNotNull { groupById[it] }
        val selectedPeople = state.selectedPersonIds.mapNotNull { personById[it] }
        val resolved = resolveComposeRecipients(
            installedPlatforms = state.installedPlatforms,
            individualRecipients = state.selectedDirectRecipients,
            selectedGroups = selectedGroups,
            excludedMemberIdsByGroup = state.excludedMembersByGroup,
            selectedPeople = selectedPeople,
            individualPlatforms = state.individualPlatforms,
            personPlatforms = state.personPlatforms,
            groupPlatforms = state.groupPlatforms,
        )

        val groupSummaryById = resolved.groupSummaries.associateBy { it.groupWithMembers.group.id }
        val resolvedPersonById = resolved.resolvedPeople.associateBy { it.person.id }
        val resolvedIndividualByKey = resolved.resolvedIndividuals.associateBy {
            resolveComposeRecipients.recipientDedupKey(it.recipient)
        }

        fun selectedPlatformsForKey(key: String): List<Platform> {
            val platforms = LinkedHashSet<Platform>()
            resolvedIndividualByKey[key]?.takeIf { it.isCompatible }?.let { platforms += it.platforms }
            personIdsByDedupKey[key]?.forEach { personId ->
                if (personId in selectedPersonIdSet) {
                    resolvedPersonById[personId]?.takeIf { it.isCompatible }?.let { platforms += it.platforms }
                }
            }
            return Platform.entries.filter { it in platforms }
        }

        val filteredRecents = if (trimmedQuery.isEmpty()) {
            state.recentRecipients
        } else {
            state.recentRecipients.filter { recent ->
                recent.recipient.label.contains(trimmedQuery, ignoreCase = true) ||
                    recent.recipient.address.contains(trimmedQuery, ignoreCase = true)
            }
        }

        val filteredGroups = if (trimmedQuery.isEmpty()) {
            state.groups
        } else {
            state.groups.filter { gwm ->
                gwm.group.name.contains(trimmedQuery, ignoreCase = true)
            }
        }

        val filteredSavedPeople = if (trimmedQuery.isEmpty()) {
            state.savedPeople
        } else {
            state.savedPeople.filter { person ->
                person.displayName.contains(trimmedQuery, ignoreCase = true) ||
                    person.phoneNumber?.contains(trimmedQuery, ignoreCase = true) == true ||
                    person.telegramHandle?.contains(trimmedQuery, ignoreCase = true) == true ||
                    person.messengerHandle?.contains(trimmedQuery, ignoreCase = true) == true
            }
        }

        val filteredContacts = if (trimmedQuery.isEmpty()) {
            state.deviceContacts
        } else {
            state.deviceContacts.filter { contact ->
                contact.displayName.contains(trimmedQuery, ignoreCase = true) ||
                    contact.phoneNumber.contains(trimmedQuery, ignoreCase = true)
            }
        }

        val pageContents = LinkedHashMap<SocialPlatformPage, PlatformPageContent>(SocialPlatformPage.entries.size)
        for (page in SocialPlatformPage.entries) {
            val pageRecents = filteredRecents.filter { page.matches(it.lastPlatform) }
            val pageGroups = filteredGroups.filter { page.supportedBy(it) }
            val pageSavedPeople = filteredSavedPeople.filter { page.supportedBy(it) }
            val pageSavedPhoneKeys = pageSavedPeople.mapNotNullTo(hashSetOf()) { it.phoneMatchKey }
            val pageContacts = if (page == SocialPlatformPage.MESSENGER) {
                emptyList()
            } else {
                filteredContacts.sortedWith(
                    compareByDescending<DeviceContactCandidate> { candidate ->
                        candidate.availablePlatforms.any(page::matches)
                    }.thenBy { it.displayName.lowercase() },
                )
            }
            val pageAllTabContacts = pageContacts.filter { contact ->
                val matchKey = Person.phoneMatchKeyOf(contact.phoneNumber)
                matchKey == null || matchKey !in pageSavedPhoneKeys
            }

            val selectedRecentKeys = pageRecents.mapNotNullTo(hashSetOf()) { recent ->
                val key = resolveComposeRecipients.recipientDedupKey(recent.recipient)
                if (selectedPlatformsForKey(key).any(page::matches)) key else null
            }

            val selectedGroupIdsOnPage = hashSetOf<Long>()
            val otherPlatformsByGroupId = hashMapOf<Long, List<Platform>>()
            for (gwm in pageGroups) {
                val gId = gwm.group.id
                if (gId in selectedGroupIdSet) {
                    val active = state.groupPlatforms[gId]?.takeIf { it.isNotEmpty() }
                        ?.let { set -> Platform.entries.filter { it in set } }
                        ?: groupSummaryById[gId]?.activePlatforms.orEmpty()
                    val onPage = active.filter(page::matches)
                    val others = active.filterNot(page::matches)
                    if (onPage.isNotEmpty()) {
                        selectedGroupIdsOnPage += gId
                    } else if (others.isNotEmpty()) {
                        otherPlatformsByGroupId[gId] = others
                    }
                }
            }

            val selectedPersonIdsOnPage = hashSetOf<Long>()
            val selectedPlatformByPersonIdOnPage = hashMapOf<Long, Platform>()
            val otherPlatformsByPersonId = hashMapOf<Long, List<Platform>>()
            for (person in pageSavedPeople) {
                if (person.id in selectedPersonIdSet) {
                    val active = resolvedPersonById[person.id]?.takeIf { it.isCompatible }?.platforms.orEmpty()
                    val onPage = active.filter(page::matches)
                    val others = active.filterNot(page::matches)
                    if (onPage.isNotEmpty()) {
                        selectedPersonIdsOnPage += person.id
                        selectedPlatformByPersonIdOnPage[person.id] = onPage.first()
                    } else if (others.isNotEmpty()) {
                        otherPlatformsByPersonId[person.id] = others
                    }
                }
            }

            val selectedContactKeysOnPage = hashSetOf<String>()
            val selectedPlatformByContactKeyOnPage = hashMapOf<String, Platform>()
            val otherPlatformsByContactKey = hashMapOf<String, List<Platform>>()
            for (contact in pageContacts) {
                val key = resolveComposeRecipients.recipientDedupKey(
                    Recipient(address = contact.phoneNumber, displayName = contact.displayName),
                )
                val active = selectedPlatformsForKey(key)
                if (active.isNotEmpty()) {
                    val contactKey = "${contact.contactId}:${contact.phoneNumber}"
                    val onPage = active.filter(page::matches)
                    val others = active.filterNot(page::matches)
                    if (onPage.isNotEmpty()) {
                        selectedContactKeysOnPage += contactKey
                        selectedPlatformByContactKeyOnPage[contactKey] = onPage.first()
                    } else if (others.isNotEmpty()) {
                        otherPlatformsByContactKey[contactKey] = others
                    }
                }
            }

            val totalMatchCount = when (state.activeFilter) {
                RecipientFilterTab.ALL ->
                    pageRecents.size + pageGroups.size + pageSavedPeople.size + pageAllTabContacts.size
                RecipientFilterTab.GROUPS -> pageGroups.size
                RecipientFilterTab.SAVED -> pageSavedPeople.size
                RecipientFilterTab.CONTACTS -> pageContacts.size
            }

            pageContents[page] = PlatformPageContent(
                page = page,
                recents = pageRecents,
                groups = pageGroups,
                savedPeople = pageSavedPeople,
                contacts = pageContacts,
                allTabContacts = pageAllTabContacts,
                selectedRecentKeys = selectedRecentKeys,
                selectedGroupIdsOnPage = selectedGroupIdsOnPage,
                otherPlatformsByGroupId = otherPlatformsByGroupId,
                selectedPersonIdsOnPage = selectedPersonIdsOnPage,
                selectedPlatformByPersonIdOnPage = selectedPlatformByPersonIdOnPage,
                otherPlatformsByPersonId = otherPlatformsByPersonId,
                selectedContactKeysOnPage = selectedContactKeysOnPage,
                selectedPlatformByContactKeyOnPage = selectedPlatformByContactKeyOnPage,
                otherPlatformsByContactKey = otherPlatformsByContactKey,
                totalMatchCount = totalMatchCount,
            )
        }

        val selectedCountByPage = mapOf(
            SocialPlatformPage.WHATSAPP to
                (resolved.recipientsByPlatform[Platform.WHATSAPP]?.size ?: 0) +
                (resolved.recipientsByPlatform[Platform.WHATSAPP_BUSINESS]?.size ?: 0),
            SocialPlatformPage.TELEGRAM to
                (resolved.recipientsByPlatform[Platform.TELEGRAM]?.size ?: 0),
            SocialPlatformPage.MESSENGER to
                (resolved.recipientsByPlatform[Platform.MESSENGER]?.size ?: 0),
        )

        val chips = buildList {
            for (groupId in state.selectedGroupIds) {
                val gwm = groupById[groupId] ?: continue
                val summary = groupSummaryById[groupId]
                val countLabel = if (summary == null || (summary.includedCount == summary.eligibleCount && summary.incompatibleCount == 0)) {
                    "${gwm.group.name} (${summary?.includedCount ?: gwm.memberCount})"
                } else {
                    "${gwm.group.name} (${summary.includedCount}/${gwm.memberCount})"
                }
                add(
                    SelectedChipItem(
                        key = "group_$groupId",
                        label = countLabel,
                        kind = SelectedChipKind.GROUP,
                        groupId = groupId,
                        groupIcon = gwm.group.icon,
                        platforms = summary?.activePlatforms.orEmpty(),
                    ),
                )
            }
            for (personId in state.selectedPersonIds) {
                val person = personById[personId] ?: continue
                val rp = resolvedPersonById[personId]
                add(
                    SelectedChipItem(
                        key = "person_$personId",
                        label = person.displayName,
                        kind = SelectedChipKind.PERSON,
                        personId = personId,
                        platforms = rp?.takeIf { it.isCompatible }?.platforms.orEmpty(),
                        isCompatible = rp?.isCompatible ?: true,
                    ),
                )
            }
            for (recipient in state.selectedDirectRecipients) {
                val dedupKey = resolveComposeRecipients.recipientDedupKey(recipient)
                val ri = resolvedIndividualByKey[dedupKey]
                add(
                    SelectedChipItem(
                        key = "direct_$dedupKey",
                        label = recipient.label,
                        kind = SelectedChipKind.DIRECT,
                        recipient = recipient,
                        platforms = ri?.takeIf { it.isCompatible }?.platforms.orEmpty(),
                        isCompatible = ri?.isCompatible ?: true,
                    ),
                )
            }
        }

        val manualCandidate = computeManualCandidate(
            trimmedQuery = trimmedQuery,
            activePage = state.activePage,
            installedPlatforms = state.installedPlatforms,
            selectedPlatformsForKey = ::selectedPlatformsForKey,
        )

        return state.copy(
            pageContents = pageContents,
            selectedCountByPage = selectedCountByPage,
            selectedGroupSummaries = resolved.groupSummaries,
            resolvedIndividuals = resolved.resolvedIndividuals,
            resolvedPeople = resolved.resolvedPeople,
            selectedChips = chips,
            totalSelectedCount = resolved.totalRecipientCount,
            manualAddCandidate = manualCandidate,
        )
    }

    private fun computeManualCandidate(
        trimmedQuery: String,
        activePage: SocialPlatformPage,
        installedPlatforms: Set<Platform>,
        selectedPlatformsForKey: (String) -> List<Platform>,
    ): ManualAddCandidate? {
        if (trimmedQuery.isEmpty()) return null
        val quickParsed = RecipientInputParser.parseQuickSearch(trimmedQuery)
        if (quickParsed != null) {
            val recipient = Recipient(address = quickParsed.address)
            val dedupKey = resolveComposeRecipients.recipientDedupKey(recipient)
            val inferred = quickParsed.inferredPlatform ?: defaultQueryPlatform(activePage, installedPlatforms)
            val targetPage = SocialPlatformPage.fromPlatform(inferred)
            val alreadySelectedOnTarget = selectedPlatformsForKey(dedupKey).any(targetPage::matches)
            return ManualAddCandidate(
                recipient = recipient,
                isPhoneNumber = quickParsed.isPhoneNumber,
                alreadySelected = alreadySelectedOnTarget,
                isProminent = true,
                inferredPlatform = inferred,
                fromLink = quickParsed.fromLink,
            )
        }
        return ManualAddCandidate(
            recipient = Recipient(address = trimmedQuery),
            isPhoneNumber = false,
            alreadySelected = false,
            isProminent = false,
            inferredPlatform = null,
            fromLink = false,
        )
    }

    fun recentDedupKey(recent: RecentRecipient): String =
        resolveComposeRecipients.recipientDedupKey(recent.recipient)
}
