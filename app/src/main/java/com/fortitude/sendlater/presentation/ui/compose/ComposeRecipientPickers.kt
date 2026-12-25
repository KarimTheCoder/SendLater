package com.fortitude.sendlater.presentation.ui.compose

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.usecase.ResolvedGroupMember
import com.fortitude.sendlater.domain.usecase.SelectedGroupSummary
import com.fortitude.sendlater.presentation.ui.components.PlatformIcon
import com.fortitude.sendlater.presentation.ui.components.platformAccent
import com.fortitude.sendlater.presentation.ui.components.platformName
import com.fortitude.sendlater.presentation.ui.groups.toBadgeColors
import com.fortitude.sendlater.presentation.ui.groups.toVector
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import java.time.Instant

@Composable
fun RecipientPlatformPickerDialog(
    title: String,
    selectedPlatforms: Set<Platform>,
    supportedPlatforms: List<Platform>,
    installedPlatforms: Set<Platform>,
    addressForPlatform: (Platform) -> String?,
    unavailableReason: @Composable (Platform) -> String,
    onTogglePlatform: (Platform) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = stringResource(R.string.compose_pick_platform_title),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column {
                Platform.entries.forEach { platform ->
                    val supported = platform in supportedPlatforms
                    val isSelected = supported && platform in selectedPlatforms
                    val isLastSelected = isSelected && selectedPlatforms.size == 1
                    val canToggle = supported && !isLastSelected
                    val label = platformOptionLabel(
                        platform = platform,
                        isInstalled = platform in installedPlatforms,
                        supported = supported,
                    )
                    val supporting = if (supported) {
                        addressForPlatform(platform).orEmpty()
                    } else {
                        unavailableReason(platform)
                    }
                    val iconTint = if (supported) {
                        platformAccent(platform)
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    }
                    val textColor = if (supported) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    }
                    ListItem(
                        modifier = if (canToggle) {
                            Modifier.clickable { onTogglePlatform(platform) }
                        } else {
                            Modifier
                        },
                        leadingContent = {
                            PlatformIcon(
                                platform = platform,
                                tint = iconTint,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        supportingContent = {
                            Text(
                                text = supporting,
                                color = if (supported) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = null,
                                enabled = canToggle,
                            )
                        },
                    ) {
                        Text(
                            text = label,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.action_done))
            }
        },
    )
}

