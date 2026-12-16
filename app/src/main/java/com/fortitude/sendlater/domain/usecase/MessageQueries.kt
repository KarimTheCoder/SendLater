package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.repository.MessageRepository
import com.fortitude.sendlater.domain.repository.SendLogRepository
import com.fortitude.sendlater.domain.scheduler.MessageScheduler
import com.fortitude.sendlater.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ObserveScheduledMessages(private val repository: MessageRepository) {
    operator fun invoke(): Flow<List<ScheduledMessage>> = repository.observeAll()
}

class ObserveUpcomingScheduledMessages(private val repository: MessageRepository) {
    operator fun invoke(): Flow<List<ScheduledMessage>> =
        repository.observeAll().map { list -> list.filter(ScheduledMessage::isUpcomingInQueue) }
}

class ObserveScheduledMessage(private val repository: MessageRepository) {
    operator fun invoke(id: Long): Flow<ScheduledMessage?> = repository.observe(id)
}

class GetScheduledMessage(private val repository: MessageRepository) {
    suspend operator fun invoke(id: Long): ScheduledMessage? = repository.get(id)
}

class ObserveSendHistory(private val logs: SendLogRepository) {
    operator fun invoke(): Flow<List<SendLog>> = logs.observeAll()
    fun forMessage(messageId: Long): Flow<List<SendLog>> = logs.observeForMessage(messageId)
}

class DeleteScheduledMessage(
    private val repository: MessageRepository,
    private val scheduler: MessageScheduler,
) {
    suspend operator fun invoke(id: Long) {
        scheduler.cancel(id)
        repository.delete(id)
    }
}

/**
 * Pauses or resumes a message. Resuming picks the original time if it is still in the future,
 * otherwise the next recurrence. Returns false when a one-time message can no longer be resumed.
 */
class SetMessagePaused(
    private val repository: MessageRepository,
    private val scheduler: MessageScheduler,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(id: Long, paused: Boolean): Boolean {
        val message = repository.get(id) ?: return false
        if (paused) {
            scheduler.cancel(id)
            repository.upsert(message.copy(status = MessageStatus.PAUSED, nextFireAt = null))
            return true
        }
        val now = time.now()
        val next = message.anchorInstant.takeIf { it.isAfter(now) }
            ?: message.recurrence.nextAfter(message.anchor, message.zoneId, now)
            ?: return false
        repository.upsert(message.copy(status = MessageStatus.SCHEDULED, nextFireAt = next))
        scheduler.schedule(id, next)
        return true
    }
}
