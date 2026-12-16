package com.fortitude.sendlater.domain.usecase

import app.cash.turbine.test
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.model.SendOutcome
import com.fortitude.sendlater.fakes.FakeMessageRepository
import com.fortitude.sendlater.fakes.FakeSendLogRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class ObserveRecentRecipientsTest {

    private val messageRepo = FakeMessageRepository()
    private val sendLogRepo = FakeSendLogRepository()
    private val useCase = ObserveRecentRecipients(
        messageRepository = messageRepo,
        sendLogRepository = sendLogRepo,
        resolveComposeRecipients = ResolveComposeRecipients(),
    )

    @Test
    fun `combines logs and scheduled messages, orders newest-first, deduplicates formats, and preserves names`() = runTest {
        val zone = ZoneId.of("UTC")
        val t1 = Instant.parse("2026-12-01T10:00:00Z")
        val t2 = Instant.parse("2026-12-02T10:00:00Z")
        val t3 = Instant.parse("2026-12-03T10:00:00Z")
        val t4 = Instant.parse("2026-12-04T10:00:00Z")

        // Older scheduled message has displayName for Mom; newer log lacks displayName.
        messageRepo.upsert(
            ScheduledMessage(
                platform = Platform.WHATSAPP,
                recipients = listOf(
                    Recipient("+8801712345678", "Mom"),
                    Recipient("@alice_dev", "Alice"),
                ),
                text = "Hello",
                anchor = LocalDateTime.of(2026, 12, 10, 9, 0),
                zoneId = zone,
                recurrence = Recurrence.None,
                nextFireAt = null,
                status = MessageStatus.SCHEDULED,
                askBeforeSend = false,
                createdAt = t1,
                lastSentAt = t2,
            ),
        )

        sendLogRepo.add(
            SendLog(
                messageId = 1L,
                platform = Platform.TELEGRAM,
                recipient = Recipient("01712-345-678"),
                text = "Ping",
                attemptedAt = t4,
                outcome = SendOutcome.SENT,
            ),
        )

        sendLogRepo.add(
            SendLog(
                messageId = 1L,
                platform = Platform.TELEGRAM,
                recipient = Recipient("@ALICE_DEV"),
                text = "Hey",
                attemptedAt = t3,
                outcome = SendOutcome.SENT,
            ),
        )

        useCase().test {
            val recents = awaitItem()
            assertEquals(2, recents.size)
            assertEquals("01712-345-678", recents[0].recipient.address)
            assertEquals("Mom", recents[0].recipient.displayName)
            assertEquals(Platform.TELEGRAM, recents[0].lastPlatform)
            assertEquals(t4, recents[0].lastUsedAt)

            assertEquals("@ALICE_DEV", recents[1].recipient.address)
            assertEquals("Alice", recents[1].recipient.displayName)
            assertEquals(t3, recents[1].lastUsedAt)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `respects limit parameter`() = runTest {
        val t = Instant.parse("2026-12-01T10:00:00Z")
        for (i in 1..5) {
            sendLogRepo.add(
                SendLog(
                    messageId = i.toLong(),
                    platform = Platform.WHATSAPP,
                    recipient = Recipient("+1555000000$i", "User $i"),
                    text = "Hi",
                    attemptedAt = t.plusSeconds(i * 60L),
                    outcome = SendOutcome.SENT,
                ),
            )
        }

        useCase(limit = 3).test {
            val recents = awaitItem()
            assertEquals(3, recents.size)
            assertEquals(listOf("User 5", "User 4", "User 3"), recents.map { it.recipient.displayName })
            cancelAndIgnoreRemainingEvents()
        }
    }
}
