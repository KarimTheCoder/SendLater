package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.DetectedRelationship
import com.fortitude.sendlater.domain.model.GroupSuggestion
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.ImportantDate
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.PersonWithGroups
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.model.RelationshipConfidence
import com.fortitude.sendlater.domain.model.RelationshipOverride
import com.fortitude.sendlater.domain.model.RelationshipSource
import com.fortitude.sendlater.domain.model.normalizeEventPersonKey
import com.fortitude.sendlater.domain.repository.PeopleGroupRepository
import com.fortitude.sendlater.domain.repository.RelationshipRepository
import com.fortitude.sendlater.domain.time.TimeProvider

/** Detects relationship cues from calendar titles/descriptions/calendar names and contact names. */
object RelationshipDetector {

    private val FALSE_POSITIVE_PHRASES = Regex(
        """(?i)\b(dad\s+joke|family\s+guy|family\s+feud|boss\s+baby|friends\s+trivia|friends\s+reunion|friendsgiving|office\s+hours|office\s+party)\b""",
    )

    private val PARTNER_REGEX = Regex(
        """(?i)\b(wife|husband|spouse|partner|fianc[eé]e?|girlfriend|boyfriend|hubby|wifey|bae|our\s+anniversary|wedding\s+anniversary)\b""",
    )
    private val PARENT_REGEX = Regex(
        """(?i)\b(mom|mommy|mum|mummy|mother|dad|daddy|father|papa|mama|amma|abbu)\b""",
    )
    private val SIBLING_REGEX = Regex(
        """(?i)\b(sister|brother|lil\s+sis|big\s+sis|lil\s+bro|big\s+bro)\b""",
    )
    private val FAMILY_REGEX = Regex(
        """(?i)\b(son|daughter|grandma|grandmother|grandpa|grandfather|nana|nani|dada|dadi|auntie|aunt|uncle|cousin|nephew|niece|in-laws?|family)\b""",
    )
    private val BOSS_REGEX = Regex(
        """(?i)\b(boss|manager|supervisor|director|ceo|team\s+lead)\b""",
    )
    private val COLLEAGUE_REGEX = Regex(
        """(?i)\b(work\s+anniversary|colleague|coworker|co-worker|teammate)\b""",
    )
    private val CLASSMATE_REGEX = Regex(
        """(?i)\b(classmate|alumni|batchmate|schoolmate|college\s+friend|uni\s+friend)\b""",
    )
    private val FRIEND_REGEX = Regex(
        """(?i)\b(best\s+friend|bestie|bff|buddy|pal|friend)\b""",
    )

    private val NAME_PARTNER = setOf("wife", "husband", "hubby", "wifey", "spouse", "bae")
    private val NAME_PARENT = setOf("mom", "mommy", "mum", "mummy", "mother", "dad", "daddy", "father", "papa", "mama", "amma", "abbu")
    private val NAME_SIBLING = setOf("sis", "lil sis", "big sis", "sister", "brother")
    private val NAME_FAMILY_SINGLE = setOf("grandma", "grandmother", "grandpa", "grandfather", "nana", "nani", "dada", "dadi")
    private val NAME_FAMILY_PREFIX = listOf("uncle ", "aunt ", "auntie ")
    private val NAME_BOSS = setOf("boss")

    fun detectFromText(
        title: String,
        description: String? = null,
        calendarDisplayName: String? = null,
    ): DetectedRelationship? {
        val combined = buildString {
            append(title)
            if (!description.isNullOrBlank()) {
                append(' ')
                append(description)
            }
        }
        if (FALSE_POSITIVE_PHRASES.containsMatchIn(combined)) {
            return null
        }

        val keywordMatch = when {
            PARTNER_REGEX.containsMatchIn(combined) -> Relationship.PARTNER
            PARENT_REGEX.containsMatchIn(combined) -> Relationship.PARENT
            SIBLING_REGEX.containsMatchIn(combined) -> Relationship.SIBLING
            FAMILY_REGEX.containsMatchIn(combined) -> Relationship.FAMILY
            BOSS_REGEX.containsMatchIn(combined) -> Relationship.BOSS
            COLLEAGUE_REGEX.containsMatchIn(combined) -> Relationship.COLLEAGUE
            CLASSMATE_REGEX.containsMatchIn(combined) -> Relationship.CLASSMATE
            FRIEND_REGEX.containsMatchIn(combined) -> Relationship.FRIEND
            else -> null
        }
        if (keywordMatch != null) {
            return DetectedRelationship(
                relationship = keywordMatch,
                source = RelationshipSource.CALENDAR_CUE,
                confidence = RelationshipConfidence.HIGH,
            )
        }

        val calName = calendarDisplayName.orEmpty().lowercase()
        val calendarMatch = when {
            "family" in calName -> Relationship.FAMILY
            "work" in calName || "office" in calName || "colleague" in calName -> Relationship.COLLEAGUE
            "classmate" in calName || "alumni" in calName -> Relationship.CLASSMATE
            "friend" in calName -> Relationship.FRIEND
            else -> null
        }
        return calendarMatch?.let {
            DetectedRelationship(
                relationship = it,
                source = RelationshipSource.CALENDAR_CUE,
                confidence = RelationshipConfidence.HIGH,
            )
        }
    }

