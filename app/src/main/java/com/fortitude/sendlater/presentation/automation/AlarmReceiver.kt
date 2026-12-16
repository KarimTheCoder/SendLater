package com.fortitude.sendlater.presentation.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fortitude.sendlater.di.ApplicationScope
import com.fortitude.sendlater.domain.usecase.HandleAlarmFired
import com.fortitude.sendlater.presentation.automation.notification.SendNotifications
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Fires when a scheduled alarm triggers: rings the alarm and presents [ScheduledAlarmActivity]
 * (over the lock screen via Full-Screen Intent, and via direct start when unlocked) so the user
 * can choose Send, Snooze (5 min), or Reject.
 */
@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var handleAlarmFired: HandleAlarmFired
    @Inject lateinit var alarmRinger: AlarmRinger
    @Inject lateinit var notifications: SendNotifications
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
                    try {
                        context.startActivity(ScheduledAlarmActivity.intent(context, message.id))
                    } catch (_: Exception) {
                        // Full-screen / high-priority notification remains active for the user.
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
