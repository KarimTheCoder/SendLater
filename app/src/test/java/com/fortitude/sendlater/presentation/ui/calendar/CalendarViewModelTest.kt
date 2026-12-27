package com.fortitude.sendlater.presentation.ui.calendar

import app.cash.turbine.test
import app.cash.turbine.turbineScope
import com.fortitude.sendlater.domain.model.CalendarViewMode
import com.fortitude.sendlater.domain.model.DateSource
import com.fortitude.sendlater.domain.model.DetectedRelationship
import com.fortitude.sendlater.domain.model.ImportantDate
import com.fortitude.sendlater.domain.model.OccasionType
import com.fortitude.sendlater.domain.model.PhoneOption
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.model.RelationshipConfidence
import com.fortitude.sendlater.domain.model.RelationshipSource
import com.fortitude.sendlater.domain.usecase.AcceptGroupSuggestion
import com.fortitude.sendlater.domain.usecase.BuildUpcomingImportantDates
import com.fortitude.sendlater.domain.usecase.DismissGroupSuggestion
import com.fortitude.sendlater.domain.usecase.ManageHiddenDates
import com.fortitude.sendlater.domain.usecase.ObserveGroupsWithMembers
import com.fortitude.sendlater.domain.usecase.ObservePeopleWithGroups
import com.fortitude.sendlater.domain.usecase.ObserveScheduledMessages
import com.fortitude.sendlater.domain.usecase.SetRelationshipOverride
import com.fortitude.sendlater.fakes.FakeCalendarPreferences
import com.fortitude.sendlater.fakes.FakeCalendarReminderScheduler
import com.fortitude.sendlater.fakes.FakeHiddenDatesRepository
import com.fortitude.sendlater.fakes.FakeImportantDatesRepository
import com.fortitude.sendlater.fakes.FakeMessageRepository
import com.fortitude.sendlater.fakes.FakePeopleGroupRepository
import com.fortitude.sendlater.fakes.FakeRelationshipRepository
import com.fortitude.sendlater.fakes.FakeSystemCapabilities
import com.fortitude.sendlater.fakes.FakeTime
import com.fortitude.sendlater.fakes.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class CalendarViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone = ZoneId.of("UTC")
    private val now = LocalDateTime.of(2026, 12, 4, 8, 0).atZone(zone).toInstant()
    private val alex = ImportantDate(
        eventKey = "BIRTHDAY:alex:12-06",
        title = "Alex's Birthday",
        personName = "Alex",
        occasion = OccasionType.BIRTHDAY,
        month = 12,
        dayOfMonth = 6,
        source = DateSource.CONTACTS,
        phoneOptions = listOf(PhoneOption("+15551112222", "Mobile", isPrimary = true)),
    )
    private val saraMultiPhone = ImportantDate(
        eventKey = "ANNIVERSARY:sara:01-15",
        title = "Sara's Anniversary",
        personName = "Sara",
        occasion = OccasionType.ANNIVERSARY,
        month = 1,
        dayOfMonth = 15,
        source = DateSource.CONTACTS,
        phoneOptions = listOf(
            PhoneOption("+15553334444", "Mobile", isPrimary = true),
            PhoneOption("+15556667777", "Work", isPrimary = false),
        ),
    )

    private val datesRepo = FakeImportantDatesRepository(listOf(alex, saraMultiPhone))
    private val hiddenRepo = FakeHiddenDatesRepository()
    private val messageRepo = FakeMessageRepository()
    private val groupRepo = FakePeopleGroupRepository()
    private val relRepo = FakeRelationshipRepository()
    private val prefs = FakeCalendarPreferences(remindersEnabled = true)
    private val scheduler = FakeCalendarReminderScheduler()
    private val capabilities = FakeSystemCapabilities(contactsPermission = true, calendarPermission = true)

    private fun createViewModel() = CalendarViewModel(
        importantDatesRepository = datesRepo,
        hiddenDatesRepository = hiddenRepo,
        observeScheduledMessages = ObserveScheduledMessages(messageRepo),
        observePeopleWithGroups = ObservePeopleWithGroups(groupRepo),
        observeGroupsWithMembers = ObserveGroupsWithMembers(groupRepo),
        relationshipRepository = relRepo,
        buildUpcoming = BuildUpcomingImportantDates(),
        manageHiddenDates = ManageHiddenDates(hiddenRepo),
        setRelationshipOverride = SetRelationshipOverride(relRepo, groupRepo),
        acceptGroupSuggestion = AcceptGroupSuggestion(groupRepo, FakeTime(now, zone)),
        dismissGroupSuggestion = DismissGroupSuggestion(relRepo),
        capabilities = capabilities,
        calendarPreferences = prefs,
        reminderScheduler = scheduler,
        time = FakeTime(now, zone),
    )

    @Test
    fun `loads events, arms daily check, navigates months, and filters by selected date`() = runTest {
        val vm = createViewModel()
        vm.uiState.test {
            val initial = awaitItem()
            assertEquals(2, initial.visibleEvents.size)
            assertEquals(YearMonth.of(2026, 12), initial.selectedMonth)
            assertNotNull(scheduler.scheduledAt)

            vm.selectDate(LocalDate.of(2026, 12, 6))
            val filtered = expectMostRecentItem()
            assertEquals(listOf("Alex"), filtered.visibleEvents.map { it.date.personName })

            vm.nextMonth()
            val jan = expectMostRecentItem()
            assertEquals(YearMonth.of(2027, 1), jan.selectedMonth)
            assertNotNull(jan.dayMarkers[15])
        }
    }

    @Test
    fun `single-phone event opens Compose directly while multi-phone opens picker dialog first`() = runTest {
        val vm = createViewModel()
        turbineScope {
            val events = vm.events.testIn(backgroundScope)
            val uiStates = vm.uiState.testIn(backgroundScope)
            val state = uiStates.awaitItem()
            val alexItem = state.visibleEvents.first { it.date.personName == "Alex" }
            val saraItem = state.visibleEvents.first { it.date.personName == "Sara" }

            vm.onScheduleClick(alexItem)
            val openAlex = events.awaitItem() as CalendarEvent.OpenCompose
            assertEquals("+15551112222", openAlex.prefill.recipientAddress)

            vm.onScheduleClick(saraItem)
            assertNotNull(uiStates.expectMostRecentItem().pendingPhonePickerEvent)

            vm.onPhoneSelected(saraItem, saraMultiPhone.phoneOptions[1])
            assertNull(uiStates.expectMostRecentItem().pendingPhonePickerEvent)
            val openSara = events.awaitItem() as CalendarEvent.OpenCompose
            assertEquals("+15556667777", openSara.prefill.recipientAddress)

            events.cancelAndIgnoreRemainingEvents()
            uiStates.cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `hideForYear and unhide toggle visibility and hiddenCount`() = runTest {
        val vm = createViewModel()
        vm.uiState.test {
            val initial = expectMostRecentItem()
            val alexItem = initial.visibleEvents.first { it.date.personName == "Alex" }

            vm.hideForYear(alexItem)
            val afterHide = expectMostRecentItem()
            assertEquals(1, afterHide.hiddenCount)
            assertEquals(listOf("Sara"), afterHide.visibleEvents.map { it.date.personName })

            vm.toggleShowHidden()
            val withHidden = expectMostRecentItem()
            assertEquals(2, withHidden.visibleEvents.size)
            assertTrue(withHidden.visibleEvents.first { it.date.personName == "Alex" }.isHidden)

            vm.unhide(alexItem.date.eventKey)
            val restored = expectMostRecentItem()
            assertEquals(0, restored.hiddenCount)
        }
    }

    @Test
    fun `relationship override updates item and surfaces group suggestion`() = runTest {
        datesRepo.dates = listOf(
            alex.copy(
                detectedRelationship = DetectedRelationship(
                    Relationship.COLLEAGUE,
                    RelationshipSource.CALENDAR_CUE,
                    RelationshipConfidence.HIGH,
                ),
            ),
        )
        val vm = createViewModel()
        vm.uiState.test {
            val initial = expectMostRecentItem()
            val item = initial.visibleEvents.single()
            assertEquals(Relationship.COLLEAGUE, item.relationship)
            assertEquals("Colleagues", item.groupSuggestion?.targetPreset?.name)

            vm.selectRelationship(item, Relationship.FRIEND)
            val updated = expectMostRecentItem().visibleEvents.single()
            assertEquals(Relationship.FRIEND, updated.relationship)
            assertEquals("Friends", updated.groupSuggestion?.targetPreset?.name)
        }
    }

    @Test
    fun `holiday filters, upcoming banner, exact-date markers, and empty-recipient prefill work end-to-end`() = runTest {
        val christmas = ImportantDate(
            eventKey = "HOLIDAY:christmas day",
            title = "Christmas Day",
            personName = "Christmas Day",
            occasion = OccasionType.HOLIDAY,
            month = 12,
            dayOfMonth = 25,
            source = DateSource.CALENDAR,
            exactDate = LocalDate.of(2026, 12, 25),
        )
        val nextYearEid = ImportantDate(
            eventKey = "HOLIDAY:eid al fitr",
            title = "Eid al-Fitr",
            personName = "Eid al-Fitr",
            occasion = OccasionType.HOLIDAY,
            month = 3,
            dayOfMonth = 10,
            source = DateSource.CALENDAR,
            exactDate = LocalDate.of(2027, 3, 10),
        )
        datesRepo.dates = listOf(alex, christmas, nextYearEid)

        val vm = createViewModel()
        turbineScope {
            val states = vm.uiState.testIn(backgroundScope)
            val events = vm.events.testIn(backgroundScope)

            val allState = states.awaitItem()
            assertEquals(3, allState.visibleEvents.size)
            assertEquals(listOf("Christmas Day"), allState.upcomingHolidays.map { it.date.title })
            assertEquals(2, allState.totalHolidayCount)
            assertTrue(allState.dayMarkers[25]?.hasHoliday == true)
            assertTrue(allState.dayMarkers[6]?.hasUnscheduled == true)

            vm.selectFilter(CalendarFilter.HOLIDAYS)
            val holidaysOnly = states.expectMostRecentItem()
            assertEquals(listOf("Christmas Day", "Eid al-Fitr"), holidaysOnly.visibleEvents.map { it.date.title })
            assertTrue(holidaysOnly.upcomingHolidays.isEmpty())

            vm.selectFilter(CalendarFilter.PERSONAL)
            val personalOnly = states.expectMostRecentItem()
            assertEquals(listOf("Alex"), personalOnly.visibleEvents.map { it.date.personName })
            assertNull(personalOnly.dayMarkers[25])

            vm.selectFilter(CalendarFilter.HOLIDAYS)
            val holidayItem = states.expectMostRecentItem().visibleEvents.first { it.date.title == "Christmas Day" }
            vm.onScheduleClick(holidayItem)
            val openEvent = events.awaitItem() as CalendarEvent.OpenCompose
            assertEquals(OccasionType.HOLIDAY, openEvent.prefill.occasion)
            assertNull(openEvent.prefill.recipientAddress)
            assertEquals("2026-12-25", openEvent.prefill.dateIso)

            states.cancelAndIgnoreRemainingEvents()
            events.cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `viewMode defaults to horizontal day, persists changes, and restores across instances`() = runTest {
        val vm = createViewModel()
        vm.uiState.test {
            val initial = expectMostRecentItem()
            assertEquals(CalendarViewMode.HORIZONTAL_DAY, initial.viewMode)

            vm.setViewMode(CalendarViewMode.MONTH)
            val switched = expectMostRecentItem()
            assertEquals(CalendarViewMode.MONTH, switched.viewMode)
        }

        val recreated = createViewModel()
        recreated.uiState.test {
            assertEquals(CalendarViewMode.MONTH, expectMostRecentItem().viewMode)
        }
    }

    @Test
    fun `setVisibleMonth syncs selectedMonth and dayMarkers, and jumpToToday resets month and selection`() = runTest {
        val vm = createViewModel()
        vm.uiState.test {
            expectMostRecentItem()

            vm.selectDate(LocalDate.of(2026, 12, 6))
            val selected = expectMostRecentItem()
            assertEquals(LocalDate.of(2026, 12, 6), selected.selectedDate)

            vm.setVisibleMonth(YearMonth.of(2027, 1))
            val synced = expectMostRecentItem()
            assertEquals(YearMonth.of(2027, 1), synced.selectedMonth)
            assertNotNull(synced.dayMarkers[15])

            vm.jumpToToday()
            val reset = expectMostRecentItem()
            assertEquals(YearMonth.of(2026, 12), reset.selectedMonth)
            assertNull(reset.selectedDate)
        }
    }

    @Test
    fun `dateMarkers covers strip range for recurring and holiday dates and respects filters`() = runTest {
        val christmas = ImportantDate(
            eventKey = "HOLIDAY:christmas day",
            title = "Christmas Day",
            personName = "Christmas Day",
            occasion = OccasionType.HOLIDAY,
            month = 12,
            dayOfMonth = 25,
            source = DateSource.CALENDAR,
            exactDate = LocalDate.of(2026, 12, 25),
        )
        datesRepo.dates = listOf(alex, saraMultiPhone, christmas)

        val vm = createViewModel()
        vm.uiState.test {
            val allState = expectMostRecentItem()
            assertTrue(allState.dateMarkers[LocalDate.of(2026, 12, 6)]?.hasUnscheduled == true)
            assertTrue(allState.dateMarkers[LocalDate.of(2027, 1, 15)]?.hasUnscheduled == true)
            assertTrue(allState.dateMarkers[LocalDate.of(2026, 12, 25)]?.hasHoliday == true)

            vm.selectFilter(CalendarFilter.HOLIDAYS)
            val holidaysOnly = expectMostRecentItem()
            assertNull(holidaysOnly.dateMarkers[LocalDate.of(2026, 12, 6)])
            assertTrue(holidaysOnly.dateMarkers[LocalDate.of(2026, 12, 25)]?.hasHoliday == true)

            vm.selectFilter(CalendarFilter.PERSONAL)
            val personalOnly = expectMostRecentItem()
            assertTrue(personalOnly.dateMarkers[LocalDate.of(2026, 12, 6)]?.hasUnscheduled == true)
            assertNull(personalOnly.dateMarkers[LocalDate.of(2026, 12, 25)])
        }
    }
}
