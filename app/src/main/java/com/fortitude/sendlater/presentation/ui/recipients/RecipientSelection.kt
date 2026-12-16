package com.fortitude.sendlater.presentation.ui.recipients

import com.fortitude.sendlater.domain.model.Recipient
import javax.inject.Inject
import javax.inject.Singleton

enum class RecipientSelectionMode {
    CREATE,
    EDIT,
}

enum class RecipientFilterTab {
    ALL,
    GROUPS,
    CONTACTS,
    SAVED,
}

data class RecipientSelection(
    val directRecipients: List<Recipient> = emptyList(),
    val selectedPersonIds: List<Long> = emptyList(),
    val selectedGroupIds: List<Long> = emptyList(),
) {
    val isEmpty: Boolean
        get() = directRecipients.isEmpty() && selectedPersonIds.isEmpty() && selectedGroupIds.isEmpty()
}

/**
 * In-memory handoff for passing rich recipient selections between [SelectRecipientsScreen] and
 * `ComposeScreen` without bloating Navigation route URLs.
 */
@Singleton
class RecipientSelectionHandoff @Inject constructor() {
    private var initialForCompose: RecipientSelection? = null
    private var initialForEdit: RecipientSelection? = null

    fun putInitialForCompose(selection: RecipientSelection) {
        initialForCompose = selection
    }

    fun consumeInitialForCompose(): RecipientSelection? = initialForCompose.also {
        initialForCompose = null
    }

    fun putInitialForEdit(selection: RecipientSelection) {
        initialForEdit = selection
    }

    fun consumeInitialForEdit(): RecipientSelection? = initialForEdit.also {
        initialForEdit = null
    }
}

/** Pure-Kotlin JSON codec for passing [RecipientSelection] back through SavedStateHandle. */
object RecipientSelectionCodec {
    private const val KEY_DIRECT = "direct"
    private const val KEY_PERSON_IDS = "personIds"
    private const val KEY_GROUP_IDS = "groupIds"
    private const val KEY_ADDRESS = "address"
    private const val KEY_NAME = "name"

    fun encode(selection: RecipientSelection): String = buildString {
        append('{')
        append('"').append(KEY_DIRECT).append("\":[")
        selection.directRecipients.forEachIndexed { index, r ->
            if (index > 0) append(',')
            append('{')
            append('"').append(KEY_ADDRESS).append("\":\"").append(escapeJson(r.address)).append('"')
            r.displayName?.let { name ->
                append(",\"").append(KEY_NAME).append("\":\"").append(escapeJson(name)).append('"')
            }
            append('}')
        }
        append("],\"")
        append(KEY_PERSON_IDS).append("\":[")
        selection.selectedPersonIds.forEachIndexed { index, id ->
            if (index > 0) append(',')
            append(id)
        }
        append("],\"")
        append(KEY_GROUP_IDS).append("\":[")
        selection.selectedGroupIds.forEachIndexed { index, id ->
            if (index > 0) append(',')
            append(id)
        }
        append("]}")
    }

    fun decode(raw: String): RecipientSelection {
        if (raw.isBlank()) return RecipientSelection()
        return runCatching { Parser(raw).parseSelection() }.getOrElse { RecipientSelection() }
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

    private class Parser(private val src: String) {
        private var pos = 0

        fun parseSelection(): RecipientSelection {
            skipWhitespace()
            expect('{')
            var direct = emptyList<Recipient>()
            var personIds = emptyList<Long>()
            var groupIds = emptyList<Long>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return RecipientSelection(direct, personIds, groupIds)
            }
            while (pos < src.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                expect(':')
                skipWhitespace()
                when (key) {
                    KEY_DIRECT -> direct = parseRecipientsArray()
                    KEY_PERSON_IDS -> personIds = parseLongArray()
                    KEY_GROUP_IDS -> groupIds = parseLongArray()
                    else -> skipValue()
                }
                skipWhitespace()
                if (peek() == ',') {
                    pos++
                } else {
                    if (peek() == '}') pos++
                    break
                }
            }
            return RecipientSelection(direct, personIds, groupIds)
        }

        private fun parseRecipientsArray(): List<Recipient> {
            expect('[')
            val out = mutableListOf<Recipient>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return out
            }
            while (pos < src.length) {
                skipWhitespace()
                out += parseRecipientObject()
                skipWhitespace()
                if (peek() == ',') {
                    pos++
                } else {
                    if (peek() == ']') pos++
                    break
                }
            }
            return out
        }

        private fun parseRecipientObject(): Recipient {
            expect('{')
            var address = ""
            var name: String? = null
            skipWhitespace()
            if (peek() == '}') {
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
                if (peek() == ',') {
                    pos++
                } else {
                    if (peek() == '}') pos++
                    break
                }
            }
            return Recipient(address = address, displayName = name)
        }

        private fun parseLongArray(): List<Long> {
            expect('[')
            val out = mutableListOf<Long>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return out
            }
            while (pos < src.length) {
                skipWhitespace()
                out += parseLong()
                skipWhitespace()
                if (peek() == ',') {
                    pos++
                } else {
                    if (peek() == ']') pos++
                    break
                }
            }
            return out
        }

        private fun parseLong(): Long {
            val start = pos
            if (peek() == '-') pos++
            while (pos < src.length && src[pos].isDigit()) pos++
            return src.substring(start, pos).toLong()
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
                            'u' -> if (pos + 4 <= src.length) {
                                sb.append(src.substring(pos, pos + 4).toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun skipValue() {
            skipWhitespace()
            when (peek()) {
                '"' -> parseString()
                '{' -> {
                    pos++
                    skipWhitespace()
                    if (peek() == '}') {
                        pos++
                        return
                    }
                    while (pos < src.length) {
                        skipWhitespace()
                        parseString()
                        skipWhitespace()
                        expect(':')
                        skipValue()
                        skipWhitespace()
                        if (peek() == ',') pos++ else {
                            if (peek() == '}') pos++
                            break
                        }
                    }
                }
                '[' -> {
                    pos++
                    skipWhitespace()
                    if (peek() == ']') {
                        pos++
                        return
                    }
                    while (pos < src.length) {
                        skipValue()
                        skipWhitespace()
                        if (peek() == ',') pos++ else {
                            if (peek() == ']') pos++
                            break
                        }
                    }
                }
                else -> {
                    while (pos < src.length && src[pos] !in charArrayOf(',', '}', ']')) pos++
                }
            }
        }

        private fun peek(): Char? = if (pos < src.length) src[pos] else null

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
}
