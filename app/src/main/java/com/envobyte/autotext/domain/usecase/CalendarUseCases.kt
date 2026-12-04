package com.envobyte.autotext.domain.usecase

import com.envobyte.autotext.domain.gateway.CalendarPreferences
import com.envobyte.autotext.domain.model.DateSource
import com.envobyte.autotext.domain.model.HiddenDateRule
import com.envobyte.autotext.domain.model.ImportantDate
import com.envobyte.autotext.domain.model.MessageStatus
import com.envobyte.autotext.domain.model.PhoneOption
import com.envobyte.autotext.domain.model.ScheduledMessage
import com.envobyte.autotext.domain.model.UpcomingImportantDate
import com.envobyte.autotext.domain.model.nextOccurrenceOnOrAfter
import com.envobyte.autotext.domain.model.normalizeEventPersonKey
import com.envobyte.autotext.domain.repository.HiddenDatesRepository
import com.envobyte.autotext.domain.repository.ImportantDatesRepository
import com.envobyte.autotext.domain.repository.MessageRepository
import com.envobyte.autotext.domain.time.TimeProvider
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Merges Contacts and Calendar important dates on-device without duplicates. */
object ImportantDateMerger {
    private data class MergeKey(
        val personKey: String,
        val month: Int,
        val dayOfMonth: Int,
    )

    fun merge(
        contactDates: List<ImportantDate>,
        calendarDates: List<ImportantDate>,
        uniqueContactPhonesByNormalizedName: Map<String, List<PhoneOption>> = emptyMap(),
    ): List<ImportantDate> {
        val byKey = linkedMapOf<MergeKey, ImportantDate>()

        for (contactDate in contactDates) {
            val key = MergeKey(
                personKey = normalizeEventPersonKey(contactDate.personName),
                month = contactDate.month,
                dayOfMonth = contactDate.dayOfMonth,
            )
            val existing = byKey[key]
            if (existing == null) {
                byKey[key] = contactDate
            } else if (existing.phoneOptions.isEmpty() && contactDate.phoneOptions.isNotEmpty()) {
                byKey[key] = existing.copy(phoneOptions = contactDate.phoneOptions)
            }
        }

        for (calendarDate in calendarDates) {
            val normName = normalizeEventPersonKey(calendarDate.personName)
            val key = MergeKey(
                personKey = normName,
                month = calendarDate.month,
                dayOfMonth = calendarDate.dayOfMonth,
            )
            val existing = byKey[key]
            if (existing != null && existing.source == DateSource.CONTACTS) {
                continue
            }
            if (existing == null) {
                val matchedPhones = if (calendarDate.phoneOptions.isNotEmpty()) {
                    calendarDate.phoneOptions
                } else {
                    uniqueContactPhonesByNormalizedName[normName].orEmpty()
                }
                byKey[key] = calendarDate.copy(phoneOptions = matchedPhones)
            }
        }

        return byKey.values.toList()
    }
}

class BuildUpcomingImportantDates {

    operator fun invoke(
        dates: List<ImportantDate>,
        scheduledMessages: List<ScheduledMessage>,
        hiddenRules: List<HiddenDateRule>,
        today: LocalDate,
    ): List<UpcomingImportantDate> {
        val rulesByKey = hiddenRules.associateBy(HiddenDateRule::eventKey)

        return dates.map { date ->
            val occurrence = nextOccurrenceOnOrAfter(date.month, date.dayOfMonth, today)
            val daysUntil = ChronoUnit.DAYS.between(today, occurrence)
            val matchedMessageId = findScheduledMatchId(date, occurrence, scheduledMessages)
            val rule = rulesByKey[date.eventKey]?.takeIf {
                it.hiddenForYear == null || it.hiddenForYear == occurrence.year
            }
            UpcomingImportantDate(
                date = date,
                nextOccurrence = occurrence,
                daysUntil = daysUntil,
                scheduledMessageId = matchedMessageId,
                hiddenRule = rule,
            )
        }.sortedWith(
            compareBy<UpcomingImportantDate>({ it.daysUntil }, { it.date.personName.lowercase() }),
        )
    }

