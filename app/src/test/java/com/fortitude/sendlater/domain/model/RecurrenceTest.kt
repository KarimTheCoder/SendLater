package com.fortitude.sendlater.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class RecurrenceTest {

    private val dhaka = ZoneId.of("Asia/Dhaka")
    private val newYork = ZoneId.of("America/New_York")

    private fun instant(text: String, zone: ZoneId = dhaka): Instant =
        LocalDateTime.parse(text).atZone(zone).toInstant()

    private fun local(i: Instant, zone: ZoneId = dhaka): LocalDateTime = i.atZone(zone).toLocalDateTime()

    @Test
    fun `none never repeats`() {
        val anchor = LocalDateTime.parse("2026-12-02T09:00")
        assertNull(Recurrence.None.nextAfter(anchor, dhaka, instant("2026-12-02T09:00")))
    }

    @Test
    fun `daily returns next day at same time`() {
        val anchor = LocalDateTime.parse("2026-12-02T09:00")
        val next = Recurrence.Daily.nextAfter(anchor, dhaka, instant("2026-12-02T09:00"))
        assertEquals(LocalDateTime.parse("2026-12-03T09:00"), local(next))
    }

    @Test
    fun `daily returns later today when time not reached`() {
        val anchor = LocalDateTime.parse("2026-12-01T21:00")
        val next = Recurrence.Daily.nextAfter(anchor, dhaka, instant("2026-12-05T08:00"))
        assertEquals(LocalDateTime.parse("2026-12-05T21:00"), local(next))
    }

    @Test
    fun `daily never fires before anchor date`() {
        val anchor = LocalDateTime.parse("2026-12-10T09:00")
        val next = Recurrence.Daily.nextAfter(anchor, dhaka, instant("2026-12-02T10:00"))
        assertEquals(LocalDateTime.parse("2026-12-10T09:00"), local(next))
    }

    @Test
    fun `daily keeps wall clock time across DST fall back`() {
        val anchor = LocalDateTime.parse("2026-10-31T09:00")
        val next = Recurrence.Daily.nextAfter(anchor, newYork, instant("2026-10-31T09:00", newYork))
        val zoned = ZonedDateTime.ofInstant(next, newYork)
        assertEquals(LocalDateTime.parse("2026-11-01T09:00"), zoned.toLocalDateTime())
    }

    @Test
    fun `daily resolves DST gap forward`() {
        // 2026-03-08 02:30 does not exist in New York.
        val anchor = LocalDateTime.parse("2026-03-07T02:30")
        val next = Recurrence.Daily.nextAfter(anchor, newYork, instant("2026-03-07T02:30", newYork))
        assertEquals(LocalDateTime.parse("2026-03-08T03:30"), local(next, newYork))
    }

    @Test
    fun `weekly picks next selected weekday`() {
        // 2026-12-02 is a Wednesday.
        val anchor = LocalDateTime.parse("2026-12-02T08:00")
        val rule = Recurrence.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY))
        val next = rule.nextAfter(anchor, dhaka, instant("2026-12-02T08:00"))
        assertEquals(LocalDateTime.parse("2026-12-04T08:00"), local(next))
    }

    @Test
    fun `weekly with single day wraps a full week`() {
        val anchor = LocalDateTime.parse("2026-12-02T08:00")
        val rule = Recurrence.Weekly(setOf(DayOfWeek.WEDNESDAY))
        val next = rule.nextAfter(anchor, dhaka, instant("2026-12-02T08:00"))
        assertEquals(LocalDateTime.parse("2026-12-09T08:00"), local(next))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `weekly requires at least one day`() {
        Recurrence.Weekly(emptySet())
    }

    @Test
    fun `monthly clamps the 31st to shorter months`() {
        val anchor = LocalDateTime.parse("2027-01-31T10:00")
        val next = Recurrence.Monthly.nextAfter(anchor, dhaka, instant("2027-01-31T10:00"))
        assertEquals(LocalDateTime.parse("2027-02-28T10:00"), local(next))
        val after = Recurrence.Monthly.nextAfter(anchor, dhaka, next)
        assertEquals(LocalDateTime.parse("2027-03-31T10:00"), local(after))
    }

    @Test
    fun `monthly uses leap day in leap year`() {
        val anchor = LocalDateTime.parse("2028-01-30T10:00")
        val next = Recurrence.Monthly.nextAfter(anchor, dhaka, instant("2028-01-30T10:00"))
        assertEquals(LocalDateTime.parse("2028-02-29T10:00"), local(next))
    }

    @Test
    fun `yearly on leap day falls back to Feb 28`() {
        val anchor = LocalDateTime.parse("2028-02-29T00:00")
        val next = Recurrence.Yearly.nextAfter(anchor, dhaka, instant("2028-02-29T00:00"))
        assertEquals(LocalDateTime.parse("2029-02-28T00:00"), local(next))
    }
}
