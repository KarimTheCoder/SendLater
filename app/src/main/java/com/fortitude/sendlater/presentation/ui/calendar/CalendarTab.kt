package com.fortitude.sendlater.presentation.ui.calendar

import android.Manifest
import android.content.res.Configuration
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ScheduleSend
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.CalendarViewMode
import com.fortitude.sendlater.domain.model.DateSource
import com.fortitude.sendlater.domain.model.GroupSuggestion
import com.fortitude.sendlater.domain.model.HiddenDateRule
import com.fortitude.sendlater.domain.model.ImportantDate
import com.fortitude.sendlater.domain.model.OccasionType
import com.fortitude.sendlater.domain.model.PhoneOption
import com.fortitude.sendlater.domain.model.UpcomingImportantDate
import com.fortitude.sendlater.presentation.ui.components.RelationshipPickerDialog
import com.fortitude.sendlater.presentation.ui.components.formatDate
import com.fortitude.sendlater.presentation.ui.components.formatTime
import com.fortitude.sendlater.presentation.ui.components.relationshipLabel
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

private val occurrenceFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

@Composable
fun CalendarTab(
    onOpenComposePrefill: (ComposePrefill) -> Unit,
    onOpenScheduledMessage: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refresh()
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is CalendarEvent.OpenCompose -> onOpenComposePrefill(event.prefill)
            }
        }
    }

    state.pendingPhonePickerEvent?.let { pickerItem ->
        PhoneNumberPickerDialog(
            item = pickerItem,
            onSelectPhone = { phone -> viewModel.onPhoneSelected(pickerItem, phone) },
            onDismiss = viewModel::dismissPhonePicker,
        )
    }

    state.pendingRelationshipItem?.let { relItem ->
        RelationshipPickerDialog(
            selected = relItem.relationship,
            onSelect = { rel -> viewModel.selectRelationship(relItem, rel) },
            onDismiss = viewModel::dismissRelationshipPicker,
        )
    }

    state.pendingScheduledPickerItem?.let { holidayItem ->
        ScheduledMessagesPickerDialog(
            item = holidayItem,
            onSelectMessage = { msgId ->
                viewModel.dismissScheduledPicker()
                onOpenScheduledMessage(msgId)
            },
            onDismiss = viewModel::dismissScheduledPicker,
        )
    }

    CalendarTabContent(
        state = state,
        onRequestBothPermissions = {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALENDAR),
            )
        },
        onRequestContactsPermission = {
            permissionLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS))
        },
        onRequestCalendarPermission = {
            permissionLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR))
        },
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        onVisibleMonthChange = viewModel::setVisibleMonth,
        onJumpToToday = viewModel::jumpToToday,
        onSelectDate = viewModel::selectDate,
        onSelectFilter = viewModel::selectFilter,
        onToggleShowHidden = viewModel::toggleShowHidden,
        onScheduleClick = viewModel::onScheduleClick,
        onOpenScheduledMessages = { item ->
            val messages = item.scheduledMessages
            when {
                messages.size > 1 -> viewModel.openScheduledPicker(item)
                messages.size == 1 -> onOpenScheduledMessage(messages.first().id)
                else -> item.scheduledMessageId?.let(onOpenScheduledMessage)
            }
        },
        onHideForYear = viewModel::hideForYear,
        onIgnorePermanently = viewModel::ignorePermanently,
        onUnhide = { item -> viewModel.unhide(item.date.eventKey) },
        onRelationshipClick = viewModel::openRelationshipPicker,
        onAcceptSuggestion = viewModel::acceptSuggestion,
        onDismissSuggestion = viewModel::dismissSuggestion,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarTabContent(
    state: CalendarUiState,
    onRequestBothPermissions: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToToday: () -> Unit,
    onSelectDate: (LocalDate?) -> Unit,
    onToggleShowHidden: () -> Unit,
    onScheduleClick: (UpcomingImportantDate) -> Unit,
    onOpenScheduledMessage: (Long) -> Unit = {},
    onHideForYear: (UpcomingImportantDate) -> Unit,
    onIgnorePermanently: (UpcomingImportantDate) -> Unit,
    onUnhide: (UpcomingImportantDate) -> Unit,
    modifier: Modifier = Modifier,
    onVisibleMonthChange: (YearMonth) -> Unit = {},
    onSelectFilter: (CalendarFilter) -> Unit = {},
    onOpenScheduledMessages: ((UpcomingImportantDate) -> Unit)? = null,
    onRelationshipClick: (UpcomingImportantDate) -> Unit = {},
    onAcceptSuggestion: (GroupSuggestion) -> Unit = {},
    onDismissSuggestion: (GroupSuggestion) -> Unit = {},
) {
    if (!state.hasAnyPermission) {
        CalendarPermissionCard(
            onConnectBoth = onRequestBothPermissions,
            onConnectContactsOnly = onRequestContactsPermission,
            onConnectCalendarOnly = onRequestCalendarPermission,
            modifier = modifier,
        )
        return
    }

    if (state.isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(state.viewMode) {
        listState.scrollToItem(0)
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (state.viewMode == CalendarViewMode.HORIZONTAL_DAY) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    HorizontalDayStrip(
                        today = state.today,
                        selectedMonth = state.selectedMonth,
                        selectedDate = state.selectedDate,
                        dateMarkers = state.dateMarkers,
                        onJumpToToday = onJumpToToday,
                        onSelectDate = onSelectDate,
                        onVisibleMonthChange = onVisibleMonthChange,
                        modifier = Modifier
                            .widthIn(max = Dimens.MaxContentWidth)
                            .fillMaxWidth(),
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .widthIn(max = Dimens.MaxContentWidth)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = Dimens.SpaceLg,
                top = Dimens.SpaceMd,
                end = Dimens.SpaceLg,
                bottom = Dimens.SpaceXl,
            ),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
        ) {
            if (!state.hasContactsPermission) {
                item("partial_contacts") {
                    PartialPermissionBanner(
                        text = stringResource(R.string.calendar_partial_contacts_missing),
                        onGrant = onRequestContactsPermission,
                    )
                }
            } else if (!state.hasCalendarPermission) {
                item("partial_calendar") {
                    PartialPermissionBanner(
                        text = stringResource(R.string.calendar_partial_calendar_missing),
                        onGrant = onRequestCalendarPermission,
                    )
                }
            }

            if (state.viewMode == CalendarViewMode.MONTH) {
                item("month_grid") {
                    MonthCalendarGrid(
                        month = state.selectedMonth,
                        today = state.today,
                        selectedDate = state.selectedDate,
                        markers = state.dayMarkers,
                        onPreviousMonth = onPreviousMonth,
                        onNextMonth = onNextMonth,
                        onJumpToToday = onJumpToToday,
                        onSelectDate = onSelectDate,
                    )
                }
            }

            item("category_filter_row") {
                CalendarCategoryFilterRow(
                    selected = state.selectedFilter,
                    onSelectFilter = onSelectFilter,
                )
            }

            if (state.selectedDate != null || state.hiddenCount > 0) {
                item("filter_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (state.selectedDate != null) {
                            AssistChip(
                                onClick = { onSelectDate(null) },
                                label = { Text(stringResource(R.string.calendar_clear_date_filter)) },
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        if (state.hiddenCount > 0) {
                            FilterChip(
                                selected = state.showHidden,
                                onClick = onToggleShowHidden,
                                label = { Text("${stringResource(R.string.calendar_show_hidden)} (${state.hiddenCount})") },
                            )
                        }
                    }
                }
            }

            val handleOpenScheduled: (UpcomingImportantDate) -> Unit = { item ->
                if (onOpenScheduledMessages != null) {
                    onOpenScheduledMessages(item)
                } else {
                    item.scheduledMessageId?.let(onOpenScheduledMessage)
                }
            }

            val bannerKeys = if (state.upcomingHolidays.isNotEmpty()) {
                state.upcomingHolidays.mapTo(hashSetOf()) { it.date.eventKey }
            } else {
                emptySet()
            }
            val remainingEvents = if (bannerKeys.isEmpty()) {
                state.visibleEvents
            } else {
                state.visibleEvents.filterNot { it.date.eventKey in bannerKeys }
            }

            if (state.upcomingHolidays.isNotEmpty()) {
                item("upcoming_holidays_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.calendar_section_upcoming_holidays),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (state.totalHolidayCount > state.upcomingHolidays.size) {
                            TextButton(onClick = { onSelectFilter(CalendarFilter.HOLIDAYS) }) {
                                Text(stringResource(R.string.calendar_action_view_all))
                            }
                        }
                    }
                }
                items(
                    items = state.upcomingHolidays,
                    key = { "upcoming_holiday_${it.date.eventKey}" },
                ) { item ->
                    ImportantDateCard(
                        item = item,
                        onScheduleClick = { onScheduleClick(item) },
                        onOpenScheduledMessage = { handleOpenScheduled(item) },
                        onHideForYear = { onHideForYear(item) },
                        onIgnorePermanently = { onIgnorePermanently(item) },
                        onUnhide = { onUnhide(item) },
                        onRelationshipClick = { onRelationshipClick(item) },
                        onAcceptSuggestion = { item.groupSuggestion?.let(onAcceptSuggestion) },
                        onDismissSuggestion = { item.groupSuggestion?.let(onDismissSuggestion) },
                    )
                }
                if (remainingEvents.isNotEmpty()) {
                    item("upcoming_dates_header") {
                        Text(
                            text = stringResource(R.string.calendar_section_upcoming_dates),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = Dimens.SpaceXs),
                        )
                    }
                }
            }

            if (state.visibleEvents.isEmpty()) {
                item("empty") {
                    val emptyTitle = if (state.selectedFilter == CalendarFilter.HOLIDAYS && state.selectedDate == null) {
                        stringResource(R.string.calendar_holiday_empty_title)
                    } else {
                        stringResource(R.string.calendar_empty_title)
                    }
                    val emptyBody = when {
                        state.selectedDate != null -> stringResource(R.string.calendar_empty_filtered_body)
                        state.selectedFilter == CalendarFilter.HOLIDAYS -> stringResource(R.string.calendar_holiday_empty_body)
                        else -> stringResource(R.string.calendar_empty_body)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Dimens.SpaceXl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = emptyTitle,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(Dimens.SpaceXs))
                        Text(
                            text = emptyBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                items(
                    items = remainingEvents,
                    key = { it.date.eventKey },
                ) { item ->
                    ImportantDateCard(
                        item = item,
                        onScheduleClick = { onScheduleClick(item) },
                        onOpenScheduledMessage = { handleOpenScheduled(item) },
                        onHideForYear = { onHideForYear(item) },
                        onIgnorePermanently = { onIgnorePermanently(item) },
                        onUnhide = { onUnhide(item) },
                        onRelationshipClick = { onRelationshipClick(item) },
                        onAcceptSuggestion = { item.groupSuggestion?.let(onAcceptSuggestion) },
                        onDismissSuggestion = { item.groupSuggestion?.let(onDismissSuggestion) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarPermissionCard(
    onConnectBoth: () -> Unit,
    onConnectContactsOnly: () -> Unit,
    onConnectCalendarOnly: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(Dimens.SpaceLg),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier.widthIn(max = Dimens.MaxContentWidth),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(
                modifier = Modifier.padding(Dimens.SpaceXl),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Filled.Cake,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                )
                Text(
                    text = stringResource(R.string.calendar_connect_title),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.calendar_connect_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Button(onClick = onConnectBoth, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.calendar_connect_both))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                ) {
                    OutlinedButton(onClick = onConnectContactsOnly, modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.calendar_connect_contacts_only),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(onClick = onConnectCalendarOnly, modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.calendar_connect_calendar_only),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PartialPermissionBanner(
    text: String,
    onGrant: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(Dimens.SpaceMd),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.SpaceMd, vertical = Dimens.SpaceSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onGrant) {
                Text(stringResource(R.string.calendar_grant_action))
            }
        }
    }
}

@Composable
private fun HorizontalDayStrip(
    today: LocalDate,
    selectedMonth: YearMonth,
    selectedDate: LocalDate?,
    dateMarkers: Map<LocalDate, CalendarDayMarker>,
    onJumpToToday: () -> Unit,
    onSelectDate: (LocalDate?) -> Unit,
    onVisibleMonthChange: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalLocale.current.platformLocale
    val monthFormatter = remember(locale) { DateTimeFormatter.ofPattern("MMMM yyyy", locale) }
    val stripStart = remember(today) { today.minusDays(CalendarViewModel.STRIP_DAYS_BEFORE) }
    val days = remember(today) {
        (-CalendarViewModel.STRIP_DAYS_BEFORE..CalendarViewModel.STRIP_DAYS_AFTER).map { offset ->
            today.plusDays(offset)
        }
    }
    val todayIndex = CalendarViewModel.STRIP_DAYS_BEFORE.toInt()
    val focusDate = (
        selectedDate ?: if (selectedMonth == YearMonth.from(today)) today else selectedMonth.atDay(1)
        ).coerceIn(stripStart, days.last())
    val focusIndex = ChronoUnit.DAYS.between(stripStart, focusDate).toInt()
    val initialFirstIndex = if (focusDate == today || selectedDate != null) {
        (focusIndex - 1).coerceAtLeast(0)
    } else {
        focusIndex
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialFirstIndex)
    val coroutineScope = rememberCoroutineScope()
    val displayedMonth by remember(listState, days) {
        derivedStateOf {
            val anchorIdx = (listState.firstVisibleItemIndex + 1).coerceAtMost(days.lastIndex)
            YearMonth.from(days[anchorIdx])
        }
    }

    LaunchedEffect(displayedMonth) {
        onVisibleMonthChange(displayedMonth)
    }

    Column(
        modifier = modifier.padding(top = Dimens.SpaceXs, bottom = Dimens.SpaceSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.SpaceLg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = displayedMonth.atDay(1).format(monthFormatter),
                style = MaterialTheme.typography.titleMedium,
            )
            AssistChip(
                onClick = {
                    onJumpToToday()
                    coroutineScope.launch {
                        listState.animateScrollToItem((todayIndex - 1).coerceAtLeast(0))
                    }
                },
                label = { Text(stringResource(R.string.calendar_today_chip)) },
            )
        }

        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = Dimens.SpaceLg),
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            items(
                items = days,
                key = { it.toEpochDay() },
            ) { date ->
                HorizontalDayCell(
                    date = date,
                    today = today,
                    isSelected = selectedDate == date,
                    marker = dateMarkers[date],
                    onClick = { onSelectDate(date) },
                )
            }
        }
    }
}

@Composable
private fun HorizontalDayCell(
    date: LocalDate,
    today: LocalDate,
    isSelected: Boolean,
    marker: CalendarDayMarker?,
    onClick: () -> Unit,
) {
    val locale = LocalLocale.current.platformLocale
    val isToday = date == today
    val isPast = date.isBefore(today)
    val isMonthStart = date.dayOfMonth == 1

    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isToday -> MaterialTheme.colorScheme.primaryContainer
        isPast -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.6f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val dayNumberColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isToday -> MaterialTheme.colorScheme.onPrimaryContainer
        isPast -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val topLabelColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isMonthStart -> MaterialTheme.colorScheme.primary
        isToday -> MaterialTheme.colorScheme.onPrimaryContainer
        isPast -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val topLabel = remember(date, locale, isMonthStart) {
        if (isMonthStart) {
            date.month.getDisplayName(TextStyle.SHORT, locale)
        } else {
            date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
        }
    }

    Column(
        modifier = Modifier
            .width(52.dp)
            .height(72.dp)
            .clip(RoundedCornerShape(Dimens.SpaceMd))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(vertical = Dimens.SpaceXs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Text(
            text = topLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isMonthStart) FontWeight.SemiBold else FontWeight.Normal,
            color = topLabelColor,
            maxLines = 1,
        )
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
            color = dayNumberColor,
        )
        Box(
            modifier = Modifier.height(7.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (marker != null && (marker.hasUnscheduled || marker.hasScheduled || marker.hasHoliday)) {
                val hasPersonal = marker.hasUnscheduled || marker.hasScheduled
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasPersonal) {
                        val dotColor = when {
                            isSelected -> MaterialTheme.colorScheme.onPrimary
                            marker.hasUnscheduled -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.tertiary
                        }
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                    }
                    if (marker.hasHoliday) {
                        val holidayDotColor = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.secondary
                        }
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(holidayDotColor),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthCalendarGrid(
    month: YearMonth,
    today: LocalDate,
    selectedDate: LocalDate?,
    markers: Map<Int, CalendarDayMarker>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToToday: () -> Unit,
    onSelectDate: (LocalDate?) -> Unit,
) {
    val locale = LocalLocale.current.platformLocale
    val monthFormatter = remember(locale) { DateTimeFormatter.ofPattern("MMMM yyyy", locale) }
    val firstDayOffset = month.atDay(1).dayOfWeek.value % 7 // Sunday = 0 .. Saturday = 6
    val totalDays = month.lengthOfMonth()
    val rows = (firstDayOffset + totalDays + 6) / 7
    val weekdayOrder = remember {
        listOf(
            DayOfWeek.SUNDAY,
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
            DayOfWeek.SATURDAY,
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(Dimens.SpaceMd)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPreviousMonth) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.calendar_prev_month_cd),
                    )
                }
                Text(
                    text = month.atDay(1).format(monthFormatter),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                AssistChip(
                    onClick = onJumpToToday,
                    label = { Text(stringResource(R.string.calendar_today_chip)) },
                )
                IconButton(onClick = onNextMonth) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.calendar_next_month_cd),
                    )
                }
            }

            Spacer(Modifier.height(Dimens.SpaceXs))
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayOrder.forEach { day ->
                    Text(
                        text = day.getDisplayName(TextStyle.NARROW, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(Modifier.height(Dimens.SpaceXs))
            for (row in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (col in 0 until 7) {
                        val dayNum = row * 7 + col - firstDayOffset + 1
                        if (dayNum !in 1..totalDays) {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1.1f))
                        } else {
                            val cellDate = month.atDay(dayNum)
                            val isSelected = selectedDate == cellDate
                            val isToday = today == cellDate
                            val marker = markers[dayNum]
                            DayCell(
                                dayNumber = dayNum,
                                isSelected = isSelected,
                                isToday = isToday,
                                marker = marker,
                                onClick = { onSelectDate(cellDate) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    dayNumber: Int,
    isSelected: Boolean,
    isToday: Boolean,
    marker: CalendarDayMarker?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isToday -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val textColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isToday -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = modifier
            .aspectRatio(1.1f)
            .padding(2.dp)
            .clip(CircleShape)
            .background(bgColor)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = dayNumber.toString(),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
            color = textColor,
        )
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier.height(5.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (marker != null && (marker.hasUnscheduled || marker.hasScheduled || marker.hasHoliday)) {
                val hasPersonal = marker.hasUnscheduled || marker.hasScheduled
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasPersonal) {
                        val dotColor = when {
                            isSelected -> MaterialTheme.colorScheme.onPrimary
                            marker.hasUnscheduled -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.tertiary
                        }
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                    }
                    if (marker.hasHoliday) {
                        val holidayDotColor = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.secondary
                        }
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(holidayDotColor),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarCategoryFilterRow(
    selected: CalendarFilter,
    onSelectFilter: (CalendarFilter) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
    ) {
        CalendarFilter.entries.forEach { filter ->
            val labelRes = when (filter) {
                CalendarFilter.ALL -> R.string.calendar_filter_all
                CalendarFilter.HOLIDAYS -> R.string.calendar_filter_holidays
                CalendarFilter.PERSONAL -> R.string.calendar_filter_personal
            }
            FilterChip(
                selected = selected == filter,
                onClick = { onSelectFilter(filter) },
                label = { Text(stringResource(labelRes)) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportantDateCard(
    item: UpcomingImportantDate,
    onScheduleClick: () -> Unit,
    onOpenScheduledMessage: () -> Unit,
    onHideForYear: () -> Unit,
    onIgnorePermanently: () -> Unit,
    onUnhide: () -> Unit,
    onRelationshipClick: () -> Unit,
    onAcceptSuggestion: () -> Unit,
    onDismissSuggestion: () -> Unit,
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
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            ) {
                val (icon, occasionLabel) = when (item.date.occasion) {
                    OccasionType.BIRTHDAY -> Icons.Filled.Cake to stringResource(R.string.occasion_birthday)
                    OccasionType.ANNIVERSARY -> Icons.Filled.Favorite to stringResource(R.string.occasion_anniversary)
                    OccasionType.SPECIAL_DATE -> Icons.Filled.Event to stringResource(R.string.occasion_special_date)
                    OccasionType.HOLIDAY -> Icons.Filled.Celebration to stringResource(R.string.occasion_holiday)
                }
                val badgeContainerColor = if (item.isHoliday) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                }
                val badgeContentColor = if (item.isHoliday) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                }
                Surface(
                    shape = RoundedCornerShape(Dimens.SpaceSm),
                    color = badgeContainerColor,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = Dimens.SpaceSm, vertical = Dimens.SpaceXs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = badgeContentColor,
                        )
                        Text(
                            text = occasionLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = badgeContentColor,
                        )
                    }
                }
                Text(
                    text = countdownText(item.daysUntil),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item.daysUntil <= 2L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.isHidden) {
                    Surface(
                        shape = RoundedCornerShape(Dimens.SpaceXs),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = stringResource(R.string.calendar_badge_hidden),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = Dimens.SpaceXs, vertical = 2.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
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
                        if (item.isHidden) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.calendar_unhide)) },
                                onClick = {
                                    menuExpanded = false
                                    onUnhide()
                                },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.calendar_hide_year, item.nextOccurrence.year)) },
                                onClick = {
                                    menuExpanded = false
                                    onHideForYear()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.calendar_ignore_forever)) },
                                onClick = {
                                    menuExpanded = false
                                    onIgnorePermanently()
                                },
                            )
                        }
                    }
                }
            }

            Text(
                text = item.date.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (!item.isHoliday) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                    verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                ) {
                    AssistChip(
                        onClick = onRelationshipClick,
                        label = {
                            Text(
                                if (item.relationship != null) {
                                    relationshipLabel(item.relationship)
                                } else {
                                    stringResource(R.string.rel_set_hint)
                                },
                            )
                        },
                    )
                    item.groupSuggestion?.let { suggestion ->
                        InputChip(
                            selected = false,
                            onClick = onAcceptSuggestion,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.GroupAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = {
                                Text(
                                    stringResource(
                                        R.string.calendar_add_to_group_chip,
                                        suggestion.targetPreset.name,
                                    ),
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.calendar_dismiss_suggestion_cd),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable(onClick = onDismissSuggestion),
                                )
                            },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = Dimens.SpaceSm)) {
                    Text(
                        text = occurrenceFormatter.format(item.nextOccurrence),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val subtitleSummary = if (item.isHoliday) {
                        stringResource(R.string.calendar_holiday_recipients_hint)
                    } else {
                        item.date.phoneOptions.firstOrNull()?.number
                            ?: stringResource(R.string.calendar_no_phone_hint)
                    }
                    Text(
                        text = subtitleSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.isHoliday) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (item.scheduledCount > 0) {
                            FilledTonalButton(onClick = onOpenScheduledMessage) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(Dimens.SpaceXs))
                                Text(
                                    pluralStringResource(
                                        R.plurals.calendar_holiday_scheduled_count,
                                        item.scheduledCount,
                                        item.scheduledCount,
                                    ),
                                )
                            }
                        }
                        Button(onClick = onScheduleClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ScheduleSend,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(Dimens.SpaceXs))
                            Text(
                                stringResource(
                                    if (item.scheduledCount > 0) {
                                        R.string.calendar_action_schedule_another
                                    } else {
                                        R.string.calendar_action_schedule
                                    },
                                ),
                            )
                        }
                    }
                } else if (item.isScheduled) {
                    FilledTonalButton(onClick = onOpenScheduledMessage) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(Dimens.SpaceXs))
                        Text(stringResource(R.string.calendar_badge_scheduled))
                    }
                } else {
                    Button(onClick = onScheduleClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ScheduleSend,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(Dimens.SpaceXs))
                        Text(stringResource(R.string.calendar_action_schedule))
                    }
                }
            }
        }
    }
}

