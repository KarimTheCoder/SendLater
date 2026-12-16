package com.fortitude.sendlater.domain.model

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

enum class MessageStatus {
    /** Waiting for its next fire time. */
    SCHEDULED,

    /** Alarm fired; send in progress (one-time messages only). */
    SENDING,

    /** One-time message delivered. */
    SENT,

    /** Could not be sent automatically. */
    FAILED,

    /** Waiting for the user to tap "send" from a notification. */
    NEEDS_ACTION,

    /** Dismissed by the user when the scheduled alarm rang (one-time messages). */
    REJECTED,

    /** Paused by the user; no alarm is set. */
    PAUSED,
}

data class ScheduledMessage(
    val id: Long = 0,
    val platform: Platform,
    val recipients: List<Recipient>,
    val text: String,
    /** First scheduled wall-clock time; recurrences keep its time of day. */
    val anchor: LocalDateTime,
    val zoneId: ZoneId,
    val recurrence: Recurrence,
    val nextFireAt: Instant?,
    val status: MessageStatus,
    /** When true, post a "tap to send" notification instead of sending automatically. */
    val askBeforeSend: Boolean,
    val createdAt: Instant,
    val lastSentAt: Instant? = null,
    val sourceEventKey: String? = null,
) {
    val isRecurring: Boolean get() = recurrence !is Recurrence.None
    val anchorInstant: Instant get() = anchor.atZone(zoneId).toInstant()
    val isUpcomingInQueue: Boolean
        get() = when (status) {
            MessageStatus.SCHEDULED -> nextFireAt != null
            MessageStatus.SENDING, MessageStatus.PAUSED -> true
            MessageStatus.SENT,
            MessageStatus.FAILED,
            MessageStatus.NEEDS_ACTION,
            MessageStatus.REJECTED,
            -> false
        }
}
