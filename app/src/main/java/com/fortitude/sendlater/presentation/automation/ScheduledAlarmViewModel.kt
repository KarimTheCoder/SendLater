package com.fortitude.sendlater.presentation.automation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.domain.usecase.GetScheduledMessage
import com.fortitude.sendlater.domain.usecase.RejectScheduledMessage
import com.fortitude.sendlater.domain.usecase.SnoozeScheduledMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ScheduledAlarmUiState(
    val isLoading: Boolean = true,
    val message: ScheduledMessage? = null,
    val isLocked: Boolean = false,
    val unlockCancelled: Boolean = false,
    val autoSendPending: Boolean = false,
    val isActing: Boolean = false,
)

@HiltViewModel
class ScheduledAlarmViewModel @Inject constructor(
    private val getScheduledMessage: GetScheduledMessage,
    private val snoozeScheduledMessage: SnoozeScheduledMessage,
    private val rejectScheduledMessage: RejectScheduledMessage,
    private val sendQueue: SendQueue,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScheduledAlarmUiState())
    val uiState: StateFlow<ScheduledAlarmUiState> = _uiState.asStateFlow()

    fun load(messageId: Long, isLocked: Boolean, autoSend: Boolean) {
        _uiState.update {
            it.copy(
                isLoading = true,
                isLocked = isLocked,
                unlockCancelled = false,
                autoSendPending = autoSend,
            )
        }
        viewModelScope.launch {
            val message = getScheduledMessage(messageId)
            _uiState.update { it.copy(isLoading = false, message = message) }
        }
    }

    fun consumeAutoSend() {
        _uiState.update { it.copy(autoSendPending = false) }
    }

    fun refreshLockState(isLocked: Boolean) {
        _uiState.update { it.copy(isLocked = isLocked) }
    }

    fun onUnlockCancelled() {
        _uiState.update { it.copy(unlockCancelled = true, isActing = false) }
    }

    fun sendConfirmed() {
        val message = _uiState.value.message ?: return
        _uiState.update { it.copy(isActing = true) }
        sendQueue.enqueue(message, forceAuto = true)
    }

    fun snooze(onDone: () -> Unit) {
        val message = _uiState.value.message ?: return onDone()
        if (_uiState.value.isActing) return
        _uiState.update { it.copy(isActing = true) }
        viewModelScope.launch {
            snoozeScheduledMessage(message.id)
            onDone()
        }
    }

    fun reject(onDone: () -> Unit) {
        val message = _uiState.value.message ?: return onDone()
        if (_uiState.value.isActing) return
        _uiState.update { it.copy(isActing = true) }
        viewModelScope.launch {
            rejectScheduledMessage(message.id)
            onDone()
        }
    }
}
