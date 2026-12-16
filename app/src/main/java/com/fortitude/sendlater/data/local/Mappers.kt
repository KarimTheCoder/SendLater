package com.fortitude.sendlater.data.local

import com.fortitude.sendlater.domain.model.FailureReason
import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.HiddenDateRule
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.model.RelationshipOverride
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.model.SendOutcome
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

internal fun MessageEntity.toDomain(): ScheduledMessage = ScheduledMessage(
    id = id,
    platform = Platform.valueOf(platform),
    recipients = decodeRecipients(recipientsJson),
    text = text,
    anchor = LocalDateTime.parse(anchor),
    zoneId = ZoneId.of(zoneId),
    recurrence = decodeRecurrence(recurrenceType, recurrenceDays),
    nextFireAt = nextFireAt?.let(Instant::ofEpochMilli),
    status = MessageStatus.valueOf(status),
    askBeforeSend = askBeforeSend,
    createdAt = Instant.ofEpochMilli(createdAt),
    lastSentAt = lastSentAt?.let(Instant::ofEpochMilli),
    sourceEventKey = sourceEventKey,
)

internal fun ScheduledMessage.toEntity(): MessageEntity {
    val (type, days) = encodeRecurrence(recurrence)
    return MessageEntity(
        id = id,
        platform = platform.name,
        recipientsJson = encodeRecipients(recipients),
        text = text,
        anchor = anchor.toString(),
        zoneId = zoneId.id,
        recurrenceType = type,
        recurrenceDays = days,
        nextFireAt = nextFireAt?.toEpochMilli(),
        status = status.name,
        askBeforeSend = askBeforeSend,
        createdAt = createdAt.toEpochMilli(),
        lastSentAt = lastSentAt?.toEpochMilli(),
        sourceEventKey = sourceEventKey,
    )
}

internal fun HiddenDateEntity.toDomain(): HiddenDateRule = HiddenDateRule(
    eventKey = eventKey,
    hiddenForYear = hiddenForYear,
)

internal fun HiddenDateRule.toEntity(): HiddenDateEntity = HiddenDateEntity(
    eventKey = eventKey,
    hiddenForYear = hiddenForYear,
)

internal fun PeopleGroupEntity.toDomain(): PeopleGroup = PeopleGroup(
    id = id,
    name = name,
    note = note,
    icon = runCatching { GroupIcon.valueOf(icon) }.getOrDefault(GroupIcon.GROUPS),
    color = runCatching { GroupColor.valueOf(color) }.getOrDefault(GroupColor.BLUE),
    createdAt = Instant.ofEpochMilli(createdAt),
)

internal fun PeopleGroup.toEntity(): PeopleGroupEntity = PeopleGroupEntity(
    id = id,
    name = name,
    note = note,
    icon = icon.name,
    color = color.name,
    createdAt = createdAt.toEpochMilli(),
)

internal fun PersonEntity.toDomain(): Person = Person(
    id = id,
    displayName = displayName,
    phoneNumber = phoneNumber,
    telegramHandle = telegramHandle,
    messengerHandle = messengerHandle,
    createdAt = Instant.ofEpochMilli(createdAt),
    relationship = relationship?.let { runCatching { Relationship.valueOf(it) }.getOrNull() },
)

internal fun Person.toEntity(): PersonEntity = PersonEntity(
    id = id,
    displayName = displayName,
    phoneNumber = phoneNumber,
    telegramHandle = telegramHandle,
    messengerHandle = messengerHandle,
    createdAt = createdAt.toEpochMilli(),
    relationship = relationship?.name,
)

internal fun RelationshipOverrideEntity.toDomain(): RelationshipOverride = RelationshipOverride(
    personKey = personKey,
    relationship = relationship?.let { runCatching { Relationship.valueOf(it) }.getOrNull() },
)

internal fun SendLogEntity.toDomain(): SendLog = SendLog(
    id = id,
    messageId = messageId,
    platform = Platform.valueOf(platform),
    recipient = Recipient(recipientAddress, recipientName),
    text = text,
    attemptedAt = Instant.ofEpochMilli(attemptedAt),
    outcome = SendOutcome.valueOf(outcome),
    reason = reason?.let(FailureReason::valueOf),
)

internal fun SendLog.toEntity(): SendLogEntity = SendLogEntity(
    id = id,
    messageId = messageId,
    platform = platform.name,
    recipientAddress = recipient.address,
    recipientName = recipient.displayName,
    text = text,
    attemptedAt = attemptedAt.toEpochMilli(),
    outcome = outcome.name,
    reason = reason?.name,
)

