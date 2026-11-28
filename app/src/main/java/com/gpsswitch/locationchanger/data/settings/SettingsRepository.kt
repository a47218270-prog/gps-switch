package com.gpsswitch.locationchanger.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Small settings kept on the phone with DataStore. */
class SettingsRepository(private val context: Context) {
    private val darkKey = booleanPreferencesKey("dark_theme")
    private val runningKey = booleanPreferencesKey("simulation_running")
    private val countryKey = stringPreferencesKey("country")

    /** Dark mode is the default. */
    val darkTheme: Flow<Boolean> = context.dataStore.data.map { it[darkKey] ?: true }
    val country: Flow<String> = context.dataStore.data.map { it[countryKey] ?: "sa" }

    suspend fun setDarkTheme(value: Boolean) = context.dataStore.edit { it[darkKey] = value }
    suspend fun setCountry(code: String) = context.dataStore.edit { it[countryKey] = code }

    /** Remembered so the app can tell, when reopened, that the simulation was stopped by the system. */
    suspend fun setSimulationRunning(value: Boolean) = context.dataStore.edit { it[runningKey] = value }
    suspend fun wasSimulationRunning(): Boolean = context.dataStore.data.first()[runningKey] ?: false
}
