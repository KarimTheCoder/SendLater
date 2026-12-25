package com.fortitude.sendlater.presentation.ui.recipients

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import com.fortitude.sendlater.presentation.ui.components.PlatformIcon
import com.fortitude.sendlater.presentation.ui.components.platformAccent
import com.fortitude.sendlater.presentation.ui.components.platformName
import com.fortitude.sendlater.presentation.ui.components.relationshipLabel
import com.fortitude.sendlater.presentation.ui.compose.GroupMembersReviewDialog
import com.fortitude.sendlater.presentation.ui.compose.RecipientPlatformPickerDialog
import com.fortitude.sendlater.presentation.ui.groups.toBadgeColors
import com.fortitude.sendlater.presentation.ui.groups.toVector
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.Instant

private sealed interface RecipientPlatformPickerTarget {
    data class Direct(val recipient: Recipient) : RecipientPlatformPickerTarget
    data class SavedPerson(val personId: Long) : RecipientPlatformPickerTarget
}

@Composable
fun SelectRecipientsScreen(
    onBack: () -> Unit,
    onProceedToCompose: () -> Unit,
    onConfirmEdit: (RecipientSelection) -> Unit,
    viewModel: SelectRecipientsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var platformPickerTarget by remember { mutableStateOf<RecipientPlatformPickerTarget?>(null) }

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

    state.addSheet?.let { sheetState ->
        AddRecipientBottomSheet(
            state = sheetState,
            onSelectTab = viewModel::selectAddRecipientTab,
            onToggleWhatsAppBusiness = viewModel::setAddRecipientWhatsAppBusiness,
            onAddressChange = viewModel::updateAddRecipientAddress,
            onNameChange = viewModel::updateAddRecipientName,
            onSaveToPeopleChange = viewModel::setAddRecipientSaveToPeople,
            onSubmit = viewModel::submitAddRecipient,
            onDismiss = viewModel::dismissAddRecipientSheet,
        )
    }

    state.duplicatePlatformPrompt?.let { prompt ->
        DuplicatePlatformConfirmDialog(
            prompt = prompt,
            onSendBoth = viewModel::confirmDuplicateSendOnBoth,
            onSwitch = viewModel::confirmDuplicateSwitchPlatform,
            onDismiss = viewModel::dismissDuplicatePrompt,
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
        is RecipientPlatformPickerTarget.Direct -> {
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
        is RecipientPlatformPickerTarget.SavedPerson -> {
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

    SelectRecipientsScreenContent(
        state = state,
        recentDedupKey = viewModel::recentDedupKey,
        onBack = onBack,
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
        onSelectPlatformPage = viewModel::selectPlatformPage,
        onChipClick = { chip ->
            when (chip.kind) {
                SelectedChipKind.GROUP -> chip.groupId?.let(viewModel::inspectGroup)
                SelectedChipKind.PERSON -> chip.personId?.let { id ->
                    if (chip.isCompatible) {
                        platformPickerTarget = RecipientPlatformPickerTarget.SavedPerson(id)
                    } else {
                        viewModel.removeChip(chip)
                    }
                }
                SelectedChipKind.DIRECT -> chip.recipient?.let { recipient ->
                    if (chip.isCompatible) {
                        platformPickerTarget = RecipientPlatformPickerTarget.Direct(recipient)
                    } else {
                        viewModel.removeChip(chip)
                    }
                }
            }
        },
        onRemoveChip = viewModel::removeChip,
        onToggleRecent = viewModel::toggleRecent,
        onToggleGroup = viewModel::toggleGroup,
        onToggleSavedPerson = viewModel::toggleSavedPerson,
        onPickPersonPlatform = { personId ->
            platformPickerTarget = RecipientPlatformPickerTarget.SavedPerson(personId)
        },
        onToggleDeviceContact = viewModel::toggleDeviceContact,
        onPickContactPlatform = { contact ->
            val phoneMatch = Person.phoneMatchKeyOf(contact.phoneNumber)
            val matchedPerson = state.resolvedPeople.firstOrNull {
                phoneMatch != null && it.person.phoneMatchKey == phoneMatch
            }
            if (matchedPerson != null) {
                platformPickerTarget = RecipientPlatformPickerTarget.SavedPerson(matchedPerson.person.id)
            } else {
                val directMatch = state.resolvedIndividuals.firstOrNull {
                    Person.phoneMatchKeyOf(it.recipient.address) == phoneMatch
                }
                if (directMatch != null) {
                    platformPickerTarget = RecipientPlatformPickerTarget.Direct(directMatch.recipient)
                }
            }
        },
        onAddManualFromQuery = viewModel::addManualFromQuery,
        onAddMessengerRecipient = {
            viewModel.openAddRecipientSheet(defaultPage = SocialPlatformPage.MESSENGER)
        },
        onRequestContactsPermission = {
            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        },
        onPickSingleSystemContact = {
            val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            singleContactPicker.launch(intent)
        },
    )
}

@Composable
fun SelectRecipientsScreenContent(
    state: SelectRecipientsUiState,
    recentDedupKey: (RecentRecipient) -> String,
    onBack: () -> Unit,
    onConfirm: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (RecipientFilterTab) -> Unit,
    onSelectPlatformPage: (SocialPlatformPage) -> Unit,
    onRemoveChip: (SelectedChipItem) -> Unit,
    onToggleRecent: (RecentRecipient, SocialPlatformPage) -> Unit,
    onToggleGroup: (Long, SocialPlatformPage) -> Unit,
    onToggleSavedPerson: (Long, SocialPlatformPage) -> Unit,
    onToggleDeviceContact: (DeviceContactCandidate, SocialPlatformPage) -> Unit,
    onAddManualFromQuery: () -> Unit,
    onAddMessengerRecipient: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onPickSingleSystemContact: () -> Unit,
    modifier: Modifier = Modifier,
    onChipClick: (SelectedChipItem) -> Unit = {},
    onPickPersonPlatform: (Long) -> Unit = {},
    onPickContactPlatform: (DeviceContactCandidate) -> Unit = {},
) {
    val isCreate = state.mode == RecipientSelectionMode.CREATE
    val showBottomBar = !isCreate || state.selectedChips.isNotEmpty()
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

    val pagerState = rememberPagerState(
        initialPage = state.initialPage.ordinal,
        pageCount = { SocialPlatformPage.entries.size },
    )
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { pageIndex ->
                onSelectPlatformPage(SocialPlatformPage.entries[pageIndex])
            }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            RecipientSearchTopBar(
                query = state.query,
                canQuickAdd = state.manualAddCandidate?.isProminent == true,
                onBack = onBack,
                onQueryChange = onQueryChange,
                onSubmitQuickAdd = onAddManualFromQuery,
            )
        },
        bottomBar = {
            SelectedRecipientsBottomBar(
                visible = showBottomBar,
                selectedChips = state.selectedChips,
                confirmText = confirmText,
                confirmEnabled = !isCreate || state.totalSelectedCount > 0,
                onChipClick = onChipClick,
                onRemoveChip = onRemoveChip,
                onConfirm = onConfirm,
            )
        },
    ) { padding ->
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
                    .fillMaxSize(),
            ) {
                FilterTabsRow(
                    activeFilter = state.activeFilter,
                    onSelectFilter = onSelectFilter,
                )

                SocialPlatformTabRow(
                    selectedPageIndex = pagerState.currentPage,
                    selectedCountByPage = state.selectedCountByPage,
                    onSelectPageIndex = { index ->
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(index)
                        }
                    },
                )

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) { pageIndex ->
                    val page = SocialPlatformPage.entries[pageIndex]
                    val pageContent = state.pageContents[page] ?: PlatformPageContent(page)
                    val otherMatches = SocialPlatformPage.entries
                        .filter { it != page }
                        .mapNotNull { otherPage ->
                            val count = state.pageContents[otherPage]?.totalMatchCount ?: 0
                            if (count > 0) otherPage to count else null
                        }
                    RecipientsListBody(
                        state = state,
                        page = page,
                        pageContent = pageContent,
                        otherPageMatches = otherMatches,
                        recentDedupKey = recentDedupKey,
                        onToggleRecent = { recent -> onToggleRecent(recent, page) },
                        onToggleGroup = { groupId -> onToggleGroup(groupId, page) },
                        onToggleSavedPerson = { personId -> onToggleSavedPerson(personId, page) },
                        onPickPersonPlatform = onPickPersonPlatform,
                        onToggleDeviceContact = { contact -> onToggleDeviceContact(contact, page) },
                        onPickContactPlatform = onPickContactPlatform,
                        onAddManualFromQuery = onAddManualFromQuery,
                        onAddMessengerRecipient = onAddMessengerRecipient,
                        onJumpToPage = { targetPage ->
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(targetPage.ordinal)
                            }
                        },
                        onRequestContactsPermission = onRequestContactsPermission,
                        onPickSingleSystemContact = onPickSingleSystemContact,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecipientSearchTopBar(
    query: String,
    canQuickAdd: Boolean,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitQuickAdd: () -> Unit,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceSm),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .widthIn(max = Dimens.MaxContentWidth)
                .fillMaxWidth()
                .heightIn(min = 56.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.SpaceXs),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = if (query.isEmpty()) Dimens.SpaceMd else 0.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(
                            imeAction = if (canQuickAdd) ImeAction.Done else ImeAction.Search,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { if (canQuickAdd) onSubmitQuickAdd() },
                            onSearch = { keyboardController?.hide() },
                        ),
                        decorationBox = { innerTextField ->
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.select_recipients_search_hint),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            innerTextField()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.select_recipients_clear_search_cd),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterTabsRow(
    activeFilter: RecipientFilterTab,
    onSelectFilter: (RecipientFilterTab) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = Dimens.SpaceLg),
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = Dimens.SpaceXs),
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
}

