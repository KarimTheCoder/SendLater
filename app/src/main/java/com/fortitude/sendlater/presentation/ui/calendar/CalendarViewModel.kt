package com.fortitude.sendlater.presentation.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fortitude.sendlater.domain.gateway.CalendarPreferences
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.model.CalendarViewMode
import com.fortitude.sendlater.domain.model.GroupSuggestion
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.ImportantDate
import com.fortitude.sendlater.domain.model.OccasionType
import com.fortitude.sendlater.domain.model.PersonWithGroups
import com.fortitude.sendlater.domain.model.PhoneOption
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.model.RelationshipOverride
import com.fortitude.sendlater.domain.model.UpcomingImportantDate
import com.fortitude.sendlater.domain.repository.HiddenDatesRepository
import com.fortitude.sendlater.domain.repository.ImportantDatesRepository
import com.fortitude.sendlater.domain.repository.RelationshipRepository
import com.fortitude.sendlater.domain.scheduler.CalendarReminderScheduler
import com.fortitude.sendlater.domain.time.TimeProvider
import com.fortitude.sendlater.domain.usecase.AcceptGroupSuggestion
import com.fortitude.sendlater.domain.usecase.BuildUpcomingImportantDates
import com.fortitude.sendlater.domain.usecase.DismissGroupSuggestion
import com.fortitude.sendlater.domain.usecase.ManageHiddenDates
import com.fortitude.sendlater.domain.usecase.ObserveGroupsWithMembers
import com.fortitude.sendlater.domain.usecase.ObservePeopleWithGroups
import com.fortitude.sendlater.domain.usecase.ObserveScheduledMessages
import com.fortitude.sendlater.domain.usecase.SetRelationshipOverride
import com.fortitude.sendlater.domain.usecase.nextDailyReminderInstant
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

enum class CalendarFilter {
    ALL,
    HOLIDAYS,
    PERSONAL,
}

data class ComposePrefill(
    val eventKey: String,
    val recipientAddress: String?,
    val recipientName: String?,
    val dateIso: String,
    val occasion: OccasionType,
    val personName: String,
    val relationship: Relationship? = null,
)

sealed interface CalendarEvent {
    data class OpenCompose(val prefill: ComposePrefill) : CalendarEvent
}

private data class CalendarRelationContext(
    val peopleWithGroups: List<PersonWithGroups>,
    val groupsWithMembers: List<GroupWithMembers>,
    val overrides: List<RelationshipOverride>,
    val dismissed: Set<String>,
)

private data class CalendarControls(
    val isRefreshing: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val hasCalendarPermission: Boolean = false,
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate? = null,
    val selectedFilter: CalendarFilter = CalendarFilter.ALL,
    val showHidden: Boolean = false,
    val pendingPhonePickerEvent: UpcomingImportantDate? = null,
    val pendingRelationshipItem: UpcomingImportantDate? = null,
    val pendingScheduledPickerItem: UpcomingImportantDate? = null,
)

data class CalendarDayMarker(
    val hasUnscheduled: Boolean = false,
    val hasScheduled: Boolean = false,
    val hasHoliday: Boolean = false,
)

