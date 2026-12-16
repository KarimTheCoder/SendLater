package com.fortitude.sendlater.presentation.automation

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeDispatcher : AccessibilityDispatcher {
    override suspend fun dispatch(request: DispatchRequest): DispatchOutcome = DispatchOutcome.Sent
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
}
