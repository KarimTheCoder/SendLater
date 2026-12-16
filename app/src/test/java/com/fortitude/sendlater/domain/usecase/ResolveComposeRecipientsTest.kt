package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import org.junit.Assert.assertEquals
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

    private val family = PeopleGroup(10L, "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = now)
    private val team = PeopleGroup(11L, "Team", icon = GroupIcon.COLLEAGUES, color = GroupColor.TEAL, createdAt = now)

    @Test
    fun `expands groups for platform, respects exclusions, and tracks unique skipped count`() {
        val result = useCase(
            platform = Platform.WHATSAPP,
            individualRecipients = emptyList(),
            selectedGroups = listOf(
                GroupWithMembers(family, listOf(mom, dad, alex)),
                GroupWithMembers(team, listOf(alex)),
            ),
            excludedMemberIdsByGroup = mapOf(family.id to setOf(dad.id)),
        )

        assertEquals(listOf(Recipient("+8801712345678", "Mom")), result.recipients)
        assertEquals(1, result.skippedIncompatibleCount)
        assertEquals(2, result.groupSummaries[0].eligibleCount)
        assertEquals(1, result.groupSummaries[0].includedCount)
        assertEquals(1, result.groupSummaries[0].incompatibleCount)
    }

    @Test
    fun `deduplicates across phone formats and handles case-insensitively`() {
        val whatsappResolved = useCase(
            platform = Platform.WHATSAPP,
            individualRecipients = listOf(Recipient("01712-345-678", "Mom Local")),
            selectedGroups = listOf(GroupWithMembers(family, listOf(mom, dad))),
        )
        assertEquals(
            listOf(Recipient("01712-345-678", "Mom Local"), Recipient("01799998888", "Dad")),
            whatsappResolved.recipients,
        )

        val telegramResolved = useCase(
            platform = Platform.TELEGRAM,
            individualRecipients = listOf(Recipient("@DAD_TG")),
            selectedGroups = listOf(GroupWithMembers(family, listOf(mom, dad, alex))),
        )
        assertEquals(
            listOf(
                Recipient("@DAD_TG"),
                Recipient("+8801712345678", "Mom"),
                Recipient("@alex_dev", "Alex"),
            ),
            telegramResolved.recipients,
        )

        val messengerResolved = useCase(
            platform = Platform.MESSENGER,
            individualRecipients = listOf(Recipient("ALEX.FB")),
            selectedGroups = listOf(GroupWithMembers(family, listOf(mom, dad, alex))),
        )
        assertEquals(listOf(Recipient("ALEX.FB"), Recipient("dad.fb", "Dad")), messengerResolved.recipients)
        assertEquals(1, messengerResolved.skippedIncompatibleCount)
    }

    @Test
    fun `selectedPeople resolves per platform and reports incompatible individuals and people`() {
        val whatsapp = useCase(
            platform = Platform.WHATSAPP,
            individualRecipients = listOf(Recipient("@alex_dev"), Recipient("+15550001111")),
            selectedGroups = emptyList(),
            selectedPeople = listOf(mom, dad, alex),
        )
        assertEquals(
            listOf(
                Recipient("+15550001111"),
                Recipient("+8801712345678", "Mom"),
                Recipient("01799998888", "Dad"),
            ),
            whatsapp.recipients,
        )
        assertEquals(2, whatsapp.incompatibleDirectCount)
        assertEquals(2, whatsapp.totalSkippedCount)
        assertEquals(listOf(false, true), whatsapp.resolvedIndividuals.map { it.isCompatible })
        assertEquals(listOf(true, true, false), whatsapp.resolvedPeople.map { it.isCompatible })

        val telegram = useCase(
            platform = Platform.TELEGRAM,
            individualRecipients = listOf(Recipient("@alex_dev")),
            selectedGroups = emptyList(),
            selectedPeople = listOf(dad, alex),
        )
        assertEquals(
            listOf(Recipient("@alex_dev"), Recipient("@dad_tg", "Dad")),
            telegram.recipients,
        )
        assertEquals(0, telegram.incompatibleDirectCount)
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
