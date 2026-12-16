package com.fortitude.sendlater.presentation.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fortitude.sendlater.di.ApplicationScope
import com.fortitude.sendlater.domain.gateway.CalendarPreferences
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.scheduler.CalendarReminderScheduler
import com.fortitude.sendlater.domain.time.TimeProvider
import com.fortitude.sendlater.domain.usecase.FindDueCalendarReminders
import com.fortitude.sendlater.domain.usecase.nextDailyReminderInstant
import com.fortitude.sendlater.presentation.automation.notification.SendNotifications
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
