package com.envobyte.autotext.data.calendar

import com.envobyte.autotext.domain.model.OccasionType

data class ParsedCalendarEvent(
    val personName: String,
    val occasion: OccasionType,
)

/** Filters and extracts birthday/anniversary metadata from device calendar titles. */
object CalendarTitleParser {
    private val BIRTHDAY_KEYWORDS = Regex("""(?i)\b(happy\s+birthday|birthday|b['’]?day)\b""")
    private val ANNIVERSARY_KEYWORDS = Regex("""(?i)\b(happy\s+anniversary|wedding\s+anniversary|work\s+anniversary|anniversary)\b""")
    private val POSSESSIVE_SUFFIX = Regex("""['’]s\b""", RegexOption.IGNORE_CASE)
    private val EDGE_PUNCTUATION = Regex("""^[\s:\-–—•|,]+|[\s:\-–—•|,!]+$""")

    fun isHolidayCalendar(displayName: String?, accountName: String?): Boolean {
        val display = displayName.orEmpty().lowercase()
        val account = accountName.orEmpty().lowercase()
        return "holiday" in display || "#holiday@" in account
    }

    fun isBirthdayOrAnniversaryCalendar(displayName: String?, accountName: String?): Boolean {
        val display = displayName.orEmpty().lowercase()
        val account = accountName.orEmpty().lowercase()
        return "#contacts@" in account ||
            "birthday" in display ||
            "anniversary" in display
    }

    fun parse(title: String, fromBirthdayCalendar: Boolean): ParsedCalendarEvent? {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return null

        val occasion = when {
            ANNIVERSARY_KEYWORDS.containsMatchIn(trimmed) -> OccasionType.ANNIVERSARY
            BIRTHDAY_KEYWORDS.containsMatchIn(trimmed) -> OccasionType.BIRTHDAY
            fromBirthdayCalendar -> OccasionType.BIRTHDAY
            else -> return null
        }

        val stripped = when (occasion) {
            OccasionType.ANNIVERSARY -> ANNIVERSARY_KEYWORDS.replace(trimmed, " ")
            OccasionType.BIRTHDAY -> BIRTHDAY_KEYWORDS.replace(trimmed, " ")
            OccasionType.SPECIAL_DATE -> trimmed
        }
        val person = stripped
            .replace(POSSESSIVE_SUFFIX, "")
            .replace(EDGE_PUNCTUATION, "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .ifEmpty { trimmed }

        return ParsedCalendarEvent(
            personName = person,
            occasion = occasion,
        )
    }
}
