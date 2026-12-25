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
    fun `selecting groups, excluding members, and splitting across platforms deduplicate on save`() = runTest {
        val createdAt = Instant.parse("2026-12-01T00:00:00Z")
        val familyId = groupRepo.upsertGroup(PeopleGroup(name = "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = createdAt))
        val momId = groupRepo.upsertPerson(Person(displayName = "Mom", phoneNumber = "+8801712345678", messengerHandle = "mom.fb", createdAt = createdAt))
        val dadId = groupRepo.upsertPerson(Person(displayName = "Dad", phoneNumber = "+8801799998888", createdAt = createdAt))
        val sisId = groupRepo.upsertPerson(Person(displayName = "Sis", phoneNumber = "+8801755556666", messengerHandle = "sis.fb", createdAt = createdAt))
        groupRepo.addMembersToGroup(familyId, listOf(momId, dadId, sisId))

        val multiCaps = FakeSystemCapabilities(installed = setOf(Platform.WHATSAPP, Platform.TELEGRAM, Platform.MESSENGER))
        val vm = createViewModel(caps = multiCaps)
        val momLocal = Recipient("01712345678", "Mom Local")
        val friend = Recipient("+15550001111", "Friend")
        vm.addRecipients(
            listOf(
                momLocal,
                Recipient("01712-345-678", "Duplicate"),
                friend,
            ),
        )
        assertEquals(2, vm.uiState.value.recipients.size)

        vm.applySelectedGroups(listOf(familyId))
        // Exclude Dad; move Sis to Messenger.
        vm.toggleGroupMemberExcluded(familyId, dadId)
        vm.setPersonPlatform(sisId, Platform.MESSENGER)

        val summary = vm.uiState.value.selectedGroupSummaries.single()
        assertEquals(2, summary.includedCount)
        assertEquals(listOf(Platform.WHATSAPP, Platform.MESSENGER), summary.activePlatforms)
        assertEquals(3, vm.uiState.value.resolvedRecipients.size)

        vm.updateText("Family dinner tonight!")
        vm.events.test {
            vm.save()
            val savedEvent = awaitItem() as ComposeEvent.Saved
            assertEquals(2, savedEvent.savedIds.size)
            val savedMessages = savedEvent.savedIds.map { repo.get(it)!! }
            val waMsg = savedMessages.first { it.platform == Platform.WHATSAPP }
            val msMsg = savedMessages.first { it.platform == Platform.MESSENGER }
            assertEquals(listOf("01712345678", "+15550001111"), waMsg.recipients.map { it.address })
            assertEquals(listOf("sis.fb"), msMsg.recipients.map { it.address })
            assertTrue(savedEvent.savedIds.all { scheduler.alarms.containsKey(it) })
        }
    }

    @Test
    fun `atomic validation fails without saving any platform bucket when text is blank`() = runTest {
        val createdAt = Instant.parse("2026-12-01T00:00:00Z")
        val momId = groupRepo.upsertPerson(Person(displayName = "Mom", phoneNumber = "+8801712345678", createdAt = createdAt))
        val alexId = groupRepo.upsertPerson(Person(displayName = "Alex", messengerHandle = "alex.fb", createdAt = createdAt))
        val multiCaps = FakeSystemCapabilities(installed = setOf(Platform.WHATSAPP, Platform.MESSENGER))
        handoff.putInitialForCompose(RecipientSelection(selectedPersonIds = listOf(momId, alexId)))
        val vm = createViewModel(SavedStateHandle(mapOf("fromPicker" to true)), caps = multiCaps)
        assertEquals(listOf(Platform.WHATSAPP, Platform.MESSENGER), vm.uiState.value.activePlatforms)

        vm.save()
        assertTrue(ValidationError.EMPTY_TEXT in vm.uiState.value.validationErrors)
        assertTrue(repo.getAll().isEmpty())
        assertTrue(scheduler.alarms.isEmpty())
    }

    @Test
    fun `editing existing WhatsApp message and adding Messenger recipient updates original ID and creates new message`() = runTest {
        val createdAt = Instant.parse("2026-12-01T00:00:00Z")
        val existingId = repo.upsert(
            com.fortitude.sendlater.domain.model.ScheduledMessage(
                platform = Platform.WHATSAPP,
                recipients = listOf(Recipient("+15551112222", "Mom")),
                text = "Original text",
                anchor = LocalDateTime.parse("2026-12-10T09:00"),
                zoneId = zone,
                recurrence = Recurrence.None,
                nextFireAt = LocalDateTime.parse("2026-12-10T09:00").atZone(zone).toInstant(),
                status = com.fortitude.sendlater.domain.model.MessageStatus.SCHEDULED,
                askBeforeSend = false,
                createdAt = createdAt,
            ),
        )
        val alexId = groupRepo.upsertPerson(Person(displayName = "Alex", messengerHandle = "alex.fb", createdAt = createdAt))
        val multiCaps = FakeSystemCapabilities(installed = setOf(Platform.WHATSAPP, Platform.MESSENGER))
        val vm = createViewModel(
            savedStateHandle = SavedStateHandle(mapOf("messageId" to existingId, "duplicate" to false)),
            caps = multiCaps,
        )
        vm.applyRecipientSelection(
            RecipientSelection(
                directRecipients = listOf(Recipient("+15551112222", "Mom")),
                selectedPersonIds = listOf(alexId),
            ),
        )
        vm.updateText("Updated text")

        vm.events.test {
            vm.save()
            val savedEvent = awaitItem() as ComposeEvent.Saved
            assertEquals(2, savedEvent.savedIds.size)
            assertTrue(existingId in savedEvent.savedIds)
            val updatedOriginal = repo.get(existingId)!!
            assertEquals(Platform.WHATSAPP, updatedOriginal.platform)
            assertEquals("Updated text", updatedOriginal.text)
            val newId = savedEvent.savedIds.first { it != existingId }
            val createdMessenger = repo.get(newId)!!
            assertEquals(Platform.MESSENGER, createdMessenger.platform)
            assertEquals(listOf(Recipient("alex.fb", "Alex")), createdMessenger.recipients)
            assertEquals("Updated text", createdMessenger.text)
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
    fun `fromPicker consumes handoff, assigns per-recipient default apps, and switches person channels dynamically`() = runTest {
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

        val multiCaps = FakeSystemCapabilities(installed = setOf(Platform.WHATSAPP, Platform.TELEGRAM))
        handoff.putInitialForCompose(
            RecipientSelection(directRecipients = listOf(Recipient("@alice_dev"))),
        )
        val handleVm = createViewModel(
            savedStateHandle = SavedStateHandle(mapOf("fromPicker" to true)),
            caps = multiCaps,
        )
        assertEquals(listOf(Platform.TELEGRAM), handleVm.uiState.value.activePlatforms)

        // Messenger-only person defaults to Messenger even if Messenger isn't in installed set.
        handoff.putInitialForCompose(
            RecipientSelection(selectedPersonIds = listOf(alexId)),
        )
        val messengerVm = createViewModel(
            savedStateHandle = SavedStateHandle(mapOf("fromPicker" to true)),
            caps = multiCaps,
        )
        assertEquals(listOf(Platform.MESSENGER), messengerVm.uiState.value.activePlatforms)

        // Multi-channel Saved Person switches target address dynamically per chosen app.
        handoff.putInitialForCompose(
            RecipientSelection(selectedPersonIds = listOf(samId, alexId)),
        )
        val dynamicVm = createViewModel(
            savedStateHandle = SavedStateHandle(mapOf("fromPicker" to true)),
            caps = multiCaps,
        )
        assertEquals(listOf(Platform.WHATSAPP, Platform.MESSENGER), dynamicVm.uiState.value.activePlatforms)
        assertEquals(
            listOf(Recipient("+15552223333", "Sam")),
            dynamicVm.uiState.value.recipientsByPlatform[Platform.WHATSAPP],
        )

        dynamicVm.setPersonPlatform(samId, Platform.TELEGRAM)
        assertEquals(
            listOf(Recipient("@sam_tg", "Sam")),
            dynamicVm.uiState.value.recipientsByPlatform[Platform.TELEGRAM],
        )

        dynamicVm.setPersonPlatform(samId, Platform.MESSENGER)
        assertEquals(
            listOf(Recipient("sam.fb", "Sam"), Recipient("alex.fb", "Alex")),
            dynamicVm.uiState.value.recipientsByPlatform[Platform.MESSENGER],
        )
        assertEquals(0, dynamicVm.uiState.value.totalSkippedCount)
    }

    @Test
    fun `saving with only incompatible recipients reports INVALID_RECIPIENT instead of NO_RECIPIENTS`() = runTest {
        handoff.putInitialForCompose(
            RecipientSelection(directRecipients = listOf(Recipient("!!", "Bad"))),
        )
        val vm = createViewModel(SavedStateHandle(mapOf("fromPicker" to true)))
        vm.updateText("Hey!")
        vm.save()

        val errors = vm.uiState.value.validationErrors
        assertTrue(ValidationError.INVALID_RECIPIENT in errors)
        assertFalse(ValidationError.NO_RECIPIENTS in errors)
    }

    @Test
    fun `stageCurrentSelectionForEdit and applyRecipientSelection preserve draft text, schedule, and platform overrides`() = runTest {
        val createdAt = Instant.parse("2026-12-01T00:00:00Z")
        val momId = groupRepo.upsertPerson(Person(displayName = "Mom", phoneNumber = "+8801712345678", telegramHandle = "@mom_tg", createdAt = createdAt))

        val friend = Recipient("+15550001111", "Friend")
        handoff.putInitialForCompose(
            RecipientSelection(directRecipients = listOf(friend), selectedPersonIds = listOf(momId)),
        )
        val vm = createViewModel(SavedStateHandle(mapOf("fromPicker" to true)))
        vm.setRecipientPlatform(friend, Platform.WHATSAPP_BUSINESS)
        vm.setPersonPlatform(momId, Platform.TELEGRAM)
        vm.updateText("Keep this draft")
        vm.setDate(LocalDate.of(2026, 12, 20))
        vm.selectRecurrence(RecurrenceOption.MONTHLY)
        vm.setAskBeforeSend(true)

        vm.stageCurrentSelectionForEdit()
        val staged = handoff.consumeInitialForEdit()!!
        assertEquals(listOf(friend), staged.directRecipients)

        vm.applyRecipientSelection(
            RecipientSelection(
                directRecipients = listOf(friend),
                selectedPersonIds = listOf(momId),
            ),
        )

        val state = vm.uiState.value
        assertEquals(Platform.WHATSAPP_BUSINESS, state.resolvedIndividuals.single().platform)
        assertEquals(Platform.TELEGRAM, state.resolvedPeople.single().platform)
        assertEquals("Keep this draft", state.text)
        assertEquals(LocalDate.of(2026, 12, 20), state.scheduledAt.toLocalDate())
        assertEquals(RecurrenceOption.MONTHLY, state.recurrenceOption)
        assertTrue(state.askBeforeSend)
        assertEquals(2, state.resolvedRecipients.size)
    }

    @Test
    fun `fromPicker preserves individualPlatforms, personPlatforms, and excludedMembersByGroup from handoff`() = runTest {
        val createdAt = Instant.parse("2026-12-01T00:00:00Z")
        val familyId = groupRepo.upsertGroup(PeopleGroup(name = "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = createdAt))
        val momId = groupRepo.upsertPerson(Person(displayName = "Mom", phoneNumber = "+8801712345678", telegramHandle = "@mom_tg", createdAt = createdAt))
        val dadId = groupRepo.upsertPerson(Person(displayName = "Dad", phoneNumber = "+8801799998888", createdAt = createdAt))
        groupRepo.addMembersToGroup(familyId, listOf(momId, dadId))

        val direct = Recipient("alice.fb", "Alice")
        val directKey = resolveRecipients.recipientDedupKey(direct)
        handoff.putInitialForCompose(
            RecipientSelection(
                directRecipients = listOf(direct),
                selectedPersonIds = emptyList(),
                selectedGroupIds = listOf(familyId),
                individualPlatforms = mapOf(directKey to setOf(Platform.MESSENGER)),
                personPlatforms = mapOf(momId to setOf(Platform.TELEGRAM)),
                excludedMembersByGroup = mapOf(familyId to setOf(dadId)),
            ),
        )
        val multiCaps = FakeSystemCapabilities(installed = setOf(Platform.WHATSAPP, Platform.TELEGRAM, Platform.MESSENGER))
        val vm = createViewModel(SavedStateHandle(mapOf("fromPicker" to true)), caps = multiCaps)

        val state = vm.uiState.value
        assertEquals(listOf(Platform.TELEGRAM, Platform.MESSENGER), state.activePlatforms)
        assertEquals(listOf(Recipient("@mom_tg", "Mom")), state.recipientsByPlatform[Platform.TELEGRAM])
        assertEquals(listOf(direct), state.recipientsByPlatform[Platform.MESSENGER])
        assertEquals(1, state.selectedGroupSummaries.single().includedCount)
        assertEquals(setOf(dadId), state.excludedMembersByGroup[familyId])
    }

    @Test
    fun `togglePersonPlatform and toggleRecipientPlatform add second platform, keep at least one, and save separate buckets`() = runTest {
        val createdAt = Instant.parse("2026-12-01T00:00:00Z")
        val samId = groupRepo.upsertPerson(
            Person(
                displayName = "Sam",
                phoneNumber = "+15552223333",
                telegramHandle = "@sam_tg",
                createdAt = createdAt,
            ),
        )
        val friend = Recipient("+15559990000", "Friend")
        val multiCaps = FakeSystemCapabilities(installed = setOf(Platform.WHATSAPP, Platform.TELEGRAM))
        handoff.putInitialForCompose(
            RecipientSelection(
                directRecipients = listOf(friend),
                selectedPersonIds = listOf(samId),
            ),
        )
        val vm = createViewModel(SavedStateHandle(mapOf("fromPicker" to true)), caps = multiCaps)
        assertEquals(listOf(Platform.WHATSAPP), vm.uiState.value.resolvedPeople.single().platforms)

        // Cannot remove the last remaining platform.
        vm.togglePersonPlatform(samId, Platform.WHATSAPP)
        assertEquals(listOf(Platform.WHATSAPP), vm.uiState.value.resolvedPeople.single().platforms)

        // Toggle Telegram ON for Sam and Friend.
        vm.togglePersonPlatform(samId, Platform.TELEGRAM)
        vm.toggleRecipientPlatform(friend, Platform.TELEGRAM)
        assertEquals(listOf(Platform.WHATSAPP, Platform.TELEGRAM), vm.uiState.value.resolvedPeople.single().platforms)
        assertEquals(listOf(Platform.WHATSAPP, Platform.TELEGRAM), vm.uiState.value.resolvedIndividuals.single().platforms)

        vm.updateText("Multi-platform hello")
        vm.events.test {
            vm.save()
            val savedEvent = awaitItem() as ComposeEvent.Saved
            assertEquals(2, savedEvent.savedIds.size)
            val savedMessages = savedEvent.savedIds.map { repo.get(it)!! }
            assertEquals(2, savedMessages.first { it.platform == Platform.WHATSAPP }.recipients.size)
            assertEquals(2, savedMessages.first { it.platform == Platform.TELEGRAM }.recipients.size)
        }
    }
}
