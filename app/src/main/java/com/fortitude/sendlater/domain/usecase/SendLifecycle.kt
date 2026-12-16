package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.FailureReason
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.model.SendOutcome
import com.fortitude.sendlater.domain.repository.MessageRepository
import com.fortitude.sendlater.domain.repository.SendLogRepository
import com.fortitude.sendlater.domain.scheduler.MessageScheduler
import com.fortitude.sendlater.domain.time.TimeProvider
import java.time.Instant

/**
 * Called when a message's alarm fires. Arms the next occurrence for recurring messages and
 * returns the message to dispatch, or null if nothing should be sent (deleted / paused).
 */
class HandleAlarmFired(
    private val repository: MessageRepository,
    private val scheduler: MessageScheduler,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(id: Long): ScheduledMessage? {
        val message = repository.get(id) ?: return null
        if (message.status == MessageStatus.PAUSED) return null

        val next = message.recurrence.nextAfter(message.anchor, message.zoneId, time.now())
        val updated = message.copy(
            nextFireAt = next,
            status = if (next != null) MessageStatus.SCHEDULED else MessageStatus.SENDING,
        )
        repository.upsert(updated)
        if (next != null) scheduler.schedule(id, next)
        return updated
    }
}

/**
 * Logs one recipient's send attempt and updates a one-time message's status.
 * The worst outcome across recipients wins: FAILED > NEEDS_ACTION > SENT.
 */
class RecordSendResult(
    private val repository: MessageRepository,
    private val logs: SendLogRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(
        messageId: Long,
        recipient: Recipient,
        outcome: SendOutcome,
        reason: FailureReason? = null,
    ) {
        val message = repository.get(messageId) ?: return
        val now = time.now()
        logs.add(
            SendLog(
                messageId = messageId,
                platform = message.platform,
                recipient = recipient,
                text = message.text,
                attemptedAt = now,
                outcome = outcome,
                reason = reason,
            ),
        )

        val lastSentAt = if (outcome == SendOutcome.SENT) now else message.lastSentAt
        // Recurring, still-scheduled ("send now" copies) and paused messages keep their status.
        val status = if (message.isRecurring || message.status in UNCHANGED_STATUSES) {
            message.status
        } else {
            worse(message.status, outcome.toStatus())
        }
        repository.upsert(message.copy(status = status, lastSentAt = lastSentAt))
    }

    private companion object {
        val UNCHANGED_STATUSES = setOf(MessageStatus.SCHEDULED, MessageStatus.PAUSED)
    }

    private fun SendOutcome.toStatus(): MessageStatus = when (this) {
        SendOutcome.SENT -> MessageStatus.SENT
        SendOutcome.NEEDS_USER_ACTION -> MessageStatus.NEEDS_ACTION
        SendOutcome.FAILED, SendOutcome.MISSED -> MessageStatus.FAILED
        SendOutcome.REJECTED -> MessageStatus.REJECTED
    }

    private fun worse(current: MessageStatus, incoming: MessageStatus): MessageStatus {
        fun rank(s: MessageStatus) = when (s) {
            MessageStatus.FAILED -> 4
            MessageStatus.NEEDS_ACTION -> 3
            MessageStatus.REJECTED -> 2
            MessageStatus.SENT -> 1
            else -> 0
        }
        return if (rank(current) > rank(incoming)) current else incoming
    }
}

/** Postpones a ringing scheduled message by [minutes], keeping recurring [anchor] intact. */
class SnoozeScheduledMessage(
    private val repository: MessageRepository,
    private val scheduler: MessageScheduler,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(id: Long, minutes: Long = DEFAULT_SNOOZE_MINUTES): Instant? {
        val message = repository.get(id) ?: return null
        val snoozeUntil = time.now().plusSeconds(minutes * SECONDS_PER_MINUTE)
        repository.upsert(
            message.copy(
                status = MessageStatus.SCHEDULED,
                nextFireAt = snoozeUntil,
            ),
        )
        scheduler.schedule(id, snoozeUntil)
        return snoozeUntil
    }

    companion object {
        const val DEFAULT_SNOOZE_MINUTES = 5L
        private const val SECONDS_PER_MINUTE = 60L
    }
}

/**
 * Records user rejection for a ringing scheduled message. One-time messages become [MessageStatus.REJECTED];
 * recurring messages keep their next scheduled occurrence.
 */
class RejectScheduledMessage(
    private val repository: MessageRepository,
    private val logs: SendLogRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(id: Long) {
        val message = repository.get(id) ?: return
        val now = time.now()
        message.recipients.forEach { recipient ->
            logs.add(
                SendLog(
                    messageId = id,
                    platform = message.platform,
                    recipient = recipient,
                    text = message.text,
                    attemptedAt = now,
                    outcome = SendOutcome.REJECTED,
                ),
            )
        }
        if (!message.isRecurring) {
            repository.upsert(
                message.copy(
                    status = MessageStatus.REJECTED,
                    nextFireAt = null,
                ),
            )
        }
    }
}

/**
 * Re-arms all alarms after boot, app update, time / timezone change or exact-alarm permission
 * change. One-time messages whose time passed while the device was off are marked as missed.
 */
class RescheduleAll(
    private val repository: MessageRepository,
    private val scheduler: MessageScheduler,
    private val recordSendResult: RecordSendResult,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(): Int {
        val now = time.now()
        var armed = 0
        repository.getAll()
            .filter { it.status == MessageStatus.SCHEDULED }
            .forEach { message ->
                val fireAt = message.nextFireAt
                when {
                    fireAt != null && fireAt.isAfter(now) -> {
                        scheduler.schedule(message.id, fireAt)
                        armed++
                    }
                    message.isRecurring -> {
                        val next = message.recurrence.nextAfter(message.anchor, message.zoneId, now)
                        if (next != null) {
                            repository.upsert(message.copy(nextFireAt = next))
                            scheduler.schedule(message.id, next)
                            armed++
                        }
                    }
                    else -> {
                        repository.upsert(message.copy(status = MessageStatus.SENDING, nextFireAt = null))
                        message.recipients.forEach {
                            recordSendResult(message.id, it, SendOutcome.MISSED, FailureReason.DEVICE_OFF)
                        }
                    }
                }
            }
        return armed
    }
}