data class CalendarUiState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val viewMode: CalendarViewMode = CalendarViewMode.HORIZONTAL_DAY,
    val hasContactsPermission: Boolean = false,
    val hasCalendarPermission: Boolean = false,
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate? = null,
    val selectedFilter: CalendarFilter = CalendarFilter.ALL,
    val showHidden: Boolean = false,
    val dayMarkers: Map<Int, CalendarDayMarker> = emptyMap(),
    val dateMarkers: Map<LocalDate, CalendarDayMarker> = emptyMap(),
    val upcomingHolidays: List<UpcomingImportantDate> = emptyList(),
    val totalHolidayCount: Int = 0,
    val visibleEvents: List<UpcomingImportantDate> = emptyList(),
    val hiddenCount: Int = 0,
    val pendingPhonePickerEvent: UpcomingImportantDate? = null,
    val pendingRelationshipItem: UpcomingImportantDate? = null,
    val pendingScheduledPickerItem: UpcomingImportantDate? = null,
) {
    val hasAnyPermission: Boolean get() = hasContactsPermission || hasCalendarPermission
}

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val importantDatesRepository: ImportantDatesRepository,
    hiddenDatesRepository: HiddenDatesRepository,
    observeScheduledMessages: ObserveScheduledMessages,
    observePeopleWithGroups: ObservePeopleWithGroups,
    observeGroupsWithMembers: ObserveGroupsWithMembers,
    relationshipRepository: RelationshipRepository,
    private val buildUpcoming: BuildUpcomingImportantDates,
    private val manageHiddenDates: ManageHiddenDates,
    private val setRelationshipOverride: SetRelationshipOverride,
    private val acceptGroupSuggestion: AcceptGroupSuggestion,
    private val dismissGroupSuggestion: DismissGroupSuggestion,
    private val capabilities: SystemCapabilities,
    private val calendarPreferences: CalendarPreferences,
    private val reminderScheduler: CalendarReminderScheduler,
    private val time: TimeProvider,
) : ViewModel() {

    private val deviceDates = MutableStateFlow<List<ImportantDate>>(emptyList())
    private val controls = MutableStateFlow(initialControls())
    private val viewControls = combine(
        controls,
        calendarPreferences.observeCalendarViewMode(),
        ::Pair,
    )

    private val _events = MutableSharedFlow<CalendarEvent>()
    val events: SharedFlow<CalendarEvent> = _events.asSharedFlow()

    private val relationContext = combine(
        observePeopleWithGroups(),
        observeGroupsWithMembers(),
        relationshipRepository.observeOverrides(),
        relationshipRepository.observeDismissedSuggestions(),
        ::CalendarRelationContext,
    )

    val uiState: StateFlow<CalendarUiState> = combine(
        observeScheduledMessages(),
        hiddenDatesRepository.observeAll(),
        deviceDates,
        relationContext,
        viewControls,
    ) { messages, hiddenRules, dates, relCtx, (ctrl, viewMode) ->
        val today = time.now().atZone(time.zone()).toLocalDate()
        val allUpcoming = buildUpcoming(
            dates = dates,
            scheduledMessages = messages,
            hiddenRules = hiddenRules,
            today = today,
            peopleWithGroups = relCtx.peopleWithGroups,
            groupsWithMembers = relCtx.groupsWithMembers,
            relationshipOverrides = relCtx.overrides,
            dismissedSuggestions = relCtx.dismissed,
        )
        val hiddenCount = allUpcoming.count { it.isHidden }
        val nonFiltered = if (ctrl.showHidden) allUpcoming else allUpcoming.filterNot { it.isHidden }
        val totalHolidayCount = nonFiltered.count { it.isHoliday }
        val upcomingHolidays = if (ctrl.selectedFilter == CalendarFilter.ALL && ctrl.selectedDate == null) {
            nonFiltered
                .filter { it.isHoliday && it.daysUntil in 0L..UPCOMING_HOLIDAY_WINDOW_DAYS }
                .take(MAX_UPCOMING_HOLIDAYS_BANNER)
        } else {
            emptyList()
        }
        val filterApplied = when (ctrl.selectedFilter) {
            CalendarFilter.ALL -> nonFiltered
            CalendarFilter.HOLIDAYS -> nonFiltered.filter { it.isHoliday }
            CalendarFilter.PERSONAL -> nonFiltered.filterNot { it.isHoliday }
        }

        val markers = computeMonthMarkers(filterApplied, ctrl.selectedMonth)
        val dateMarkers = computeDateMarkers(
            events = filterApplied,
            startDate = today.minusDays(STRIP_DAYS_BEFORE),
            endDate = today.plusDays(STRIP_DAYS_AFTER),
        )
        val filtered = ctrl.selectedDate?.let { picked ->
            val pickedYm = YearMonth.from(picked)
            filterApplied.filter { item ->
                if (item.date.exactDate != null) {
                    item.nextOccurrence == picked
                } else {
                    item.date.month == picked.monthValue &&
                        minOf(item.date.dayOfMonth, pickedYm.lengthOfMonth()) == picked.dayOfMonth
                }
            }
        } ?: filterApplied

        CalendarUiState(
            isLoading = !ctrl.hasLoadedOnce && ctrl.isRefreshing,
            today = today,
            viewMode = viewMode,
            hasContactsPermission = ctrl.hasContactsPermission,
            hasCalendarPermission = ctrl.hasCalendarPermission,
            selectedMonth = ctrl.selectedMonth,
            selectedDate = ctrl.selectedDate,
            selectedFilter = ctrl.selectedFilter,
            showHidden = ctrl.showHidden,
            dayMarkers = markers,
            dateMarkers = dateMarkers,
            upcomingHolidays = upcomingHolidays,
            totalHolidayCount = totalHolidayCount,
            visibleEvents = filtered,
            hiddenCount = hiddenCount,
            pendingPhonePickerEvent = ctrl.pendingPhonePickerEvent,
            pendingRelationshipItem = ctrl.pendingRelationshipItem,
            pendingScheduledPickerItem = ctrl.pendingScheduledPickerItem,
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
            if ((contactsGranted || calendarGranted) && calendarPreferences.isAnyReminderEnabled()) {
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

    fun setVisibleMonth(month: YearMonth) {
        controls.update { ctrl ->
            if (ctrl.selectedMonth == month) ctrl else ctrl.copy(selectedMonth = month)
        }
    }

    fun setViewMode(mode: CalendarViewMode) {
        viewModelScope.launch {
            calendarPreferences.setCalendarViewMode(mode)
        }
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

    fun selectFilter(filter: CalendarFilter) {
        controls.update { it.copy(selectedFilter = filter) }
    }

    fun openScheduledPicker(item: UpcomingImportantDate) {
        controls.update { it.copy(pendingScheduledPickerItem = item) }
    }

    fun dismissScheduledPicker() {
        controls.update { it.copy(pendingScheduledPickerItem = null) }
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

    fun openRelationshipPicker(item: UpcomingImportantDate) {
        controls.update { it.copy(pendingRelationshipItem = item) }
    }

    fun dismissRelationshipPicker() {
        controls.update { it.copy(pendingRelationshipItem = null) }
    }

    fun selectRelationship(item: UpcomingImportantDate, relationship: Relationship?) {
        controls.update { it.copy(pendingRelationshipItem = null) }
        viewModelScope.launch {
            setRelationshipOverride(
                personName = item.date.personName,
                relationship = relationship,
                phoneNumbers = item.date.phoneOptions.map { it.number },
            )
        }
    }

    fun acceptSuggestion(suggestion: GroupSuggestion) {
        viewModelScope.launch {
            acceptGroupSuggestion(suggestion)
        }
    }

    fun dismissSuggestion(suggestion: GroupSuggestion) {
        viewModelScope.launch {
            dismissGroupSuggestion(suggestion.suggestionKey)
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
                        relationship = item.relationship,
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
            val day = if (item.date.exactDate != null) {
                if (item.nextOccurrence.year != month.year || item.nextOccurrence.monthValue != month.monthValue) {
                    continue
                }
                item.nextOccurrence.dayOfMonth
            } else {
                if (item.date.month != month.monthValue) continue
                minOf(item.date.dayOfMonth, month.lengthOfMonth())
            }
            val prev = result[day]
            result[day] = CalendarDayMarker(
                hasUnscheduled = (prev?.hasUnscheduled == true) || (!item.isHoliday && !item.isScheduled),
                hasScheduled = (prev?.hasScheduled == true) || (!item.isHoliday && item.isScheduled),
                hasHoliday = (prev?.hasHoliday == true) || item.isHoliday,
            )
        }
        return result
    }

    private fun computeDateMarkers(
        events: List<UpcomingImportantDate>,
        startDate: LocalDate,
        endDate: LocalDate,
    ): Map<LocalDate, CalendarDayMarker> {
        val result = hashMapOf<LocalDate, CalendarDayMarker>()
        for (item in events) {
            if (item.date.exactDate != null) {
                val occ = item.nextOccurrence
                if (!occ.isBefore(startDate) && !occ.isAfter(endDate)) {
                    mergeDateMarker(result, occ, item)
                }
            } else {
                for (year in startDate.year..endDate.year) {
                    val maxDay = YearMonth.of(year, item.date.month).lengthOfMonth()
                    val candidate = LocalDate.of(year, item.date.month, minOf(item.date.dayOfMonth, maxDay))
                    if (!candidate.isBefore(startDate) && !candidate.isAfter(endDate)) {
                        mergeDateMarker(result, candidate, item)
                    }
                }
            }
        }
        return result
    }

    private fun mergeDateMarker(
        result: MutableMap<LocalDate, CalendarDayMarker>,
        date: LocalDate,
        item: UpcomingImportantDate,
    ) {
        val prev = result[date]
        result[date] = CalendarDayMarker(
            hasUnscheduled = (prev?.hasUnscheduled == true) || (!item.isHoliday && !item.isScheduled),
            hasScheduled = (prev?.hasScheduled == true) || (!item.isHoliday && item.isScheduled),
            hasHoliday = (prev?.hasHoliday == true) || item.isHoliday,
        )
    }

    companion object {
        const val STRIP_DAYS_BEFORE = 14L
        const val STRIP_DAYS_AFTER = 365L
        private const val UPCOMING_HOLIDAY_WINDOW_DAYS = 60L
        private const val MAX_UPCOMING_HOLIDAYS_BANNER = 3
    }
}
