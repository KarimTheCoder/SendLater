package com.envobyte.autotext.presentation.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.envobyte.autotext.di.ApplicationScope
import com.envobyte.autotext.domain.gateway.CalendarPreferences
import com.envobyte.autotext.domain.gateway.SystemCapabilities
import com.envobyte.autotext.domain.scheduler.CalendarReminderScheduler
import com.envobyte.autotext.domain.time.TimeProvider
import com.envobyte.autotext.domain.usecase.FindDueCalendarReminders
import com.envobyte.autotext.domain.usecase.nextDailyReminderInstant
import com.envobyte.autotext.presentation.automation.notification.SendNotifications
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class CalendarReminderReceiver : BroadcastReceiver() {

    @Inject lateinit var findDueCalendarReminders: FindDueCalendarReminders
    @Inject lateinit var calendarPreferences: CalendarPreferences
    @Inject lateinit var scheduler: CalendarReminderScheduler
    @Inject lateinit var notifications: SendNotifications
    @Inject lateinit var capabilities: SystemCapabilities
    @Inject lateinit var time: TimeProvider
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        scope.launch {
            try {
                if (capabilities.hasContactsPermission() || capabilities.hasCalendarPermission()) {
                    val due = findDueCalendarReminders()
                    due.forEach(notifications::notifyCalendarReminder)
                    calendarPreferences.addNotifiedMarkers(due.map { it.marker }.toSet())
                }
                if (calendarPreferences.isAnyReminderEnabled()) {
                    scheduler.scheduleDailyCheck(nextDailyReminderInstant(time.now(), time.zone()))
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun intent(context: Context): Intent = Intent(context, CalendarReminderReceiver::class.java)
    }
}
