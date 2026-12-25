package com.fortitude.sendlater.presentation.ui.compose

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.MessageTemplate
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.model.TemplateTone
import com.fortitude.sendlater.domain.model.ValidationError
import com.fortitude.sendlater.domain.usecase.ResolvedGroupMember
import com.fortitude.sendlater.domain.usecase.ResolvedIndividualRecipient
import com.fortitude.sendlater.domain.usecase.ResolvedSelectedPerson
import com.fortitude.sendlater.domain.usecase.SelectedGroupSummary
import com.fortitude.sendlater.domain.usecase.ValidateMessage
import com.fortitude.sendlater.presentation.ui.components.PlatformIcon
import com.fortitude.sendlater.presentation.ui.components.RelationshipPickerDialog
import com.fortitude.sendlater.presentation.ui.components.formatDate
import com.fortitude.sendlater.presentation.ui.components.formatTime
import com.fortitude.sendlater.presentation.ui.components.platformAccent
import com.fortitude.sendlater.presentation.ui.components.platformName
import com.fortitude.sendlater.presentation.ui.components.relationshipLabel
import com.fortitude.sendlater.presentation.ui.groups.toVector
import com.fortitude.sendlater.presentation.ui.recipients.RecipientSelection
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.TextStyle

private sealed interface PlatformPickerTarget {
    data class Direct(val recipient: Recipient) : PlatformPickerTarget
    data class SavedPerson(val personId: Long) : PlatformPickerTarget
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeScreen(
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    onEditRecipients: () -> Unit = {},
    incomingSelection: RecipientSelection? = null,
    onConsumeIncomingSelection: () -> Unit = {},
    viewModel: ComposeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showRelationshipPicker by remember { mutableStateOf(false) }
    var platformPickerTarget by remember { mutableStateOf<PlatformPickerTarget?>(null) }

    LaunchedEffect(incomingSelection) {
        val selection = incomingSelection ?: return@LaunchedEffect
        viewModel.applyRecipientSelection(selection)
        onConsumeIncomingSelection()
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

    state.inspectingGroupId?.let { targetId ->
        state.selectedGroupSummaries.firstOrNull { it.groupWithMembers.group.id == targetId }?.let { summary ->
            GroupMembersReviewDialog(
                summary = summary,
                installedPlatforms = state.installedPlatforms,
                onToggleExcluded = { personId -> viewModel.toggleGroupMemberExcluded(targetId, personId) },
                onToggleMemberPlatform = viewModel::togglePersonPlatform,
                onRemoveGroup = { viewModel.removeGroup(targetId) },
                onDismiss = viewModel::dismissGroupInspector,
            )
        }
    }

    when (val target = platformPickerTarget) {
        is PlatformPickerTarget.Direct -> {
            val resolved = state.resolvedIndividuals.firstOrNull { it.recipient == target.recipient }
            if (resolved != null) {
                RecipientPlatformPickerDialog(
                    title = resolved.recipient.label,
                    selectedPlatforms = resolved.platforms.toSet(),
                    supportedPlatforms = resolved.supportedPlatforms,
                    installedPlatforms = state.installedPlatforms,
                    addressForPlatform = { resolved.recipient.address },
                    unavailableReason = { platform ->
                        when (platform) {
                            Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS ->
                                stringResource(R.string.compose_platform_requires_phone)
                            Platform.TELEGRAM, Platform.MESSENGER ->
                                stringResource(R.string.compose_platform_requires_handle)
                        }
                    },
                    onTogglePlatform = { platform ->
                        viewModel.toggleRecipientPlatform(resolved.recipient, platform)
                    },
                    onDismiss = { platformPickerTarget = null },
                )
            }
        }
        is PlatformPickerTarget.SavedPerson -> {
            val resolved = state.resolvedPeople.firstOrNull { it.person.id == target.personId }
            if (resolved != null) {
                RecipientPlatformPickerDialog(
                    title = resolved.person.displayName,
                    selectedPlatforms = resolved.platforms.toSet(),
                    supportedPlatforms = resolved.supportedPlatforms,
                    installedPlatforms = state.installedPlatforms,
                    addressForPlatform = { platform -> resolved.person.recipientFor(platform)?.address },
                    unavailableReason = { platform ->
                        stringResource(R.string.compose_platform_no_channel, platformName(platform))
                    },
                    onTogglePlatform = { platform ->
                        viewModel.togglePersonPlatform(resolved.person.id, platform)
                    },
                    onDismiss = { platformPickerTarget = null },
                )
            }
        }
        null -> Unit
    }

    ComposeScreenContent(
        state = state,
        onBack = onBack,
        onEditRecipients = {
            viewModel.stageCurrentSelectionForEdit()
            onEditRecipients()
        },
        onInspectGroup = viewModel::inspectGroup,
        onPickRecipientPlatform = { recipient -> platformPickerTarget = PlatformPickerTarget.Direct(recipient) },
        onPickPersonPlatform = { personId -> platformPickerTarget = PlatformPickerTarget.SavedPerson(personId) },
        onRemoveGroup = viewModel::removeGroup,
        onRemovePerson = viewModel::removeSelectedPerson,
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
    onEditRecipients: () -> Unit = {},
    onInspectGroup: (Long) -> Unit = {},
    onPickRecipientPlatform: (Recipient) -> Unit = {},
    onPickPersonPlatform: (Long) -> Unit = {},
    onRemoveGroup: (Long) -> Unit = {},
    onRemovePerson: (Long) -> Unit = {},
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
                        text = stringResource(R.string.compose_title),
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
                    if (state.isLoaded) {
                        OutlinedButton(
                            onClick = onEditRecipients,
                            contentPadding = PaddingValues(horizontal = Dimens.SpaceMd, vertical = Dimens.SpaceXs),
                            modifier = Modifier.padding(end = Dimens.SpaceMd),
                        ) {
                            Icon(
                                imageVector = if (state.hasAnySelection) Icons.Filled.Edit else Icons.Filled.PersonAdd,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(Dimens.SpaceXs))
                            Text(
                                text = stringResource(
                                    if (state.hasAnySelection) {
                                        R.string.compose_edit_recipients
                                    } else {
                                        R.string.compose_add_recipients
                                    },
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (state.isLoaded) {
                ComposeBottomBar(
                    askBeforeSend = state.askBeforeSend,
                    isSaving = state.isSaving,
                    onAskBeforeSendChange = onAskBeforeSendChange,
                    onSave = onSave,
                )
            }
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
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Dimens.MaxContentWidth)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = Dimens.SpaceSm),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceLg),
            ) {
                RecipientsSection(
                    resolvedIndividuals = state.resolvedIndividuals,
                    resolvedPeople = state.resolvedPeople,
                    groupSummaries = state.selectedGroupSummaries,
                    activePlatforms = state.activePlatforms,
                    resolvedCount = state.resolvedRecipients.size,
                    totalSkippedCount = state.totalSkippedCount,
                    validationErrors = state.validationErrors,
                    onInspectGroup = onInspectGroup,
                    onPickRecipientPlatform = onPickRecipientPlatform,
                    onPickPersonPlatform = onPickPersonPlatform,
                    onRemoveGroup = onRemoveGroup,
                    onRemovePerson = onRemovePerson,
                    onRemoveRecipient = onRemoveRecipient,
                )

                MessageSection(
                    text = state.text,
                    templates = state.suggestedTemplates,
                    selectedRelationship = state.selectedRelationship,
                    validationErrors = state.validationErrors,
                    onTextChange = onTextChange,
                    onApplyTemplate = onApplyTemplate,
                    onRelationshipClick = onRelationshipClick,
                    modifier = Modifier.padding(horizontal = Dimens.SpaceLg),
                )

                DateTimeSection(
                    state = state,
                    onDateClick = onDateClick,
                    onTimeClick = onTimeClick,
                    modifier = Modifier.padding(horizontal = Dimens.SpaceLg),
                )

                RecurrenceSection(
                    selected = state.recurrenceOption,
                    weeklyDays = state.weeklyDays,
                    onSelect = onSelectRecurrence,
                    onToggleDay = onToggleWeeklyDay,
                )
            }
        }
    }
}

@Composable
private fun ComposeBottomBar(
    askBeforeSend: Boolean,
    isSaving: Boolean,
    onAskBeforeSendChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 3.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Dimens.MaxContentWidth)
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceMd),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
            ) {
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
                        checked = askBeforeSend,
                        onCheckedChange = onAskBeforeSendChange,
                    )
                }

                Button(
                    onClick = onSave,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.compose_save))
                }
            }
        }
    }
}

