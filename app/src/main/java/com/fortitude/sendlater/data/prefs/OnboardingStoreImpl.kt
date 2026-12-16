package com.fortitude.sendlater.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.fortitude.sendlater.domain.gateway.OnboardingStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "onboarding")

class OnboardingStoreImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : OnboardingStore {

    override suspend fun isAccessibilityConsentGiven(): Boolean = read(KEY_CONSENT)
    override suspend fun setAccessibilityConsentGiven(given: Boolean) = write(KEY_CONSENT, given)
    override suspend fun isOnboardingCompleted(): Boolean = read(KEY_ONBOARDED)
    override suspend fun setOnboardingCompleted(completed: Boolean) = write(KEY_ONBOARDED, completed)

    private suspend fun read(key: Preferences.Key<Boolean>): Boolean =
        context.dataStore.data.first()[key] ?: false

    private suspend fun write(key: Preferences.Key<Boolean>, value: Boolean) {
        context.dataStore.edit { it[key] = value }
    }

    private companion object {
        val KEY_CONSENT = booleanPreferencesKey("a11y_consent")
        val KEY_ONBOARDED = booleanPreferencesKey("onboarding_completed")
    }
}
