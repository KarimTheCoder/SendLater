package com.envobyte.autotext.presentation.ui.compose

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.envobyte.autotext.domain.gateway.SystemCapabilities
import com.envobyte.autotext.domain.model.ImportantDateTemplates
import com.envobyte.autotext.domain.model.MessageDraft
import com.envobyte.autotext.domain.model.MessageTemplate
import com.envobyte.autotext.domain.model.OccasionType
import com.envobyte.autotext.domain.model.Platform
import com.envobyte.autotext.domain.model.Recipient
import com.envobyte.autotext.domain.model.Recurrence
import com.envobyte.autotext.domain.model.Relationship
import com.envobyte.autotext.domain.model.ValidationError
import com.envobyte.autotext.domain.time.TimeProvider
import com.envobyte.autotext.domain.usecase.GetScheduledMessage
import com.envobyte.autotext.domain.usecase.SaveResult
import com.envobyte.autotext.domain.usecase.SaveScheduledMessage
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

sealed interface ComposeEvent {
    data class Saved(val id: Long) : ComposeEvent
}

data class ComposeUiState(
    val editingId: Long? = null,
    val isLoaded: Boolean = false,
    val platform: Platform = Platform.WHATSAPP,
    val installedPlatforms: Set<Platform> = emptySet(),
    val recipients: List<Recipient> = emptyList(),
    val recipientInput: String = "",
    val recipientInputInvalid: Boolean = false,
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
                    _uiState.update {
                        it.copy(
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
            scheduledAt = defaultTime,
            zoneId = zone,
            weeklyDays = setOf(defaultTime.dayOfWeek),
        )
    }

    fun selectPlatform(platform: Platform) {
        _uiState.update {
            it.copy(
                platform = platform,
                recipientInputInvalid = false,
                validationErrors = it.validationErrors - ValidationError.INVALID_RECIPIENT,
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
        _uiState.update { state ->
            val exists = state.recipients.any { it.address.equals(recipient.address, ignoreCase = true) }
            if (exists) {
                state
            } else {
                state.copy(
                    recipients = state.recipients + recipient,
                    validationErrors = state.validationErrors - ValidationError.NO_RECIPIENTS - ValidationError.INVALID_RECIPIENT,
                )
            }
        }
    }

    fun removeRecipient(recipient: Recipient) {
        _uiState.update { state ->
            state.copy(recipients = state.recipients.filterNot { it == recipient })
        }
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
            if (validateMessage.isValidRecipient(state.platform, candidate) &&
                state.recipients.none { it.address.equals(candidate.address, ignoreCase = true) }
            ) {
                state.recipients + candidate
            } else {
                state.recipients
            }
        } else {
            state.recipients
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
                        recipients = combinedRecipients,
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