@Composable
private fun countdownText(daysUntil: Long): String = when {
    daysUntil <= 0L -> stringResource(R.string.calendar_countdown_today)
    daysUntil == 1L -> stringResource(R.string.calendar_countdown_tomorrow)
    else -> pluralStringResource(R.plurals.calendar_days_until, daysUntil.toInt(), daysUntil.toInt())
}

@Composable
private fun PhoneNumberPickerDialog(
    item: UpcomingImportantDate,
    onSelectPhone: (PhoneOption?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.calendar_choose_number_title, item.date.personName)) },
        text = {
            Column {
                item.date.phoneOptions.forEach { option ->
                    ListItem(
                        modifier = Modifier.clickable { onSelectPhone(option) },
                        supportingContent = option.label?.let { label -> { Text(label) } },
                    ) {
                        Text(option.number)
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
            TextButton(onClick = { onSelectPhone(null) }) {
                Text(stringResource(R.string.calendar_action_schedule))
            }
        },
    )
}

@Composable
private fun ScheduledMessagesPickerDialog(
    item: UpcomingImportantDate,
    onSelectMessage: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.calendar_holiday_messages_title, item.date.title)) },
        text = {
            Column {
                item.scheduledMessages.forEach { message ->
                    val recipientLabel = message.recipients.joinToString(", ") { it.label }
                    ListItem(
                        modifier = Modifier.clickable { onSelectMessage(message.id) },
                        supportingContent = {
                            Text("${formatDate(message.anchor)} · ${formatTime(message.anchor)}")
                        },
                    ) {
                        Text(
                            text = recipientLabel.ifEmpty { message.text },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CalendarTabPreview() {
    CalendarTabPreviewContent(viewMode = CalendarViewMode.HORIZONTAL_DAY)
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CalendarTabMonthPreview() {
    CalendarTabPreviewContent(viewMode = CalendarViewMode.MONTH)
}

@Composable
private fun CalendarTabPreviewContent(viewMode: CalendarViewMode) {
    val today = LocalDate.of(2026, 12, 4)
    val alexBirthday = ImportantDate(
        eventKey = "BIRTHDAY:alex smith:12-06",
        title = "Alex Smith's Birthday",
        personName = "Alex Smith",
        occasion = OccasionType.BIRTHDAY,
        month = 12,
        dayOfMonth = 6,
        source = DateSource.CONTACTS,
        phoneOptions = listOf(PhoneOption("+15551234567", "Mobile", isPrimary = true)),
    )
    val saraAnniversary = ImportantDate(
        eventKey = "ANNIVERSARY:sara:12-12",
        title = "Sara's Anniversary",
        personName = "Sara",
        occasion = OccasionType.ANNIVERSARY,
        month = 12,
        dayOfMonth = 12,
        source = DateSource.CALENDAR,
    )
    val christmasHoliday = ImportantDate(
        eventKey = "HOLIDAY:christmas day",
        title = "Christmas Day",
        personName = "Christmas Day",
        occasion = OccasionType.HOLIDAY,
        month = 12,
        dayOfMonth = 25,
        source = DateSource.CALENDAR,
        exactDate = LocalDate.of(2026, 12, 25),
    )
    val holidayItem = UpcomingImportantDate(
        date = christmasHoliday,
        nextOccurrence = LocalDate.of(2026, 12, 25),
        daysUntil = 21,
        scheduledMessageId = 55L,
        hiddenRule = null,
    )
    AutoTextTheme(dynamicColor = false) {
        CalendarTabContent(
            state = CalendarUiState(
                isLoading = false,
                today = today,
                viewMode = viewMode,
                hasContactsPermission = true,
                hasCalendarPermission = true,
                selectedMonth = YearMonth.of(2026, 12),
                dayMarkers = mapOf(
                    6 to CalendarDayMarker(hasUnscheduled = true, hasScheduled = false),
                    12 to CalendarDayMarker(hasUnscheduled = false, hasScheduled = true),
                    25 to CalendarDayMarker(hasHoliday = true),
                ),
                dateMarkers = mapOf(
                    LocalDate.of(2026, 12, 6) to CalendarDayMarker(hasUnscheduled = true),
                    LocalDate.of(2026, 12, 12) to CalendarDayMarker(hasScheduled = true),
                    LocalDate.of(2026, 12, 25) to CalendarDayMarker(hasHoliday = true),
                ),
                upcomingHolidays = listOf(holidayItem),
                totalHolidayCount = 1,
                visibleEvents = listOf(
                    UpcomingImportantDate(
                        date = alexBirthday,
                        nextOccurrence = LocalDate.of(2026, 12, 6),
                        daysUntil = 2,
                        scheduledMessageId = null,
                        hiddenRule = null,
                    ),
                    UpcomingImportantDate(
                        date = saraAnniversary,
                        nextOccurrence = LocalDate.of(2026, 12, 12),
                        daysUntil = 8,
                        scheduledMessageId = 10L,
                        hiddenRule = HiddenDateRule("x", null),
                    ),
                    holidayItem,
                ),
            ),
            onRequestBothPermissions = {},
            onRequestContactsPermission = {},
            onRequestCalendarPermission = {},
            onPreviousMonth = {},
            onNextMonth = {},
            onJumpToToday = {},
            onSelectDate = {},
            onToggleShowHidden = {},
            onScheduleClick = {},
            onOpenScheduledMessage = {},
            onHideForYear = {},
            onIgnorePermanently = {},
            onUnhide = {},
        )
    }
}
