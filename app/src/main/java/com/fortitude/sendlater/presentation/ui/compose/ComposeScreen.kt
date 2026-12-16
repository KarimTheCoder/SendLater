package com.fortitude.sendlater.presentation.ui.compose

import android.content.res.Configuration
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
import com.fortitude.sendlater.domain.usecase.ResolvedIndividualRecipient
import com.fortitude.sendlater.domain.usecase.ResolvedSelectedPerson
import com.fortitude.sendlater.domain.usecase.SelectedGroupSummary
import com.fortitude.sendlater.domain.usecase.ValidateMessage
import com.fortitude.sendlater.presentation.ui.components.RelationshipPickerDialog
import com.fortitude.sendlater.presentation.ui.components.formatDate
import com.fortitude.sendlater.presentation.ui.components.formatTime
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
        onEditRecipients = {
            viewModel.stageCurrentSelectionForEdit()
            onEditRecipients()
        },
        onInspectGroup = viewModel::inspectGroup,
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
    onSelectPlatform: (Platform) -> Unit,
    onEditRecipients: () -> Unit = {},
    onInspectGroup: (Long) -> Unit = {},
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
                    hasAnySelection = state.hasAnySelection,
                    resolvedIndividuals = state.resolvedIndividuals,
                    resolvedPeople = state.resolvedPeople,
                    groupSummaries = state.selectedGroupSummaries,
                    resolvedCount = state.resolvedRecipients.size,
                    totalSkippedCount = state.totalSkippedCount,
                    validationErrors = state.validationErrors,
                    onEditRecipients = onEditRecipients,
                    onInspectGroup = onInspectGroup,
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
    hasAnySelection: Boolean,
    resolvedIndividuals: List<ResolvedIndividualRecipient>,
    resolvedPeople: List<ResolvedSelectedPerson>,
    groupSummaries: List<SelectedGroupSummary>,
    resolvedCount: Int,
    totalSkippedCount: Int,
    validationErrors: Set<ValidationError>,
    onEditRecipients: () -> Unit,
    onInspectGroup: (Long) -> Unit,
    onRemoveGroup: (Long) -> Unit,
    onRemovePerson: (Long) -> Unit,
    onRemoveRecipient: (Recipient) -> Unit,
) {
    val platformLabel = platformName(platform)
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.compose_recipients_label),
                style = MaterialTheme.typography.titleSmall,
            )
            OutlinedButton(onClick = onEditRecipients) {
                Icon(
                    imageVector = if (hasAnySelection) Icons.Filled.Edit else Icons.Filled.PersonAdd,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(Dimens.SpaceXs))
                Text(
                    text = stringResource(
                        if (hasAnySelection) R.string.compose_edit_recipients else R.string.compose_add_recipients,
                    ),
                )
            }
        }

        if (ValidationError.INVALID_RECIPIENT in validationErrors) {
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

        if (groupSummaries.isNotEmpty() || resolvedPeople.isNotEmpty() || resolvedIndividuals.isNotEmpty()) {
            val incompatibleColors = InputChipDefaults.inputChipColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                labelColor = MaterialTheme.colorScheme.onErrorContainer,
                leadingIconColor = MaterialTheme.colorScheme.onErrorContainer,
                trailingIconColor = MaterialTheme.colorScheme.onErrorContainer,
            )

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

                resolvedPeople.forEach { resolved ->
                    val person = resolved.person
                    val compatible = resolved.isCompatible
                    val chipLabel = if (compatible) {
                        person.displayName
                    } else {
                        stringResource(R.string.compose_person_no_channel, person.displayName, platformLabel)
                    }
                    InputChip(
                        selected = false,
                        onClick = { onRemovePerson(person.id) },
                        colors = if (compatible) InputChipDefaults.inputChipColors() else incompatibleColors,
                        leadingIcon = if (!compatible) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                        label = { Text(chipLabel) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(
                                    R.string.compose_remove_recipient_cd,
                                    person.displayName,
                                ),
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }

                resolvedIndividuals.forEach { item ->
                    val recipient = item.recipient
                    val compatible = item.isCompatible
                    val chipLabel = if (compatible) {
                        recipient.label
                    } else {
                        stringResource(R.string.compose_recipient_incompatible, recipient.label, platformLabel)
                    }
                    InputChip(
                        selected = false,
                        onClick = { onRemoveRecipient(recipient) },
                        colors = if (compatible) InputChipDefaults.inputChipColors() else incompatibleColors,
                        leadingIcon = if (!compatible) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                        label = { Text(chipLabel) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(
                                    R.string.compose_remove_recipient_cd,
                                    recipient.label,
                                ),
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }
        }

        if (groupSummaries.isNotEmpty() || resolvedCount > 1 || totalSkippedCount > 0) {
            val countText = pluralStringResource(R.plurals.compose_recipient_summary, resolvedCount, resolvedCount)
            val summaryText = if (totalSkippedCount > 0) {
                stringResource(
                    R.string.compose_recipient_summary_skipped,
                    countText,
                    totalSkippedCount,
                    platformLabel,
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

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ComposeScreenPreview() {
    val now = Instant.parse("2026-12-05T00:00:00Z")
    val familyGroup = PeopleGroup(1L, "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = now)
    val mom = Person(1L, "Mom", phoneNumber = "+15551112222", createdAt = now)
    val dad = Person(2L, "Dad", phoneNumber = "+15553334444", createdAt = now)
    val alex = Person(3L, "Alex", messengerHandle = "alex.fb", createdAt = now)
    val alice = Recipient("+8801712345678", "Alice")
    AutoTextTheme(dynamicColor = false) {
        ComposeScreenContent(
            state = ComposeUiState(
                isLoaded = true,
                platform = Platform.WHATSAPP,
                installedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
                recipients = listOf(alice),
                selectedPersonIds = listOf(3L),
                selectedGroupSummaries = listOf(
                    SelectedGroupSummary(
                        groupWithMembers = GroupWithMembers(familyGroup, listOf(mom, dad)),
                        eligibleMembers = listOf(mom, dad),
                        incompatibleMembers = emptyList(),
                        excludedMemberIds = emptySet(),
                    ),
                ),
                resolvedIndividuals = listOf(ResolvedIndividualRecipient(alice, isCompatible = true)),
                resolvedPeople = listOf(ResolvedSelectedPerson(alex, recipient = null)),
                resolvedRecipients = listOf(
                    alice,
                    Recipient("+15551112222", "Mom"),
                    Recipient("+15553334444", "Dad"),
                ),
                totalSkippedCount = 1,
                text = "Meeting starts in 15 minutes.",
                recurrenceOption = RecurrenceOption.WEEKLY,
                weeklyDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
            ),
            onBack = {},
            onSelectPlatform = {},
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
