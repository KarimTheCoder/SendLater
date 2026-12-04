package com.envobyte.autotext.presentation.ui.compose

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.envobyte.autotext.R
import com.envobyte.autotext.domain.model.GroupColor
import com.envobyte.autotext.domain.model.GroupIcon
import com.envobyte.autotext.domain.model.GroupWithMembers
import com.envobyte.autotext.domain.model.MessageTemplate
import com.envobyte.autotext.domain.model.PeopleGroup
import com.envobyte.autotext.domain.model.Person
import com.envobyte.autotext.domain.model.Platform
import com.envobyte.autotext.domain.model.Recipient
import com.envobyte.autotext.domain.model.Relationship
import com.envobyte.autotext.domain.model.TemplateTone
import com.envobyte.autotext.domain.model.ValidationError
import com.envobyte.autotext.domain.usecase.SelectedGroupSummary
import com.envobyte.autotext.domain.usecase.ValidateMessage
import com.envobyte.autotext.presentation.ui.components.RelationshipPickerDialog
import com.envobyte.autotext.presentation.ui.components.formatDate
import com.envobyte.autotext.presentation.ui.components.formatTime
import com.envobyte.autotext.presentation.ui.components.platformName
import com.envobyte.autotext.presentation.ui.components.relationshipLabel
import com.envobyte.autotext.presentation.ui.groups.toVector
import com.envobyte.autotext.presentation.ui.theme.AutoTextTheme
import com.envobyte.autotext.presentation.ui.theme.Dimens
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.TextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeScreen(
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    viewModel: ComposeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showRelationshipPicker by remember { mutableStateOf(false) }

    val contactPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        readPickedContact(context, uri)?.let { recipient ->
            viewModel.addRecipient(recipient)
            viewModel.dismissContactPicker()
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onContactsPermissionResult()
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ComposeEvent.Saved -> onSaved(event.id)
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = state.scheduledAt.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            viewModel.setDate(picked)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = state.scheduledAt.hour,
            initialMinute = state.scheduledAt.minute,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setTime(timeState.hour, timeState.minute)
                        showTimePicker = false
                    },
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            text = { TimePicker(state = timeState) },
        )
    }

    if (showRelationshipPicker) {
        RelationshipPickerDialog(
            selected = state.selectedRelationship,
            onSelect = { rel ->
                viewModel.selectPrefillRelationship(rel)
                showRelationshipPicker = false
            },
            onDismiss = { showRelationshipPicker = false },
        )
    }

    if (state.showContactPicker) {
        val existingKeys = remember(state.recipients) {
            state.recipients.mapTo(hashSetOf()) { viewModel.dedupKeyForRecipient(it) }
        }
        ComposeContactPickerDialog(
            platform = state.platform,
            activeTab = state.contactPickerTab,
            hasContactsPermission = state.hasContactsPermission,
            isLoadingContacts = state.isLoadingContacts,
            deviceContacts = state.deviceContacts,
            savedPeople = state.savedPeople,
            existingDedupKeys = existingKeys,
            dedupKeyForRecipient = viewModel::dedupKeyForRecipient,
            onSelectTab = viewModel::selectContactPickerTab,
            onRequestContactsPermission = {
                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            },
            onPickSingleSystemContact = {
                val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                contactPicker.launch(intent)
            },
            onAddRecipients = { selected ->
                viewModel.addRecipients(selected)
                viewModel.dismissContactPicker()
            },
            onDismiss = viewModel::dismissContactPicker,
        )
    }

    if (state.showGroupPicker) {
        ComposeGroupPickerDialog(
            platform = state.platform,
            availableGroups = state.availableGroups,
            initialSelectedIds = state.selectedGroupIds,
            onConfirm = viewModel::applySelectedGroups,
            onDismiss = viewModel::dismissGroupPicker,
        )
    }

    state.inspectingGroupId?.let { targetId ->
        state.selectedGroupSummaries.firstOrNull { it.groupWithMembers.group.id == targetId }?.let { summary ->
            GroupMembersReviewDialog(
                platform = state.platform,
                summary = summary,
                onToggleExcluded = { personId -> viewModel.toggleGroupMemberExcluded(targetId, personId) },
                onRemoveGroup = { viewModel.removeGroup(targetId) },
                onDismiss = viewModel::dismissGroupInspector,
            )
        }
    }

    ComposeScreenContent(
        state = state,
        onBack = onBack,
        onSelectPlatform = viewModel::selectPlatform,
        onRecipientInputChange = viewModel::updateRecipientInput,
        onAddTypedRecipient = viewModel::addTypedRecipient,
        onOpenContactPicker = viewModel::openContactPicker,
        onOpenGroupPicker = viewModel::openGroupPicker,
        onInspectGroup = viewModel::inspectGroup,
        onRemoveGroup = viewModel::removeGroup,
        onRemoveRecipient = viewModel::removeRecipient,
        onTextChange = viewModel::updateText,
        onApplyTemplate = viewModel::applyTemplate,
        onRelationshipClick = { showRelationshipPicker = true },
        onDateClick = { showDatePicker = true },
        onTimeClick = { showTimePicker = true },
        onSelectRecurrence = viewModel::selectRecurrence,
        onToggleWeeklyDay = viewModel::toggleWeeklyDay,
        onAskBeforeSendChange = viewModel::setAskBeforeSend,
        onSave = viewModel::save,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ComposeScreenContent(
    state: ComposeUiState,
    onBack: () -> Unit,
    onSelectPlatform: (Platform) -> Unit,
    onRecipientInputChange: (String) -> Unit,
    onAddTypedRecipient: () -> Unit,
    onOpenContactPicker: () -> Unit = {},
    onOpenGroupPicker: () -> Unit = {},
    onInspectGroup: (Long) -> Unit = {},
    onRemoveGroup: (Long) -> Unit = {},
    onRemoveRecipient: (Recipient) -> Unit,
    onTextChange: (String) -> Unit,
    onApplyTemplate: (MessageTemplate) -> Unit = {},
    onRelationshipClick: () -> Unit = {},
    onDateClick: () -> Unit,
    onTimeClick: () -> Unit,
    onSelectRecurrence: (RecurrenceOption) -> Unit,
    onToggleWeeklyDay: (DayOfWeek) -> Unit,
    onAskBeforeSendChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(
                            if (state.editingId != null) R.string.compose_title_edit else R.string.compose_title_new,
                        ),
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
            )
        },
    ) { padding ->
        if (!state.isLoaded) {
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Dimens.MaxContentWidth)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(Dimens.SpaceLg),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceLg),
            ) {
                PlatformSection(
                    selected = state.platform,
                    installed = state.installedPlatforms,
                    onSelect = onSelectPlatform,
                )

                RecipientsSection(
                    platform = state.platform,
                    recipients = state.recipients,
                    groupSummaries = state.selectedGroupSummaries,
                    resolvedCount = state.resolvedRecipients.size,
                    skippedGroupMemberCount = state.skippedGroupMemberCount,
                    input = state.recipientInput,
                    inputInvalid = state.recipientInputInvalid,
                    validationErrors = state.validationErrors,
                    onInputChange = onRecipientInputChange,
                    onAdd = onAddTypedRecipient,
                    onOpenContactPicker = onOpenContactPicker,
                    onOpenGroupPicker = onOpenGroupPicker,
                    onInspectGroup = onInspectGroup,
                    onRemoveGroup = onRemoveGroup,
                    onRemove = onRemoveRecipient,
                )

                MessageSection(
                    text = state.text,
                    templates = state.suggestedTemplates,
                    selectedRelationship = state.selectedRelationship,
                    validationErrors = state.validationErrors,
                    onTextChange = onTextChange,
                    onApplyTemplate = onApplyTemplate,
                    onRelationshipClick = onRelationshipClick,
                )

                DateTimeSection(
                    state = state,
                    onDateClick = onDateClick,
                    onTimeClick = onTimeClick,
                )

                RecurrenceSection(
                    selected = state.recurrenceOption,
                    weeklyDays = state.weeklyDays,
                    onSelect = onSelectRecurrence,
                    onToggleDay = onToggleWeeklyDay,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = Dimens.SpaceMd)) {
                        Text(
                            text = stringResource(R.string.compose_ask_before_send_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(R.string.compose_ask_before_send_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = state.askBeforeSend,
                        onCheckedChange = onAskBeforeSendChange,
                    )
                }

                Button(
                    onClick = onSave,
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.compose_save))
                }
                Spacer(Modifier.height(Dimens.SpaceLg))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlatformSection(
    selected: Platform,
    installed: Set<Platform>,
    onSelect: (Platform) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm)) {
        Text(
            text = stringResource(R.string.compose_platform_label),
            style = MaterialTheme.typography.titleSmall,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
        ) {
            Platform.entries.forEach { platform ->
                val name = platformName(platform)
                val label = when {
                    platform == Platform.MESSENGER -> "$name (${stringResource(R.string.badge_beta)})"
                    platform !in installed -> "$name (${stringResource(R.string.platform_not_installed)})"
                    else -> name
                }
                FilterChip(
                    selected = selected == platform,
                    onClick = { onSelect(platform) },
                    label = { Text(label) },
                )
            }
        }
        if (selected == Platform.MESSENGER) {
            Text(
                text = stringResource(R.string.compose_messenger_beta_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipientsSection(
    platform: Platform,
    recipients: List<Recipient>,
    groupSummaries: List<SelectedGroupSummary>,
    resolvedCount: Int,
    skippedGroupMemberCount: Int,
    input: String,
    inputInvalid: Boolean,
    validationErrors: Set<ValidationError>,
    onInputChange: (String) -> Unit,
    onAdd: () -> Unit,
    onOpenContactPicker: () -> Unit,
    onOpenGroupPicker: () -> Unit,
    onInspectGroup: (Long) -> Unit,
    onRemoveGroup: (Long) -> Unit,
    onRemove: (Recipient) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm)) {
        Text(
            text = stringResource(R.string.compose_recipients_label),
            style = MaterialTheme.typography.titleSmall,
        )
        val hint = when (platform) {
            Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS -> stringResource(R.string.compose_recipient_hint_phone)
            Platform.TELEGRAM -> stringResource(R.string.compose_recipient_hint_telegram)
            Platform.MESSENGER -> stringResource(R.string.compose_recipient_hint_messenger)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                placeholder = { Text(hint) },
                singleLine = true,
                isError = inputInvalid,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onAdd() }),
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.compose_add_recipient))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            OutlinedButton(
                onClick = onOpenContactPicker,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Filled.PersonSearch,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(Dimens.SpaceXs))
                Text(stringResource(R.string.compose_choose_contacts))
            }
            OutlinedButton(
                onClick = onOpenGroupPicker,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Filled.Groups,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(Dimens.SpaceXs))
                Text(stringResource(R.string.compose_add_group))
            }
        }

        if (inputInvalid || ValidationError.INVALID_RECIPIENT in validationErrors) {
            Text(
                text = stringResource(R.string.err_invalid_recipient),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        } else if (ValidationError.NO_RECIPIENTS in validationErrors) {
            Text(
                text = stringResource(R.string.err_no_recipients),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (groupSummaries.isNotEmpty() || recipients.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
            ) {
                groupSummaries.forEach { summary ->
                    val group = summary.groupWithMembers.group
                    val countLabel = if (summary.includedCount == summary.eligibleCount && summary.incompatibleCount == 0) {
                        "${group.name} (${summary.includedCount})"
                    } else {
                        "${group.name} (${summary.includedCount}/${summary.groupWithMembers.memberCount})"
                    }
                    InputChip(
                        selected = true,
                        onClick = { onInspectGroup(group.id) },
                        leadingIcon = {
                            Icon(
                                imageVector = group.icon.toVector(),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = { Text(countLabel) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.compose_remove_group_cd, group.name),
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { onRemoveGroup(group.id) },
                            )
                        },
                    )
                }
                recipients.forEach { recipient ->
                    InputChip(
                        selected = false,
                        onClick = { onRemove(recipient) },
                        label = { Text(recipient.label) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(
                                    R.string.compose_remove_recipient_cd,
                                    recipient.label,
                                ),
                            )
                        },
                    )
                }
            }
        }

        if (groupSummaries.isNotEmpty() || resolvedCount > 1) {
            val countText = pluralStringResource(R.plurals.compose_recipient_summary, resolvedCount, resolvedCount)
            val summaryText = if (skippedGroupMemberCount > 0) {
                stringResource(
                    R.string.compose_recipient_summary_skipped,
                    countText,
                    skippedGroupMemberCount,
                    platformName(platform),
                )
            } else {
                countText
            }
            Text(
                text = summaryText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageSection(
    text: String,
    templates: List<MessageTemplate>,
    selectedRelationship: Relationship?,
    validationErrors: Set<ValidationError>,
    onTextChange: (String) -> Unit,
    onApplyTemplate: (MessageTemplate) -> Unit,
    onRelationshipClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
        Text(
            text = stringResource(R.string.compose_message_label),
            style = MaterialTheme.typography.titleSmall,
        )
        if (templates.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.compose_templates_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.material3.AssistChip(
                    onClick = onRelationshipClick,
                    label = {
                        Text(
                            if (selectedRelationship != null) {
                                relationshipLabel(selectedRelationship)
                            } else {
                                stringResource(R.string.rel_set_hint)
                            },
                        )
                    },
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
            ) {
                templates.forEach { template ->
                    val label = when (template.tone) {
                        TemplateTone.WARM -> stringResource(R.string.template_tone_warm)
                        TemplateTone.SHORT -> stringResource(R.string.template_tone_short)
                        TemplateTone.FORMAL -> stringResource(R.string.template_tone_formal)
                    }
                    FilterChip(
                        selected = text == template.text,
                        onClick = { onApplyTemplate(template) },
                        label = { Text(label) },
                    )
                }
            }
        }
        val hasError = ValidationError.EMPTY_TEXT in validationErrors ||
            ValidationError.TEXT_TOO_LONG in validationErrors
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            placeholder = { Text(stringResource(R.string.compose_message_hint)) },
            minLines = 4,
            maxLines = 8,
            isError = hasError,
            supportingText = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val errorText = when {
                        ValidationError.EMPTY_TEXT in validationErrors -> stringResource(R.string.err_empty_text)
                        ValidationError.TEXT_TOO_LONG in validationErrors ->
                            stringResource(R.string.err_text_too_long, ValidateMessage.MAX_TEXT_LENGTH)
                        else -> ""
                    }
                    Text(text = errorText)
                    Text(
                        text = stringResource(
                            R.string.compose_char_count,
                            text.length,
                            ValidateMessage.MAX_TEXT_LENGTH,
                        ),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DateTimeSection(
    state: ComposeUiState,
    onDateClick: () -> Unit,
    onTimeClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm)) {
        Text(
            text = stringResource(R.string.compose_when_label),
            style = MaterialTheme.typography.titleSmall,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
        ) {
            OutlinedButton(onClick = onDateClick, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.CalendarToday, contentDescription = null)
                Text(
                    text = formatDate(state.scheduledAt),
                    modifier = Modifier.padding(start = Dimens.SpaceSm),
                )
            }
            OutlinedButton(onClick = onTimeClick, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.AccessTime, contentDescription = null)
                Text(
                    text = formatTime(state.scheduledAt),
                    modifier = Modifier.padding(start = Dimens.SpaceSm),
                )
            }
        }
        if (ValidationError.TIME_IN_PAST in state.validationErrors) {
            Text(
                text = stringResource(R.string.err_time_in_past),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecurrenceSection(
    selected: RecurrenceOption,
    weeklyDays: Set<DayOfWeek>,
    onSelect: (RecurrenceOption) -> Unit,
    onToggleDay: (DayOfWeek) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm)) {
        Text(
            text = stringResource(R.string.compose_repeat_label),
            style = MaterialTheme.typography.titleSmall,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
        ) {
            RecurrenceOption.entries.forEach { option ->
                val label = when (option) {
                    RecurrenceOption.NONE -> stringResource(R.string.recurrence_none)
                    RecurrenceOption.DAILY -> stringResource(R.string.recurrence_daily)
                    RecurrenceOption.WEEKLY -> stringResource(R.string.recurrence_weekly)
                    RecurrenceOption.MONTHLY -> stringResource(R.string.recurrence_monthly)
                    RecurrenceOption.YEARLY -> stringResource(R.string.recurrence_yearly)
                }
                FilterChip(
                    selected = selected == option,
                    onClick = { onSelect(option) },
                    label = { Text(label) },
                )
            }
        }
        if (selected == RecurrenceOption.WEEKLY) {
            val locale = LocalLocale.current.platformLocale
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
            ) {
                DayOfWeek.entries.forEach { day ->
                    FilterChip(
                        selected = day in weeklyDays,
                        onClick = { onToggleDay(day) },
                        label = { Text(day.getDisplayName(TextStyle.NARROW, locale)) },
                    )
                }
            }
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
private fun ComposeScreenPreview() {
    val now = Instant.parse("2026-12-05T00:00:00Z")
    val familyGroup = PeopleGroup(1L, "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = now)
    val mom = Person(1L, "Mom", phoneNumber = "+15551112222", createdAt = now)
    val dad = Person(2L, "Dad", phoneNumber = "+15553334444", createdAt = now)
    AutoTextTheme(dynamicColor = false) {
        ComposeScreenContent(
            state = ComposeUiState(
                isLoaded = true,
                platform = Platform.WHATSAPP,
                installedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
                recipients = listOf(Recipient("+8801712345678", "Alice")),
                selectedGroupSummaries = listOf(
                    SelectedGroupSummary(
                        groupWithMembers = GroupWithMembers(familyGroup, listOf(mom, dad)),
                        eligibleMembers = listOf(mom, dad),
                        incompatibleMembers = emptyList(),
                        excludedMemberIds = emptySet(),
                    ),
                ),
                resolvedRecipients = listOf(
                    Recipient("+8801712345678", "Alice"),
                    Recipient("+15551112222", "Mom"),
                    Recipient("+15553334444", "Dad"),
                ),
                text = "Meeting starts in 15 minutes.",
                recurrenceOption = RecurrenceOption.WEEKLY,
                weeklyDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
            ),
            onBack = {},
            onSelectPlatform = {},
            onRecipientInputChange = {},
            onAddTypedRecipient = {},
            onRemoveRecipient = {},
            onTextChange = {},
            onDateClick = {},
            onTimeClick = {},
            onSelectRecurrence = {},
            onToggleWeeklyDay = {},
            onAskBeforeSendChange = {},
            onSave = {},
        )
    }
}