@Composable
private fun RecipientsSection(
    resolvedIndividuals: List<ResolvedIndividualRecipient>,
    resolvedPeople: List<ResolvedSelectedPerson>,
    groupSummaries: List<SelectedGroupSummary>,
    activePlatforms: List<Platform>,
    resolvedCount: Int,
    totalSkippedCount: Int,
    validationErrors: Set<ValidationError>,
    onInspectGroup: (Long) -> Unit,
    onPickRecipientPlatform: (Recipient) -> Unit,
    onPickPersonPlatform: (Long) -> Unit,
    onRemoveGroup: (Long) -> Unit,
    onRemovePerson: (Long) -> Unit,
    onRemoveRecipient: (Recipient) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm)) {
        Text(
            text = stringResource(R.string.compose_recipients_label),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = Dimens.SpaceLg),
        )

        if (ValidationError.INVALID_RECIPIENT in validationErrors) {
            Text(
                text = stringResource(R.string.err_invalid_recipient),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = Dimens.SpaceLg),
            )
        } else if (ValidationError.NO_RECIPIENTS in validationErrors) {
            Text(
                text = stringResource(R.string.err_no_recipients),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = Dimens.SpaceLg),
            )
        }

        if (groupSummaries.isNotEmpty() || resolvedPeople.isNotEmpty() || resolvedIndividuals.isNotEmpty()) {
            val incompatibleColors = InputChipDefaults.inputChipColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                labelColor = MaterialTheme.colorScheme.onErrorContainer,
                leadingIconColor = MaterialTheme.colorScheme.onErrorContainer,
                trailingIconColor = MaterialTheme.colorScheme.onErrorContainer,
            )

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = Dimens.SpaceLg),
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            ) {
                items(
                    items = groupSummaries,
                    key = { "group_${it.groupWithMembers.group.id}" },
                ) { summary ->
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
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = countLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (summary.activePlatforms.isNotEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        summary.activePlatforms.forEach { platform ->
                                            PlatformIcon(
                                                platform = platform,
                                                tint = platformAccent(platform),
                                                contentDescription = platformName(platform),
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.compose_remove_group_cd, group.name),
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onRemoveGroup(group.id) },
                            )
                        },
                    )
                }

                items(
                    items = resolvedPeople,
                    key = { "person_${it.person.id}" },
                ) { resolved ->
                    val person = resolved.person
                    val compatible = resolved.isCompatible
                    if (compatible) {
                        InputChip(
                            selected = false,
                            onClick = { onPickPersonPlatform(person.id) },
                            label = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = person.displayName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        resolved.platforms.forEach { platform ->
                                            PlatformIcon(
                                                platform = platform,
                                                tint = platformAccent(platform),
                                                contentDescription = platformName(platform),
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(
                                        R.string.compose_remove_recipient_cd,
                                        person.displayName,
                                    ),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onRemovePerson(person.id) },
                                )
                            },
                        )
                    } else {
                        InputChip(
                            selected = false,
                            onClick = { onRemovePerson(person.id) },
                            colors = incompatibleColors,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.compose_person_no_methods, person.displayName),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(
                                        R.string.compose_remove_recipient_cd,
                                        person.displayName,
                                    ),
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                }

                items(
                    items = resolvedIndividuals,
                    key = { "direct_${it.recipient.address}" },
                ) { item ->
                    val recipient = item.recipient
                    val compatible = item.isCompatible
                    if (compatible) {
                        InputChip(
                            selected = false,
                            onClick = { onPickRecipientPlatform(recipient) },
                            label = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = recipient.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        item.platforms.forEach { platform ->
                                            PlatformIcon(
                                                platform = platform,
                                                tint = platformAccent(platform),
                                                contentDescription = platformName(platform),
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(
                                        R.string.compose_remove_recipient_cd,
                                        recipient.label,
                                    ),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onRemoveRecipient(recipient) },
                                )
                            },
                        )
                    } else {
                        InputChip(
                            selected = false,
                            onClick = { onRemoveRecipient(recipient) },
                            colors = incompatibleColors,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.compose_recipient_invalid, recipient.label),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(
                                        R.string.compose_remove_recipient_cd,
                                        recipient.label,
                                    ),
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                }
            }
        }

        if (groupSummaries.isNotEmpty() || resolvedCount > 1 || totalSkippedCount > 0) {
            val countText = pluralStringResource(R.plurals.compose_recipient_summary, resolvedCount, resolvedCount)
            val summaryText = if (totalSkippedCount > 0) {
                stringResource(
                    R.string.compose_recipient_summary_skipped_generic,
                    countText,
                    totalSkippedCount,
                )
            } else {
                countText
            }
            Text(
                text = summaryText,
                style = MaterialTheme.typography.bodySmall,
                color = if (resolvedCount == 0 && totalSkippedCount > 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(horizontal = Dimens.SpaceLg),
            )
        }

        if (Platform.MESSENGER in activePlatforms) {
            Text(
                text = stringResource(R.string.compose_messenger_beta_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Dimens.SpaceLg),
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
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
    ) {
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
                AssistChip(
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
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
    ) {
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

@Composable
private fun RecurrenceSection(
    selected: RecurrenceOption,
    weeklyDays: Set<DayOfWeek>,
    onSelect: (RecurrenceOption) -> Unit,
    onToggleDay: (DayOfWeek) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
    ) {
        Text(
            text = stringResource(R.string.compose_repeat_label),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = Dimens.SpaceLg),
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = Dimens.SpaceLg),
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            items(
                items = RecurrenceOption.entries,
                key = { it.name },
            ) { option ->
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
                    label = { Text(text = label, maxLines = 1) },
                )
            }
        }
        if (selected == RecurrenceOption.WEEKLY) {
            val locale = LocalLocale.current.platformLocale
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = Dimens.SpaceLg),
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
            ) {
                items(
                    items = DayOfWeek.entries,
                    key = { it.name },
                ) { day ->
                    FilterChip(
                        selected = day in weeklyDays,
                        onClick = { onToggleDay(day) },
                        label = { Text(text = day.getDisplayName(TextStyle.NARROW, locale), maxLines = 1) },
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ComposeScreenPreview() {
    val now = Instant.parse("2026-12-05T00:00:00Z")
    val familyGroup = PeopleGroup(1L, "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = now)
    val mom = Person(1L, "Mom", phoneNumber = "+15551112222", createdAt = now)
    val alex = Person(2L, "Alex", messengerHandle = "alex.fb", createdAt = now)
    val alice = Recipient("+8801712345678", "Alice")
    AutoTextTheme(dynamicColor = false) {
        ComposeScreenContent(
            state = ComposeUiState(
                isLoaded = true,
                installedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM, Platform.MESSENGER),
                recipients = listOf(alice),
                selectedGroupIds = listOf(1L),
                selectedGroupSummaries = listOf(
                    SelectedGroupSummary(
                        groupWithMembers = GroupWithMembers(familyGroup, listOf(mom, alex)),
                        members = listOf(
                            ResolvedGroupMember(
                                person = mom,
                                platforms = listOf(Platform.WHATSAPP),
                                supportedPlatforms = listOf(Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS, Platform.TELEGRAM),
                                recipientsByPlatform = mapOf(Platform.WHATSAPP to Recipient("+15551112222", "Mom")),
                                isIncluded = true,
                            ),
                            ResolvedGroupMember(
                                person = alex,
                                platforms = listOf(Platform.MESSENGER),
                                supportedPlatforms = listOf(Platform.MESSENGER),
                                recipientsByPlatform = mapOf(Platform.MESSENGER to Recipient("alex.fb", "Alex")),
                                isIncluded = true,
                            ),
                        ),
                        excludedMemberIds = emptySet(),
                    ),
                ),
                resolvedIndividuals = listOf(
                    ResolvedIndividualRecipient(
                        recipient = alice,
                        platforms = listOf(Platform.WHATSAPP, Platform.TELEGRAM),
                        supportedPlatforms = listOf(Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS, Platform.TELEGRAM),
                        isCompatible = true,
                    ),
                ),
                recipientsByPlatform = mapOf(
                    Platform.WHATSAPP to listOf(alice, Recipient("+15551112222", "Mom")),
                    Platform.TELEGRAM to listOf(alice),
                    Platform.MESSENGER to listOf(Recipient("alex.fb", "Alex")),
                ),
                activePlatforms = listOf(Platform.WHATSAPP, Platform.TELEGRAM, Platform.MESSENGER),
                resolvedRecipients = listOf(
                    alice,
                    Recipient("+15551112222", "Mom"),
                    alice,
                    Recipient("alex.fb", "Alex"),
                ),
                text = "Happy birthday! Wishing you a wonderful year ahead.",
                recurrenceOption = RecurrenceOption.YEARLY,
            ),
            onBack = {},
            onEditRecipients = {},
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
