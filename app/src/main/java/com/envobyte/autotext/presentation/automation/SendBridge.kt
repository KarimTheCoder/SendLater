package com.envobyte.autotext.presentation.automation

import android.content.Intent
import com.envobyte.autotext.domain.model.FailureReason
import com.envobyte.autotext.domain.model.Platform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

data class DispatchRequest(
    val platform: Platform,
    val text: String,
    val intent: Intent,
)

sealed interface DispatchOutcome {
    data object Sent : DispatchOutcome
    data class Failed(val reason: FailureReason) : DispatchOutcome
}

interface AccessibilityDispatcher {
    suspend fun dispatch(request: DispatchRequest): DispatchOutcome
    fun wakeScreen(): Boolean
    fun launchAlarmScreen(messageId: Long): Boolean
}

/**
 * Coordinates between [SendQueue] and the running [SendAccessibilityService] instance without
 * holding static Context references directly.
 */
@Singleton
class SendBridge @Inject constructor() {
    private val activeService = AtomicReference<AccessibilityDispatcher?>(null)
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    fun attach(dispatcher: AccessibilityDispatcher) {
        activeService.set(dispatcher)
        _connected.value = true
    }

    fun detach(dispatcher: AccessibilityDispatcher) {
        if (activeService.compareAndSet(dispatcher, null)) {
            _connected.value = false
        }
    }

    suspend fun awaitConnected(timeoutMs: Long = DEFAULT_CONNECT_TIMEOUT_MS): Boolean {
        if (_connected.value) return true
        return withTimeoutOrNull(timeoutMs) { connected.first { it } } == true
    }

    fun wakeScreen(): Boolean = activeService.get()?.wakeScreen() == true

    fun launchAlarmScreen(messageId: Long): Boolean =
        activeService.get()?.launchAlarmScreen(messageId) == true

    suspend fun dispatch(request: DispatchRequest): DispatchOutcome {
        val dispatcher = activeService.get()
            ?: return DispatchOutcome.Failed(FailureReason.ACCESSIBILITY_DISABLED)
        return dispatcher.dispatch(request)
    }

    companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS = 3_000L
    }
}
