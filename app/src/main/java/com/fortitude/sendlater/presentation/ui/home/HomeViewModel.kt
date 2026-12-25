package com.fortitude.sendlater.presentation.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.RecipientInputParser
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.repository.DeviceContactsRepository
import com.fortitude.sendlater.domain.time.TimeProvider
import com.fortitude.sendlater.domain.usecase.DeleteScheduledMessage
import com.fortitude.sendlater.domain.usecase.ObservePeopleWithGroups
import com.fortitude.sendlater.domain.usecase.ObserveSendHistory
import com.fortitude.sendlater.domain.usecase.ObserveUpcomingScheduledMessages
import com.fortitude.sendlater.domain.usecase.ResolveComposeRecipients
import com.fortitude.sendlater.domain.usecase.SetMessagePaused
import com.fortitude.sendlater.presentation.ui.recipients.RecipientSelection
import com.fortitude.sendlater.presentation.ui.recipients.RecipientSelectionHandoff
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

enum class HomeTab {
    HOME,
    SCHEDULED,
    CALENDAR,
    GROUPS,
}

enum class ScheduledSubTab {
    PENDING,
    HISTORY,
}

sealed interface HomeEvent {
    data object ResumePastFailed : HomeEvent
}

sealed interface HomeContactSearchResult {
    val key: String
    val displayName: String
    val subtitle: String
    val platforms: List<Platform>

    data class SavedPerson(
        val person: Person,
        override val subtitle: String,
        override val platforms: List<Platform>,
    ) : HomeContactSearchResult {
        override val key: String = "person_${person.id}"
        override val displayName: String = person.displayName
    }

    data class DeviceContact(
        val contact: DeviceContactCandidate,
        override val subtitle: String,
        override val platforms: List<Platform>,
    ) : HomeContactSearchResult {
        override val key: String = "contact_${contact.contactId}_${contact.phoneNumber}"
        override val displayName: String = contact.displayName
    }
}

data class HomeQuickScheduleCandidate(
    val recipient: Recipient,
    val inferredPlatform: Platform?,
    val isPhoneNumber: Boolean,
    val fromLink: Boolean,
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val selectedTab: HomeTab = HomeTab.HOME,
    val selectedScheduledSubTab: ScheduledSubTab = ScheduledSubTab.PENDING,
    val messages: List<ScheduledMessage> = emptyList(),
    val history: List<SendLog> = emptyList(),
    val accessibilityEnabled: Boolean = true,
    val exactAlarmsEnabled: Boolean = true,
    val pendingDeleteId: Long? = null,
    val today: LocalDate = LocalDate.now(),
    val contactSearchQuery: String = "",
    val contactSearchResults: List<HomeContactSearchResult> = emptyList(),
    val quickScheduleCandidate: HomeQuickScheduleCandidate? = null,
    val hasContactsPermission: Boolean = true,
    val isLoadingContacts: Boolean = false,
) {
    val pendingMessageCount: Int
        get() = if (isLoading) 0 else messages.size
}

internal fun formatPendingBadgeCount(count: Int): String? = when {
    count <= 0 -> null
    count > 99 -> "99+"
    else -> count.toString()
}

