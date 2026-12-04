package com.envobyte.autotext.presentation.automation

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.envobyte.autotext.domain.model.FailureReason
import com.envobyte.autotext.presentation.automation.strategy.AccessibilityNodeWrapper
import com.envobyte.autotext.presentation.automation.strategy.SendStrategy
import com.envobyte.autotext.presentation.automation.strategy.SendStrategyFactory
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Deterministic rule-based sender: stays idle until [SendBridge] dispatches a scheduled job,
 * opens the target chat via its public deep link, optionally inserts text (Messenger), clicks
 * the Send button, and returns. Does not inspect or store unrelated screen content.
 */
@AndroidEntryPoint
class SendAccessibilityService : AccessibilityService(), AccessibilityDispatcher {

    @Inject lateinit var bridge: SendBridge
    @Inject lateinit var strategyFactory: SendStrategyFactory

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var activeJob: ActiveJob? = null

    private enum class Stage {
        WAITING_FOR_WINDOW,
        TEXT_INJECTED,
        CLICKED_SEND,
    }

    private class ActiveJob(
        val request: DispatchRequest,
        val strategy: SendStrategy,
        val deferred: CompletableDeferred<DispatchOutcome>,
        @Volatile var stage: Stage = Stage.WAITING_FOR_WINDOW,
        @Volatile var sawTargetWindow: Boolean = false,
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        bridge.attach(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        bridge.detach(this)
        cancelActiveJob(FailureReason.ACCESSIBILITY_DISABLED)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        bridge.detach(this)
        cancelActiveJob(FailureReason.ACCESSIBILITY_DISABLED)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onInterrupt() {
        // Nothing persistent to clean up; active jobs time out safely.
    }

    override fun wakeScreen(): Boolean = try {
        startActivity(
            Intent(this, WakeUpActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    } catch (_: Exception) {
        false
    }

    override fun launchAlarmScreen(messageId: Long): Boolean = try {
        startActivity(ScheduledAlarmActivity.intent(this, messageId))
        true
    } catch (_: Exception) {
        false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val job = activeJob ?: return
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != job.request.platform.packageName) return
        job.sawTargetWindow = true
        tryAdvanceJob(job)
    }

    override suspend fun dispatch(request: DispatchRequest): DispatchOutcome =
        withContext(Dispatchers.Main.immediate) {
            val deferred = CompletableDeferred<DispatchOutcome>()
            val job = ActiveJob(
                request = request,
                strategy = strategyFactory.forPlatform(request.platform),
                deferred = deferred,
            )
            activeJob = job

            val poller = serviceScope.launch {
                try {
                    startActivity(request.intent)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    finishJob(job, DispatchOutcome.Failed(FailureReason.APP_NOT_INSTALLED))
                    return@launch
                }

                // Poll gently alongside accessibility events in case the window was already open.
                while (!deferred.isCompleted && activeJob === job) {
                    delay(POLL_INTERVAL_MS)
                    tryAdvanceJob(job)
                }
            }

            try {
                val result = withTimeoutOrNull(JOB_TIMEOUT_MS) { deferred.await() }
                if (result != null) {
                    result
                } else {
                    val reason = if (job.sawTargetWindow) {
                        FailureReason.SEND_BUTTON_NOT_FOUND
                    } else {
                        FailureReason.TIMEOUT
                    }
                    DispatchOutcome.Failed(reason)
                }
            } finally {
                poller.cancel()
                if (activeJob === job) {
                    activeJob = null
                }
            }
        }

    private fun tryAdvanceJob(job: ActiveJob) {
        if (job.stage == Stage.CLICKED_SEND || job.deferred.isCompleted) return
        val rawRoot = rootInActiveWindow ?: return
        if (rawRoot.packageName?.toString() != job.request.platform.packageName) return
        job.sawTargetWindow = true

        val root = AccessibilityNodeWrapper(rawRoot)
        if (job.strategy.requiresTextInjection && job.stage == Stage.WAITING_FOR_WINDOW) {
            val input = job.strategy.findInputNode(root) ?: return
            if (input.text != job.request.text) {
                input.setText(job.request.text)
            }
            job.stage = Stage.TEXT_INJECTED
            // Re-check send button on next event/poll once the UI updates.
            return
        }

        val sendNode = job.strategy.findSendNode(root) ?: return
        if (sendNode.click()) {
            job.stage = Stage.CLICKED_SEND
            serviceScope.launch {
                delay(AFTER_CLICK_DELAY_MS)
                performGlobalAction(GLOBAL_ACTION_BACK)
                delay(BETWEEN_BACK_DELAY_MS)
                performGlobalAction(GLOBAL_ACTION_BACK)
                finishJob(job, DispatchOutcome.Sent)
            }
        }
    }

    private fun finishJob(job: ActiveJob, outcome: DispatchOutcome) {
        if (activeJob === job) {
            activeJob = null
        }
        job.deferred.complete(outcome)
    }

    private fun cancelActiveJob(reason: FailureReason) {
        val job = activeJob ?: return
        activeJob = null
        job.deferred.complete(DispatchOutcome.Failed(reason))
    }

    private companion object {
        const val JOB_TIMEOUT_MS = 15_000L
        const val POLL_INTERVAL_MS = 500L
        const val AFTER_CLICK_DELAY_MS = 650L
        const val BETWEEN_BACK_DELAY_MS = 250L
    }
}
