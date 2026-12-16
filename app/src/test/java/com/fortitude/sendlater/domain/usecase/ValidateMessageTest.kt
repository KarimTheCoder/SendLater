package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.MessageDraft
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.ValidationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ValidateMessageTest {

    private val zone = ZoneId.of("Asia/Dhaka")
    private val now = LocalDateTime.parse("2026-12-02T20:00").atZone(zone).toInstant()
    private val validate = ValidateMessage()

    private fun draft(
        platform: Platform = Platform.WHATSAPP,
        recipients: List<Recipient> = listOf(Recipient("+8801712345678")),
        text: String = "Hello",
        at: String = "2026-12-02T21:00",
    ) = MessageDraft(
        platform = platform,
        recipients = recipients,
        text = text,
        scheduledAt = LocalDateTime.parse(at),
        zoneId = zone,
        recurrence = Recurrence.None,
        askBeforeSend = false,
    )

    @Test
    fun `valid draft has no errors`() {
        assertEquals(emptySet<ValidationError>(), validate(draft(), now))
    }

    @Test
    fun `collects all errors`() {
        val errors = validate(draft(recipients = emptyList(), text = "  ", at = "2026-12-02T19:00"), now)
        assertEquals(
            setOf(ValidationError.NO_RECIPIENTS, ValidationError.EMPTY_TEXT, ValidationError.TIME_IN_PAST),
            errors,
        )
    }

    @Test
    fun `time equal to now is in the past`() {
        assertTrue(ValidationError.TIME_IN_PAST in validate(draft(at = "2026-12-02T20:00"), now))
    }

    @Test
    fun `whatsapp rejects usernames`() {
        assertFalse(validate.isValidRecipient(Platform.WHATSAPP, Recipient("@john_doe")))
    }

    @Test
    fun `telegram accepts usernames and phones`() {
        assertTrue(validate.isValidRecipient(Platform.TELEGRAM, Recipient("@john_doe")))
        assertTrue(validate.isValidRecipient(Platform.TELEGRAM, Recipient("+1 (555) 123-4567")))
    }

    @Test
    fun `messenger rejects phone-looking junk but accepts ids`() {
        assertTrue(validate.isValidRecipient(Platform.MESSENGER, Recipient("100012345678901")))
        assertFalse(validate.isValidRecipient(Platform.MESSENGER, Recipient("+1 555")))
    }

    @Test
    fun `short numbers are invalid`() {
        assertTrue(ValidationError.INVALID_RECIPIENT in validate(draft(recipients = listOf(Recipient("12345"))), now))
    }

    @Test
    fun `overlong text is rejected`() {
        val long = "a".repeat(ValidateMessage.MAX_TEXT_LENGTH + 1)
        assertTrue(ValidationError.TEXT_TOO_LONG in validate(draft(text = long), now))
    }
}
