package com.fortitude.sendlater.domain.model

/** Result of parsing a typed phone number, handle, or messaging profile URL. */
data class ParsedRecipientInput(
    val address: String,
    val inferredPlatform: Platform?,
    val isPhoneNumber: Boolean,
    val fromLink: Boolean = false,
)

/** Pure-Kotlin parser for WhatsApp, Telegram, and Messenger addresses and profile links. */
object RecipientInputParser {

    private val TELEGRAM_HANDLE_REGEX = Regex("^@?[A-Za-z0-9_]{3,32}$")
    private val GENERIC_HANDLE_REGEX = Regex("^[A-Za-z0-9._]{3,64}$")
    private val NUMERIC_ID_REGEX = Regex("^[0-9]{3,64}$")

    private val TELEGRAM_RESERVED_PATHS = setOf(
        "joinchat",
        "addstickers",
        "share",
        "proxy",
        "s",
        "c",
        "iv",
        "login",
        "addtheme",
        "addemoji",
        "boost",
    )

    private val FACEBOOK_RESERVED_PATHS = setOf(
        "messages",
        "profile.php",
        "groups",
        "events",
        "watch",
        "marketplace",
        "pages",
        "share",
        "sharer",
        "sharer.php",
        "login",
        "help",
        "settings",
        "notifications",
        "friends",
        "reel",
        "stories",
        "photo",
        "photo.php",
        "video",
        "gaming",
        "home.php",
    )

