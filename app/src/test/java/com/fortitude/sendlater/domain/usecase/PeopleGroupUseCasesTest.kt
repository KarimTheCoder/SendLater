package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.GroupValidationError
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.PersonValidationError
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.fakes.FakePeopleGroupRepository
import com.fortitude.sendlater.fakes.FakeTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PeopleGroupUseCasesTest {

    private val repo = FakePeopleGroupRepository()
    private val time = FakeTime(Instant.parse("2026-12-05T00:00:00Z"))
    private val saveGroup = SavePeopleGroup(repo, ValidatePeopleGroup(), time)
    private val deleteGroup = DeletePeopleGroup(repo)
    private val savePerson = SavePerson(repo, ValidatePerson(), time)
    private val importContacts = ImportContactsToGroup(repo, time)
    private val removeFromGroup = RemovePersonFromGroup(repo)
    private val deletePerson = DeletePerson(repo)

    @Test
    fun `group validation rejects empty and oversized names`() = runTest {
        val empty = saveGroup(GroupDraft(name = "   ")) as SaveGroupResult.Invalid
        assertEquals(setOf(GroupValidationError.EMPTY_NAME), empty.errors)

        val tooLong = saveGroup(GroupDraft(name = "A".repeat(51))) as SaveGroupResult.Invalid
        assertEquals(setOf(GroupValidationError.NAME_TOO_LONG), tooLong.errors)

        val ok = saveGroup(GroupDraft(name = " Family ", note = " Parents ", icon = GroupIcon.FAMILY, color = GroupColor.CORAL))
        assertTrue(ok is SaveGroupResult.Success)
    }

    @Test
    fun `person recipientFor resolves platform-specific address across all four messengers`() {
        val multi = Person(
            id = 1L,
            displayName = "Alex",
            phoneNumber = "+15551234567",
            telegramHandle = "@alex_dev",
            messengerHandle = "alex.messenger",
            createdAt = time.now(),
        )
        assertEquals("+15551234567", multi.recipientFor(Platform.WHATSAPP)?.address)
        assertEquals("+15551234567", multi.recipientFor(Platform.WHATSAPP_BUSINESS)?.address)
        assertEquals("@alex_dev", multi.recipientFor(Platform.TELEGRAM)?.address)
        assertEquals("alex.messenger", multi.recipientFor(Platform.MESSENGER)?.address)

        val phoneOnly = multi.copy(telegramHandle = null, messengerHandle = null)
        assertEquals("+15551234567", phoneOnly.recipientFor(Platform.TELEGRAM)?.address)
        assertNull(phoneOnly.recipientFor(Platform.MESSENGER))
    }

    @Test
    fun `person validation enforces name, at least one contact method, and handle rules`() {
        val validate = ValidatePerson()
        assertEquals(
            setOf(PersonValidationError.EMPTY_NAME, PersonValidationError.NO_CONTACT_METHOD),
            validate("", "", null, null),
        )
        assertEquals(
            setOf(PersonValidationError.INVALID_PHONE, PersonValidationError.INVALID_TELEGRAM, PersonValidationError.INVALID_MESSENGER),
            validate("Bob", "123", "@a", "has spaces"),
        )
        assertTrue(validate("Bob", null, "bob_99", null).isEmpty())
    }

    @Test
    fun `savePerson and importContactsToGroup deduplicate by phone tail and merge handles across groups`() = runTest {
        val familyId = (saveGroup(GroupDraft(name = "Family")) as SaveGroupResult.Success).id
        val friendsId = (saveGroup(GroupDraft(name = "Friends")) as SaveGroupResult.Success).id

        val first = savePerson(
            PersonDraft(
                displayName = "Alex",
                phoneNumber = "+8801712345678",
                addToGroupId = familyId,
            ),
        ) as SavePersonResult.Success

        // Second create with local format phone & new Telegram handle reuses Alex instead of duplicating
        val second = savePerson(
            PersonDraft(
                displayName = "Alex Smith",
                phoneNumber = "01712345678",
                telegramHandle = "alex_tg",
                addToGroupId = friendsId,
            ),
        ) as SavePersonResult.Success

        assertEquals(first.id, second.id)
        val allPeople = repo.getAllPeople()
        assertEquals(1, allPeople.size)
        assertEquals("@alex_tg", allPeople.single().telegramHandle)

        val imported = importContacts(
            groupId = familyId,
            candidates = listOf(
                DeviceContactCandidate(10L, "Alex", "+880 1712-345678"),
                DeviceContactCandidate(11L, "Sara", "+15559876543"),
            ),
        )
        assertEquals(2, imported)
        assertEquals(2, repo.getAllPeople().size)

        // Removing from group preserves saved person; deleting group preserves saved people; deleting person cascades.
        removeFromGroup(familyId, first.id)
        assertEquals(1, repo.observeGroup(familyId).first()!!.memberCount)
        assertEquals(2, repo.getAllPeople().size)

        deleteGroup(familyId)
        assertNull(repo.observeGroup(familyId).first())
        assertEquals(2, repo.getAllPeople().size)

        deletePerson(first.id)
        assertEquals(1, repo.getAllPeople().size)
        assertTrue(repo.observeGroup(friendsId).first()!!.members.isEmpty())
    }
}
