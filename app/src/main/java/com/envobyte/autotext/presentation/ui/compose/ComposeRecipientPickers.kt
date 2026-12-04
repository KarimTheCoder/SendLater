package com.envobyte.autotext.presentation.ui.compose

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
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
import com.envobyte.autotext.R
import com.envobyte.autotext.domain.model.DeviceContactCandidate
import com.envobyte.autotext.domain.model.GroupColor
import com.envobyte.autotext.domain.model.GroupIcon
import com.envobyte.autotext.domain.model.GroupWithMembers
import com.envobyte.autotext.domain.model.PeopleGroup
import com.envobyte.autotext.domain.model.Person
import com.envobyte.autotext.domain.model.Platform
import com.envobyte.autotext.domain.model.Recipient
import com.envobyte.autotext.domain.usecase.SelectedGroupSummary
import com.envobyte.autotext.presentation.ui.components.platformName
import com.envobyte.autotext.presentation.ui.components.relationshipLabel
import com.envobyte.autotext.presentation.ui.groups.toBadgeColors
import com.envobyte.autotext.presentation.ui.groups.toVector
import com.envobyte.autotext.presentation.ui.theme.AutoTextTheme
import com.envobyte.autotext.presentation.ui.theme.Dimens
import java.time.Instant

@Composable
fun ComposeContactPickerDialog(
    platform: Platform,
    activeTab: ComposeContactPickerTab,
    hasContactsPermission: Boolean,
    isLoadingContacts: Boolean,
    deviceContacts: List<DeviceContactCandidate>,
    savedPeople: List<Person>,
    existingDedupKeys: Set<String>,
    dedupKeyForRecipient: (Recipient) -> String,
    onSelectTab: (ComposeContactPickerTab) -> Unit,
    onRequestContactsPermission: () -> Unit,
    onPickSingleSystemContact: () -> Unit,
    onAddRecipients: (List<Recipient>) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedByKey by remember { mutableStateOf<Map<String, Recipient>>(emptyMap()) }
    val platformLabel = platformName(platform)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.compose_contacts_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            ) {
                val selectedIndex = if (activeTab == ComposeContactPickerTab.CONTACTS) 0 else 1
                PrimaryTabRow(selectedTabIndex = selectedIndex) {
                    Tab(
                        selected = activeTab == ComposeContactPickerTab.CONTACTS,
                        onClick = { onSelectTab(ComposeContactPickerTab.CONTACTS) },
                        text = { Text(stringResource(R.string.picker_tab_contacts)) },
                    )
                    Tab(
                        selected = activeTab == ComposeContactPickerTab.SAVED_PEOPLE,
                        onClick = { onSelectTab(ComposeContactPickerTab.SAVED_PEOPLE) },
                        text = { Text(stringResource(R.string.picker_tab_saved)) },
                    )
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.picker_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                val trimmedQuery = query.trim()
                if (activeTab == ComposeContactPickerTab.CONTACTS) {
                    ContactsTabBody(
                        platform = platform,
                        hasContactsPermission = hasContactsPermission,
                        isLoadingContacts = isLoadingContacts,
                        deviceContacts = deviceContacts,
                        query = trimmedQuery,
                        existingDedupKeys = existingDedupKeys,
                        selectedByKey = selectedByKey,
                        dedupKeyForRecipient = dedupKeyForRecipient,
                        onToggleRecipient = { key, recipient ->
                            selectedByKey = if (key in selectedByKey) {
                                selectedByKey - key
                            } else {
                                selectedByKey + (key to recipient)
                            }
                        },
                        onSwitchToSaved = { onSelectTab(ComposeContactPickerTab.SAVED_PEOPLE) },
                        onRequestContactsPermission = onRequestContactsPermission,
                        onPickSingleSystemContact = onPickSingleSystemContact,
                    )
                } else {
                    SavedPeopleTabBody(
                        platform = platform,
                        platformLabel = platformLabel,
                        savedPeople = savedPeople,
                        query = trimmedQuery,
                        existingDedupKeys = existingDedupKeys,
                        selectedByKey = selectedByKey,
                        dedupKeyForRecipient = dedupKeyForRecipient,
                        onToggleRecipient = { key, recipient ->
                            selectedByKey = if (key in selectedByKey) {
                                selectedByKey - key
                            } else {
                                selectedByKey + (key to recipient)
                            }
                        },
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { onAddRecipients(selectedByKey.values.toList()) },
                enabled = selectedByKey.isNotEmpty(),
            ) {
                Text(stringResource(R.string.picker_add_selected, selectedByKey.size))
            }
        },
    )
}

