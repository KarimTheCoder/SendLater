package com.envobyte.autotext.presentation.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.envobyte.autotext.di.ApplicationScope
import com.envobyte.autotext.domain.usecase.HandleAlarmFired
import com.envobyte.autotext.presentation.automation.notification.SendNotifications
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Fires when a scheduled alarm triggers: rings the alarm and presents [ScheduledAlarmActivity]
 * (both over the lock screen via Full-Screen Intent and while unlocked via Accessibility/direct
 * launch) so the user can choose Send, Snooze (5 min), or Reject.
 */
@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var handleAlarmFired: HandleAlarmFired
    @Inject lateinit var alarmRinger: AlarmRinger
    @Inject lateinit var notifications: SendNotifications
    @Inject lateinit var bridge: SendBridge
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val messageId = intent.getLongExtra(EXTRA_MESSAGE_ID, -1L)
        if (messageId <= 0L) return

        val pendingResult = goAsync()
        scope.launch {
            try {
                val message = handleAlarmFired(messageId)
                if (message != null) {
                    alarmRinger.start(message.id)
                    notifications.notifyScheduledAlarm(message)
                    // When unlocked, launching via AccessibilityService brings the ring screen up
                    // immediately on top of any open app; fall back to direct start if allowed.
                    if (!bridge.launchAlarmScreen(message.id)) {
                        try {
                            context.startActivity(ScheduledAlarmActivity.intent(context, message.id))
                        } catch (_: Exception) {
                            // Full-screen / high-priority notification remains active for the user.
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val EXTRA_MESSAGE_ID = "message_id"

        fun intent(context: Context, messageId: Long): Intent =
            Intent(context, AlarmReceiver::class.java).putExtra(EXTRA_MESSAGE_ID, messageId)
    }
}
