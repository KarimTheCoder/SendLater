package com.fortitude.sendlater.presentation.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fortitude.sendlater.di.ApplicationScope
import com.fortitude.sendlater.domain.gateway.CalendarPreferences
import com.fortitude.sendlater.domain.scheduler.CalendarReminderScheduler
import com.fortitude.sendlater.domain.time.TimeProvider
import com.fortitude.sendlater.domain.usecase.RescheduleAll
import com.fortitude.sendlater.domain.usecase.nextDailyReminderInstant
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var rescheduleAll: RescheduleAll
    @Inject lateinit var calendarPreferences: CalendarPreferences
    @Inject lateinit var calendarReminderScheduler: CalendarReminderScheduler
    @Inject lateinit var time: TimeProvider
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in HANDLED_ACTIONS) return

        val pendingResult = goAsync()
        scope.launch {
            try {
                rescheduleAll()
                if (calendarPreferences.isAnyReminderEnabled()) {
                    calendarReminderScheduler.scheduleDailyCheck(
                        nextDailyReminderInstant(time.now(), time.zone()),
                    )
                } else {
                    calendarReminderScheduler.cancelDailyCheck()
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