@Composable
private fun ContactsTabBody(
    platform: Platform,
    hasContactsPermission: Boolean,
    isLoadingContacts: Boolean,
    deviceContacts: List<DeviceContactCandidate>,
    query: String,
    existingDedupKeys: Set<String>,
    selectedByKey: Map<String, Recipient>,
    dedupKeyForRecipient: (Recipient) -> String,
    onToggleRecipient: (String, Recipient) -> Unit,
    onSwitchToSaved: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onPickSingleSystemContact: () -> Unit,
) {
    if (!platform.acceptsPhoneNumbers) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Text(
                text = stringResource(R.string.compose_contacts_messenger_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onSwitchToSaved, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.compose_contacts_switch_saved))
            }
        }
        return
    }

    if (!hasContactsPermission) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.SpaceSm),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Text(
                text = stringResource(R.string.picker_contacts_permission_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onRequestContactsPermission, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.calendar_connect_contacts_only))
            }
            OutlinedButton(onClick = onPickSingleSystemContact, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.picker_pick_single_contact))
            }
        }
        return
    }

    if (isLoadingContacts) {
        Box(
            modifier = Modifier.fillMaxWidth().height(160.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val filtered = remember(deviceContacts, query) {
        if (query.isEmpty()) {
            deviceContacts
        } else {
            deviceContacts.filter {
                it.displayName.contains(query, ignoreCase = true) ||
                    it.phoneNumber.contains(query, ignoreCase = true)
            }
        }
    }
    if (filtered.isEmpty()) {
        Text(
            text = stringResource(R.string.picker_contacts_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = Dimens.SpaceMd),
        )
        return
    }

    LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
        items(
            items = filtered,
            key = { "${it.contactId}:${it.phoneNumber}" },
        ) { candidate ->
            val recipient = Recipient(address = candidate.phoneNumber, displayName = candidate.displayName)
            val key = dedupKeyForRecipient(recipient)
            val alreadyAdded = key in existingDedupKeys
            val checked = alreadyAdded || key in selectedByKey
            val subText = listOfNotNull(
                candidate.phoneNumber,
                candidate.label,
                if (alreadyAdded) stringResource(R.string.compose_already_added) else null,
            ).joinToString(" · ")
            ListItem(
                modifier = Modifier.clickable(enabled = !alreadyAdded) {
                    onToggleRecipient(key, recipient)
                },
                leadingContent = {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = if (alreadyAdded) null else { _ -> onToggleRecipient(key, recipient) },
                        enabled = !alreadyAdded,
                    )
                },
                supportingContent = {
                    Text(subText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
            ) {
                Text(candidate.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SavedPeopleTabBody(
    platform: Platform,
    platformLabel: String,
    savedPeople: List<Person>,
    query: String,
    existingDedupKeys: Set<String>,
    selectedByKey: Map<String, Recipient>,
    dedupKeyForRecipient: (Recipient) -> String,
    onToggleRecipient: (String, Recipient) -> Unit,
) {
    val compatible = remember(savedPeople, platform, query) {
        savedPeople.mapNotNull { person ->
            val recipient = person.recipientFor(platform) ?: return@mapNotNull null
            val matches = query.isEmpty() ||
                person.displayName.contains(query, ignoreCase = true) ||
                recipient.address.contains(query, ignoreCase = true)
            if (matches) person to recipient else null
        }
    }
    if (compatible.isEmpty()) {
        Text(
            text = stringResource(R.string.compose_saved_empty_for_platform, platformLabel),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = Dimens.SpaceMd),
        )
        return
    }

    LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
        items(
            items = compatible,
            key = { it.first.id },
        ) { (person, recipient) ->
            val key = dedupKeyForRecipient(recipient)
            val alreadyAdded = key in existingDedupKeys
            val checked = alreadyAdded || key in selectedByKey
            val relText = person.relationship?.let { relationshipLabel(it) }
            val subText = listOfNotNull(
                recipient.address,
                relText,
                if (alreadyAdded) stringResource(R.string.compose_already_added) else null,
            ).joinToString(" · ")
            ListItem(
                modifier = Modifier.clickable(enabled = !alreadyAdded) {
                    onToggleRecipient(key, recipient)
                },
                leadingContent = {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = if (alreadyAdded) null else { _ -> onToggleRecipient(key, recipient) },
                        enabled = !alreadyAdded,
                    )
                },
                supportingContent = {
                    Text(subText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
            ) {
                Text(person.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun ComposeGroupPickerDialog(
    platform: Platform,
    availableGroups: List<GroupWithMembers>,
    initialSelectedIds: List<Long>,
    onConfirm: (List<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedOrder by remember(initialSelectedIds) { mutableStateOf(initialSelectedIds) }
    val platformLabel = platformName(platform)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.compose_groups_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            ) {
                if (availableGroups.isEmpty()) {
                    Text(
                        text = stringResource(R.string.compose_groups_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.compose_groups_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    if (availableGroups.size > 5) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text(stringResource(R.string.picker_search_hint)) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    val trimmed = query.trim()
                    val filtered = remember(availableGroups, trimmed) {
                        if (trimmed.isEmpty()) {
                            availableGroups
                        } else {
                            availableGroups.filter { it.group.name.contains(trimmed, ignoreCase = true) }
                        }
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        items(
                            items = filtered,
                            key = { it.group.id },
                        ) { gwm ->
                            val readyCount = gwm.members.count { it.supports(platform) }
                            val isSelected = gwm.group.id in selectedOrder
                            val enabled = readyCount > 0 || isSelected
                            val colors = gwm.group.color.toBadgeColors()
                            val toggle = {
                                selectedOrder = if (isSelected) {
                                    selectedOrder - gwm.group.id
                                } else {
                                    selectedOrder + gwm.group.id
                                }
                            }
                            ListItem(
                                modifier = Modifier.clickable(enabled = enabled, onClick = toggle),
                                leadingContent = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                                    ) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = if (enabled) { _ -> toggle() } else null,
                                            enabled = enabled,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(colors.container),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = gwm.group.icon.toVector(),
                                                contentDescription = null,
                                                tint = colors.content,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                },
                                supportingContent = {
                                    Text(
                                        text = stringResource(
                                            R.string.compose_group_ready_count,
                                            readyCount,
                                            gwm.memberCount,
                                            platformLabel,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            ) {
                                Text(
                                    text = gwm.group.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedOrder) }) {
                Text(stringResource(R.string.action_done))
            }
        },
    )
}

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
private fun ComposeGroupPickerDialogPreview() {
    val now = Instant.parse("2026-12-05T00:00:00Z")
    val family = PeopleGroup(1L, "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = now)
    val team = PeopleGroup(2L, "Colleagues", icon = GroupIcon.COLLEAGUES, color = GroupColor.TEAL, createdAt = now)
    val mom = Person(1L, "Mom", phoneNumber = "+15551112222", createdAt = now)
    val dad = Person(2L, "Dad", phoneNumber = "+15553334444", createdAt = now)
    val sam = Person(3L, "Sam", telegramHandle = "@sam_work", createdAt = now)
    AutoTextTheme(dynamicColor = false) {
        ComposeGroupPickerDialog(
            platform = Platform.WHATSAPP,
            availableGroups = listOf(
                GroupWithMembers(family, listOf(mom, dad)),
                GroupWithMembers(team, listOf(sam)),
            ),
            initialSelectedIds = listOf(1L),
            onConfirm = {},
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