    fun detectFromContactName(displayName: String, nickname: String? = null): DetectedRelationship? {
        val candidates = listOfNotNull(
            nickname?.trim()?.lowercase()?.takeIf { it.isNotEmpty() },
            displayName.trim().lowercase().takeIf { it.isNotEmpty() },
        )
        for (raw in candidates) {
            val match = when {
                raw in NAME_PARTNER -> Relationship.PARTNER
                raw in NAME_PARENT -> Relationship.PARENT
                raw in NAME_SIBLING -> Relationship.SIBLING
                raw in NAME_FAMILY_SINGLE -> Relationship.FAMILY
                NAME_FAMILY_PREFIX.any { raw.startsWith(it) } -> Relationship.FAMILY
                raw in NAME_BOSS -> Relationship.BOSS
                else -> null
            }
            if (match != null) {
                return DetectedRelationship(
                    relationship = match,
                    source = RelationshipSource.CONTACT_NAME,
                    confidence = RelationshipConfidence.HIGH,
                )
            }
        }
        return null
    }
}

object RelationshipResolver {

    fun resolve(
        date: ImportantDate,
        peopleWithGroups: List<PersonWithGroups>,
        overridesByPersonKey: Map<String, RelationshipOverride>,
    ): DetectedRelationship? {
        val personKey = normalizeEventPersonKey(date.personName)
        if (personKey in overridesByPersonKey) {
            val explicit = overridesByPersonKey.getValue(personKey).relationship ?: return null
            return DetectedRelationship(
                relationship = explicit,
                source = RelationshipSource.MANUAL,
                confidence = RelationshipConfidence.HIGH,
            )
        }

        val matchedPerson = findMatchingPerson(date, personKey, peopleWithGroups)
        if (matchedPerson != null) {
            matchedPerson.person.relationship?.let { savedRel ->
                return DetectedRelationship(
                    relationship = savedRel,
                    source = RelationshipSource.MANUAL,
                    confidence = RelationshipConfidence.HIGH,
                )
            }
            val groupRel = matchedPerson.groups.firstNotNullOfOrNull { it.inferredRelationship() }
            if (groupRel != null) {
                return DetectedRelationship(
                    relationship = groupRel,
                    source = RelationshipSource.PEOPLE_GROUP,
                    confidence = RelationshipConfidence.HIGH,
                )
            }
        }

        return date.detectedRelationship
    }

    fun findMatchingPerson(
        date: ImportantDate,
        normalizedPersonKey: String,
        peopleWithGroups: List<PersonWithGroups>,
    ): PersonWithGroups? {
        val eventPhoneKeys = date.phoneOptions.mapNotNull { Person.phoneMatchKeyOf(it.number) }.toSet()
        if (eventPhoneKeys.isNotEmpty()) {
            peopleWithGroups.firstOrNull { entry ->
                entry.person.phoneMatchKey != null && entry.person.phoneMatchKey in eventPhoneKeys
            }?.let { return it }
        }
        if (normalizedPersonKey.isNotEmpty()) {
            peopleWithGroups.firstOrNull { entry ->
                normalizeEventPersonKey(entry.person.displayName) == normalizedPersonKey
            }?.let { return it }
        }
        return null
    }
}

class BuildGroupSuggestions {