    private fun findScheduledMatchId(
        date: ImportantDate,
        occurrence: LocalDate,
        scheduledMessages: List<ScheduledMessage>,
    ): Long? {
        val directMatch = scheduledMessages.firstOrNull { msg ->
            msg.sourceEventKey == date.eventKey && isActiveOrSentForYear(msg, occurrence.year)
        }
        if (directMatch != null) return directMatch.id

        val eventPhones = date.phoneOptions.mapNotNull { normalizeDigits(it.number) }.toSet()
        if (eventPhones.isEmpty()) return null

        val fallbackMatch = scheduledMessages.firstOrNull { msg ->
            msg.status in ACTIVE_STATUSES &&
                msg.anchor.monthValue == occurrence.monthValue &&
                msg.anchor.dayOfMonth == occurrence.dayOfMonth &&
                msg.recipients.any { recipient ->
                    val normalized = normalizeDigits(recipient.address)
                    normalized != null && normalized in eventPhones
                }
        }
        return fallbackMatch?.id
    }

    private fun isActiveOrSentForYear(message: ScheduledMessage, targetYear: Int): Boolean {
        if (message.status in ACTIVE_STATUSES) return true
        if (message.status == MessageStatus.SENT) {
            val sentYear = message.lastSentAt?.atZone(message.zoneId)?.year ?: message.anchor.year
            return sentYear == targetYear
        }
        return false
    }

    private fun normalizeDigits(phone: String): String? {
        val digits = phone.filter(Char::isDigit)
        if (digits.length < MIN_PHONE_MATCH_DIGITS) return null
        return if (digits.length > COMPARE_DIGITS) digits.takeLast(COMPARE_DIGITS) else digits
    }

    private companion object {
        val ACTIVE_STATUSES = setOf(
            MessageStatus.SCHEDULED,
            MessageStatus.SENDING,
            MessageStatus.NEEDS_ACTION,
            MessageStatus.PAUSED,
        )
        const val MIN_PHONE_MATCH_DIGITS = 7
        const val COMPARE_DIGITS = 10
    }
}

class ManageHiddenDates(
    private val repository: HiddenDatesRepository,
) {
    suspend fun hideForYear(eventKey: String, year: Int) {
        repository.hide(HiddenDateRule(eventKey = eventKey, hiddenForYear = year))
    }

    suspend fun ignorePermanently(eventKey: String) {
        repository.hide(HiddenDateRule(eventKey = eventKey, hiddenForYear = null))
    }

    suspend fun unhide(eventKey: String) {
        repository.unhide(eventKey)
    }
}

data class DueCalendarReminder(
    val upcoming: UpcomingImportantDate,
    val leadDays: Int,
    val marker: String,
)

class FindDueCalendarReminders(
    private val importantDatesRepository: ImportantDatesRepository,
    private val messageRepository: MessageRepository,
    private val hiddenDatesRepository: HiddenDatesRepository,
    private val buildUpcoming: BuildUpcomingImportantDates,
    private val calendarPreferences: CalendarPreferences,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(): List<DueCalendarReminder> {
        if (!calendarPreferences.isRemindersEnabled()) return emptyList()

        val dates = importantDatesRepository.fetchDeviceImportantDates()
        if (dates.isEmpty()) return emptyList()

        val today = time.now().atZone(time.zone()).toLocalDate()
        val upcoming = buildUpcoming(
            dates = dates,
            scheduledMessages = messageRepository.getAll(),
            hiddenRules = hiddenDatesRepository.getAll(),
            today = today,
        )
        val alreadyNotified = calendarPreferences.getNotifiedMarkers()

        return upcoming.mapNotNull { item ->
            if (item.isScheduled || item.isHidden) return@mapNotNull null
            if (item.daysUntil !in REMINDER_LEAD_DAYS) return@mapNotNull null
            val lead = item.daysUntil.toInt()
            val marker = "${item.date.eventKey}:${item.nextOccurrence}:$lead"
            if (marker in alreadyNotified) return@mapNotNull null
            DueCalendarReminder(
                upcoming = item,
                leadDays = lead,
                marker = marker,
            )
        }
    }

    private companion object {
        val REMINDER_LEAD_DAYS = setOf(0L, 2L)
    }
}

/** Next local 9:00 AM strictly after [now] for the daily calendar suggestion check. */
fun nextDailyReminderInstant(now: Instant, zone: ZoneId): Instant {
    val zoned = now.atZone(zone)
    val nineAmToday = zoned.toLocalDate().atTime(LocalTime.of(9, 0)).atZone(zone)
    val next = if (nineAmToday.toInstant().isAfter(now)) {
        nineAmToday
    } else {
        nineAmToday.plusDays(1)
    }
    return next.toInstant()
}
