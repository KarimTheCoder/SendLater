package com.envobyte.autotext

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.envobyte.autotext.presentation.automation.notification.SendNotifications
import com.envobyte.autotext.presentation.ui.navigation.AutoTextNavHost
import com.envobyte.autotext.presentation.ui.theme.AutoTextTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialMessageId = intent?.getLongExtra(SendNotifications.EXTRA_MESSAGE_ID, -1L)
            ?.takeIf { it > 0L }
        setContent {
            AutoTextTheme {
                AutoTextNavHost(initialMessageId = initialMessageId)
            }
        }
    }
}
