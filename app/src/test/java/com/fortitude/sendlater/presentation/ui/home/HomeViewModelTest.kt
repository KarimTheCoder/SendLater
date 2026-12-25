package com.fortitude.sendlater.presentation.ui.home

import app.cash.turbine.test
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.usecase.DeleteScheduledMessage
import com.fortitude.sendlater.domain.usecase.ObserveSendHistory
import com.fortitude.sendlater.domain.usecase.ObserveUpcomingScheduledMessages
import com.fortitude.sendlater.domain.usecase.SetMessagePaused
import com.fortitude.sendlater.fakes.FakeMessageRepository
import com.fortitude.sendlater.fakes.FakeScheduler
import com.fortitude.sendlater.fakes.FakeSendLogRepository
import com.fortitude.sendlater.fakes.FakeSystemCapabilities
import com.fortitude.sendlater.fakes.FakeTime
import com.fortitude.sendlater.fakes.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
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
        observeUpcomingScheduledMessages = ObserveUpcomingScheduledMessages(repo),
        observeSendHistory = ObserveSendHistory(logs),
        setMessagePaused = SetMessagePaused(repo, scheduler, time),
        deleteScheduledMessage = DeleteScheduledMessage(repo, scheduler),
        capabilities = capabilities,
        time = time,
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
    fun `bottom bar and scheduled sub-tab orders match design`() {
        assertEquals(
            listOf(HomeTab.HOME, HomeTab.SCHEDULED, HomeTab.CALENDAR, HomeTab.GROUPS),
            HomeTab.entries,
        )
        assertEquals(
            listOf(ScheduledSubTab.PENDING, ScheduledSubTab.HISTORY),
            ScheduledSubTab.entries,
        )
    }

    @Test
    fun `observes messages, switches tabs, and refreshes capabilities`() = runTest {
        val sample = insertSample()
        val vm = createViewModel()

        vm.uiState.test {
            val initial = awaitItem()
            assertFalse(initial.isLoading)
            assertFalse(initial.accessibilityEnabled)
            assertEquals(HomeTab.HOME, initial.selectedTab)
            assertEquals(ScheduledSubTab.PENDING, initial.selectedScheduledSubTab)
            assertEquals(LocalDate.of(2026, 12, 2), initial.today)
            assertEquals(listOf(sample), initial.messages)

            vm.selectTab(HomeTab.GROUPS)
            assertEquals(HomeTab.GROUPS, awaitItem().selectedTab)

            vm.selectTab(HomeTab.SCHEDULED)
            assertEquals(HomeTab.SCHEDULED, awaitItem().selectedTab)

            capabilities.accessibilityEnabled = true
            time.instant = LocalDateTime.parse("2026-12-03T09:00").atZone(zone).toInstant()
            vm.refreshCapabilities()
            val refreshed = awaitItem()
            assertTrue(refreshed.accessibilityEnabled)
            assertEquals(LocalDate.of(2026, 12, 3), refreshed.today)
        }
    }

    @Test
    fun `scheduled sub-tab selection persists across bottom-bar tab switches`() = runTest {
        val vm = createViewModel()

        vm.uiState.test {
            val initial = awaitItem()
            assertEquals(ScheduledSubTab.PENDING, initial.selectedScheduledSubTab)

            vm.selectTab(HomeTab.SCHEDULED)
            assertEquals(HomeTab.SCHEDULED, awaitItem().selectedTab)

            vm.selectScheduledSubTab(ScheduledSubTab.HISTORY)
            assertEquals(ScheduledSubTab.HISTORY, awaitItem().selectedScheduledSubTab)

            vm.selectTab(HomeTab.CALENDAR)
            val onCalendar = awaitItem()
            assertEquals(HomeTab.CALENDAR, onCalendar.selectedTab)
            assertEquals(ScheduledSubTab.HISTORY, onCalendar.selectedScheduledSubTab)

            vm.selectTab(HomeTab.SCHEDULED)
            val backOnScheduled = awaitItem()
            assertEquals(HomeTab.SCHEDULED, backOnScheduled.selectedTab)
            assertEquals(ScheduledSubTab.HISTORY, backOnScheduled.selectedScheduledSubTab)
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

    @Test
    fun `scheduled tab keeps only upcoming scheduled, sending, and paused messages`() = runTest {
        suspend fun add(
            text: String,
            status: MessageStatus,
            nextFireAt: Instant? = now.plusSeconds(3600),
            recurrence: Recurrence = Recurrence.None,
            lastSentAt: Instant? = null,
        ): Long = repo.upsert(
            ScheduledMessage(
                id = 0L,
                platform = Platform.WHATSAPP,
                recipients = listOf(Recipient("+8801712345678", "Alice")),
                text = text,
                anchor = LocalDateTime.parse("2026-12-02T21:00"),
                zoneId = zone,
                recurrence = recurrence,
                nextFireAt = nextFireAt,
                status = status,
                askBeforeSend = false,
                createdAt = now,
                lastSentAt = lastSentAt,
            ),
        )

        val upcomingId = add("Upcoming", MessageStatus.SCHEDULED)
        val recurringId = add(
            text = "Recurring",
            status = MessageStatus.SCHEDULED,
            recurrence = Recurrence.Daily,
            lastSentAt = now.minusSeconds(86_400),
        )
        val sendingId = add("Sending", MessageStatus.SENDING, nextFireAt = null)
        val pausedId = add("Paused", MessageStatus.PAUSED, nextFireAt = null)
        add("ScheduledWithoutFireTime", MessageStatus.SCHEDULED, nextFireAt = null)
        add("Sent", MessageStatus.SENT, nextFireAt = null)
        add("Failed", MessageStatus.FAILED, nextFireAt = null)
        add("Rejected", MessageStatus.REJECTED, nextFireAt = null)
        add("NeedsAction", MessageStatus.NEEDS_ACTION, nextFireAt = null)

        val vm = createViewModel()
        vm.uiState.test {
            val state = awaitItem()
            assertEquals(
                listOf(upcomingId, recurringId, sendingId, pausedId),
                state.messages.map { it.id },
            )
            cancelAndIgnoreRemainingEvents()
        }
    }
}
