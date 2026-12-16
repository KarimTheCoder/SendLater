package com.fortitude.sendlater.presentation.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fortitude.sendlater.di.ApplicationScope
import com.fortitude.sendlater.domain.usecase.RejectScheduledMessage
import com.fortitude.sendlater.domain.usecase.SnoozeScheduledMessage
import com.fortitude.sendlater.presentation.automation.notification.SendNotifications
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Handles Snooze, Reject, and swipe-dismiss actions from the ringing alarm notification. */
@AndroidEntryPoint
class AlarmActionReceiver : BroadcastReceiver() {

    @Inject lateinit var alarmRinger: AlarmRinger
    @Inject lateinit var notifications: SendNotifications
    @Inject lateinit var snoozeScheduledMessage: SnoozeScheduledMessage
    @Inject lateinit var rejectScheduledMessage: RejectScheduledMessage
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val messageId = intent.getLongExtra(EXTRA_MESSAGE_ID, -1L)
        if (messageId <= 0L) return

        alarmRinger.stop(messageId)
        notifications.cancelScheduledAlarm(messageId)

        val action = intent.action ?: return
        if (action == ACTION_DISMISS) return

        val pendingResult = goAsync()
        scope.launch {
            try {
                when (action) {
                    ACTION_SNOOZE -> snoozeScheduledMessage(messageId)
                    ACTION_REJECT -> rejectScheduledMessage(messageId)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_SNOOZE = "com.fortitude.sendlater.ACTION_ALARM_SNOOZE"
        const val ACTION_REJECT = "com.fortitude.sendlater.ACTION_ALARM_REJECT"
        const val ACTION_DISMISS = "com.fortitude.sendlater.ACTION_ALARM_DISMISS"
        private const val EXTRA_MESSAGE_ID = "message_id"

        fun intent(context: Context, messageId: Long, action: String): Intent =
            Intent(context, AlarmActionReceiver::class.java)
                .setAction(action)
                .putExtra(EXTRA_MESSAGE_ID, messageId)
    }
}
