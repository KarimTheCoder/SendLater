package com.envobyte.autotext

import android.app.Application
import com.envobyte.autotext.presentation.automation.notification.SendNotifications
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class AutoTextApp : Application() {

    @Inject lateinit var notifications: SendNotifications

    override fun onCreate() {
        super.onCreate()
        notifications.createChannels()
    }
}
