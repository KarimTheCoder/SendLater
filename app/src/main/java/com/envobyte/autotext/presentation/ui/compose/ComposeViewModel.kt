package com.envobyte.autotext.presentation.ui.compose

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.envobyte.autotext.domain.gateway.SystemCapabilities
import com.envobyte.autotext.domain.model.DeviceContactCandidate
import com.envobyte.autotext.domain.model.GroupWithMembers
import com.envobyte.autotext.domain.model.ImportantDateTemplates
import com.envobyte.autotext.domain.model.MessageDraft
import com.envobyte.autotext.domain.model.MessageTemplate
import com.envobyte.autotext.domain.model.OccasionType
import com.envobyte.autotext.domain.model.Person
import com.envobyte.autotext.domain.model.Platform
import com.envobyte.autotext.domain.model.Recipient
import com.envobyte.autotext.domain.model.Recurrence
import com.envobyte.autotext.domain.model.Relationship
import com.envobyte.autotext.domain.model.ValidationError
import com.envobyte.autotext.domain.repository.DeviceContactsRepository
import com.envobyte.autotext.domain.time.TimeProvider
import com.envobyte.autotext.domain.usecase.GetScheduledMessage
import com.envobyte.autotext.domain.usecase.ObserveGroupsWithMembers
import com.envobyte.autotext.domain.usecase.ObservePeopleWithGroups
import com.envobyte.autotext.domain.usecase.ResolveComposeRecipients
import com.envobyte.autotext.domain.usecase.SaveResult
import com.envobyte.autotext.domain.usecase.SaveScheduledMessage
import com.envobyte.autotext.domain.usecase.SelectedGroupSummary
import com.envobyte.autotext.domain.usecase.ValidateMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

enum class RecurrenceOption {
    NONE,
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY,
}

enum class ComposeContactPickerTab {
    CONTACTS,
    SAVED_PEOPLE,
}

sealed interface ComposeEvent {
    data class Saved(val id: Long) : ComposeEvent
}

data class ComposeUiState(
    val editingId: Long? = null,
    val isLoaded: Boolean = false,
    val platform: Platform = Platform.WHATSAPP,
    val installedPlatforms: Set<Platform> = emptySet(),
    val recipients: List<Recipient> = emptyList(),
    val availableGroups: List<GroupWithMembers> = emptyList(),
    val savedPeople: List<Person> = emptyList(),
    val selectedGroupIds: List<Long> = emptyList(),
    val excludedMembersByGroup: Map<Long, Set<Long>> = emptyMap(),
    val selectedGroupSummaries: List<SelectedGroupSummary> = emptyList(),
    val resolvedRecipients: List<Recipient> = emptyList(),
    val skippedGroupMemberCount: Int = 0,
    val recipientInput: String = "",
    val recipientInputInvalid: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val isLoadingContacts: Boolean = false,
    val deviceContacts: List<DeviceContactCandidate> = emptyList(),
    val showContactPicker: Boolean = false,
    val contactPickerTab: ComposeContactPickerTab = ComposeContactPickerTab.CONTACTS,
    val showGroupPicker: Boolean = false,
    val inspectingGroupId: Long? = null,
    val text: String = "",
    val scheduledAt: LocalDateTime = LocalDateTime.now().plusMinutes(15).withSecond(0).withNano(0),
    val zoneId: ZoneId = ZoneId.systemDefault(),
    val recurrenceOption: RecurrenceOption = RecurrenceOption.NONE,
    val weeklyDays: Set<DayOfWeek> = setOf(LocalDate.now().dayOfWeek),
    val askBeforeSend: Boolean = false,
    val sourceEventKey: String? = null,
    val prefillOccasion: OccasionType? = null,
    val prefillPersonName: String = "",
    val selectedRelationship: Relationship? = null,
    val suggestedTemplates: List<MessageTemplate> = emptyList(),
    val validationErrors: Set<ValidationError> = emptySet(),
    val isSaving: Boolean = false,
)

