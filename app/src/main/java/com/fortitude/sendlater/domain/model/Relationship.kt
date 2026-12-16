package com.fortitude.sendlater.domain.model

enum class Relationship {
    PARTNER,
    PARENT,
    SIBLING,
    FAMILY,
    FRIEND,
    COLLEAGUE,
    CLASSMATE,
    BOSS,
    ;

    val suggestedGroupPreset: GroupPreset
        get() = when (this) {
            PARTNER, PARENT, SIBLING, FAMILY -> GroupPresets.defaults.first { it.name == "Family" }
            COLLEAGUE, BOSS -> GroupPresets.defaults.first { it.name == "Colleagues" }
            FRIEND -> GroupPresets.defaults.first { it.name == "Friends" }
            CLASSMATE -> GroupPresets.defaults.first { it.name == "Classmates" }
        }

    val defaultTemplateTone: TemplateTone
        get() = when (this) {
            BOSS, COLLEAGUE -> TemplateTone.FORMAL
            PARTNER, PARENT, SIBLING, FAMILY, FRIEND, CLASSMATE -> TemplateTone.WARM
        }
}

enum class RelationshipConfidence {
    HIGH,
    LOW,
}

enum class RelationshipSource {
    MANUAL,
    PEOPLE_GROUP,
    CONTACTS_RELATION,
    CALENDAR_CUE,
    CONTACT_NAME,
    ;

    val detectionPriority: Int
        get() = when (this) {
            MANUAL -> 5
            PEOPLE_GROUP -> 4
            CONTACTS_RELATION -> 3
            CALENDAR_CUE -> 2
            CONTACT_NAME -> 1
        }
}

data class DetectedRelationship(
    val relationship: Relationship,
    val source: RelationshipSource,
    val confidence: RelationshipConfidence,
)

/** Explicit per-person relationship override; [relationship] = null explicitly clears any inferred label. */
data class RelationshipOverride(
    val personKey: String,
    val relationship: Relationship?,
)

data class GroupSuggestion(
    val suggestionKey: String,
    val personKey: String,
    val displayName: String,
    val phoneNumber: String?,
    val existingPersonId: Long?,
    val relationship: Relationship,
    val targetPreset: GroupPreset,
    val existingGroupId: Long?,
)
