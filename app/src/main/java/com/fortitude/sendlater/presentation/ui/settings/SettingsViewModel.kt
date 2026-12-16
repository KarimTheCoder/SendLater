package com.fortitude.sendlater.presentation.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fortitude.sendlater.domain.gateway.CalendarPreferences
import com.fortitude.sendlater.domain.gateway.OnboardingStore
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.scheduler.CalendarReminderScheduler
import com.fortitude.sendlater.domain.time.TimeProvider
import com.fortitude.sendlater.domain.usecase.nextDailyReminderInstant
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val notificationsEnabled: Boolean = false,
    val exactAlarmsEnabled: Boolean = false,
    val fullScreenIntentEnabled: Boolean = true,
    val accessibilityEnabled: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val contactsPermissionGranted: Boolean = false,
    val calendarPermissionGranted: Boolean = false,
    val calendarRemindersEnabled: Boolean = true,
    val holidayRemindersEnabled: Boolean = true,
    val installedPlatforms: Set<Platform> = emptySet(),
    val showDisclosureDialog: Boolean = false,
    val pendingOpenSettingsAfterConsent: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val capabilities: SystemCapabilities,
    private val onboardingStore: OnboardingStore,
    private val calendarPreferences: CalendarPreferences,
    private val reminderScheduler: CalendarReminderScheduler,
    private val time: TimeProvider,
) : ViewModel() {

    private val baseState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = combine(
        baseState,
        calendarPreferences.observeRemindersEnabled(),
        calendarPreferences.observeHolidayRemindersEnabled(),
    ) { state, remindersEnabled, holidayRemindersEnabled ->
        state.copy(
            calendarRemindersEnabled = remindersEnabled,
            holidayRemindersEnabled = holidayRemindersEnabled,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    init {
        refresh()
    }

    fun refresh() {
        baseState.update {
            it.copy(
                notificationsEnabled = capabilities.areNotificationsEnabled(),
                exactAlarmsEnabled = capabilities.canScheduleExactAlarms(),
                fullScreenIntentEnabled = capabilities.canUseFullScreenIntent(),
                accessibilityEnabled = capabilities.isAccessibilityServiceEnabled(),
                batteryUnrestricted = capabilities.isIgnoringBatteryOptimizations(),
                contactsPermissionGranted = capabilities.hasContactsPermission(),
                calendarPermissionGranted = capabilities.hasCalendarPermission(),
                installedPlatforms = capabilities.installedPlatforms(),
            )
        }
    }

    fun setCalendarRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            calendarPreferences.setRemindersEnabled(enabled)
            syncDailyReminderSchedule()
        }
    }

    fun setHolidayRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            calendarPreferences.setHolidayRemindersEnabled(enabled)
            syncDailyReminderSchedule()
        }
    }

    private suspend fun syncDailyReminderSchedule() {
        val anyEnabled = calendarPreferences.isAnyReminderEnabled()
        if (anyEnabled && (capabilities.hasContactsPermission() || capabilities.hasCalendarPermission())) {
            reminderScheduler.scheduleDailyCheck(nextDailyReminderInstant(time.now(), time.zone()))
        } else if (!anyEnabled) {
            reminderScheduler.cancelDailyCheck()
        }
    }

    fun onAccessibilityRowClick(openSettings: () -> Unit) {
        viewModelScope.launch {
            if (onboardingStore.isAccessibilityConsentGiven()) {
                openSettings()
            } else {
                baseState.update {
                    it.copy(showDisclosureDialog = true, pendingOpenSettingsAfterConsent = true)
                }
            }
        }
    }

    fun showDisclosureReadOnly() {
        baseState.update {
            it.copy(showDisclosureDialog = true, pendingOpenSettingsAfterConsent = false)
        }
    }

    fun dismissDisclosure() {
        baseState.update {
            it.copy(showDisclosureDialog = false, pendingOpenSettingsAfterConsent = false)
        }
    }

    fun confirmDisclosure(openSettings: () -> Unit) {
        viewModelScope.launch {
            onboardingStore.setAccessibilityConsentGiven(true)
            val shouldOpen = baseState.value.pendingOpenSettingsAfterConsent
            baseState.update {
                it.copy(showDisclosureDialog = false, pendingOpenSettingsAfterConsent = false)
            }
            if (shouldOpen) openSettings()
        }
    }
}
