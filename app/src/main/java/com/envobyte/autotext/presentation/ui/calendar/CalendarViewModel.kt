package com.envobyte.autotext.presentation.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.envobyte.autotext.domain.gateway.CalendarPreferences
import com.envobyte.autotext.domain.gateway.SystemCapabilities
import com.envobyte.autotext.domain.model.ImportantDate
import com.envobyte.autotext.domain.model.OccasionType
import com.envobyte.autotext.domain.model.PhoneOption
import com.envobyte.autotext.domain.model.UpcomingImportantDate
import com.envobyte.autotext.domain.repository.HiddenDatesRepository
import com.envobyte.autotext.domain.repository.ImportantDatesRepository
import com.envobyte.autotext.domain.scheduler.CalendarReminderScheduler
import com.envobyte.autotext.domain.time.TimeProvider
import com.envobyte.autotext.domain.usecase.BuildUpcomingImportantDates
import com.envobyte.autotext.domain.usecase.ManageHiddenDates
import com.envobyte.autotext.domain.usecase.ObserveScheduledMessages
import com.envobyte.autotext.domain.usecase.nextDailyReminderInstant
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class ComposePrefill(
    val eventKey: String,
    val recipientAddress: String?,
    val recipientName: String?,
    val dateIso: String,
    val occasion: OccasionType,
    val personName: String,
)

sealed interface CalendarEvent {
    data class OpenCompose(val prefill: ComposePrefill) : CalendarEvent
}

private data class CalendarControls(
    val isRefreshing: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val hasCalendarPermission: Boolean = false,
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate? = null,
    val showHidden: Boolean = false,
    val pendingPhonePickerEvent: UpcomingImportantDate? = null,
)

data class CalendarDayMarker(
    val hasUnscheduled: Boolean,
    val hasScheduled: Boolean,
)

