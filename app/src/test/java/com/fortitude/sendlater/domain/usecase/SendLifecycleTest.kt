package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.FailureReason
import com.fortitude.sendlater.domain.model.MessageDraft
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.SendOutcome
import com.fortitude.sendlater.fakes.FakeMessageRepository
import com.fortitude.sendlater.fakes.FakeScheduler
import com.fortitude.sendlater.fakes.FakeSendLogRepository
import com.fortitude.sendlater.fakes.FakeTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class SendLifecycleTest {

    private val zone = ZoneId.of("Asia/Dhaka")
    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant()

    private val repo = FakeMessageRepository()
    private val logs = FakeSendLogRepository()
    private val scheduler = FakeScheduler()
    private val time = FakeTime(at("2026-12-02T20:00"), zone)

    private val save = SaveScheduledMessage(repo, scheduler, time, ValidateMessage())
    private val handleAlarm = HandleAlarmFired(repo, scheduler, time)
    private val record = RecordSendResult(repo, logs, time)
    private val reschedule = RescheduleAll(repo, scheduler, record, time)
    private val pause = SetMessagePaused(repo, scheduler, time)
    private val delete = DeleteScheduledMessage(repo, scheduler)
    private val snooze = SnoozeScheduledMessage(repo, scheduler, time)
    private val reject = RejectScheduledMessage(repo, logs, time)

    private val alice = Recipient("+8801711111111", "Alice")
    private val bob = Recipient("+8801722222222", "Bob")

    private suspend fun create(
        recurrence: Recurrence = Recurrence.None,
        recipients: List<Recipient> = listOf(alice),
        whenText: String = "2026-12-02T21:00",
    ): Long {
        val result = save(
            MessageDraft(
                platform = Platform.WHATSAPP,
                recipients = recipients,
                text = "Hi",
                scheduledAt = LocalDateTime.parse(whenText),
                zoneId = zone,
                recurrence = recurrence,
                askBeforeSend = false,
            ),
        )
        return (result as SaveResult.Success).id
    }

    @Test
    fun `save arms alarm at scheduled time`() = runTest {
        val id = create()
        assertEquals(at("2026-12-02T21:00"), scheduler.alarms[id])
        assertEquals(MessageStatus.SCHEDULED, repo.get(id)!!.status)
    }

    @Test
    fun `invalid draft is not saved`() = runTest {
        val result = save(
            MessageDraft(null, Platform.WHATSAPP, emptyList(), "", LocalDateTime.parse("2026-12-02T21:00"), zone, Recurrence.None, false),
        )
        assertTrue(result is SaveResult.Invalid)
        assertTrue(repo.getAll().isEmpty())
        assertTrue(scheduler.alarms.isEmpty())
    }

    @Test
    fun `editing keeps id and createdAt`() = runTest {
        val id = create()
        val created = repo.get(id)!!.createdAt
        time.instant = at("2026-12-02T20:30")
        save(
            MessageDraft(id, Platform.TELEGRAM, listOf(alice), "Edited", LocalDateTime.parse("2026-12-02T22:00"), zone, Recurrence.None, false),
        )
        val edited = repo.get(id)!!
        assertEquals(created, edited.createdAt)
        assertEquals("Edited", edited.text)
        assertEquals(at("2026-12-02T22:00"), scheduler.alarms[id])
        assertEquals(1, repo.getAll().size)
    }

    @Test
    fun `one-time alarm moves to sending then sent`() = runTest {
        val id = create()
        time.instant = at("2026-12-02T21:00")
        val fired = handleAlarm(id)!!
        assertEquals(MessageStatus.SENDING, fired.status)
        assertNull(fired.nextFireAt)

        record(id, alice, SendOutcome.SENT)
        val after = repo.get(id)!!
        assertEquals(MessageStatus.SENT, after.status)
        assertEquals(time.instant, after.lastSentAt)
        assertEquals(1, logs.logs.value.size)
    }

    @Test
    fun `recurring alarm re-arms next occurrence and stays scheduled`() = runTest {
        val id = create(Recurrence.Daily)
        time.instant = at("2026-12-02T21:00")
        val fired = handleAlarm(id)!!
        assertEquals(MessageStatus.SCHEDULED, fired.status)
        assertEquals(at("2026-12-03T21:00"), scheduler.alarms[id])

        record(id, alice, SendOutcome.SENT)
        assertEquals(MessageStatus.SCHEDULED, repo.get(id)!!.status)
    }

    @Test
    fun `worst outcome wins across recipients`() = runTest {
        val id = create(recipients = listOf(alice, bob))
        time.instant = at("2026-12-02T21:00")
        handleAlarm(id)
        record(id, alice, SendOutcome.FAILED, FailureReason.TIMEOUT)
        record(id, bob, SendOutcome.SENT)
        assertEquals(MessageStatus.FAILED, repo.get(id)!!.status)
        assertEquals(2, logs.logs.value.size)
    }

    @Test
    fun `send now on a scheduled one-time message keeps it scheduled`() = runTest {
        val id = create()
        record(id, alice, SendOutcome.SENT)
        val after = repo.get(id)!!
        assertEquals(MessageStatus.SCHEDULED, after.status)
        assertEquals(time.instant, after.lastSentAt)
        assertEquals(at("2026-12-02T21:00"), scheduler.alarms[id])
    }

    @Test
    fun `paused message is not dispatched`() = runTest {
        val id = create()
        pause(id, paused = true)
        assertFalse(scheduler.alarms.containsKey(id))
        assertNull(handleAlarm(id))
    }

    @Test
    fun `resume past one-time message fails`() = runTest {
        val id = create()
        pause(id, paused = true)
        time.instant = at("2026-12-03T00:00")
        assertFalse(pause(id, paused = false))
    }

    @Test
    fun `resume recurring message arms next occurrence`() = runTest {
        val id = create(Recurrence.Daily)
        pause(id, paused = true)
        time.instant = at("2026-12-05T22:00")
        assertTrue(pause(id, paused = false))
        assertEquals(at("2026-12-06T21:00"), scheduler.alarms[id])
    }

    @Test
    fun `delete cancels alarm`() = runTest {
        val id = create()
        delete(id)
        assertFalse(scheduler.alarms.containsKey(id))
        assertNull(repo.get(id))
    }

    @Test
    fun `reschedule after boot re-arms future, advances recurring, marks missed one-time`() = runTest {
        val future = create(whenText = "2026-12-04T09:00")
        val missedOnce = create(whenText = "2026-12-02T21:00")
        val daily = create(Recurrence.Daily, whenText = "2026-12-02T21:00")
        scheduler.alarms.clear()

        time.instant = at("2026-12-03T08:00")
        val armed = reschedule()

        assertEquals(2, armed)
        assertEquals(at("2026-12-04T09:00"), scheduler.alarms[future])
        assertEquals(at("2026-12-03T21:00"), scheduler.alarms[daily])
        assertFalse(scheduler.alarms.containsKey(missedOnce))
        assertEquals(MessageStatus.FAILED, repo.get(missedOnce)!!.status)
        assertEquals(SendOutcome.MISSED, logs.logs.value.single().outcome)
    }

    @Test
    fun `snooze reschedules 5 minutes later while preserving anchor`() = runTest {
        val id = create(Recurrence.Daily, whenText = "2026-12-02T21:00")
        time.instant = at("2026-12-02T21:00")
        handleAlarm(id)

        val snoozedTo = snooze(id, minutes = 5L)
        assertEquals(at("2026-12-02T21:05"), snoozedTo)
        assertEquals(at("2026-12-02T21:05"), scheduler.alarms[id])
        val stored = repo.get(id)!!
        assertEquals(MessageStatus.SCHEDULED, stored.status)
        assertEquals(LocalDateTime.parse("2026-12-02T21:00"), stored.anchor)
    }

    @Test
    fun `reject marks one-time message rejected and logs outcome`() = runTest {
        val id = create(recipients = listOf(alice, bob))
        time.instant = at("2026-12-02T21:00")
        handleAlarm(id)

        reject(id)
        val stored = repo.get(id)!!
        assertEquals(MessageStatus.REJECTED, stored.status)
        assertNull(stored.nextFireAt)
        assertEquals(2, logs.logs.value.size)
        assertTrue(logs.logs.value.all { it.outcome == SendOutcome.REJECTED })
    }

    @Test
    fun `reject keeps recurring message scheduled for next day`() = runTest {
        val id = create(Recurrence.Daily)
        time.instant = at("2026-12-02T21:00")
        handleAlarm(id)

        reject(id)
        val stored = repo.get(id)!!
        assertEquals(MessageStatus.SCHEDULED, stored.status)
        assertEquals(at("2026-12-03T21:00"), stored.nextFireAt)
        assertEquals(SendOutcome.REJECTED, logs.logs.value.single().outcome)
    }
}
