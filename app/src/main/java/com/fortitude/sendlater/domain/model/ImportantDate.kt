package com.fortitude.sendlater.domain.model

import java.time.LocalDate
import java.time.YearMonth

enum class OccasionType {
    BIRTHDAY,
    ANNIVERSARY,
    SPECIAL_DATE,
    HOLIDAY,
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
    val exactDate: LocalDate? = null,
) {
    val isHoliday: Boolean get() = occasion == OccasionType.HOLIDAY
}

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
    val scheduledMessages: List<ScheduledMessage> = emptyList(),
) {
    val isHoliday: Boolean get() = date.isHoliday
    val scheduledCount: Int get() = if (scheduledMessages.isNotEmpty()) scheduledMessages.size else if (scheduledMessageId != null) 1 else 0
    val isScheduled: Boolean get() = scheduledCount > 0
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
            OccasionType.HOLIDAY -> holidayTemplates(personName.trim(), relationship)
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

    private fun holidayTemplates(holidayName: String, relationship: Relationship?): List<MessageTemplate> {
        val display = holidayName.ifEmpty { "the Holidays" }
        val normalized = normalizeEventPersonKey(display)
        val base = curatedHolidayBase(display, normalized)
        val warmText = when (relationship) {
            Relationship.PARTNER -> "${base.warm} So grateful to celebrate this day with you!"
            Relationship.PARENT, Relationship.SIBLING, Relationship.FAMILY ->
                "${base.warm} Sending lots of love to you and the family."
            else -> base.warm
        }
        val formalText = when (relationship) {
            Relationship.BOSS -> "Warmest wishes on $display. Wishing you and yours peace, health, and continued success."
            else -> base.formal
        }
        return listOf(
            MessageTemplate(TemplateTone.WARM, warmText),
            MessageTemplate(TemplateTone.SHORT, base.short),
            MessageTemplate(TemplateTone.FORMAL, formalText),
        )
    }

    private data class HolidayTemplateTriplet(
        val warm: String,
        val short: String,
        val formal: String,
    )

    private fun curatedHolidayBase(display: String, normalized: String): HolidayTemplateTriplet = when {
        normalized.containsAny("pohela boishakh", "pahela baishakh", "bengali new year", "noboborsho") -> HolidayTemplateTriplet(
            warm = "Shubho Noboborsho! Wishing you a joyful Pohela Boishakh filled with peace, prosperity, and new beginnings.",
            short = "Shubho Noboborsho! Happy Pohela Boishakh!",
            formal = "Warmest wishes on Pohela Boishakh. Wishing you a prosperous and joyful Bengali New Year ahead.",
        )
        normalized.containsAny("lunar new year", "chinese new year", "spring festival") -> HolidayTemplateTriplet(
            warm = "Happy Lunar New Year! Wishing you abundance, good health, and happiness all year round.",
            short = "Happy Lunar New Year! Wishing you luck and joy!",
            formal = "Warmest wishes for a prosperous, healthy, and auspicious Lunar New Year.",
        )
        "new year" in normalized -> HolidayTemplateTriplet(
            warm = "Happy New Year! Wishing you a bright, healthy, and joyful year ahead.",
            short = "Happy New Year! Cheers to the year ahead!",
            formal = "Wishing you a very happy, prosperous, and successful New Year ahead.",
        )
        normalized.containsAny("eid", "id ul fitr", "id ul adha") -> HolidayTemplateTriplet(
            warm = "Eid Mubarak! May this blessed day bring peace, joy, and countless blessings to you and your family.",
            short = "Eid Mubarak! Wishing you a joyful day!",
            formal = "Warmest Eid Mubarak wishes to you and your loved ones. May this occasion bring peace and prosperity.",
        )
        normalized.containsAny("ramadan", "ramazan") -> HolidayTemplateTriplet(
            warm = "Ramadan Mubarak! Wishing you a peaceful, blessed, and fulfilling month ahead.",
            short = "Ramadan Mubarak! Wishing you peace and blessings.",
            formal = "Warmest wishes on Ramadan. May this sacred month bring peace, health, and reflection.",
        )
        normalized.containsAny("christmas", "xmas") -> HolidayTemplateTriplet(
            warm = "Merry Christmas! Wishing you a cozy, joyful holiday surrounded by the people you love.",
            short = "Merry Christmas! Hope you have a wonderful day!",
            formal = "Wishing you a joyful Christmas and a peaceful, prosperous holiday season.",
        )
        normalized.containsAny("diwali", "deepavali") -> HolidayTemplateTriplet(
            warm = "Happy Diwali! May the festival of lights fill your home with joy, warmth, and prosperity.",
            short = "Happy Diwali! Wishing you light and joy!",
            formal = "Warmest wishes on Diwali. May this festival of lights bring peace and prosperity to you and yours.",
        )
        "holi" in normalized -> HolidayTemplateTriplet(
            warm = "Happy Holi! Wishing you a vibrant celebration filled with color, laughter, and sweet memories.",
            short = "Happy Holi! Have a colorful, joyful day!",
            formal = "Warmest wishes on the occasion of Holi. May your days be filled with joy and harmony.",
        )
        normalized.containsAny("durga puja", "bijoya", "vijayadashami", "dussehra") -> HolidayTemplateTriplet(
            warm = "Shubho Bijoya! Wishing you strength, peace, and happiness during $display.",
            short = "Happy $display! Wishing you peace and joy!",
            formal = "Warmest wishes on $display. May this auspicious occasion bring peace and prosperity.",
        )
        "thanksgiving" in normalized -> HolidayTemplateTriplet(
            warm = "Happy Thanksgiving! Grateful for you today—wishing you warmth, good food, and wonderful company.",
            short = "Happy Thanksgiving! Wishing you a great day!",
            formal = "Wishing you a very happy Thanksgiving filled with gratitude, warmth, and good company.",
        )
        "valentine" in normalized -> HolidayTemplateTriplet(
            warm = "Happy Valentine's Day! Thinking of you and wishing you a day full of love and smiles.",
            short = "Happy Valentine's Day!",
            formal = "Sending warm wishes to you on Valentine's Day.",
        )
        "mother" in normalized -> HolidayTemplateTriplet(
            warm = "Happy Mother's Day! Thank you for all the warmth, strength, and care you share every day.",
            short = "Happy Mother's Day! Wishing you the very best!",
            formal = "Warmest wishes on Mother's Day. Wishing you health, happiness, and appreciation.",
        )
        "father" in normalized -> HolidayTemplateTriplet(
            warm = "Happy Father's Day! Wishing you a relaxing day filled with gratitude and appreciation.",
            short = "Happy Father's Day! Have a wonderful day!",
            formal = "Warmest wishes on Father's Day. Wishing you good health and happiness.",
        )
        "easter" in normalized -> HolidayTemplateTriplet(
            warm = "Happy Easter! Wishing you a bright spring day filled with hope, joy, and renewal.",
            short = "Happy Easter! Have a lovely day!",
            formal = "Warmest wishes for a peaceful and joyful Easter.",
        )
        "halloween" in normalized -> HolidayTemplateTriplet(
            warm = "Happy Halloween! Hope your evening is full of fun, treats, and festive spirit.",
            short = "Happy Halloween! Have a spooky, fun night!",
            formal = "Wishing you a fun and enjoyable Halloween.",
        )
        normalized.containsAny("hanukkah", "chanukah") -> HolidayTemplateTriplet(
            warm = "Happy Hanukkah! Wishing you eight nights of light, warmth, and joyful celebration.",
            short = "Happy Hanukkah! Chag Sameach!",
            formal = "Warmest wishes for a bright and peaceful Hanukkah.",
        )
        normalized.containsAny("independence day", "national day", "victory day", "republic day", "language movement", "ekushey") -> HolidayTemplateTriplet(
            warm = "Happy $display! Wishing you a proud, peaceful, and meaningful celebration.",
            short = "Happy $display! Wishing you a great day!",
            formal = "Warmest wishes on $display. Wishing peace and prosperity on this national occasion.",
        )
        else -> HolidayTemplateTriplet(
            warm = "Happy $display! Wishing you a wonderful and joyful celebration.",
            short = "Happy $display! Have a great day!",
            formal = "Warmest wishes on $display. Wishing you a pleasant and peaceful day.",
        )
    }

    private fun String.containsAny(vararg needles: String): Boolean = needles.any { it in this }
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
    if (occasion == OccasionType.HOLIDAY) {
        val holidayKey = normalizeEventPersonKey(personName).ifEmpty { "holiday" }
        return "${occasion.name}:$holidayKey"
    }
    val personKey = normalizeEventPersonKey(personName).ifEmpty { "event" }
    val mm = month.toString().padStart(2, '0')
    val dd = dayOfMonth.toString().padStart(2, '0')
    return "${occasion.name}:$personKey:$mm-$dd"
}