data class CalendarUiState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val hasContactsPermission: Boolean = false,
    val hasCalendarPermission: Boolean = false,
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate? = null,
    val showHidden: Boolean = false,
    val dayMarkers: Map<Int, CalendarDayMarker> = emptyMap(),
    val visibleEvents: List<UpcomingImportantDate> = emptyList(),
    val hiddenCount: Int = 0,
    val pendingPhonePickerEvent: UpcomingImportantDate? = null,
) {
    val hasAnyPermission: Boolean get() = hasContactsPermission || hasCalendarPermission
}

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val importantDatesRepository: ImportantDatesRepository,
    hiddenDatesRepository: HiddenDatesRepository,
    observeScheduledMessages: ObserveScheduledMessages,
    private val buildUpcoming: BuildUpcomingImportantDates,
    private val manageHiddenDates: ManageHiddenDates,
    private val capabilities: SystemCapabilities,
    private val calendarPreferences: CalendarPreferences,
    private val reminderScheduler: CalendarReminderScheduler,
    private val time: TimeProvider,
) : ViewModel() {

    private val deviceDates = MutableStateFlow<List<ImportantDate>>(emptyList())
    private val controls = MutableStateFlow(initialControls())

    private val _events = MutableSharedFlow<CalendarEvent>()
    val events: SharedFlow<CalendarEvent> = _events.asSharedFlow()

    val uiState: StateFlow<CalendarUiState> = combine(
        observeScheduledMessages(),
        hiddenDatesRepository.observeAll(),
        deviceDates,
        controls,
    ) { messages, hiddenRules, dates, ctrl ->
        val today = time.now().atZone(time.zone()).toLocalDate()
        val allUpcoming = buildUpcoming(
            dates = dates,
            scheduledMessages = messages,
            hiddenRules = hiddenRules,
            today = today,
        )
        val hiddenCount = allUpcoming.count { it.isHidden }
        val nonFiltered = if (ctrl.showHidden) allUpcoming else allUpcoming.filterNot { it.isHidden }

        val markers = computeMonthMarkers(nonFiltered, ctrl.selectedMonth)
        val filtered = ctrl.selectedDate?.let { picked ->
            val pickedYm = YearMonth.from(picked)
            nonFiltered.filter { item ->
                item.date.month == picked.monthValue &&
                    minOf(item.date.dayOfMonth, pickedYm.lengthOfMonth()) == picked.dayOfMonth
            }
        } ?: nonFiltered

        CalendarUiState(
            isLoading = !ctrl.hasLoadedOnce && ctrl.isRefreshing,
            today = today,
            hasContactsPermission = ctrl.hasContactsPermission,
            hasCalendarPermission = ctrl.hasCalendarPermission,
            selectedMonth = ctrl.selectedMonth,
            selectedDate = ctrl.selectedDate,
            showHidden = ctrl.showHidden,
            dayMarkers = markers,
            visibleEvents = filtered,
            hiddenCount = hiddenCount,
            pendingPhonePickerEvent = ctrl.pendingPhonePickerEvent,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalendarUiState(
            today = time.now().atZone(time.zone()).toLocalDate(),
            selectedMonth = YearMonth.from(time.now().atZone(time.zone()).toLocalDate()),
        ),
    )

    init {
        refresh()
    }

    private fun initialControls(): CalendarControls {
        val today = time.now().atZone(time.zone()).toLocalDate()
        return CalendarControls(
            hasContactsPermission = capabilities.hasContactsPermission(),
            hasCalendarPermission = capabilities.hasCalendarPermission(),
            selectedMonth = YearMonth.from(today),
        )
    }

    fun refresh() {
        val contactsGranted = capabilities.hasContactsPermission()
        val calendarGranted = capabilities.hasCalendarPermission()
        controls.update {
            it.copy(
                isRefreshing = true,
                hasContactsPermission = contactsGranted,
                hasCalendarPermission = calendarGranted,
            )
        }
        viewModelScope.launch {
            val loaded = if (contactsGranted || calendarGranted) {
                importantDatesRepository.fetchDeviceImportantDates()
            } else {
                emptyList()
            }
            if ((contactsGranted || calendarGranted) && calendarPreferences.isRemindersEnabled()) {
                reminderScheduler.scheduleDailyCheck(nextDailyReminderInstant(time.now(), time.zone()))
            }
            deviceDates.value = loaded
            controls.update {
                it.copy(
                    isRefreshing = false,
                    hasLoadedOnce = true,
                    hasContactsPermission = contactsGranted,
                    hasCalendarPermission = calendarGranted,
                )
            }
        }
    }

    fun previousMonth() {
        controls.update { it.copy(selectedMonth = it.selectedMonth.minusMonths(1)) }
    }

    fun nextMonth() {
        controls.update { it.copy(selectedMonth = it.selectedMonth.plusMonths(1)) }
    }

    fun jumpToToday() {
        val today = time.now().atZone(time.zone()).toLocalDate()
        controls.update {
            it.copy(
                selectedMonth = YearMonth.from(today),
                selectedDate = null,
            )
        }
    }

    fun selectDate(date: LocalDate?) {
        controls.update { ctrl ->
            val next = if (date == ctrl.selectedDate) null else date
            val month = next?.let(YearMonth::from) ?: ctrl.selectedMonth
            ctrl.copy(selectedDate = next, selectedMonth = month)
        }
    }

    fun toggleShowHidden() {
        controls.update { it.copy(showHidden = !it.showHidden) }
    }

    fun onScheduleClick(item: UpcomingImportantDate) {
        val phones = item.date.phoneOptions
        if (phones.size > 1) {
            controls.update { it.copy(pendingPhonePickerEvent = item) }
            return
        }
        val singlePhone = phones.firstOrNull()
        emitOpenCompose(item, singlePhone)
    }

    fun onPhoneSelected(item: UpcomingImportantDate, phone: PhoneOption?) {
        controls.update { it.copy(pendingPhonePickerEvent = null) }
        emitOpenCompose(item, phone)
    }

    fun dismissPhonePicker() {
        controls.update { it.copy(pendingPhonePickerEvent = null) }
    }

    fun hideForYear(item: UpcomingImportantDate) {
        viewModelScope.launch {
            manageHiddenDates.hideForYear(item.date.eventKey, item.nextOccurrence.year)
        }
    }

    fun ignorePermanently(item: UpcomingImportantDate) {
        viewModelScope.launch {
            manageHiddenDates.ignorePermanently(item.date.eventKey)
        }
    }

    fun unhide(eventKey: String) {
        viewModelScope.launch {
            manageHiddenDates.unhide(eventKey)
        }
    }

    private fun emitOpenCompose(item: UpcomingImportantDate, phone: PhoneOption?) {
        viewModelScope.launch {
            _events.emit(
                CalendarEvent.OpenCompose(
                    ComposePrefill(
                        eventKey = item.date.eventKey,
                        recipientAddress = phone?.number,
                        recipientName = if (phone != null) item.date.personName else null,
                        dateIso = item.nextOccurrence.toString(),
                        occasion = item.date.occasion,
                        personName = item.date.personName,
                    ),
                ),
            )
        }
    }

    private fun computeMonthMarkers(
        events: List<UpcomingImportantDate>,
        month: YearMonth,
    ): Map<Int, CalendarDayMarker> {
        val result = hashMapOf<Int, CalendarDayMarker>()
        for (item in events) {
            if (item.date.month != month.monthValue) continue
            val day = minOf(item.date.dayOfMonth, month.lengthOfMonth())
            val prev = result[day]
            result[day] = CalendarDayMarker(
                hasUnscheduled = (prev?.hasUnscheduled == true) || !item.isScheduled,
                hasScheduled = (prev?.hasScheduled == true) || item.isScheduled,
            )
        }
        return result
    }
}
