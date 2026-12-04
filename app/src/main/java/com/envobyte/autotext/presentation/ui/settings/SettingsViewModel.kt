package com.envobyte.autotext.presentation.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.envobyte.autotext.domain.gateway.OnboardingStore
import com.envobyte.autotext.domain.gateway.SystemCapabilities
import com.envobyte.autotext.domain.model.Platform
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val notificationsEnabled: Boolean = false,
    val exactAlarmsEnabled: Boolean = false,
    val fullScreenIntentEnabled: Boolean = true,
    val accessibilityEnabled: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val installedPlatforms: Set<Platform> = emptySet(),
    val showDisclosureDialog: Boolean = false,
    val pendingOpenSettingsAfterConsent: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val capabilities: SystemCapabilities,
    private val onboardingStore: OnboardingStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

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
                installedPlatforms = capabilities.installedPlatforms(),
            )
        }
    }

    fun onAccessibilityRowClick(openSettings: () -> Unit) {
        viewModelScope.launch {
            if (onboardingStore.isAccessibilityConsentGiven()) {
                openSettings()
            } else {
                _uiState.update {
                    it.copy(showDisclosureDialog = true, pendingOpenSettingsAfterConsent = true)
                }
            }
        }
    }

    fun showDisclosureReadOnly() {
        _uiState.update {
            it.copy(showDisclosureDialog = true, pendingOpenSettingsAfterConsent = false)
        }
    }

    fun dismissDisclosure() {
        _uiState.update {
            it.copy(showDisclosureDialog = false, pendingOpenSettingsAfterConsent = false)
        }
    }

    fun confirmDisclosure(openSettings: () -> Unit) {
        viewModelScope.launch {
            onboardingStore.setAccessibilityConsentGiven(true)
            val shouldOpen = _uiState.value.pendingOpenSettingsAfterConsent
            _uiState.update {
                it.copy(showDisclosureDialog = false, pendingOpenSettingsAfterConsent = false)
            }
            if (shouldOpen) openSettings()
        }
    }
}
