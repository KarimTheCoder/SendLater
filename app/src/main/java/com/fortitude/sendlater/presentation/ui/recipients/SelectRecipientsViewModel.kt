package com.fortitude.sendlater.presentation.ui.recipients

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.repository.DeviceContactsRepository
import com.fortitude.sendlater.domain.usecase.ObserveGroupsWithMembers
import com.fortitude.sendlater.domain.usecase.ObservePeopleWithGroups
import com.fortitude.sendlater.domain.usecase.ObserveRecentRecipients
import com.fortitude.sendlater.domain.usecase.RecentRecipient
import com.fortitude.sendlater.domain.usecase.ResolveComposeRecipients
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

data class SelectedChipItem(
    val key: String,
    val label: String,
    val kind: SelectedChipKind,
    val groupId: Long? = null,
    val personId: Long? = null,
    val recipient: Recipient? = null,
    val groupIcon: GroupIcon? = null,
)

data class ManualAddCandidate(
    val recipient: Recipient,
    val isPhoneNumber: Boolean,
    val alreadySelected: Boolean,
    val isProminent: Boolean,
)

data class SelectRecipientsUiState(
    val mode: RecipientSelectionMode = RecipientSelectionMode.CREATE,
    val activeFilter: RecipientFilterTab = RecipientFilterTab.ALL,
    val query: String = "",
    val hasContactsPermission: Boolean = false,
    val isLoadingContacts: Boolean = false,
    val recentRecipients: List<RecentRecipient> = emptyList(),
    val groups: List<GroupWithMembers> = emptyList(),
    val savedPeople: List<Person> = emptyList(),
    val deviceContacts: List<DeviceContactCandidate> = emptyList(),
    val filteredRecents: List<RecentRecipient> = emptyList(),
    val filteredGroups: List<GroupWithMembers> = emptyList(),
    val filteredSavedPeople: List<Person> = emptyList(),
    val filteredContacts: List<DeviceContactCandidate> = emptyList(),
    val allTabContacts: List<DeviceContactCandidate> = emptyList(),
    val selectedGroupIds: List<Long> = emptyList(),
    val selectedPersonIds: List<Long> = emptyList(),
    val selectedDirectRecipients: List<Recipient> = emptyList(),
    val selectedGroupIdSet: Set<Long> = emptySet(),
    val selectedPersonIdSet: Set<Long> = emptySet(),
    val selectedDirectDedupKeys: Set<String> = emptySet(),
    val selectedRecentKeys: Set<String> = emptySet(),
    val selectedContactKeys: Set<String> = emptySet(),
    val selectedChips: List<SelectedChipItem> = emptyList(),
    val totalSelectedCount: Int = 0,
    val manualAddCandidate: ManualAddCandidate? = null,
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
                    val (upgradedPersonIds, remainingDirect) = upgradeMatchingDirectRecipients(
                        selectedPersonIds = state.selectedPersonIds.filter { it in validPersonIds },
                        directRecipients = state.selectedDirectRecipients,
                        savedPeople = people,
                    )
                    recomputeDerived(
                        state.copy(
                            savedPeople = people,
                            selectedPersonIds = upgradedPersonIds,
                            selectedDirectRecipients = remainingDirect,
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
        val seeded = if (mode == RecipientSelectionMode.EDIT) {
            handoff.consumeInitialForEdit() ?: RecipientSelection()
        } else {
            RecipientSelection()
        }
        val base = SelectRecipientsUiState(
            mode = mode,
            hasContactsPermission = capabilities.hasContactsPermission(),
            selectedGroupIds = seeded.selectedGroupIds.distinct(),
            selectedPersonIds = seeded.selectedPersonIds.distinct(),
            selectedDirectRecipients = deduplicateRecipients(seeded.directRecipients),
        )
        return recomputeDerived(base)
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

    fun toggleGroup(groupId: Long) {
        _uiState.update { state ->
            val updated = if (groupId in state.selectedGroupIds) {
                state.selectedGroupIds - groupId
            } else {
                state.selectedGroupIds + groupId
            }
            recomputeDerived(state.copy(selectedGroupIds = updated))
        }
    }

    fun toggleSavedPerson(personId: Long) {
        _uiState.update { state ->
            val updated = if (personId in state.selectedPersonIds) {
                state.selectedPersonIds - personId
            } else {
                state.selectedPersonIds + personId
            }
            recomputeDerived(state.copy(selectedPersonIds = updated))
        }
    }

    fun toggleDeviceContact(contact: DeviceContactCandidate) {
        val recipient = Recipient(address = contact.phoneNumber, displayName = contact.displayName)
        toggleRecipientOrSavedPerson(recipient)
    }

    fun toggleRecent(recent: RecentRecipient) {
        toggleRecipientOrSavedPerson(recent.recipient)
    }

    fun addManualFromQuery() {
        _uiState.update { state ->
            val candidate = state.manualAddCandidate ?: return@update state
            val nextState = if (candidate.alreadySelected) {
                state
            } else {
                addRecipientOrSavedPerson(state, candidate.recipient)
            }
            recomputeDerived(nextState.copy(query = ""))
        }
    }

    fun addPickedSingleContact(recipient: Recipient) {
        val trimmed = recipient.copy(address = recipient.address.trim())
        if (trimmed.address.isEmpty()) return
        _uiState.update { state ->
            recomputeDerived(addRecipientOrSavedPerson(state, trimmed))
        }
    }

    fun removeChip(chip: SelectedChipItem) {
        _uiState.update { state ->
            val next = when (chip.kind) {
                SelectedChipKind.GROUP -> state.copy(
                    selectedGroupIds = state.selectedGroupIds.filterNot { it == chip.groupId },
                )
                SelectedChipKind.PERSON -> state.copy(
                    selectedPersonIds = state.selectedPersonIds.filterNot { it == chip.personId },
                )
                SelectedChipKind.DIRECT -> {
                    val targetKey = chip.recipient?.let(resolveComposeRecipients::recipientDedupKey)
                    state.copy(
                        selectedDirectRecipients = state.selectedDirectRecipients.filterNot {
                            resolveComposeRecipients.recipientDedupKey(it) == targetKey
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

    fun stageEmptyForCompose() {
        handoff.putInitialForCompose(RecipientSelection())
    }

    fun currentSelection(): RecipientSelection {
        val state = _uiState.value
        return RecipientSelection(
            directRecipients = state.selectedDirectRecipients,
            selectedPersonIds = state.selectedPersonIds,
            selectedGroupIds = state.selectedGroupIds,
        )
    }

    private fun toggleRecipientOrSavedPerson(recipient: Recipient) {
        _uiState.update { state ->
            val matchingPerson = findMatchingSavedPerson(recipient, state.savedPeople)
            if (matchingPerson != null) {
                val updated = if (matchingPerson.id in state.selectedPersonIds) {
                    state.selectedPersonIds - matchingPerson.id
                } else {
                    state.selectedPersonIds + matchingPerson.id
                }
                recomputeDerived(state.copy(selectedPersonIds = updated))
            } else {
                val key = resolveComposeRecipients.recipientDedupKey(recipient)
                val exists = state.selectedDirectRecipients.any {
                    resolveComposeRecipients.recipientDedupKey(it) == key
                }
                val updated = if (exists) {
                    state.selectedDirectRecipients.filterNot {
                        resolveComposeRecipients.recipientDedupKey(it) == key
                    }
                } else {
                    state.selectedDirectRecipients + recipient.copy(address = recipient.address.trim())
                }
                recomputeDerived(state.copy(selectedDirectRecipients = updated))
            }
        }
    }

    private fun addRecipientOrSavedPerson(
        state: SelectRecipientsUiState,
        recipient: Recipient,
    ): SelectRecipientsUiState {
        val matchingPerson = findMatchingSavedPerson(recipient, state.savedPeople)
        if (matchingPerson != null) {
            val updated = if (matchingPerson.id in state.selectedPersonIds) {
                state.selectedPersonIds
            } else {
                state.selectedPersonIds + matchingPerson.id
            }
            return state.copy(selectedPersonIds = updated)
        }
        val key = resolveComposeRecipients.recipientDedupKey(recipient)
        val exists = state.selectedDirectRecipients.any {
            resolveComposeRecipients.recipientDedupKey(it) == key
        }
        if (exists) return state
        return state.copy(
            selectedDirectRecipients = state.selectedDirectRecipients + recipient.copy(
                address = recipient.address.trim(),
            ),
        )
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

    private fun upgradeMatchingDirectRecipients(
        selectedPersonIds: List<Long>,
        directRecipients: List<Recipient>,
        savedPeople: List<Person>,
    ): Pair<List<Long>, List<Recipient>> {
        if (directRecipients.isEmpty() || savedPeople.isEmpty()) {
            return selectedPersonIds to directRecipients
        }
        val personIds = selectedPersonIds.toMutableList()
        val remaining = ArrayList<Recipient>(directRecipients.size)
        for (recipient in directRecipients) {
            val match = findMatchingSavedPerson(recipient, savedPeople)
            if (match != null) {
                if (match.id !in personIds) {
                    personIds += match.id
                }
            } else {
                remaining += recipient
            }
        }
        return personIds to remaining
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
        val savedPhoneMatchKeys = hashSetOf<String>()
        for (person in state.savedPeople) {
            person.phoneMatchKey?.let { savedPhoneMatchKeys += it }
            for (key in personDedupKeys(person)) {
                personIdsByDedupKey.getOrPut(key) { hashSetOf() }.add(person.id)
            }
        }

        val selectedGroupIdSet = state.selectedGroupIds.toHashSet()
        val selectedPersonIdSet = state.selectedPersonIds.toHashSet()
        val selectedDirectKeys = state.selectedDirectRecipients.mapTo(hashSetOf()) {
            resolveComposeRecipients.recipientDedupKey(it)
        }

        fun isDedupKeySelected(key: String): Boolean {
            if (key in selectedDirectKeys) return true
            return personIdsByDedupKey[key]?.any { it in selectedPersonIdSet } == true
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

        val allTabContacts = filteredContacts.filter { contact ->
            val matchKey = Person.phoneMatchKeyOf(contact.phoneNumber)
            matchKey == null || matchKey !in savedPhoneMatchKeys
        }

        val selectedRecentKeys = filteredRecents.mapNotNullTo(hashSetOf()) { recent ->
            val key = resolveComposeRecipients.recipientDedupKey(recent.recipient)
            if (isDedupKeySelected(key)) key else null
        }

        val selectedContactKeys = filteredContacts.mapNotNullTo(hashSetOf()) { contact ->
            val key = resolveComposeRecipients.recipientDedupKey(
                Recipient(address = contact.phoneNumber, displayName = contact.displayName),
            )
            if (isDedupKeySelected(key)) "${contact.contactId}:${contact.phoneNumber}" else null
        }

        val chips = buildList {
            for (groupId in state.selectedGroupIds) {
                val gwm = groupById[groupId] ?: continue
                add(
                    SelectedChipItem(
                        key = "group_$groupId",
                        label = "${gwm.group.name} (${gwm.memberCount})",
                        kind = SelectedChipKind.GROUP,
                        groupId = groupId,
                        groupIcon = gwm.group.icon,
                    ),
                )
            }
            for (personId in state.selectedPersonIds) {
                val person = personById[personId] ?: continue
                add(
                    SelectedChipItem(
                        key = "person_$personId",
                        label = person.displayName,
                        kind = SelectedChipKind.PERSON,
                        personId = personId,
                    ),
                )
            }
            for (recipient in state.selectedDirectRecipients) {
                val dedupKey = resolveComposeRecipients.recipientDedupKey(recipient)
                add(
                    SelectedChipItem(
                        key = "direct_$dedupKey",
                        label = recipient.label,
                        kind = SelectedChipKind.DIRECT,
                        recipient = recipient,
                    ),
                )
            }
        }

        val manualCandidate = computeManualCandidate(
            trimmedQuery = trimmedQuery,
            isDedupKeySelected = ::isDedupKeySelected,
        )

        return state.copy(
            filteredRecents = filteredRecents,
            filteredGroups = filteredGroups,
            filteredSavedPeople = filteredSavedPeople,
            filteredContacts = filteredContacts,
            allTabContacts = allTabContacts,
            selectedGroupIdSet = selectedGroupIdSet,
            selectedPersonIdSet = selectedPersonIdSet,
            selectedDirectDedupKeys = selectedDirectKeys,
            selectedRecentKeys = selectedRecentKeys,
            selectedContactKeys = selectedContactKeys,
            selectedChips = chips,
            totalSelectedCount = chips.size,
            manualAddCandidate = manualCandidate,
        )
    }

    private fun computeManualCandidate(
        trimmedQuery: String,
        isDedupKeySelected: (String) -> Boolean,
    ): ManualAddCandidate? {
        if (trimmedQuery.isEmpty()) return null
        val candidate = Recipient(address = trimmedQuery)
        val dedupKey = resolveComposeRecipients.recipientDedupKey(candidate)
        return when {
            candidate.isPhoneNumber -> ManualAddCandidate(
                recipient = candidate,
                isPhoneNumber = true,
                alreadySelected = isDedupKeySelected(dedupKey),
                isProminent = true,
            )
            trimmedQuery.startsWith("@") && validateMessage.isValidUsername(trimmedQuery) -> ManualAddCandidate(
                recipient = candidate,
                isPhoneNumber = false,
                alreadySelected = isDedupKeySelected(dedupKey),
                isProminent = true,
            )
            !trimmedQuery.contains(' ') && validateMessage.isValidUsername(trimmedQuery) -> ManualAddCandidate(
                recipient = candidate,
                isPhoneNumber = false,
                alreadySelected = isDedupKeySelected(dedupKey),
                isProminent = false,
            )
            else -> null
        }
    }

    fun recentDedupKey(recent: RecentRecipient): String =
        resolveComposeRecipients.recipientDedupKey(recent.recipient)
}
