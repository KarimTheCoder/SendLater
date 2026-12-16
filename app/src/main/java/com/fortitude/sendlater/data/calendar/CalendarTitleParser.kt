package com.fortitude.sendlater.data.calendar

import com.fortitude.sendlater.domain.model.OccasionType

data class ParsedCalendarEvent(
    val personName: String,
    val occasion: OccasionType,
)

/** Filters and extracts birthday, anniversary, and holiday metadata from device calendar titles. */
object CalendarTitleParser {
    private val BIRTHDAY_KEYWORDS = Regex("""(?i)\b(happy\s+birthday|birthday|b['’]?day)\b""")
    private val ANNIVERSARY_KEYWORDS = Regex("""(?i)\b(happy\s+anniversary|wedding\s+anniversary|work\s+anniversary|anniversary)\b""")
    private val POSSESSIVE_SUFFIX = Regex("""['’]s\b""", RegexOption.IGNORE_CASE)
    private val EDGE_PUNCTUATION = Regex("""^[\s:\-–—•|,]+|[\s:\-–—•|,!]+$""")
    private val HOLIDAY_SUFFIX_NOISE = Regex(
        """(?i)\s*\((?:regional\s+holiday|public\s+holiday|bank\s+holiday|national\s+holiday|federal\s+holiday|observance|observed|tentative|holiday)\)\s*$""",
    )
    private val NON_GREETING_OBSERVANCE_KEYWORDS = Regex(
        """(?i)\b(daylight\s+saving|clocks?\s+(?:spring|fall|forward|back)|dst\b|summer\s+time|standard\s+time|equinox|solstice|eclipse|full\s+moon|new\s+moon|tax\s+day|groundhog\s+day|april\s+fool'?s|arbor\s+day|flag\s+day|constitution\s+day|election\s+day|inauguration\s+day|black\s+friday|cyber\s+monday|super\s+bowl|earth\s+hour|administrative\s+professionals|pearl\s+harbor|patriot\s+day|leap\s+day)\b""",
    )
    private val KNOWN_HOLIDAY_KEYWORDS = Regex(
        """(?i)\b(new\s+year'?s?(?:\s+eve|\s+day)?|eid(?:[\s\-]+(?:al|ul)[\s\-]+(?:fitr|adha)|[\s\-]+e[\s\-]+milad)?|id[\s\-]+ul[\s\-]+(?:fitr|adha)|ramadan|ramazan|christmas(?:\s+eve|\s+day)?|xmas|diwali|deepavali|holi|durga\s+puja|bijoya|vijayadashami|dussehra|pohela\s+boishakh|pahela\s+baishakh|bengali\s+new\s+year|noboborsho|lunar\s+new\s+year|chinese\s+new\s+year|thanksgiving|valentine'?s\s+day|mother'?s\s+day|father'?s\s+day|easter(?:\s+sunday|\s+monday)?|halloween|hanukkah|chanukah|independence\s+day|national\s+day|victory\s+day|republic\s+day|ekushey|international\s+mother\s+language\s+day|boxing\s+day|kwanzaa|passover|pesach|rosh\s+hashanah|yom\s+kippur|vesak|buddha\s+purnima|shab[\s\-]+e[\s\-]+(?:barat|qadr|meraj)|muharram|ashura|ganesh\s+chaturthi|janmashtami|onam|pongal|baisakhi|nowruz|mid[\s\-]+autumn\s+festival|cinco\s+de\s+mayo|st\.?\s+patrick'?s\s+day|labou?r\s+day|may\s+day)\b""",
    )

    private val HOLIDAY_CALENDAR_TOKENS = listOf(
        "holiday",
        "#holiday@",
        "public holiday",
        "bank holiday",
        "national holiday",
        "feriados",
        "feiertage",
        "jours fériés",
    )

    fun isHolidayCalendar(displayName: String?, accountName: String?): Boolean {
        val display = displayName.orEmpty().lowercase()
        val account = accountName.orEmpty().lowercase()
        return HOLIDAY_CALENDAR_TOKENS.any { token -> token in display || token in account }
    }

    fun isBirthdayOrAnniversaryCalendar(displayName: String?, accountName: String?): Boolean {
        val display = displayName.orEmpty().lowercase()
        val account = accountName.orEmpty().lowercase()
        return "#contacts@" in account ||
            "birthday" in display ||
            "anniversary" in display
    }

    fun isNonGreetingObservance(title: String): Boolean =
        NON_GREETING_OBSERVANCE_KEYWORDS.containsMatchIn(title.trim())

    fun parseHoliday(title: String, fromHolidayCalendar: Boolean): ParsedCalendarEvent? {
        val cleaned = cleanHolidayTitle(title)
        if (cleaned.isEmpty() || isNonGreetingObservance(cleaned)) return null
        if (!fromHolidayCalendar && !KNOWN_HOLIDAY_KEYWORDS.containsMatchIn(cleaned)) return null
        return ParsedCalendarEvent(
            personName = cleaned,
            occasion = OccasionType.HOLIDAY,
        )
    }

    fun parse(
        title: String,
        fromBirthdayCalendar: Boolean,
        fromHolidayCalendar: Boolean = false,
    ): ParsedCalendarEvent? {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return null

        if (fromHolidayCalendar) {
            return parseHoliday(trimmed, fromHolidayCalendar = true)
        }

        val occasion = when {
            ANNIVERSARY_KEYWORDS.containsMatchIn(trimmed) -> OccasionType.ANNIVERSARY
            BIRTHDAY_KEYWORDS.containsMatchIn(trimmed) -> OccasionType.BIRTHDAY
            fromBirthdayCalendar -> OccasionType.BIRTHDAY
            else -> return parseHoliday(trimmed, fromHolidayCalendar = false)
        }

        val stripped = when (occasion) {
            OccasionType.ANNIVERSARY -> ANNIVERSARY_KEYWORDS.replace(trimmed, " ")
            OccasionType.BIRTHDAY -> BIRTHDAY_KEYWORDS.replace(trimmed, " ")
            OccasionType.SPECIAL_DATE, OccasionType.HOLIDAY -> trimmed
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

    private fun cleanHolidayTitle(raw: String): String {
        var current = raw.trim()
        while (true) {
            val stripped = HOLIDAY_SUFFIX_NOISE.replace(current, "").trim()
            if (stripped == current) break
            current = stripped
        }
        return current
            .replace(EDGE_PUNCTUATION, "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }
}
