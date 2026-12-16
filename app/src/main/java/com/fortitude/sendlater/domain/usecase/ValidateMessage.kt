package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.MessageDraft
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.ValidationError
import java.time.Instant

class ValidateMessage {

    operator fun invoke(draft: MessageDraft, now: Instant): Set<ValidationError> = buildSet {
        if (draft.recipients.isEmpty()) add(ValidationError.NO_RECIPIENTS)
        if (draft.recipients.any { !isValidRecipient(draft.platform, it) }) add(ValidationError.INVALID_RECIPIENT)
        if (draft.text.isBlank()) add(ValidationError.EMPTY_TEXT)
        if (draft.text.length > MAX_TEXT_LENGTH) add(ValidationError.TEXT_TOO_LONG)
        val fireAt = draft.scheduledAt.atZone(draft.zoneId).toInstant()
        if (!fireAt.isAfter(now)) add(ValidationError.TIME_IN_PAST)
    }

    fun isValidRecipient(platform: Platform, recipient: Recipient): Boolean {
        val address = recipient.address.trim()
        if (address.isEmpty()) return false
        return when {
            platform.acceptsPhoneNumbers && recipient.isPhoneNumber -> true
            platform.acceptsUsernames -> isValidUsername(address)
            else -> false
        }
    }

    fun isValidUsername(raw: String): Boolean {
        val normalized = raw.trim().removePrefix("@")
        return USERNAME.matches(normalized)
    }

    fun isValidForAnyPlatform(recipient: Recipient): Boolean =
        Platform.entries.any { isValidRecipient(it, recipient) }

    companion object {
        /** Conservative cap; WhatsApp allows ~65k chars but very long texts are unreliable to paste. */
        const val MAX_TEXT_LENGTH = 4_000
        private val USERNAME = Regex("^[A-Za-z0-9._]{3,64}$")
    }
}
