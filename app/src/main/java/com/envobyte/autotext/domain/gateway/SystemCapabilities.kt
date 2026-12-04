package com.envobyte.autotext.domain.gateway

import com.envobyte.autotext.domain.model.Platform

/** Read-only view of device state that affects whether automatic sending can work. */
interface SystemCapabilities {
    fun isAccessibilityServiceEnabled(): Boolean
    fun canScheduleExactAlarms(): Boolean
    fun canUseFullScreenIntent(): Boolean
    fun areNotificationsEnabled(): Boolean
    fun isIgnoringBatteryOptimizations(): Boolean
    fun installedPlatforms(): Set<Platform>
    fun hasContactsPermission(): Boolean
    fun hasCalendarPermission(): Boolean
}

/** Persisted onboarding / consent flags. */
interface OnboardingStore {
    suspend fun isAccessibilityConsentGiven(): Boolean
    suspend fun setAccessibilityConsentGiven(given: Boolean)
    suspend fun isOnboardingCompleted(): Boolean
    suspend fun setOnboardingCompleted(completed: Boolean)
}
