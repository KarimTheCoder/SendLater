package com.fortitude.sendlater.domain.model

/**
 * A single target of a scheduled message.
 *
 * @param address phone number in international format (e.g. +8801…), a Telegram @username,
 * or a Messenger username / profile id, depending on the [Platform].
 * @param displayName optional human-readable name (e.g. from the contact picker).
 */
data class Recipient(
    val address: String,
    val displayName: String? = null,
) {
    val label: String get() = displayName?.takeIf { it.isNotBlank() } ?: address

    val isPhoneNumber: Boolean
        get() = address.trim().let { a ->
            a.isNotEmpty() && a.all { it.isDigit() || it == '+' || it == ' ' || it == '-' || it == '(' || it == ')' } &&
                a.count(Char::isDigit) >= MIN_PHONE_DIGITS
        }

    /** Digits only, without '+', as required by wa.me style links. */
    val phoneDigits: String get() = address.filter(Char::isDigit)

    /** Username without the leading '@'. */
    val username: String get() = address.trim().removePrefix("@")

    companion object {
        const val MIN_PHONE_DIGITS = 7
    }
}