internal fun buildHomeContactSearch(
    query: String,
    people: List<Person>,
    deviceContacts: List<DeviceContactCandidate>,
    installedPlatforms: Set<Platform>,
): Pair<List<HomeContactSearchResult>, HomeQuickScheduleCandidate?> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return emptyList<HomeContactSearchResult>() to null

    val queryLower = trimmed.lowercase()
    val queryDigits = trimmed.filter(Char::isDigit)
    val matchDigits = queryDigits.length >= 3

    fun matchesPhone(phone: String?): Boolean {
        if (phone.isNullOrBlank()) return false
        if (phone.lowercase().contains(queryLower)) return true
        return matchDigits && phone.filter(Char::isDigit).contains(queryDigits)
    }

    fun matchesHandle(handle: String?): Boolean {
        if (handle.isNullOrBlank()) return false
        val normalized = handle.trim().lowercase()
        if (normalized.contains(queryLower)) return true
        val queryWithoutAt = queryLower.removePrefix("@")
        return queryWithoutAt.isNotEmpty() && normalized.removePrefix("@").contains(queryWithoutAt)
    }

    val matchedPeople = people.filter { person ->
        person.displayName.lowercase().contains(queryLower) ||
            matchesPhone(person.phoneNumber) ||
            matchesHandle(person.telegramHandle) ||
            matchesHandle(person.messengerHandle)
    }.map { person ->
        val subtitle = buildList {
            person.phoneNumber?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
            person.telegramHandle?.trim()?.takeIf { it.isNotEmpty() }?.let { handle ->
                add(if (handle.startsWith("@")) handle else "@$handle")
            }
            person.messengerHandle?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
        }.joinToString(" · ")
        val platforms = buildList {
            if (person.supports(Platform.WHATSAPP)) {
                val waPlatform = if (
                    Platform.WHATSAPP_BUSINESS in installedPlatforms &&
                    Platform.WHATSAPP !in installedPlatforms
                ) {
                    Platform.WHATSAPP_BUSINESS
                } else {
                    Platform.WHATSAPP
                }
                add(waPlatform)
            }
            if (person.supports(Platform.TELEGRAM)) add(Platform.TELEGRAM)
            if (person.supports(Platform.MESSENGER)) add(Platform.MESSENGER)
        }
        HomeContactSearchResult.SavedPerson(
            person = person,
            subtitle = subtitle,
            platforms = platforms,
        )
    }

    val savedPhoneKeys = people.mapNotNullTo(hashSetOf()) { it.phoneMatchKey }
    val fallbackPhonePlatforms = listOf(
        Platform.WHATSAPP,
        Platform.WHATSAPP_BUSINESS,
        Platform.TELEGRAM,
    ).filter { it in installedPlatforms }.ifEmpty { listOf(Platform.WHATSAPP) }

    val matchedContacts = deviceContacts.filter { contact ->
        val phoneKey = Person.phoneMatchKeyOf(contact.phoneNumber)
        if (phoneKey != null && phoneKey in savedPhoneKeys) return@filter false
        contact.displayName.lowercase().contains(queryLower) || matchesPhone(contact.phoneNumber)
    }.map { contact ->
        val subtitle = contact.label?.takeIf { it.isNotBlank() }
            ?.let { "${contact.phoneNumber} · $it" }
            ?: contact.phoneNumber
        val platforms = if (contact.availablePlatforms.isNotEmpty()) {
            Platform.entries.filter { it in contact.availablePlatforms }
        } else {
            fallbackPhonePlatforms
        }
        HomeContactSearchResult.DeviceContact(
            contact = contact,
            subtitle = subtitle,
            platforms = platforms,
        )
    }

    val results = (matchedPeople + matchedContacts).sortedWith(
        compareBy<HomeContactSearchResult>(
            { !it.displayName.lowercase().startsWith(queryLower) },
            { if (it is HomeContactSearchResult.SavedPerson) 0 else 1 },
            { it.displayName.lowercase() },
        ),
    )

    val quickCandidate = RecipientInputParser.parseQuickSearch(trimmed)?.let { parsed ->
        val alreadyExists = if (parsed.isPhoneNumber) {
            val targetKey = Person.phoneMatchKeyOf(parsed.address)
            results.any { result ->
                when (result) {
                    is HomeContactSearchResult.SavedPerson ->
                        targetKey != null && result.person.phoneMatchKey == targetKey
                    is HomeContactSearchResult.DeviceContact ->
                        targetKey != null && Person.phoneMatchKeyOf(result.contact.phoneNumber) == targetKey
                }
            }
        } else {
            val normalizedTarget = parsed.address.trim().removePrefix("@").lowercase()
            results.any { result ->
                result is HomeContactSearchResult.SavedPerson && (
                    result.person.telegramHandle?.trim()?.removePrefix("@")?.lowercase() == normalizedTarget ||
                        result.person.messengerHandle?.trim()?.removePrefix("@")?.lowercase() == normalizedTarget
                    )
            }
        }
        if (alreadyExists) {
            null
        } else {
            HomeQuickScheduleCandidate(
                recipient = Recipient(address = parsed.address),
                inferredPlatform = parsed.inferredPlatform,
                isPhoneNumber = parsed.isPhoneNumber,
                fromLink = parsed.fromLink,
            )
        }
    }

    return results to quickCandidate
}

