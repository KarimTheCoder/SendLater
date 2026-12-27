package com.fortitude.sendlater.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fortitude.sendlater.domain.gateway.CalendarPreferences
import com.fortitude.sendlater.domain.model.CalendarViewMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

private val Context.calendarPrefsStore: DataStore<Preferences> by preferencesDataStore(name = "calendar_prefs")

class CalendarPreferencesImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : CalendarPreferences {

    override fun observeRemindersEnabled(): Flow<Boolean> =
        context.calendarPrefsStore.data.map { it[KEY_REMINDERS_ENABLED] ?: true }

    override suspend fun isRemindersEnabled(): Boolean =
        context.calendarPrefsStore.data.first()[KEY_REMINDERS_ENABLED] ?: true

    override suspend fun setRemindersEnabled(enabled: Boolean) {
        context.calendarPrefsStore.edit { it[KEY_REMINDERS_ENABLED] = enabled }
    }

    override fun observeHolidayRemindersEnabled(): Flow<Boolean> =
        context.calendarPrefsStore.data.map { it[KEY_HOLIDAY_REMINDERS_ENABLED] ?: true }

    override suspend fun isHolidayRemindersEnabled(): Boolean =
        context.calendarPrefsStore.data.first()[KEY_HOLIDAY_REMINDERS_ENABLED] ?: true

    override suspend fun setHolidayRemindersEnabled(enabled: Boolean) {
        context.calendarPrefsStore.edit { it[KEY_HOLIDAY_REMINDERS_ENABLED] = enabled }
    }

    override fun observeCalendarViewMode(): Flow<CalendarViewMode> =
        context.calendarPrefsStore.data.map { prefs ->
            val raw = prefs[KEY_CALENDAR_VIEW_MODE]
            CalendarViewMode.entries.firstOrNull { it.name == raw } ?: CalendarViewMode.HORIZONTAL_DAY
        }

    override suspend fun setCalendarViewMode(mode: CalendarViewMode) {
        context.calendarPrefsStore.edit { it[KEY_CALENDAR_VIEW_MODE] = mode.name }
    }

    override suspend fun getNotifiedMarkers(): Set<String> =
        context.calendarPrefsStore.data.first()[KEY_NOTIFIED_MARKERS] ?: emptySet()

    override suspend fun addNotifiedMarkers(markers: Set<String>) {
        if (markers.isEmpty()) return
        context.calendarPrefsStore.edit { prefs ->
            val current = prefs[KEY_NOTIFIED_MARKERS] ?: emptySet()
            val merged = (current + markers).toList()
            val capped = if (merged.size > MAX_STORED_MARKERS) {
                merged.takeLast(MAX_STORED_MARKERS).toSet()
            } else {
                merged.toSet()
            }
            prefs[KEY_NOTIFIED_MARKERS] = capped
        }
    }

    private companion object {
        val KEY_REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val KEY_HOLIDAY_REMINDERS_ENABLED = booleanPreferencesKey("holiday_reminders_enabled")
        val KEY_CALENDAR_VIEW_MODE = stringPreferencesKey("calendar_view_mode")
        val KEY_NOTIFIED_MARKERS = stringSetPreferencesKey("notified_markers")
        const val MAX_STORED_MARKERS = 200
    }
}
