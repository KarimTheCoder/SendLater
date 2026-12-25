package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ResolveComposeRecipientsTest {

    private val useCase = ResolveComposeRecipients()
    private val now = Instant.parse("2026-12-05T00:00:00Z")

    private val mom = Person(
        id = 1L,
        displayName = "Mom",
        phoneNumber = "+8801712345678",
        createdAt = now,
    )
    private val dad = Person(
        id = 2L,
        displayName = "Dad",
        phoneNumber = "01799998888",
        telegramHandle = "dad_tg",
        messengerHandle = "dad.fb",
        createdAt = now,
    )
    private val alex = Person(
        id = 3L,
        displayName = "Alex",
        telegramHandle = "@alex_dev",
        messengerHandle = "alex.fb",
        createdAt = now,
    )
    private val emptyPerson = Person(
        id = 4L,
        displayName = "Empty",
        createdAt = now,
    )

    private val family = PeopleGroup(10L, "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = now)
    private val team = PeopleGroup(11L, "Team", icon = GroupIcon.COLLEAGUES, color = GroupColor.TEAL, createdAt = now)

    @Test
    fun `resolves default platforms from installedPlatforms and splits mixed group cleanly`() {
        val result = useCase(
            installedPlatforms = setOf(Platform.WHATSAPP, Platform.MESSENGER),
            individualRecipients = listOf(Recipient("+8801712345678", "Mom Local")),
            selectedGroups = listOf(
                GroupWithMembers(family, listOf(mom, dad, alex, emptyPerson)),
                GroupWithMembers(team, listOf(emptyPerson)),
            ),
            excludedMemberIdsByGroup = mapOf(family.id to setOf(dad.id)),
        )

        // Mom defaults to WHATSAPP (deduplicated with Mom Local); Alex defaults to MESSENGER (installed); Dad excluded; Empty skipped.
        assertEquals(listOf(Platform.WHATSAPP, Platform.MESSENGER), result.activePlatforms)
        assertEquals(
            listOf(Recipient("+8801712345678", "Mom Local")),
            result.recipientsByPlatform[Platform.WHATSAPP],
        )
        assertEquals(
            listOf(Recipient("alex.fb", "Alex")),
            result.recipientsByPlatform[Platform.MESSENGER],
        )
        assertEquals(2, result.totalRecipientCount)
        assertEquals(1, result.skippedIncompatibleCount)
        assertEquals(listOf(Platform.WHATSAPP, Platform.MESSENGER), result.groupSummaries[0].activePlatforms)
        assertEquals(3, result.groupSummaries[0].eligibleCount)
        assertEquals(2, result.groupSummaries[0].includedCount)
        assertEquals(1, result.groupSummaries[0].incompatibleCount)
    }

    @Test
    fun `respects explicit individualPlatforms and personPlatforms overrides and deduplicates per platform`() {
        val momKey = useCase.recipientDedupKey(Recipient("01712-345-678", "Mom Local"))
        val result = useCase(
            installedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
            individualRecipients = listOf(
                Recipient("01712-345-678", "Mom Local"),
                Recipient("+15550001111", "Friend"),
            ),
            selectedGroups = listOf(GroupWithMembers(family, listOf(mom, dad, alex))),
            individualPlatforms = mapOf(momKey to setOf(Platform.TELEGRAM)),
            personPlatforms = mapOf(
                dad.id to setOf(Platform.MESSENGER),
                alex.id to setOf(Platform.TELEGRAM),
            ),
        )

        assertEquals(listOf(Platform.WHATSAPP, Platform.TELEGRAM, Platform.MESSENGER), result.activePlatforms)
        // Mom appears in both WhatsApp (from group default) and Telegram (from direct override).
        assertEquals(
            listOf(Recipient("+15550001111", "Friend"), Recipient("+8801712345678", "Mom")),
            result.recipientsByPlatform[Platform.WHATSAPP],
        )
        assertEquals(
            listOf(Recipient("01712-345-678", "Mom Local"), Recipient("@alex_dev", "Alex")),
            result.recipientsByPlatform[Platform.TELEGRAM],
        )
        assertEquals(
            listOf(Recipient("dad.fb", "Dad")),
            result.recipientsByPlatform[Platform.MESSENGER],
        )
        assertEquals(0, result.totalSkippedCount)
    }

    @Test
    fun `deduplicates handle and phone targets within the same platform`() {
        val result = useCase(
            installedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
            individualRecipients = listOf(
                Recipient("01712-345-678", "Mom Local"),
                Recipient("@ALEX_DEV"),
            ),
            selectedGroups = listOf(GroupWithMembers(family, listOf(mom, alex))),
        )

        assertEquals(listOf(Recipient("01712-345-678", "Mom Local")), result.recipientsByPlatform[Platform.WHATSAPP])
        assertEquals(listOf(Recipient("@ALEX_DEV")), result.recipientsByPlatform[Platform.TELEGRAM])
        assertEquals(2, result.totalRecipientCount)
    }

    @Test
    fun `reports recipients and people with zero supported platforms as incompatible`() {
        val result = useCase(
            installedPlatforms = setOf(Platform.WHATSAPP),
            individualRecipients = listOf(Recipient("!!", "Bad"), Recipient("+15550001111", "Good")),
            selectedGroups = emptyList(),
            selectedPeople = listOf(emptyPerson, alex),
        )

        assertEquals(listOf(false, true), result.resolvedIndividuals.map { it.isCompatible })
        assertEquals(listOf(false, true), result.resolvedPeople.map { it.isCompatible })
        assertEquals(2, result.incompatibleDirectCount)
        assertEquals(2, result.totalSkippedCount)
        assertFalse(result.resolvedIndividuals.first().isCompatible)
        assertTrue(result.resolvedPeople.last().isCompatible)
        assertEquals(Platform.TELEGRAM, result.resolvedPeople.last().platform)
    }

    @Test
    fun `supports selecting same person and direct recipient on multiple platforms`() {
        val friend = Recipient("+15550001111", "Friend")
        val friendKey = useCase.recipientDedupKey(friend)
        val result = useCase(
            installedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
            individualRecipients = listOf(friend),
            selectedGroups = emptyList(),
            selectedPeople = listOf(dad),
            individualPlatforms = mapOf(friendKey to setOf(Platform.WHATSAPP, Platform.TELEGRAM)),
            personPlatforms = mapOf(dad.id to setOf(Platform.WHATSAPP, Platform.MESSENGER)),
        )

        assertEquals(listOf(Platform.WHATSAPP, Platform.TELEGRAM, Platform.MESSENGER), result.activePlatforms)
        assertEquals(listOf(Platform.WHATSAPP, Platform.TELEGRAM), result.resolvedIndividuals.single().platforms)
        assertEquals(listOf(Platform.WHATSAPP, Platform.MESSENGER), result.resolvedPeople.single().platforms)
        assertEquals(4, result.totalRecipientCount)
    }

    @Test
    fun `groupPlatforms scopes members to chosen platforms and skips unsupported members`() {
        val result = useCase(
            installedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM, Platform.MESSENGER),
            individualRecipients = emptyList(),
            selectedGroups = listOf(GroupWithMembers(family, listOf(mom, dad, alex))),
            groupPlatforms = mapOf(family.id to setOf(Platform.WHATSAPP, Platform.MESSENGER)),
        )

        // Mom supports WA only, Dad supports both WA and MS, Alex supports MS only.
        assertEquals(listOf(Platform.WHATSAPP, Platform.MESSENGER), result.activePlatforms)
        assertEquals(listOf(mom.recipientFor(Platform.WHATSAPP), dad.recipientFor(Platform.WHATSAPP)), result.recipientsByPlatform[Platform.WHATSAPP])
        assertEquals(listOf(dad.recipientFor(Platform.MESSENGER), alex.recipientFor(Platform.MESSENGER)), result.recipientsByPlatform[Platform.MESSENGER])
        assertEquals(4, result.totalRecipientCount)

        // Scoping group strictly to WhatsApp skips Messenger/Telegram-only Alex.
        val waOnly = useCase(
            installedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM, Platform.MESSENGER),
            individualRecipients = emptyList(),
            selectedGroups = listOf(GroupWithMembers(family, listOf(mom, dad, alex))),
            groupPlatforms = mapOf(family.id to setOf(Platform.WHATSAPP)),
        )
        assertEquals(listOf(Platform.WHATSAPP), waOnly.activePlatforms)
        assertEquals(2, waOnly.groupSummaries.single().includedCount)
        assertEquals(1, waOnly.skippedIncompatibleCount)
    }

    @Test
    fun `suggestPlatform picks best matching installed platform or falls back to compatible uninstalled`() {
        assertEquals(
            Platform.WHATSAPP,
            useCase.suggestPlatform(
                installedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
                individualRecipients = listOf(Recipient("+15551234567")),
                selectedPeople = emptyList(),
                selectedGroups = emptyList(),
            ),
        )
        assertEquals(
            Platform.TELEGRAM,
            useCase.suggestPlatform(
                installedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
                individualRecipients = listOf(Recipient("@alice_dev")),
                selectedPeople = emptyList(),
                selectedGroups = emptyList(),
            ),
        )
        val messengerOnly = Person(9L, "OnlyFB", messengerHandle = "only.fb", createdAt = now)
        assertEquals(
            Platform.MESSENGER,
            useCase.suggestPlatform(
                installedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
                individualRecipients = emptyList(),
                selectedPeople = listOf(messengerOnly),
                selectedGroups = emptyList(),
            ),
        )
    }
}
