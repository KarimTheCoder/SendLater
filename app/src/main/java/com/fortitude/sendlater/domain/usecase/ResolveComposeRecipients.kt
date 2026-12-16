package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient

data class SelectedGroupSummary(
    val groupWithMembers: GroupWithMembers,
    val eligibleMembers: List<Person>,
    val incompatibleMembers: List<Person>,
    val excludedMemberIds: Set<Long>,
) {
    val eligibleCount: Int get() = eligibleMembers.size
    val includedCount: Int get() = eligibleMembers.count { it.id !in excludedMemberIds }
    val incompatibleCount: Int get() = incompatibleMembers.size
}

data class ResolvedIndividualRecipient(
    val recipient: Recipient,
    val isCompatible: Boolean,
)

data class ResolvedSelectedPerson(
    val person: Person,
    val recipient: Recipient?,
) {
    val isCompatible: Boolean get() = recipient != null
}

data class ResolvedComposeRecipients(
    val recipients: List<Recipient>,
    val groupSummaries: List<SelectedGroupSummary>,
    val skippedIncompatibleCount: Int,
    val resolvedIndividuals: List<ResolvedIndividualRecipient> = emptyList(),
    val resolvedPeople: List<ResolvedSelectedPerson> = emptyList(),
    val incompatibleDirectCount: Int = 0,
    val totalSkippedCount: Int = skippedIncompatibleCount,
)

/**
 * Expands selected People Groups and linked Saved People alongside individual recipients,
 * validates compatibility for the target platform, and deduplicates by platform target.
 */
class ResolveComposeRecipients(
    private val validateMessage: ValidateMessage = ValidateMessage(),
) {

    operator fun invoke(
        platform: Platform,
        individualRecipients: List<Recipient>,
        selectedGroups: List<GroupWithMembers>,
        excludedMemberIdsByGroup: Map<Long, Set<Long>> = emptyMap(),
        selectedPeople: List<Person> = emptyList(),
    ): ResolvedComposeRecipients {
        val summaries = ArrayList<SelectedGroupSummary>(selectedGroups.size)
        val resolvedIndividuals = ArrayList<ResolvedIndividualRecipient>(individualRecipients.size)
        val resolvedPeople = ArrayList<ResolvedSelectedPerson>(selectedPeople.size)
        val incompatibleDirectKeys = hashSetOf<String>()
        val incompatibleSelectedPersonIds = hashSetOf<Long>()
        val skippedGroupPersonIds = hashSetOf<Long>()
        val expanded = ArrayList<Recipient>(
            individualRecipients.size + selectedPeople.size + selectedGroups.sumOf { it.members.size },
        )
        val seenKeys = hashSetOf<String>()

        fun addIfUnique(recipient: Recipient) {
            val key = recipientDedupKey(recipient)
            if (seenKeys.add(key)) {
                expanded += recipient
            }
        }

        for (recipient in individualRecipients) {
            val compatible = validateMessage.isValidRecipient(platform, recipient)
            resolvedIndividuals += ResolvedIndividualRecipient(recipient, compatible)
            if (compatible) {
                addIfUnique(recipient)
            } else {
                incompatibleDirectKeys += recipientDedupKey(recipient)
            }
        }

        for (person in selectedPeople) {
            val target = person.recipientFor(platform)
            resolvedPeople += ResolvedSelectedPerson(person, target)
            if (target != null) {
                addIfUnique(target)
            } else {
                incompatibleSelectedPersonIds += person.id
            }
        }

        for (groupWithMembers in selectedGroups) {
            val (eligible, incompatible) = groupWithMembers.members.partition { it.supports(platform) }
            val eligibleIds = eligible.mapTo(hashSetOf()) { it.id }
            val excluded = excludedMemberIdsByGroup[groupWithMembers.group.id].orEmpty().intersect(eligibleIds)

            summaries += SelectedGroupSummary(
                groupWithMembers = groupWithMembers,
                eligibleMembers = eligible,
                incompatibleMembers = incompatible,
                excludedMemberIds = excluded,
            )
            incompatible.forEach { skippedGroupPersonIds.add(it.id) }

            for (member in eligible) {
                if (member.id in excluded) continue
                member.recipientFor(platform)?.let(::addIfUnique)
            }
        }

        val incompatibleDirectCount = incompatibleDirectKeys.size + incompatibleSelectedPersonIds.size
        val totalSkippedCount = incompatibleDirectKeys.size + (incompatibleSelectedPersonIds + skippedGroupPersonIds).size

        return ResolvedComposeRecipients(
            recipients = expanded,
            groupSummaries = summaries,
            skippedIncompatibleCount = skippedGroupPersonIds.size,
            resolvedIndividuals = resolvedIndividuals,
            resolvedPeople = resolvedPeople,
            incompatibleDirectCount = incompatibleDirectCount,
            totalSkippedCount = totalSkippedCount,
        )
    }

    /** Picks the best default platform for a set of platform-agnostic selections. */
    fun suggestPlatform(
        installedPlatforms: Set<Platform>,
        individualRecipients: List<Recipient>,
        selectedPeople: List<Person>,
        selectedGroups: List<GroupWithMembers>,
    ): Platform {
        val installedOrdered = Platform.entries.filter { it in installedPlatforms }.ifEmpty { Platform.entries }
        if (individualRecipients.isEmpty() && selectedPeople.isEmpty() && selectedGroups.isEmpty()) {
            return installedOrdered.first()
        }

        fun score(platform: Platform): Int = invoke(
            platform = platform,
            individualRecipients = individualRecipients,
            selectedGroups = selectedGroups,
            selectedPeople = selectedPeople,
        ).recipients.size

        val bestInstalled = installedOrdered.maxByOrNull(::score)
        if (bestInstalled != null && score(bestInstalled) > 0) {
            return bestInstalled
        }

        val bestAny = Platform.entries.maxByOrNull(::score)
        if (bestAny != null && score(bestAny) > 0) {
            return bestAny
        }

        return installedOrdered.first()
    }

    fun recipientDedupKey(recipient: Recipient): String = if (recipient.isPhoneNumber) {
        "phone:${Person.phoneMatchKeyOf(recipient.address) ?: recipient.phoneDigits}"
    } else {
        "handle:${recipient.username.lowercase()}"
    }
}
