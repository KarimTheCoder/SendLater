package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.gateway.CalendarPreferences
import com.fortitude.sendlater.domain.model.DateSource
import com.fortitude.sendlater.domain.model.DetectedRelationship
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.HiddenDateRule
import com.fortitude.sendlater.domain.model.ImportantDate
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.PersonWithGroups
import com.fortitude.sendlater.domain.model.PhoneOption
import com.fortitude.sendlater.domain.model.RelationshipOverride
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.UpcomingImportantDate
import com.fortitude.sendlater.domain.model.nextOccurrenceOnOrAfter
import com.fortitude.sendlater.domain.model.normalizeEventPersonKey
import com.fortitude.sendlater.domain.repository.HiddenDatesRepository
import com.fortitude.sendlater.domain.repository.ImportantDatesRepository
import com.fortitude.sendlater.domain.repository.MessageRepository
import com.fortitude.sendlater.domain.time.TimeProvider
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Merges Contacts and Calendar important dates on-device without duplicates. */
object ImportantDateMerger {
    private data class MergeKey(
        val isHoliday: Boolean,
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
                isHoliday = contactDate.isHoliday,
                personKey = normalizeEventPersonKey(contactDate.personName),
                month = if (contactDate.isHoliday) 0 else contactDate.month,
                dayOfMonth = if (contactDate.isHoliday) 0 else contactDate.dayOfMonth,
            )
            val existing = byKey[key]
            if (existing == null) {
                byKey[key] = contactDate
            } else {
                val mergedPhones = existing.phoneOptions.ifEmpty { contactDate.phoneOptions }
                val mergedRel = pickHigherPriority(existing.detectedRelationship, contactDate.detectedRelationship)
                byKey[key] = existing.copy(phoneOptions = mergedPhones, detectedRelationship = mergedRel)
            }
        }

        for (calendarDate in calendarDates) {
            val normName = normalizeEventPersonKey(calendarDate.personName)
            val key = MergeKey(
                isHoliday = calendarDate.isHoliday,
                personKey = normName,
                month = if (calendarDate.isHoliday) 0 else calendarDate.month,
                dayOfMonth = if (calendarDate.isHoliday) 0 else calendarDate.dayOfMonth,
            )
            val existing = byKey[key]
            if (existing != null && existing.source == DateSource.CONTACTS) {
                val mergedRel = pickHigherPriority(existing.detectedRelationship, calendarDate.detectedRelationship)
                if (mergedRel != existing.detectedRelationship) {
                    byKey[key] = existing.copy(detectedRelationship = mergedRel)
                }
                continue
            }
            if (existing == null) {
                val matchedPhones = when {
                    calendarDate.isHoliday -> emptyList()
                    calendarDate.phoneOptions.isNotEmpty() -> calendarDate.phoneOptions
                    else -> uniqueContactPhonesByNormalizedName[normName].orEmpty()
                }
                byKey[key] = calendarDate.copy(phoneOptions = matchedPhones)
            } else if (calendarDate.isHoliday) {
                val keepNew = calendarDate.exactDate != null &&
                    (existing.exactDate == null || calendarDate.exactDate.isBefore(existing.exactDate))
                if (keepNew) {
                    byKey[key] = calendarDate.copy(phoneOptions = emptyList())
                }
            } else {
                val mergedRel = pickHigherPriority(existing.detectedRelationship, calendarDate.detectedRelationship)
                if (mergedRel != existing.detectedRelationship) {
                    byKey[key] = existing.copy(detectedRelationship = mergedRel)
                }
            }
        }

        return byKey.values.toList()
    }

    private fun pickHigherPriority(
        first: DetectedRelationship?,
        second: DetectedRelationship?,
    ): DetectedRelationship? = when {
        first == null -> second
        second == null -> first
        second.source.detectionPriority > first.source.detectionPriority -> second
        else -> first
    }
}

