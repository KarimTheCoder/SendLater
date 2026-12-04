package com.envobyte.autotext.presentation.ui.home

import app.cash.turbine.test
import com.envobyte.autotext.domain.model.MessageStatus
import com.envobyte.autotext.domain.model.Platform
import com.envobyte.autotext.domain.model.Recipient
import com.envobyte.autotext.domain.model.Recurrence
import com.envobyte.autotext.domain.model.ScheduledMessage
import com.envobyte.autotext.domain.usecase.DeleteScheduledMessage
import com.envobyte.autotext.domain.usecase.ObserveScheduledMessages
import com.envobyte.autotext.domain.usecase.ObserveSendHistory
import com.envobyte.autotext.domain.usecase.SetMessagePaused
import com.envobyte.autotext.fakes.FakeMessageRepository
import com.envobyte.autotext.fakes.FakeScheduler
import com.envobyte.autotext.fakes.FakeSendLogRepository
import com.envobyte.autotext.fakes.FakeSystemCapabilities
import com.envobyte.autotext.fakes.FakeTime
import com.envobyte.autotext.fakes.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone = ZoneId.of("Asia/Dhaka")
    private val now = LocalDateTime.parse("2026-12-02T20:00").atZone(zone).toInstant()
    private val repo = FakeMessageRepository()
    private val logs = FakeSendLogRepository()
    private val scheduler = FakeScheduler()
    private val time = FakeTime(now, zone)
    private val capabilities = FakeSystemCapabilities(accessibilityEnabled = false)

    private fun createViewModel() = HomeViewModel(
        observeScheduledMessages = ObserveScheduledMessages(repo),
        observeSendHistory = ObserveSendHistory(logs),
        setMessagePaused = SetMessagePaused(repo, scheduler, time),
        deleteScheduledMessage = DeleteScheduledMessage(repo, scheduler),
        capabilities = capabilities,
    )

    private suspend fun insertSample(): ScheduledMessage {
        val msg = ScheduledMessage(
            id = 0L,
            platform = Platform.WHATSAPP,
            recipients = listOf(Recipient("+8801712345678", "Alice")),
            text = "Hello",
            anchor = LocalDateTime.parse("2026-12-02T21:00"),
            zoneId = zone,
            recurrence = Recurrence.None,
            nextFireAt = LocalDateTime.parse("2026-12-02T21:00").atZone(zone).toInstant(),
            status = MessageStatus.SCHEDULED,
            askBeforeSend = false,
            createdAt = now,
        )
        val id = repo.upsert(msg)
        return repo.get(id)!!
    }

    @Test
    fun `observes messages, switches tabs, and refreshes capabilities`() = runTest {
        val sample = insertSample()
        val vm = createViewModel()

        vm.uiState.test {
            val initial = awaitItem()
            assertFalse(initial.isLoading)
            assertFalse(initial.accessibilityEnabled)
            assertEquals(listOf(sample), initial.messages)

            vm.selectTab(HomeTab.GROUPS)
            assertEquals(HomeTab.GROUPS, awaitItem().selectedTab)

            vm.selectTab(HomeTab.HISTORY)
            assertEquals(HomeTab.HISTORY, awaitItem().selectedTab)

            capabilities.accessibilityEnabled = true
            vm.refreshCapabilities()
            assertTrue(awaitItem().accessibilityEnabled)
        }
    }

    @Test
    fun `pause and delete update repository`() = runTest {
        val sample = insertSample()
        val vm = createViewModel()

        vm.uiState.test {
            awaitItem()
            vm.togglePause(sample)
            assertEquals(MessageStatus.PAUSED, awaitItem().messages.single().status)

            vm.requestDelete(sample.id)
            assertEquals(sample.id, awaitItem().pendingDeleteId)

            vm.confirmDelete()
            val afterDelete = expectMostRecentItem()
            assertNull(afterDelete.pendingDeleteId)
            assertTrue(afterDelete.messages.isEmpty())
        }
    }
}
