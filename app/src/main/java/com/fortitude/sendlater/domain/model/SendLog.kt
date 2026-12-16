package com.fortitude.sendlater.domain.model

import java.time.Instant

enum class SendOutcome {
    SENT,
    FAILED,
    NEEDS_USER_ACTION,
    MISSED,
    REJECTED,
}

/** Why an automatic send did not complete. Mapped to user-facing text in the UI. */
enum class FailureReason {
    APP_NOT_INSTALLED,
    ACCESSIBILITY_DISABLED,
    SCREEN_LOCKED,
    SEND_BUTTON_NOT_FOUND,
    TIMEOUT,
    INVALID_RECIPIENT,
    DEVICE_OFF,
    UNKNOWN,
}

data class SendLog(
    val id: Long = 0,
    val messageId: Long,
    val platform: Platform,
    val recipient: Recipient,
    val text: String,
    val attemptedAt: Instant,
    val outcome: SendOutcome,
    val reason: FailureReason? = null,
)