class BuildUpcomingImportantDates(
    private val buildGroupSuggestions: BuildGroupSuggestions = BuildGroupSuggestions(),
) {

    operator fun invoke(
        dates: List<ImportantDate>,
        scheduledMessages: List<ScheduledMessage>,
        hiddenRules: List<HiddenDateRule>,
        today: LocalDate,
        peopleWithGroups: List<PersonWithGroups> = emptyList(),
        groupsWithMembers: List<GroupWithMembers> = emptyList(),
        relationshipOverrides: List<RelationshipOverride> = emptyList(),
        dismissedSuggestions: Set<String> = emptySet(),
    ): List<UpcomingImportantDate> {
        val rulesByKey = hiddenRules.associateBy(HiddenDateRule::eventKey)
        val overridesByKey = relationshipOverrides.associateBy(RelationshipOverride::personKey)

        return dates.map { date ->
            val occurrence = date.exactDate?.takeIf { !it.isBefore(today) }
                ?: nextOccurrenceOnOrAfter(date.month, date.dayOfMonth, today)
            val daysUntil = ChronoUnit.DAYS.between(today, occurrence)
            val matchedMessages = findScheduledMatches(date, occurrence, scheduledMessages)
            val rule = rulesByKey[date.eventKey]?.takeIf {
                it.hiddenForYear == null || it.hiddenForYear == occurrence.year
            }
            val resolvedRel = if (date.isHoliday) {
                null
            } else {
                RelationshipResolver.resolve(date, peopleWithGroups, overridesByKey)
            }
            val suggestion = if (date.isHoliday) {
                null
            } else {
                buildGroupSuggestions.singleForDate(
                    date = date,
                    resolved = resolvedRel,
                    peopleWithGroups = peopleWithGroups,
                    groupsWithMembers = groupsWithMembers,
                    dismissedSuggestions = dismissedSuggestions,
                )
            }
            UpcomingImportantDate(
                date = date,
                nextOccurrence = occurrence,
                daysUntil = daysUntil,
                scheduledMessageId = matchedMessages.firstOrNull()?.id,
                hiddenRule = rule,
                relationship = resolvedRel?.relationship,
                relationshipSource = resolvedRel?.source,
                groupSuggestion = suggestion,
                scheduledMessages = matchedMessages,
            )
        }.sortedWith(
            compareBy<UpcomingImportantDate>({ it.daysUntil }, { it.date.personName.lowercase() }),
        )
    }

    private fun findScheduledMatches(
        date: ImportantDate,
        occurrence: LocalDate,
        scheduledMessages: List<ScheduledMessage>,
    ): List<ScheduledMessage> {
        val directMatches = scheduledMessages
            .filter { msg -> msg.sourceEventKey == date.eventKey && isActiveOrSentForYear(msg, occurrence.year) }
            .sortedBy(ScheduledMessage::anchor)
        if (directMatches.isNotEmpty()) return directMatches
        if (date.isHoliday) return emptyList()

        val eventPhones = date.phoneOptions.mapNotNull { normalizeDigits(it.number) }.toSet()
        if (eventPhones.isEmpty()) return emptyList()

        val fallbackMatch = scheduledMessages.firstOrNull { msg ->
            msg.status in ACTIVE_STATUSES &&
                msg.anchor.monthValue == occurrence.monthValue &&
                msg.anchor.dayOfMonth == occurrence.dayOfMonth &&
                msg.recipients.any { recipient ->
                    val normalized = normalizeDigits(recipient.address)
                    normalized != null && normalized in eventPhones
                }
        }
        return listOfNotNull(fallbackMatch)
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
        val personalEnabled = calendarPreferences.isRemindersEnabled()
        val holidayEnabled = calendarPreferences.isHolidayRemindersEnabled()
        if (!personalEnabled && !holidayEnabled) return emptyList()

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
            if ((item.isHoliday && !holidayEnabled) || (!item.isHoliday && !personalEnabled)) {
                return@mapNotNull null
            }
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