private data class EnvironmentSnapshot(
    val accessibilityEnabled: Boolean,
    val exactAlarmsEnabled: Boolean,
    val hasContactsPermission: Boolean,
    val installedPlatforms: Set<Platform>,
    val today: LocalDate,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    observeUpcomingScheduledMessages: ObserveUpcomingScheduledMessages,
    observeSendHistory: ObserveSendHistory,
    observePeopleWithGroups: ObservePeopleWithGroups,
    private val deviceContactsRepository: DeviceContactsRepository,
    private val resolveComposeRecipients: ResolveComposeRecipients,
    private val handoff: RecipientSelectionHandoff,
    private val setMessagePaused: SetMessagePaused,
    private val deleteScheduledMessage: DeleteScheduledMessage,
    private val capabilities: SystemCapabilities,
    private val time: TimeProvider,
) : ViewModel() {

    private val selectedTab = MutableStateFlow(HomeTab.HOME)
    private val selectedScheduledSubTab = MutableStateFlow(ScheduledSubTab.PENDING)
    private val pendingDeleteId = MutableStateFlow<Long?>(null)
    private val contactSearchQuery = MutableStateFlow("")
    private val deviceContacts = MutableStateFlow<List<DeviceContactCandidate>>(emptyList())
    private val isLoadingContacts = MutableStateFlow(false)
    private val environment = MutableStateFlow(readEnvironment())

    private val _events = MutableSharedFlow<HomeEvent>()
    val events: SharedFlow<HomeEvent> = _events.asSharedFlow()

    private val dataInputs = combine(
        observeUpcomingScheduledMessages(),
        observeSendHistory(),
        observePeopleWithGroups(),
        ::Triple,
    )
    private val contactSearchInputs = combine(
        contactSearchQuery,
        deviceContacts,
        isLoadingContacts,
        ::Triple,
    )
    private val tabSelection = combine(selectedTab, selectedScheduledSubTab, ::Pair)

    val uiState: StateFlow<HomeUiState> = combine(
        dataInputs,
        contactSearchInputs,
        tabSelection,
        environment,
        pendingDeleteId,
    ) { (messages, history, peopleWithGroups), (query, contacts, loadingContacts), (tab, scheduledSubTab), env, deleteId ->
        val people = peopleWithGroups.map { it.person }
        val (results, quickCandidate) = buildHomeContactSearch(
            query = query,
            people = people,
            deviceContacts = contacts,
            installedPlatforms = env.installedPlatforms,
        )
        HomeUiState(
            isLoading = false,
            selectedTab = tab,
            selectedScheduledSubTab = scheduledSubTab,
            messages = messages,
            history = history,
            accessibilityEnabled = env.accessibilityEnabled,
            exactAlarmsEnabled = env.exactAlarmsEnabled,
            pendingDeleteId = deleteId,
            today = env.today,
            contactSearchQuery = query,
            contactSearchResults = results,
            quickScheduleCandidate = quickCandidate,
            hasContactsPermission = env.hasContactsPermission,
            isLoadingContacts = loadingContacts,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    init {
        if (environment.value.hasContactsPermission) {
            loadDeviceContacts(showLoading = true)
        }
    }

    fun refreshCapabilities() {
        val env = readEnvironment()
        environment.value = env
        if (env.hasContactsPermission) {
            loadDeviceContacts(showLoading = deviceContacts.value.isEmpty())
        } else {
            deviceContacts.value = emptyList()
            isLoadingContacts.value = false
        }
    }

    fun onContactsPermissionResult() {
        val env = readEnvironment()
        environment.value = env
        if (env.hasContactsPermission) {
            loadDeviceContacts(showLoading = true)
        } else {
            deviceContacts.value = emptyList()
            isLoadingContacts.value = false
        }
    }

    fun updateContactSearchQuery(query: String) {
        contactSearchQuery.value = query
    }

    fun clearContactSearch() {
        contactSearchQuery.value = ""
    }

    fun selectTab(tab: HomeTab) {
        if (tab != selectedTab.value) {
            contactSearchQuery.value = ""
        }
        selectedTab.value = tab
    }

    fun selectScheduledSubTab(tab: ScheduledSubTab) {
        selectedScheduledSubTab.value = tab
    }

    fun stageComposeForSearchResult(result: HomeContactSearchResult) {
        val selection = when (result) {
            is HomeContactSearchResult.SavedPerson ->
                RecipientSelection(selectedPersonIds = listOf(result.person.id))
            is HomeContactSearchResult.DeviceContact -> {
                val recipient = Recipient(
                    address = result.contact.phoneNumber,
                    displayName = result.contact.displayName,
                )
                val preferredPlatform = pickDefaultPlatformForContact(
                    availablePlatforms = result.contact.availablePlatforms,
                    installedPlatforms = environment.value.installedPlatforms,
                )
                val individualPlatforms = if (preferredPlatform != null) {
                    mapOf(resolveComposeRecipients.recipientDedupKey(recipient) to setOf(preferredPlatform))
                } else {
                    emptyMap()
                }
                RecipientSelection(
                    directRecipients = listOf(recipient),
                    individualPlatforms = individualPlatforms,
                )
            }
        }
        handoff.putInitialForCompose(selection)
        contactSearchQuery.value = ""
    }

    fun stageComposeForQuickSchedule(candidate: HomeQuickScheduleCandidate) {
        val individualPlatforms = if (candidate.inferredPlatform != null) {
            mapOf(resolveComposeRecipients.recipientDedupKey(candidate.recipient) to setOf(candidate.inferredPlatform))
        } else {
            emptyMap()
        }
        handoff.putInitialForCompose(
            RecipientSelection(
                directRecipients = listOf(candidate.recipient),
                individualPlatforms = individualPlatforms,
            ),
        )
        contactSearchQuery.value = ""
    }

    fun togglePause(message: ScheduledMessage) {
        viewModelScope.launch {
            val shouldPause = message.status != MessageStatus.PAUSED
            val ok = setMessagePaused(message.id, paused = shouldPause)
            if (!ok) {
                _events.emit(HomeEvent.ResumePastFailed)
            }
        }
    }

    fun requestDelete(id: Long) {
        pendingDeleteId.value = id
    }

    fun cancelDelete() {
        pendingDeleteId.value = null
    }

    fun confirmDelete() {
        val id = pendingDeleteId.value ?: return
        pendingDeleteId.value = null
        viewModelScope.launch {
            deleteScheduledMessage(id)
        }
    }

    private fun loadDeviceContacts(showLoading: Boolean) {
        viewModelScope.launch {
            if (showLoading) isLoadingContacts.value = true
            try {
                deviceContacts.value = deviceContactsRepository.fetchDeviceContacts()
            } finally {
                if (showLoading) isLoadingContacts.value = false
            }
        }
    }

    private fun pickDefaultPlatformForContact(
        availablePlatforms: Set<Platform>,
        installedPlatforms: Set<Platform>,
    ): Platform? {
        if (availablePlatforms.isEmpty()) return null
        val preferredOrder = listOf(
            Platform.WHATSAPP,
            Platform.WHATSAPP_BUSINESS,
            Platform.TELEGRAM,
        )
        return preferredOrder.firstOrNull { it in availablePlatforms && it in installedPlatforms }
            ?: preferredOrder.firstOrNull { it in availablePlatforms }
            ?: availablePlatforms.firstOrNull()
    }

    private fun readEnvironment(): EnvironmentSnapshot = EnvironmentSnapshot(
        accessibilityEnabled = capabilities.isAccessibilityServiceEnabled(),
        exactAlarmsEnabled = capabilities.canScheduleExactAlarms(),
        hasContactsPermission = capabilities.hasContactsPermission(),
        installedPlatforms = capabilities.installedPlatforms(),
        today = time.now().atZone(time.zone()).toLocalDate(),
    )
}
