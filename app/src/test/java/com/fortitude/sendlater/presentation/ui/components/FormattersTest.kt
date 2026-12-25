package com.fortitude.sendlater.presentation.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class FormattersTest {

    @Test
    fun `formatInstantShortYear uses two-digit apostrophe year`() {
        val result = formatInstantShortYear(
            instant = Instant.parse("2026-12-03T00:00:00Z"),
            zoneId = ZoneId.of("UTC"),
            locale = Locale.US,
        ).replace('\u202F', ' ')

        assertEquals("Dec 3 '26, 12:00 AM", result)
    }

    @Test
    fun `formatInstantShortYear handles year boundary`() {
        val result = formatInstantShortYear(
            instant = Instant.parse("2027-01-05T15:30:00Z"),
            zoneId = ZoneId.of("UTC"),
            locale = Locale.US,
        ).replace('\u202F', ' ')

        assertEquals("Jan 5 '27, 3:30 PM", result)
    }

    @Test
    fun `formatTopBarDate formats weekday short month and year`() {
        val result = formatTopBarDate(
            date = LocalDate.of(2026, 12, 25),
            locale = Locale.US,
        )

        assertEquals("Friday Dec 2026", result)
    }
}
