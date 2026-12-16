package com.fortitude.sendlater.domain.gateway

import kotlinx.coroutines.flow.Flow

/** Persisted settings and notification dedup state for proactive calendar reminders. */
interface CalendarPreferences {
    fun observeRemindersEnabled(): Flow<Boolean>
    suspend fun isRemindersEnabled(): Boolean
    suspend fun setRemindersEnabled(enabled: Boolean)
    fun observeHolidayRemindersEnabled(): Flow<Boolean>
    suspend fun isHolidayRemindersEnabled(): Boolean
    suspend fun setHolidayRemindersEnabled(enabled: Boolean)
    suspend fun isAnyReminderEnabled(): Boolean = isRemindersEnabled() || isHolidayRemindersEnabled()
    suspend fun getNotifiedMarkers(): Set<String>
    suspend fun addNotifiedMarkers(markers: Set<String>)
}
