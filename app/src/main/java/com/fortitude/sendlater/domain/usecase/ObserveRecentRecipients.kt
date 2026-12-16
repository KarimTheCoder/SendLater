package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.repository.MessageRepository
import com.fortitude.sendlater.domain.repository.SendLogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Instant

data class RecentRecipient(
    val recipient: Recipient,
    val lastPlatform: Platform,
    val lastUsedAt: Instant,
)

/**
 * Observes recently messaged or scheduled recipients, sorted newest-first and deduplicated
 * across phone formats and handle casing.
 */
class ObserveRecentRecipients(
    private val messageRepository: MessageRepository,
    private val sendLogRepository: SendLogRepository,
    private val resolveComposeRecipients: ResolveComposeRecipients,
) {
    private data class Candidate(
        val recipient: Recipient,
        val platform: Platform,
        val at: Instant,
    )

    operator fun invoke(limit: Int = DEFAULT_LIMIT): Flow<List<RecentRecipient>> = combine(
        sendLogRepository.observeAll(),
        messageRepository.observeAll(),
    ) { logs, messages ->
        val candidates = ArrayList<Candidate>(logs.size + messages.size * 2)
        for (log in logs) {
            if (log.recipient.address.isNotBlank()) {
                candidates += Candidate(log.recipient, log.platform, log.attemptedAt)
            }
        }
        for (message in messages) {
            val timestamp = message.lastSentAt ?: message.createdAt
            for (recipient in message.recipients) {
                if (recipient.address.isNotBlank()) {
                    candidates += Candidate(recipient, message.platform, timestamp)
                }
            }
        }

        candidates.sortByDescending { it.at }

        val byKey = LinkedHashMap<String, RecentRecipient>()
        for (candidate in candidates) {
            val key = resolveComposeRecipients.recipientDedupKey(candidate.recipient)
            val existing = byKey[key]
            if (existing == null) {
                if (byKey.size >= limit) continue
                byKey[key] = RecentRecipient(
                    recipient = candidate.recipient,
                    lastPlatform = candidate.platform,
                    lastUsedAt = candidate.at,
                )
            } else if (existing.recipient.displayName.isNullOrBlank() &&
                !candidate.recipient.displayName.isNullOrBlank()
            ) {
                byKey[key] = existing.copy(
                    recipient = existing.recipient.copy(displayName = candidate.recipient.displayName),
                )
            }
        }
        byKey.values.toList()
    }

    companion object {
        const val DEFAULT_LIMIT = 12
    }
}
