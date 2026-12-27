package com.fortitude.sendlater.presentation.ui.home

import android.Manifest
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.CalendarViewMode
import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.FailureReason
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.model.SendOutcome
import com.fortitude.sendlater.presentation.ui.calendar.CalendarTab
import com.fortitude.sendlater.presentation.ui.calendar.CalendarViewModel
import com.fortitude.sendlater.presentation.ui.calendar.ComposePrefill
import com.fortitude.sendlater.presentation.ui.groups.GroupsTab
import com.fortitude.sendlater.presentation.ui.components.PlatformBadge
import com.fortitude.sendlater.presentation.ui.components.PlatformIcon
import com.fortitude.sendlater.presentation.ui.components.PlatformLogo
import com.fortitude.sendlater.presentation.ui.components.ScheduledEmptyIllustration
import com.fortitude.sendlater.presentation.ui.components.ScheduledMessageCard
import com.fortitude.sendlater.presentation.ui.components.SendOutcomeChip
import com.fortitude.sendlater.presentation.ui.components.failureReasonLabel
import com.fortitude.sendlater.presentation.ui.components.formatInstant
import com.fortitude.sendlater.presentation.ui.components.formatTopBarDate
import com.fortitude.sendlater.presentation.ui.components.platformAccent
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import java.time.Instant
import java.time.LocalDate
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
    val calendarViewModel: CalendarViewModel? = if (state.selectedTab == HomeTab.CALENDAR) {
        hiltViewModel()
    } else {
        null
    }
    val calendarState = calendarViewModel?.uiState?.collectAsStateWithLifecycle()?.value

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onContactsPermissionResult()
    }

    BackHandler(enabled = state.selectedTab == HomeTab.HOME && state.contactSearchQuery.isNotBlank()) {
        viewModel.clearContactSearch()
    }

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
        onSettingsClick = onSettingsClick,
        onFixSetupClick = onFixSetupClick,
        onContactSearchQueryChange = viewModel::updateContactSearchQuery,
        onClearContactSearch = viewModel::clearContactSearch,
        onContactSearchResultClick = { result ->
            viewModel.stageComposeForSearchResult(result)
            onOpenComposeFromSelection()
        },
        onQuickScheduleClick = { candidate ->
            viewModel.stageComposeForQuickSchedule(candidate)
            onOpenComposeFromSelection()
        },
        onRequestContactsPermission = {
            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        },
        calendarViewMode = calendarState?.viewMode ?: CalendarViewMode.HORIZONTAL_DAY,
        showCalendarViewSwitcher = state.selectedTab == HomeTab.CALENDAR && (calendarState?.hasAnyPermission == true),
        onSelectCalendarViewMode = { mode -> calendarViewModel?.setViewMode(mode) },
        calendarContent = {
            CalendarTab(
                onOpenComposePrefill = onOpenComposePrefill,
                onOpenScheduledMessage = onMessageClick,
                viewModel = requireNotNull(calendarViewModel),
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
    onSettingsClick: () -> Unit,
    onFixSetupClick: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectScheduledSubTab: (ScheduledSubTab) -> Unit = {},
    onContactSearchQueryChange: (String) -> Unit = {},
    onClearContactSearch: () -> Unit = {},
    onContactSearchResultClick: (HomeContactSearchResult) -> Unit = {},
    onQuickScheduleClick: (HomeQuickScheduleCandidate) -> Unit = {},
    onRequestContactsPermission: () -> Unit = {},
    calendarViewMode: CalendarViewMode = CalendarViewMode.HORIZONTAL_DAY,
    showCalendarViewSwitcher: Boolean = false,
    onSelectCalendarViewMode: (CalendarViewMode) -> Unit = {},
    calendarContent: @Composable () -> Unit = {},
    groupsContent: @Composable () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.app_logo),
                            contentDescription = null,
                            modifier = Modifier.size(34.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatTopBarDate(state.today),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    if (showCalendarViewSwitcher) {
                        CalendarViewModeSwitcher(
                            selectedMode = calendarViewMode,
                            onSelectMode = onSelectCalendarViewMode,
                            modifier = Modifier.padding(end = Dimens.SpaceXs),
                        )
                    }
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
            val pendingCount = state.pendingMessageCount
            val scheduledBadgeCd = if (pendingCount > 0) {
                pluralStringResource(
                    R.plurals.home_tab_scheduled_pending_cd,
                    pendingCount,
                    pendingCount,
                )
            } else {
                null
            }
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
                        icon = {
                            NavTabIcon(
                                icon = icon,
                                badgeCount = if (tab == HomeTab.SCHEDULED) pendingCount else 0,
                                badgeContentDescription = if (tab == HomeTab.SCHEDULED) scheduledBadgeCd else null,
                            )
                        },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (state.selectedTab != HomeTab.CALENDAR) {
                FloatingActionButton(onClick = onNewMessage) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Message,
                        contentDescription = stringResource(R.string.home_new_message_cd),
                    )
                }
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
                        HomeTab.HOME -> HomeTabSection(
                            query = state.contactSearchQuery,
                            results = state.contactSearchResults,
                            quickScheduleCandidate = state.quickScheduleCandidate,
                            hasContactsPermission = state.hasContactsPermission,
                            isLoadingContacts = state.isLoadingContacts,
                            bannerText = bannerText,
                            onQueryChange = onContactSearchQueryChange,
                            onClearQuery = onClearContactSearch,
                            onResultClick = onContactSearchResultClick,
                            onQuickScheduleClick = onQuickScheduleClick,
                            onRequestContactsPermission = onRequestContactsPermission,
                            onFixSetupClick = onFixSetupClick,
                        )
                        HomeTab.SCHEDULED -> ScheduledTabSection(
                            selectedSubTab = state.selectedScheduledSubTab,
                            onSelectSubTab = onSelectScheduledSubTab,
                            messages = state.messages,
                            history = state.history,
                            columns = columns,
                            bannerText = bannerText,
                            onFixSetupClick = onFixSetupClick,
                            onMessageClick = onMessageClick,
                            onTogglePause = onTogglePause,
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
private fun CalendarViewModeSwitcher(
    selectedMode: CalendarViewMode,
    onSelectMode: (CalendarViewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            CalendarViewModeSegment(
                selected = selectedMode == CalendarViewMode.HORIZONTAL_DAY,
                icon = Icons.Filled.ViewWeek,
                contentDescription = stringResource(R.string.calendar_view_horizontal_cd),
                onClick = { onSelectMode(CalendarViewMode.HORIZONTAL_DAY) },
            )
            CalendarViewModeSegment(
                selected = selectedMode == CalendarViewMode.MONTH,
                icon = Icons.Filled.CalendarMonth,
                contentDescription = stringResource(R.string.calendar_view_month_cd),
                onClick = { onSelectMode(CalendarViewMode.MONTH) },
            )
        }
    }
}

@Composable
private fun CalendarViewModeSegment(
    selected: Boolean,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val tint = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .size(width = 38.dp, height = 34.dp)
            .clip(CircleShape)
            .background(bgColor)
            .semantics { this.contentDescription = contentDescription }
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun NavTabIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
    badgeContentDescription: String? = null,
) {
    val badgeText = formatPendingBadgeCount(badgeCount)
    if (badgeText == null) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = modifier,
        )
        return
    }
    BadgedBox(
        modifier = modifier,
        badge = {
            Badge(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = if (badgeContentDescription != null) {
                    Modifier.clearAndSetSemantics {
                        contentDescription = badgeContentDescription
                    }
                } else {
                    Modifier
                },
            ) {
                Text(text = badgeText)
            }
        },
    ) {
        Icon(imageVector = icon, contentDescription = null)
    }
}