private const val TYPE_NONE = "NONE"
private const val TYPE_DAILY = "DAILY"
private const val TYPE_WEEKLY = "WEEKLY"
private const val TYPE_MONTHLY = "MONTHLY"
private const val TYPE_YEARLY = "YEARLY"

internal fun encodeRecurrence(recurrence: Recurrence): Pair<String, Int> = when (recurrence) {
    Recurrence.None -> TYPE_NONE to 0
    Recurrence.Daily -> TYPE_DAILY to 0
    Recurrence.Monthly -> TYPE_MONTHLY to 0
    Recurrence.Yearly -> TYPE_YEARLY to 0
    is Recurrence.Weekly -> TYPE_WEEKLY to recurrence.days.fold(0) { mask, d -> mask or (1 shl (d.value - 1)) }
}

internal fun decodeRecurrence(type: String, days: Int): Recurrence = when (type) {
    TYPE_DAILY -> Recurrence.Daily
    TYPE_MONTHLY -> Recurrence.Monthly
    TYPE_YEARLY -> Recurrence.Yearly
    TYPE_WEEKLY -> {
        val set = DayOfWeek.entries.filter { days and (1 shl (it.value - 1)) != 0 }.toSet()
        if (set.isEmpty()) Recurrence.None else Recurrence.Weekly(set)
    }
    else -> Recurrence.None
}

private const val KEY_ADDRESS = "address"
private const val KEY_NAME = "name"

internal fun encodeRecipients(recipients: List<Recipient>): String = buildString {
    append('[')
    recipients.forEachIndexed { index, r ->
        if (index > 0) append(',')
        append('{')
        append('"').append(KEY_ADDRESS).append("\":\"").append(escapeJson(r.address)).append('"')
        r.displayName?.let { name ->
            append(",\"").append(KEY_NAME).append("\":\"").append(escapeJson(name)).append('"')
        }
        append('}')
    }
    append(']')
}

internal fun decodeRecipients(json: String): List<Recipient> {
    val parser = RecipientJsonParser(json)
    return parser.parseArray()
}

private fun escapeJson(value: String): String = buildString(value.length) {
    for (ch in value) {
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            else -> if (ch.code < 0x20) {
                append("\\u")
                append(ch.code.toString(16).padStart(4, '0'))
            } else {
                append(ch)
            }
        }
    }
}

private class RecipientJsonParser(private val src: String) {
    private var pos = 0

    fun parseArray(): List<Recipient> {
        skipWhitespace()
        if (pos >= src.length || src[pos] != '[') return emptyList()
        pos++
        val result = mutableListOf<Recipient>()
        skipWhitespace()
        if (pos < src.length && src[pos] == ']') {
            pos++
            return result
        }
        while (pos < src.length) {
            skipWhitespace()
            result.add(parseObject())
            skipWhitespace()
            if (pos < src.length && src[pos] == ',') {
                pos++
            } else {
                if (pos < src.length && src[pos] == ']') pos++
                break
            }
        }
        return result
    }

    private fun parseObject(): Recipient {
        expect('{')
        var address = ""
        var name: String? = null
        skipWhitespace()
        if (pos < src.length && src[pos] == '}') {
            pos++
            return Recipient(address, name)
        }
        while (pos < src.length) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            expect(':')
            skipWhitespace()
            val value = parseNullableString()
            when (key) {
                KEY_ADDRESS -> address = value.orEmpty()
                KEY_NAME -> name = value?.ifEmpty { null }
            }
            skipWhitespace()
            if (pos < src.length && src[pos] == ',') {
                pos++
            } else {
                if (pos < src.length && src[pos] == '}') pos++
                break
            }
        }
        return Recipient(address = address, displayName = name)
    }

    private fun parseNullableString(): String? {
        if (src.startsWith("null", pos)) {
            pos += 4
            return null
        }
        return parseString()
    }

    private fun parseString(): String {
        expect('"')
        val sb = StringBuilder()
        while (pos < src.length) {
            val ch = src[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= src.length) break
                    when (val esc = src[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'u' -> {
                            if (pos + 4 <= src.length) {
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun expect(expected: Char) {
        if (pos < src.length && src[pos] == expected) {
            pos++
        } else {
            throw IllegalArgumentException("Invalid JSON at index $pos, expected '$expected'")
        }
    }

    private fun skipWhitespace() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }
}
