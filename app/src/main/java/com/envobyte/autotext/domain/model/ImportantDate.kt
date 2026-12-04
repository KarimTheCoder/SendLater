package com.envobyte.autotext.domain.model

import java.time.LocalDate
import java.time.YearMonth

enum class OccasionType {
    BIRTHDAY,
    ANNIVERSARY,
    SPECIAL_DATE,
}

enum class DateSource {
    CONTACTS,
    CALENDAR,
}

data class PhoneOption(
    val number: String,
    val label: String? = null,
    val isPrimary: Boolean = false,
)

data class ImportantDate(
    val eventKey: String,
    val title: String,
    val personName: String,
    val occasion: OccasionType,
    val month: Int,
    val dayOfMonth: Int,
    val originYear: Int? = null,
    val source: DateSource,
    val phoneOptions: List<PhoneOption> = emptyList(),
)

/** Persistence rule hiding a suggested date either for [hiddenForYear] or permanently when null. */
data class HiddenDateRule(
    val eventKey: String,
    val hiddenForYear: Int?,
)

data class UpcomingImportantDate(
    val date: ImportantDate,
    val nextOccurrence: LocalDate,
    val daysUntil: Long,
    val scheduledMessageId: Long?,
    val hiddenRule: HiddenDateRule?,
) {
    val isScheduled: Boolean get() = scheduledMessageId != null
    val isHidden: Boolean get() = hiddenRule != null
}

enum class TemplateTone {
    WARM,
    SHORT,
    FORMAL,
}

data class MessageTemplate(
    val tone: TemplateTone,
    val text: String,
)

object ImportantDateTemplates {
    fun templatesFor(occasion: OccasionType, personName: String): List<MessageTemplate> {
        val firstName = personName.trim()
            .split(Regex("\\s+"))
            .firstOrNull { it.isNotEmpty() }
        val named = firstName?.let { ", $it" }.orEmpty()
        return when (occasion) {
            OccasionType.BIRTHDAY -> listOf(
                MessageTemplate(
                    TemplateTone.WARM,
                    "Happy Birthday$named! Wishing you a wonderful year ahead filled with joy and good health.",
                ),
                MessageTemplate(
                    TemplateTone.SHORT,
                    "Happy Birthday$named! Have a great day!",
                ),
                MessageTemplate(
                    TemplateTone.FORMAL,
                    "Wishing you a very happy birthday$named and continued success in the year ahead.",
                ),
            )
            OccasionType.ANNIVERSARY -> listOf(
                MessageTemplate(
                    TemplateTone.WARM,
                    "Happy Anniversary$named! Wishing you many more wonderful years together.",
                ),
                MessageTemplate(
                    TemplateTone.SHORT,
                    "Happy Anniversary$named! Cheers to you!",
                ),
                MessageTemplate(
                    TemplateTone.FORMAL,
                    "Warmest wishes on your anniversary$named. Wishing you continued happiness together.",
                ),
            )
            OccasionType.SPECIAL_DATE -> listOf(
                MessageTemplate(
                    TemplateTone.WARM,
                    "Thinking of you on this special day$named! Wishing you all the best.",
                ),
                MessageTemplate(
                    TemplateTone.SHORT,
                    "Wishing you a wonderful day$named!",
                ),
                MessageTemplate(
                    TemplateTone.FORMAL,
                    "Sending you warm wishes on this special occasion$named.",
                ),
            )
        }
    }
}

/** Computes the next occurrence on or after [today], clamping Feb 29 to Feb 28 in non-leap years. */
fun nextOccurrenceOnOrAfter(month: Int, dayOfMonth: Int, today: LocalDate): LocalDate {
    require(month in 1..12) { "Month must be in 1..12, was $month" }
    require(dayOfMonth in 1..31) { "Day must be in 1..31, was $dayOfMonth" }
    val thisYear = LocalDate.of(
        today.year,
        month,
        minOf(dayOfMonth, YearMonth.of(today.year, month).lengthOfMonth()),
    )
    if (!thisYear.isBefore(today)) return thisYear
    val nextYear = today.year + 1
    return LocalDate.of(
        nextYear,
        month,
        minOf(dayOfMonth, YearMonth.of(nextYear, month).lengthOfMonth()),
    )
}

fun normalizeEventPersonKey(raw: String): String = buildString(raw.length) {
    var pendingSpace = false
    for (ch in raw.trim().lowercase()) {
        if (ch.isLetterOrDigit()) {
            if (pendingSpace && isNotEmpty()) append(' ')
            pendingSpace = false
            append(ch)
        } else if (isNotEmpty()) {
            pendingSpace = true
        }
    }
}

fun buildImportantDateKey(
    occasion: OccasionType,
    personName: String,
    month: Int,
    dayOfMonth: Int,
): String {
    val personKey = normalizeEventPersonKey(personName).ifEmpty { "event" }
    val mm = month.toString().padStart(2, '0')
    val dd = dayOfMonth.toString().padStart(2, '0')
    return "${occasion.name}:$personKey:$mm-$dd"
}
