package com.fortitude.sendlater.domain.model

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
    val relationship: Relationship? = null,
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
) {
    fun inferredRelationship(): Relationship? {
        val n = name.lowercase()
        return when {
            icon == GroupIcon.FAMILY || "family" in n || "relative" in n || "parent" in n -> Relationship.FAMILY
            icon == GroupIcon.CLASSMATES || "classmate" in n || "school" in n || "alumni" in n || "batch" in n -> Relationship.CLASSMATE
            icon == GroupIcon.COLLEAGUES || "colleague" in n || "work" in n || "coworker" in n || "office" in n || "team" in n -> Relationship.COLLEAGUE
            icon == GroupIcon.FRIENDS || "friend" in n || "buddy" in n || "bestie" in n -> Relationship.FRIEND
            else -> null
        }
    }
}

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
    val relationship: Relationship? = null,
    val availablePlatforms: Set<Platform> = emptySet(),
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
