package com.fortitude.sendlater.presentation.ui.groups

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.GroupPreset
import com.fortitude.sendlater.domain.model.GroupPresets
import com.fortitude.sendlater.domain.model.GroupSuggestion
import com.fortitude.sendlater.domain.model.GroupValidationError
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.PersonValidationError
import com.fortitude.sendlater.domain.model.PersonWithGroups
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.usecase.RecentRecipient
import com.fortitude.sendlater.presentation.ui.components.platformName
import com.fortitude.sendlater.presentation.ui.components.relationshipLabel
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import java.time.Instant

@Composable
fun GroupsTab(
    onGroupClick: (Long) -> Unit,
    onOpenComposeFromSelection: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: GroupsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleResumeEffect(Unit) {
        viewModel.refreshSuggestions()
        onPauseOrDispose { }
    }

    state.groupEditor?.let { editor ->
        GroupEditorDialog(
            state = editor,
            onNameChange = { v -> viewModel.updateGroupEditor { it.copy(name = v, errors = emptySet()) } },
            onNoteChange = { v -> viewModel.updateGroupEditor { it.copy(note = v) } },
            onSelectIcon = { icon -> viewModel.updateGroupEditor { it.copy(icon = icon) } },
            onSelectColor = { color -> viewModel.updateGroupEditor { it.copy(color = color) } },
            onSave = viewModel::saveGroup,
            onDismiss = viewModel::dismissGroupEditor,
        )
    }

    state.personEditor?.let { editor ->
        PersonEditorDialog(
            state = editor,
            onNameChange = { v ->
                viewModel.updatePersonEditor {
                    it.copy(displayName = v, errors = it.errors - PersonValidationError.EMPTY_NAME)
                }
            },
            onPhoneChange = { v ->
                viewModel.updatePersonEditor {
                    it.copy(
                        phoneNumber = v,
                        errors = it.errors - PersonValidationError.INVALID_PHONE - PersonValidationError.NO_CONTACT_METHOD,
                    )
                }
            },
            onTelegramChange = { v ->
                viewModel.updatePersonEditor {
                    it.copy(
                        telegramHandle = v,
                        errors = it.errors - PersonValidationError.INVALID_TELEGRAM - PersonValidationError.NO_CONTACT_METHOD,
                    )
                }
            },
            onMessengerChange = { v ->
                viewModel.updatePersonEditor {
                    it.copy(
                        messengerHandle = v,
                        errors = it.errors - PersonValidationError.INVALID_MESSENGER - PersonValidationError.NO_CONTACT_METHOD,
                    )
                }
            },
            onSelectRelationship = { rel ->
                viewModel.updatePersonEditor { it.copy(relationship = rel) }
            },
            onSave = viewModel::saveEditedPerson,
            onDismiss = viewModel::dismissPersonEditor,
        )
    }

    state.pendingDeleteGroup?.let { group ->
        AlertDialog(
            onDismissRequest = viewModel::cancelDeleteGroup,
            title = { Text(stringResource(R.string.group_delete_confirm_title, group.name)) },
            text = { Text(stringResource(R.string.group_delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = viewModel::confirmDeleteGroup,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelDeleteGroup) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    state.pendingDeletePerson?.let { person ->
        AlertDialog(
            onDismissRequest = viewModel::cancelDeletePerson,
            title = { Text(stringResource(R.string.person_delete_confirm_title, person.displayName)) },
            text = { Text(stringResource(R.string.person_delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = viewModel::confirmDeletePerson,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelDeletePerson) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    GroupsTabContent(
        state = state,
        recentKey = viewModel::recentKey,
        onQueryChange = viewModel::updateQuery,
        onRecentClick = { recent ->
            viewModel.stageComposeForRecent(recent)
            onOpenComposeFromSelection()
        },
        onGroupClick = onGroupClick,
        onMessageGroupClick = { group ->
            viewModel.stageComposeForGroup(group.id)
            onOpenComposeFromSelection()
        },
        onNewGroupClick = { viewModel.openNewGroup() },
        onPresetClick = { preset -> viewModel.openNewGroup(preset) },
        onEditGroupClick = viewModel::openEditGroup,
        onDeleteGroupClick = viewModel::requestDeleteGroup,
        onPersonClick = { person ->
            viewModel.stageComposeForPerson(person)
            onOpenComposeFromSelection()
        },
        onNewPersonClick = viewModel::openNewPerson,
        onEditPersonClick = viewModel::openEditPerson,
        onDeletePersonClick = viewModel::requestDeletePerson,
        onAcceptSuggestion = viewModel::acceptSuggestion,
        onDismissSuggestion = viewModel::dismissSuggestion,
        modifier = modifier,
    )
}

@Composable
fun GroupsTabContent(
    state: GroupsUiState,
    recentKey: (RecentRecipient) -> String,
    onQueryChange: (String) -> Unit,
    onRecentClick: (RecentRecipient) -> Unit,
    onGroupClick: (Long) -> Unit,
    onMessageGroupClick: (PeopleGroup) -> Unit,
    onNewGroupClick: () -> Unit,
    onPresetClick: (GroupPreset) -> Unit,
    onEditGroupClick: (PeopleGroup) -> Unit,
    onDeleteGroupClick: (PeopleGroup) -> Unit,
    onPersonClick: (Person) -> Unit,
    onNewPersonClick: () -> Unit,
    onEditPersonClick: (Person) -> Unit,
    onDeletePersonClick: (Person) -> Unit,
    modifier: Modifier = Modifier,
    onAcceptSuggestion: (GroupSuggestion) -> Unit = {},
    onDismissSuggestion: (GroupSuggestion) -> Unit = {},
) {
    if (state.isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val showSearch = state.allRecentsCount > 0 || state.allGroupsCount > 0 || state.allPeopleCount > 0
    val isQueryBlank = state.query.isBlank()
    val showGroupsSection = isQueryBlank || state.groups.isNotEmpty()
    val showPeopleSection = isQueryBlank || state.people.isNotEmpty()
    val showSearchEmpty = !isQueryBlank &&
        state.recents.isEmpty() &&
        state.groups.isEmpty() &&
        state.people.isEmpty()

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = Dimens.MaxContentWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                top = Dimens.SpaceMd,
                bottom = 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
        ) {
            if (showSearch) {
                item("search_bar") {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        placeholder = { Text(stringResource(R.string.groups_search_hint)) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.select_recipients_clear_search_cd),
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.SpaceLg),
                    )
                }
            }

            if (state.recents.isNotEmpty()) {
                item("recent_header") {
                    Text(
                        text = stringResource(R.string.select_recipients_section_recent),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = Dimens.SpaceLg),
                    )
                }
                item("recent_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Dimens.SpaceLg),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                    ) {
                        items(
                            items = state.recents,
                            key = { "recent_${recentKey(it)}" },
                        ) { recent ->
                            RecentRecipientCard(
                                recent = recent,
                                onClick = { onRecentClick(recent) },
                            )
                        }
                    }
                }
            }

            if (showGroupsSection) {
                item("groups_header") {
                    SectionActionHeader(
                        title = "${stringResource(R.string.groups_section_groups)} (${state.allGroupsCount})",
                        actionLabel = stringResource(R.string.groups_action_new),
                        actionIcon = Icons.Filled.Add,
                        onActionClick = onNewGroupClick,
                    )
                }
                if (state.allGroupsCount == 0 && isQueryBlank) {
                    item("groups_empty") {
                        Box(modifier = Modifier.padding(horizontal = Dimens.SpaceLg)) {
                            GroupsEmptyWithPresets(onPresetClick = onPresetClick)
                        }
                    }
                } else if (state.groups.isNotEmpty()) {
                    item("groups_row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = Dimens.SpaceLg),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
                        ) {
                            items(
                                items = state.groups,
                                key = { "group_${it.group.id}" },
                            ) { item ->
                                HorizontalGroupCard(
                                    item = item,
                                    onClick = { onGroupClick(item.group.id) },
                                    onMessageGroup = { onMessageGroupClick(item.group) },
                                    onEdit = { onEditGroupClick(item.group) },
                                    onDelete = { onDeleteGroupClick(item.group) },
                                )
                            }
                        }
                    }
                }
            }

            if (state.suggestions.isNotEmpty() && isQueryBlank) {
                item("group_suggestions") {
                    Box(modifier = Modifier.padding(horizontal = Dimens.SpaceLg)) {
                        SuggestedGroupsReviewCard(
                            suggestions = state.suggestions,
                            onAccept = onAcceptSuggestion,
                            onDismiss = onDismissSuggestion,
                        )
                    }
                }
            }

            if (showPeopleSection) {
                item("people_header") {
                    SectionActionHeader(
                        title = "${stringResource(R.string.groups_section_people_short)} (${state.allPeopleCount})",
                        actionLabel = stringResource(R.string.groups_action_add_person),
                        actionIcon = Icons.Filled.PersonAdd,
                        onActionClick = onNewPersonClick,
                    )
                }
                if (state.allPeopleCount == 0 && isQueryBlank) {
                    item("people_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceLg),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                        ) {
                            Text(
                                text = stringResource(R.string.people_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(R.string.people_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    items(
                        items = state.people,
                        key = { "person_${it.person.id}" },
                    ) { entry ->
                        PersonDirectoryCard(
                            entry = entry,
                            onClick = { onPersonClick(entry.person) },
                            onEdit = { onEditPersonClick(entry.person) },
                            onDelete = { onDeletePersonClick(entry.person) },
                            modifier = Modifier.padding(horizontal = Dimens.SpaceLg),
                        )
                    }
                }
            }

            if (showSearchEmpty) {
                item("search_empty") {
                    SearchEmptyNotice()
                }
            }
        }
    }
}

@Composable
private fun SectionActionHeader(
    title: String,
    actionLabel: String,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onActionClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Dimens.SpaceLg, end = Dimens.SpaceSm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        TextButton(onClick = onActionClick) {
            Icon(
                imageVector = actionIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(Dimens.SpaceXs))
            Text(actionLabel)
        }
    }
}

@Composable
private fun RecentRecipientCard(
    recent: RecentRecipient,
    onClick: () -> Unit,
) {
    val label = recent.recipient.label
    val initial = label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Card(
        onClick = onClick,
        modifier = Modifier.width(120.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.SpaceMd),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                text = platformName(recent.lastPlatform),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupsEmptyWithPresets(
    onPresetClick: (GroupPreset) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.SpaceSm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
    ) {
        Text(
            text = stringResource(R.string.groups_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.groups_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.groups_presets_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
        ) {
            GroupPresets.defaults.forEach { preset ->
                AssistChip(
                    onClick = { onPresetClick(preset) },
                    leadingIcon = {
                        Icon(
                            imageVector = preset.icon.toVector(),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    label = { Text(preset.name) },
                )
            }
        }
    }
}

@Composable
private fun SearchEmptyNotice() {
    Text(
        text = stringResource(R.string.groups_search_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.SpaceXl, horizontal = Dimens.SpaceLg),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HorizontalGroupCard(
    item: GroupWithMembers,
    onClick: () -> Unit,
    onMessageGroup: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val badgeColors = item.group.color.toBadgeColors()

    Card(
        onClick = onClick,
        modifier = Modifier.width(204.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(badgeColors.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = item.group.icon.toVector(),
                        contentDescription = null,
                        tint = badgeColors.content,
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.calendar_more_cd),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.group_action_message)) },
                            enabled = item.memberCount > 0,
                            onClick = {
                                menuExpanded = false
                                onMessageGroup()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.group_action_edit)) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.group_action_delete)) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }

            Column {
                Text(
                    text = item.group.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pluralStringResource(
                        R.plurals.groups_member_count,
                        item.memberCount,
                        item.memberCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (item.memberCount > 0) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                ) {
                    if (item.phoneReadyCount > 0) {
                        ReadinessPill(stringResource(R.string.groups_channel_phone, item.phoneReadyCount))
                    }
                    if (item.telegramReadyCount > 0) {
                        ReadinessPill(stringResource(R.string.groups_channel_telegram, item.telegramReadyCount))
                    }
                    if (item.messengerReadyCount > 0) {
                        ReadinessPill(stringResource(R.string.groups_channel_messenger, item.messengerReadyCount))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonDirectoryCard(
    entry: PersonWithGroups,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = entry.person.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.calendar_more_cd),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.person_action_edit)) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.person_action_delete)) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }

            PersonChannelPills(person = entry.person)

            if (entry.groups.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                ) {
                    entry.groups.forEach { group ->
                        val colors = group.color.toBadgeColors()
                        Surface(
                            shape = RoundedCornerShape(Dimens.SpaceSm),
                            color = colors.container,
                        ) {
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.content,
                                modifier = Modifier.padding(horizontal = Dimens.SpaceSm, vertical = Dimens.SpaceXs),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PersonChannelPills(person: Person) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
    ) {
        person.relationship?.let { rel ->
            Surface(
                shape = RoundedCornerShape(Dimens.SpaceSm),
                color = MaterialTheme.colorScheme.tertiaryContainer,
            ) {
                Text(
                    text = relationshipLabel(rel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = Dimens.SpaceSm, vertical = Dimens.SpaceXs),
                )
            }
        }
        person.phoneNumber?.let { ReadinessPill(it) }
        person.telegramHandle?.let { ReadinessPill("TG: $it") }
        person.messengerHandle?.let { ReadinessPill("Msg: $it") }
    }
}

@Composable
private fun SuggestedGroupsReviewCard(
    suggestions: List<GroupSuggestion>,
    onAccept: (GroupSuggestion) -> Unit,
    onDismiss: (GroupSuggestion) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Text(
                text = stringResource(R.string.groups_suggestions_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            suggestions.take(5).forEach { suggestion ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = suggestion.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                R.string.groups_suggestion_sub,
                                relationshipLabel(suggestion.relationship),
                                suggestion.targetPreset.name,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { onAccept(suggestion) }) {
                        Text(stringResource(R.string.groups_action_add))
                    }
                    IconButton(onClick = { onDismiss(suggestion) }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.calendar_dismiss_suggestion_cd),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReadinessPill(text: String) {
    Surface(
        shape = RoundedCornerShape(Dimens.SpaceSm),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = Dimens.SpaceSm, vertical = Dimens.SpaceXs),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroupEditorDialog(
    state: GroupEditorState,
    onNameChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onSelectIcon: (GroupIcon) -> Unit,
    onSelectColor: (GroupColor) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (state.editingId == null) R.string.group_dialog_new_title else R.string.group_dialog_edit_title,
                ),
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
            ) {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.group_field_name)) },
                    singleLine = true,
                    isError = state.errors.isNotEmpty(),
                    supportingText = when {
                        GroupValidationError.EMPTY_NAME in state.errors -> {
                            { Text(stringResource(R.string.group_err_empty_name)) }
                        }
                        GroupValidationError.NAME_TOO_LONG in state.errors -> {
                            { Text(stringResource(R.string.group_err_name_too_long)) }
                        }
                        else -> null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.note,
                    onValueChange = onNoteChange,
                    label = { Text(stringResource(R.string.group_field_note)) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.group_field_icon),
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                    verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                ) {
                    GroupIcon.entries.forEach { icon ->
                        val selected = icon == state.icon
                        val colors = state.color.toBadgeColors()
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (selected) colors.container else MaterialTheme.colorScheme.surfaceVariant)
                                .border(
                                    width = if (selected) 2.dp else 0.dp,
                                    color = if (selected) colors.content else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { onSelectIcon(icon) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon.toVector(),
                                contentDescription = icon.name,
                                tint = if (selected) colors.content else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.group_field_color),
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm)) {
                    GroupColor.entries.forEach { color ->
                        val badge = color.toBadgeColors()
                        val selected = color == state.color
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(badge.container)
                                .border(
                                    width = if (selected) 2.dp else 0.dp,
                                    color = if (selected) badge.content else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { onSelectColor(color) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = badge.content,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = !state.isSaving) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PersonEditorDialog(
    state: PersonEditorState,
    onNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onTelegramChange: (String) -> Unit,
    onMessengerChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onSelectRelationship: (Relationship?) -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (state.editingId == null) R.string.person_dialog_new_title else R.string.person_dialog_edit_title,
                ),
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            ) {
                OutlinedTextField(
                    value = state.displayName,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.person_field_name)) },
                    singleLine = true,
                    isError = PersonValidationError.EMPTY_NAME in state.errors,
                    supportingText = if (PersonValidationError.EMPTY_NAME in state.errors) {
                        { Text(stringResource(R.string.person_err_empty_name)) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.phoneNumber,
                    onValueChange = onPhoneChange,
                    label = { Text(stringResource(R.string.person_field_phone)) },
                    singleLine = true,
                    isError = PersonValidationError.INVALID_PHONE in state.errors,
                    supportingText = if (PersonValidationError.INVALID_PHONE in state.errors) {
                        { Text(stringResource(R.string.person_err_invalid_phone)) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.telegramHandle,
                    onValueChange = onTelegramChange,
                    label = { Text(stringResource(R.string.person_field_telegram)) },
                    singleLine = true,
                    isError = PersonValidationError.INVALID_TELEGRAM in state.errors,
                    supportingText = if (PersonValidationError.INVALID_TELEGRAM in state.errors) {
                        { Text(stringResource(R.string.person_err_invalid_telegram)) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.messengerHandle,
                    onValueChange = onMessengerChange,
                    label = { Text(stringResource(R.string.person_field_messenger)) },
                    singleLine = true,
                    isError = PersonValidationError.INVALID_MESSENGER in state.errors,
                    supportingText = if (PersonValidationError.INVALID_MESSENGER in state.errors) {
                        { Text(stringResource(R.string.person_err_invalid_messenger)) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (PersonValidationError.NO_CONTACT_METHOD in state.errors) {
                    Text(
                        text = stringResource(R.string.person_err_no_method),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Text(
                    text = stringResource(R.string.person_field_relationship),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = Dimens.SpaceXs),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                ) {
                    val options: List<Relationship?> = listOf(null) + Relationship.entries
                    options.forEach { rel ->
                        FilterChip(
                            selected = state.relationship == rel,
                            onClick = { onSelectRelationship(rel) },
                            label = { Text(relationshipLabel(rel)) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = !state.isSaving) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun GroupsTabPreview() {
    val now = Instant.parse("2026-12-05T00:00:00Z")
    val family = PeopleGroup(1L, "Family", "Immediate family & parents", GroupIcon.FAMILY, GroupColor.CORAL, now)
    val classmates = PeopleGroup(2L, "Classmates", null, GroupIcon.CLASSMATES, GroupColor.BLUE, now)
    val alex = Person(1L, "Alex Smith", "+15551234567", "@alex", null, now)
    val mom = Person(2L, "Mom", "+15559876543", null, null, now, Relationship.PARENT)
    AutoTextTheme(dynamicColor = false) {
        GroupsTabContent(
            state = GroupsUiState(
                isLoading = false,
                recents = listOf(
                    RecentRecipient(Recipient("+15551234567", "Alex Smith"), Platform.WHATSAPP, now),
                    RecentRecipient(Recipient("@alex", "Alex"), Platform.TELEGRAM, now),
                ),
                allRecentsCount = 2,
                groups = listOf(
                    GroupWithMembers(family, listOf(alex, mom)),
                    GroupWithMembers(classmates, emptyList()),
                ),
                allGroupsCount = 2,
                people = listOf(
                    PersonWithGroups(alex, listOf(family)),
                    PersonWithGroups(mom, listOf(family)),
                ),
                allPeopleCount = 2,
            ),
            recentKey = { it.recipient.address },
            onQueryChange = {},
            onRecentClick = {},
            onGroupClick = {},
            onMessageGroupClick = {},
            onNewGroupClick = {},
            onPresetClick = {},
            onEditGroupClick = {},
            onDeleteGroupClick = {},
            onPersonClick = {},
            onNewPersonClick = {},
            onEditPersonClick = {},
            onDeletePersonClick = {},
        )
    }
}
