package com.fortitude.sendlater.presentation.ui.compose

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.ImportantDateTemplates
import com.fortitude.sendlater.domain.model.MessageDraft
import com.fortitude.sendlater.domain.model.MessageTemplate
import com.fortitude.sendlater.domain.model.OccasionType
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.model.ValidationError
import com.fortitude.sendlater.domain.time.TimeProvider
import com.fortitude.sendlater.domain.usecase.GetScheduledMessage
import com.fortitude.sendlater.domain.usecase.ObserveGroupsWithMembers
import com.fortitude.sendlater.domain.usecase.ObservePeopleWithGroups
import com.fortitude.sendlater.domain.usecase.ResolveComposeRecipients
import com.fortitude.sendlater.domain.usecase.ResolvedIndividualRecipient
import com.fortitude.sendlater.domain.usecase.ResolvedSelectedPerson
import com.fortitude.sendlater.domain.usecase.SaveResult
import com.fortitude.sendlater.domain.usecase.SaveScheduledMessage
import com.fortitude.sendlater.domain.usecase.SelectedGroupSummary
import com.fortitude.sendlater.presentation.ui.recipients.RecipientSelection
import com.fortitude.sendlater.presentation.ui.recipients.RecipientSelectionHandoff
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

sealed interface ComposeEvent {
    data class Saved(val id: Long) : ComposeEvent
}

data class ComposeUiState(
    val editingId: Long? = null,
    val isLoaded: Boolean = false,
    val platform: Platform = Platform.WHATSAPP,
    val installedPlatforms: Set<Platform> = emptySet(),
    val recipients: List<Recipient> = emptyList(),
    val selectedPersonIds: List<Long> = emptyList(),
    val availableGroups: List<GroupWithMembers> = emptyList(),
    val savedPeople: List<Person> = emptyList(),
    val selectedGroupIds: List<Long> = emptyList(),
    val excludedMembersByGroup: Map<Long, Set<Long>> = emptyMap(),
    val selectedGroupSummaries: List<SelectedGroupSummary> = emptyList(),
    val resolvedIndividuals: List<ResolvedIndividualRecipient> = emptyList(),
    val resolvedPeople: List<ResolvedSelectedPerson> = emptyList(),
    val resolvedRecipients: List<Recipient> = emptyList(),
    val skippedGroupMemberCount: Int = 0,
    val incompatibleDirectCount: Int = 0,
    val totalSkippedCount: Int = 0,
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
) {
    val hasAnySelection: Boolean
        get() = recipients.isNotEmpty() || selectedPersonIds.isNotEmpty() || selectedGroupIds.isNotEmpty()
}

