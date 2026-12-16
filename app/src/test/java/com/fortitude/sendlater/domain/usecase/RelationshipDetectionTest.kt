package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.DateSource
import com.fortitude.sendlater.domain.model.DetectedRelationship
import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.ImportantDate
import com.fortitude.sendlater.domain.model.ImportantDateTemplates
import com.fortitude.sendlater.domain.model.OccasionType
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.PersonWithGroups
import com.fortitude.sendlater.domain.model.PhoneOption
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.model.RelationshipConfidence
import com.fortitude.sendlater.domain.model.RelationshipOverride
import com.fortitude.sendlater.domain.model.RelationshipSource
import com.fortitude.sendlater.domain.model.TemplateTone
import com.fortitude.sendlater.fakes.FakePeopleGroupRepository
import com.fortitude.sendlater.fakes.FakeRelationshipRepository
import com.fortitude.sendlater.fakes.FakeTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RelationshipDetectionTest {

    private val now = Instant.parse("2026-12-05T00:00:00Z")

    @Test
    fun `detectFromText identifies relationships across cues and blocks false positives`() {
        assertEquals(
            Relationship.PARENT,
            RelationshipDetector.detectFromText("Mom's Birthday")?.relationship,
        )
        assertEquals(
            Relationship.PARTNER,
            RelationshipDetector.detectFromText("Our Anniversary", "Dinner with my wife")?.relationship,
        )
        assertEquals(
            Relationship.COLLEAGUE,
            RelationshipDetector.detectFromText("Alex's Birthday", calendarDisplayName = "Work")?.relationship,
        )
        assertEquals(
            Relationship.BOSS,
            RelationshipDetector.detectFromText("Manager Sarah's Birthday")?.relationship,
        )
        assertNull(RelationshipDetector.detectFromText("Dad Joke Night"))
        assertNull(RelationshipDetector.detectFromText("Boss Baby Watch Party"))
        assertNull(RelationshipDetector.detectFromText("Friends Trivia", calendarDisplayName = "Personal"))
    }

    @Test
    fun `detectFromContactName detects high-confidence family and partner contact names`() {
        assertEquals(Relationship.PARENT, RelationshipDetector.detectFromContactName("Mom")?.relationship)
        assertEquals(Relationship.PARTNER, RelationshipDetector.detectFromContactName("Sarah", "Wifey")?.relationship)
        assertEquals(Relationship.FAMILY, RelationshipDetector.detectFromContactName("Uncle Sam")?.relationship)
        assertNull(RelationshipDetector.detectFromContactName("Alex Smith"))
    }

    @Test
    fun `resolver follows manual override then group then contacts relation priority`() {
        val dateWithContactRel = ImportantDate(
            eventKey = "BIRTHDAY:alex:12-06",
            title = "Alex's Birthday",
            personName = "Alex",
            occasion = OccasionType.BIRTHDAY,
            month = 12,
            dayOfMonth = 6,
            source = DateSource.CONTACTS,
            phoneOptions = listOf(PhoneOption("+15551112222")),
            detectedRelationship = DetectedRelationship(
                Relationship.FRIEND,
                RelationshipSource.CONTACTS_RELATION,
                RelationshipConfidence.HIGH,
            ),
        )
        val colleagues = PeopleGroup(1L, "Colleagues", null, GroupIcon.COLLEAGUES, GroupColor.TEAL, now)
        val savedAlex = Person(10L, "Alex", "+15551112222", createdAt = now)
        val people = listOf(PersonWithGroups(savedAlex, listOf(colleagues)))

        // Group beats Contacts Relation
        val fromGroup = RelationshipResolver.resolve(dateWithContactRel, people, emptyMap())
        assertEquals(Relationship.COLLEAGUE, fromGroup?.relationship)
        assertEquals(RelationshipSource.PEOPLE_GROUP, fromGroup?.source)

        // Manual override beats Group, and explicit null clears relationship
        val fromManual = RelationshipResolver.resolve(
            dateWithContactRel,
            people,
            mapOf("alex" to RelationshipOverride("alex", Relationship.PARTNER)),
        )
        assertEquals(Relationship.PARTNER, fromManual?.relationship)
        assertEquals(RelationshipSource.MANUAL, fromManual?.source)

        val cleared = RelationshipResolver.resolve(
            dateWithContactRel,
            people,
            mapOf("alex" to RelationshipOverride("alex", null)),
        )
        assertNull(cleared)
    }

    @Test
    fun `templates default to Formal for boss and colleague and Warm for partner and family`() {
        val bossDefault = ImportantDateTemplates.defaultTemplateFor(OccasionType.BIRTHDAY, "Jordan Lee", Relationship.BOSS)
        assertEquals(TemplateTone.FORMAL, bossDefault.tone)
        assertTrue("Jordan" in bossDefault.text)

        val colleagueDefault = ImportantDateTemplates.defaultTemplateFor(OccasionType.BIRTHDAY, "Sam", Relationship.COLLEAGUE)
        assertEquals(TemplateTone.FORMAL, colleagueDefault.tone)

        val partnerDefault = ImportantDateTemplates.defaultTemplateFor(OccasionType.ANNIVERSARY, "Mia", Relationship.PARTNER)
        assertEquals(TemplateTone.WARM, partnerDefault.tone)
        assertTrue("favorite" in partnerDefault.text)
    }

    @Test
    fun `group suggestion creates missing Family group on accept and respects dismissal`() = runTest {
        val groupRepo = FakePeopleGroupRepository()
        val relRepo = FakeRelationshipRepository()
        val time = FakeTime(now)

        val momDate = ImportantDate(
            eventKey = "BIRTHDAY:mom:12-06",
            title = "Mom's Birthday",
            personName = "Mom",
            occasion = OccasionType.BIRTHDAY,
            month = 12,
            dayOfMonth = 6,
            source = DateSource.CONTACTS,
            phoneOptions = listOf(PhoneOption("+15551234567")),
            detectedRelationship = DetectedRelationship(
                Relationship.PARENT,
                RelationshipSource.CONTACTS_RELATION,
                RelationshipConfidence.HIGH,
            ),
        )

        val suggestions = BuildGroupSuggestions().invoke(
            dates = listOf(momDate),
            peopleWithGroups = emptyList(),
            groupsWithMembers = emptyList(),
            overrides = emptyList(),
            dismissedSuggestions = emptySet(),
        )
        val suggestion = suggestions.single()
        assertEquals("Family", suggestion.targetPreset.name)
        assertNull(suggestion.existingGroupId)

        val createdGroupId = AcceptGroupSuggestion(groupRepo, time)(suggestion)
        val group = groupRepo.observeGroup(createdGroupId).first()
        assertNotNull(group)
        assertEquals("Family", group!!.group.name)
        assertEquals(1, group.memberCount)
        assertEquals(Relationship.PARENT, group.members.single().relationship)

        // Dismissal suppresses suggestion
        DismissGroupSuggestion(relRepo)(suggestion.suggestionKey)
        val afterDismiss = BuildGroupSuggestions().invoke(
            dates = listOf(momDate),
            peopleWithGroups = emptyList(),
            groupsWithMembers = emptyList(),
            overrides = emptyList(),
            dismissedSuggestions = relRepo.observeDismissedSuggestions().first(),
        )
        assertTrue(afterDismiss.isEmpty())
    }
}
