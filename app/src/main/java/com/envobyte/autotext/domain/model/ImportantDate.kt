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
    val detectedRelationship: DetectedRelationship? = null,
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
    val relationship: Relationship? = null,
    val relationshipSource: RelationshipSource? = null,
    val groupSuggestion: GroupSuggestion? = null,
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
    fun defaultTemplateFor(
        occasion: OccasionType,
        personName: String,
        relationship: Relationship? = null,
    ): MessageTemplate {
        val all = templatesFor(occasion, personName, relationship)
        val preferredTone = relationship?.defaultTemplateTone ?: TemplateTone.WARM
        return all.firstOrNull { it.tone == preferredTone } ?: all.first()
    }

    fun templatesFor(
        occasion: OccasionType,
        personName: String,
        relationship: Relationship? = null,
    ): List<MessageTemplate> {
        val firstName = personName.trim()
            .split(Regex("\\s+"))
            .firstOrNull { it.isNotEmpty() }
        val named = firstName?.let { ", $it" }.orEmpty()

        return when (occasion) {
            OccasionType.BIRTHDAY -> birthdayTemplates(named, relationship)
            OccasionType.ANNIVERSARY -> anniversaryTemplates(named, relationship)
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

    private fun birthdayTemplates(named: String, relationship: Relationship?): List<MessageTemplate> =
        when (relationship) {
            Relationship.PARTNER -> listOf(
                MessageTemplate(
                    TemplateTone.WARM,
                    "Happy Birthday my love$named! Thank you for making every day brighter. So grateful for you!",
                ),
                MessageTemplate(
                    TemplateTone.SHORT,
                    "Happy Birthday$named! Love you endlessly!",
                ),
                MessageTemplate(
                    TemplateTone.FORMAL,
                    "Wishing you the happiest of birthdays$named and a year filled with joy together.",
                ),
            )
            Relationship.PARENT -> listOf(
                MessageTemplate(
                    TemplateTone.WARM,
                    "Happy Birthday$named! Thank you for everything you do for us. Wishing you good health and happiness always.",
                ),
                MessageTemplate(
                    TemplateTone.SHORT,
                    "Happy Birthday$named! Wishing you a wonderful day and great health!",
                ),
                MessageTemplate(
                    TemplateTone.FORMAL,
                    "Wishing you a very happy birthday$named, filled with health, peace, and joy.",
                ),
            )
            Relationship.SIBLING, Relationship.FAMILY -> listOf(
                MessageTemplate(
                    TemplateTone.WARM,
                    "Happy Birthday$named! Hope today brings lots of laughs, cake, and great memories with family.",
                ),
                MessageTemplate(
                    TemplateTone.SHORT,
                    "Happy Birthday$named! Have the best day!",
                ),
                MessageTemplate(
                    TemplateTone.FORMAL,
                    "Warmest birthday wishes to you$named. Wishing you health and happiness in the year ahead.",
                ),
            )
            Relationship.FRIEND, Relationship.CLASSMATE -> listOf(
                MessageTemplate(
                    TemplateTone.WARM,
                    "Happy Birthday$named! Hope you celebrate big today—let's catch up soon!",
                ),
                MessageTemplate(
                    TemplateTone.SHORT,
                    "Happy Birthday$named! Have an awesome day!",
                ),
                MessageTemplate(
                    TemplateTone.FORMAL,
                    "Wishing you a very happy birthday$named and a great year ahead.",
                ),
            )
            Relationship.COLLEAGUE -> listOf(
                MessageTemplate(
                    TemplateTone.WARM,
                    "Happy Birthday$named! Wishing you a great day and a fantastic year ahead.",
                ),
                MessageTemplate(
                    TemplateTone.SHORT,
                    "Happy Birthday$named! Hope you have a great day!",
                ),
                MessageTemplate(
                    TemplateTone.FORMAL,
                    "Wishing you a very happy birthday$named and continued success in the year ahead.",
                ),
            )
            Relationship.BOSS -> listOf(
                MessageTemplate(
                    TemplateTone.WARM,
                    "Happy Birthday$named! Thank you for your guidance and support—wishing you a wonderful year ahead.",
                ),
                MessageTemplate(
                    TemplateTone.SHORT,
                    "Happy Birthday$named! Wishing you a great day ahead.",
                ),
                MessageTemplate(
                    TemplateTone.FORMAL,
                    "Wishing you a very happy birthday$named, along with good health and continued success in the year ahead.",
                ),
            )
            null -> listOf(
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
        }

    private fun anniversaryTemplates(named: String, relationship: Relationship?): List<MessageTemplate> =
        when (relationship) {
            Relationship.PARTNER -> listOf(
                MessageTemplate(
                    TemplateTone.WARM,
                    "Happy Anniversary$named! Every year with you is my favorite—here's to many more together.",
                ),
                MessageTemplate(
                    TemplateTone.SHORT,
                    "Happy Anniversary my love$named!",
                ),
                MessageTemplate(
                    TemplateTone.FORMAL,
                    "Wishing us a very happy anniversary$named and many more wonderful years ahead.",
                ),
            )
            Relationship.COLLEAGUE, Relationship.BOSS -> listOf(
                MessageTemplate(
                    TemplateTone.WARM,
                    "Happy Anniversary$named! Congratulations on this milestone—wishing you continued success.",
                ),
                MessageTemplate(
                    TemplateTone.SHORT,
                    "Happy Anniversary$named! Congrats on the milestone!",
                ),
                MessageTemplate(
                    TemplateTone.FORMAL,
                    "Congratulations on your anniversary$named. Wishing you continued success and fulfillment ahead.",
                ),
            )
            else -> listOf(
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
