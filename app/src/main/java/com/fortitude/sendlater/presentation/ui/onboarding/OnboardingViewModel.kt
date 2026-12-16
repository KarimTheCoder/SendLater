package com.fortitude.sendlater.presentation.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fortitude.sendlater.domain.gateway.OnboardingStore
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val notificationsEnabled: Boolean = false,
    val exactAlarmsEnabled: Boolean = false,
    val fullScreenIntentEnabled: Boolean = true,
    val accessibilityEnabled: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val showDisclosureDialog: Boolean = false,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val capabilities: SystemCapabilities,
    private val onboardingStore: OnboardingStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        _uiState.update {
            it.copy(
                notificationsEnabled = capabilities.areNotificationsEnabled(),
                exactAlarmsEnabled = capabilities.canScheduleExactAlarms(),
                fullScreenIntentEnabled = capabilities.canUseFullScreenIntent(),
                accessibilityEnabled = capabilities.isAccessibilityServiceEnabled(),
                batteryUnrestricted = capabilities.isIgnoringBatteryOptimizations(),
            )
        }
    }

    fun requestAccessibilitySetup() {
        _uiState.update { it.copy(showDisclosureDialog = true) }
    }

    fun dismissDisclosure() {
        _uiState.update { it.copy(showDisclosureDialog = false) }
    }

    fun confirmDisclosure(onReadyForSettings: () -> Unit) {
        viewModelScope.launch {
            onboardingStore.setAccessibilityConsentGiven(true)
            _uiState.update { it.copy(showDisclosureDialog = false) }
            onReadyForSettings()
        }
    }

    fun completeOnboarding(onDone: () -> Unit) {
        viewModelScope.launch {
            onboardingStore.setOnboardingCompleted(true)
            onDone()
        }
    }
}
