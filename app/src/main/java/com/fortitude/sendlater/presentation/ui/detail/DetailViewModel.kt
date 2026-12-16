package com.fortitude.sendlater.presentation.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.model.SendLog
import com.fortitude.sendlater.domain.usecase.DeleteScheduledMessage
import com.fortitude.sendlater.domain.usecase.ObserveScheduledMessage
import com.fortitude.sendlater.domain.usecase.ObserveSendHistory
import com.fortitude.sendlater.domain.usecase.SetMessagePaused
import com.fortitude.sendlater.presentation.automation.SendQueue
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
import javax.inject.Inject

sealed interface DetailEvent {
    data object SendNowQueued : DetailEvent
    data object ResumePastFailed : DetailEvent
    data object Deleted : DetailEvent
}

data class DetailUiState(
    val isLoading: Boolean = true,
    val message: ScheduledMessage? = null,
    val logs: List<SendLog> = emptyList(),
    val showDeleteDialog: Boolean = false,
)

@HiltViewModel
class DetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    observeScheduledMessage: ObserveScheduledMessage,
    observeSendHistory: ObserveSendHistory,
    private val setMessagePaused: SetMessagePaused,
    private val deleteScheduledMessage: DeleteScheduledMessage,
    private val sendQueue: SendQueue,
) : ViewModel() {

    private val messageId: Long = savedStateHandle.get<Long>("messageId") ?: -1L
    private val showDeleteDialog = MutableStateFlow(false)
    private val _events = MutableSharedFlow<DetailEvent>()
    val events: SharedFlow<DetailEvent> = _events.asSharedFlow()

    val uiState: StateFlow<DetailUiState> = combine(
        observeScheduledMessage(messageId),
        observeSendHistory.forMessage(messageId),
        showDeleteDialog,
    ) { message, logs, deleteDialog ->
        DetailUiState(
            isLoading = false,
            message = message,
            logs = logs,
            showDeleteDialog = deleteDialog,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DetailUiState(),
    )

    fun togglePause() {
        val message = uiState.value.message ?: return
        viewModelScope.launch {
            val ok = setMessagePaused(
                id = message.id,
                paused = message.status != com.fortitude.sendlater.domain.model.MessageStatus.PAUSED,
            )
            if (!ok) _events.emit(DetailEvent.ResumePastFailed)
        }
    }

    fun sendNow() {
        val message = uiState.value.message ?: return
        sendQueue.enqueue(message, forceAuto = true)
        viewModelScope.launch {
            _events.emit(DetailEvent.SendNowQueued)
        }
    }

    fun requestDelete() {
        showDeleteDialog.value = true
    }

    fun cancelDelete() {
        showDeleteDialog.value = false
    }

    fun confirmDelete() {
        val message = uiState.value.message ?: return
        showDeleteDialog.value = false
        viewModelScope.launch {
            deleteScheduledMessage(message.id)
            _events.emit(DetailEvent.Deleted)
        }
    }
}
