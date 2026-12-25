package com.fortitude.sendlater.presentation.ui.recipients

import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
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

/** Pages of the social-media pager on the Select Recipients screen. */
enum class SocialPlatformPage {
    WHATSAPP,
    TELEGRAM,
    MESSENGER,
    ;

    val primaryPlatform: Platform
        get() = when (this) {
            WHATSAPP -> Platform.WHATSAPP
            TELEGRAM -> Platform.TELEGRAM
            MESSENGER -> Platform.MESSENGER
        }

    fun matches(platform: Platform): Boolean = when (this) {
        WHATSAPP -> platform == Platform.WHATSAPP || platform == Platform.WHATSAPP_BUSINESS
        TELEGRAM -> platform == Platform.TELEGRAM
        MESSENGER -> platform == Platform.MESSENGER
    }

    fun supportedBy(person: Person): Boolean = when (this) {
        WHATSAPP -> person.supports(Platform.WHATSAPP)
        TELEGRAM -> person.supports(Platform.TELEGRAM)
        MESSENGER -> person.supports(Platform.MESSENGER)
    }

    fun supportedBy(group: GroupWithMembers): Boolean = compatibleMemberCount(group) > 0

    fun compatibleMemberCount(group: GroupWithMembers): Int = when (this) {
        WHATSAPP -> group.phoneReadyCount
        TELEGRAM -> group.telegramReadyCount
        MESSENGER -> group.messengerReadyCount
    }

    fun defaultPlatformFor(
        installedPlatforms: Set<Platform>,
        syncedPlatforms: Set<Platform> = emptySet(),
    ): Platform = when (this) {
        WHATSAPP -> {
            val candidates = listOf(Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS)
            candidates.firstOrNull { it in syncedPlatforms && it in installedPlatforms }
                ?: candidates.firstOrNull { it in syncedPlatforms }
                ?: candidates.firstOrNull { it in installedPlatforms }
                ?: Platform.WHATSAPP
        }
        TELEGRAM -> Platform.TELEGRAM
        MESSENGER -> Platform.MESSENGER
    }

    companion object {
        fun fromPlatform(platform: Platform): SocialPlatformPage = when (platform) {
            Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS -> WHATSAPP
            Platform.TELEGRAM -> TELEGRAM
            Platform.MESSENGER -> MESSENGER
        }
    }
}