@HiltViewModel
class ComposeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getScheduledMessage: GetScheduledMessage,
    private val saveScheduledMessage: SaveScheduledMessage,
    private val validateMessage: ValidateMessage,
    observeGroupsWithMembers: ObserveGroupsWithMembers,
    observePeopleWithGroups: ObservePeopleWithGroups,
    private val deviceContactsRepository: DeviceContactsRepository,
    private val resolveComposeRecipients: ResolveComposeRecipients,
    private val capabilities: SystemCapabilities,
    private val time: TimeProvider,
) : ViewModel() {

    private val messageId: Long = savedStateHandle.get<Long>("messageId") ?: -1L
    private val duplicate: Boolean = savedStateHandle.get<Boolean>("duplicate") ?: false
    private val prefillEventKey: String = savedStateHandle.get<String>("eventKey").orEmpty()
    private val prefillAddress: String = savedStateHandle.get<String>("recipientAddress").orEmpty()
    private val prefillName: String = savedStateHandle.get<String>("recipientName").orEmpty()
    private val prefillDateIso: String = savedStateHandle.get<String>("dateIso").orEmpty()
    private val prefillOccasionRaw: String = savedStateHandle.get<String>("occasion").orEmpty()
    private val prefillPersonName: String = savedStateHandle.get<String>("personName").orEmpty()
    private val prefillRelationshipRaw: String = savedStateHandle.get<String>("relationship").orEmpty()

    private val _uiState = MutableStateFlow(initialState())
    val uiState: StateFlow<ComposeUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ComposeEvent>()
    val events: SharedFlow<ComposeEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            observeGroupsWithMembers().collect { groups ->
                val validIds = groups.mapTo(hashSetOf()) { it.group.id }
                _uiState.update { state ->
                    val prunedIds = state.selectedGroupIds.filter { it in validIds }
                    val prunedExcluded = state.excludedMembersByGroup.filterKeys { it in validIds }
                    recomputeRecipients(
                        state.copy(
                            availableGroups = groups,
                            selectedGroupIds = prunedIds,
                            excludedMembersByGroup = prunedExcluded,
                        ),
                    )
                }
            }
        }
        viewModelScope.launch {
            observePeopleWithGroups().collect { people ->
                _uiState.update { it.copy(savedPeople = people.map { entry -> entry.person }) }
            }
        }
        if (messageId > 0L) {
            viewModelScope.launch {
                val existing = getScheduledMessage(messageId)
                if (existing != null) {
                    val nowLocal = time.now().atZone(time.zone()).toLocalDateTime().withSecond(0).withNano(0)
                    val initialTime = if (duplicate && !existing.anchor.isAfter(nowLocal)) {
                        nowLocal.plusMinutes(15)
                    } else {
                        existing.anchor
                    }
                    val (option, days) = existing.recurrence.toOption(initialTime.dayOfWeek)
                    _uiState.update { state ->
                        recomputeRecipients(
                            state.copy(
                                editingId = if (duplicate) null else existing.id,
                                isLoaded = true,
                                platform = existing.platform,
                                recipients = existing.recipients,
                                text = existing.text,
                                scheduledAt = initialTime,
                                zoneId = existing.zoneId,
                                recurrenceOption = option,
                                weeklyDays = days,
                                askBeforeSend = existing.askBeforeSend,
                            ),
                        )
                    }
                } else {
                    _uiState.update { it.copy(isLoaded = true) }
                }
            }
        }
    }

    private fun initialState(): ComposeUiState {
        val zone = time.zone()
        val nowLocal = time.now().atZone(zone).toLocalDateTime().withSecond(0).withNano(0)
        val installed = capabilities.installedPlatforms()
        val defaultPlatform = Platform.entries.firstOrNull { it in installed } ?: Platform.WHATSAPP
        val hasContactsPermission = capabilities.hasContactsPermission()

        val prefillDate = if (messageId <= 0L && prefillDateIso.isNotBlank()) {
            runCatching { LocalDate.parse(prefillDateIso) }.getOrNull()
        } else {
            null
        }
        if (prefillDate != null) {
            val nineAm = prefillDate.atTime(9, 0)
            val scheduledAt = if (!nineAm.isAfter(nowLocal)) nowLocal.plusMinutes(15) else nineAm
            val occasion = runCatching { OccasionType.valueOf(prefillOccasionRaw) }
                .getOrDefault(OccasionType.BIRTHDAY)
            val relationship = runCatching { Relationship.valueOf(prefillRelationshipRaw) }.getOrNull()
            val templates = ImportantDateTemplates.templatesFor(occasion, prefillPersonName, relationship)
            val defaultTemplate = ImportantDateTemplates.defaultTemplateFor(occasion, prefillPersonName, relationship)
            val recipients = if (prefillAddress.isNotBlank()) {
                listOf(Recipient(address = prefillAddress.trim(), displayName = prefillName.trim().ifEmpty { null }))
            } else {
                emptyList()
            }
            return ComposeUiState(
                isLoaded = true,
                platform = defaultPlatform,
                installedPlatforms = installed,
                recipients = recipients,
                resolvedRecipients = recipients,
                hasContactsPermission = hasContactsPermission,
                text = defaultTemplate.text,
                scheduledAt = scheduledAt,
                zoneId = zone,
                recurrenceOption = if (occasion == OccasionType.HOLIDAY) RecurrenceOption.NONE else RecurrenceOption.YEARLY,
                weeklyDays = setOf(scheduledAt.dayOfWeek),
                sourceEventKey = prefillEventKey.ifBlank { null },
                prefillOccasion = occasion,
                prefillPersonName = prefillPersonName,
                selectedRelationship = relationship,
                suggestedTemplates = templates,
            )
        }

        val defaultTime = nowLocal.plusMinutes(15)
        return ComposeUiState(
            isLoaded = messageId <= 0L,
            platform = defaultPlatform,
            installedPlatforms = installed,
            hasContactsPermission = hasContactsPermission,
            scheduledAt = defaultTime,
            zoneId = zone,
            weeklyDays = setOf(defaultTime.dayOfWeek),
        )
    }

    fun selectPlatform(platform: Platform) {
        _uiState.update { state ->
            val updatedTab = if (state.showContactPicker && !platform.acceptsPhoneNumbers) {
                ComposeContactPickerTab.SAVED_PEOPLE
            } else {
                state.contactPickerTab
            }
            recomputeRecipients(
                state.copy(
                    platform = platform,
                    contactPickerTab = updatedTab,
                    recipientInputInvalid = false,
                    validationErrors = state.validationErrors - ValidationError.INVALID_RECIPIENT,
                ),
            )
        }
    }

    fun updateRecipientInput(value: String) {
        _uiState.update { it.copy(recipientInput = value, recipientInputInvalid = false) }
    }

    fun addTypedRecipient() {
        val state = _uiState.value
        val candidate = Recipient(address = state.recipientInput.trim())
        if (!validateMessage.isValidRecipient(state.platform, candidate)) {
            _uiState.update { it.copy(recipientInputInvalid = true) }
            return
        }
        addRecipient(candidate)
        _uiState.update { it.copy(recipientInput = "", recipientInputInvalid = false) }
    }

    fun addRecipient(recipient: Recipient) {
        addRecipients(listOf(recipient))
    }

    fun addRecipients(newRecipients: List<Recipient>) {
        if (newRecipients.isEmpty()) return
        _uiState.update { state ->
            val existingKeys = state.recipients
                .mapTo(hashSetOf()) { resolveComposeRecipients.recipientDedupKey(it) }
            val additions = ArrayList<Recipient>(newRecipients.size)
            for (recipient in newRecipients) {
                val trimmed = recipient.copy(address = recipient.address.trim())
                if (trimmed.address.isEmpty()) continue
                val key = resolveComposeRecipients.recipientDedupKey(trimmed)
                if (existingKeys.add(key)) {
                    additions += trimmed
                }
            }
            if (additions.isEmpty()) {
                state
            } else {
                recomputeRecipients(
                    state.copy(
                        recipients = state.recipients + additions,
                        validationErrors = state.validationErrors - ValidationError.NO_RECIPIENTS - ValidationError.INVALID_RECIPIENT,
                    ),
                )
            }
        }
    }

    fun removeRecipient(recipient: Recipient) {
        _uiState.update { state ->
            recomputeRecipients(state.copy(recipients = state.recipients.filterNot { it == recipient }))
        }
    }

    fun dedupKeyForRecipient(recipient: Recipient): String =
        resolveComposeRecipients.recipientDedupKey(recipient)

    fun openContactPicker() {
        val hasPerm = capabilities.hasContactsPermission()
        _uiState.update { state ->
            val defaultTab = if (state.platform.acceptsPhoneNumbers) {
                ComposeContactPickerTab.CONTACTS
            } else {
                ComposeContactPickerTab.SAVED_PEOPLE
            }
            state.copy(
                hasContactsPermission = hasPerm,
                showContactPicker = true,
                contactPickerTab = defaultTab,
            )
        }
        if (hasPerm && _uiState.value.platform.acceptsPhoneNumbers && _uiState.value.deviceContacts.isEmpty()) {
            loadDeviceContacts()
        }
    }

    fun dismissContactPicker() {
        _uiState.update { it.copy(showContactPicker = false) }
    }

    fun selectContactPickerTab(tab: ComposeContactPickerTab) {
        _uiState.update { it.copy(contactPickerTab = tab) }
        val state = _uiState.value
        if (tab == ComposeContactPickerTab.CONTACTS &&
            state.hasContactsPermission &&
            state.platform.acceptsPhoneNumbers &&
            state.deviceContacts.isEmpty()
        ) {
            loadDeviceContacts()
        }
    }

    fun onContactsPermissionResult() {
        val hasPerm = capabilities.hasContactsPermission()
        _uiState.update { it.copy(hasContactsPermission = hasPerm) }
        if (hasPerm) {
            loadDeviceContacts()
        }
    }

    fun openGroupPicker() {
        _uiState.update { it.copy(showGroupPicker = true) }
    }

    fun dismissGroupPicker() {
        _uiState.update { it.copy(showGroupPicker = false) }
    }

    fun applySelectedGroups(groupIds: List<Long>) {
        _uiState.update { state ->
            val previouslySelected = state.selectedGroupIds.toSet()
            val newlyAddedIds = groupIds.filter { it !in previouslySelected }
            val nextState = recomputeRecipients(
                state.copy(
                    selectedGroupIds = groupIds,
                    excludedMembersByGroup = state.excludedMembersByGroup.filterKeys { it in groupIds },
                    showGroupPicker = false,
                    validationErrors = state.validationErrors - ValidationError.NO_RECIPIENTS - ValidationError.INVALID_RECIPIENT,
                ),
            )
            maybeAdaptToneForAddedGroups(nextState, newlyAddedIds)
        }
    }

    fun removeGroup(groupId: Long) {
        _uiState.update { state ->
            recomputeRecipients(
                state.copy(
                    selectedGroupIds = state.selectedGroupIds.filterNot { it == groupId },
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
            recomputeRecipients(state.copy(excludedMembersByGroup = updatedMap))
        }
    }

    private fun loadDeviceContacts() {
        _uiState.update { it.copy(isLoadingContacts = true) }
        viewModelScope.launch {
            val loaded = deviceContactsRepository.fetchDeviceContacts()
            _uiState.update { it.copy(deviceContacts = loaded, isLoadingContacts = false) }
        }
    }

    private fun recomputeRecipients(state: ComposeUiState): ComposeUiState {
        val groupsById = state.availableGroups.associateBy { it.group.id }
        val selectedGroups = state.selectedGroupIds.mapNotNull { groupsById[it] }
        val resolved = resolveComposeRecipients(
            platform = state.platform,
            individualRecipients = state.recipients,
            selectedGroups = selectedGroups,
            excludedMemberIdsByGroup = state.excludedMembersByGroup,
        )
        return state.copy(
            selectedGroupSummaries = resolved.groupSummaries,
            resolvedRecipients = resolved.recipients,
            skippedGroupMemberCount = resolved.skippedIncompatibleCount,
        )
    }

    private fun maybeAdaptToneForAddedGroups(
        state: ComposeUiState,
        newlyAddedGroupIds: List<Long>,
    ): ComposeUiState {
        val occasion = state.prefillOccasion ?: return state
        if (state.selectedRelationship != null || newlyAddedGroupIds.isEmpty()) return state
        val prevTemplateTexts = state.suggestedTemplates.mapTo(hashSetOf()) { it.text }
        if (state.text.isNotBlank() && state.text !in prevTemplateTexts) return state

        val groupsById = state.availableGroups.associateBy { it.group.id }
        val inferred = newlyAddedGroupIds
            .mapNotNull { groupsById[it]?.group?.inferredRelationship() }
            .firstOrNull()
            ?: return state

        val updatedTemplates = ImportantDateTemplates.templatesFor(
            occasion = occasion,
            personName = state.prefillPersonName,
            relationship = inferred,
        )
        val defaultText = ImportantDateTemplates.defaultTemplateFor(
            occasion = occasion,
            personName = state.prefillPersonName,
            relationship = inferred,
        ).text
        return state.copy(
            selectedRelationship = inferred,
            suggestedTemplates = updatedTemplates,
            text = defaultText,
        )
    }

    fun updateText(value: String) {
        _uiState.update {
            it.copy(
                text = value,
                validationErrors = it.validationErrors - ValidationError.EMPTY_TEXT - ValidationError.TEXT_TOO_LONG,
            )
        }
    }

    fun applyTemplate(template: MessageTemplate) {
        updateText(template.text)
    }

    fun selectPrefillRelationship(relationship: Relationship?) {
        _uiState.update { state ->
            val occasion = state.prefillOccasion ?: return@update state
            val updatedTemplates = ImportantDateTemplates.templatesFor(
                occasion = occasion,
                personName = state.prefillPersonName,
                relationship = relationship,
            )
            val defaultText = ImportantDateTemplates.defaultTemplateFor(
                occasion = occasion,
                personName = state.prefillPersonName,
                relationship = relationship,
            ).text
            val prevTemplateTexts = state.suggestedTemplates.mapTo(hashSetOf()) { it.text }
            val nextText = if (state.text.isBlank() || state.text in prevTemplateTexts) defaultText else state.text
            state.copy(
                selectedRelationship = relationship,
                suggestedTemplates = updatedTemplates,
                text = nextText,
            )
        }
    }

    fun setDate(date: LocalDate) {
        _uiState.update { state ->
            state.copy(
                scheduledAt = LocalDateTime.of(date, state.scheduledAt.toLocalTime()),
                validationErrors = state.validationErrors - ValidationError.TIME_IN_PAST,
            )
        }
    }

    fun setTime(hour: Int, minute: Int) {
        _uiState.update { state ->
            state.copy(
                scheduledAt = LocalDateTime.of(state.scheduledAt.toLocalDate(), LocalTime.of(hour, minute)),
                validationErrors = state.validationErrors - ValidationError.TIME_IN_PAST,
            )
        }
    }

    fun selectRecurrence(option: RecurrenceOption) {
        _uiState.update { state ->
            val days = if (option == RecurrenceOption.WEEKLY && state.weeklyDays.isEmpty()) {
                setOf(state.scheduledAt.dayOfWeek)
            } else {
                state.weeklyDays
            }
            state.copy(recurrenceOption = option, weeklyDays = days)
        }
    }

    fun toggleWeeklyDay(day: DayOfWeek) {
        _uiState.update { state ->
            val updated = if (day in state.weeklyDays) {
                if (state.weeklyDays.size > 1) state.weeklyDays - day else state.weeklyDays
            } else {
                state.weeklyDays + day
            }
            state.copy(weeklyDays = updated)
        }
    }

    fun setAskBeforeSend(ask: Boolean) {
        _uiState.update { it.copy(askBeforeSend = ask) }
    }

    fun save() {
        val state = _uiState.value
        if (state.isSaving) return

        // If user typed a valid recipient and forgot to tap "Add", include it smoothly.
        val pendingRecipient = state.recipientInput.trim()
        val combinedRecipients = if (pendingRecipient.isNotEmpty()) {
            val candidate = Recipient(pendingRecipient)
            val candidateKey = resolveComposeRecipients.recipientDedupKey(candidate)
            val alreadyPresent = state.resolvedRecipients.any {
                resolveComposeRecipients.recipientDedupKey(it) == candidateKey
            }
            if (validateMessage.isValidRecipient(state.platform, candidate) && !alreadyPresent) {
                state.resolvedRecipients + candidate
            } else {
                state.resolvedRecipients
            }
        } else {
            state.resolvedRecipients
        }

        val draft = MessageDraft(
            id = state.editingId,
            platform = state.platform,
            recipients = combinedRecipients,
            text = state.text,
            scheduledAt = state.scheduledAt,
            zoneId = state.zoneId,
            recurrence = state.toRecurrence(),
            askBeforeSend = state.askBeforeSend,
            sourceEventKey = state.sourceEventKey,
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            when (val result = saveScheduledMessage(draft)) {
                is SaveResult.Success -> _events.emit(ComposeEvent.Saved(result.id))
                is SaveResult.Invalid -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        validationErrors = result.errors,
                    )
                }
            }
        }
    }

    private fun ComposeUiState.toRecurrence(): Recurrence = when (recurrenceOption) {
        RecurrenceOption.NONE -> Recurrence.None
        RecurrenceOption.DAILY -> Recurrence.Daily
        RecurrenceOption.WEEKLY -> Recurrence.Weekly(weeklyDays.ifEmpty { setOf(scheduledAt.dayOfWeek) })
        RecurrenceOption.MONTHLY -> Recurrence.Monthly
        RecurrenceOption.YEARLY -> Recurrence.Yearly
    }

    private fun Recurrence.toOption(defaultDay: DayOfWeek): Pair<RecurrenceOption, Set<DayOfWeek>> = when (this) {
        Recurrence.None -> RecurrenceOption.NONE to setOf(defaultDay)
        Recurrence.Daily -> RecurrenceOption.DAILY to setOf(defaultDay)
        is Recurrence.Weekly -> RecurrenceOption.WEEKLY to days
        Recurrence.Monthly -> RecurrenceOption.MONTHLY to setOf(defaultDay)
        Recurrence.Yearly -> RecurrenceOption.YEARLY to setOf(defaultDay)
    }
}
