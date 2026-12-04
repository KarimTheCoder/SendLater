package com.envobyte.autotext.presentation.automation

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeDispatcher(var wakeResult: Boolean = true) : AccessibilityDispatcher {
    var wakeCount = 0
    var alarmLaunchedId: Long? = null
    override suspend fun dispatch(request: DispatchRequest): DispatchOutcome = DispatchOutcome.Sent
    override fun wakeScreen(): Boolean {
        wakeCount++
        return wakeResult
    }
    override fun launchAlarmScreen(messageId: Long): Boolean {
        alarmLaunchedId = messageId
        return true
    }
}

class SendBridgeTest {

    @Test
    fun `awaitConnected returns true immediately when already attached`() = runTest {
        val bridge = SendBridge()
        bridge.attach(FakeDispatcher())
        assertTrue(bridge.awaitConnected(timeoutMs = 100L))
    }

    @Test
    fun `awaitConnected waits for asynchronous attach`() = runTest {
        val bridge = SendBridge()
        val dispatcher = FakeDispatcher()
        val job = launch {
            delay(150L)
            bridge.attach(dispatcher)
        }
        assertTrue(bridge.awaitConnected(timeoutMs = 2_000L))
        job.join()
    }

    @Test
    fun `awaitConnected returns false when timeout expires`() = runTest {
        val bridge = SendBridge()
        assertFalse(bridge.awaitConnected(timeoutMs = 100L))
    }

    @Test
    fun `wakeScreen delegates only while dispatcher is attached`() {
        val bridge = SendBridge()
        val dispatcher = FakeDispatcher(wakeResult = true)
        assertFalse(bridge.wakeScreen())

        bridge.attach(dispatcher)
        assertTrue(bridge.wakeScreen())
        assertTrue(dispatcher.wakeCount == 1)

        bridge.detach(dispatcher)
        assertFalse(bridge.wakeScreen())
    }

    @Test
    fun `launchAlarmScreen delegates when attached`() {
        val bridge = SendBridge()
        assertFalse(bridge.launchAlarmScreen(42L))

        val dispatcher = FakeDispatcher()
        bridge.attach(dispatcher)
        assertTrue(bridge.launchAlarmScreen(42L))
        assertTrue(dispatcher.alarmLaunchedId == 42L)
    }
}
