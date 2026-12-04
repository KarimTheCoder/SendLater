package com.envobyte.autotext.domain.model

import java.time.Instant

enum class GroupIcon {
    FAMILY,
    CLASSMATES,
    COLLEAGUES,
    FRIENDS,
    HEART,
    STAR,
    GROUPS,
}

enum class GroupColor {
    BLUE,
    TEAL,
    GREEN,
    AMBER,
    CORAL,
    PURPLE,
}

data class Person(
    val id: Long = 0,
    val displayName: String,
    val phoneNumber: String? = null,
    val telegramHandle: String? = null,
    val messengerHandle: String? = null,
    val createdAt: Instant,
) {
    val normalizedPhoneDigits: String?
        get() = phoneNumber
            ?.filter(Char::isDigit)
            ?.takeIf { it.length >= Recipient.MIN_PHONE_DIGITS }

    /** Tail digits used for cross-format phone deduplication (+8801712... vs 01712...). */
    val phoneMatchKey: String?
        get() = normalizedPhoneDigits?.let { digits ->
            if (digits.length > PHONE_COMPARE_DIGITS) digits.takeLast(PHONE_COMPARE_DIGITS) else digits
        }

    fun recipientFor(platform: Platform): Recipient? = when (platform) {
        Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS ->
            phoneNumber?.trim()?.takeIf { it.isNotEmpty() }?.let { Recipient(it, displayName) }
        Platform.TELEGRAM -> {
            val handle = telegramHandle?.trim()?.takeIf { it.isNotEmpty() }?.let {
                if (it.startsWith("@")) it else "@$it"
            }
            val phone = phoneNumber?.trim()?.takeIf { it.isNotEmpty() }
            (handle ?: phone)?.let { Recipient(it, displayName) }
        }
        Platform.MESSENGER ->
            messengerHandle?.trim()?.takeIf { it.isNotEmpty() }?.let { Recipient(it, displayName) }
    }

    fun supports(platform: Platform): Boolean = recipientFor(platform) != null

    companion object {
        private const val PHONE_COMPARE_DIGITS = 10

        fun phoneMatchKeyOf(rawPhone: String?): String? {
            val digits = rawPhone.orEmpty().filter(Char::isDigit)
            if (digits.length < Recipient.MIN_PHONE_DIGITS) return null
            return if (digits.length > PHONE_COMPARE_DIGITS) digits.takeLast(PHONE_COMPARE_DIGITS) else digits
        }
    }
}

data class PeopleGroup(
    val id: Long = 0,
    val name: String,
    val note: String? = null,
    val icon: GroupIcon = GroupIcon.GROUPS,
    val color: GroupColor = GroupColor.BLUE,
    val createdAt: Instant,
)

data class GroupWithMembers(
    val group: PeopleGroup,
    val members: List<Person>,
) {
    val memberCount: Int get() = members.size
    val phoneReadyCount: Int get() = members.count { it.supports(Platform.WHATSAPP) }
    val telegramReadyCount: Int get() = members.count { it.supports(Platform.TELEGRAM) }
    val messengerReadyCount: Int get() = members.count { it.supports(Platform.MESSENGER) }
}

data class PersonWithGroups(
    val person: Person,
    val groups: List<PeopleGroup>,
)

data class DeviceContactCandidate(
    val contactId: Long,
    val displayName: String,
    val phoneNumber: String,
    val label: String? = null,
)

data class GroupPreset(
    val name: String,
    val icon: GroupIcon,
    val color: GroupColor,
)

object GroupPresets {
    val defaults: List<GroupPreset> = listOf(
        GroupPreset("Family", GroupIcon.FAMILY, GroupColor.CORAL),
        GroupPreset("Classmates", GroupIcon.CLASSMATES, GroupColor.BLUE),
        GroupPreset("Colleagues", GroupIcon.COLLEAGUES, GroupColor.TEAL),
        GroupPreset("Friends", GroupIcon.FRIENDS, GroupColor.PURPLE),
    )
}

enum class GroupValidationError {
    EMPTY_NAME,
    NAME_TOO_LONG,
}

enum class PersonValidationError {
    EMPTY_NAME,
    NO_CONTACT_METHOD,
    INVALID_PHONE,
    INVALID_TELEGRAM,
    INVALID_MESSENGER,
}
