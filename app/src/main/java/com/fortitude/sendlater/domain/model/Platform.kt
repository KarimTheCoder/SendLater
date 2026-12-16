package com.fortitude.sendlater.domain.model

/** Messaging apps a message can be scheduled for. */
enum class Platform {
    WHATSAPP,
    WHATSAPP_BUSINESS,
    TELEGRAM,
    MESSENGER,
    ;

    /** True when a recipient is addressed by phone number (vs. username / profile id). */
    val acceptsPhoneNumbers: Boolean
        get() = this != MESSENGER

    /** True when the platform also accepts @usernames / profile ids. */
    val acceptsUsernames: Boolean
        get() = this == TELEGRAM || this == MESSENGER
}
