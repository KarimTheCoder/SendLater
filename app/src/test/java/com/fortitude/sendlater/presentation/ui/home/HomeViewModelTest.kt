package com.fortitude.sendlater.presentation.ui.home

import app.cash.turbine.test
import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.usecase.DeleteScheduledMessage
import com.fortitude.sendlater.domain.usecase.ObservePeopleWithGroups
import com.fortitude.sendlater.domain.usecase.ObserveSendHistory
import com.fortitude.sendlater.domain.usecase.ObserveUpcomingScheduledMessages
import com.fortitude.sendlater.domain.usecase.ResolveComposeRecipients
import com.fortitude.sendlater.domain.usecase.SetMessagePaused
import com.fortitude.sendlater.domain.usecase.ValidateMessage
import com.fortitude.sendlater.fakes.FakeDeviceContactsRepository
import com.fortitude.sendlater.fakes.FakeMessageRepository
import com.fortitude.sendlater.fakes.FakePeopleGroupRepository
import com.fortitude.sendlater.fakes.FakeScheduler
import com.fortitude.sendlater.fakes.FakeSendLogRepository
import com.fortitude.sendlater.fakes.FakeSystemCapabilities
import com.fortitude.sendlater.fakes.FakeTime
import com.fortitude.sendlater.fakes.MainDispatcherRule
import com.fortitude.sendlater.presentation.ui.recipients.RecipientSelectionHandoff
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
    private val peopleRepo = FakePeopleGroupRepository()
    private val deviceContactsRepo = FakeDeviceContactsRepository()
    private val resolveRecipients = ResolveComposeRecipients(ValidateMessage())
    private val handoff = RecipientSelectionHandoff()
    private val scheduler = FakeScheduler()
    private val time = FakeTime(now, zone)
    private val capabilities = FakeSystemCapabilities(accessibilityEnabled = false)

    private fun createViewModel() = HomeViewModel(
        observeUpcomingScheduledMessages = ObserveUpcomingScheduledMessages(repo),
        observeSendHistory = ObserveSendHistory(logs),
        observePeopleWithGroups = ObservePeopleWithGroups(peopleRepo),
        deviceContactsRepository = deviceContactsRepo,
        resolveComposeRecipients = resolveRecipients,
        handoff = handoff,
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

    @Test
    fun `formatPendingBadgeCount handles zero, normal, and overflow counts`() {
        assertNull(formatPendingBadgeCount(-1))
        assertNull(formatPendingBadgeCount(0))
        assertEquals("1", formatPendingBadgeCount(1))
        assertEquals("99", formatPendingBadgeCount(99))
        assertEquals("99+", formatPendingBadgeCount(100))
        assertEquals("99+", formatPendingBadgeCount(250))
    }

    @Test
    fun `pendingMessageCount is zero while loading and counts upcoming messages regardless of recipients`() = runTest {
        val sample = ScheduledMessage(
            id = 0L,
            platform = Platform.WHATSAPP,
            recipients = listOf(
                Recipient("+8801712345678", "Alice"),
                Recipient("+8801712345679", "Bob"),
            ),
            text = "Multi-recipient",
            anchor = LocalDateTime.parse("2026-12-02T21:00"),
            zoneId = zone,
            recurrence = Recurrence.None,
            nextFireAt = now.plusSeconds(3600),
            status = MessageStatus.SCHEDULED,
            askBeforeSend = false,
            createdAt = now,
        )
        assertEquals(
            0,
            HomeUiState(isLoading = true, messages = listOf(sample)).pendingMessageCount,
        )

        val multiId = repo.upsert(sample)
        repo.upsert(sample.copy(text = "Paused", status = MessageStatus.PAUSED, nextFireAt = null))
        repo.upsert(sample.copy(text = "Sending", status = MessageStatus.SENDING, nextFireAt = null))
        repo.upsert(sample.copy(text = "Sent", status = MessageStatus.SENT, nextFireAt = null))
        repo.upsert(sample.copy(text = "Failed", status = MessageStatus.FAILED, nextFireAt = null))
        repo.upsert(sample.copy(text = "Rejected", status = MessageStatus.REJECTED, nextFireAt = null))
        repo.upsert(sample.copy(text = "NeedsAction", status = MessageStatus.NEEDS_ACTION, nextFireAt = null))

        val vm = createViewModel()
        vm.uiState.test {
            val loaded = awaitItem()
            assertEquals(3, loaded.pendingMessageCount)

            vm.requestDelete(multiId)
            awaitItem()
            vm.confirmDelete()
            assertEquals(2, expectMostRecentItem().pendingMessageCount)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `buildHomeContactSearch deduplicates, ranks prefix matches, and handles quick schedule`() {
        val alice = Person(
            id = 1L,
            displayName = "Alice Rahman",
            phoneNumber = "+8801712345678",
            telegramHandle = "alice_tg",
            messengerHandle = "alice.fb",
            createdAt = now,
        )
        val charlie = Person(
            id = 2L,
            displayName = "Charlie",
            phoneNumber = "+8801911223344",
            createdAt = now,
        )
        val contacts = listOf(
            // Duplicate of Alice via tail digits (different formatting) -> should be dropped
            DeviceContactCandidate(contactId = 10L, displayName = "Alice Phone", phoneNumber = "01712345678"),
            DeviceContactCandidate(contactId = 11L, displayName = "Malice", phoneNumber = "+8801812345678"),
            DeviceContactCandidate(
                contactId = 12L,
                displayName = "Alina",
                phoneNumber = "+8801612345678",
                label = "Mobile",
                availablePlatforms = setOf(Platform.TELEGRAM),
            ),
        )
        val installed = setOf(Platform.WHATSAPP, Platform.TELEGRAM)

        // Blank query returns empty
        val (blankResults, blankQuick) = buildHomeContactSearch("   ", listOf(alice), contacts, installed)
        assertTrue(blankResults.isEmpty())
        assertNull(blankQuick)

        // Prefix matches sorted ahead of substring matches, Alice deduplicated with SavedPerson winning
        val (aliResults, aliQuick) = buildHomeContactSearch("ali", listOf(alice, charlie), contacts, installed)
        assertEquals(
            listOf("Alice Rahman", "Alina", "Malice"),
            aliResults.map { it.displayName },
        )
        assertTrue(aliResults.first() is HomeContactSearchResult.SavedPerson)
        assertEquals("+8801712345678 · @alice_tg · alice.fb", aliResults.first().subtitle)
        assertEquals(listOf(Platform.WHATSAPP, Platform.TELEGRAM, Platform.MESSENGER), aliResults.first().platforms)
        assertEquals("+8801612345678 · Mobile", aliResults[1].subtitle)
        assertEquals(listOf(Platform.TELEGRAM), aliResults[1].platforms)
        assertNull(aliQuick)

        // Telegram handle match & Messenger handle match
        val (tgResults, _) = buildHomeContactSearch("@alice_tg", listOf(alice), contacts, installed)
        assertEquals(listOf("Alice Rahman"), tgResults.map { it.displayName })
        val (fbResults, _) = buildHomeContactSearch("alice.fb", listOf(alice), contacts, installed)
        assertEquals(listOf("Alice Rahman"), fbResults.map { it.displayName })

        // Digit-only phone match
        val (digitResults, digitQuick) = buildHomeContactSearch("123456", listOf(alice), contacts, installed)
        assertEquals(listOf("Alice Rahman", "Alina", "Malice"), digitResults.map { it.displayName })
        assertNull(digitQuick)

        // Quick schedule suppressed when exact phone or handle exists
        val (_, suppressedPhone) = buildHomeContactSearch("+8801712345678", listOf(alice), contacts, installed)
        assertNull(suppressedPhone)
        val (_, suppressedHandle) = buildHomeContactSearch("@alice_tg", listOf(alice), contacts, installed)
        assertNull(suppressedHandle)

        // Quick schedule emitted for new phone, @username, and URLs
        val (_, newPhone) = buildHomeContactSearch("+15551234567", listOf(alice), contacts, installed)
        assertEquals(Recipient("+15551234567"), newPhone?.recipient)
        assertTrue(newPhone?.isPhoneNumber == true)
        assertNull(newPhone?.inferredPlatform)

        val (_, newHandle) = buildHomeContactSearch("@new_friend", listOf(alice), contacts, installed)
        assertEquals(Recipient("@new_friend"), newHandle?.recipient)
        assertEquals(Platform.TELEGRAM, newHandle?.inferredPlatform)

        val (_, waLink) = buildHomeContactSearch("https://wa.me/15559876543", listOf(alice), contacts, installed)
        assertEquals(Recipient("+15559876543"), waLink?.recipient)
        assertEquals(Platform.WHATSAPP, waLink?.inferredPlatform)
        assertTrue(waLink?.fromLink == true)

        val (_, tgLink) = buildHomeContactSearch("https://t.me/bob_dev", listOf(alice), contacts, installed)
        assertEquals(Recipient("@bob_dev"), tgLink?.recipient)
        assertEquals(Platform.TELEGRAM, tgLink?.inferredPlatform)

        val (_, fbLink) = buildHomeContactSearch("https://m.me/john.doe", listOf(alice), contacts, installed)
        assertEquals(Recipient("john.doe"), fbLink?.recipient)
        assertEquals(Platform.MESSENGER, fbLink?.inferredPlatform)
    }

    @Test
    fun `contact search staging, tab switch clearing, and permission grant work`() = runTest {
        val savedId = peopleRepo.upsertPerson(
            Person(
                displayName = "Alice",
                phoneNumber = "+8801712345678",
                createdAt = now,
            ),
        )
        deviceContactsRepo.contacts = listOf(
            DeviceContactCandidate(
                contactId = 99L,
                displayName = "Bob Device",
                phoneNumber = "+8801812345678",
                availablePlatforms = setOf(Platform.TELEGRAM),
            ),
        )
        capabilities.contactsPermission = false
        val vm = createViewModel()

        vm.uiState.test {
            val initial = awaitItem()
            assertFalse(initial.hasContactsPermission)
            assertTrue(initial.contactSearchResults.isEmpty())

            // Without permission, only Saved People match
            vm.updateContactSearchQuery("bob")
            assertTrue(awaitItem().contactSearchResults.isEmpty())

            // Granting permission reloads device contacts immediately
            capabilities.contactsPermission = true
            vm.onContactsPermissionResult()
            val afterGrant = expectMostRecentItem()
            assertTrue(afterGrant.hasContactsPermission)
            val bobResult = afterGrant.contactSearchResults.single()
            assertTrue(bobResult is HomeContactSearchResult.DeviceContact)

            // Staging device contact puts it in handoff with synced platform and clears query
            vm.stageComposeForSearchResult(bobResult)
            val afterStageBob = expectMostRecentItem()
            assertEquals("", afterStageBob.contactSearchQuery)
            val bobSelection = handoff.consumeInitialForCompose()!!
            assertEquals(listOf(Recipient("+8801812345678", "Bob Device")), bobSelection.directRecipients)
            assertEquals(setOf(Platform.TELEGRAM), bobSelection.individualPlatforms.values.single())

            // Staging saved person puts selectedPersonIds in handoff and clears query
            vm.updateContactSearchQuery("alice")
            val aliceResult = expectMostRecentItem().contactSearchResults.single()
            vm.stageComposeForSearchResult(aliceResult)
            assertEquals("", expectMostRecentItem().contactSearchQuery)
            assertEquals(listOf(savedId), handoff.consumeInitialForCompose()!!.selectedPersonIds)

            // Staging quick schedule puts recipient and inferred platform in handoff and clears query
            vm.updateContactSearchQuery("https://t.me/charlie_tg")
            val candidate = expectMostRecentItem().quickScheduleCandidate!!
            vm.stageComposeForQuickSchedule(candidate)
            assertEquals("", expectMostRecentItem().contactSearchQuery)
            val quickSelection = handoff.consumeInitialForCompose()!!
            assertEquals(listOf(Recipient("@charlie_tg")), quickSelection.directRecipients)
            assertEquals(setOf(Platform.TELEGRAM), quickSelection.individualPlatforms.values.single())

            // Switching bottom tabs clears active search query
            vm.updateContactSearchQuery("alice")
            assertEquals("alice", expectMostRecentItem().contactSearchQuery)
            vm.selectTab(HomeTab.SCHEDULED)
            val switched = expectMostRecentItem()
            assertEquals(HomeTab.SCHEDULED, switched.selectedTab)
            assertEquals("", switched.contactSearchQuery)

            cancelAndIgnoreRemainingEvents()
        }
    }
}
