package com.fortitude.sendlater

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.fortitude.sendlater.domain.model.OccasionType
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.presentation.automation.notification.SendNotifications
import com.fortitude.sendlater.presentation.ui.calendar.ComposePrefill
import com.fortitude.sendlater.presentation.ui.navigation.AutoTextNavHost
import com.fortitude.sendlater.presentation.ui.navigation.LaunchDestination
import com.fortitude.sendlater.presentation.ui.navigation.MainViewModel
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val mainViewModel: MainViewModel by viewModels()
    private var launchDestination by mutableStateOf<LaunchDestination?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { mainViewModel.startRoute.value == null }
        splashScreen.setOnExitAnimationListener { splashScreenView ->
            splashScreenView.view.animate()
                .alpha(0f)
                .setDuration(200L)
                .withEndAction { splashScreenView.remove() }
                .start()
        }
        enableEdgeToEdge()
        launchDestination = parseDestination(intent)
        setContent {
            AutoTextTheme {
                AutoTextNavHost(
                    launchDestination = launchDestination,
                    mainViewModel = mainViewModel,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseDestination(intent)?.let { launchDestination = it }
    }

    private fun parseDestination(intent: Intent?): LaunchDestination? {
        if (intent == null) return null
        val msgId = intent.getLongExtra(SendNotifications.EXTRA_MESSAGE_ID, -1L)
        if (msgId > 0L) return LaunchDestination.Detail(msgId)
        if (intent.getBooleanExtra(SendNotifications.EXTRA_OPEN_CALENDAR_TAB, false)) {
            return LaunchDestination.CalendarTab
        }
        val dateIso = intent.getStringExtra(SendNotifications.EXTRA_PREFILL_DATE_ISO).orEmpty()
        val eventKey = intent.getStringExtra(SendNotifications.EXTRA_PREFILL_EVENT_KEY).orEmpty()
        if (dateIso.isNotBlank() && eventKey.isNotBlank()) {
            val occasion = runCatching {
                OccasionType.valueOf(
                    intent.getStringExtra(SendNotifications.EXTRA_PREFILL_OCCASION).orEmpty(),
                )
            }.getOrDefault(OccasionType.BIRTHDAY)
            return LaunchDestination.Prefill(
                ComposePrefill(
                    eventKey = eventKey,
                    recipientAddress = intent.getStringExtra(SendNotifications.EXTRA_PREFILL_ADDRESS)
                        ?.takeIf { it.isNotBlank() },
                    recipientName = intent.getStringExtra(SendNotifications.EXTRA_PREFILL_NAME)
                        ?.takeIf { it.isNotBlank() },
                    dateIso = dateIso,
                    occasion = occasion,
                    personName = intent.getStringExtra(SendNotifications.EXTRA_PREFILL_PERSON_NAME).orEmpty(),
                    relationship = runCatching {
                        Relationship.valueOf(
                            intent.getStringExtra(SendNotifications.EXTRA_PREFILL_RELATIONSHIP).orEmpty(),
                        )
                    }.getOrNull(),
                ),
            )
        }
        return null
    }
}
