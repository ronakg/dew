package com.dew.widgets.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.dewPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dew_widgets_prefs"
)

data class CachedWeatherState(
    val config: WidgetConfig = WidgetConfig(),
    val snapshot: WeatherSnapshot? = null,
    val lastError: String? = null
)

class WidgetPreferencesRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
) {
    constructor(context: Context) : this(context.applicationContext.dewPreferencesDataStore)

    val stateFlow: Flow<CachedWeatherState> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs -> decodeState(prefs) }

    suspend fun getState(): CachedWeatherState = stateFlow.first()

    suspend fun getConfig(): WidgetConfig = getState().config

    /**
     * Single atomic read-modify-write entry point for all [WidgetConfig] updates so concurrent
     * widget toggles and companion-screen edits never clobber each other.
     */
    suspend fun updateConfig(transform: (WidgetConfig) -> WidgetConfig): WidgetConfig {
        lateinit var updated: WidgetConfig
        dataStore.edit { prefs ->
            val current = decodeConfig(prefs[KEY_CONFIG_JSON])
            updated = transform(current)
            prefs[KEY_CONFIG_JSON] = json.encodeToString(updated)
        }
        return updated
    }

    /**
     * Atomically commits [snapshot] only if the stored location target still matches the target
     * that initiated the sync, preventing slower in-flight syncs from overwriting a newly pinned
     * city or switched location mode.
     */
    suspend fun saveSnapshotIfTargetMatches(
        snapshot: WeatherSnapshot,
        expectedMode: LocationMode,
        expectedPinned: PinnedLocation?
    ): Boolean {
        var committed = false
        dataStore.edit { prefs ->
            val currentConfig = decodeConfig(prefs[KEY_CONFIG_JSON])
            val matches = currentConfig.locationMode == expectedMode &&
                (expectedMode == LocationMode.CURRENT_LOCATION || currentConfig.pinnedLocation == expectedPinned)
            if (matches) {
                prefs[KEY_SNAPSHOT_JSON] = json.encodeToString(snapshot)
                prefs.remove(KEY_LAST_ERROR)
                committed = true
            }
        }
        return committed
    }

    suspend fun recordSyncError(message: String) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_ERROR] = message
        }
    }

    private fun decodeState(prefs: Preferences): CachedWeatherState {
        val config = decodeConfig(prefs[KEY_CONFIG_JSON])
        val snapshot = prefs[KEY_SNAPSHOT_JSON]?.let { raw ->
            runCatching { json.decodeFromString<WeatherSnapshot>(raw) }.getOrNull()
        }
        return CachedWeatherState(
            config = config,
            snapshot = snapshot,
            lastError = prefs[KEY_LAST_ERROR]
        )
    }

    private fun decodeConfig(raw: String?): WidgetConfig {
        if (raw.isNullOrBlank()) return WidgetConfig()
        return runCatching { json.decodeFromString<WidgetConfig>(raw) }.getOrDefault(WidgetConfig())
    }

    companion object {
        private val KEY_CONFIG_JSON = stringPreferencesKey("widget_config_json")
        private val KEY_SNAPSHOT_JSON = stringPreferencesKey("weather_snapshot_json")
        private val KEY_LAST_ERROR = stringPreferencesKey("last_sync_error")
    }
}
