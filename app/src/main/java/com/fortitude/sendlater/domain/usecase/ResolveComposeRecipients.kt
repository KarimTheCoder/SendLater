package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient

data class ResolvedGroupMember(
    val person: Person,
    val platforms: List<Platform>,
    val supportedPlatforms: List<Platform>,
    val recipientsByPlatform: Map<Platform, Recipient>,
    val isIncluded: Boolean,
) {
    val platform: Platform get() = platforms.firstOrNull() ?: Platform.WHATSAPP
    val recipient: Recipient? get() = platforms.firstOrNull()?.let { recipientsByPlatform[it] }
    val isCompatible: Boolean get() = recipientsByPlatform.isNotEmpty()
}

data class SelectedGroupSummary(
    val groupWithMembers: GroupWithMembers,
    val members: List<ResolvedGroupMember>,
    val excludedMemberIds: Set<Long>,
) {
    val eligibleMembers: List<Person> get() = members.filter { it.isCompatible }.map { it.person }
    val incompatibleMembers: List<Person> get() = members.filterNot { it.isCompatible }.map { it.person }
    val eligibleCount: Int get() = members.count { it.isCompatible }
    val includedCount: Int get() = members.count { it.isIncluded }
    val incompatibleCount: Int get() = members.count { !it.isCompatible }
    val activePlatforms: List<Platform>
        get() {
            val used = members.filter { it.isIncluded }.flatMapTo(hashSetOf()) { it.platforms }
            return Platform.entries.filter { it in used }
        }
}

data class ResolvedIndividualRecipient(
    val recipient: Recipient,
    val platforms: List<Platform>,
    val supportedPlatforms: List<Platform>,
    val isCompatible: Boolean,
) {
    val platform: Platform get() = platforms.firstOrNull() ?: Platform.WHATSAPP
}

data class ResolvedSelectedPerson(
    val person: Person,
    val platforms: List<Platform>,
    val supportedPlatforms: List<Platform>,
    val recipientsByPlatform: Map<Platform, Recipient>,
) {
    val platform: Platform get() = platforms.firstOrNull() ?: Platform.WHATSAPP
    val recipient: Recipient? get() = platforms.firstOrNull()?.let { recipientsByPlatform[it] }
    val isCompatible: Boolean get() = recipientsByPlatform.isNotEmpty()
}

data class ResolvedComposeRecipients(
    val recipientsByPlatform: Map<Platform, List<Recipient>>,
    val groupSummaries: List<SelectedGroupSummary>,
    val skippedIncompatibleCount: Int,
    val resolvedIndividuals: List<ResolvedIndividualRecipient> = emptyList(),
    val resolvedPeople: List<ResolvedSelectedPerson> = emptyList(),
    val incompatibleDirectCount: Int = 0,
    val totalSkippedCount: Int = skippedIncompatibleCount,
) {
    val recipients: List<Recipient> get() = recipientsByPlatform.values.flatten()
    val totalRecipientCount: Int get() = recipientsByPlatform.values.sumOf { it.size }
    val activePlatforms: List<Platform> get() = Platform.entries.filter { it in recipientsByPlatform }
}

/**
 * Expands selected People Groups and linked Saved People alongside individual recipients,
 * resolves each entry to one or more target [Platform]s, validates compatibility, and deduplicates
 * per platform target.
 */
