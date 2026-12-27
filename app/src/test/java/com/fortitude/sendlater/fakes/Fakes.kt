package com.fortitude.sendlater.fakes

import com.fortitude.sendlater.domain.gateway.CalendarPreferences
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.model.CalendarViewMode
import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.HiddenDateRule
import com.fortitude.sendlater.domain.model.ImportantDate
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.PersonWithGroups
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.model.RelationshipOverride
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.repository.DeviceContactsRepository
import com.fortitude.sendlater.domain.repository.HiddenDatesRepository
import com.fortitude.sendlater.domain.repository.ImportantDatesRepository
import com.fortitude.sendlater.domain.repository.MessageRepository
import com.fortitude.sendlater.domain.repository.PeopleGroupRepository
import com.fortitude.sendlater.domain.repository.RelationshipRepository
import com.fortitude.sendlater.domain.repository.SendLogRepository
import com.fortitude.sendlater.domain.scheduler.CalendarReminderScheduler
import com.fortitude.sendlater.domain.scheduler.MessageScheduler
import kotlinx.coroutines.flow.combine
import com.fortitude.sendlater.domain.time.TimeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.time.Instant
import java.time.ZoneId

class FakeMessageRepository : MessageRepository {
    private val state = MutableStateFlow<Map<Long, ScheduledMessage>>(emptyMap())
    private var nextId = 1L

    override fun observeAll(): Flow<List<ScheduledMessage>> = state.map { it.values.sortedBy(ScheduledMessage::id) }
    override fun observe(id: Long): Flow<ScheduledMessage?> = state.map { it[id] }
    override suspend fun get(id: Long): ScheduledMessage? = state.value[id]
    override suspend fun getAll(): List<ScheduledMessage> = state.value.values.toList()

    override suspend fun upsert(message: ScheduledMessage): Long {
        val id = if (message.id == 0L) nextId++ else message.id
        state.value = state.value + (id to message.copy(id = id))
        return id
    }

    override suspend fun delete(id: Long) {
        state.value = state.value - id
    }
}

class FakeSendLogRepository : SendLogRepository {
    val logs = MutableStateFlow<List<SendLog>>(emptyList())
    override fun observeAll(): Flow<List<SendLog>> = logs
    override fun observeForMessage(messageId: Long): Flow<List<SendLog>> = logs.map { l -> l.filter { it.messageId == messageId } }
    override suspend fun add(log: SendLog) {
        logs.value = logs.value + log.copy(id = logs.value.size + 1L)
    }
}

class FakeScheduler : MessageScheduler {
    val alarms = mutableMapOf<Long, Instant>()
    override fun schedule(messageId: Long, at: Instant) {
        alarms[messageId] = at
    }
    override fun cancel(messageId: Long) {
        alarms.remove(messageId)
    }
}

class FakeTime(var instant: Instant, private val zone: ZoneId = ZoneId.of("Asia/Dhaka")) : TimeProvider {
    override fun now(): Instant = instant
    override fun zone(): ZoneId = zone
}

class FakeSystemCapabilities(
    var accessibilityEnabled: Boolean = true,
    var exactAlarmsEnabled: Boolean = true,
    var fullScreenIntentEnabled: Boolean = true,
    var notificationsEnabled: Boolean = true,
    var batteryUnrestricted: Boolean = true,
    var installed: Set<Platform> = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
    var contactsPermission: Boolean = true,
    var calendarPermission: Boolean = true,
) : SystemCapabilities {
    override fun isAccessibilityServiceEnabled(): Boolean = accessibilityEnabled
    override fun canScheduleExactAlarms(): Boolean = exactAlarmsEnabled
    override fun canUseFullScreenIntent(): Boolean = fullScreenIntentEnabled
    override fun areNotificationsEnabled(): Boolean = notificationsEnabled
    override fun isIgnoringBatteryOptimizations(): Boolean = batteryUnrestricted
    override fun installedPlatforms(): Set<Platform> = installed
    override fun hasContactsPermission(): Boolean = contactsPermission
    override fun hasCalendarPermission(): Boolean = calendarPermission
}

class FakeImportantDatesRepository(
    var dates: List<ImportantDate> = emptyList(),
) : ImportantDatesRepository {
    override suspend fun fetchDeviceImportantDates(): List<ImportantDate> = dates
}

class FakeHiddenDatesRepository : HiddenDatesRepository {
    private val state = MutableStateFlow<Map<String, HiddenDateRule>>(emptyMap())

    override fun observeAll(): Flow<List<HiddenDateRule>> = state.map { it.values.toList() }
    override suspend fun getAll(): List<HiddenDateRule> = state.value.values.toList()

    override suspend fun hide(rule: HiddenDateRule) {
        state.value = state.value + (rule.eventKey to rule)
    }

    override suspend fun unhide(eventKey: String) {
        state.value = state.value - eventKey
    }
}

