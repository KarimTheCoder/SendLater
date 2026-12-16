package com.fortitude.sendlater.presentation.ui.recipients

import androidx.lifecycle.SavedStateHandle
import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.model.SendOutcome
import com.fortitude.sendlater.domain.usecase.ObserveGroupsWithMembers
import com.fortitude.sendlater.domain.usecase.ObservePeopleWithGroups
import com.fortitude.sendlater.domain.usecase.ObserveRecentRecipients
import com.fortitude.sendlater.domain.usecase.ResolveComposeRecipients
import com.fortitude.sendlater.domain.usecase.ValidateMessage
import com.fortitude.sendlater.fakes.FakeDeviceContactsRepository
import com.fortitude.sendlater.fakes.FakeMessageRepository
import com.fortitude.sendlater.fakes.FakePeopleGroupRepository
import com.fortitude.sendlater.fakes.FakeSendLogRepository
import com.fortitude.sendlater.fakes.FakeSystemCapabilities
import com.fortitude.sendlater.fakes.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class SelectRecipientsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val messageRepo = FakeMessageRepository()
    private val sendLogRepo = FakeSendLogRepository()
    private val groupRepo = FakePeopleGroupRepository()
    private val deviceContactsRepo = FakeDeviceContactsRepository()
    private val validateMessage = ValidateMessage()
    private val resolveRecipients = ResolveComposeRecipients(validateMessage)
    private val capabilities = FakeSystemCapabilities(contactsPermission = true)
    private val handoff = RecipientSelectionHandoff()

    private fun createViewModel(mode: RecipientSelectionMode = RecipientSelectionMode.CREATE) =
        SelectRecipientsViewModel(
            savedStateHandle = SavedStateHandle(mapOf("mode" to mode.name)),
            observeGroupsWithMembers = ObserveGroupsWithMembers(groupRepo),
            observePeopleWithGroups = ObservePeopleWithGroups(groupRepo),
            observeRecentRecipients = ObserveRecentRecipients(messageRepo, sendLogRepo, resolveRecipients),
            deviceContactsRepository = deviceContactsRepo,
            resolveComposeRecipients = resolveRecipients,
            validateMessage = validateMessage,
            capabilities = capabilities,
            handoff = handoff,
        )

    @Test
    fun `toggles groups, saved people, and contacts with synced deduplication and allTab filtering`() = runTest {
        val now = Instant.parse("2026-12-01T00:00:00Z")
        val familyId = groupRepo.upsertGroup(PeopleGroup(name = "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = now))
        val momId = groupRepo.upsertPerson(Person(displayName = "Mom", phoneNumber = "+8801712345678", createdAt = now))
        groupRepo.addMembersToGroup(familyId, listOf(momId))

        deviceContactsRepo.contacts = listOf(
            DeviceContactCandidate(1L, "Mom Local", "01712345678", "Mobile"),
            DeviceContactCandidate(2L, "Jordan", "+15554443333", "Work"),
        )
        sendLogRepo.add(
            SendLog(
                messageId = 1L,
                platform = Platform.WHATSAPP,
                recipient = Recipient("+8801712345678", "Mom"),
                text = "Hi",
                attemptedAt = now,
                outcome = SendOutcome.SENT,
            ),
        )

        val vm = createViewModel()
        val initial = vm.uiState.value
        // Mom Local shares phoneMatchKey with Saved Person Mom, so All tab hides duplicate contact row.
        assertEquals(listOf("Jordan"), initial.allTabContacts.map { it.displayName })
        assertEquals(2, initial.filteredContacts.size)

        // Selecting Recent Mom selects Saved Person Mom (keeping both synced without duplicate direct entry).
        vm.toggleRecent(initial.filteredRecents.single())
        assertEquals(listOf(momId), vm.uiState.value.selectedPersonIds)
        assertTrue(vm.uiState.value.selectedDirectRecipients.isEmpty())
        assertTrue(vm.uiState.value.selectedRecentKeys.isNotEmpty())
        assertTrue("1:01712345678" in vm.uiState.value.selectedContactKeys)

        // Toggling Family group and Jordan device contact.
        vm.toggleGroup(familyId)
        vm.toggleDeviceContact(deviceContactsRepo.contacts[1])
        assertEquals(3, vm.uiState.value.totalSelectedCount)

        val staged = vm.stageForComposeAndGetSelection()
        assertEquals(listOf(familyId), staged.selectedGroupIds)
        assertEquals(listOf(momId), staged.selectedPersonIds)
        assertEquals(listOf(Recipient("+15554443333", "Jordan")), staged.directRecipients)
        assertEquals(staged, handoff.consumeInitialForCompose())
    }

    @Test
    fun `search query surfaces prominent quick-add for phone or @handle and fallback for bare username`() = runTest {
        val vm = createViewModel()

        vm.updateQuery("+15559876543")
        val phoneCandidate = vm.uiState.value.manualAddCandidate
        assertNotNull(phoneCandidate)
        assertTrue(phoneCandidate!!.isPhoneNumber)
        assertTrue(phoneCandidate.isProminent)
        vm.addManualFromQuery()
        assertEquals(listOf(Recipient("+15559876543")), vm.uiState.value.selectedDirectRecipients)
        assertEquals("", vm.uiState.value.query)

        vm.updateQuery("@alice_dev")
        val handleCandidate = vm.uiState.value.manualAddCandidate
        assertNotNull(handleCandidate)
        assertFalse(handleCandidate!!.isPhoneNumber)
        assertTrue(handleCandidate.isProminent)

        vm.updateQuery("alice.fb")
        val bareCandidate = vm.uiState.value.manualAddCandidate
        assertNotNull(bareCandidate)
        assertFalse(bareCandidate!!.isProminent)

        vm.updateQuery("not valid with spaces")
        assertNull(vm.uiState.value.manualAddCandidate)
    }

    @Test
    fun `edit mode seeds from handoff and upgrades matching direct recipient to saved person`() = runTest {
        val now = Instant.parse("2026-12-01T00:00:00Z")
        val momId = groupRepo.upsertPerson(Person(displayName = "Mom", phoneNumber = "+8801712345678", createdAt = now))
        handoff.putInitialForEdit(
            RecipientSelection(
                directRecipients = listOf(Recipient("01712345678", "Mom"), Recipient("@bob_dev")),
                selectedPersonIds = emptyList(),
                selectedGroupIds = emptyList(),
            ),
        )

        val vm = createViewModel(mode = RecipientSelectionMode.EDIT)
        val state = vm.uiState.value
        assertEquals(listOf(momId), state.selectedPersonIds)
        assertEquals(listOf(Recipient("@bob_dev")), state.selectedDirectRecipients)

        vm.removeChip(state.selectedChips.first { it.kind == SelectedChipKind.PERSON })
        assertTrue(vm.currentSelection().selectedPersonIds.isEmpty())
        assertEquals(listOf(Recipient("@bob_dev")), vm.currentSelection().directRecipients)
    }

    @Test
    fun `contacts permission result triggers contact loading and skip stages empty selection`() = runTest {
        capabilities.contactsPermission = false
        deviceContactsRepo.contacts = listOf(DeviceContactCandidate(1L, "Sam", "+15551112222"))

        val vm = createViewModel()
        assertFalse(vm.uiState.value.hasContactsPermission)
        assertTrue(vm.uiState.value.deviceContacts.isEmpty())

        capabilities.contactsPermission = true
        vm.onContactsPermissionResult()
        assertTrue(vm.uiState.value.hasContactsPermission)
        assertEquals(1, vm.uiState.value.deviceContacts.size)

        vm.toggleDeviceContact(deviceContactsRepo.contacts.single())
        vm.stageEmptyForCompose()
        assertTrue(handoff.consumeInitialForCompose()!!.isEmpty)
    }

    @Test
    fun `RecipientSelectionCodec round-trips special characters, empty, and malformed inputs safely`() {
        val original = RecipientSelection(
            directRecipients = listOf(
                Recipient("+8801712345678", "Mom \"Home\" & Co\nLine2"),
                Recipient("@alice_dev", null),
            ),
            selectedPersonIds = listOf(1L, 42L),
            selectedGroupIds = listOf(7L),
        )
        val encoded = RecipientSelectionCodec.encode(original)
        assertEquals(original, RecipientSelectionCodec.decode(encoded))
        assertEquals(RecipientSelection(), RecipientSelectionCodec.decode(""))
        assertEquals(RecipientSelection(), RecipientSelectionCodec.decode("not json"))
    }
}
