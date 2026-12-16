package com.fortitude.sendlater.presentation.ui.recipients

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.usecase.RecentRecipient
import com.fortitude.sendlater.presentation.ui.components.relationshipLabel
import com.fortitude.sendlater.presentation.ui.groups.toBadgeColors
import com.fortitude.sendlater.presentation.ui.groups.toVector
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import java.time.Instant

@Composable
fun SelectRecipientsScreen(
    onBack: () -> Unit,
    onProceedToCompose: () -> Unit,
    onConfirmEdit: (RecipientSelection) -> Unit,
    viewModel: SelectRecipientsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onContactsPermissionResult()
    }

    val singleContactPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        readPickedContact(context, uri)?.let(viewModel::addPickedSingleContact)
    }

    SelectRecipientsScreenContent(
        state = state,
        recentDedupKey = viewModel::recentDedupKey,
        onBack = onBack,
        onSkip = {
            viewModel.stageEmptyForCompose()
            onProceedToCompose()
        },
        onConfirm = {
            if (state.mode == RecipientSelectionMode.CREATE) {
                viewModel.stageForComposeAndGetSelection()
                onProceedToCompose()
            } else {
                onConfirmEdit(viewModel.currentSelection())
            }
        },
        onQueryChange = viewModel::updateQuery,
        onSelectFilter = viewModel::selectFilter,
        onRemoveChip = viewModel::removeChip,
        onToggleRecent = viewModel::toggleRecent,
        onToggleGroup = viewModel::toggleGroup,
        onToggleSavedPerson = viewModel::toggleSavedPerson,
        onToggleDeviceContact = viewModel::toggleDeviceContact,
        onAddManualFromQuery = viewModel::addManualFromQuery,
        onRequestContactsPermission = {
            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        },
        onPickSingleSystemContact = {
            val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            singleContactPicker.launch(intent)
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectRecipientsScreenContent(
    state: SelectRecipientsUiState,
    recentDedupKey: (RecentRecipient) -> String,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onConfirm: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (RecipientFilterTab) -> Unit,
    onRemoveChip: (SelectedChipItem) -> Unit,
    onToggleRecent: (RecentRecipient) -> Unit,
    onToggleGroup: (Long) -> Unit,
    onToggleSavedPerson: (Long) -> Unit,
    onToggleDeviceContact: (DeviceContactCandidate) -> Unit,
    onAddManualFromQuery: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onPickSingleSystemContact: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isCreate = state.mode == RecipientSelectionMode.CREATE
    val titleText = stringResource(
        if (isCreate) R.string.select_recipients_title else R.string.edit_recipients_title,
    )
    val confirmText = when {
        isCreate && state.totalSelectedCount > 0 ->
            stringResource(R.string.select_recipients_next_count, state.totalSelectedCount)
        isCreate ->
            stringResource(R.string.select_recipients_next)
        state.totalSelectedCount > 0 ->
            stringResource(R.string.select_recipients_done_count, state.totalSelectedCount)
        else ->
            stringResource(R.string.action_done)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(titleText) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    if (isCreate) {
                        TextButton(onClick = onSkip) {
                            Text(stringResource(R.string.select_recipients_skip))
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceMd),
                    contentAlignment = Alignment.Center,
                ) {
                    Button(
                        onClick = onConfirm,
                        enabled = !isCreate || state.totalSelectedCount > 0,
                        modifier = Modifier
                            .widthIn(max = Dimens.MaxContentWidth)
                            .fillMaxWidth(),
                    ) {
                        Text(confirmText)
                    }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Dimens.MaxContentWidth)
                    .fillMaxSize(),
            ) {
                SearchAndFilterHeader(
                    query = state.query,
                    activeFilter = state.activeFilter,
                    selectedChips = state.selectedChips,
                    canQuickAdd = state.manualAddCandidate?.isProminent == true,
                    onQueryChange = onQueryChange,
                    onSelectFilter = onSelectFilter,
                    onRemoveChip = onRemoveChip,
                    onSubmitQuickAdd = onAddManualFromQuery,
                )

                RecipientsListBody(
                    state = state,
                    recentDedupKey = recentDedupKey,
                    onToggleRecent = onToggleRecent,
                    onToggleGroup = onToggleGroup,
                    onToggleSavedPerson = onToggleSavedPerson,
                    onToggleDeviceContact = onToggleDeviceContact,
                    onAddManualFromQuery = onAddManualFromQuery,
                    onRequestContactsPermission = onRequestContactsPermission,
                    onPickSingleSystemContact = onPickSingleSystemContact,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SearchAndFilterHeader(
    query: String,
    activeFilter: RecipientFilterTab,
    selectedChips: List<SelectedChipItem>,
    canQuickAdd: Boolean,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (RecipientFilterTab) -> Unit,
    onRemoveChip: (SelectedChipItem) -> Unit,
    onSubmitQuickAdd: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Dimens.SpaceSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.select_recipients_search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.select_recipients_clear_search_cd),
                        )
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                imeAction = if (canQuickAdd) ImeAction.Done else ImeAction.Search,
            ),
            keyboardActions = KeyboardActions(
                onDone = { if (canQuickAdd) onSubmitQuickAdd() },
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.SpaceLg),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = Dimens.SpaceLg),
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            items(RecipientFilterTab.entries, key = { it.name }) { tab ->
                val labelRes = when (tab) {
                    RecipientFilterTab.ALL -> R.string.select_recipients_filter_all
                    RecipientFilterTab.GROUPS -> R.string.select_recipients_filter_groups
                    RecipientFilterTab.CONTACTS -> R.string.select_recipients_filter_contacts
                    RecipientFilterTab.SAVED -> R.string.select_recipients_filter_saved
                }
                FilterChip(
                    selected = activeFilter == tab,
                    onClick = { onSelectFilter(tab) },
                    label = { Text(stringResource(labelRes)) },
                )
            }
        }

        if (selectedChips.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Dimens.SpaceLg),
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            ) {
                items(selectedChips, key = { it.key }) { chip ->
                    InputChip(
                        selected = true,
                        onClick = { onRemoveChip(chip) },
                        leadingIcon = chip.groupIcon?.let { icon ->
                            {
                                Icon(
                                    imageVector = icon.toVector(),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                        label = {
                            Text(
                                text = chip.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.compose_remove_recipient_cd, chip.label),
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RecipientsListBody(
    state: SelectRecipientsUiState,
    recentDedupKey: (RecentRecipient) -> String,
    onToggleRecent: (RecentRecipient) -> Unit,
    onToggleGroup: (Long) -> Unit,
    onToggleSavedPerson: (Long) -> Unit,
    onToggleDeviceContact: (DeviceContactCandidate) -> Unit,
    onAddManualFromQuery: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onPickSingleSystemContact: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contactsToDisplay = when (state.activeFilter) {
        RecipientFilterTab.ALL -> state.allTabContacts
        RecipientFilterTab.CONTACTS -> state.filteredContacts
        RecipientFilterTab.GROUPS, RecipientFilterTab.SAVED -> emptyList()
    }
    val showRecents = state.activeFilter == RecipientFilterTab.ALL && state.filteredRecents.isNotEmpty()
    val showGroupsSection = state.activeFilter == RecipientFilterTab.ALL || state.activeFilter == RecipientFilterTab.GROUPS
    val showSavedSection = state.activeFilter == RecipientFilterTab.ALL || state.activeFilter == RecipientFilterTab.SAVED
    val showContactsSection = state.activeFilter == RecipientFilterTab.ALL || state.activeFilter == RecipientFilterTab.CONTACTS

    val visibleAnyMatch = showRecents ||
        (showGroupsSection && state.filteredGroups.isNotEmpty()) ||
        (showSavedSection && state.filteredSavedPeople.isNotEmpty()) ||
        (showContactsSection && contactsToDisplay.isNotEmpty())

    val manualCandidate = state.manualAddCandidate

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = Dimens.SpaceSm),
    ) {
        if (manualCandidate != null && manualCandidate.isProminent) {
            item("manual_add_prominent") {
                ManualAddRow(
                    candidate = manualCandidate,
                    onClick = onAddManualFromQuery,
                )
            }
        }

        if (showRecents) {
            item("header_recent") {
                SectionHeader(stringResource(R.string.select_recipients_section_recent))
            }
            item("recents_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Dimens.SpaceLg),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                    modifier = Modifier.padding(bottom = Dimens.SpaceSm),
                ) {
                    items(
                        items = state.filteredRecents,
                        key = { "recent_${recentDedupKey(it)}" },
                    ) { recent ->
                        val selected = recentDedupKey(recent) in state.selectedRecentKeys
                        FilterChip(
                            selected = selected,
                            onClick = { onToggleRecent(recent) },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else {
                                null
                            },
                            label = {
                                Text(
                                    text = recent.recipient.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
        }

        if (showGroupsSection) {
            if (state.filteredGroups.isNotEmpty()) {
                item("header_groups") {
                    SectionHeader(stringResource(R.string.select_recipients_section_groups))
                }
                items(
                    items = state.filteredGroups,
                    key = { "group_${it.group.id}" },
                ) { gwm ->
                    GroupSelectionRow(
                        groupWithMembers = gwm,
                        isSelected = gwm.group.id in state.selectedGroupIdSet,
                        onToggle = { onToggleGroup(gwm.group.id) },
                    )
                }
            } else if (state.activeFilter == RecipientFilterTab.GROUPS && state.query.isBlank()) {
                item("groups_empty") {
                    EmptyNoticeCard(
                        title = stringResource(R.string.compose_groups_empty_title),
                        body = stringResource(R.string.compose_groups_empty_body),
                    )
                }
            }
        }

        if (showSavedSection) {
            if (state.filteredSavedPeople.isNotEmpty()) {
                item("header_saved") {
                    SectionHeader(stringResource(R.string.select_recipients_section_saved))
                }
                items(
                    items = state.filteredSavedPeople,
                    key = { "person_${it.id}" },
                ) { person ->
                    SavedPersonSelectionRow(
                        person = person,
                        isSelected = person.id in state.selectedPersonIdSet,
                        onToggle = { onToggleSavedPerson(person.id) },
                    )
                }
            } else if (state.activeFilter == RecipientFilterTab.SAVED && state.query.isBlank()) {
                item("saved_empty") {
                    EmptyNoticeCard(
                        title = stringResource(R.string.people_empty_title),
                        body = stringResource(R.string.select_recipients_saved_empty),
                    )
                }
            }
        }

        if (showContactsSection) {
            item("header_contacts") {
                SectionHeader(stringResource(R.string.select_recipients_section_contacts))
            }
            if (!state.hasContactsPermission) {
                item("contacts_permission") {
                    ContactsPermissionCard(
                        onRequestPermission = onRequestContactsPermission,
                        onPickSingleSystemContact = onPickSingleSystemContact,
                    )
                }
            } else if (state.isLoadingContacts) {
                item("contacts_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (contactsToDisplay.isEmpty() && state.query.isBlank() && state.activeFilter == RecipientFilterTab.CONTACTS) {
                item("contacts_empty") {
                    Text(
                        text = stringResource(R.string.picker_contacts_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceMd),
                    )
                }
            } else {
                items(
                    items = contactsToDisplay,
                    key = { "contact_${it.contactId}:${it.phoneNumber}" },
                ) { contact ->
                    val contactKey = "${contact.contactId}:${contact.phoneNumber}"
                    DeviceContactSelectionRow(
                        contact = contact,
                        isSelected = contactKey in state.selectedContactKeys,
                        onToggle = { onToggleDeviceContact(contact) },
                    )
                }
            }
        }

        if (manualCandidate != null && !manualCandidate.isProminent && !visibleAnyMatch) {
            item("manual_add_fallback") {
                ManualAddRow(
                    candidate = manualCandidate,
                    onClick = onAddManualFromQuery,
                )
            }
        } else if (state.query.isNotBlank() && !visibleAnyMatch && manualCandidate == null) {
            item("search_empty") {
                Text(
                    text = stringResource(R.string.select_recipients_search_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceLg),
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(
            horizontal = Dimens.SpaceLg,
            vertical = Dimens.SpaceSm,
        ),
    )
}

@Composable
private fun ManualAddRow(
    candidate: ManualAddCandidate,
    onClick: () -> Unit,
) {
    val typeLabel = stringResource(
        if (candidate.isPhoneNumber) {
            R.string.select_recipients_add_manual_phone
        } else {
            R.string.select_recipients_add_manual_handle
        },
    )
    val supporting = if (candidate.alreadySelected) {
        "$typeLabel · ${stringResource(R.string.compose_already_added)}"
    } else {
        typeLabel
    }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            Icon(
                imageVector = if (candidate.alreadySelected) Icons.Filled.Check else Icons.Filled.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        supportingContent = {
            Text(supporting, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
    ) {
        Text(
            text = stringResource(R.string.select_recipients_add_manual, candidate.recipient.address),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GroupSelectionRow(
    groupWithMembers: GroupWithMembers,
    isSelected: Boolean,
    onToggle: () -> Unit,
) {
    val group = groupWithMembers.group
    val colors = group.color.toBadgeColors()
    val enabled = groupWithMembers.memberCount > 0 || isSelected
    val memberText = pluralStringResource(
        R.plurals.groups_member_count,
        groupWithMembers.memberCount,
        groupWithMembers.memberCount,
    )
    val channelParts = buildList {
        if (groupWithMembers.phoneReadyCount > 0) {
            add(stringResource(R.string.groups_channel_phone, groupWithMembers.phoneReadyCount))
        }
        if (groupWithMembers.telegramReadyCount > 0) {
            add(stringResource(R.string.groups_channel_telegram, groupWithMembers.telegramReadyCount))
        }
        if (groupWithMembers.messengerReadyCount > 0) {
            add(stringResource(R.string.groups_channel_messenger, groupWithMembers.messengerReadyCount))
        }
    }
    val subtitle = if (channelParts.isEmpty()) {
        memberText
    } else {
        "$memberText · ${channelParts.joinToString(", ")}"
    }

    ListItem(
        modifier = Modifier.clickable(enabled = enabled, onClick = onToggle),
        leadingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
            ) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = if (enabled) { _ -> onToggle() } else null,
                    enabled = enabled,
                )
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = group.icon.toVector(),
                        contentDescription = null,
                        tint = colors.content,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
        supportingContent = {
            Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
    ) {
        Text(group.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SavedPersonSelectionRow(
    person: Person,
    isSelected: Boolean,
    onToggle: () -> Unit,
) {
    val relLabel = person.relationship?.let { relationshipLabel(it) }
    val telegramAddress = person.telegramHandle?.trim()?.takeIf { it.isNotEmpty() }?.let {
        if (it.startsWith("@")) it else "@$it"
    }
    val channelSummary = listOfNotNull(
        person.phoneNumber?.trim()?.takeIf { it.isNotEmpty() },
        telegramAddress,
        person.messengerHandle?.trim()?.takeIf { it.isNotEmpty() }?.let { "Messenger: $it" },
        relLabel,
    ).joinToString(" · ")

    ListItem(
        modifier = Modifier.clickable(onClick = onToggle),
        leadingContent = {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggle() },
            )
        },
        supportingContent = {
            if (channelSummary.isNotEmpty()) {
                Text(channelSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
    ) {
        Text(person.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DeviceContactSelectionRow(
    contact: DeviceContactCandidate,
    isSelected: Boolean,
    onToggle: () -> Unit,
) {
    val subtitle = listOfNotNull(contact.phoneNumber, contact.label).joinToString(" · ")
    ListItem(
        modifier = Modifier.clickable(onClick = onToggle),
        leadingContent = {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggle() },
            )
        },
        supportingContent = {
            Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
    ) {
        Text(contact.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ContactsPermissionCard(
    onRequestPermission: () -> Unit,
    onPickSingleSystemContact: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceSm),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.SpaceLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Text(
                text = stringResource(R.string.picker_contacts_permission_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onRequestPermission, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.select_recipients_allow_contacts))
            }
            OutlinedButton(onClick = onPickSingleSystemContact, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.picker_pick_single_contact))
            }
        }
    }
}

@Composable
private fun EmptyNoticeCard(
    title: String,
    body: String,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceSm),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.SpaceLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun readPickedContact(context: Context, uri: Uri): Recipient? {
    val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.NUMBER,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
    )
    return context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst()) return null
        val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val number = if (numberIdx >= 0) cursor.getString(numberIdx)?.trim() else null
        val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim() else null
        if (number.isNullOrBlank()) null else Recipient(address = number, displayName = name)
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SelectRecipientsScreenPreview() {
    val now = Instant.parse("2026-12-05T00:00:00Z")
    val family = PeopleGroup(1L, "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = now)
    val mom = Person(1L, "Mom", phoneNumber = "+15551112222", relationship = Relationship.PARENT, createdAt = now)
    val alex = Person(2L, "Alex", telegramHandle = "@alex_dev", messengerHandle = "alex.fb", createdAt = now)
    val recent = RecentRecipient(Recipient("+15551112222", "Mom"), Platform.WHATSAPP, now)
    val contact = DeviceContactCandidate(10L, "Jordan", "+15554443333", "Mobile")
    val state = SelectRecipientsUiState(
        mode = RecipientSelectionMode.CREATE,
        hasContactsPermission = true,
        filteredRecents = listOf(recent),
        filteredGroups = listOf(GroupWithMembers(family, listOf(mom))),
        filteredSavedPeople = listOf(mom, alex),
        allTabContacts = listOf(contact),
        filteredContacts = listOf(contact),
        selectedGroupIds = listOf(1L),
        selectedGroupIdSet = setOf(1L),
        selectedChips = listOf(
            SelectedChipItem(
                key = "group_1",
                label = "Family (1)",
                kind = SelectedChipKind.GROUP,
                groupId = 1L,
                groupIcon = GroupIcon.FAMILY,
            ),
        ),
        totalSelectedCount = 1,
    )
    AutoTextTheme(dynamicColor = false) {
        SelectRecipientsScreenContent(
            state = state,
            recentDedupKey = { it.recipient.address },
            onBack = {},
            onSkip = {},
            onConfirm = {},
            onQueryChange = {},
            onSelectFilter = {},
            onRemoveChip = {},
            onToggleRecent = {},
            onToggleGroup = {},
            onToggleSavedPerson = {},
            onToggleDeviceContact = {},
            onAddManualFromQuery = {},
            onRequestContactsPermission = {},
            onPickSingleSystemContact = {},
        )
    }
}
