package com.envobyte.autotext.domain.gateway

import kotlinx.coroutines.flow.Flow

/** Persisted settings and notification dedup state for proactive calendar reminders. */
interface CalendarPreferences {
    fun observeRemindersEnabled(): Flow<Boolean>
    suspend fun isRemindersEnabled(): Boolean
    suspend fun setRemindersEnabled(enabled: Boolean)
    suspend fun getNotifiedMarkers(): Set<String>
    suspend fun addNotifiedMarkers(markers: Set<String>)
}
