package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.MessageDraft
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.ValidationError
import com.fortitude.sendlater.domain.repository.MessageRepository
import com.fortitude.sendlater.domain.scheduler.MessageScheduler
import com.fortitude.sendlater.domain.time.TimeProvider

sealed interface SaveResult {
    data class Success(val id: Long) : SaveResult
    data class Invalid(val errors: Set<ValidationError>) : SaveResult
}

/** Creates or updates a scheduled message and (re)arms its alarm. */
class SaveScheduledMessage(
    private val repository: MessageRepository,
    private val scheduler: MessageScheduler,
    private val time: TimeProvider,
    private val validate: ValidateMessage,
) {
    suspend operator fun invoke(draft: MessageDraft): SaveResult {
        val now = time.now()
        val errors = validate(draft, now)
        if (errors.isNotEmpty()) return SaveResult.Invalid(errors)

        val existing = draft.id?.let { repository.get(it) }
        val fireAt = draft.scheduledAt.atZone(draft.zoneId).toInstant()
        val message = ScheduledMessage(
            id = existing?.id ?: 0,
            platform = draft.platform,
            recipients = draft.recipients.map { it.copy(address = it.address.trim()) },
            text = draft.text,
            anchor = draft.scheduledAt,
            zoneId = draft.zoneId,
            recurrence = draft.recurrence,
            nextFireAt = fireAt,
            status = MessageStatus.SCHEDULED,
            askBeforeSend = draft.askBeforeSend,
            createdAt = existing?.createdAt ?: now,
            lastSentAt = existing?.lastSentAt,
            sourceEventKey = draft.sourceEventKey ?: existing?.sourceEventKey,
        )
        val id = repository.upsert(message)
        scheduler.schedule(id, fireAt)
        return SaveResult.Success(id)
    }
}
