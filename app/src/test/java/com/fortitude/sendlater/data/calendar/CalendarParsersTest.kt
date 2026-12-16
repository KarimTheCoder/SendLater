package com.fortitude.sendlater.data.calendar

import com.fortitude.sendlater.domain.model.OccasionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarParsersTest {

    @Test
    fun `contact date parser supports year, no-year, slash, compact, and rejects invalid dates`() {
        assertEquals(ParsedContactDate(7, 15, 1992), ContactDateParser.parse("1992-07-15"))
        assertEquals(ParsedContactDate(7, 15, null), ContactDateParser.parse("--07-15"))
        assertEquals(ParsedContactDate(2, 29, null), ContactDateParser.parse("--02-29"))
        assertEquals(ParsedContactDate(12, 6, 1995), ContactDateParser.parse("19951206"))
        assertEquals(ParsedContactDate(7, 4, 1990), ContactDateParser.parse("07/04/1990"))
        assertEquals(ParsedContactDate(3, 5, 2001), ContactDateParser.parse("2001-03-05T00:00:00Z"))
        assertNull(ContactDateParser.parse("2025-02-29")) // 2025 is not a leap year
        assertNull(ContactDateParser.parse("2025-04-31"))
        assertNull(ContactDateParser.parse("not-a-date"))
    }

    @Test
    fun `calendar title parser extracts birthdays and anniversaries while rejecting meetings`() {
        assertEquals(
            ParsedCalendarEvent("Alex Smith", OccasionType.BIRTHDAY),
            CalendarTitleParser.parse("Alex Smith's Birthday", fromBirthdayCalendar = false),
        )
        assertEquals(
            ParsedCalendarEvent("Mia & Leo", OccasionType.ANNIVERSARY),
            CalendarTitleParser.parse("Mia & Leo Anniversary", fromBirthdayCalendar = false),
        )
        assertEquals(
            ParsedCalendarEvent("John Doe", OccasionType.BIRTHDAY),
            CalendarTitleParser.parse("John Doe", fromBirthdayCalendar = true),
        )
        assertNull(CalendarTitleParser.parse("Sprint Planning", fromBirthdayCalendar = false))
        assertNull(CalendarTitleParser.parse("Dentist appointment", fromBirthdayCalendar = false))
    }

    @Test
    fun `holiday and birthday calendar detectors classify system calendars`() {
        assertTrue(CalendarTitleParser.isHolidayCalendar("Holidays in Bangladesh", "en.bd#holiday@group.v.calendar.google.com"))
        assertTrue(CalendarTitleParser.isHolidayCalendar("UK Bank Holidays", "user@example.com"))
        assertFalse(CalendarTitleParser.isHolidayCalendar("Birthdays", "addressbook#contacts@group.v.calendar.google.com"))
        assertTrue(CalendarTitleParser.isBirthdayOrAnniversaryCalendar("Birthdays", "addressbook#contacts@group.v.calendar.google.com"))
    }

    @Test
    fun `holiday parser strips observance suffixes and filters non-greeting observances`() {
        assertEquals(
            ParsedCalendarEvent("Christmas Day", OccasionType.HOLIDAY),
            CalendarTitleParser.parse("Christmas Day (regional holiday)", fromBirthdayCalendar = false, fromHolidayCalendar = true),
        )
        assertEquals(
            ParsedCalendarEvent("Eid al-Fitr", OccasionType.HOLIDAY),
            CalendarTitleParser.parse("Eid al-Fitr (tentative)", fromBirthdayCalendar = false, fromHolidayCalendar = true),
        )
        assertNull(CalendarTitleParser.parse("Daylight Saving Time starts", fromBirthdayCalendar = false, fromHolidayCalendar = true))
        assertNull(CalendarTitleParser.parse("March Equinox", fromBirthdayCalendar = false, fromHolidayCalendar = true))
        assertNull(CalendarTitleParser.parse("Tax Day", fromBirthdayCalendar = false, fromHolidayCalendar = true))
        assertNull(CalendarTitleParser.parse("Groundhog Day", fromBirthdayCalendar = false, fromHolidayCalendar = true))
    }

    @Test
    fun `personal calendar detects well-known holidays while prioritizing birthdays and ignoring meetings`() {
        assertEquals(
            ParsedCalendarEvent("Eid al-Fitr", OccasionType.HOLIDAY),
            CalendarTitleParser.parse("Eid al-Fitr", fromBirthdayCalendar = false),
        )
        assertEquals(
            ParsedCalendarEvent("Diwali", OccasionType.HOLIDAY),
            CalendarTitleParser.parse("Diwali", fromBirthdayCalendar = false),
        )
        assertEquals(
            ParsedCalendarEvent("Pohela Boishakh", OccasionType.HOLIDAY),
            CalendarTitleParser.parse("Pohela Boishakh", fromBirthdayCalendar = false),
        )
        assertEquals(
            ParsedCalendarEvent("Thanksgiving", OccasionType.HOLIDAY),
            CalendarTitleParser.parse("Thanksgiving", fromBirthdayCalendar = false),
        )
        assertNull(CalendarTitleParser.parse("Team Sync", fromBirthdayCalendar = false))
    }
}
