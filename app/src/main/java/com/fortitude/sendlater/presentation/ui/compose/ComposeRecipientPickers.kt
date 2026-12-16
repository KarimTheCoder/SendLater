package com.fortitude.sendlater.presentation.ui.compose

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.fortitude.sendlater.domain.usecase.SelectedGroupSummary
import com.fortitude.sendlater.presentation.ui.components.platformName
import com.fortitude.sendlater.presentation.ui.groups.toBadgeColors
import com.fortitude.sendlater.presentation.ui.groups.toVector
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import java.time.Instant

@Composable
fun GroupMembersReviewDialog(
    platform: Platform,
    summary: SelectedGroupSummary,
    onToggleExcluded: (Long) -> Unit,
    onRemoveGroup: () -> Unit,
    onDismiss: () -> Unit,
) {
    val group = summary.groupWithMembers.group
    val platformLabel = platformName(platform)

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
                    items = summary.eligibleMembers,
                    key = { "eligible_${it.id}" },
                ) { person ->
                    val included = person.id !in summary.excludedMemberIds
                    val address = person.recipientFor(platform)?.address.orEmpty()
                    ListItem(
                        modifier = Modifier.clickable { onToggleExcluded(person.id) },
                        leadingContent = {
                            Checkbox(
                                checked = included,
                                onCheckedChange = { onToggleExcluded(person.id) },
                            )
                        },
                        supportingContent = {
                            Text(address, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                    ) {
                        Text(person.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (summary.incompatibleMembers.isNotEmpty()) {
                    item("skipped_header") {
                        Spacer(Modifier.height(Dimens.SpaceXs))
                        Text(
                            text = stringResource(R.string.compose_group_skipped_header, platformLabel),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Dimens.SpaceMd, vertical = Dimens.SpaceXs),
                        )
                    }
                    items(
                        items = summary.incompatibleMembers,
                        key = { "skipped_${it.id}" },
                    ) { person ->
                        ListItem {
                            Text(
                                text = person.displayName,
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

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun GroupMembersReviewDialogPreview() {
    val now = Instant.parse("2026-12-05T00:00:00Z")
    val family = PeopleGroup(1L, "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = now)
    val mom = Person(1L, "Mom", phoneNumber = "+15551112222", createdAt = now)
    val dad = Person(2L, "Dad", phoneNumber = "+15553334444", createdAt = now)
    val alex = Person(3L, "Alex", messengerHandle = "alex.fb", createdAt = now)
    AutoTextTheme(dynamicColor = false) {
        GroupMembersReviewDialog(
            platform = Platform.WHATSAPP,
            summary = SelectedGroupSummary(
                groupWithMembers = GroupWithMembers(family, listOf(mom, dad, alex)),
                eligibleMembers = listOf(mom, dad),
                incompatibleMembers = listOf(alex),
                excludedMemberIds = setOf(2L),
            ),
            onToggleExcluded = {},
            onRemoveGroup = {},
            onDismiss = {},
        )
    }
}