@Composable
private fun HomeTabSection(
    query: String,
    results: List<HomeContactSearchResult>,
    quickScheduleCandidate: HomeQuickScheduleCandidate?,
    hasContactsPermission: Boolean,
    isLoadingContacts: Boolean,
    bannerText: String?,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onResultClick: (HomeContactSearchResult) -> Unit,
    onQuickScheduleClick: (HomeQuickScheduleCandidate) -> Unit,
    onRequestContactsPermission: () -> Unit,
    onFixSetupClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .widthIn(max = Dimens.MaxContentWidth)
            .fillMaxSize(),
    ) {
        HomeContactSearchBar(
            query = query,
            onQueryChange = onQueryChange,
            onClear = onClearQuery,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceSm),
        )

        if (query.isBlank()) {
            if (bannerText != null) {
                SetupBanner(
                    text = bannerText,
                    onFixSetupClick = onFixSetupClick,
                    modifier = Modifier.padding(
                        horizontal = Dimens.SpaceLg,
                        vertical = Dimens.SpaceSm,
                    ),
                )
            }
            return
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                top = Dimens.SpaceXs,
                bottom = 88.dp,
            ),
        ) {
            if (isLoadingContacts && results.isEmpty()) {
                item("loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Dimens.SpaceXl),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            items(items = results, key = { it.key }) { result ->
                HomeContactResultRow(
                    result = result,
                    onClick = { onResultClick(result) },
                )
            }

            if (quickScheduleCandidate != null) {
                item("quick_schedule") {
                    HomeQuickScheduleRow(
                        candidate = quickScheduleCandidate,
                        onClick = { onQuickScheduleClick(quickScheduleCandidate) },
                    )
                }
            }

            if (!hasContactsPermission) {
                item("contacts_permission") {
                    HomeContactsPermissionCard(
                        onGrantClick = onRequestContactsPermission,
                        modifier = Modifier.padding(
                            horizontal = Dimens.SpaceLg,
                            vertical = Dimens.SpaceSm,
                        ),
                    )
                }
            }

            if (!isLoadingContacts && results.isEmpty() && quickScheduleCandidate == null && hasContactsPermission) {
                item("empty_search") {
                    Text(
                        text = stringResource(R.string.home_search_contacts_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceXl),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeContactSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    Surface(
        modifier = modifier.heightIn(min = 48.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Dimens.SpaceLg, end = if (query.isNotEmpty()) Dimens.SpaceXs else Dimens.SpaceLg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = Dimens.SpaceSm),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.home_search_contacts_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.select_recipients_clear_search_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeContactResultRow(
    result: HomeContactSearchResult,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val initial = result.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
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
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = result.displayName,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (result.subtitle.isNotBlank()) {
                Text(
                    text = result.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (result.platforms.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                result.platforms.forEach { platform ->
                    PlatformIcon(
                        platform = platform,
                        tint = platformAccent(platform),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeQuickScheduleRow(
    candidate: HomeQuickScheduleCandidate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val typeLabel = when {
        candidate.fromLink && candidate.inferredPlatform == Platform.WHATSAPP ->
            stringResource(R.string.select_recipients_add_manual_whatsapp_link)
        candidate.fromLink && candidate.inferredPlatform == Platform.TELEGRAM ->
            stringResource(R.string.select_recipients_add_manual_telegram_link)
        candidate.fromLink && candidate.inferredPlatform == Platform.MESSENGER ->
            stringResource(R.string.select_recipients_add_manual_messenger_link)
        candidate.isPhoneNumber ->
            stringResource(R.string.select_recipients_add_manual_phone)
        else ->
            stringResource(R.string.select_recipients_add_manual_telegram)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
    ) {
        if (candidate.inferredPlatform != null) {
            PlatformLogo(
                platform = candidate.inferredPlatform,
                modifier = Modifier.size(40.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PersonAdd,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.home_search_quick_schedule, candidate.recipient.address),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = typeLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HomeContactsPermissionCard(
    onGrantClick: () -> Unit,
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
                imageVector = Icons.Filled.Contacts,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_search_contacts_permission_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = stringResource(R.string.home_search_contacts_permission_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            TextButton(onClick = onGrantClick) {
                Text(text = stringResource(R.string.calendar_grant_action))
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
    bannerText: String?,
    onFixSetupClick: () -> Unit,
    onMessageClick: (Long) -> Unit,
    onTogglePause: (ScheduledMessage) -> Unit,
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
                    bannerText = bannerText,
                    onFixSetupClick = onFixSetupClick,
                    onMessageClick = onMessageClick,
                    onTogglePause = onTogglePause,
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
private fun NavTabIconBadgePreview() {
    AutoTextTheme(dynamicColor = false) {
        Surface {
            Row(
                modifier = Modifier.padding(Dimens.SpaceLg),
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXl),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavTabIcon(
                    icon = Icons.Filled.Schedule,
                    badgeCount = 0,
                )
                NavTabIcon(
                    icon = Icons.Filled.Schedule,
                    badgeCount = 3,
                    badgeContentDescription = "3 pending messages",
                )
                NavTabIcon(
                    icon = Icons.Filled.Schedule,
                    badgeCount = 120,
                    badgeContentDescription = "120 pending messages",
                )
            }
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
                selectedTab = HomeTab.SCHEDULED,
                selectedScheduledSubTab = ScheduledSubTab.PENDING,
                messages = emptyList(),
                accessibilityEnabled = false,
                today = LocalDate.of(2026, 12, 25),
            ),
            snackbarHostState = SnackbarHostState(),
            onSelectTab = {},
            onNewMessage = {},
            onMessageClick = {},
            onTogglePause = {},
            onSettingsClick = {},
            onFixSetupClick = {},
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeTabPreview() {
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
                today = LocalDate.of(2026, 12, 25),
            ),
            snackbarHostState = SnackbarHostState(),
            onSelectTab = {},
            onNewMessage = {},
            onMessageClick = {},
            onTogglePause = {},
            onSettingsClick = {},
            onFixSetupClick = {},
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeTabSearchingPreview() {
    val savedPerson = Person(
        id = 1L,
        displayName = "Alice Rahman",
        phoneNumber = "+8801712345678",
        telegramHandle = "@alice_dev",
        createdAt = Instant.parse("2026-12-01T00:00:00Z"),
    )
    val deviceContact = DeviceContactCandidate(
        contactId = 2L,
        displayName = "Alina Karim",
        phoneNumber = "+8801812345678",
        label = "Mobile",
        availablePlatforms = setOf(Platform.WHATSAPP),
    )
    AutoTextTheme(dynamicColor = false) {
        HomeScreenContent(
            state = HomeUiState(
                isLoading = false,
                selectedTab = HomeTab.HOME,
                contactSearchQuery = "ali",
                contactSearchResults = listOf(
                    HomeContactSearchResult.SavedPerson(
                        person = savedPerson,
                        subtitle = "+8801712345678 · @alice_dev",
                        platforms = listOf(Platform.WHATSAPP, Platform.TELEGRAM),
                    ),
                    HomeContactSearchResult.DeviceContact(
                        contact = deviceContact,
                        subtitle = "+8801812345678 · Mobile",
                        platforms = listOf(Platform.WHATSAPP),
                    ),
                ),
                quickScheduleCandidate = HomeQuickScheduleCandidate(
                    recipient = Recipient("+15551234567"),
                    inferredPlatform = null,
                    isPhoneNumber = true,
                    fromLink = false,
                ),
                hasContactsPermission = false,
                today = LocalDate.of(2026, 12, 25),
            ),
            snackbarHostState = SnackbarHostState(),
            onSelectTab = {},
            onNewMessage = {},
            onMessageClick = {},
            onTogglePause = {},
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
                today = LocalDate.of(2026, 12, 25),
            ),
            snackbarHostState = SnackbarHostState(),
            onSelectTab = {},
            onNewMessage = {},
            onMessageClick = {},
            onTogglePause = {},
            onSettingsClick = {},
            onFixSetupClick = {},
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeCalendarSwitcherPreview() {
    AutoTextTheme(dynamicColor = false) {
        HomeScreenContent(
            state = HomeUiState(
                isLoading = false,
                selectedTab = HomeTab.CALENDAR,
                today = LocalDate.of(2026, 12, 25),
            ),
            snackbarHostState = SnackbarHostState(),
            onSelectTab = {},
            onNewMessage = {},
            onMessageClick = {},
            onTogglePause = {},
            onSettingsClick = {},
            onFixSetupClick = {},
            calendarViewMode = CalendarViewMode.HORIZONTAL_DAY,
            showCalendarViewSwitcher = true,
            calendarContent = {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Calendar tab content",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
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
                today = LocalDate.of(2026, 12, 25),
            ),
            snackbarHostState = SnackbarHostState(),
            onSelectTab = {},
            onNewMessage = {},
            onMessageClick = {},
            onTogglePause = {},
            onSettingsClick = {},
            onFixSetupClick = {},
        )
    }
}
