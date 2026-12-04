package com.envobyte.autotext.presentation.ui.groups

import app.cash.turbine.test
import com.envobyte.autotext.domain.model.GroupPresets
import com.envobyte.autotext.domain.usecase.DeletePeopleGroup
import com.envobyte.autotext.domain.usecase.DeletePerson
import com.envobyte.autotext.domain.usecase.ObserveGroupsWithMembers
import com.envobyte.autotext.domain.usecase.ObservePeopleWithGroups
import com.envobyte.autotext.domain.usecase.SavePeopleGroup
import com.envobyte.autotext.domain.usecase.SavePerson
import com.envobyte.autotext.domain.usecase.ValidatePeopleGroup
import com.envobyte.autotext.domain.usecase.ValidatePerson
import com.envobyte.autotext.fakes.FakePeopleGroupRepository
import com.envobyte.autotext.fakes.FakeTime
import com.envobyte.autotext.fakes.MainDispatcherRule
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
    private val time = FakeTime(Instant.parse("2026-12-05T00:00:00Z"))

    private fun createViewModel() = GroupsViewModel(
        observeGroupsWithMembers = ObserveGroupsWithMembers(repo),
        observePeopleWithGroups = ObservePeopleWithGroups(repo),
        savePeopleGroup = SavePeopleGroup(repo, ValidatePeopleGroup(), time),
        deletePeopleGroup = DeletePeopleGroup(repo),
        savePerson = SavePerson(repo, ValidatePerson(), time),
        deletePerson = DeletePerson(repo),
    )

    @Test
    fun `preset creates prefilled group editor, saves group, and searches All People`() = runTest {
        val vm = createViewModel()
        vm.uiState.test {
            val initial = expectMostRecentItem()
            assertEquals(0, initial.allGroupsCount)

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

            // Switch to All People, add a person, filter by query, then delete
            vm.selectSection(GroupsSection.ALL_PEOPLE)
            vm.openNewPerson()
            vm.updatePersonEditor {
                it.copy(displayName = "Mom", phoneNumber = "+15551112222", telegramHandle = "mom_chat")
            }
            vm.saveEditedPerson()
            val withPerson = expectMostRecentItem()
            assertEquals(1, withPerson.allPeopleCount)

            vm.updateQuery("nobody")
            assertTrue(expectMostRecentItem().people.isEmpty())

            vm.updateQuery("mom_chat")
            val momMatch = expectMostRecentItem()
            assertEquals(1, momMatch.people.size)

            val savedMom = momMatch.people.single().person
            vm.requestDeletePerson(savedMom)
            vm.confirmDeletePerson()
            assertEquals(0, expectMostRecentItem().allPeopleCount)
        }
    }
}
