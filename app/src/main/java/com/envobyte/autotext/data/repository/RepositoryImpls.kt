package com.envobyte.autotext.data.repository

import com.envobyte.autotext.data.local.HiddenDateDao
import com.envobyte.autotext.data.local.MessageDao
import com.envobyte.autotext.data.local.SendLogDao
import com.envobyte.autotext.data.local.toDomain
import com.envobyte.autotext.data.local.toEntity
import com.envobyte.autotext.domain.model.HiddenDateRule
import com.envobyte.autotext.domain.model.ScheduledMessage
import com.envobyte.autotext.domain.model.SendLog
import com.envobyte.autotext.domain.repository.HiddenDatesRepository
import com.envobyte.autotext.domain.repository.MessageRepository
import com.envobyte.autotext.domain.repository.SendLogRepository
import kotlinx.coroutines.flow.Flow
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
