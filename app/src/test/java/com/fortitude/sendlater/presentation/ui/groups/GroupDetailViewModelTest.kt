package com.fortitude.sendlater.presentation.ui.groups

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import app.cash.turbine.turbineScope
import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.usecase.AddExistingPeopleToGroup
import com.fortitude.sendlater.domain.usecase.DeletePeopleGroup
import com.fortitude.sendlater.domain.usecase.ImportContactsToGroup
import com.fortitude.sendlater.domain.usecase.ObserveGroupDetail
import com.fortitude.sendlater.domain.usecase.ObservePeopleWithGroups
import com.fortitude.sendlater.domain.usecase.RemovePersonFromGroup
import com.fortitude.sendlater.domain.usecase.SavePeopleGroup
import com.fortitude.sendlater.domain.usecase.SavePerson
import com.fortitude.sendlater.domain.usecase.ValidatePeopleGroup
import com.fortitude.sendlater.domain.usecase.ValidatePerson
import com.fortitude.sendlater.fakes.FakeDeviceContactsRepository
import com.fortitude.sendlater.fakes.FakePeopleGroupRepository
import com.fortitude.sendlater.fakes.FakeSystemCapabilities
import com.fortitude.sendlater.fakes.FakeTime
import com.fortitude.sendlater.fakes.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class GroupDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val now = Instant.parse("2026-12-05T00:00:00Z")
    private val repo = FakePeopleGroupRepository()
    private val contactsRepo = FakeDeviceContactsRepository(
        contacts = listOf(
            DeviceContactCandidate(1L, "Alex", "+15551112222", "Mobile"),
            DeviceContactCandidate(2L, "Mia", "+15553334444", "Work"),
        ),
    )
    private val time = FakeTime(now)
    private val capabilities = FakeSystemCapabilities(contactsPermission = true)

    private fun createViewModel(groupId: Long) = GroupDetailViewModel(
        savedStateHandle = SavedStateHandle(mapOf("groupId" to groupId)),
        observeGroupDetail = ObserveGroupDetail(repo),
        observePeopleWithGroups = ObservePeopleWithGroups(repo),
        deviceContactsRepository = contactsRepo,
        savePeopleGroup = SavePeopleGroup(repo, ValidatePeopleGroup(), time),
        deletePeopleGroup = DeletePeopleGroup(repo),
        savePerson = SavePerson(repo, ValidatePerson(), time),
        importContactsToGroup = ImportContactsToGroup(repo, time),
        addExistingPeopleToGroup = AddExistingPeopleToGroup(repo),
        removePersonFromGroup = RemovePersonFromGroup(repo),
        capabilities = capabilities,
    )

    @Test
    fun `imports multiple contacts, adds saved person, removes member preserving person, and deletes group`() = runTest {
        val groupId = repo.upsertGroup(PeopleGroup(name = "Classmates", createdAt = now))
        val savedBobId = repo.upsertPerson(Person(displayName = "Bob", telegramHandle = "@bob", createdAt = now))
        val vm = createViewModel(groupId)

        turbineScope {
            val events = vm.events.testIn(backgroundScope)
            val uiStates = vm.uiState.testIn(backgroundScope)

            // Import Alex & Mia from contacts picker
            vm.openAddMembersDialog()
            val afterOpen = uiStates.expectMostRecentItem()
            assertEquals(2, afterOpen.deviceContacts.size)
            vm.toggleContactCandidate(contactsRepo.contacts[0])
            vm.toggleContactCandidate(contactsRepo.contacts[1])
            vm.confirmAddSelectedMembers()

            // Add existing saved Bob
            vm.openAddMembersDialog()
            vm.selectAddMembersMode(AddMembersMode.SAVED_PEOPLE)
            assertEquals(listOf("Bob"), uiStates.expectMostRecentItem().availableSavedPeople.map { it.displayName })
            vm.toggleSavedPerson(savedBobId)
            vm.confirmAddSelectedMembers()

            val populated = uiStates.expectMostRecentItem()
            assertEquals(3, populated.groupWithMembers!!.memberCount)

            // Removing Bob from group keeps Bob in Saved People directory
            vm.removeMember(savedBobId)
            val afterRemove = uiStates.expectMostRecentItem()
            assertEquals(2, afterRemove.groupWithMembers!!.memberCount)
            assertTrue(repo.getPerson(savedBobId) != null)

            // Deleting group emits GroupDeleted
            vm.confirmDeleteGroup()
            assertEquals(GroupDetailEvent.GroupDeleted, events.awaitItem())

            events.cancelAndIgnoreRemainingEvents()
            uiStates.cancelAndIgnoreRemainingEvents()
        }
    }
}