@HiltViewModel
class ComposeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getScheduledMessage: GetScheduledMessage,
    private val saveScheduledMessage: SaveScheduledMessage,
    observeGroupsWithMembers: ObserveGroupsWithMembers,
    observePeopleWithGroups: ObservePeopleWithGroups,
    private val resolveComposeRecipients: ResolveComposeRecipients,
    private val capabilities: SystemCapabilities,
    private val time: TimeProvider,
    private val handoff: RecipientSelectionHandoff = RecipientSelectionHandoff(),
) : ViewModel() {

    private val messageId: Long = savedStateHandle.get<Long>("messageId") ?: -1L
    private val duplicate: Boolean = savedStateHandle.get<Boolean>("duplicate") ?: false
    private val fromPicker: Boolean = savedStateHandle.get<Boolean>("fromPicker") ?: false
    private val prefillEventKey: String = savedStateHandle.get<String>("eventKey").orEmpty()
    private val prefillAddress: String = savedStateHandle.get<String>("recipientAddress").orEmpty()
    private val prefillName: String = savedStateHandle.get<String>("recipientName").orEmpty()
    private val prefillDateIso: String = savedStateHandle.get<String>("dateIso").orEmpty()
    private val prefillOccasionRaw: String = savedStateHandle.get<String>("occasion").orEmpty()
    private val prefillPersonName: String = savedStateHandle.get<String>("personName").orEmpty()
    private val prefillRelationshipRaw: String = savedStateHandle.get<String>("relationship").orEmpty()

    private var userSelectedPlatform = false
    private var pendingSmartPlatform = false
    private var groupsLoaded = false
    private var peopleLoaded = false

    private val _uiState = MutableStateFlow(initialState())
    val uiState: StateFlow<ComposeUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ComposeEvent>()
    val events: SharedFlow<ComposeEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            observeGroupsWithMembers().collect { groups ->
                groupsLoaded = true
                val validIds = groups.mapTo(hashSetOf()) { it.group.id }
                _uiState.update { state ->
                    val prunedIds = state.selectedGroupIds.filter { it in validIds }
                    val prunedExcluded = state.excludedMembersByGroup.filterKeys { it in validIds }
                    val updated = state.copy(
                        availableGroups = groups,
                        selectedGroupIds = prunedIds,
                        excludedMembersByGroup = prunedExcluded,
                    )
                    recomputeRecipients(maybeApplySmartPlatform(updated))
                }
            }
        }
        viewModelScope.launch {
            observePeopleWithGroups().collect { peopleWithGroups ->
                peopleLoaded = true
                val people = peopleWithGroups.map { it.person }
                val validPersonIds = people.mapTo(hashSetOf()) { it.id }
                _uiState.update { state ->
                    val prunedPersonIds = state.selectedPersonIds.filter { it in validPersonIds }
                    val updated = state.copy(
                        savedPeople = people,
                        selectedPersonIds = prunedPersonIds,
                    )
                    recomputeRecipients(maybeApplySmartPlatform(updated))
                }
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

        if (fromPicker && messageId <= 0L) {
            val selection = handoff.consumeInitialForCompose() ?: RecipientSelection()
            val defaultTime = nowLocal.plusMinutes(15)
            val needsDeferredSmartPlatform =
                selection.selectedPersonIds.isNotEmpty() || selection.selectedGroupIds.isNotEmpty()
            pendingSmartPlatform = needsDeferredSmartPlatform
            val resolvedPlatform = if (!needsDeferredSmartPlatform && selection.directRecipients.isNotEmpty()) {
                resolveComposeRecipients.suggestPlatform(
                    installedPlatforms = installed,
                    individualRecipients = selection.directRecipients,
                    selectedPeople = emptyList(),
                    selectedGroups = emptyList(),
                )
            } else {
                defaultPlatform
            }
            return recomputeRecipients(
                ComposeUiState(
                    isLoaded = true,
                    platform = resolvedPlatform,
                    installedPlatforms = installed,
                    recipients = selection.directRecipients,
                    selectedPersonIds = selection.selectedPersonIds,
                    selectedGroupIds = selection.selectedGroupIds,
                    scheduledAt = defaultTime,
                    zoneId = zone,
                    weeklyDays = setOf(defaultTime.dayOfWeek),
                ),
            )
        }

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
            return recomputeRecipients(
                ComposeUiState(
                    isLoaded = true,
                    platform = defaultPlatform,
                    installedPlatforms = installed,
                    recipients = recipients,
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
                ),
            )
        }

        val defaultTime = nowLocal.plusMinutes(15)
        return ComposeUiState(
            isLoaded = messageId <= 0L,
            platform = defaultPlatform,
            installedPlatforms = installed,
            scheduledAt = defaultTime,
            zoneId = zone,
            weeklyDays = setOf(defaultTime.dayOfWeek),
        )
    }

    private fun maybeApplySmartPlatform(state: ComposeUiState): ComposeUiState {
        if (!pendingSmartPlatform || userSelectedPlatform || !groupsLoaded || !peopleLoaded) {
            return state
        }
        pendingSmartPlatform = false
        val groupsById = state.availableGroups.associateBy { it.group.id }
        val peopleById = state.savedPeople.associateBy { it.id }
        val suggested = resolveComposeRecipients.suggestPlatform(
            installedPlatforms = state.installedPlatforms,
            individualRecipients = state.recipients,
            selectedPeople = state.selectedPersonIds.mapNotNull { peopleById[it] },
            selectedGroups = state.selectedGroupIds.mapNotNull { groupsById[it] },
        )
        return state.copy(platform = suggested)
    }

    fun selectPlatform(platform: Platform) {
        userSelectedPlatform = true
        pendingSmartPlatform = false
        _uiState.update { state ->
            recomputeRecipients(
                state.copy(
                    platform = platform,
                    validationErrors = state.validationErrors - ValidationError.INVALID_RECIPIENT - ValidationError.NO_RECIPIENTS,
                ),
            )
        }
    }

    fun stageCurrentSelectionForEdit() {
        val state = _uiState.value
        handoff.putInitialForEdit(
            RecipientSelection(
                directRecipients = state.recipients,
                selectedPersonIds = state.selectedPersonIds,
                selectedGroupIds = state.selectedGroupIds,
            ),
        )
    }

    fun applyRecipientSelection(selection: RecipientSelection) {
        _uiState.update { state ->
            val previouslySelectedGroups = state.selectedGroupIds.toSet()
            val newlyAddedGroupIds = selection.selectedGroupIds.filter { it !in previouslySelectedGroups }
            val validGroupIds = state.availableGroups.mapTo(hashSetOf()) { it.group.id }
            val validPersonIds = state.savedPeople.mapTo(hashSetOf()) { it.id }
            val cleanGroupIds = if (state.availableGroups.isEmpty()) {
                selection.selectedGroupIds
            } else {
                selection.selectedGroupIds.filter { it in validGroupIds }
            }
            val cleanPersonIds = if (state.savedPeople.isEmpty()) {
                selection.selectedPersonIds
            } else {
                selection.selectedPersonIds.filter { it in validPersonIds }
            }
            val nextState = recomputeRecipients(
                state.copy(
                    recipients = deduplicateRecipients(selection.directRecipients),
                    selectedPersonIds = cleanPersonIds.distinct(),
                    selectedGroupIds = cleanGroupIds.distinct(),
                    excludedMembersByGroup = state.excludedMembersByGroup.filterKeys { it in cleanGroupIds },
                    validationErrors = state.validationErrors - ValidationError.NO_RECIPIENTS - ValidationError.INVALID_RECIPIENT,
                ),
            )
            maybeAdaptToneForAddedGroups(nextState, newlyAddedGroupIds)
        }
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

    fun removeSelectedPerson(personId: Long) {
        _uiState.update { state ->
            recomputeRecipients(
                state.copy(selectedPersonIds = state.selectedPersonIds.filterNot { it == personId }),
            )
        }
    }

    fun applySelectedGroups(groupIds: List<Long>) {
        _uiState.update { state ->
            val previouslySelected = state.selectedGroupIds.toSet()
            val newlyAddedIds = groupIds.filter { it !in previouslySelected }
            val nextState = recomputeRecipients(
                state.copy(
                    selectedGroupIds = groupIds,
                    excludedMembersByGroup = state.excludedMembersByGroup.filterKeys { it in groupIds },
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

    private fun recomputeRecipients(state: ComposeUiState): ComposeUiState {
        val groupsById = state.availableGroups.associateBy { it.group.id }
        val peopleById = state.savedPeople.associateBy { it.id }
        val selectedGroups = state.selectedGroupIds.mapNotNull { groupsById[it] }
        val selectedPeople = state.selectedPersonIds.mapNotNull { peopleById[it] }
        val resolved = resolveComposeRecipients(
            platform = state.platform,
            individualRecipients = state.recipients,
            selectedGroups = selectedGroups,
            excludedMemberIdsByGroup = state.excludedMembersByGroup,
            selectedPeople = selectedPeople,
        )
        return state.copy(
            selectedGroupSummaries = resolved.groupSummaries,
            resolvedIndividuals = resolved.resolvedIndividuals,
            resolvedPeople = resolved.resolvedPeople,
            resolvedRecipients = resolved.recipients,
            skippedGroupMemberCount = resolved.skippedIncompatibleCount,
            incompatibleDirectCount = resolved.incompatibleDirectCount,
            totalSkippedCount = resolved.totalSkippedCount,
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

        val draft = MessageDraft(
            id = state.editingId,
            platform = state.platform,
            recipients = state.resolvedRecipients,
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
                is SaveResult.Invalid -> {
                    val mappedErrors = if (ValidationError.NO_RECIPIENTS in result.errors && state.hasAnySelection) {
                        (result.errors - ValidationError.NO_RECIPIENTS) + ValidationError.INVALID_RECIPIENT
                    } else {
                        result.errors
                    }
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            validationErrors = mappedErrors,
                        )
                    }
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