class FakeCalendarPreferences(
    remindersEnabled: Boolean = true,
    holidayRemindersEnabled: Boolean = true,
    initialViewMode: CalendarViewMode = CalendarViewMode.HORIZONTAL_DAY,
) : CalendarPreferences {
    private val enabledFlow = MutableStateFlow(remindersEnabled)
    private val holidayEnabledFlow = MutableStateFlow(holidayRemindersEnabled)
    private val viewModeFlow = MutableStateFlow(initialViewMode)
    private val markers = linkedSetOf<String>()

    override fun observeRemindersEnabled(): Flow<Boolean> = enabledFlow
    override suspend fun isRemindersEnabled(): Boolean = enabledFlow.value
    override suspend fun setRemindersEnabled(enabled: Boolean) {
        enabledFlow.value = enabled
    }

    override fun observeHolidayRemindersEnabled(): Flow<Boolean> = holidayEnabledFlow
    override suspend fun isHolidayRemindersEnabled(): Boolean = holidayEnabledFlow.value
    override suspend fun setHolidayRemindersEnabled(enabled: Boolean) {
        holidayEnabledFlow.value = enabled
    }

    override fun observeCalendarViewMode(): Flow<CalendarViewMode> = viewModeFlow
    override suspend fun setCalendarViewMode(mode: CalendarViewMode) {
        viewModeFlow.value = mode
    }

    override suspend fun getNotifiedMarkers(): Set<String> = markers.toSet()
    override suspend fun addNotifiedMarkers(markers: Set<String>) {
        this.markers.addAll(markers)
    }
}

class FakeCalendarReminderScheduler : CalendarReminderScheduler {
    var scheduledAt: Instant? = null
    var cancelledCount: Int = 0

    override fun scheduleDailyCheck(at: Instant) {
        scheduledAt = at
    }

    override fun cancelDailyCheck() {
        scheduledAt = null
        cancelledCount++
    }
}

class FakePeopleGroupRepository : PeopleGroupRepository {
    private val groups = MutableStateFlow<Map<Long, PeopleGroup>>(emptyMap())
    private val people = MutableStateFlow<Map<Long, Person>>(emptyMap())
    private val memberships = MutableStateFlow<Set<Pair<Long, Long>>>(emptySet())
    private var nextGroupId = 1L
    private var nextPersonId = 1L

    override fun observeGroupsWithMembers(): Flow<List<GroupWithMembers>> = combine(
        groups,
        people,
        memberships,
    ) { gMap, pMap, mSet ->
        gMap.values.sortedBy { it.name.lowercase() }.map { group ->
            val members = mSet.filter { it.first == group.id }
                .mapNotNull { pMap[it.second] }
                .sortedBy { it.displayName.lowercase() }
            GroupWithMembers(group = group, members = members)
        }
    }

    override fun observeGroup(groupId: Long): Flow<GroupWithMembers?> = combine(
        groups,
        people,
        memberships,
    ) { gMap, pMap, mSet ->
        val group = gMap[groupId] ?: return@combine null
        val members = mSet.filter { it.first == groupId }
            .mapNotNull { pMap[it.second] }
            .sortedBy { it.displayName.lowercase() }
        GroupWithMembers(group = group, members = members)
    }

    override fun observePeopleWithGroups(): Flow<List<PersonWithGroups>> = combine(
        people,
        groups,
        memberships,
    ) { pMap, gMap, mSet ->
        pMap.values.sortedBy { it.displayName.lowercase() }.map { person ->
            val personGroups = mSet.filter { it.second == person.id }
                .mapNotNull { gMap[it.first] }
                .sortedBy { it.name.lowercase() }
            PersonWithGroups(person = person, groups = personGroups)
        }
    }

    override suspend fun getAllPeople(): List<Person> = people.value.values.toList()
    override suspend fun getGroup(groupId: Long): PeopleGroup? = groups.value[groupId]
    override suspend fun getPerson(personId: Long): Person? = people.value[personId]

    override suspend fun upsertGroup(group: PeopleGroup): Long {
        val id = if (group.id == 0L) nextGroupId++ else group.id
        groups.value = groups.value + (id to group.copy(id = id))
        return id
    }

    override suspend fun deleteGroup(groupId: Long) {
        groups.value = groups.value - groupId
        memberships.value = memberships.value.filterNot { it.first == groupId }.toSet()
    }

    override suspend fun upsertPerson(person: Person): Long {
        val id = if (person.id == 0L) nextPersonId++ else person.id
        people.value = people.value + (id to person.copy(id = id))
        return id
    }

    override suspend fun deletePerson(personId: Long) {
        people.value = people.value - personId
        memberships.value = memberships.value.filterNot { it.second == personId }.toSet()
    }

    override suspend fun addMembersToGroup(groupId: Long, personIds: Collection<Long>) {
        memberships.value = memberships.value + personIds.map { groupId to it }
    }

    override suspend fun removeMemberFromGroup(groupId: Long, personId: Long) {
        memberships.value = memberships.value - (groupId to personId)
    }
}

class FakeDeviceContactsRepository(
    var contacts: List<DeviceContactCandidate> = emptyList(),
) : DeviceContactsRepository {
    override suspend fun fetchDeviceContacts(): List<DeviceContactCandidate> = contacts
}

class FakeRelationshipRepository : RelationshipRepository {
    private val overrides = MutableStateFlow<Map<String, RelationshipOverride>>(emptyMap())
    private val dismissed = MutableStateFlow<Set<String>>(emptySet())

    override fun observeOverrides(): Flow<List<RelationshipOverride>> =
        overrides.map { it.values.toList() }

    override suspend fun getOverrides(): List<RelationshipOverride> =
        overrides.value.values.toList()

    override suspend fun setOverride(personKey: String, relationship: Relationship?) {
        overrides.value = overrides.value + (personKey to RelationshipOverride(personKey, relationship))
    }

    override suspend fun clearOverride(personKey: String) {
        overrides.value = overrides.value - personKey
    }

    override fun observeDismissedSuggestions(): Flow<Set<String>> = dismissed

    override suspend fun dismissSuggestion(suggestionKey: String) {
        dismissed.value = dismissed.value + suggestionKey
    }

    override suspend fun clearDismissedSuggestion(suggestionKey: String) {
        dismissed.value = dismissed.value - suggestionKey
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    private val dispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
