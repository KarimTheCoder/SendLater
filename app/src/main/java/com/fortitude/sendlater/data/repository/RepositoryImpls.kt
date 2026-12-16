package com.fortitude.sendlater.data.repository

import com.fortitude.sendlater.data.local.DismissedGroupSuggestionEntity
import com.fortitude.sendlater.data.local.GroupMembershipEntity
import com.fortitude.sendlater.data.local.HiddenDateDao
import com.fortitude.sendlater.data.local.MessageDao
import com.fortitude.sendlater.data.local.PeopleGroupDao
import com.fortitude.sendlater.data.local.RelationshipDao
import com.fortitude.sendlater.data.local.RelationshipOverrideEntity
import com.fortitude.sendlater.data.local.SendLogDao
import com.fortitude.sendlater.data.local.toDomain
import com.fortitude.sendlater.data.local.toEntity
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.HiddenDateRule
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.PersonWithGroups
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.model.RelationshipOverride
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.repository.HiddenDatesRepository
import com.fortitude.sendlater.domain.repository.MessageRepository
import com.fortitude.sendlater.domain.repository.PeopleGroupRepository
import com.fortitude.sendlater.domain.repository.RelationshipRepository
import com.fortitude.sendlater.domain.repository.SendLogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class MessageRepositoryImpl @Inject constructor(
    private val dao: MessageDao,
) : MessageRepository {
    override fun observeAll(): Flow<List<ScheduledMessage>> = dao.observeAll().map { list -> list.map { it.toDomain() } }
    override fun observe(id: Long): Flow<ScheduledMessage?> = dao.observe(id).map { it?.toDomain() }
    override suspend fun get(id: Long): ScheduledMessage? = dao.get(id)?.toDomain()
    override suspend fun getAll(): List<ScheduledMessage> = dao.getAll().map { it.toDomain() }

    override suspend fun upsert(message: ScheduledMessage): Long {
        val rowId = dao.upsert(message.toEntity())
        // @Upsert returns -1 when it performed an update.
        return if (message.id != 0L) message.id else rowId
    }

    override suspend fun delete(id: Long) = dao.delete(id)
}

class SendLogRepositoryImpl @Inject constructor(
    private val dao: SendLogDao,
) : SendLogRepository {
    override fun observeAll(): Flow<List<SendLog>> = dao.observeAll().map { list -> list.map { it.toDomain() } }
    override fun observeForMessage(messageId: Long): Flow<List<SendLog>> =
        dao.observeForMessage(messageId).map { list -> list.map { it.toDomain() } }

    override suspend fun add(log: SendLog) = dao.insert(log.toEntity())
}

class HiddenDatesRepositoryImpl @Inject constructor(
    private val dao: HiddenDateDao,
) : HiddenDatesRepository {
    override fun observeAll(): Flow<List<HiddenDateRule>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getAll(): List<HiddenDateRule> = dao.getAll().map { it.toDomain() }

    override suspend fun hide(rule: HiddenDateRule) = dao.upsert(rule.toEntity())

    override suspend fun unhide(eventKey: String) = dao.delete(eventKey)
}

class PeopleGroupRepositoryImpl @Inject constructor(
    private val dao: PeopleGroupDao,
) : PeopleGroupRepository {

    override fun observeGroupsWithMembers(): Flow<List<GroupWithMembers>> = combine(
        dao.observeAllGroups(),
        dao.observeAllPeople(),
        dao.observeAllMemberships(),
    ) { groups, people, memberships ->
        val peopleById = people.associate { it.id to it.toDomain() }
        val membersByGroup = memberships.groupBy(GroupMembershipEntity::groupId) { it.personId }
        groups.map { groupEntity ->
            val members = membersByGroup[groupEntity.id].orEmpty()
                .mapNotNull { peopleById[it] }
                .sortedBy { it.displayName.lowercase() }
            GroupWithMembers(group = groupEntity.toDomain(), members = members)
        }
    }

    override fun observeGroup(groupId: Long): Flow<GroupWithMembers?> = combine(
        dao.observeGroup(groupId),
        dao.observeAllPeople(),
        dao.observeAllMemberships(),
    ) { groupEntity, people, memberships ->
        groupEntity ?: return@combine null
        val peopleById = people.associate { it.id to it.toDomain() }
        val members = memberships
            .filter { it.groupId == groupId }
            .mapNotNull { peopleById[it.personId] }
            .sortedBy { it.displayName.lowercase() }
        GroupWithMembers(group = groupEntity.toDomain(), members = members)
    }

    override fun observePeopleWithGroups(): Flow<List<PersonWithGroups>> = combine(
        dao.observeAllPeople(),
        dao.observeAllGroups(),
        dao.observeAllMemberships(),
    ) { people, groups, memberships ->
        val groupsById = groups.associate { it.id to it.toDomain() }
        val groupIdsByPerson = memberships.groupBy(GroupMembershipEntity::personId) { it.groupId }
        people.map { personEntity ->
            val personGroups = groupIdsByPerson[personEntity.id].orEmpty()
                .mapNotNull { groupsById[it] }
                .sortedBy { it.name.lowercase() }
            PersonWithGroups(person = personEntity.toDomain(), groups = personGroups)
        }
    }

    override suspend fun getAllPeople(): List<Person> = dao.getAllPeople().map { it.toDomain() }

    override suspend fun getGroup(groupId: Long): PeopleGroup? = dao.getGroup(groupId)?.toDomain()

    override suspend fun getPerson(personId: Long): Person? = dao.getPerson(personId)?.toDomain()

    override suspend fun upsertGroup(group: PeopleGroup): Long {
        val rowId = dao.upsertGroup(group.toEntity())
        return if (group.id != 0L) group.id else rowId
    }

    override suspend fun deleteGroup(groupId: Long) = dao.deleteGroup(groupId)

    override suspend fun upsertPerson(person: Person): Long {
        val rowId = dao.upsertPerson(person.toEntity())
        return if (person.id != 0L) person.id else rowId
    }

    override suspend fun deletePerson(personId: Long) = dao.deletePerson(personId)

    override suspend fun addMembersToGroup(groupId: Long, personIds: Collection<Long>) {
        if (personIds.isEmpty()) return
        dao.insertMemberships(personIds.distinct().map { personId -> GroupMembershipEntity(groupId, personId) })
    }

    override suspend fun removeMemberFromGroup(groupId: Long, personId: Long) =
        dao.deleteMembership(groupId, personId)
}

class RelationshipRepositoryImpl @Inject constructor(
    private val dao: RelationshipDao,
) : RelationshipRepository {

    override fun observeOverrides(): Flow<List<RelationshipOverride>> =
        dao.observeOverrides().map { list -> list.map { it.toDomain() } }

    override suspend fun getOverrides(): List<RelationshipOverride> =
        dao.getOverrides().map { it.toDomain() }

    override suspend fun setOverride(personKey: String, relationship: Relationship?) =
        dao.upsertOverride(RelationshipOverrideEntity(personKey = personKey, relationship = relationship?.name))

    override suspend fun clearOverride(personKey: String) =
        dao.deleteOverride(personKey)

    override fun observeDismissedSuggestions(): Flow<Set<String>> =
        dao.observeDismissedSuggestions().map { it.toSet() }

    override suspend fun dismissSuggestion(suggestionKey: String) =
        dao.upsertDismissed(DismissedGroupSuggestionEntity(suggestionKey = suggestionKey))

    override suspend fun clearDismissedSuggestion(suggestionKey: String) =
        dao.deleteDismissed(suggestionKey)
}