    /** Parses known WhatsApp, Telegram, or Messenger URLs into normalized recipient targets. */
    fun parseUrl(raw: String): ParsedRecipientInput? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any(Char::isWhitespace)) return null

        val withoutScheme = trimmed
            .replaceFirst(Regex("^https?://", RegexOption.IGNORE_CASE), "")
            .replaceFirst(Regex("^(?:www|m|mobile)\\.(?=[^/?#]+\\.)", RegexOption.IGNORE_CASE), "")

        val slashIdx = withoutScheme.indexOf('/')
        val queryIdx = withoutScheme.indexOf('?')
        val hostEnd = listOf(slashIdx, queryIdx).filter { it >= 0 }.minOrNull() ?: return null

        val host = withoutScheme.substring(0, hostEnd).lowercase()
        val afterHost = withoutScheme.substring(hostEnd)
        val pathPart = afterHost.substringBefore('?').substringBefore('#')
        val queryPart = if ('?' in afterHost) afterHost.substringAfter('?').substringBefore('#') else ""
        val segments = pathPart.split('/').filter { it.isNotEmpty() }

        return when (host) {
            "wa.me" -> {
                val rawPhone = segments.firstOrNull() ?: return null
                parsePhoneDigits(rawPhone)?.let { digits ->
                    ParsedRecipientInput(
                        address = "+$digits",
                        inferredPlatform = Platform.WHATSAPP,
                        isPhoneNumber = true,
                        fromLink = true,
                    )
                }
            }
            "api.whatsapp.com", "whatsapp.com" -> {
                val first = segments.firstOrNull()?.lowercase()
                if (first != "send") return null
                val phoneParam = extractQueryParam(queryPart, "phone") ?: return null
                parsePhoneDigits(phoneParam)?.let { digits ->
                    ParsedRecipientInput(
                        address = "+$digits",
                        inferredPlatform = Platform.WHATSAPP,
                        isPhoneNumber = true,
                        fromLink = true,
                    )
                }
            }
            "t.me", "telegram.me", "telegram.dog" -> {
                val first = segments.firstOrNull() ?: return null
                if (first.startsWith("+")) {
                    parsePhoneDigits(first)?.let { digits ->
                        ParsedRecipientInput(
                            address = "+$digits",
                            inferredPlatform = Platform.TELEGRAM,
                            isPhoneNumber = true,
                            fromLink = true,
                        )
                    }
                } else {
                    if (first.lowercase() in TELEGRAM_RESERVED_PATHS) return null
                    if (segments.size > 1) return null
                    if (!Regex("^[A-Za-z0-9_]{3,32}$").matches(first)) return null
                    ParsedRecipientInput(
                        address = "@$first",
                        inferredPlatform = Platform.TELEGRAM,
                        isPhoneNumber = false,
                        fromLink = true,
                    )
                }
            }
            "m.me" -> {
                val handle = segments.firstOrNull() ?: return null
                if (segments.size > 1 || !GENERIC_HANDLE_REGEX.matches(handle)) return null
                ParsedRecipientInput(
                    address = handle,
                    inferredPlatform = Platform.MESSENGER,
                    isPhoneNumber = false,
                    fromLink = true,
                )
            }
            "messenger.com" -> {
                if (segments.size < 2 || segments[0].lowercase() != "t") return null
                val handle = segments[1]
                if (!GENERIC_HANDLE_REGEX.matches(handle)) return null
                ParsedRecipientInput(
                    address = handle,
                    inferredPlatform = Platform.MESSENGER,
                    isPhoneNumber = false,
                    fromLink = true,
                )
            }
            "facebook.com", "fb.com" -> {
                if (segments.isEmpty()) return null
                val firstLower = segments[0].lowercase()
                when {
                    firstLower == "messages" && segments.size >= 3 && segments[1].lowercase() == "t" -> {
                        val handle = segments[2]
                        if (!GENERIC_HANDLE_REGEX.matches(handle)) return null
                        ParsedRecipientInput(
                            address = handle,
                            inferredPlatform = Platform.MESSENGER,
                            isPhoneNumber = false,
                            fromLink = true,
                        )
                    }
                    firstLower == "profile.php" -> {
                        val id = extractQueryParam(queryPart, "id") ?: return null
                        if (!NUMERIC_ID_REGEX.matches(id)) return null
                        ParsedRecipientInput(
                            address = id,
                            inferredPlatform = Platform.MESSENGER,
                            isPhoneNumber = false,
                            fromLink = true,
                        )
                    }
                    firstLower in FACEBOOK_RESERVED_PATHS -> null
                    segments.size == 1 && GENERIC_HANDLE_REGEX.matches(segments[0]) -> {
                        ParsedRecipientInput(
                            address = segments[0],
                            inferredPlatform = Platform.MESSENGER,
                            isPhoneNumber = false,
                            fromLink = true,
                        )
                    }
                    else -> null
                }
            }
            else -> null
        }
    }

    /**
     * Parses unambiguous inputs from the search bar (links, phone numbers, and `@usernames`).
     * Plain text like `"john.doe"` returns `null` so the UI can route it into the Add Recipient sheet.
     */
    fun parseQuickSearch(raw: String): ParsedRecipientInput? {
        parseUrl(raw)?.let { return it }
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val recipient = Recipient(address = trimmed)
        return when {
            recipient.isPhoneNumber -> ParsedRecipientInput(
                address = trimmed,
                inferredPlatform = null,
                isPhoneNumber = true,
                fromLink = false,
            )
            trimmed.startsWith("@") && GENERIC_HANDLE_REGEX.matches(trimmed.removePrefix("@")) ->
                ParsedRecipientInput(
                    address = trimmed,
                    inferredPlatform = Platform.TELEGRAM,
                    isPhoneNumber = false,
                    fromLink = false,
                )
            else -> null
        }
    }

    /** Parses and validates input against a specific target [platform], accepting compatible URLs. */
    fun parseForPlatform(raw: String, platform: Platform): ParsedRecipientInput? {
        parseUrl(raw)?.let { urlParsed ->
            val compatible = when (platform) {
                Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS -> urlParsed.inferredPlatform == Platform.WHATSAPP
                Platform.TELEGRAM -> urlParsed.inferredPlatform == Platform.TELEGRAM
                Platform.MESSENGER -> urlParsed.inferredPlatform == Platform.MESSENGER
            }
            if (compatible) {
                return urlParsed.copy(inferredPlatform = platform)
            }
        }

        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        return when (platform) {
            Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS -> {
                if (Recipient(address = trimmed).isPhoneNumber) {
                    ParsedRecipientInput(
                        address = trimmed,
                        inferredPlatform = platform,
                        isPhoneNumber = true,
                    )
                } else {
                    null
                }
            }
            Platform.TELEGRAM -> {
                if (Recipient(address = trimmed).isPhoneNumber) {
                    ParsedRecipientInput(
                        address = trimmed,
                        inferredPlatform = Platform.TELEGRAM,
                        isPhoneNumber = true,
                    )
                } else if (TELEGRAM_HANDLE_REGEX.matches(trimmed)) {
                    val normalized = if (trimmed.startsWith("@")) trimmed else "@$trimmed"
                    ParsedRecipientInput(
                        address = normalized,
                        inferredPlatform = Platform.TELEGRAM,
                        isPhoneNumber = false,
                    )
                } else {
                    null
                }
            }
            Platform.MESSENGER -> {
                val stripped = trimmed.removePrefix("@")
                if (GENERIC_HANDLE_REGEX.matches(stripped)) {
                    ParsedRecipientInput(
                        address = stripped,
                        inferredPlatform = Platform.MESSENGER,
                        isPhoneNumber = false,
                    )
                } else {
                    null
                }
            }
        }
    }

    private fun parsePhoneDigits(raw: String): String? {
        val digits = raw.filter(Char::isDigit)
        return digits.takeIf { it.length >= Recipient.MIN_PHONE_DIGITS }
    }

    private fun extractQueryParam(query: String, key: String): String? {
        if (query.isEmpty()) return null
        for (pair in query.split('&')) {
            val eqIdx = pair.indexOf('=')
            if (eqIdx <= 0) continue
            val k = pair.substring(0, eqIdx)
            if (k.equals(key, ignoreCase = true)) {
                return pair.substring(eqIdx + 1).ifEmpty { null }
            }
        }
        return null
    }
}
