package com.envobyte.autotext.fakes

import com.envobyte.autotext.domain.gateway.SystemCapabilities
import com.envobyte.autotext.domain.model.Platform
import com.envobyte.autotext.domain.model.ScheduledMessage
import com.envobyte.autotext.domain.model.SendLog
import com.envobyte.autotext.domain.repository.MessageRepository
import com.envobyte.autotext.domain.repository.SendLogRepository
import com.envobyte.autotext.domain.scheduler.MessageScheduler
import com.envobyte.autotext.domain.time.TimeProvider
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
) : SystemCapabilities {
    override fun isAccessibilityServiceEnabled(): Boolean = accessibilityEnabled
    override fun canScheduleExactAlarms(): Boolean = exactAlarmsEnabled
    override fun canUseFullScreenIntent(): Boolean = fullScreenIntentEnabled
    override fun areNotificationsEnabled(): Boolean = notificationsEnabled
    override fun isIgnoringBatteryOptimizations(): Boolean = batteryUnrestricted
    override fun installedPlatforms(): Set<Platform> = installed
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
