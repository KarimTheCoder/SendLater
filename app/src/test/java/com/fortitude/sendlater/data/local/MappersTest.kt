package com.fortitude.sendlater.data.local

import com.fortitude.sendlater.domain.model.FailureReason
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.model.SendOutcome
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class MappersTest {

    @Test
    fun `scheduled message round-trips with special characters and weekly days`() {
        val original = ScheduledMessage(
            id = 42L,
            platform = Platform.TELEGRAM,
            recipients = listOf(
                Recipient("+8801712345678", "Alice \"Dev\" \\ Team"),
                Recipient("@bob_user", null),
                Recipient("10001234", "Line1\nLine2"),
            ),
            text = "Hello team!\nSee you at 10:00.",
            anchor = LocalDateTime.parse("2026-12-03T10:00"),
            zoneId = ZoneId.of("Asia/Dhaka"),
            recurrence = Recurrence.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY, DayOfWeek.SUNDAY)),
            nextFireAt = Instant.parse("2026-12-03T04:00:00Z"),
            status = MessageStatus.SCHEDULED,
            askBeforeSend = true,
            createdAt = Instant.parse("2026-12-02T14:00:00Z"),
            lastSentAt = Instant.parse("2026-12-02T15:00:00Z"),
        )

        val roundTripped = original.toEntity().toDomain()
        assertEquals(original, roundTripped)
    }

    @Test
    fun `recurrence types encode and decode cleanly`() {
        val cases = listOf(
            Recurrence.None,
            Recurrence.Daily,
            Recurrence.Monthly,
            Recurrence.Yearly,
            Recurrence.Weekly(setOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY)),
        )
        cases.forEach { rule ->
            val (type, days) = encodeRecurrence(rule)
            assertEquals(rule, decodeRecurrence(type, days))
        }
    }

    @Test
    fun `send log round-trips`() {
        val log = SendLog(
            id = 7L,
            messageId = 42L,
            platform = Platform.MESSENGER,
            recipient = Recipient("john.doe", "John"),
            text = "Ping",
            attemptedAt = Instant.parse("2026-12-02T16:30:00Z"),
            outcome = SendOutcome.FAILED,
            reason = FailureReason.SEND_BUTTON_NOT_FOUND,
        )
        assertEquals(log, log.toEntity().toDomain())
    }
}
