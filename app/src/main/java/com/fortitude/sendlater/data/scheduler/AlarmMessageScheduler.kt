package com.fortitude.sendlater.data.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.fortitude.sendlater.domain.scheduler.MessageScheduler
import com.fortitude.sendlater.presentation.automation.AlarmReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject

/**
 * Exact alarms when the user granted SCHEDULE_EXACT_ALARM; otherwise a short inexact window
 * so messages are still delivered, only less precisely.
 */
class AlarmMessageScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : MessageScheduler {

    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    override fun schedule(messageId: Long, at: Instant) {
        val trigger = at.toEpochMilli()
        val operation = pendingIntent(messageId)
        if (canScheduleExact()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, operation)
        } else {
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, trigger, INEXACT_WINDOW_MS, operation)
        }
    }

    override fun cancel(messageId: Long) {
        alarmManager.cancel(pendingIntent(messageId))
    }

    private fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    private fun pendingIntent(messageId: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        messageId.toInt(),
        AlarmReceiver.intent(context, messageId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val INEXACT_WINDOW_MS = 5 * 60 * 1000L
    }
}
