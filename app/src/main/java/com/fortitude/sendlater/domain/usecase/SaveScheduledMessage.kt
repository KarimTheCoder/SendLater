package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.MessageDraft
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.ValidationError
import com.fortitude.sendlater.domain.repository.MessageRepository
import com.fortitude.sendlater.domain.scheduler.MessageScheduler
import com.fortitude.sendlater.domain.time.TimeProvider
import java.time.Instant

sealed interface SaveResult {
    data class Success(val id: Long) : SaveResult
    data class Invalid(val errors: Set<ValidationError>) : SaveResult
}

sealed interface SaveBatchResult {
    data class Success(val ids: List<Long>) : SaveBatchResult
    data class Invalid(val errors: Set<ValidationError>) : SaveBatchResult
}

/** Creates or updates a scheduled message (or batch split by platform) and (re)arms alarms. */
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
        return SaveResult.Success(persistDraft(draft, now))
    }

    /** Validates all drafts atomically against a single timestamp before saving and scheduling any. */
    suspend fun saveAll(drafts: List<MessageDraft>): SaveBatchResult {
        if (drafts.isEmpty()) return SaveBatchResult.Invalid(setOf(ValidationError.NO_RECIPIENTS))
        val now = time.now()
        val errors = buildSet {
            drafts.forEach { addAll(validate(it, now)) }
        }
        if (errors.isNotEmpty()) return SaveBatchResult.Invalid(errors)
        val ids = drafts.map { persistDraft(it, now) }
        return SaveBatchResult.Success(ids)
    }

    private suspend fun persistDraft(draft: MessageDraft, now: Instant): Long {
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
        return id
    }
}
