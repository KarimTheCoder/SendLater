package com.fortitude.sendlater

import android.app.Application
import com.fortitude.sendlater.di.ApplicationScope
import com.fortitude.sendlater.domain.gateway.CalendarPreferences
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.scheduler.CalendarReminderScheduler
import com.fortitude.sendlater.domain.time.TimeProvider
import com.fortitude.sendlater.domain.usecase.nextDailyReminderInstant
import com.fortitude.sendlater.presentation.automation.notification.SendNotifications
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
