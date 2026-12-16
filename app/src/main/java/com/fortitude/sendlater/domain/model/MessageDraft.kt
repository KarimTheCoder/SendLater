package com.fortitude.sendlater.domain.model

import java.time.LocalDateTime
import java.time.ZoneId

/** User input for creating or editing a scheduled message. */
data class MessageDraft(
    val id: Long? = null,
    val platform: Platform,
    val recipients: List<Recipient>,
    val text: String,
    val scheduledAt: LocalDateTime,
    val zoneId: ZoneId,
    val recurrence: Recurrence,
    val askBeforeSend: Boolean,
    val sourceEventKey: String? = null,
)

enum class ValidationError {
    NO_RECIPIENTS,
    INVALID_RECIPIENT,
    EMPTY_TEXT,
    TEXT_TOO_LONG,
    TIME_IN_PAST,
}