@Composable
private fun SelectedRecipientsBottomBar(
    visible: Boolean,
    selectedChips: List<SelectedChipItem>,
    confirmText: String,
    confirmEnabled: Boolean,
    onChipClick: (SelectedChipItem) -> Unit,
    onRemoveChip: (SelectedChipItem) -> Unit,
    onConfirm: () -> Unit,
) {
    val chipsListState = rememberLazyListState()
    var previousCount by remember { mutableIntStateOf(selectedChips.size) }

    LaunchedEffect(selectedChips.size) {
        if (selectedChips.size > previousCount && selectedChips.isNotEmpty()) {
            chipsListState.animateScrollToItem(selectedChips.lastIndex)
        }
        previousCount = selectedChips.size
    }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Surface(tonalElevation = 3.dp) {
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
                        .padding(top = Dimens.SpaceSm, bottom = Dimens.SpaceMd),
                ) {
                    AnimatedVisibility(
                        visible = selectedChips.isNotEmpty(),
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        val incompatibleColors = InputChipDefaults.inputChipColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            labelColor = MaterialTheme.colorScheme.onErrorContainer,
                            leadingIconColor = MaterialTheme.colorScheme.onErrorContainer,
                            trailingIconColor = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        LazyRow(
                            state = chipsListState,
                            contentPadding = PaddingValues(horizontal = Dimens.SpaceLg),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                            modifier = Modifier.padding(bottom = Dimens.SpaceSm),
                        ) {
                            items(selectedChips, key = { it.key }) { chip ->
                                val isGroup = chip.kind == SelectedChipKind.GROUP
                                InputChip(
                                    selected = isGroup,
                                    onClick = { onChipClick(chip) },
                                    colors = if (chip.isCompatible) InputChipDefaults.inputChipColors() else incompatibleColors,
                                    leadingIcon = when {
                                        !chip.isCompatible -> {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.WarningAmber,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        chip.groupIcon != null -> {
                                            {
                                                Icon(
                                                    imageVector = chip.groupIcon.toVector(),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        else -> null
                                    },
                                    label = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = chip.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (chip.isCompatible && chip.platforms.isNotEmpty()) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    chip.platforms.forEach { platform ->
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
                                            contentDescription = stringResource(R.string.compose_remove_recipient_cd, chip.label),
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { onRemoveChip(chip) },
                                        )
                                    },
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.SpaceLg),
                    ) {
                        Text(confirmText)
                    }
                }
            }
        }
    }
}

@Composable
private fun SocialPlatformTabRow(
    selectedPageIndex: Int,
    selectedCountByPage: Map<SocialPlatformPage, Int>,
    onSelectPageIndex: (Int) -> Unit,
) {
    PrimaryTabRow(selectedTabIndex = selectedPageIndex) {
        SocialPlatformPage.entries.forEachIndexed { index, page ->
            val selected = index == selectedPageIndex
            val count = selectedCountByPage[page] ?: 0
            val iconTint = if (selected) {
                platformAccent(page.primaryPlatform)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            Tab(
                selected = selected,
                onClick = { onSelectPageIndex(index) },
                icon = {
                    BadgedBox(
                        badge = {
                            if (count > 0) {
                                Badge {
                                    Text(text = count.toString())
                                }
                            }
                        },
                    ) {
                        PlatformIcon(
                            platform = page.primaryPlatform,
                            tint = iconTint,
                            contentDescription = platformName(page.primaryPlatform),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipientsListBody(
    state: SelectRecipientsUiState,
    page: SocialPlatformPage,
    pageContent: PlatformPageContent,
    otherPageMatches: List<Pair<SocialPlatformPage, Int>>,
    recentDedupKey: (RecentRecipient) -> String,
    onToggleRecent: (RecentRecipient) -> Unit,
    onToggleGroup: (Long) -> Unit,
    onToggleSavedPerson: (Long) -> Unit,
    onPickPersonPlatform: (Long) -> Unit,
    onToggleDeviceContact: (DeviceContactCandidate) -> Unit,
    onPickContactPlatform: (DeviceContactCandidate) -> Unit,
    onAddManualFromQuery: () -> Unit,
    onAddMessengerRecipient: () -> Unit,
    onJumpToPage: (SocialPlatformPage) -> Unit,
    onRequestContactsPermission: () -> Unit,
    onPickSingleSystemContact: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMessenger = page == SocialPlatformPage.MESSENGER
    val contactsToDisplay = when {
        isMessenger -> emptyList()
        state.activeFilter == RecipientFilterTab.ALL -> pageContent.allTabContacts
        state.activeFilter == RecipientFilterTab.CONTACTS -> pageContent.contacts
        else -> emptyList()
    }
    val showRecents = state.activeFilter == RecipientFilterTab.ALL && pageContent.recents.isNotEmpty()
    val showGroupsSection = state.activeFilter == RecipientFilterTab.ALL || state.activeFilter == RecipientFilterTab.GROUPS
    val showSavedSection = state.activeFilter == RecipientFilterTab.ALL || state.activeFilter == RecipientFilterTab.SAVED
    val showContactsSection = !isMessenger &&
        (state.activeFilter == RecipientFilterTab.ALL || state.activeFilter == RecipientFilterTab.CONTACTS)
    val showMessengerCard = isMessenger && (
        state.activeFilter == RecipientFilterTab.CONTACTS ||
            (
                state.activeFilter == RecipientFilterTab.ALL &&
                    state.query.isBlank() &&
                    pageContent.recents.isEmpty() &&
                    pageContent.groups.isEmpty() &&
                    pageContent.savedPeople.isEmpty()
                )
        )

    val visibleAnyMatch = showRecents ||
        (showGroupsSection && pageContent.groups.isNotEmpty()) ||
        (showSavedSection && pageContent.savedPeople.isNotEmpty()) ||
        (showContactsSection && contactsToDisplay.isNotEmpty())

    val manualCandidate = state.manualAddCandidate

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = Dimens.SpaceSm),
    ) {
        if (manualCandidate != null) {
            item(
                key = if (manualCandidate.isProminent) "manual_add_prominent" else "manual_add_open_sheet",
            ) {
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
                        items = pageContent.recents,
                        key = { "recent_${recentDedupKey(it)}" },
                    ) { recent ->
                        val selected = recentDedupKey(recent) in pageContent.selectedRecentKeys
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = recent.recipient.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    PlatformIcon(
                                        platform = recent.lastPlatform,
                                        tint = platformAccent(recent.lastPlatform),
                                        contentDescription = platformName(recent.lastPlatform),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }

        if (showGroupsSection) {
            if (pageContent.groups.isNotEmpty()) {
                item("header_groups") {
                    SectionHeader(stringResource(R.string.select_recipients_section_groups))
                }
                items(
                    items = pageContent.groups,
                    key = { "group_${it.group.id}" },
                ) { gwm ->
                    GroupSelectionRow(
                        groupWithMembers = gwm,
                        page = page,
                        isSelected = gwm.group.id in pageContent.selectedGroupIdsOnPage,
                        otherPlatforms = pageContent.otherPlatformsByGroupId[gwm.group.id].orEmpty(),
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
            if (pageContent.savedPeople.isNotEmpty()) {
                item("header_saved") {
                    SectionHeader(stringResource(R.string.select_recipients_section_saved))
                }
                items(
                    items = pageContent.savedPeople,
                    key = { "person_${it.id}" },
                ) { person ->
                    SavedPersonSelectionRow(
                        person = person,
                        isSelected = person.id in pageContent.selectedPersonIdsOnPage,
                        selectedPlatform = pageContent.selectedPlatformByPersonIdOnPage[person.id],
                        otherPlatforms = pageContent.otherPlatformsByPersonId[person.id].orEmpty(),
                        onToggle = { onToggleSavedPerson(person.id) },
                        onPickPlatform = { onPickPersonPlatform(person.id) },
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

        if (showMessengerCard) {
            item("messenger_contacts_card") {
                MessengerContactsCard(onAddMessengerRecipient = onAddMessengerRecipient)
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
                        page = page,
                        isSelected = contactKey in pageContent.selectedContactKeysOnPage,
                        selectedPlatform = pageContent.selectedPlatformByContactKeyOnPage[contactKey],
                        otherPlatforms = pageContent.otherPlatformsByContactKey[contactKey].orEmpty(),
                        onToggle = { onToggleDeviceContact(contact) },
                        onPickPlatform = { onPickContactPlatform(contact) },
                    )
                }
            }
        }

        if (state.query.isNotBlank() && !visibleAnyMatch) {
            if (otherPageMatches.isNotEmpty()) {
                item("other_app_matches") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceMd),
                        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                    ) {
                        Text(
                            text = stringResource(R.string.select_recipients_found_other_apps),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                        ) {
                            otherPageMatches.forEach { (otherPage, count) ->
                                val otherName = platformName(otherPage.primaryPlatform)
                                AssistChip(
                                    onClick = { onJumpToPage(otherPage) },
                                    leadingIcon = {
                                        PlatformIcon(
                                            platform = otherPage.primaryPlatform,
                                            tint = platformAccent(otherPage.primaryPlatform),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(
                                                R.string.select_recipients_other_app_matches,
                                                otherName,
                                                count,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            } else {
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
}

@Composable
private fun DuplicatePlatformConfirmDialog(
    prompt: DuplicatePlatformPrompt,
    onSendBoth: () -> Unit,
    onSwitch: () -> Unit,
    onDismiss: () -> Unit,
) {
    val existingNames = buildString {
        prompt.existingPlatforms.forEachIndexed { index, platform ->
            if (index > 0) append(" & ")
            append(platformName(platform))
        }
    }
    val newName = platformName(prompt.newPlatform)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.select_recipients_duplicate_title, existingNames))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd)) {
                Text(
                    text = stringResource(
                        R.string.select_recipients_duplicate_body,
                        prompt.displayName,
                        existingNames,
                        newName,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm)) {
                    Button(
                        onClick = onSendBoth,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.select_recipients_duplicate_send_both))
                    }
                    OutlinedButton(
                        onClick = onSwitch,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.select_recipients_duplicate_switch, newName))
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
    if (!candidate.isProminent) {
        ListItem(
            modifier = Modifier.clickable(onClick = onClick),
            leadingContent = {
                Icon(
                    imageVector = Icons.Filled.PersonAdd,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            supportingContent = {
                Text(
                    text = stringResource(R.string.select_recipients_add_manual_open_sheet_sub),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        ) {
            Text(
                text = stringResource(R.string.select_recipients_add_manual_open_sheet, candidate.recipient.address),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }

    val typeLabel = when {
        candidate.fromLink && candidate.inferredPlatform == Platform.WHATSAPP ->
            stringResource(R.string.select_recipients_add_manual_whatsapp_link)
        candidate.fromLink && candidate.inferredPlatform == Platform.TELEGRAM ->
            stringResource(R.string.select_recipients_add_manual_telegram_link)
        candidate.fromLink && candidate.inferredPlatform == Platform.MESSENGER ->
            stringResource(R.string.select_recipients_add_manual_messenger_link)
        candidate.isPhoneNumber -> stringResource(R.string.select_recipients_add_manual_phone)
        candidate.inferredPlatform == Platform.TELEGRAM -> stringResource(R.string.select_recipients_add_manual_telegram)
        else -> stringResource(R.string.select_recipients_add_manual_handle)
    }
    val supporting = if (candidate.alreadySelected) {
        "$typeLabel · ${stringResource(R.string.compose_already_added)}"
    } else {
        typeLabel
    }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            when {
                candidate.alreadySelected -> Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                candidate.inferredPlatform != null -> PlatformIcon(
                    platform = candidate.inferredPlatform,
                    tint = platformAccent(candidate.inferredPlatform),
                    modifier = Modifier.size(22.dp),
                )
                else -> Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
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
private fun PlatformPickerPill(
    platform: Platform,
    canSwitch: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = if (canSwitch) {
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
        } else {
            Modifier
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            PlatformIcon(
                platform = platform,
                tint = platformAccent(platform),
                contentDescription = contentDescription,
                modifier = Modifier.size(16.dp),
            )
            if (canSwitch) {
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun OtherPlatformBadges(platforms: List<Platform>) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        platforms.forEach { platform ->
            Surface(
                shape = CircleShape,
                color = platformAccent(platform).copy(alpha = 0.14f),
            ) {
                PlatformIcon(
                    platform = platform,
                    tint = platformAccent(platform),
                    contentDescription = platformName(platform),
                    modifier = Modifier
                        .padding(4.dp)
                        .size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun GroupSelectionRow(
    groupWithMembers: GroupWithMembers,
    page: SocialPlatformPage,
    isSelected: Boolean,
    otherPlatforms: List<Platform>,
    onToggle: () -> Unit,
) {
    val group = groupWithMembers.group
    val colors = group.color.toBadgeColors()
    val readyCount = page.compatibleMemberCount(groupWithMembers)
    val enabled = readyCount > 0 || isSelected
    val memberText = if (readyCount < groupWithMembers.memberCount) {
        stringResource(
            R.string.select_recipients_group_platform_ready,
            readyCount,
            groupWithMembers.memberCount,
            platformName(page.primaryPlatform),
        )
    } else {
        pluralStringResource(
            R.plurals.groups_member_count,
            groupWithMembers.memberCount,
            groupWithMembers.memberCount,
        )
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
            Text(memberText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = if (!isSelected && otherPlatforms.isNotEmpty()) {
            { OtherPlatformBadges(otherPlatforms) }
        } else {
            null
        },
    ) {
        Text(group.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SavedPersonSelectionRow(
    person: Person,
    isSelected: Boolean,
    selectedPlatform: Platform?,
    otherPlatforms: List<Platform>,
    onToggle: () -> Unit,
    onPickPlatform: () -> Unit,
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

    val supportedCount = Platform.entries.count { person.supports(it) }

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
        trailingContent = when {
            isSelected && selectedPlatform != null -> {
                {
                    PlatformPickerPill(
                        platform = selectedPlatform,
                        canSwitch = supportedCount > 1,
                        contentDescription = stringResource(R.string.compose_change_platform_cd, person.displayName),
                        onClick = onPickPlatform,
                    )
                }
            }
            otherPlatforms.isNotEmpty() -> {
                { OtherPlatformBadges(otherPlatforms) }
            }
            else -> null
        },
    ) {
        Text(person.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DeviceContactSelectionRow(
    contact: DeviceContactCandidate,
    page: SocialPlatformPage,
    isSelected: Boolean,
    selectedPlatform: Platform?,
    otherPlatforms: List<Platform>,
    onToggle: () -> Unit,
    onPickPlatform: () -> Unit,
) {
    val subtitle = listOfNotNull(contact.phoneNumber, contact.label).joinToString(" · ")
    val syncedForPage = Platform.entries.filter { it in contact.availablePlatforms && page.matches(it) }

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
        trailingContent = when {
            isSelected && selectedPlatform != null -> {
                {
                    PlatformPickerPill(
                        platform = selectedPlatform,
                        canSwitch = true,
                        contentDescription = stringResource(R.string.compose_change_platform_cd, contact.displayName),
                        onClick = onPickPlatform,
                    )
                }
            }
            otherPlatforms.isNotEmpty() -> {
                { OtherPlatformBadges(otherPlatforms) }
            }
            syncedForPage.isNotEmpty() -> {
                {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        syncedForPage.forEach { platform ->
                            PlatformIcon(
                                platform = platform,
                                tint = platformAccent(platform).copy(alpha = 0.7f),
                                contentDescription = stringResource(
                                    R.string.select_recipients_synced_cd,
                                    platformName(platform),
                                ),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            else -> null
        },
    ) {
        Text(contact.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MessengerContactsCard(
    onAddMessengerRecipient: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceMd),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.SpaceLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            ) {
                PlatformIcon(
                    platform = Platform.MESSENGER,
                    tint = platformAccent(Platform.MESSENGER),
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.select_recipients_messenger_contacts_title),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Text(
                text = stringResource(R.string.select_recipients_messenger_contacts_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onAddMessengerRecipient,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.select_recipients_messenger_add_cta))
            }
        }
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
    val contact = DeviceContactCandidate(
        contactId = 10L,
        displayName = "Jordan",
        phoneNumber = "+15554443333",
        label = "Mobile",
        availablePlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
    )
    val waContent = PlatformPageContent(
        page = SocialPlatformPage.WHATSAPP,
        recents = listOf(recent),
        groups = listOf(GroupWithMembers(family, listOf(mom, alex))),
        savedPeople = listOf(mom),
        contacts = listOf(contact),
        allTabContacts = listOf(contact),
        selectedGroupIdsOnPage = setOf(1L),
        totalMatchCount = 4,
    )
    val state = SelectRecipientsUiState(
        mode = RecipientSelectionMode.CREATE,
        initialPage = SocialPlatformPage.WHATSAPP,
        activePage = SocialPlatformPage.WHATSAPP,
        hasContactsPermission = true,
        pageContents = mapOf(SocialPlatformPage.WHATSAPP to waContent),
        selectedCountByPage = mapOf(
            SocialPlatformPage.WHATSAPP to 1,
            SocialPlatformPage.TELEGRAM to 1,
            SocialPlatformPage.MESSENGER to 1,
        ),
        selectedGroupIds = listOf(1L),
        selectedPersonIds = listOf(2L),
        selectedChips = listOf(
            SelectedChipItem(
                key = "group_1",
                label = "Family (1/2)",
                kind = SelectedChipKind.GROUP,
                groupId = 1L,
                groupIcon = GroupIcon.FAMILY,
                platforms = listOf(Platform.WHATSAPP),
            ),
            SelectedChipItem(
                key = "person_2",
                label = "Alex",
                kind = SelectedChipKind.PERSON,
                personId = 2L,
                platforms = listOf(Platform.TELEGRAM, Platform.MESSENGER),
            ),
        ),
        totalSelectedCount = 3,
    )
    AutoTextTheme(dynamicColor = false) {
        SelectRecipientsScreenContent(
            state = state,
            recentDedupKey = { it.recipient.address },
            onBack = {},
            onConfirm = {},
            onQueryChange = {},
            onSelectFilter = {},
            onSelectPlatformPage = {},
            onRemoveChip = {},
            onToggleRecent = { _, _ -> },
            onToggleGroup = { _, _ -> },
            onToggleSavedPerson = { _, _ -> },
            onToggleDeviceContact = { _, _ -> },
            onAddManualFromQuery = {},
            onAddMessengerRecipient = {},
            onRequestContactsPermission = {},
            onPickSingleSystemContact = {},
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SelectRecipientsScreenEmptyPreview() {
    val now = Instant.parse("2026-12-05T00:00:00Z")
    val family = PeopleGroup(1L, "Family", icon = GroupIcon.FAMILY, color = GroupColor.CORAL, createdAt = now)
    val mom = Person(1L, "Mom", phoneNumber = "+15551112222", relationship = Relationship.PARENT, createdAt = now)
    val recent = RecentRecipient(Recipient("+15551112222", "Mom"), Platform.WHATSAPP, now)
    val contact = DeviceContactCandidate(
        contactId = 10L,
        displayName = "Jordan",
        phoneNumber = "+15554443333",
        label = "Mobile",
        availablePlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
    )
    val waContent = PlatformPageContent(
        page = SocialPlatformPage.WHATSAPP,
        recents = listOf(recent),
        groups = listOf(GroupWithMembers(family, listOf(mom))),
        savedPeople = listOf(mom),
        contacts = listOf(contact),
        allTabContacts = listOf(contact),
        totalMatchCount = 4,
    )
    val state = SelectRecipientsUiState(
        mode = RecipientSelectionMode.CREATE,
        initialPage = SocialPlatformPage.WHATSAPP,
        activePage = SocialPlatformPage.WHATSAPP,
        hasContactsPermission = true,
        pageContents = mapOf(SocialPlatformPage.WHATSAPP to waContent),
        totalSelectedCount = 0,
    )
    AutoTextTheme(dynamicColor = false) {
        SelectRecipientsScreenContent(
            state = state,
            recentDedupKey = { it.recipient.address },
            onBack = {},
            onConfirm = {},
            onQueryChange = {},
            onSelectFilter = {},
            onSelectPlatformPage = {},
            onRemoveChip = {},
            onToggleRecent = { _, _ -> },
            onToggleGroup = { _, _ -> },
            onToggleSavedPerson = { _, _ -> },
            onToggleDeviceContact = { _, _ -> },
            onAddManualFromQuery = {},
            onAddMessengerRecipient = {},
            onRequestContactsPermission = {},
            onPickSingleSystemContact = {},
        )
    }
}
