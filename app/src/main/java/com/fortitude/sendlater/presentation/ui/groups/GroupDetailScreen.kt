package com.fortitude.sendlater.presentation.ui.groups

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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.PersonValidationError
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import java.time.Instant

@Composable
fun GroupDetailScreen(
    onBack: () -> Unit,
    viewModel: GroupDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshContacts()
    }

    val singleContactPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        readSinglePhoneContact(context, uri)?.let { (name, phone) ->
            viewModel.addSinglePickedContact(name, phone)
        }
    }

    LifecycleResumeEffect(Unit) {
        if (state.showAddMembersDialog) {
            viewModel.refreshContacts()
        }
        onPauseOrDispose { }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                GroupDetailEvent.GroupDeleted -> onBack()
            }
        }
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

    if (state.showDeleteGroupConfirm) {
        val name = state.groupWithMembers?.group?.name.orEmpty()
        AlertDialog(
            onDismissRequest = viewModel::cancelDeleteGroup,
            title = { Text(stringResource(R.string.group_delete_confirm_title, name)) },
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

    if (state.showAddMembersDialog) {
        AddMembersDialog(
            state = state,
            onSelectMode = viewModel::selectAddMembersMode,
            onQueryChange = viewModel::updatePickerQuery,
            onToggleContact = viewModel::toggleContactCandidate,
            onToggleSavedPerson = viewModel::toggleSavedPerson,
            onGrantContactsPermission = { contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS) },
            onPickSingleContact = {
                val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                singleContactPicker.launch(intent)
            },
            onOpenManualAdd = viewModel::openManualAddToGroup,
            onConfirmAdd = viewModel::confirmAddSelectedMembers,
            onDismiss = viewModel::dismissAddMembersDialog,
        )
    }

    GroupDetailContent(
        state = state,
        onBack = onBack,
        onEditGroup = viewModel::openEditGroup,
        onDeleteGroup = viewModel::requestDeleteGroup,
        onMemberQueryChange = viewModel::updateMemberQuery,
        onAddMembersClick = viewModel::openAddMembersDialog,
        onEditMember = viewModel::openEditMember,
        onRemoveMember = viewModel::removeMember,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GroupDetailContent(
    state: GroupDetailUiState,
    onBack: () -> Unit,
    onEditGroup: () -> Unit,
    onDeleteGroup: () -> Unit,
    onMemberQueryChange: (String) -> Unit,
    onAddMembersClick: () -> Unit,
    onEditMember: (Person) -> Unit,
    onRemoveMember: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val detail = state.groupWithMembers
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = detail?.group?.name ?: stringResource(R.string.home_tab_groups),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    if (detail != null) {
                        IconButton(onClick = onEditGroup) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.group_action_edit),
                            )
                        }
                        IconButton(onClick = onDeleteGroup) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.group_action_delete),
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (detail != null) {
                ExtendedFloatingActionButton(
                    onClick = onAddMembersClick,
                    icon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
                    text = { Text(stringResource(R.string.group_detail_add_members)) },
                )
            }
        },
    ) { padding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        if (detail == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(Dimens.SpaceLg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.group_detail_not_found),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = Dimens.MaxContentWidth)
                    .fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Dimens.SpaceLg,
                    top = Dimens.SpaceMd,
                    end = Dimens.SpaceLg,
                    bottom = 88.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
            ) {
                item("header") {
                    GroupHeaderCard(detail = detail)
                }

                if (detail.memberCount > 0) {
                    item("member_search") {
                        OutlinedTextField(
                            value = state.memberQuery,
                            onValueChange = onMemberQueryChange,
                            placeholder = { Text(stringResource(R.string.group_detail_search_members)) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (detail.members.isEmpty()) {
                    item("members_empty") {
                        Text(
                            text = stringResource(R.string.group_detail_members_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = Dimens.SpaceXl),
                        )
                    }
                } else if (state.filteredMembers.isEmpty()) {
                    item("members_filtered_empty") {
                        Text(
                            text = stringResource(R.string.groups_search_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = Dimens.SpaceXl),
                        )
                    }
                } else {
                    items(state.filteredMembers, key = { it.id }) { person ->
                        GroupMemberCard(
                            person = person,
                            onEdit = { onEditMember(person) },
                            onRemoveFromGroup = { onRemoveMember(person.id) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupHeaderCard(detail: GroupWithMembers) {
    val colors = detail.group.color.toBadgeColors()
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = detail.group.icon.toVector(),
                        contentDescription = null,
                        tint = colors.content,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = detail.group.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = pluralStringResource(
                            R.plurals.groups_member_count,
                            detail.memberCount,
                            detail.memberCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!detail.group.note.isNullOrBlank()) {
                Text(
                    text = detail.group.note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (detail.memberCount > 0) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                ) {
                    if (detail.phoneReadyCount > 0) {
                        ReadinessPill(stringResource(R.string.groups_channel_phone, detail.phoneReadyCount))
                    }
                    if (detail.telegramReadyCount > 0) {
                        ReadinessPill(stringResource(R.string.groups_channel_telegram, detail.telegramReadyCount))
                    }
                    if (detail.messengerReadyCount > 0) {
                        ReadinessPill(stringResource(R.string.groups_channel_messenger, detail.messengerReadyCount))
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupMemberCard(
    person: Person,
    onEdit: () -> Unit,
    onRemoveFromGroup: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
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
                    text = person.displayName,
                    style = MaterialTheme.typography.titleSmall,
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
                            text = { Text(stringResource(R.string.person_action_remove_from_group)) },
                            onClick = {
                                menuExpanded = false
                                onRemoveFromGroup()
                            },
                        )
                    }
                }
            }
            PersonChannelPills(person = person)
        }
    }
}

@Composable
private fun AddMembersDialog(
    state: GroupDetailUiState,
    onSelectMode: (AddMembersMode) -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleContact: (DeviceContactCandidate) -> Unit,
    onToggleSavedPerson: (Long) -> Unit,
    onGrantContactsPermission: () -> Unit,
    onPickSingleContact: () -> Unit,
    onOpenManualAdd: () -> Unit,
    onConfirmAdd: () -> Unit,
    onDismiss: () -> Unit,
) {
    val existingPhoneKeys = remember(state.groupWithMembers) {
        state.groupWithMembers?.members?.mapNotNull(Person::phoneMatchKey)?.toSet().orEmpty()
    }
    val selectedCount = when (state.addMembersMode) {
        AddMembersMode.CONTACTS -> state.selectedContactKeys.size
        AddMembersMode.SAVED_PEOPLE -> state.selectedSavedPersonIds.size
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.group_detail_add_members))
                TextButton(onClick = onOpenManualAdd) {
                    Text(stringResource(R.string.picker_tab_manual))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = state.addMembersMode == AddMembersMode.CONTACTS,
                        onClick = { onSelectMode(AddMembersMode.CONTACTS) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    ) {
                        Text(stringResource(R.string.picker_tab_contacts))
                    }
                    SegmentedButton(
                        selected = state.addMembersMode == AddMembersMode.SAVED_PEOPLE,
                        onClick = { onSelectMode(AddMembersMode.SAVED_PEOPLE) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    ) {
                        Text(stringResource(R.string.picker_tab_saved))
                    }
                }

                if (state.addMembersMode == AddMembersMode.CONTACTS && !state.hasContactsPermission) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                        modifier = Modifier.padding(vertical = Dimens.SpaceMd),
                    ) {
                        Text(
                            text = stringResource(R.string.picker_contacts_permission_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = onGrantContactsPermission, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.calendar_grant_action))
                        }
                        OutlinedButton(onClick = onPickSingleContact, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.picker_pick_single_contact))
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = state.pickerQuery,
                        onValueChange = onQueryChange,
                        placeholder = { Text(stringResource(R.string.picker_search_hint)) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        when (state.addMembersMode) {
                            AddMembersMode.CONTACTS -> {
                                if (state.isLoadingContacts) {
                                    item("loading_contacts") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(Dimens.SpaceLg),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                        }
                                    }
                                } else if (state.deviceContacts.isEmpty()) {
                                    item("empty_contacts") {
                                        Text(
                                            text = stringResource(R.string.picker_contacts_empty),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(Dimens.SpaceMd),
                                        )
                                    }
                                } else {
                                    items(
                                        items = state.deviceContacts,
                                        key = { "${it.contactId}_${it.phoneNumber}" },
                                    ) { candidate ->
                                        val alreadyMember = Person.phoneMatchKeyOf(candidate.phoneNumber) in existingPhoneKeys
                                        val checked = (candidate.contactId to candidate.phoneNumber) in state.selectedContactKeys
                                        ListItem(
                                            modifier = Modifier.clickable(enabled = !alreadyMember) {
                                                onToggleContact(candidate)
                                            },
                                            leadingContent = {
                                                Checkbox(
                                                    checked = checked || alreadyMember,
                                                    enabled = !alreadyMember,
                                                    onCheckedChange = {
                                                        if (!alreadyMember) onToggleContact(candidate)
                                                    },
                                                )
                                            },
                                            supportingContent = {
                                                val sub = buildString {
                                                    append(candidate.phoneNumber)
                                                    candidate.label?.let { append(" · ").append(it) }
                                                    if (alreadyMember) {
                                                        append(" · ")
                                                    }
                                                }
                                                Text(
                                                    text = if (alreadyMember) {
                                                        sub + stringResource(R.string.picker_already_in_group)
                                                    } else {
                                                        sub
                                                    },
                                                )
                                            },
                                        ) {
                                            Text(candidate.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                            AddMembersMode.SAVED_PEOPLE -> {
                                if (state.availableSavedPeople.isEmpty()) {
                                    item("empty_saved") {
                                        Text(
                                            text = stringResource(R.string.picker_saved_empty),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(Dimens.SpaceMd),
                                        )
                                    }
                                } else {
                                    items(state.availableSavedPeople, key = { it.id }) { person ->
                                        val checked = person.id in state.selectedSavedPersonIds
                                        val subtitle = listOfNotNull(
                                            person.phoneNumber,
                                            person.telegramHandle,
                                            person.messengerHandle,
                                        ).joinToString(" · ")
                                        ListItem(
                                            modifier = Modifier.clickable { onToggleSavedPerson(person.id) },
                                            leadingContent = {
                                                Checkbox(
                                                    checked = checked,
                                                    onCheckedChange = { onToggleSavedPerson(person.id) },
                                                )
                                            },
                                            supportingContent = if (subtitle.isNotEmpty()) {
                                                { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                            } else null,
                                        ) {
                                            Text(person.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirmAdd, enabled = selectedCount > 0) {
                Text(stringResource(R.string.picker_add_selected, selectedCount))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

private fun readSinglePhoneContact(context: Context, uri: Uri): Pair<String, String>? {
    val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER,
    )
    return context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst()) return null
        val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val number = if (numIdx >= 0) cursor.getString(numIdx)?.trim() else null
        if (number.isNullOrBlank()) return null
        val name = (if (nameIdx >= 0) cursor.getString(nameIdx)?.trim() else null)
            ?.ifEmpty { number } ?: number
        name to number
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun GroupDetailPreview() {
    val now = Instant.parse("2026-12-05T00:00:00Z")
    val group = PeopleGroup(1L, "Classmates", "CS batch of 2020", GroupIcon.CLASSMATES, GroupColor.BLUE, now)
    val alex = Person(1L, "Alex Smith", "+15551234567", "@alex_dev", null, now)
    val mia = Person(2L, "Mia Chen", null, "@miachen", "mia.chen", now)
    AutoTextTheme(dynamicColor = false) {
        GroupDetailContent(
            state = GroupDetailUiState(
                isLoading = false,
                groupWithMembers = GroupWithMembers(group, listOf(alex, mia)),
                filteredMembers = listOf(alex, mia),
            ),
            onBack = {},
            onEditGroup = {},
            onDeleteGroup = {},
            onMemberQueryChange = {},
            onAddMembersClick = {},
            onEditMember = {},
            onRemoveMember = {},
        )
    }
}
