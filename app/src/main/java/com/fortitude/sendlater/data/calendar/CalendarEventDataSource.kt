package com.fortitude.sendlater.data.calendar

import android.content.Context
import android.provider.CalendarContract
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.model.DateSource
import com.fortitude.sendlater.domain.model.ImportantDate
import com.fortitude.sendlater.domain.model.OccasionType
import com.fortitude.sendlater.domain.model.buildImportantDateKey
import com.fortitude.sendlater.domain.time.TimeProvider
import com.fortitude.sendlater.domain.usecase.RelationshipDetector
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import javax.inject.Inject

class CalendarEventDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val capabilities: SystemCapabilities,
    private val time: TimeProvider,
) {
    private data class CalendarMeta(
        val displayName: String?,
        val isBirthdayCalendar: Boolean,
        val isHolidayCalendar: Boolean,
    )

    fun load(): List<ImportantDate> {
        if (!capabilities.hasCalendarPermission()) return emptyList()
        return try {
            val calendars = loadCalendars()
            if (calendars.isEmpty()) return emptyList()
            loadInstances(calendars)
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    private fun loadCalendars(): Map<Long, CalendarMeta> {
        val result = hashMapOf<Long, CalendarMeta>()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.VISIBLE,
        )
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            null,
            null,
            null,
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
            val accountIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
            val visibleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.VISIBLE)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val displayName = cursor.getString(nameIdx)
                val accountName = cursor.getString(accountIdx)
                val visible = cursor.getInt(visibleIdx) == 1
                val isHolidayCal = CalendarTitleParser.isHolidayCalendar(displayName, accountName)
                val isBirthdayCal = CalendarTitleParser.isBirthdayOrAnniversaryCalendar(displayName, accountName)
                if (visible || isBirthdayCal) {
                    result[id] = CalendarMeta(
                        displayName = displayName,
                        isBirthdayCalendar = isBirthdayCal,
                        isHolidayCalendar = isHolidayCal,
                    )
                }
            }
        }
        return result
    }

    private fun loadInstances(calendars: Map<Long, CalendarMeta>): List<ImportantDate> {
        val zone = time.zone()
        val today = time.now().atZone(zone).toLocalDate()
        val startMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val endMillis = today.plusDays(366).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.EVENT_TIMEZONE,
        )
        val datesByKey = linkedMapOf<String, ImportantDate>()
        CalendarContract.Instances.query(
            context.contentResolver,
            projection,
            startMillis,
            endMillis,
        )?.use { cursor ->
            val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
            val descIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DESCRIPTION)
            val beginIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
            val allDayIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
            val calIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
            val tzIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_TIMEZONE)

            while (cursor.moveToNext()) {
                val calId = cursor.getLong(calIdIdx)
                val meta = calendars[calId] ?: continue
                val title = cursor.getString(titleIdx)?.trim().orEmpty()
                val description = cursor.getString(descIdx)?.trim()
                val parsed = CalendarTitleParser.parse(
                    title = title,
                    fromBirthdayCalendar = meta.isBirthdayCalendar,
                    fromHolidayCalendar = meta.isHolidayCalendar,
                ) ?: continue

                val beginMillis = cursor.getLong(beginIdx)
                val isAllDay = cursor.getInt(allDayIdx) == 1
                // All-day events in CalendarProvider are stored in UTC midnight; convert using UTC
                // so timezones never shift the day by +/- 1.
                val dateZone = if (isAllDay) {
                    ZoneOffset.UTC
                } else {
                    cursor.getString(tzIdx)?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: zone
                }
                val localDate = Instant.ofEpochMilli(beginMillis).atZone(dateZone).toLocalDate()
                if (localDate.isBefore(today)) continue

                val key = buildImportantDateKey(
                    occasion = parsed.occasion,
                    personName = parsed.personName,
                    month = localDate.monthValue,
                    dayOfMonth = localDate.dayOfMonth,
                )
                val isHoliday = parsed.occasion == OccasionType.HOLIDAY
                val existing = datesByKey[key]
                val shouldWrite = if (isHoliday) {
                    existing == null || existing.exactDate == null || localDate.isBefore(existing.exactDate)
                } else {
                    existing == null
                }
                if (shouldWrite) {
                    val detected = if (isHoliday) {
                        null
                    } else {
                        RelationshipDetector.detectFromText(
                            title = title,
                            description = description,
                            calendarDisplayName = meta.displayName,
                        ) ?: RelationshipDetector.detectFromContactName(parsed.personName)
                    }
                    datesByKey[key] = ImportantDate(
                        eventKey = key,
                        title = if (isHoliday) parsed.personName else title,
                        personName = parsed.personName,
                        occasion = parsed.occasion,
                        month = localDate.monthValue,
                        dayOfMonth = localDate.dayOfMonth,
                        originYear = null,
                        source = DateSource.CALENDAR,
                        phoneOptions = emptyList(),
                        detectedRelationship = detected,
                        exactDate = if (isHoliday) localDate else null,
                    )
                }
            }
        }
        return datesByKey.values.toList()
    }
}
