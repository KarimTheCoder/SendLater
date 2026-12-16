package com.fortitude.sendlater.domain.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * How a scheduled message repeats. All rules keep the wall-clock time of the [anchor]
 * (the first scheduled local date-time) in the message's zone, so a daily 09:00 message
 * stays at 09:00 across DST changes.
 */
sealed interface Recurrence {

    /** Returns the first occurrence strictly after [after], or null if it never repeats. */
    fun nextAfter(anchor: LocalDateTime, zone: ZoneId, after: Instant): Instant?

    data object None : Recurrence {
        override fun nextAfter(anchor: LocalDateTime, zone: ZoneId, after: Instant): Instant? = null
    }

    data object Daily : Recurrence {
        override fun nextAfter(anchor: LocalDateTime, zone: ZoneId, after: Instant): Instant {
            var date = startDate(anchor, zone, after)
            while (true) {
                val candidate = at(date, anchor, zone)
                if (candidate.isAfter(after)) return candidate
                date = date.plusDays(1)
            }
        }
    }

    data class Weekly(val days: Set<DayOfWeek>) : Recurrence {
        init {
            require(days.isNotEmpty()) { "Weekly recurrence needs at least one day" }
        }

        override fun nextAfter(anchor: LocalDateTime, zone: ZoneId, after: Instant): Instant {
            var date = startDate(anchor, zone, after)
            // At most 8 iterations: one full week plus today.
            repeat(DAYS_TO_SCAN) {
                if (date.dayOfWeek in days) {
                    val candidate = at(date, anchor, zone)
                    if (candidate.isAfter(after)) return candidate
                }
                date = date.plusDays(1)
            }
            error("Unreachable: a non-empty weekly rule always matches within $DAYS_TO_SCAN days")
        }

        private companion object {
            const val DAYS_TO_SCAN = 8
        }
    }

    /** Same day of month as the anchor; clamps to the last day for shorter months (31 → 30/28/29). */
    data object Monthly : Recurrence {
        override fun nextAfter(anchor: LocalDateTime, zone: ZoneId, after: Instant): Instant {
            var month = YearMonth.from(startDate(anchor, zone, after))
            while (true) {
                val day = minOf(anchor.dayOfMonth, month.lengthOfMonth())
                val candidate = at(month.atDay(day), anchor, zone)
                if (candidate.isAfter(after)) return candidate
                month = month.plusMonths(1)
            }
        }
    }

    /** Same month/day as the anchor; Feb 29 falls back to Feb 28 in non-leap years. */
    data object Yearly : Recurrence {
        override fun nextAfter(anchor: LocalDateTime, zone: ZoneId, after: Instant): Instant {
            var year = startDate(anchor, zone, after).year
            while (true) {
                val month = YearMonth.of(year, anchor.month)
                val day = minOf(anchor.dayOfMonth, month.lengthOfMonth())
                val candidate = at(month.atDay(day), anchor, zone)
                if (candidate.isAfter(after)) return candidate
                year++
            }
        }
    }
}

/** Never start before the anchor's own date. */
private fun startDate(anchor: LocalDateTime, zone: ZoneId, after: Instant): LocalDate {
    val afterDate = after.atZone(zone).toLocalDate()
    return if (afterDate.isBefore(anchor.toLocalDate())) anchor.toLocalDate() else afterDate
}

/** DST gaps resolve forward (e.g. 02:30 on a spring-forward day becomes 03:30). */
private fun at(date: LocalDate, anchor: LocalDateTime, zone: ZoneId): Instant =
    ZonedDateTime.of(date, anchor.toLocalTime(), zone).toInstant()
