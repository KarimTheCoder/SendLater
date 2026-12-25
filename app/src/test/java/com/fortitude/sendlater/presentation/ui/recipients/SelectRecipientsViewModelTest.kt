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
import com.fortitude.sendlater.domain.usecase.SavePerson
import com.fortitude.sendlater.domain.usecase.ValidateMessage
import com.fortitude.sendlater.domain.usecase.ValidatePerson
import com.fortitude.sendlater.fakes.FakeDeviceContactsRepository
import com.fortitude.sendlater.fakes.FakeMessageRepository
import com.fortitude.sendlater.fakes.FakePeopleGroupRepository
import com.fortitude.sendlater.fakes.FakeSendLogRepository
import com.fortitude.sendlater.fakes.FakeSystemCapabilities
import com.fortitude.sendlater.fakes.FakeTime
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
import java.time.ZoneId

class SelectRecipientsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val messageRepo = FakeMessageRepository()
    private val sendLogRepo = FakeSendLogRepository()
    private val groupRepo = FakePeopleGroupRepository()
    private val deviceContactsRepo = FakeDeviceContactsRepository()
    private val validateMessage = ValidateMessage()
    private val resolveRecipients = ResolveComposeRecipients(validateMessage)
    private val savePerson = SavePerson(
        repo = groupRepo,
        validate = ValidatePerson(),
        time = FakeTime(Instant.parse("2026-12-01T00:00:00Z"), ZoneId.of("UTC")),
    )
    private val capabilities = FakeSystemCapabilities(
        installed = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
        contactsPermission = true,
    )
    private val handoff = RecipientSelectionHandoff()

    private fun createViewModel(
        mode: RecipientSelectionMode = RecipientSelectionMode.CREATE,
        caps: FakeSystemCapabilities = capabilities,
    ) = SelectRecipientsViewModel(
        savedStateHandle = SavedStateHandle(mapOf("mode" to mode.name)),
        observeGroupsWithMembers = ObserveGroupsWithMembers(groupRepo),
        observePeopleWithGroups = ObservePeopleWithGroups(groupRepo),
        observeRecentRecipients = ObserveRecentRecipients(messageRepo, sendLogRepo, resolveRecipients),
        deviceContactsRepository = deviceContactsRepo,
        resolveComposeRecipients = resolveRecipients,
        validateMessage = validateMessage,
        savePerson = savePerson,
        capabilities = caps,
        handoff = handoff,
    )

    @Test
    fun `initialPage picks first installed platform in create mode and first selected platform in edit mode`() = runTest {
        val tgOnly = createViewModel(
            caps = FakeSystemCapabilities(installed = setOf(Platform.TELEGRAM, Platform.MESSENGER), contactsPermission = false),
        )
        assertEquals(SocialPlatformPage.TELEGRAM, tgOnly.uiState.value.initialPage)

        val msOnly = createViewModel(
            caps = FakeSystemCapabilities(installed = setOf(Platform.MESSENGER), contactsPermission = false),
        )
        assertEquals(SocialPlatformPage.MESSENGER, msOnly.uiState.value.initialPage)

        val bobKey = resolveRecipients.recipientDedupKey(Recipient("bob.fb"))
        handoff.putInitialForEdit(
            RecipientSelection(
                directRecipients = listOf(Recipient("bob.fb")),
                individualPlatforms = mapOf(bobKey to setOf(Platform.MESSENGER)),
            ),
        )
        val editVm = createViewModel(mode = RecipientSelectionMode.EDIT)
        assertEquals(SocialPlatformPage.MESSENGER, editVm.uiState.value.initialPage)
    }

    @Test
    fun `per-page filtering scopes groups and saved people, sorts synced contacts first, and omits contacts on Messenger`() = runTest {
        val now = Instant.parse("2026-12-01T00:00:00Z")
        val waGroupId = groupRepo.upsertGroup(PeopleGroup(name = "PhoneGroup", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = now))
        val msGroupId = groupRepo.upsertGroup(PeopleGroup(name = "MessengerGroup", icon = GroupIcon.FRIENDS, color = GroupColor.PURPLE, createdAt = now))
        val momId = groupRepo.upsertPerson(Person(displayName = "Mom", phoneNumber = "+8801712345678", createdAt = now))
        val alexId = groupRepo.upsertPerson(Person(displayName = "Alex", messengerHandle = "alex.fb", createdAt = now))
        groupRepo.addMembersToGroup(waGroupId, listOf(momId))
        groupRepo.addMembersToGroup(msGroupId, listOf(alexId))

        deviceContactsRepo.contacts = listOf(
            DeviceContactCandidate(1L, "Aaron Unsynced", "+15550000001"),
            DeviceContactCandidate(2L, "Zoe Telegram", "+15550000002", availablePlatforms = setOf(Platform.TELEGRAM)),
            DeviceContactCandidate(3L, "Bella WhatsApp", "+15550000003", availablePlatforms = setOf(Platform.WHATSAPP)),
        )

        val vm = createViewModel()
        val waPage = vm.uiState.value.pageContents.getValue(SocialPlatformPage.WHATSAPP)
        val tgPage = vm.uiState.value.pageContents.getValue(SocialPlatformPage.TELEGRAM)
        val msPage = vm.uiState.value.pageContents.getValue(SocialPlatformPage.MESSENGER)

        assertEquals(listOf("PhoneGroup"), waPage.groups.map { it.group.name })
        assertEquals(listOf("Mom"), waPage.savedPeople.map { it.displayName })
        assertEquals("Bella WhatsApp", waPage.contacts.first().displayName)

        assertEquals(listOf("PhoneGroup"), tgPage.groups.map { it.group.name })
        assertEquals("Zoe Telegram", tgPage.contacts.first().displayName)

        assertEquals(listOf("MessengerGroup"), msPage.groups.map { it.group.name })
        assertEquals(listOf("Alex"), msPage.savedPeople.map { it.displayName })
        assertTrue(msPage.contacts.isEmpty())

        // Cross-platform search reports 0 matches on WhatsApp and 2 matches on Messenger for "alex" / "messenger".
        vm.updateQuery("Alex")
        assertEquals(0, vm.uiState.value.pageContents.getValue(SocialPlatformPage.WHATSAPP).totalMatchCount)
        assertEquals(1, vm.uiState.value.pageContents.getValue(SocialPlatformPage.MESSENGER).totalMatchCount)
    }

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
                platform = Platform.TELEGRAM,
                recipient = Recipient("+8801712345678", "Mom"),
                text = "Hi",
                attemptedAt = now,
                outcome = SendOutcome.SENT,
            ),
        )

        val vm = createViewModel()
        val initialWa = vm.uiState.value.pageContents.getValue(SocialPlatformPage.WHATSAPP)
        val initialTg = vm.uiState.value.pageContents.getValue(SocialPlatformPage.TELEGRAM)
        assertEquals(listOf("Jordan"), initialWa.allTabContacts.map { it.displayName })
        assertEquals(2, initialWa.contacts.size)

        // Selecting Recent Mom on Telegram selects Saved Person Mom on Telegram.
        vm.toggleRecent(initialTg.recents.single(), SocialPlatformPage.TELEGRAM)
        assertEquals(listOf(momId), vm.uiState.value.selectedPersonIds)
        assertEquals(setOf(Platform.TELEGRAM), vm.uiState.value.personPlatforms[momId])
        assertTrue(vm.uiState.value.selectedDirectRecipients.isEmpty())
        val updatedTg = vm.uiState.value.pageContents.getValue(SocialPlatformPage.TELEGRAM)
        assertTrue(updatedTg.selectedRecentKeys.isNotEmpty())
        assertTrue("1:01712345678" in updatedTg.selectedContactKeysOnPage)

        // Selecting Family on Telegram deduplicates with Mom -> still 1; adding Jordan on WA -> 2.
        vm.toggleGroup(familyId, SocialPlatformPage.TELEGRAM)
        vm.toggleDeviceContact(deviceContactsRepo.contacts[1], SocialPlatformPage.WHATSAPP)
        assertEquals(2, vm.uiState.value.totalSelectedCount)
        assertEquals(1, vm.uiState.value.selectedCountByPage[SocialPlatformPage.WHATSAPP])
        assertEquals(1, vm.uiState.value.selectedCountByPage[SocialPlatformPage.TELEGRAM])

        val staged = vm.stageForComposeAndGetSelection()
        assertEquals(listOf(familyId), staged.selectedGroupIds)
        assertEquals(listOf(momId), staged.selectedPersonIds)
        assertEquals(setOf(Platform.TELEGRAM), staged.personPlatforms[momId])
        assertEquals(setOf(Platform.TELEGRAM), staged.groupPlatforms[familyId])
        assertEquals(listOf(Recipient("+15554443333", "Jordan")), staged.directRecipients)
        assertEquals(staged, handoff.consumeInitialForCompose())
    }

    @Test
    fun `selecting same person, contact, or group on second platform prompts Send on both, Switch, or Cancel`() = runTest {
        val now = Instant.parse("2026-12-01T00:00:00Z")
        val teamId = groupRepo.upsertGroup(PeopleGroup(name = "Team", icon = GroupIcon.COLLEAGUES, color = GroupColor.TEAL, createdAt = now))
        val samId = groupRepo.upsertPerson(Person(displayName = "Sam", phoneNumber = "+15551110001", createdAt = now))
        groupRepo.addMembersToGroup(teamId, listOf(samId))
        val jordan = DeviceContactCandidate(2L, "Jordan", "+15554443333")
        deviceContactsRepo.contacts = listOf(jordan)

        val vm = createViewModel()

        // Saved person: select on WhatsApp, tap on Telegram -> prompt.
        vm.toggleSavedPerson(samId, SocialPlatformPage.WHATSAPP)
        vm.toggleSavedPerson(samId, SocialPlatformPage.TELEGRAM)
        val personPrompt = vm.uiState.value.duplicatePlatformPrompt
        assertNotNull(personPrompt)
        assertEquals(listOf(Platform.WHATSAPP), personPrompt!!.existingPlatforms)
        assertEquals(Platform.TELEGRAM, personPrompt.newPlatform)

        // Cancel keeps WhatsApp only.
        vm.dismissDuplicatePrompt()
        assertNull(vm.uiState.value.duplicatePlatformPrompt)
        assertEquals(setOf(Platform.WHATSAPP), vm.uiState.value.personPlatforms[samId])

        // Send on both keeps WhatsApp + Telegram.
        vm.toggleSavedPerson(samId, SocialPlatformPage.TELEGRAM)
        vm.confirmDuplicateSendOnBoth()
        assertEquals(setOf(Platform.WHATSAPP, Platform.TELEGRAM), vm.uiState.value.personPlatforms[samId])
        assertEquals(2, vm.uiState.value.totalSelectedCount)
        assertEquals(1, vm.uiState.value.selectedCountByPage[SocialPlatformPage.WHATSAPP])
        assertEquals(1, vm.uiState.value.selectedCountByPage[SocialPlatformPage.TELEGRAM])

        // Unchecking on WhatsApp leaves Telegram selected.
        vm.toggleSavedPerson(samId, SocialPlatformPage.WHATSAPP)
        assertEquals(setOf(Platform.TELEGRAM), vm.uiState.value.personPlatforms[samId])
        assertTrue(samId in vm.uiState.value.selectedPersonIds)

        // Direct contact: select on WhatsApp, tap on Telegram -> Switch replaces WhatsApp with Telegram.
        vm.toggleDeviceContact(jordan, SocialPlatformPage.WHATSAPP)
        vm.toggleDeviceContact(jordan, SocialPlatformPage.TELEGRAM)
        assertNotNull(vm.uiState.value.duplicatePlatformPrompt)
        vm.confirmDuplicateSwitchPlatform()
        val jordanKey = resolveRecipients.recipientDedupKey(Recipient(jordan.phoneNumber, jordan.displayName))
        assertEquals(setOf(Platform.TELEGRAM), vm.uiState.value.individualPlatforms[jordanKey])

        // Group: select on WhatsApp, tap on Telegram -> prompt -> Send on both.
        vm.toggleGroup(teamId, SocialPlatformPage.WHATSAPP)
        vm.toggleGroup(teamId, SocialPlatformPage.TELEGRAM)
        assertTrue(vm.uiState.value.duplicatePlatformPrompt?.target is DuplicatePlatformTarget.Group)
        vm.confirmDuplicateSendOnBoth()
        assertEquals(setOf(Platform.WHATSAPP, Platform.TELEGRAM), vm.uiState.value.groupPlatforms[teamId])
    }

    @Test
    fun `synced device contact availablePlatforms drives default platform selection`() = runTest {
        deviceContactsRepo.contacts = listOf(
            DeviceContactCandidate(
                contactId = 1L,
                displayName = "TgOnly",
                phoneNumber = "+15551110000",
                availablePlatforms = setOf(Platform.TELEGRAM),
            ),
            DeviceContactCandidate(
                contactId = 2L,
                displayName = "BizOnly",
                phoneNumber = "+15552220000",
                availablePlatforms = setOf(Platform.WHATSAPP_BUSINESS),
            ),
        )
        val vm = createViewModel()
        vm.toggleDeviceContact(deviceContactsRepo.contacts[0], SocialPlatformPage.TELEGRAM)
        vm.toggleDeviceContact(deviceContactsRepo.contacts[1], SocialPlatformPage.WHATSAPP)

        val tgPage = vm.uiState.value.pageContents.getValue(SocialPlatformPage.TELEGRAM)
        val waPage = vm.uiState.value.pageContents.getValue(SocialPlatformPage.WHATSAPP)
        assertEquals(Platform.TELEGRAM, tgPage.selectedPlatformByContactKeyOnPage["1:+15551110000"])
        assertEquals(Platform.WHATSAPP_BUSINESS, waPage.selectedPlatformByContactKeyOnPage["2:+15552220000"])
    }

    @Test
    fun `search query surfaces quick-add for phone, @handle, and links, and opens sheet for bare text`() = runTest {
        val vm = createViewModel()

        vm.updateQuery("+15559876543")
        val phoneCandidate = vm.uiState.value.manualAddCandidate
        assertNotNull(phoneCandidate)
        assertTrue(phoneCandidate!!.isPhoneNumber)
        assertTrue(phoneCandidate.isProminent)
        vm.addManualFromQuery()
        assertEquals(listOf(Recipient("+15559876543")), vm.uiState.value.selectedDirectRecipients)
        assertEquals("", vm.uiState.value.query)

        vm.updateQuery("https://m.me/john.doe")
        val msLink = vm.uiState.value.manualAddCandidate
        assertNotNull(msLink)
        assertTrue(msLink!!.isProminent)
        assertTrue(msLink.fromLink)
        assertEquals(Platform.MESSENGER, msLink.inferredPlatform)
        vm.addManualFromQuery()
        val msKey = resolveRecipients.recipientDedupKey(Recipient("john.doe"))
        assertEquals(setOf(Platform.MESSENGER), vm.uiState.value.individualPlatforms[msKey])

        vm.selectPlatformPage(SocialPlatformPage.MESSENGER)
        vm.updateQuery("alice.fb")
        val bareCandidate = vm.uiState.value.manualAddCandidate
        assertNotNull(bareCandidate)
        assertFalse(bareCandidate!!.isProminent)
        vm.addManualFromQuery()
        val sheet = vm.uiState.value.addSheet
        assertNotNull(sheet)
        assertEquals("alice.fb", sheet!!.addressInput)
        assertEquals(AddRecipientTab.MESSENGER, sheet.tab)
        assertTrue(sheet.saveToPeople)
    }

    @Test
    fun `add recipient sheet saves Messenger link to People, validates errors, and supports WhatsApp Business`() = runTest {
        val vm = createViewModel()

        vm.openAddRecipientSheet()
        vm.updateAddRecipientAddress("https://m.me/sara.fb")
        assertEquals(AddRecipientTab.MESSENGER, vm.uiState.value.addSheet?.tab)
        assertTrue(vm.uiState.value.addSheet!!.saveToPeople)

        vm.submitAddRecipient()
        assertEquals(AddRecipientError.NAME_REQUIRED_TO_SAVE, vm.uiState.value.addSheet?.error)

        vm.updateAddRecipientName("Sara")
        vm.submitAddRecipient()
        assertNull(vm.uiState.value.addSheet)
        val savedSara = groupRepo.getAllPeople().single { it.displayName == "Sara" }
        assertEquals("sara.fb", savedSara.messengerHandle)
        assertTrue(savedSara.id in vm.uiState.value.selectedPersonIds)
        assertEquals(setOf(Platform.MESSENGER), vm.uiState.value.personPlatforms[savedSara.id])

        vm.openAddRecipientSheet()
        vm.selectAddRecipientTab(AddRecipientTab.WHATSAPP)
        vm.setAddRecipientWhatsAppBusiness(true)
        assertFalse(vm.uiState.value.addSheet!!.saveToPeople)
        vm.updateAddRecipientAddress("bad")
        vm.submitAddRecipient()
        assertEquals(AddRecipientError.INVALID_PHONE, vm.uiState.value.addSheet?.error)

        vm.updateAddRecipientAddress("https://wa.me/8801712345678")
        vm.submitAddRecipient()
        assertNull(vm.uiState.value.addSheet)
        val waKey = resolveRecipients.recipientDedupKey(Recipient("+8801712345678"))
        assertEquals(setOf(Platform.WHATSAPP_BUSINESS), vm.uiState.value.individualPlatforms[waKey])
    }

    @Test
    fun `edit mode seeds from handoff including platforms and excluded group members`() = runTest {
        val now = Instant.parse("2026-12-01T00:00:00Z")
        val familyId = groupRepo.upsertGroup(PeopleGroup(name = "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = now))
        val momId = groupRepo.upsertPerson(Person(displayName = "Mom", phoneNumber = "+8801712345678", telegramHandle = "@mom_tg", createdAt = now))
        val dadId = groupRepo.upsertPerson(Person(displayName = "Dad", phoneNumber = "+8801799998888", createdAt = now))
        groupRepo.addMembersToGroup(familyId, listOf(momId, dadId))

        val bobKey = resolveRecipients.recipientDedupKey(Recipient("@bob_dev"))
        handoff.putInitialForEdit(
            RecipientSelection(
                directRecipients = listOf(Recipient("01712345678", "Mom"), Recipient("@bob_dev")),
                selectedPersonIds = emptyList(),
                selectedGroupIds = listOf(familyId),
                individualPlatforms = mapOf(bobKey to setOf(Platform.MESSENGER)),
                personPlatforms = mapOf(momId to setOf(Platform.TELEGRAM)),
                excludedMembersByGroup = mapOf(familyId to setOf(dadId)),
            ),
        )

        val vm = createViewModel(mode = RecipientSelectionMode.EDIT)
        val state = vm.uiState.value
        assertEquals(listOf(momId), state.selectedPersonIds)
        assertEquals(setOf(Platform.TELEGRAM), state.personPlatforms[momId])
        assertEquals(setOf(Platform.MESSENGER), state.individualPlatforms[bobKey])
        assertEquals(setOf(dadId), state.excludedMembersByGroup[familyId])

        vm.removeChip(state.selectedChips.first { it.kind == SelectedChipKind.PERSON })
        assertTrue(vm.currentSelection().selectedPersonIds.isEmpty())
        assertEquals(listOf(Recipient("@bob_dev")), vm.currentSelection().directRecipients)
    }

    @Test
    fun `totalSelectedCount counts resolved deduplicated individual recipients across groups and exclusions`() = runTest {
        val now = Instant.parse("2026-12-01T00:00:00Z")
        val teamId = groupRepo.upsertGroup(PeopleGroup(name = "Team", icon = GroupIcon.COLLEAGUES, color = GroupColor.TEAL, createdAt = now))
        val aliceId = groupRepo.upsertPerson(Person(displayName = "Alice", phoneNumber = "+15551110001", createdAt = now))
        val bobId = groupRepo.upsertPerson(Person(displayName = "Bob", phoneNumber = "+15551110002", createdAt = now))
        groupRepo.addMembersToGroup(teamId, listOf(aliceId, bobId))

        val charlie = DeviceContactCandidate(3L, "Charlie", "+15551110003")
        deviceContactsRepo.contacts = listOf(charlie)

        val vm = createViewModel()
        assertEquals(0, vm.uiState.value.totalSelectedCount)

        vm.toggleGroup(teamId, SocialPlatformPage.WHATSAPP)
        vm.toggleDeviceContact(charlie, SocialPlatformPage.WHATSAPP)
        assertEquals(3, vm.uiState.value.totalSelectedCount)

        vm.toggleSavedPerson(aliceId, SocialPlatformPage.WHATSAPP)
        assertEquals(3, vm.uiState.value.totalSelectedCount)

        vm.toggleSavedPerson(aliceId, SocialPlatformPage.WHATSAPP)
        vm.toggleGroupMemberExcluded(teamId, bobId)
        assertEquals(2, vm.uiState.value.totalSelectedCount)

        vm.toggleGroupMemberExcluded(teamId, aliceId)
        vm.toggleDeviceContact(charlie, SocialPlatformPage.WHATSAPP)
        assertEquals(0, vm.uiState.value.totalSelectedCount)
    }

    @Test
    fun `contacts permission result triggers contact loading`() = runTest {
        capabilities.contactsPermission = false
        deviceContactsRepo.contacts = listOf(DeviceContactCandidate(1L, "Sam", "+15551112222"))

        val vm = createViewModel()
        assertFalse(vm.uiState.value.hasContactsPermission)
        assertTrue(vm.uiState.value.deviceContacts.isEmpty())

        capabilities.contactsPermission = true
        vm.onContactsPermissionResult()
        assertTrue(vm.uiState.value.hasContactsPermission)
        assertEquals(1, vm.uiState.value.deviceContacts.size)
    }

    @Test
    fun `RecipientSelectionCodec round-trips multi-platform sets, groupPlatforms, special characters, and legacy single-string JSON`() {
        val original = RecipientSelection(
            directRecipients = listOf(
                Recipient("+8801712345678", "Mom \"Home\" & Co\nLine2"),
                Recipient("@alice_dev", null),
            ),
            selectedPersonIds = listOf(1L, 42L),
            selectedGroupIds = listOf(7L),
            individualPlatforms = mapOf("handle:alice_dev" to setOf(Platform.TELEGRAM, Platform.MESSENGER)),
            personPlatforms = mapOf(
                1L to setOf(Platform.WHATSAPP_BUSINESS),
                42L to setOf(Platform.WHATSAPP, Platform.TELEGRAM),
            ),
            groupPlatforms = mapOf(7L to setOf(Platform.WHATSAPP, Platform.MESSENGER)),
            excludedMembersByGroup = mapOf(7L to setOf(42L)),
        )
        val encoded = RecipientSelectionCodec.encode(original)
        assertEquals(original, RecipientSelectionCodec.decode(encoded))

        // Legacy JSON with single-string platform values still decodes into single-element sets.
        val legacySingleJson =
            """{"direct":[{"address":"+15551112222"}],"personIds":[3],"groupIds":[9],"individualPlatforms":{"phone:15551112222":"TELEGRAM"},"personPlatforms":{"3":"MESSENGER"}}"""
        val decodedSingle = RecipientSelectionCodec.decode(legacySingleJson)
        assertEquals(mapOf("phone:15551112222" to setOf(Platform.TELEGRAM)), decodedSingle.individualPlatforms)
        assertEquals(mapOf(3L to setOf(Platform.MESSENGER)), decodedSingle.personPlatforms)
        assertTrue(decodedSingle.groupPlatforms.isEmpty())

        // Very old JSON without platform/exclusion keys still decodes cleanly.
        val legacyJson = """{"direct":[{"address":"+15551112222"}],"personIds":[3],"groupIds":[9]}"""
        val decodedLegacy = RecipientSelectionCodec.decode(legacyJson)
        assertEquals(listOf(Recipient("+15551112222")), decodedLegacy.directRecipients)
        assertEquals(listOf(3L), decodedLegacy.selectedPersonIds)
        assertEquals(listOf(9L), decodedLegacy.selectedGroupIds)
        assertTrue(decodedLegacy.individualPlatforms.isEmpty())
        assertTrue(decodedLegacy.personPlatforms.isEmpty())
        assertTrue(decodedLegacy.groupPlatforms.isEmpty())
        assertTrue(decodedLegacy.excludedMembersByGroup.isEmpty())

        assertEquals(RecipientSelection(), RecipientSelectionCodec.decode(""))
        assertEquals(RecipientSelection(), RecipientSelectionCodec.decode("not json"))
    }
}