class ResolveComposeRecipients(
    private val validateMessage: ValidateMessage = ValidateMessage(),
) {

    operator fun invoke(
        installedPlatforms: Set<Platform>,
        individualRecipients: List<Recipient>,
        selectedGroups: List<GroupWithMembers>,
        excludedMemberIdsByGroup: Map<Long, Set<Long>> = emptyMap(),
        selectedPeople: List<Person> = emptyList(),
        individualPlatforms: Map<String, Set<Platform>> = emptyMap(),
        personPlatforms: Map<Long, Set<Platform>> = emptyMap(),
        groupPlatforms: Map<Long, Set<Platform>> = emptyMap(),
        fallbackPlatform: Platform = Platform.entries.firstOrNull { it in installedPlatforms } ?: Platform.WHATSAPP,
    ): ResolvedComposeRecipients {
        val summaries = ArrayList<SelectedGroupSummary>(selectedGroups.size)
        val resolvedIndividuals = ArrayList<ResolvedIndividualRecipient>(individualRecipients.size)
        val resolvedPeople = ArrayList<ResolvedSelectedPerson>(selectedPeople.size)
        val incompatibleDirectKeys = hashSetOf<String>()
        val incompatibleSelectedPersonIds = hashSetOf<Long>()
        val skippedGroupPersonIds = hashSetOf<Long>()
        val buckets = HashMap<Platform, MutableList<Recipient>>()
        val seenKeys = hashSetOf<String>()

        fun addIfUnique(platform: Platform, recipient: Recipient) {
            val key = "${platform.name}:${recipientDedupKey(recipient)}"
            if (seenKeys.add(key)) {
                buckets.getOrPut(platform) { mutableListOf() } += recipient
            }
        }

        for (recipient in individualRecipients) {
            val key = recipientDedupKey(recipient)
            val supported = supportedPlatformsFor(recipient)
            val chosen = individualPlatforms[key].orEmpty().filter { it in supported }
            val resolvedPlatforms = when {
                chosen.isNotEmpty() -> Platform.entries.filter { it in chosen }
                supported.isNotEmpty() -> listOf(defaultPlatformFor(supported, installedPlatforms, fallbackPlatform))
                else -> emptyList()
            }
            val compatible = supported.isNotEmpty()
            resolvedIndividuals += ResolvedIndividualRecipient(
                recipient = recipient,
                platforms = resolvedPlatforms,
                supportedPlatforms = supported,
                isCompatible = compatible,
            )
            if (compatible) {
                resolvedPlatforms.forEach { platform -> addIfUnique(platform, recipient) }
            } else {
                incompatibleDirectKeys += key
            }
        }

        for (person in selectedPeople) {
            val supported = supportedPlatformsFor(person)
            val chosen = personPlatforms[person.id].orEmpty().filter { it in supported }
            val resolvedPlatforms = when {
                chosen.isNotEmpty() -> Platform.entries.filter { it in chosen }
                supported.isNotEmpty() -> listOf(defaultPlatformFor(supported, installedPlatforms, fallbackPlatform))
                else -> emptyList()
            }
            val targets = LinkedHashMap<Platform, Recipient>()
            for (platform in resolvedPlatforms) {
                person.recipientFor(platform)?.let { targets[platform] = it }
            }
            resolvedPeople += ResolvedSelectedPerson(
                person = person,
                platforms = targets.keys.toList(),
                supportedPlatforms = supported,
                recipientsByPlatform = targets,
            )
            if (targets.isNotEmpty()) {
                targets.forEach { (platform, target) -> addIfUnique(platform, target) }
            } else {
                incompatibleSelectedPersonIds += person.id
            }
        }

        val standalonePersonIds = selectedPeople.mapTo(hashSetOf()) { it.id }

        for (groupWithMembers in selectedGroups) {
            val excluded = excludedMemberIdsByGroup[groupWithMembers.group.id].orEmpty()
            val groupWanted = groupPlatforms[groupWithMembers.group.id]?.takeIf { it.isNotEmpty() }
            val resolvedMembers = ArrayList<ResolvedGroupMember>(groupWithMembers.members.size)
            val compatibleIds = hashSetOf<Long>()

            for (member in groupWithMembers.members) {
                val supported = supportedPlatformsFor(member)
                val memberOverride = personPlatforms[member.id]?.takeIf { it.isNotEmpty() }
                val resolvedPlatforms = if (groupWanted != null) {
                    if (member.id !in standalonePersonIds && memberOverride != null) {
                        Platform.entries.filter { it in memberOverride && it in supported }
                    } else {
                        Platform.entries.filter { it in groupWanted && it in supported }
                    }
                } else {
                    val chosen = memberOverride.orEmpty().filter { it in supported }
                    when {
                        chosen.isNotEmpty() -> Platform.entries.filter { it in chosen }
                        supported.isNotEmpty() -> listOf(defaultPlatformFor(supported, installedPlatforms, fallbackPlatform))
                        else -> emptyList()
                    }
                }
                val targets = LinkedHashMap<Platform, Recipient>()
                for (platform in resolvedPlatforms) {
                    member.recipientFor(platform)?.let { targets[platform] = it }
                }
                val isIncluded = targets.isNotEmpty() && member.id !in excluded
                resolvedMembers += ResolvedGroupMember(
                    person = member,
                    platforms = targets.keys.toList(),
                    supportedPlatforms = supported,
                    recipientsByPlatform = targets,
                    isIncluded = isIncluded,
                )
                if (targets.isNotEmpty()) {
                    compatibleIds += member.id
                    if (isIncluded) {
                        targets.forEach { (platform, target) -> addIfUnique(platform, target) }
                    }
                } else {
                    skippedGroupPersonIds += member.id
                }
            }

            summaries += SelectedGroupSummary(
                groupWithMembers = groupWithMembers,
                members = resolvedMembers,
                excludedMemberIds = excluded.intersect(compatibleIds),
            )
        }

        val orderedBuckets = LinkedHashMap<Platform, List<Recipient>>()
        for (platform in Platform.entries) {
            val list = buckets[platform]
            if (!list.isNullOrEmpty()) {
                orderedBuckets[platform] = list
            }
        }

        val incompatibleDirectCount = incompatibleDirectKeys.size + incompatibleSelectedPersonIds.size
        val totalSkippedCount = incompatibleDirectKeys.size + (incompatibleSelectedPersonIds + skippedGroupPersonIds).size

        return ResolvedComposeRecipients(
            recipientsByPlatform = orderedBuckets,
            groupSummaries = summaries,
            skippedIncompatibleCount = skippedGroupPersonIds.size,
            resolvedIndividuals = resolvedIndividuals,
            resolvedPeople = resolvedPeople,
            incompatibleDirectCount = incompatibleDirectCount,
            totalSkippedCount = totalSkippedCount,
        )
    }

    fun supportedPlatformsFor(recipient: Recipient): List<Platform> =
        Platform.entries.filter { validateMessage.isValidRecipient(it, recipient) }

    fun supportedPlatformsFor(person: Person): List<Platform> =
        Platform.entries.filter { person.supports(it) }

    fun defaultPlatformFor(
        supported: List<Platform>,
        installedPlatforms: Set<Platform>,
        fallback: Platform = Platform.entries.firstOrNull { it in installedPlatforms } ?: Platform.WHATSAPP,
    ): Platform =
        supported.firstOrNull { it in installedPlatforms } ?: supported.firstOrNull() ?: fallback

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

        fun score(platform: Platform): Int {
            var count = 0
            count += individualRecipients.count { validateMessage.isValidRecipient(platform, it) }
            count += selectedPeople.count { it.supports(platform) }
            count += selectedGroups.sumOf { g -> g.members.count { it.supports(platform) } }
            return count
        }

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
