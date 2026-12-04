package com.envobyte.autotext.domain.repository

import com.envobyte.autotext.domain.model.DeviceContactCandidate
import com.envobyte.autotext.domain.model.GroupWithMembers
import com.envobyte.autotext.domain.model.PeopleGroup
import com.envobyte.autotext.domain.model.Person
import com.envobyte.autotext.domain.model.PersonWithGroups
import kotlinx.coroutines.flow.Flow

interface PeopleGroupRepository {
    fun observeGroupsWithMembers(): Flow<List<GroupWithMembers>>
    fun observeGroup(groupId: Long): Flow<GroupWithMembers?>
    fun observePeopleWithGroups(): Flow<List<PersonWithGroups>>
    suspend fun getAllPeople(): List<Person>
    suspend fun getGroup(groupId: Long): PeopleGroup?
    suspend fun getPerson(personId: Long): Person?
    suspend fun upsertGroup(group: PeopleGroup): Long
    suspend fun deleteGroup(groupId: Long)
    suspend fun upsertPerson(person: Person): Long
    suspend fun deletePerson(personId: Long)
    suspend fun addMembersToGroup(groupId: Long, personIds: Collection<Long>)
    suspend fun removeMemberFromGroup(groupId: Long, personId: Long)
}

interface DeviceContactsRepository {
    suspend fun fetchDeviceContacts(): List<DeviceContactCandidate>
}
