package com.fortitude.sendlater.presentation.ui.home

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.FailureReason
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.model.SendOutcome
import com.fortitude.sendlater.presentation.ui.calendar.CalendarTab
import com.fortitude.sendlater.presentation.ui.calendar.ComposePrefill
import com.fortitude.sendlater.presentation.ui.components.MessageStatusChip
import com.fortitude.sendlater.presentation.ui.groups.GroupsTab
import com.fortitude.sendlater.presentation.ui.components.PlatformBadge
import com.fortitude.sendlater.presentation.ui.components.ScheduledEmptyIllustration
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
fun HomeScreen(
    onNewMessage: () -> Unit,
    onMessageClick: (Long) -> Unit,
    onSettingsClick: () -> Unit,
    onFixSetupClick: () -> Unit,
    onOpenComposePrefill: (ComposePrefill) -> Unit = {},
    onOpenComposeFromSelection: () -> Unit = {},
    onGroupClick: (Long) -> Unit = {},
    initialTab: HomeTab = HomeTab.HOME,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resumeFailedMessage by rememberUpdatedState(stringResource(R.string.snackbar_resumed_failed))

    LaunchedEffect(initialTab) {
        if (initialTab != HomeTab.HOME) {
            viewModel.selectTab(initialTab)
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshCapabilities()
        onPauseOrDispose { }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                HomeEvent.ResumePastFailed ->
                    snackbarHostState.showSnackbar(resumeFailedMessage)
            }
        }
    }

    if (state.pendingDeleteId != null) {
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

    HomeScreenContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onSelectTab = viewModel::selectTab,
        onSelectScheduledSubTab = viewModel::selectScheduledSubTab,
        onNewMessage = onNewMessage,
        onMessageClick = onMessageClick,
        onTogglePause = viewModel::togglePause,
        onRequestDelete = viewModel::requestDelete,
        onSettingsClick = onSettingsClick,
        onFixSetupClick = onFixSetupClick,
        calendarContent = {
            CalendarTab(
                onOpenComposePrefill = onOpenComposePrefill,
                onOpenScheduledMessage = onMessageClick,
            )
        },
        groupsContent = {
            GroupsTab(
                onGroupClick = onGroupClick,
                onOpenComposeFromSelection = onOpenComposeFromSelection,
            )
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreenContent(
    state: HomeUiState,
    snackbarHostState: SnackbarHostState,
    onSelectTab: (HomeTab) -> Unit,
    onNewMessage: () -> Unit,
    onMessageClick: (Long) -> Unit,
    onTogglePause: (ScheduledMessage) -> Unit,
    onRequestDelete: (Long) -> Unit,
    onSettingsClick: () -> Unit,
    onFixSetupClick: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectScheduledSubTab: (ScheduledSubTab) -> Unit = {},
    calendarContent: @Composable () -> Unit = {},
    groupsContent: @Composable () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.home_settings_cd),
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                HomeTab.entries.forEach { tab ->
                    val (icon, labelRes) = when (tab) {
                        HomeTab.HOME -> Icons.Filled.Home to R.string.home_tab_home
                        HomeTab.SCHEDULED -> Icons.Filled.Schedule to R.string.home_tab_scheduled
                        HomeTab.CALENDAR -> Icons.Filled.CalendarMonth to R.string.home_tab_calendar
                        HomeTab.GROUPS -> Icons.Filled.Groups to R.string.home_tab_people
                    }
                    NavigationBarItem(
                        selected = state.selectedTab == tab,
                        onClick = { onSelectTab(tab) },
                        icon = { Icon(icon, contentDescription = null) },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onNewMessage) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Message,
                    contentDescription = stringResource(R.string.home_new_message_cd),
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val columns = if (maxWidth >= Dimens.WideBreakpoint) 2 else 1
                    val bannerText = when {
                        !state.accessibilityEnabled -> stringResource(R.string.home_banner_a11y_off)
                        !state.exactAlarmsEnabled -> stringResource(R.string.home_banner_exact_off)
                        else -> null
                    }

                    when (state.selectedTab) {
                        HomeTab.HOME -> ScheduledList(
                            messages = state.messages,
                            columns = columns,
                            bannerText = bannerText,
                            onFixSetupClick = onFixSetupClick,
                            onMessageClick = onMessageClick,
                            onTogglePause = onTogglePause,
                            onRequestDelete = onRequestDelete,
                        )
                        HomeTab.SCHEDULED -> ScheduledTabSection(
                            selectedSubTab = state.selectedScheduledSubTab,
                            onSelectSubTab = onSelectScheduledSubTab,
                            messages = state.messages,
                            history = state.history,
                            columns = columns,
                            onMessageClick = onMessageClick,
                            onTogglePause = onTogglePause,
                            onRequestDelete = onRequestDelete,
                        )
                        HomeTab.CALENDAR -> calendarContent()
                        HomeTab.GROUPS -> groupsContent()
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduledTabSection(
    selectedSubTab: ScheduledSubTab,
    onSelectSubTab: (ScheduledSubTab) -> Unit,
    messages: List<ScheduledMessage>,
    history: List<SendLog>,
    columns: Int,
    onMessageClick: (Long) -> Unit,
    onTogglePause: (ScheduledMessage) -> Unit,
    onRequestDelete: (Long) -> Unit,
) {
    val pagerState = rememberPagerState(
        initialPage = selectedSubTab.ordinal,
        pageCount = { ScheduledSubTab.entries.size },
    )
    val currentSubTab by rememberUpdatedState(selectedSubTab)
    val currentOnSelectSubTab by rememberUpdatedState(onSelectSubTab)

    LaunchedEffect(selectedSubTab) {
        if (pagerState.targetPage != selectedSubTab.ordinal) {
            pagerState.animateScrollToPage(selectedSubTab.ordinal)
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        val settled = ScheduledSubTab.entries[pagerState.settledPage]
        if (settled != currentSubTab) {
            currentOnSelectSubTab(settled)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = pagerState.targetPage) {
            ScheduledSubTab.entries.forEach { subTab ->
                val labelRes = when (subTab) {
                    ScheduledSubTab.PENDING -> R.string.scheduled_tab_pending
                    ScheduledSubTab.HISTORY -> R.string.scheduled_tab_history
                }
                Tab(
                    selected = pagerState.targetPage == subTab.ordinal,
                    onClick = { onSelectSubTab(subTab) },
                    text = {
                        Text(
                            text = stringResource(labelRes),
                            maxLines = 1,
                        )
                    },
                )
            }
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            when (ScheduledSubTab.entries[page]) {
                ScheduledSubTab.PENDING -> ScheduledList(
                    messages = messages,
                    columns = columns,
                    bannerText = null,
                    onFixSetupClick = {},
                    onMessageClick = onMessageClick,
                    onTogglePause = onTogglePause,
                    onRequestDelete = onRequestDelete,
                )
                ScheduledSubTab.HISTORY -> HistoryList(
                    history = history,
                    columns = columns,
                    onMessageClick = onMessageClick,
                )
            }
        }
    }
}

@Composable
private fun ScheduledList(
    messages: List<ScheduledMessage>,
    columns: Int,
    bannerText: String?,
    onFixSetupClick: () -> Unit,
    onMessageClick: (Long) -> Unit,
    onTogglePause: (ScheduledMessage) -> Unit,
    onRequestDelete: (Long) -> Unit,
) {
    if (messages.isEmpty()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (bannerText != null) {
                SetupBanner(
                    text = bannerText,
                    onFixSetupClick = onFixSetupClick,
                    modifier = Modifier.padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceSm),
                )
            }
            EmptyState(
                title = stringResource(R.string.home_empty_scheduled_title),
                body = stringResource(R.string.home_empty_scheduled_body),
                illustration = { ScheduledEmptyIllustration() },
            )
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(Dimens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (bannerText != null) {
            item(span = { GridItemSpan(columns) }) {
                SetupBanner(
                    text = bannerText,
                    onFixSetupClick = onFixSetupClick,
                    modifier = Modifier.padding(bottom = Dimens.SpaceXs),
                )
            }
        }
        items(messages, key = { it.id }) { message ->
            ScheduledMessageCard(
                message = message,
                onClick = { onMessageClick(message.id) },
                onTogglePause = { onTogglePause(message) },
                onDelete = { onRequestDelete(message.id) },
            )
        }
    }
}

@Composable
private fun HistoryList(
    history: List<SendLog>,
    columns: Int,
    onMessageClick: (Long) -> Unit,
) {
    if (history.isEmpty()) {
        EmptyState(
            title = stringResource(R.string.home_empty_history_title),
            body = stringResource(R.string.home_empty_history_body),
        )
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(Dimens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(history, key = { it.id }) { log ->
            HistoryCard(
                log = log,
                onClick = { onMessageClick(log.messageId) },
            )
        }
    }
}

@Composable
private fun SetupBanner(
    text: String,
    onFixSetupClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.SpaceMd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onFixSetupClick) {
                Text(text = stringResource(R.string.home_banner_fix))
            }
        }
    }
}

@Composable
private fun ScheduledMessageCard(
    message: ScheduledMessage,
    onClick: () -> Unit,
    onTogglePause: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.SpaceLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlatformBadge(platform = message.platform)
                MessageStatusChip(status = message.status)
            }

            Text(
                text = message.recipients.joinToString(", ") { it.label },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            ) {
                Icon(
                    imageVector = if (message.isRecurring) Icons.Filled.Repeat else Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    val timeText = formatInstant(message.nextFireAt ?: message.anchorInstant, message.zoneId)
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = recurrenceLabel(message.recurrence),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (message.askBeforeSend) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.home_ask_badge),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                if (message.status == MessageStatus.SCHEDULED || message.status == MessageStatus.PAUSED) {
                    val isPaused = message.status == MessageStatus.PAUSED
                    IconButton(onClick = onTogglePause) {
                        Icon(
                            imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = stringResource(
                                if (isPaused) R.string.home_resume_cd else R.string.home_pause_cd,
                            ),
                        )
                    }
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.home_delete_cd),
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(
    log: SendLog,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.SpaceLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlatformBadge(platform = log.platform)
                SendOutcomeChip(outcome = log.outcome)
            }
            Text(
                text = log.recipient.label,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = log.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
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

@Composable
private fun EmptyState(
    title: String,
    body: String,
    illustration: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.SpaceXl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (illustration != null) {
                illustration()
                Spacer(Modifier.height(Dimens.SpaceLg))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Dimens.SpaceSm))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScheduledEmptyPreview() {
    AutoTextTheme(dynamicColor = false) {
        HomeScreenContent(
            state = HomeUiState(
                isLoading = false,
                messages = emptyList(),
                accessibilityEnabled = false,
            ),
            snackbarHostState = SnackbarHostState(),
            onSelectTab = {},
            onNewMessage = {},
            onMessageClick = {},
            onTogglePause = {},
            onRequestDelete = {},
            onSettingsClick = {},
            onFixSetupClick = {},
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScheduledPreview() {
    val sample = ScheduledMessage(
        id = 1L,
        platform = Platform.WHATSAPP,
        recipients = listOf(Recipient("+8801712345678", "Alice")),
        text = "Happy birthday! Wishing you a wonderful year ahead.",
        anchor = LocalDateTime.parse("2026-12-03T00:00"),
        zoneId = ZoneId.of("UTC"),
        recurrence = Recurrence.Yearly,
        nextFireAt = Instant.parse("2026-12-03T00:00:00Z"),
        status = MessageStatus.SCHEDULED,
        askBeforeSend = false,
        createdAt = Instant.parse("2026-12-02T12:00:00Z"),
    )
    AutoTextTheme(dynamicColor = false) {
        HomeScreenContent(
            state = HomeUiState(
                isLoading = false,
                messages = listOf(sample),
                accessibilityEnabled = false,
            ),
            snackbarHostState = SnackbarHostState(),
            onSelectTab = {},
            onNewMessage = {},
            onMessageClick = {},
            onTogglePause = {},
            onRequestDelete = {},
            onSettingsClick = {},
            onFixSetupClick = {},
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScheduledPendingPreview() {
    val sample = ScheduledMessage(
        id = 1L,
        platform = Platform.WHATSAPP,
        recipients = listOf(Recipient("+8801712345678", "Alice")),
        text = "Happy birthday! Wishing you a wonderful year ahead.",
        anchor = LocalDateTime.parse("2026-12-03T00:00"),
        zoneId = ZoneId.of("UTC"),
        recurrence = Recurrence.Yearly,
        nextFireAt = Instant.parse("2026-12-03T00:00:00Z"),
        status = MessageStatus.SCHEDULED,
        askBeforeSend = false,
        createdAt = Instant.parse("2026-12-02T12:00:00Z"),
    )
    AutoTextTheme(dynamicColor = false) {
        HomeScreenContent(
            state = HomeUiState(
                isLoading = false,
                selectedTab = HomeTab.SCHEDULED,
                selectedScheduledSubTab = ScheduledSubTab.PENDING,
                messages = listOf(sample),
            ),
            snackbarHostState = SnackbarHostState(),
            onSelectTab = {},
            onNewMessage = {},
            onMessageClick = {},
            onTogglePause = {},
            onRequestDelete = {},
            onSettingsClick = {},
            onFixSetupClick = {},
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeHistoryPreview() {
    val log = SendLog(
        id = 1L,
        messageId = 1L,
        platform = Platform.TELEGRAM,
        recipient = Recipient("@bob_dev", "Bob"),
        text = "Standing meeting starts in 10 minutes.",
        attemptedAt = Instant.parse("2026-12-02T14:00:00Z"),
        outcome = SendOutcome.FAILED,
        reason = FailureReason.TIMEOUT,
    )
    AutoTextTheme(dynamicColor = false) {
        HomeScreenContent(
            state = HomeUiState(
                isLoading = false,
                selectedTab = HomeTab.SCHEDULED,
                selectedScheduledSubTab = ScheduledSubTab.HISTORY,
                history = listOf(log),
            ),
            snackbarHostState = SnackbarHostState(),
            onSelectTab = {},
            onNewMessage = {},
            onMessageClick = {},
            onTogglePause = {},
            onRequestDelete = {},
            onSettingsClick = {},
            onFixSetupClick = {},
        )
    }
}
