package com.envobyte.autotext.presentation.automation.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.envobyte.autotext.MainActivity
import com.envobyte.autotext.R
import com.envobyte.autotext.data.launcher.DeepLinkFactory
import com.envobyte.autotext.domain.model.FailureReason
import com.envobyte.autotext.domain.model.Platform
import com.envobyte.autotext.domain.model.Recipient
import com.envobyte.autotext.domain.model.ScheduledMessage
import com.envobyte.autotext.presentation.automation.AlarmActionReceiver
import com.envobyte.autotext.presentation.automation.ScheduledAlarmActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SendNotifications @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val deepLinks: DeepLinkFactory,
) {
    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        val systemManager = context.getSystemService(NotificationManager::class.java)
        val alarms = NotificationChannel(
            CHANNEL_ALARMS,
            context.getString(R.string.notif_channel_alarms_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notif_channel_alarms_desc)
            // AlarmRinger drives the alarm tone & vibration pattern directly.
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val actions = NotificationChannel(
            CHANNEL_ACTIONS,
            context.getString(R.string.notif_channel_actions_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notif_channel_actions_desc)
        }
        val results = NotificationChannel(
            CHANNEL_RESULTS,
            context.getString(R.string.notif_channel_results_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notif_channel_results_desc)
        }
        systemManager.createNotificationChannels(listOf(alarms, actions, results))
    }

    fun notifyScheduledAlarm(message: ScheduledMessage) {
        if (!canPost()) return
        val id = message.id.toInt()
        val alarmScreenIntent = ScheduledAlarmActivity.intent(context, message.id)
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            ALARM_SCREEN_REQ_OFFSET + id,
            alarmScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val sendPendingIntent = PendingIntent.getActivity(
            context,
            ALARM_SEND_REQ_OFFSET + id,
            ScheduledAlarmActivity.intent(context, message.id, autoSend = true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_SNOOZE_REQ_OFFSET + id,
            AlarmActionReceiver.intent(context, message.id, AlarmActionReceiver.ACTION_SNOOZE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val rejectPendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REJECT_REQ_OFFSET + id,
            AlarmActionReceiver.intent(context, message.id, AlarmActionReceiver.ACTION_REJECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_DISMISS_REQ_OFFSET + id,
            AlarmActionReceiver.intent(context, message.id, AlarmActionReceiver.ACTION_DISMISS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val recipientsLabel = message.recipients.joinToString(", ") { it.label }
        val title = context.getString(
            R.string.notif_alarm_title,
            platformLabel(message.platform),
            recipientsLabel,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALARMS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .setDeleteIntent(dismissPendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, context.getString(R.string.alarm_action_send), sendPendingIntent)
            .addAction(0, context.getString(R.string.alarm_action_snooze), snoozePendingIntent)
            .addAction(0, context.getString(R.string.alarm_action_reject), rejectPendingIntent)
            .build()

        postSafely(ALARM_NOTIFICATION_OFFSET + id, notification)
    }

    fun cancelScheduledAlarm(messageId: Long) {
        manager.cancel(ALARM_NOTIFICATION_OFFSET + messageId.toInt())
    }

    fun notifyTapToSend(message: ScheduledMessage, recipient: Recipient, reason: FailureReason?) {
        if (!canPost()) return
        val deepLinkIntent = deepLinks.buildChatIntent(message.platform, recipient, message.text)
        val requestCode = (message.id * 100 + recipient.address.hashCode()).toInt()
        val tapIntent = PendingIntent.getActivity(
            context,
            requestCode,
            deepLinkIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val reasonText = when (reason) {
            FailureReason.SCREEN_LOCKED -> context.getString(R.string.notif_reason_screen_locked)
            FailureReason.ACCESSIBILITY_DISABLED -> context.getString(R.string.notif_reason_a11y_off)
            FailureReason.TIMEOUT, FailureReason.SEND_BUTTON_NOT_FOUND ->
                context.getString(R.string.notif_reason_auto_failed)
            else -> context.getString(R.string.notif_reason_ask_before_send)
        }
        val title = context.getString(
            R.string.notif_tap_to_send_title,
            platformLabel(message.platform),
            recipient.label,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ACTIONS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(reasonText)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$reasonText\n\"${message.text}\""))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tapIntent)
            .build()

        postSafely(requestCode, notification)
    }

    fun notifySendResult(message: ScheduledMessage, sentCount: Int, failedCount: Int) {
        if (!canPost()) return
        val openApp = PendingIntent.getActivity(
            context,
            message.id.toInt(),
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_MESSAGE_ID, message.id)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val total = sentCount + failedCount
        val title = if (failedCount == 0) {
            context.getString(R.string.notif_sent_title, platformLabel(message.platform))
        } else {
            context.getString(R.string.notif_partial_or_failed_title, platformLabel(message.platform))
        }
        val body = if (failedCount == 0) {
            context.resources.getQuantityString(R.plurals.notif_sent_body, sentCount, sentCount)
        } else {
            context.getString(R.string.notif_failed_body, sentCount, total)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_RESULTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()

        postSafely(RESULT_NOTIFICATION_OFFSET + message.id.toInt(), notification)
    }

    private fun platformLabel(platform: Platform): String = when (platform) {
        Platform.WHATSAPP -> context.getString(R.string.platform_whatsapp)
        Platform.WHATSAPP_BUSINESS -> context.getString(R.string.platform_whatsapp_business)
        Platform.TELEGRAM -> context.getString(R.string.platform_telegram)
        Platform.MESSENGER -> context.getString(R.string.platform_messenger)
    }

    private fun canPost(): Boolean {
        if (!manager.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun postSafely(id: Int, notification: Notification) {
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently; ignore cleanly.
        }
    }

    companion object {
        const val CHANNEL_ALARMS = "scheduled_alarms"
        const val CHANNEL_ACTIONS = "scheduled_actions"
        const val CHANNEL_RESULTS = "send_results"
        const val EXTRA_MESSAGE_ID = "extra_message_id"
        private const val RESULT_NOTIFICATION_OFFSET = 50_000
        private const val ALARM_NOTIFICATION_OFFSET = 60_000
        private const val ALARM_SCREEN_REQ_OFFSET = 70_000
        private const val ALARM_SEND_REQ_OFFSET = 80_000
        private const val ALARM_SNOOZE_REQ_OFFSET = 90_000
        private const val ALARM_REJECT_REQ_OFFSET = 100_000
        private const val ALARM_DISMISS_REQ_OFFSET = 110_000
    }
}