@Composable
fun GroupMembersReviewDialog(
    summary: SelectedGroupSummary,
    installedPlatforms: Set<Platform>,
    onToggleExcluded: (Long) -> Unit,
    onToggleMemberPlatform: (Long, Platform) -> Unit,
    onRemoveGroup: () -> Unit,
    onDismiss: () -> Unit,
) {
    val group = summary.groupWithMembers.group
    val compatibleMembers = summary.members.filter { it.isCompatible }
    val incompatibleMembers = summary.members.filterNot { it.isCompatible }
    var menuForPersonId by remember { mutableStateOf<Long?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            ) {
                val colors = group.color.toBadgeColors()
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colors.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = group.icon.toVector(),
                        contentDescription = null,
                        tint = colors.content,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(text = group.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                items(
                    items = compatibleMembers,
                    key = { "eligible_${it.person.id}" },
                ) { member ->
                    val canSwitch = member.supportedPlatforms.size > 1
                    ListItem(
                        modifier = Modifier.clickable { onToggleExcluded(member.person.id) },
                        leadingContent = {
                            Checkbox(
                                checked = member.isIncluded,
                                onCheckedChange = { onToggleExcluded(member.person.id) },
                            )
                        },
                        supportingContent = {
                            Text(
                                text = member.recipient?.address.orEmpty(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(
                                        alpha = if (member.isIncluded) 1f else 0.5f,
                                    ),
                                    modifier = if (canSwitch) {
                                        Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { menuForPersonId = member.person.id }
                                    } else {
                                        Modifier
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        member.platforms.forEach { platform ->
                                            PlatformIcon(
                                                platform = platform,
                                                tint = platformAccent(platform),
                                                contentDescription = stringResource(
                                                    R.string.compose_change_platform_cd,
                                                    member.person.displayName,
                                                ),
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        if (canSwitch) {
                                            Icon(
                                                imageVector = Icons.Filled.ArrowDropDown,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                                if (canSwitch) {
                                    DropdownMenu(
                                        expanded = menuForPersonId == member.person.id,
                                        onDismissRequest = { menuForPersonId = null },
                                    ) {
                                        member.supportedPlatforms.forEach { platform ->
                                            val isSelected = platform in member.platforms
                                            val label = platformOptionLabel(
                                                platform = platform,
                                                isInstalled = platform in installedPlatforms,
                                                supported = true,
                                            )
                                            DropdownMenuItem(
                                                text = { Text(label) },
                                                leadingIcon = {
                                                    PlatformIcon(
                                                        platform = platform,
                                                        tint = platformAccent(platform),
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                },
                                                trailingIcon = if (isSelected) {
                                                    {
                                                        Icon(
                                                            imageVector = Icons.Filled.Check,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                } else {
                                                    null
                                                },
                                                onClick = {
                                                    onToggleMemberPlatform(member.person.id, platform)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        },
                    ) {
                        Text(member.person.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (incompatibleMembers.isNotEmpty()) {
                    item("skipped_header") {
                        Spacer(Modifier.height(Dimens.SpaceXs))
                        Text(
                            text = stringResource(R.string.compose_group_skipped_no_method_header),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Dimens.SpaceMd, vertical = Dimens.SpaceXs),
                        )
                    }
                    items(
                        items = incompatibleMembers,
                        key = { "skipped_${it.person.id}" },
                    ) { member ->
                        ListItem {
                            Text(
                                text = member.person.displayName,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onRemoveGroup) {
                Text(stringResource(R.string.compose_group_remove))
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.action_done))
            }
        },
    )
}

@Composable
private fun platformOptionLabel(
    platform: Platform,
    isInstalled: Boolean,
    supported: Boolean,
): String {
    val name = platformName(platform)
    return when {
        platform == Platform.MESSENGER -> "$name (${stringResource(R.string.badge_beta)})"
        supported && !isInstalled -> "$name (${stringResource(R.string.platform_not_installed)})"
        else -> name
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RecipientPlatformPickerDialogPreview() {
    AutoTextTheme(dynamicColor = false) {
        RecipientPlatformPickerDialog(
            title = "Alice",
            selectedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
            supportedPlatforms = listOf(Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS, Platform.TELEGRAM),
            installedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
            addressForPlatform = { "+8801712345678" },
            unavailableReason = { "Requires a username or profile ID" },
            onTogglePlatform = {},
            onDismiss = {},
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun GroupMembersReviewDialogPreview() {
    val now = Instant.parse("2026-12-05T00:00:00Z")
    val family = PeopleGroup(1L, "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = now)
    val mom = Person(1L, "Mom", phoneNumber = "+15551112222", telegramHandle = "@mom", createdAt = now)
    val dad = Person(2L, "Dad", messengerHandle = "dad.fb", createdAt = now)
    val alex = Person(3L, "Alex", createdAt = now)
    AutoTextTheme(dynamicColor = false) {
        GroupMembersReviewDialog(
            summary = SelectedGroupSummary(
                groupWithMembers = GroupWithMembers(family, listOf(mom, dad, alex)),
                members = listOf(
                    ResolvedGroupMember(
                        person = mom,
                        platforms = listOf(Platform.WHATSAPP, Platform.TELEGRAM),
                        supportedPlatforms = listOf(Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS, Platform.TELEGRAM),
                        recipientsByPlatform = mapOf(
                            Platform.WHATSAPP to Recipient("+15551112222", "Mom"),
                            Platform.TELEGRAM to Recipient("@mom", "Mom"),
                        ),
                        isIncluded = true,
                    ),
                    ResolvedGroupMember(
                        person = dad,
                        platforms = listOf(Platform.MESSENGER),
                        supportedPlatforms = listOf(Platform.MESSENGER),
                        recipientsByPlatform = mapOf(Platform.MESSENGER to Recipient("dad.fb", "Dad")),
                        isIncluded = true,
                    ),
                    ResolvedGroupMember(
                        person = alex,
                        platforms = emptyList(),
                        supportedPlatforms = emptyList(),
                        recipientsByPlatform = emptyMap(),
                        isIncluded = false,
                    ),
                ),
                excludedMemberIds = emptySet(),
            ),
            installedPlatforms = setOf(Platform.WHATSAPP, Platform.MESSENGER),
            onToggleExcluded = {},
            onToggleMemberPlatform = { _, _ -> },
            onRemoveGroup = {},
            onDismiss = {},
        )
    }
}
