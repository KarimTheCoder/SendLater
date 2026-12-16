package com.fortitude.sendlater.data.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import com.fortitude.sendlater.domain.scheduler.CalendarReminderScheduler
import com.fortitude.sendlater.presentation.automation.CalendarReminderReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject

/** Schedules the once-daily inexact background check for upcoming unscheduled important dates. */
class AlarmCalendarReminderScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : CalendarReminderScheduler {

    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    override fun scheduleDailyCheck(at: Instant) {
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            at.toEpochMilli(),
            pendingIntent(),
        )
    }

    override fun cancelDailyCheck() {
        alarmManager.cancel(pendingIntent())
    }

    private fun pendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        CalendarReminderReceiver.intent(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val REQUEST_CODE = 200_001
    }
}