data class RecipientSelection(
    val directRecipients: List<Recipient> = emptyList(),
    val selectedPersonIds: List<Long> = emptyList(),
    val selectedGroupIds: List<Long> = emptyList(),
    val individualPlatforms: Map<String, Set<Platform>> = emptyMap(),
    val personPlatforms: Map<Long, Set<Platform>> = emptyMap(),
    val groupPlatforms: Map<Long, Set<Platform>> = emptyMap(),
    val excludedMembersByGroup: Map<Long, Set<Long>> = emptyMap(),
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
    private const val KEY_INDIVIDUAL_PLATFORMS = "individualPlatforms"
    private const val KEY_PERSON_PLATFORMS = "personPlatforms"
    private const val KEY_GROUP_PLATFORMS = "groupPlatforms"
    private const val KEY_EXCLUDED_BY_GROUP = "excludedByGroup"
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
        append("],\"")
        append(KEY_INDIVIDUAL_PLATFORMS).append("\":{")
        selection.individualPlatforms.entries.forEachIndexed { index, (key, platforms) ->
            if (index > 0) append(',')
            append('"').append(escapeJson(key)).append("\":")
            appendPlatformSet(platforms)
        }
        append("},\"")
        append(KEY_PERSON_PLATFORMS).append("\":{")
        selection.personPlatforms.entries.forEachIndexed { index, (id, platforms) ->
            if (index > 0) append(',')
            append('"').append(id).append("\":")
            appendPlatformSet(platforms)
        }
        append("},\"")
        append(KEY_GROUP_PLATFORMS).append("\":{")
        selection.groupPlatforms.entries.forEachIndexed { index, (id, platforms) ->
            if (index > 0) append(',')
            append('"').append(id).append("\":")
            appendPlatformSet(platforms)
        }
        append("},\"")
        append(KEY_EXCLUDED_BY_GROUP).append("\":{")
        selection.excludedMembersByGroup.entries.forEachIndexed { index, (groupId, memberIds) ->
            if (index > 0) append(',')
            append('"').append(groupId).append("\":[")
            memberIds.forEachIndexed { mIdx, mId ->
                if (mIdx > 0) append(',')
                append(mId)
            }
            append(']')
        }
        append("}}")
    }

    private fun StringBuilder.appendPlatformSet(platforms: Set<Platform>) {
        append('[')
        Platform.entries.filter { it in platforms }.forEachIndexed { pIdx, platform ->
            if (pIdx > 0) append(',')
            append('"').append(platform.name).append('"')
        }
        append(']')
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
            var individualPlatforms = emptyMap<String, Set<Platform>>()
            var personPlatforms = emptyMap<Long, Set<Platform>>()
            var groupPlatforms = emptyMap<Long, Set<Platform>>()
            var excludedByGroup = emptyMap<Long, Set<Long>>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return RecipientSelection(
                    direct,
                    personIds,
                    groupIds,
                    individualPlatforms,
                    personPlatforms,
                    groupPlatforms,
                    excludedByGroup,
                )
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
                    KEY_INDIVIDUAL_PLATFORMS -> individualPlatforms = parseStringPlatformSetMap()
                    KEY_PERSON_PLATFORMS -> personPlatforms = parseLongPlatformSetMap()
                    KEY_GROUP_PLATFORMS -> groupPlatforms = parseLongPlatformSetMap()
                    KEY_EXCLUDED_BY_GROUP -> excludedByGroup = parseExcludedMap()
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
            return RecipientSelection(
                direct,
                personIds,
                groupIds,
                individualPlatforms,
                personPlatforms,
                groupPlatforms,
                excludedByGroup,
            )
        }

        private fun parsePlatformSetValue(): Set<Platform> {
            skipWhitespace()
            return if (peek() == '[') {
                pos++
                val set = LinkedHashSet<Platform>()
                skipWhitespace()
                if (peek() == ']') {
                    pos++
                    return set
                }
                while (pos < src.length) {
                    skipWhitespace()
                    val raw = parseNullableString()
                    raw?.let { runCatching { Platform.valueOf(it) }.getOrNull() }?.let { set += it }
                    skipWhitespace()
                    if (peek() == ',') {
                        pos++
                    } else {
                        if (peek() == ']') pos++
                        break
                    }
                }
                set
            } else {
                val raw = parseNullableString()
                raw?.let { runCatching { Platform.valueOf(it) }.getOrNull() }?.let { setOf(it) }.orEmpty()
            }
        }

        private fun parseStringPlatformSetMap(): Map<String, Set<Platform>> {
            expect('{')
            val out = LinkedHashMap<String, Set<Platform>>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return out
            }
            while (pos < src.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                expect(':')
                skipWhitespace()
                val platforms = parsePlatformSetValue()
                if (platforms.isNotEmpty()) {
                    out[key] = platforms
                }
                skipWhitespace()
                if (peek() == ',') {
                    pos++
                } else {
                    if (peek() == '}') pos++
                    break
                }
            }
            return out
        }

        private fun parseLongPlatformSetMap(): Map<Long, Set<Platform>> {
            expect('{')
            val out = LinkedHashMap<Long, Set<Platform>>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return out
            }
            while (pos < src.length) {
                skipWhitespace()
                val key = parseString().toLongOrNull()
                skipWhitespace()
                expect(':')
                skipWhitespace()
                val platforms = parsePlatformSetValue()
                if (key != null && platforms.isNotEmpty()) {
                    out[key] = platforms
                }
                skipWhitespace()
                if (peek() == ',') {
                    pos++
                } else {
                    if (peek() == '}') pos++
                    break
                }
            }
            return out
        }

        private fun parseExcludedMap(): Map<Long, Set<Long>> {
            expect('{')
            val out = LinkedHashMap<Long, Set<Long>>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return out
            }
            while (pos < src.length) {
                skipWhitespace()
                val key = parseString().toLongOrNull()
                skipWhitespace()
                expect(':')
                skipWhitespace()
                val ids = parseLongArray().toSet()
                if (key != null && ids.isNotEmpty()) {
                    out[key] = ids
                }
                skipWhitespace()
                if (peek() == ',') {
                    pos++
                } else {
                    if (peek() == '}') pos++
                    break
                }
            }
            return out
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
