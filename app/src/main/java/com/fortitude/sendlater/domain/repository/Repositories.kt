package com.fortitude.sendlater.domain.repository

import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import kotlinx.coroutines.flow.Flow

interface MessageRepository {
    fun observeAll(): Flow<List<ScheduledMessage>>
    fun observe(id: Long): Flow<ScheduledMessage?>
    suspend fun get(id: Long): ScheduledMessage?
    suspend fun getAll(): List<ScheduledMessage>

    /** Inserts when [ScheduledMessage.id] is 0, otherwise updates. Returns the row id. */
    suspend fun upsert(message: ScheduledMessage): Long
    suspend fun delete(id: Long)
}

interface SendLogRepository {
    fun observeAll(): Flow<List<SendLog>>
    fun observeForMessage(messageId: Long): Flow<List<SendLog>>
    suspend fun add(log: SendLog)
}
