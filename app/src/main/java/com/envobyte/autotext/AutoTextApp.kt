package com.envobyte.autotext

import android.app.Application
import com.envobyte.autotext.di.ApplicationScope
import com.envobyte.autotext.domain.gateway.CalendarPreferences
import com.envobyte.autotext.domain.gateway.SystemCapabilities
import com.envobyte.autotext.domain.scheduler.CalendarReminderScheduler
import com.envobyte.autotext.domain.time.TimeProvider
import com.envobyte.autotext.domain.usecase.nextDailyReminderInstant
import com.envobyte.autotext.presentation.automation.notification.SendNotifications
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class AutoTextApp : Application() {

    @Inject lateinit var notifications: SendNotifications
    @Inject lateinit var calendarPreferences: CalendarPreferences
    @Inject lateinit var calendarReminderScheduler: CalendarReminderScheduler
    @Inject lateinit var capabilities: SystemCapabilities
    @Inject lateinit var time: TimeProvider
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        notifications.createChannels()
        scope.launch {
            if (calendarPreferences.isAnyReminderEnabled() &&
                (capabilities.hasContactsPermission() || capabilities.hasCalendarPermission())
            ) {
                calendarReminderScheduler.scheduleDailyCheck(
                    nextDailyReminderInstant(time.now(), time.zone()),
                )
            }
        }
    }
}
