package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.DateSource
import com.fortitude.sendlater.domain.model.HiddenDateRule
import com.fortitude.sendlater.domain.model.ImportantDate
import com.fortitude.sendlater.domain.model.ImportantDateTemplates
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.OccasionType
import com.fortitude.sendlater.domain.model.PhoneOption
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.TemplateTone
import com.fortitude.sendlater.domain.model.buildImportantDateKey
import com.fortitude.sendlater.domain.model.nextOccurrenceOnOrAfter
import com.fortitude.sendlater.fakes.FakeCalendarPreferences
import com.fortitude.sendlater.fakes.FakeHiddenDatesRepository
import com.fortitude.sendlater.fakes.FakeImportantDatesRepository
import com.fortitude.sendlater.fakes.FakeMessageRepository
import com.fortitude.sendlater.fakes.FakeTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ImportantDatesTest {

    @Test
    fun `nextOccurrenceOnOrAfter handles Feb 29 on non-leap and leap years`() {
        assertEquals(LocalDate.of(2026, 2, 28), nextOccurrenceOnOrAfter(2, 29, LocalDate.of(2026, 1, 10)))
        assertEquals(LocalDate.of(2028, 2, 29), nextOccurrenceOnOrAfter(2, 29, LocalDate.of(2028, 2, 1)))
        assertEquals(LocalDate.of(2027, 2, 28), nextOccurrenceOnOrAfter(2, 29, LocalDate.of(2026, 3, 1)))
    }

    @Test
    fun `merger deduplicates contacts and calendar by normalized name and date, attaching unique phones`() {
        val contactAlex = ImportantDate(
            eventKey = "BIRTHDAY:alex smith:12-06",
            title = "Alex Smith's Birthday",
            personName = "Alex Smith",
            occasion = OccasionType.BIRTHDAY,
            month = 12,
            dayOfMonth = 6,
            source = DateSource.CONTACTS,
            phoneOptions = listOf(PhoneOption("+15550001111", "Mobile", isPrimary = true)),
        )
        val calendarAlex = ImportantDate(
            eventKey = "BIRTHDAY:alex smith:12-06",
            title = "Alex Smith's birthday",
            personName = "Alex  Smith",
            occasion = OccasionType.BIRTHDAY,
            month = 12,
            dayOfMonth = 6,
            source = DateSource.CALENDAR,
        )
        val calendarSara = ImportantDate(
            eventKey = "ANNIVERSARY:sara lee:12-10",
            title = "Sara Lee's Anniversary",
            personName = "Sara Lee",
            occasion = OccasionType.ANNIVERSARY,
            month = 12,
            dayOfMonth = 10,
            source = DateSource.CALENDAR,
        )

        val merged = ImportantDateMerger.merge(
            contactDates = listOf(contactAlex),
            calendarDates = listOf(calendarAlex, calendarSara),
            uniqueContactPhonesByNormalizedName = mapOf(
                "sara lee" to listOf(PhoneOption("+15559998888", "Mobile", isPrimary = true)),
            ),
        )

        assertEquals(2, merged.size)
        val first = merged[0]
        assertEquals(DateSource.CONTACTS, first.source)
        assertEquals("+15550001111", first.phoneOptions.single().number)
        val second = merged[1]
        assertEquals(DateSource.CALENDAR, second.source)
        assertEquals("+15559998888", second.phoneOptions.single().number)
    }

    @Test
    fun `buildUpcoming matches by sourceEventKey or fallback date plus phone digits and respects hide rules`() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 4)
        val alex = ImportantDate(
            eventKey = "BIRTHDAY:alex:12-06",
            title = "Alex's Birthday",
            personName = "Alex",
            occasion = OccasionType.BIRTHDAY,
            month = 12,
            dayOfMonth = 6,
            source = DateSource.CONTACTS,
            phoneOptions = listOf(PhoneOption("+15551234567")),
        )
        val mia = ImportantDate(
            eventKey = "ANNIVERSARY:mia:12-08",
            title = "Mia's Anniversary",
            personName = "Mia",
            occasion = OccasionType.ANNIVERSARY,
            month = 12,
            dayOfMonth = 8,
            source = DateSource.CONTACTS,
            phoneOptions = listOf(PhoneOption("+15557778888")),
        )
        val bob = ImportantDate(
            eventKey = "BIRTHDAY:bob:12-05",
            title = "Bob's Birthday",
            personName = "Bob",
            occasion = OccasionType.BIRTHDAY,
            month = 12,
            dayOfMonth = 5,
            source = DateSource.CONTACTS,
        )

        val directMsg = ScheduledMessage(
            id = 11L,
            platform = Platform.WHATSAPP,
            recipients = listOf(Recipient("+15550000000")),
            text = "Happy Birthday Alex!",
            anchor = LocalDateTime.of(2026, 12, 6, 9, 0),
            zoneId = zone,
            recurrence = Recurrence.Yearly,
            nextFireAt = Instant.parse("2026-12-06T09:00:00Z"),
            status = MessageStatus.SCHEDULED,
            askBeforeSend = false,
            createdAt = Instant.parse("2026-12-04T00:00:00Z"),
            sourceEventKey = alex.eventKey,
        )
        val fallbackPhoneMsg = ScheduledMessage(
            id = 22L,
            platform = Platform.WHATSAPP,
            recipients = listOf(Recipient("555-777-8888")),
            text = "Happy Anniversary Mia!",
            anchor = LocalDateTime.of(2026, 12, 8, 9, 0),
            zoneId = zone,
            recurrence = Recurrence.None,
            nextFireAt = Instant.parse("2026-12-08T09:00:00Z"),
            status = MessageStatus.SCHEDULED,
            askBeforeSend = false,
            createdAt = Instant.parse("2026-12-04T00:00:00Z"),
            sourceEventKey = null,
        )

        val upcoming = BuildUpcomingImportantDates().invoke(
            dates = listOf(alex, mia, bob),
            scheduledMessages = listOf(directMsg, fallbackPhoneMsg),
            hiddenRules = listOf(HiddenDateRule(bob.eventKey, hiddenForYear = 2026)),
            today = today,
        )

        assertEquals(listOf("Bob", "Alex", "Mia"), upcoming.map { it.date.personName })
        assertTrue(upcoming[0].isHidden)
        assertNull(upcoming[0].scheduledMessageId)
        assertEquals(11L, upcoming[1].scheduledMessageId)
        assertEquals(22L, upcoming[2].scheduledMessageId)

        // Year-only hide rule no longer hides the next occurrence in 2027.
        val afterBobDate = BuildUpcomingImportantDates().invoke(
            dates = listOf(bob),
            scheduledMessages = emptyList(),
            hiddenRules = listOf(HiddenDateRule(bob.eventKey, hiddenForYear = 2026)),
            today = LocalDate.of(2026, 12, 6),
        )
        assertEquals(2027, afterBobDate.single().nextOccurrence.year)
        assertFalse(afterBobDate.single().isHidden)
    }

    @Test
    fun `findDueCalendarReminders emits 2-day and same-day unscheduled dates once and respects toggle`() = runTest {
        val zone = ZoneId.of("UTC")
        val now = LocalDateTime.of(2026, 12, 4, 9, 0).atZone(zone).toInstant()
        val datesRepo = FakeImportantDatesRepository(
            dates = listOf(
                ImportantDate("BIRTHDAY:today:12-04", "Today's Birthday", "Today", OccasionType.BIRTHDAY, 12, 4, null, DateSource.CONTACTS),
                ImportantDate("BIRTHDAY:twodays:12-06", "TwoDays's Birthday", "TwoDays", OccasionType.BIRTHDAY, 12, 6, null, DateSource.CONTACTS),
                ImportantDate("BIRTHDAY:fivedays:12-09", "FiveDays's Birthday", "FiveDays", OccasionType.BIRTHDAY, 12, 9, null, DateSource.CONTACTS),
                ImportantDate("BIRTHDAY:hidden:12-06", "Hidden's Birthday", "Hidden", OccasionType.BIRTHDAY, 12, 6, null, DateSource.CONTACTS),
            ),
        )
        val hiddenRepo = FakeHiddenDatesRepository().apply {
            hide(HiddenDateRule("BIRTHDAY:hidden:12-06", null))
        }
        val prefs = FakeCalendarPreferences(remindersEnabled = true)
        val useCase = FindDueCalendarReminders(
            importantDatesRepository = datesRepo,
            messageRepository = FakeMessageRepository(),
            hiddenDatesRepository = hiddenRepo,
            buildUpcoming = BuildUpcomingImportantDates(),
            calendarPreferences = prefs,
            time = FakeTime(now, zone),
        )

        val firstDue = useCase()
        assertEquals(2, firstDue.size)
        assertEquals(setOf("Today", "TwoDays"), firstDue.map { it.upcoming.date.personName }.toSet())

        // Marking notified suppresses duplicates on subsequent runs.
        prefs.addNotifiedMarkers(firstDue.map { it.marker }.toSet())
        assertTrue(useCase().isEmpty())

        // Disabling toggle suppresses all reminders.
        val prefsOff = FakeCalendarPreferences(remindersEnabled = false)
        val useCaseOff = FindDueCalendarReminders(
            datesRepo, FakeMessageRepository(), hiddenRepo, BuildUpcomingImportantDates(), prefsOff, FakeTime(now, zone),
        )
        assertTrue(useCaseOff().isEmpty())
    }

    @Test
    fun `nextDailyReminderInstant returns 9 AM today if before 9 AM else tomorrow`() {
        val zone = ZoneId.of("Asia/Dhaka")
        val morningBefore = LocalDateTime.of(2026, 12, 4, 8, 30).atZone(zone).toInstant()
        assertEquals(
            LocalDateTime.of(2026, 12, 4, 9, 0).atZone(zone).toInstant(),
            nextDailyReminderInstant(morningBefore, zone),
        )
        val exactNine = LocalDateTime.of(2026, 12, 4, 9, 0).atZone(zone).toInstant()
        assertEquals(
            LocalDateTime.of(2026, 12, 5, 9, 0).atZone(zone).toInstant(),
            nextDailyReminderInstant(exactNine, zone),
        )
    }

    @Test
    fun `templates include all three tones personalized for first name`() {
        val birthday = ImportantDateTemplates.templatesFor(OccasionType.BIRTHDAY, "Alex Smith")
        assertEquals(listOf(TemplateTone.WARM, TemplateTone.SHORT, TemplateTone.FORMAL), birthday.map { it.tone })
        assertTrue(birthday.all { "Alex" in it.text && "birthday" in it.text.lowercase() })
    }

    @Test
    fun `holiday keys are date-independent, merge earliest exact date, support multiple messages, and separate reminder toggles`() = runTest {
        val eidKey = buildImportantDateKey(OccasionType.HOLIDAY, "Eid al-Fitr", 3, 20)
        assertEquals("HOLIDAY:eid al fitr", eidKey)
        assertEquals(eidKey, buildImportantDateKey(OccasionType.HOLIDAY, "Eid al-Fitr", 3, 9))

        val laterEid = ImportantDate(
            eventKey = eidKey,
            title = "Eid al-Fitr",
            personName = "Eid al-Fitr",
            occasion = OccasionType.HOLIDAY,
            month = 3,
            dayOfMonth = 20,
            source = DateSource.CALENDAR,
            phoneOptions = listOf(PhoneOption("+15551110000")),
            exactDate = LocalDate.of(2027, 3, 20),
        )
        val earlierEid = ImportantDate(
            eventKey = eidKey,
            title = "Eid al-Fitr",
            personName = "Eid al-Fitr",
            occasion = OccasionType.HOLIDAY,
            month = 3,
            dayOfMonth = 31,
            source = DateSource.CALENDAR,
            exactDate = LocalDate.of(2026, 12, 6),
        )
        val merged = ImportantDateMerger.merge(
            contactDates = emptyList(),
            calendarDates = listOf(laterEid, earlierEid),
            uniqueContactPhonesByNormalizedName = mapOf("eid al fitr" to listOf(PhoneOption("+15559990000"))),
        )
        assertEquals(1, merged.size)
        assertEquals(LocalDate.of(2026, 12, 6), merged.single().exactDate)
        assertTrue(merged.single().phoneOptions.isEmpty())

        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 4)
        val msg1 = ScheduledMessage(
            id = 101L,
            platform = Platform.WHATSAPP,
            recipients = listOf(Recipient("+15551112222", "Mom")),
            text = "Eid Mubarak!",
            anchor = LocalDateTime.of(2026, 12, 6, 9, 0),
            zoneId = zone,
            recurrence = Recurrence.None,
            nextFireAt = Instant.parse("2026-12-06T09:00:00Z"),
            status = MessageStatus.SCHEDULED,
            askBeforeSend = false,
            createdAt = Instant.parse("2026-12-04T00:00:00Z"),
            sourceEventKey = eidKey,
        )
        val msg2 = msg1.copy(
            id = 102L,
            recipients = listOf(Recipient("+15553334444", "Dad")),
            anchor = LocalDateTime.of(2026, 12, 6, 9, 30),
        )
        val upcoming = BuildUpcomingImportantDates().invoke(
            dates = merged,
            scheduledMessages = listOf(msg1, msg2),
            hiddenRules = emptyList(),
            today = today,
        ).single()
        assertEquals(2, upcoming.scheduledCount)
        assertEquals(listOf(101L, 102L), upcoming.scheduledMessages.map { it.id })
        assertNull(upcoming.relationship)
        assertNull(upcoming.groupSuggestion)

        // Year hide hides 2026, permanent hide hides any year.
        val hiddenYearOnly = BuildUpcomingImportantDates().invoke(
            dates = listOf(earlierEid),
            scheduledMessages = emptyList(),
            hiddenRules = listOf(HiddenDateRule(eidKey, hiddenForYear = 2026)),
            today = today,
        ).single()
        assertTrue(hiddenYearOnly.isHidden)
        val hiddenPermanent = BuildUpcomingImportantDates().invoke(
            dates = listOf(laterEid),
            scheduledMessages = emptyList(),
            hiddenRules = listOf(HiddenDateRule(eidKey, hiddenForYear = null)),
            today = LocalDate.of(2027, 3, 1),
        ).single()
        assertTrue(hiddenPermanent.isHidden)

        // Independent personal vs holiday reminder toggles.
        val now = LocalDateTime.of(2026, 12, 4, 9, 0).atZone(zone).toInstant()
        val birthday = ImportantDate("BIRTHDAY:alex:12-04", "Alex's Birthday", "Alex", OccasionType.BIRTHDAY, 12, 4, null, DateSource.CONTACTS)
        val datesRepo = FakeImportantDatesRepository(listOf(birthday, earlierEid))
        val holidayOnlyPrefs = FakeCalendarPreferences(remindersEnabled = false, holidayRemindersEnabled = true)
        val holidayDue = FindDueCalendarReminders(
            datesRepo,
            FakeMessageRepository(),
            FakeHiddenDatesRepository(),
            BuildUpcomingImportantDates(),
            holidayOnlyPrefs,
            FakeTime(now, zone),
        ).invoke()
        assertEquals(listOf(eidKey), holidayDue.map { it.upcoming.date.eventKey })
    }

    @Test
    fun `holiday templates provide curated greetings, relationship adaptation, and fallback`() {
        val eid = ImportantDateTemplates.templatesFor(OccasionType.HOLIDAY, "Eid al-Fitr")
        assertTrue(eid.all { "Eid Mubarak" in it.text })
        val diwali = ImportantDateTemplates.templatesFor(OccasionType.HOLIDAY, "Diwali", Relationship.BOSS)
        assertEquals(TemplateTone.FORMAL, ImportantDateTemplates.defaultTemplateFor(OccasionType.HOLIDAY, "Diwali", Relationship.BOSS).tone)
        assertTrue(diwali.first { it.tone == TemplateTone.FORMAL }.text.contains("continued success"))
        val custom = ImportantDateTemplates.templatesFor(OccasionType.HOLIDAY, "Founder's Day")
        assertTrue(custom.first { it.tone == TemplateTone.WARM }.text.contains("Happy Founder's Day!"))
    }
}
