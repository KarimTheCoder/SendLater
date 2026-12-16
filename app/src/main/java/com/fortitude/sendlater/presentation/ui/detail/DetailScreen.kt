package com.fortitude.sendlater.presentation.ui.detail

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.model.SendOutcome
import com.fortitude.sendlater.presentation.ui.components.MessageStatusChip
import com.fortitude.sendlater.presentation.ui.components.PlatformBadge
import com.fortitude.sendlater.presentation.ui.components.SendOutcomeChip
import com.fortitude.sendlater.presentation.ui.components.failureReasonLabel
import com.fortitude.sendlater.presentation.ui.components.formatInstant
import com.fortitude.sendlater.presentation.ui.components.recurrenceLabel
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@Composable
fun DetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onDuplicate: (Long) -> Unit,
    viewModel: DetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val sendNowQueuedMessage by rememberUpdatedState(stringResource(R.string.detail_send_now_queued))
    val resumeFailedMessage by rememberUpdatedState(stringResource(R.string.snackbar_resumed_failed))

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                DetailEvent.SendNowQueued ->
                    snackbarHostState.showSnackbar(sendNowQueuedMessage)
                DetailEvent.ResumePastFailed ->
                    snackbarHostState.showSnackbar(resumeFailedMessage)
                DetailEvent.Deleted -> onBack()
            }
        }
    }

    if (state.showDeleteDialog) {
        AlertDialog(
            onDismissRequest = viewModel::cancelDelete,
            title = { Text(stringResource(R.string.dialog_delete_title)) },
            text = { Text(stringResource(R.string.dialog_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = viewModel::confirmDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelDelete) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    DetailScreenContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onEdit = { state.message?.id?.let(onEdit) },
        onDuplicate = { state.message?.id?.let(onDuplicate) },
        onTogglePause = viewModel::togglePause,
        onSendNow = viewModel::sendNow,
        onRequestDelete = viewModel::requestDelete,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailScreenContent(
    state: DetailUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onTogglePause: () -> Unit,
    onSendNow: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.detail_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    if (state.message != null) {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.detail_edit))
                        }
                        IconButton(onClick = onRequestDelete) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = stringResource(R.string.action_delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            state.message == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = stringResource(R.string.detail_not_found))
                }
            }
            else -> {
                val message = state.message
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
                        contentPadding = PaddingValues(Dimens.SpaceLg),
                        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
                    ) {
                        item {
                            SummaryCard(message = message)
                        }
                        item {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                            ) {
                                Button(onClick = onSendNow) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                                    Text(
                                        text = stringResource(R.string.detail_send_now),
                                        modifier = Modifier.padding(start = Dimens.SpaceXs),
                                    )
                                }
                                if (message.status == MessageStatus.SCHEDULED || message.status == MessageStatus.PAUSED) {
                                    val paused = message.status == MessageStatus.PAUSED
                                    OutlinedButton(onClick = onTogglePause) {
                                        Icon(
                                            imageVector = if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                            contentDescription = null,
                                        )
                                        Text(
                                            text = stringResource(
                                                if (paused) R.string.detail_resume else R.string.detail_pause,
                                            ),
                                            modifier = Modifier.padding(start = Dimens.SpaceXs),
                                        )
                                    }
                                }
                                OutlinedButton(onClick = onDuplicate) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null)
                                    Text(
                                        text = stringResource(R.string.detail_duplicate),
                                        modifier = Modifier.padding(start = Dimens.SpaceXs),
                                    )
                                }
                            }
                        }
                        item {
                            Text(
                                text = stringResource(R.string.detail_logs_header),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(top = Dimens.SpaceSm),
                            )
                        }
                        if (state.logs.isEmpty()) {
                            item {
                                Text(
                                    text = stringResource(R.string.detail_logs_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            items(state.logs, key = { it.id }) { log ->
                                LogItemCard(log = log)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryCard(message: ScheduledMessage) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.SpaceLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlatformBadge(platform = message.platform)
                MessageStatusChip(status = message.status)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
            ) {
                message.recipients.forEach { recipient ->
                    AssistChip(onClick = {}, label = { Text(recipient.label) })
                }
            }

            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyLarge,
            )

            Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
                MetadataRow(
                    label = stringResource(R.string.detail_next_fire),
                    value = message.nextFireAt?.let { formatInstant(it, message.zoneId) }
                        ?: stringResource(R.string.detail_never),
                )
                MetadataRow(
                    label = stringResource(R.string.compose_repeat_label),
                    value = recurrenceLabel(message.recurrence),
                )
                MetadataRow(
                    label = stringResource(R.string.detail_last_sent),
                    value = message.lastSentAt?.let { formatInstant(it, message.zoneId) }
                        ?: stringResource(R.string.detail_never),
                )
                Text(
                    text = stringResource(
                        if (message.askBeforeSend) R.string.detail_send_mode_ask else R.string.detail_send_mode_auto,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LogItemCard(log: SendLog) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = log.recipient.label, style = MaterialTheme.typography.titleSmall)
                SendOutcomeChip(outcome = log.outcome)
            }
            log.reason?.let { reason ->
                Text(
                    text = failureReasonLabel(reason),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                text = formatInstant(log.attemptedAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetailPreview() {
    val msg = ScheduledMessage(
        id = 1L,
        platform = Platform.WHATSAPP_BUSINESS,
        recipients = listOf(Recipient("+8801712345678", "Client A")),
        text = "Reminder: invoice #1042 is due tomorrow.",
        anchor = LocalDateTime.parse("2026-12-03T10:00"),
        zoneId = ZoneId.of("UTC"),
        recurrence = Recurrence.Monthly,
        nextFireAt = Instant.parse("2026-12-03T10:00:00Z"),
        status = MessageStatus.SCHEDULED,
        askBeforeSend = false,
        createdAt = Instant.parse("2026-12-01T10:00:00Z"),
    )
    AutoTextTheme(dynamicColor = false) {
        DetailScreenContent(
            state = DetailUiState(
                isLoading = false,
                message = msg,
                logs = listOf(
                    SendLog(
                        id = 1L,
                        messageId = 1L,
                        platform = Platform.WHATSAPP_BUSINESS,
                        recipient = Recipient("+8801712345678", "Client A"),
                        text = msg.text,
                        attemptedAt = Instant.parse("2026-12-02T10:00:00Z"),
                        outcome = SendOutcome.SENT,
                    ),
                ),
            ),
            snackbarHostState = SnackbarHostState(),
            onBack = {},
            onEdit = {},
            onDuplicate = {},
            onTogglePause = {},
            onSendNow = {},
            onRequestDelete = {},
        )
    }
}
