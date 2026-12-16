package com.fortitude.sendlater.data.calendar

import java.time.Year
import java.time.YearMonth

data class ParsedContactDate(
    val month: Int,
    val dayOfMonth: Int,
    val year: Int? = null,
)

/** Parses common Android ContactsContract.CommonDataKinds.Event date string formats. */
object ContactDateParser {
    private val YMD_DASH = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""")
    private val NO_YEAR_DASH = Regex("""^--?(\d{1,2})-(\d{1,2})$""")
    private val COMPACT_YMD = Regex("""^(\d{4})(\d{2})(\d{2})$""")
    private val MDY_SLASH = Regex("""^(\d{1,2})/(\d{1,2})/(\d{4})$""")
    private val YMD_SLASH = Regex("""^(\d{4})/(\d{1,2})/(\d{1,2})$""")

    fun parse(raw: String): ParsedContactDate? {
        val cleaned = raw.trim()
            .substringBefore('T')
            .substringBefore(' ')
        if (cleaned.isEmpty()) return null

        YMD_DASH.matchEntire(cleaned)?.let { m ->
            val year = m.groupValues[1].toIntOrNull() ?: return null
            val month = m.groupValues[2].toIntOrNull() ?: return null
            val day = m.groupValues[3].toIntOrNull() ?: return null
            return validated(month, day, year)
        }
        NO_YEAR_DASH.matchEntire(cleaned)?.let { m ->
            val month = m.groupValues[1].toIntOrNull() ?: return null
            val day = m.groupValues[2].toIntOrNull() ?: return null
            return validated(month, day, null)
        }
        COMPACT_YMD.matchEntire(cleaned)?.let { m ->
            val year = m.groupValues[1].toIntOrNull() ?: return null
            val month = m.groupValues[2].toIntOrNull() ?: return null
            val day = m.groupValues[3].toIntOrNull() ?: return null
            return validated(month, day, year)
        }
        YMD_SLASH.matchEntire(cleaned)?.let { m ->
            val year = m.groupValues[1].toIntOrNull() ?: return null
            val month = m.groupValues[2].toIntOrNull() ?: return null
            val day = m.groupValues[3].toIntOrNull() ?: return null
            return validated(month, day, year)
        }
        MDY_SLASH.matchEntire(cleaned)?.let { m ->
            val month = m.groupValues[1].toIntOrNull() ?: return null
            val day = m.groupValues[2].toIntOrNull() ?: return null
            val year = m.groupValues[3].toIntOrNull() ?: return null
            return validated(month, day, year)
        }
        return null
    }

    private fun validated(month: Int, day: Int, year: Int?): ParsedContactDate? {
        if (month !in 1..12 || day < 1) return null
        val checkYear = year ?: 2024 // leap year allows Feb 29 when year is unknown
        if (year != null && (year < 1900 || year > 2100)) return null
        val maxDay = if (month == 2 && !Year.isLeap(checkYear.toLong())) {
            28
        } else {
            YearMonth.of(checkYear, month).lengthOfMonth()
        }
        if (day > maxDay) return null
        return ParsedContactDate(month = month, dayOfMonth = day, year = year)
    }
}
