package com.fortitude.sendlater.presentation.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.time.TimeProvider
import com.fortitude.sendlater.domain.usecase.DeleteScheduledMessage
import com.fortitude.sendlater.domain.usecase.ObserveSendHistory
import com.fortitude.sendlater.domain.usecase.ObserveUpcomingScheduledMessages
import com.fortitude.sendlater.domain.usecase.SetMessagePaused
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
)

private data class EnvironmentSnapshot(
    val accessibilityEnabled: Boolean,
    val exactAlarmsEnabled: Boolean,
    val today: LocalDate,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    observeUpcomingScheduledMessages: ObserveUpcomingScheduledMessages,
    observeSendHistory: ObserveSendHistory,
    private val setMessagePaused: SetMessagePaused,
    private val deleteScheduledMessage: DeleteScheduledMessage,
    private val capabilities: SystemCapabilities,
    private val time: TimeProvider,
) : ViewModel() {

    private val selectedTab = MutableStateFlow(HomeTab.HOME)
    private val selectedScheduledSubTab = MutableStateFlow(ScheduledSubTab.PENDING)
    private val pendingDeleteId = MutableStateFlow<Long?>(null)
    private val environment = MutableStateFlow(readEnvironment())

    private val _events = MutableSharedFlow<HomeEvent>()
    val events: SharedFlow<HomeEvent> = _events.asSharedFlow()

    private val tabSelection = combine(selectedTab, selectedScheduledSubTab, ::Pair)

    val uiState: StateFlow<HomeUiState> = combine(
        observeUpcomingScheduledMessages(),
        observeSendHistory(),
        tabSelection,
        environment,
        pendingDeleteId,
    ) { messages, history, (tab, scheduledSubTab), env, deleteId ->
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
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    fun refreshCapabilities() {
        environment.value = readEnvironment()
    }

    fun selectTab(tab: HomeTab) {
        selectedTab.value = tab
    }

    fun selectScheduledSubTab(tab: ScheduledSubTab) {
        selectedScheduledSubTab.value = tab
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

    private fun readEnvironment(): EnvironmentSnapshot = EnvironmentSnapshot(
        accessibilityEnabled = capabilities.isAccessibilityServiceEnabled(),
        exactAlarmsEnabled = capabilities.canScheduleExactAlarms(),
        today = time.now().atZone(time.zone()).toLocalDate(),
    )
}
