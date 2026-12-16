package com.fortitude.sendlater.presentation.ui.compose

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.model.TemplateTone
import com.fortitude.sendlater.domain.model.ValidationError
import com.fortitude.sendlater.domain.usecase.GetScheduledMessage
import com.fortitude.sendlater.domain.usecase.ObserveGroupsWithMembers
import com.fortitude.sendlater.domain.usecase.ObservePeopleWithGroups
import com.fortitude.sendlater.domain.usecase.ResolveComposeRecipients
import com.fortitude.sendlater.domain.usecase.SaveScheduledMessage
import com.fortitude.sendlater.domain.usecase.ValidateMessage
import com.fortitude.sendlater.fakes.FakeMessageRepository
import com.fortitude.sendlater.fakes.FakePeopleGroupRepository
import com.fortitude.sendlater.fakes.FakeScheduler
import com.fortitude.sendlater.fakes.FakeSystemCapabilities
import com.fortitude.sendlater.fakes.FakeTime
import com.fortitude.sendlater.fakes.MainDispatcherRule
import com.fortitude.sendlater.presentation.ui.recipients.RecipientSelection
import com.fortitude.sendlater.presentation.ui.recipients.RecipientSelectionHandoff
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ComposeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone = ZoneId.of("Asia/Dhaka")
    private val now = LocalDateTime.parse("2026-12-02T20:00").atZone(zone).toInstant()
    private val repo = FakeMessageRepository()
    private val groupRepo = FakePeopleGroupRepository()
    private val scheduler = FakeScheduler()
    private val time = FakeTime(now, zone)
    private val validate = ValidateMessage()
    private val resolveRecipients = ResolveComposeRecipients(validate)
    private val saveUseCase = SaveScheduledMessage(repo, scheduler, time, validate)
    private val handoff = RecipientSelectionHandoff()
    private val capabilities = FakeSystemCapabilities(
        installed = setOf(Platform.TELEGRAM),
        contactsPermission = true,
    )

    private fun createViewModel(
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        caps: FakeSystemCapabilities = capabilities,
    ) = ComposeViewModel(
        savedStateHandle = savedStateHandle,
        getScheduledMessage = GetScheduledMessage(repo),
        saveScheduledMessage = saveUseCase,
        observeGroupsWithMembers = ObserveGroupsWithMembers(groupRepo),
        observePeopleWithGroups = ObservePeopleWithGroups(groupRepo),
        resolveComposeRecipients = resolveRecipients,
        capabilities = caps,
        time = time,
        handoff = handoff,
    )

    @Test
    fun `invalid save reports validation errors`() = runTest {
        val vm = createViewModel()
        vm.save()
        val state = vm.uiState.value
        assertTrue(ValidationError.NO_RECIPIENTS in state.validationErrors)
        assertTrue(ValidationError.EMPTY_TEXT in state.validationErrors)
        assertTrue(repo.getAll().isEmpty())
    }

    @Test
    fun `valid save persists message, arms alarm, and emits Saved event`() = runTest {
        val vm = createViewModel()
        vm.events.test {
            vm.addRecipients(listOf(Recipient("@alice_dev")))
            vm.updateText("Daily standup reminder")
            vm.save()

            val event = awaitItem()
            assertTrue(event is ComposeEvent.Saved)
            val savedId = (event as ComposeEvent.Saved).id
            val saved = repo.get(savedId)!!
            assertEquals(Platform.TELEGRAM, saved.platform)
            assertEquals(listOf(Recipient("@alice_dev")), saved.recipients)
            assertTrue(scheduler.alarms.containsKey(savedId))
        }
    }

    @Test
    fun `calendar event prefill sets 9am date, Yearly recurrence, template chips, and sourceEventKey`() = runTest {
        val prefillHandle = SavedStateHandle(
            mapOf(
                "eventKey" to "BIRTHDAY:alex:12-06",
                "recipientAddress" to "+15551234567",
                "recipientName" to "Alex Smith",
                "dateIso" to "2026-12-06",
                "occasion" to "BIRTHDAY",
                "personName" to "Alex Smith",
            ),
        )
        val vm = createViewModel(prefillHandle)
        val initial = vm.uiState.value
        assertEquals(RecurrenceOption.YEARLY, initial.recurrenceOption)
        assertEquals(LocalDateTime.parse("2026-12-06T09:00"), initial.scheduledAt)
        assertEquals(listOf(Recipient("+15551234567", "Alex Smith")), initial.recipients)
        assertEquals(3, initial.suggestedTemplates.size)
        assertTrue(initial.text.contains("Alex"))

        val shortTemplate = initial.suggestedTemplates.first { it.tone == TemplateTone.SHORT }
        vm.applyTemplate(shortTemplate)
        vm.save()

        val saved = repo.getAll().single()
        assertEquals("BIRTHDAY:alex:12-06", saved.sourceEventKey)
        assertEquals(Recurrence.Yearly, saved.recurrence)
        assertEquals(shortTemplate.text, saved.text)
    }

    @Test
    fun `prefill with Boss relationship defaults to Formal template and updates cleanly on switch`() = runTest {
        val prefillHandle = SavedStateHandle(
            mapOf(
                "eventKey" to "BIRTHDAY:morgan:12-10",
                "recipientAddress" to "+15559990000",
                "recipientName" to "Morgan",
                "dateIso" to "2026-12-10",
                "occasion" to "BIRTHDAY",
                "personName" to "Morgan",
                "relationship" to "BOSS",
            ),
        )
        val vm = createViewModel(prefillHandle)
        val initial = vm.uiState.value
        assertEquals(Relationship.BOSS, initial.selectedRelationship)
        assertTrue(initial.text.contains("continued success"))

        vm.selectPrefillRelationship(Relationship.PARTNER)
        val switched = vm.uiState.value
        assertEquals(Relationship.PARTNER, switched.selectedRelationship)
        assertTrue(switched.text.contains("my love"))
    }

    @Test
    fun `holiday prefill sets None recurrence, empty recipients, curated holiday templates, and adapts tone`() = runTest {
        val prefillHandle = SavedStateHandle(
            mapOf(
                "eventKey" to "HOLIDAY:christmas day",
                "recipientAddress" to "",
                "recipientName" to "",
                "dateIso" to "2026-12-25",
                "occasion" to "HOLIDAY",
                "personName" to "Christmas Day",
            ),
        )
        val vm = createViewModel(prefillHandle)
        val initial = vm.uiState.value
        assertEquals(RecurrenceOption.NONE, initial.recurrenceOption)
        assertTrue(initial.recipients.isEmpty())
        assertEquals(LocalDateTime.parse("2026-12-25T09:00"), initial.scheduledAt)
        assertTrue(initial.text.contains("Christmas"))

        vm.selectPrefillRelationship(Relationship.PARTNER)
        assertTrue(vm.uiState.value.text.contains("celebrate this day with you"))
    }

    @Test
    fun `selecting groups, excluding members, switching platforms, and batch adding contacts deduplicate on save`() = runTest {
        val createdAt = Instant.parse("2026-12-01T00:00:00Z")
        val familyId = groupRepo.upsertGroup(PeopleGroup(name = "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = createdAt))
        val momId = groupRepo.upsertPerson(Person(displayName = "Mom", phoneNumber = "+8801712345678", messengerHandle = "mom.fb", createdAt = createdAt))
        val dadId = groupRepo.upsertPerson(Person(displayName = "Dad", phoneNumber = "+8801799998888", createdAt = createdAt))
        val sisId = groupRepo.upsertPerson(Person(displayName = "Sis", phoneNumber = "+8801755556666", messengerHandle = "sis.fb", createdAt = createdAt))
        groupRepo.addMembersToGroup(familyId, listOf(momId, dadId, sisId))

        val vm = createViewModel()
        vm.addRecipients(
            listOf(
                Recipient("01712345678", "Mom Local"),
                Recipient("01712-345-678", "Duplicate"),
                Recipient("+15550001111", "Friend"),
            ),
        )
        assertEquals(2, vm.uiState.value.recipients.size)

        vm.selectPlatform(Platform.WHATSAPP)
        vm.applySelectedGroups(listOf(familyId))
        // Excluded Dad; Mom Local duplicates Mom (+8801712345678) so resolvedRecipients = Mom Local, Friend, Sis
        vm.toggleGroupMemberExcluded(familyId, dadId)
        assertEquals(2, vm.uiState.value.selectedGroupSummaries.single().includedCount)
        assertEquals(3, vm.uiState.value.resolvedRecipients.size)

        // Switching to Messenger skips phone-only Dad (1) and marks +15550001111 incompatible (1).
        vm.selectPlatform(Platform.MESSENGER)
        assertEquals(1, vm.uiState.value.skippedGroupMemberCount)
        assertEquals(1, vm.uiState.value.incompatibleDirectCount)
        assertEquals(2, vm.uiState.value.totalSkippedCount)
        assertEquals(2, vm.uiState.value.selectedGroupSummaries.single().eligibleCount)

        // Back to WhatsApp and save -> expands into individual + group members deduplicated.
        vm.selectPlatform(Platform.WHATSAPP)
        vm.updateText("Family dinner tonight!")
        vm.events.test {
            vm.save()
            val savedEvent = awaitItem() as ComposeEvent.Saved
            val saved = repo.get(savedEvent.id)!!
            assertEquals(3, saved.recipients.size)
            assertEquals(listOf("01712345678", "+15550001111", "+8801755556666"), saved.recipients.map { it.address })
        }
    }

    @Test
    fun `adding Colleagues group on holiday prefill adapts relationship tone unless manually edited`() = runTest {
        val createdAt = Instant.parse("2026-12-01T00:00:00Z")
        val colleaguesId = groupRepo.upsertGroup(PeopleGroup(name = "Colleagues", icon = GroupIcon.COLLEAGUES, color = GroupColor.TEAL, createdAt = createdAt))
        val teammateId = groupRepo.upsertPerson(Person(displayName = "Sam", phoneNumber = "+15552223333", createdAt = createdAt))
        groupRepo.addMembersToGroup(colleaguesId, listOf(teammateId))

        val prefillHandle = SavedStateHandle(
            mapOf(
                "eventKey" to "HOLIDAY:diwali",
                "dateIso" to "2026-12-20",
                "occasion" to "HOLIDAY",
                "personName" to "Diwali",
            ),
        )
        val vm = createViewModel(prefillHandle)
        vm.applySelectedGroups(listOf(colleaguesId))
        assertEquals(Relationship.COLLEAGUE, vm.uiState.value.selectedRelationship)
        assertTrue(vm.uiState.value.text.contains("Warmest wishes on Diwali"))

        // Manually edited text is preserved if another group is added later.
        val familyId = groupRepo.upsertGroup(PeopleGroup(name = "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = createdAt))
        val customHandle = SavedStateHandle(
            mapOf(
                "eventKey" to "HOLIDAY:christmas day",
                "dateIso" to "2026-12-25",
                "occasion" to "HOLIDAY",
                "personName" to "Christmas Day",
            ),
        )
        val customVm = createViewModel(customHandle)
        customVm.updateText("My custom note")
        customVm.applySelectedGroups(listOf(familyId))
        assertEquals("My custom note", customVm.uiState.value.text)
    }

    @Test
    fun `fromPicker consumes handoff, smart-defaults platform, and switches saved person channels dynamically`() = runTest {
        val createdAt = Instant.parse("2026-12-01T00:00:00Z")
        val samId = groupRepo.upsertPerson(
            Person(
                displayName = "Sam",
                phoneNumber = "+15552223333",
                telegramHandle = "sam_tg",
                messengerHandle = "sam.fb",
                createdAt = createdAt,
            ),
        )
        val alexId = groupRepo.upsertPerson(
            Person(
                displayName = "Alex",
                messengerHandle = "alex.fb",
                createdAt = createdAt,
            ),
        )

        // Direct @handle defaults to Telegram even when WhatsApp is also installed.
        val multiCaps = FakeSystemCapabilities(installed = setOf(Platform.WHATSAPP, Platform.TELEGRAM))
        handoff.putInitialForCompose(
            RecipientSelection(directRecipients = listOf(Recipient("@alice_dev"))),
        )
        val handleVm = createViewModel(
            savedStateHandle = SavedStateHandle(mapOf("fromPicker" to true)),
            caps = multiCaps,
        )
        assertEquals(Platform.TELEGRAM, handleVm.uiState.value.platform)

        // Messenger-only person defaults to Messenger even if Messenger isn't in installed set.
        handoff.putInitialForCompose(
            RecipientSelection(selectedPersonIds = listOf(alexId)),
        )
        val messengerVm = createViewModel(
            savedStateHandle = SavedStateHandle(mapOf("fromPicker" to true)),
            caps = multiCaps,
        )
        assertEquals(Platform.MESSENGER, messengerVm.uiState.value.platform)

        // Multi-channel Saved Person switches target address dynamically per platform.
        handoff.putInitialForCompose(
            RecipientSelection(selectedPersonIds = listOf(samId, alexId)),
        )
        val dynamicVm = createViewModel(
            savedStateHandle = SavedStateHandle(mapOf("fromPicker" to true)),
            caps = multiCaps,
        )
        dynamicVm.selectPlatform(Platform.WHATSAPP)
        assertEquals(listOf(Recipient("+15552223333", "Sam")), dynamicVm.uiState.value.resolvedRecipients)
        assertEquals(1, dynamicVm.uiState.value.incompatibleDirectCount)
        assertFalse(dynamicVm.uiState.value.resolvedPeople[1].isCompatible)

        dynamicVm.selectPlatform(Platform.TELEGRAM)
        assertEquals(listOf(Recipient("@sam_tg", "Sam")), dynamicVm.uiState.value.resolvedRecipients)

        dynamicVm.selectPlatform(Platform.MESSENGER)
        assertEquals(
            listOf(Recipient("sam.fb", "Sam"), Recipient("alex.fb", "Alex")),
            dynamicVm.uiState.value.resolvedRecipients,
        )
        assertEquals(0, dynamicVm.uiState.value.totalSkippedCount)
    }

    @Test
    fun `saving with only incompatible recipients reports INVALID_RECIPIENT instead of NO_RECIPIENTS`() = runTest {
        handoff.putInitialForCompose(
            RecipientSelection(directRecipients = listOf(Recipient("+15551234567", "Bob"))),
        )
        val vm = createViewModel(SavedStateHandle(mapOf("fromPicker" to true)))
        vm.selectPlatform(Platform.MESSENGER)
        vm.updateText("Hey Bob!")
        vm.save()

        val errors = vm.uiState.value.validationErrors
        assertTrue(ValidationError.INVALID_RECIPIENT in errors)
        assertFalse(ValidationError.NO_RECIPIENTS in errors)
    }

    @Test
    fun `stageCurrentSelectionForEdit and applyRecipientSelection preserve draft text, schedule, and platform`() = runTest {
        val createdAt = Instant.parse("2026-12-01T00:00:00Z")
        val momId = groupRepo.upsertPerson(Person(displayName = "Mom", phoneNumber = "+8801712345678", createdAt = createdAt))

        handoff.putInitialForCompose(
            RecipientSelection(directRecipients = listOf(Recipient("+15550001111", "Friend"))),
        )
        val vm = createViewModel(SavedStateHandle(mapOf("fromPicker" to true)))
        vm.selectPlatform(Platform.TELEGRAM)
        vm.updateText("Keep this draft")
        vm.setDate(LocalDate.of(2026, 12, 20))
        vm.selectRecurrence(RecurrenceOption.MONTHLY)
        vm.setAskBeforeSend(true)

        vm.stageCurrentSelectionForEdit()
        val staged = handoff.consumeInitialForEdit()!!
        assertEquals(listOf(Recipient("+15550001111", "Friend")), staged.directRecipients)

        vm.applyRecipientSelection(
            RecipientSelection(
                directRecipients = listOf(Recipient("+15550001111", "Friend")),
                selectedPersonIds = listOf(momId),
            ),
        )

        val state = vm.uiState.value
        assertEquals(Platform.TELEGRAM, state.platform)
        assertEquals("Keep this draft", state.text)
        assertEquals(LocalDate.of(2026, 12, 20), state.scheduledAt.toLocalDate())
        assertEquals(RecurrenceOption.MONTHLY, state.recurrenceOption)
        assertTrue(state.askBeforeSend)
        assertEquals(2, state.resolvedRecipients.size)
    }
}
