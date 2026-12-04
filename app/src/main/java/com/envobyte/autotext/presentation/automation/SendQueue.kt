package com.envobyte.autotext.presentation.automation

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import com.envobyte.autotext.data.launcher.DeepLinkFactory
import com.envobyte.autotext.di.ApplicationScope
import com.envobyte.autotext.domain.gateway.SystemCapabilities
import com.envobyte.autotext.domain.model.FailureReason
import com.envobyte.autotext.domain.model.ScheduledMessage
import com.envobyte.autotext.domain.model.SendOutcome
import com.envobyte.autotext.domain.usecase.RecordSendResult
import com.envobyte.autotext.presentation.automation.notification.SendNotifications
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Serializes scheduled message deliveries so concurrent alarms never race for the foreground
 * Accessibility window.
 */
@Singleton
class SendQueue @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:ApplicationScope private val scope: CoroutineScope,
    private val capabilities: SystemCapabilities,
    private val deepLinks: DeepLinkFactory,
    private val bridge: SendBridge,
    private val notifications: SendNotifications,
    private val recordSendResult: RecordSendResult,
) {
    private val mutex = Mutex()

    fun enqueue(message: ScheduledMessage, forceAuto: Boolean = false): Job {
        val powerManager = context.getSystemService(PowerManager::class.java)
        val wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
        val timeoutMs = (message.recipients.size * PER_RECIPIENT_WAKELOCK_MS)
            .coerceIn(MIN_WAKELOCK_MS, MAX_WAKELOCK_MS)
        wakeLock.acquire(timeoutMs)

        return scope.launch {
            try {
                mutex.withLock {
                    deliver(message, forceAuto, powerManager)
                }
            } finally {
                if (wakeLock.isHeld) {
                    wakeLock.release()
                }
            }
        }
    }

    suspend fun deliverNow(message: ScheduledMessage, forceAuto: Boolean = false) {
        val powerManager = context.getSystemService(PowerManager::class.java)
        mutex.withLock {
            deliver(message, forceAuto, powerManager)
        }
    }

    private suspend fun deliver(
        message: ScheduledMessage,
        forceAuto: Boolean,
        powerManager: PowerManager,
    ) {
        val installed = message.platform in capabilities.installedPlatforms()
        if (!installed) {
            message.recipients.forEach { recipient ->
                recordSendResult(message.id, recipient, SendOutcome.FAILED, FailureReason.APP_NOT_INSTALLED)
            }
            notifications.notifySendResult(message, sentCount = 0, failedCount = message.recipients.size)
            return
        }

        if (message.askBeforeSend && !forceAuto) {
            message.recipients.forEach { recipient ->
                notifications.notifyTapToSend(message, recipient, reason = null)
                recordSendResult(message.id, recipient, SendOutcome.NEEDS_USER_ACTION, reason = null)
            }
            return
        }

        val keyguard = context.getSystemService(KeyguardManager::class.java)
        if (keyguard.isKeyguardLocked) {
            // Brief grace wait when dispatched immediately after requestDismissKeyguard().
            var waited = 0L
            while (keyguard.isKeyguardLocked && waited < UNLOCK_GRACE_MS) {
                delay(UNLOCK_POLL_MS)
                waited += UNLOCK_POLL_MS
            }
            if (keyguard.isKeyguardLocked) {
                fallbackScreenLocked(message)
                return
            }
        }

        val a11yReady = capabilities.isAccessibilityServiceEnabled() &&
            (bridge.connected.value || bridge.awaitConnected())
        if (!a11yReady) {
            message.recipients.forEach { recipient ->
                notifications.notifyTapToSend(message, recipient, FailureReason.ACCESSIBILITY_DISABLED)
                recordSendResult(
                    message.id,
                    recipient,
                    SendOutcome.NEEDS_USER_ACTION,
                    FailureReason.ACCESSIBILITY_DISABLED,
                )
            }
            return
        }

        if (!powerManager.isInteractive) {
            bridge.wakeScreen()
            var waited = 0L
            while (!powerManager.isInteractive && waited < WAKE_POLL_TIMEOUT_MS) {
                delay(WAKE_POLL_INTERVAL_MS)
                waited += WAKE_POLL_INTERVAL_MS
            }
            if (!powerManager.isInteractive || keyguard.isKeyguardLocked) {
                fallbackScreenLocked(message)
                return
            }
        }

        var sentCount = 0
        var failedCount = 0
        message.recipients.forEachIndexed { index, recipient ->
            if (index > 0) delay(BETWEEN_RECIPIENTS_DELAY_MS)
            val intent = deepLinks.buildChatIntent(message.platform, recipient, message.text)
            val outcome = bridge.dispatch(
                DispatchRequest(
                    platform = message.platform,
                    text = message.text,
                    intent = intent,
                ),
            )
            when (outcome) {
                DispatchOutcome.Sent -> {
                    sentCount++
                    recordSendResult(message.id, recipient, SendOutcome.SENT)
                }
                is DispatchOutcome.Failed -> {
                    failedCount++
                    recordSendResult(message.id, recipient, SendOutcome.FAILED, outcome.reason)
                    notifications.notifyTapToSend(message, recipient, outcome.reason)
                }
            }
        }
        if (sentCount > 0 || failedCount > 0) {
            notifications.notifySendResult(message, sentCount, failedCount)
        }
    }

    private suspend fun fallbackScreenLocked(message: ScheduledMessage) {
        message.recipients.forEach { recipient ->
            notifications.notifyTapToSend(message, recipient, FailureReason.SCREEN_LOCKED)
            recordSendResult(message.id, recipient, SendOutcome.NEEDS_USER_ACTION, FailureReason.SCREEN_LOCKED)
        }
    }

    private companion object {
        const val WAKE_LOCK_TAG = "AutoText:SendQueue"
        const val MIN_WAKELOCK_MS = 30_000L
        const val MAX_WAKELOCK_MS = 120_000L
        const val PER_RECIPIENT_WAKELOCK_MS = 20_000L
        const val WAKE_POLL_INTERVAL_MS = 150L
        const val WAKE_POLL_TIMEOUT_MS = 1_500L
        const val UNLOCK_POLL_MS = 100L
        const val UNLOCK_GRACE_MS = 800L
        const val BETWEEN_RECIPIENTS_DELAY_MS = 1_200L
    }
}
