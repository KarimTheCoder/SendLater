package com.fortitude.sendlater.domain.repository

import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.PersonWithGroups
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
