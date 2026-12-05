package com.envobyte.autotext.presentation.ui.groups

import app.cash.turbine.test
import com.envobyte.autotext.domain.model.DateSource
import com.envobyte.autotext.domain.model.DetectedRelationship
import com.envobyte.autotext.domain.model.GroupPresets
import com.envobyte.autotext.domain.model.ImportantDate
import com.envobyte.autotext.domain.model.OccasionType
import com.envobyte.autotext.domain.model.PhoneOption
import com.envobyte.autotext.domain.model.Platform
import com.envobyte.autotext.domain.model.Recipient
import com.envobyte.autotext.domain.model.Relationship
import com.envobyte.autotext.domain.model.RelationshipConfidence
import com.envobyte.autotext.domain.model.RelationshipSource
import com.envobyte.autotext.domain.model.SendLog
import com.envobyte.autotext.domain.model.SendOutcome
import com.envobyte.autotext.domain.usecase.AcceptGroupSuggestion
import com.envobyte.autotext.domain.usecase.BuildGroupSuggestions
import com.envobyte.autotext.domain.usecase.DeletePeopleGroup
import com.envobyte.autotext.domain.usecase.DeletePerson
import com.envobyte.autotext.domain.usecase.DismissGroupSuggestion
import com.envobyte.autotext.domain.usecase.ObserveGroupsWithMembers
import com.envobyte.autotext.domain.usecase.ObservePeopleWithGroups
import com.envobyte.autotext.domain.usecase.ObserveRecentRecipients
import com.envobyte.autotext.domain.usecase.ResolveComposeRecipients
import com.envobyte.autotext.domain.usecase.SavePeopleGroup
import com.envobyte.autotext.domain.usecase.SavePerson
import com.envobyte.autotext.domain.usecase.ValidateMessage
import com.envobyte.autotext.domain.usecase.ValidatePeopleGroup
import com.envobyte.autotext.domain.usecase.ValidatePerson
import com.envobyte.autotext.fakes.FakeImportantDatesRepository
import com.envobyte.autotext.fakes.FakeMessageRepository
import com.envobyte.autotext.fakes.FakePeopleGroupRepository
import com.envobyte.autotext.fakes.FakeRelationshipRepository
import com.envobyte.autotext.fakes.FakeSendLogRepository
import com.envobyte.autotext.fakes.FakeSystemCapabilities
import com.envobyte.autotext.fakes.FakeTime
import com.envobyte.autotext.fakes.MainDispatcherRule
import com.envobyte.autotext.presentation.ui.recipients.RecipientSelection
import com.envobyte.autotext.presentation.ui.recipients.RecipientSelectionHandoff
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class GroupsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repo = FakePeopleGroupRepository()
    private val messageRepo = FakeMessageRepository()
    private val sendLogRepo = FakeSendLogRepository()
    private val datesRepo = FakeImportantDatesRepository()
    private val relRepo = FakeRelationshipRepository()
    private val capabilities = FakeSystemCapabilities(contactsPermission = true, calendarPermission = true)
    private val now = Instant.parse("2026-12-05T00:00:00Z")
    private val time = FakeTime(now)
    private val resolveComposeRecipients = ResolveComposeRecipients(ValidateMessage())
    private val handoff = RecipientSelectionHandoff()

    private fun createViewModel() = GroupsViewModel(
        observeGroupsWithMembers = ObserveGroupsWithMembers(repo),
        observePeopleWithGroups = ObservePeopleWithGroups(repo),
        observeRecentRecipients = ObserveRecentRecipients(messageRepo, sendLogRepo, resolveComposeRecipients),
        importantDatesRepository = datesRepo,
        relationshipRepository = relRepo,
        capabilities = capabilities,
        buildGroupSuggestions = BuildGroupSuggestions(),
        acceptGroupSuggestion = AcceptGroupSuggestion(repo, time),
        dismissGroupSuggestion = DismissGroupSuggestion(relRepo),
        savePeopleGroup = SavePeopleGroup(repo, ValidatePeopleGroup(), time),
        deletePeopleGroup = DeletePeopleGroup(repo),
        savePerson = SavePerson(repo, ValidatePerson(), time),
        deletePerson = DeletePerson(repo),
        resolveComposeRecipients = resolveComposeRecipients,
        handoff = handoff,
    )

    @Test
    fun `preset creates prefilled group editor, saves group, and searches unified sections`() = runTest {
        sendLogRepo.add(
            SendLog(
                messageId = 1L,
                platform = Platform.TELEGRAM,
                recipient = Recipient("@mom_chat", "Mom"),
                text = "Ping",
                attemptedAt = now,
                outcome = SendOutcome.SENT,
            ),
        )
        val vm = createViewModel()
        vm.uiState.test {
            val initial = expectMostRecentItem()
            assertEquals(0, initial.allGroupsCount)
            assertEquals(1, initial.allRecentsCount)

            val familyPreset = GroupPresets.defaults.first { it.name == "Family" }
            vm.openNewGroup(familyPreset)
            val withEditor = expectMostRecentItem()
            assertNotNull(withEditor.groupEditor)
            assertEquals("Family", withEditor.groupEditor!!.name)

            vm.saveGroup()
            val afterSave = expectMostRecentItem()
            assertNull(afterSave.groupEditor)
            assertEquals(1, afterSave.groups.size)
            assertEquals("Family", afterSave.groups.single().group.name)

            // Add a person, filter all sections simultaneously by query, then delete
            vm.openNewPerson()
            vm.updatePersonEditor {
                it.copy(displayName = "Mom", phoneNumber = "+15551112222", telegramHandle = "mom_chat")
            }
            vm.saveEditedPerson()
            val withPerson = expectMostRecentItem()
            assertEquals(1, withPerson.allPeopleCount)

            vm.updateQuery("nobody")
            val noMatch = expectMostRecentItem()
            assertTrue(noMatch.people.isEmpty())
            assertTrue(noMatch.groups.isEmpty())
            assertTrue(noMatch.recents.isEmpty())

            vm.updateQuery("mom_chat")
            val momMatch = expectMostRecentItem()
            assertEquals(1, momMatch.people.size)
            assertEquals(1, momMatch.recents.size)

            val savedMom = momMatch.people.single().person
            vm.requestDeletePerson(savedMom)
            vm.confirmDeletePerson()
            assertEquals(0, expectMostRecentItem().allPeopleCount)
        }
    }

    @Test
    fun `staging compose links matching recent to saved person and supports person and group staging`() = runTest {
        sendLogRepo.add(
            SendLog(
                messageId = 1L,
                platform = Platform.WHATSAPP,
                recipient = Recipient("01712345678", "Mom"),
                text = "Hi",
                attemptedAt = now,
                outcome = SendOutcome.SENT,
            ),
        )
        sendLogRepo.add(
            SendLog(
                messageId = 2L,
                platform = Platform.TELEGRAM,
                recipient = Recipient("@unsaved_dev", "Alex"),
                text = "Hey",
                attemptedAt = now.plusSeconds(60),
                outcome = SendOutcome.SENT,
            ),
        )

        val vm = createViewModel()
        vm.uiState.test {
            expectMostRecentItem()

            vm.openNewPerson()
            vm.updatePersonEditor {
                it.copy(displayName = "Mom", phoneNumber = "+8801712345678")
            }
            vm.saveEditedPerson()

            vm.openNewGroup(GroupPresets.defaults.first { it.name == "Family" })
            vm.saveGroup()

            val state = expectMostRecentItem()
            val savedMom = state.people.single().person
            val familyGroup = state.groups.single().group

            val unsavedRecent = state.recents.first { it.recipient.address == "@unsaved_dev" }
            val matchedRecent = state.recents.first { it.recipient.address == "01712345678" }

            vm.stageComposeForRecent(matchedRecent)
            assertEquals(
                RecipientSelection(selectedPersonIds = listOf(savedMom.id)),
                handoff.consumeInitialForCompose(),
            )

            vm.stageComposeForRecent(unsavedRecent)
            assertEquals(
                RecipientSelection(directRecipients = listOf(unsavedRecent.recipient)),
                handoff.consumeInitialForCompose(),
            )

            vm.stageComposeForPerson(savedMom)
            assertEquals(
                RecipientSelection(selectedPersonIds = listOf(savedMom.id)),
                handoff.consumeInitialForCompose(),
            )

            vm.stageComposeForGroup(familyGroup.id)
            assertEquals(
                RecipientSelection(selectedGroupIds = listOf(familyGroup.id)),
                handoff.consumeInitialForCompose(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `accepting relationship suggestion creates Colleagues group and clears suggestion`() = runTest {
        datesRepo.dates = listOf(
            ImportantDate(
                eventKey = "BIRTHDAY:dan:12-11",
                title = "Dan's Birthday",
                personName = "Dan",
                occasion = OccasionType.BIRTHDAY,
                month = 12,
                dayOfMonth = 11,
                source = DateSource.CALENDAR,
                phoneOptions = listOf(PhoneOption("+15554443333")),
                detectedRelationship = DetectedRelationship(
                    Relationship.COLLEAGUE,
                    RelationshipSource.CALENDAR_CUE,
                    RelationshipConfidence.HIGH,
                ),
            ),
        )
        val vm = createViewModel()
        vm.uiState.test {
            val initial = expectMostRecentItem()
            val suggestion = initial.suggestions.single()
            assertEquals("Colleagues", suggestion.targetPreset.name)

            vm.acceptSuggestion(suggestion)
            val afterAccept = expectMostRecentItem()
            assertTrue(afterAccept.suggestions.isEmpty())
            assertEquals(1, afterAccept.groups.size)
            assertEquals("Colleagues", afterAccept.groups.single().group.name)
            assertEquals(1, afterAccept.groups.single().memberCount)
        }
    }
}