    fun singleForDate(
        date: ImportantDate,
        resolved: DetectedRelationship?,
        peopleWithGroups: List<PersonWithGroups>,
        groupsWithMembers: List<GroupWithMembers>,
        dismissedSuggestions: Set<String>,
    ): GroupSuggestion? {
        if (resolved == null ||
            resolved.confidence != RelationshipConfidence.HIGH ||
            resolved.source == RelationshipSource.PEOPLE_GROUP
        ) {
            return null
        }

        val targetPreset = resolved.relationship.suggestedGroupPreset
        val personKey = normalizeEventPersonKey(date.personName)
        if (personKey.isEmpty()) return null

        val suggestionKey = "${targetPreset.name.lowercase()}:$personKey"
        if (suggestionKey in dismissedSuggestions) return null

        val targetGroup = groupsWithMembers.firstOrNull { g ->
            g.group.icon == targetPreset.icon || g.group.name.equals(targetPreset.name, ignoreCase = true)
        }
        val matchedPerson = RelationshipResolver.findMatchingPerson(date, personKey, peopleWithGroups)
        if (matchedPerson != null && targetGroup != null) {
            val alreadyInGroup = targetGroup.members.any { it.id == matchedPerson.person.id }
            if (alreadyInGroup) return null
        }

        val phone = date.phoneOptions.firstOrNull()?.number ?: matchedPerson?.person?.phoneNumber
        if (phone == null && matchedPerson == null) return null

        return GroupSuggestion(
            suggestionKey = suggestionKey,
            personKey = personKey,
            displayName = matchedPerson?.person?.displayName ?: date.personName,
            phoneNumber = phone,
            existingPersonId = matchedPerson?.person?.id,
            relationship = resolved.relationship,
            targetPreset = targetPreset,
            existingGroupId = targetGroup?.group?.id,
        )
    }

    operator fun invoke(
        dates: List<ImportantDate>,
        peopleWithGroups: List<PersonWithGroups>,
        groupsWithMembers: List<GroupWithMembers>,
        overrides: List<RelationshipOverride>,
        dismissedSuggestions: Set<String>,
    ): List<GroupSuggestion> {
        val overridesByKey = overrides.associateBy(RelationshipOverride::personKey)
        val seenKeys = hashSetOf<String>()
        val result = mutableListOf<GroupSuggestion>()

        for (date in dates) {
            val resolved = RelationshipResolver.resolve(date, peopleWithGroups, overridesByKey)
            val suggestion = singleForDate(
                date = date,
                resolved = resolved,
                peopleWithGroups = peopleWithGroups,
                groupsWithMembers = groupsWithMembers,
                dismissedSuggestions = dismissedSuggestions,
            ) ?: continue
            if (seenKeys.add(suggestion.suggestionKey)) {
                result += suggestion
            }
        }
        return result.sortedBy { it.displayName.lowercase() }
    }
}

class AcceptGroupSuggestion(
    private val groupRepo: PeopleGroupRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(suggestion: GroupSuggestion): Long {
        val now = time.now()
        val groupId = suggestion.existingGroupId ?: groupRepo.upsertGroup(
            PeopleGroup(
                name = suggestion.targetPreset.name,
                icon = suggestion.targetPreset.icon,
                color = suggestion.targetPreset.color,
                createdAt = now,
            ),
        )

        val personId = resolvePersonId(suggestion, now)
        groupRepo.addMembersToGroup(groupId, listOf(personId))
        return groupId
    }

    private suspend fun resolvePersonId(suggestion: GroupSuggestion, now: java.time.Instant): Long {
        val existingById = suggestion.existingPersonId?.let { groupRepo.getPerson(it) }
        val matchKey = Person.phoneMatchKeyOf(suggestion.phoneNumber)
        val matched = existingById ?: if (matchKey != null) {
            groupRepo.getAllPeople().firstOrNull { it.phoneMatchKey == matchKey }
        } else {
            null
        }
        return if (matched != null) {
            if (matched.relationship == null) {
                groupRepo.upsertPerson(matched.copy(relationship = suggestion.relationship))
            }
            matched.id
        } else {
            groupRepo.upsertPerson(
                Person(
                    displayName = suggestion.displayName,
                    phoneNumber = suggestion.phoneNumber,
                    relationship = suggestion.relationship,
                    createdAt = now,
                ),
            )
        }
    }
}

class SetRelationshipOverride(
    private val relationshipRepo: RelationshipRepository,
    private val groupRepo: PeopleGroupRepository,
) {
    suspend operator fun invoke(
        personName: String,
        relationship: Relationship?,
        phoneNumbers: List<String> = emptyList(),
    ) {
        val personKey = normalizeEventPersonKey(personName)
        if (personKey.isNotEmpty()) {
            relationshipRepo.setOverride(personKey, relationship)
        }

        val phoneKeys = phoneNumbers.mapNotNull { Person.phoneMatchKeyOf(it) }.toSet()
        val matchingPeople = groupRepo.getAllPeople().filter { person ->
            (phoneKeys.isNotEmpty() && person.phoneMatchKey in phoneKeys) ||
                (personKey.isNotEmpty() && normalizeEventPersonKey(person.displayName) == personKey)
        }
        matchingPeople.forEach { person ->
            groupRepo.upsertPerson(person.copy(relationship = relationship))
        }
    }
}

class DismissGroupSuggestion(
    private val relationshipRepo: RelationshipRepository,
) {
    suspend operator fun invoke(suggestionKey: String) {
        relationshipRepo.dismissSuggestion(suggestionKey)
    }
}
