package com.envobyte.autotext.domain.usecase

import com.envobyte.autotext.domain.model.GroupWithMembers
import com.envobyte.autotext.domain.model.Person
import com.envobyte.autotext.domain.model.Platform
import com.envobyte.autotext.domain.model.Recipient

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

data class ResolvedComposeRecipients(
    val recipients: List<Recipient>,
    val groupSummaries: List<SelectedGroupSummary>,
    val skippedIncompatibleCount: Int,
)

/** Expands selected People Groups alongside individual recipients and deduplicates by platform target. */
class ResolveComposeRecipients {

    operator fun invoke(
        platform: Platform,
        individualRecipients: List<Recipient>,
        selectedGroups: List<GroupWithMembers>,
        excludedMemberIdsByGroup: Map<Long, Set<Long>> = emptyMap(),
    ): ResolvedComposeRecipients {
        val summaries = ArrayList<SelectedGroupSummary>(selectedGroups.size)
        val skippedPersonIds = hashSetOf<Long>()
        val expanded = ArrayList<Recipient>(individualRecipients.size + selectedGroups.sumOf { it.members.size })
        val seenKeys = hashSetOf<String>()

        fun addIfUnique(recipient: Recipient) {
            val key = recipientDedupKey(recipient)
            if (seenKeys.add(key)) {
                expanded += recipient
            }
        }

        for (recipient in individualRecipients) {
            addIfUnique(recipient)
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
            incompatible.forEach { skippedPersonIds.add(it.id) }

            for (member in eligible) {
                if (member.id in excluded) continue
                member.recipientFor(platform)?.let(::addIfUnique)
            }
        }

        return ResolvedComposeRecipients(
            recipients = expanded,
            groupSummaries = summaries,
            skippedIncompatibleCount = skippedPersonIds.size,
        )
    }

    fun recipientDedupKey(recipient: Recipient): String = if (recipient.isPhoneNumber) {
        "phone:${Person.phoneMatchKeyOf(recipient.address) ?: recipient.phoneDigits}"
    } else {
        "handle:${recipient.username.lowercase()}"
    }
}
