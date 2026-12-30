package com.dew.widgets.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WidgetPreferencesRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createDataStore(name: String) = PreferenceDataStoreFactory.create(
        produceFile = { File(tempFolder.newFolder(), "$name.preferences_pb") }
    )

    @Test
    fun updateConfig_concurrentEditsDoNotClobberUnrelatedFields() = runTest {
        val dataStore = createDataStore("atomic_edits")
        val repo = WidgetPreferencesRepository(dataStore)
        val sf = PinnedLocation("San Francisco", "California", "US", 37.7749, -122.4194)

        val jobs = listOf(
            async { repo.updateConfig { it.copy(temperatureUnit = TemperatureUnit.CELSIUS) } },
            async { repo.updateConfig { it.copy(locationMode = LocationMode.PINNED_CITY, pinnedLocation = sf) } },
            async { repo.updateConfig { it.copy(refreshInterval = RefreshInterval.HOURS_3) } },
            async { repo.updateConfig { it.copy(weatherAppPackage = "com.google.android.apps.weather") } }
        )
        jobs.awaitAll()

        val finalConfig = repo.getConfig()
        assertEquals(TemperatureUnit.CELSIUS, finalConfig.temperatureUnit)
        assertEquals(LocationMode.PINNED_CITY, finalConfig.locationMode)
        assertEquals(sf, finalConfig.pinnedLocation)
        assertEquals(RefreshInterval.HOURS_3, finalConfig.refreshInterval)
        assertEquals("com.google.android.apps.weather", finalConfig.weatherAppPackage)
    }

    @Test
    fun legacyJsonWithRetiredThemePreset_decodesWithoutLosingFields() = runTest {
        val dataStore = createDataStore("legacy_theme_preset")
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("widget_config_json")] = """
                {
                  "locationMode": "PINNED_CITY",
                  "pinnedLocation": {
                    "name": "Union City",
                    "admin1": "California",
                    "countryCode": "US",
                    "latitude": 37.5934,
                    "longitude": -122.0439
                  },
                  "temperatureUnit": "CELSIUS",
                  "refreshInterval": "HOURS_3",
                  "weatherAppPackage": "com.google.android.apps.weather",
                  "themePreset": "BOTANICAL"
                }
            """.trimIndent()
        }

        val config = WidgetPreferencesRepository(dataStore).getConfig()
        assertEquals(LocationMode.PINNED_CITY, config.locationMode)
        assertEquals("Union City, CA", config.pinnedLocation?.shortLabel())
        assertEquals(TemperatureUnit.CELSIUS, config.temperatureUnit)
        assertEquals(RefreshInterval.HOURS_3, config.refreshInterval)
        assertEquals("com.google.android.apps.weather", config.weatherAppPackage)
    }

    @Test
    fun saveSnapshotIfTargetMatches_rejectsStaleSyncAfterPinnedCityChanged() = runTest {
        val dataStore = createDataStore("stale_guard")
        val repo = WidgetPreferencesRepository(dataStore)
        val sf = PinnedLocation("San Francisco", "California", "US", 37.7749, -122.4194)
        val nyc = PinnedLocation("New York", "New York", "US", 40.7128, -74.0060)

        repo.updateConfig { it.copy(locationMode = LocationMode.PINNED_CITY, pinnedLocation = nyc) }

        val staleSfSnapshot = WeatherSnapshot.previewSample().copy(locationLabel = "San Francisco, CA")
        val committedStale = repo.saveSnapshotIfTargetMatches(
            snapshot = staleSfSnapshot,
            expectedMode = LocationMode.PINNED_CITY,
            expectedPinned = sf
        )
        assertFalse(committedStale)
        assertNull(repo.getState().snapshot)

        val freshNycSnapshot = WeatherSnapshot.previewSample().copy(locationLabel = "New York, NY")
        val committedFresh = repo.saveSnapshotIfTargetMatches(
            snapshot = freshNycSnapshot,
            expectedMode = LocationMode.PINNED_CITY,
            expectedPinned = nyc
        )
        assertTrue(committedFresh)
        assertEquals("New York, NY", repo.getState().snapshot?.locationLabel)
    }

    @Test
    fun corruptJsonInDataStore_recoversToDefaultsCleanly() = runTest {
        val dataStore = createDataStore("corrupt_json")
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("widget_config_json")] = "{corrupt"
            prefs[stringPreferencesKey("weather_snapshot_json")] = "{corrupt"
        }

        val repo = WidgetPreferencesRepository(dataStore)
        val state = repo.getState()
        assertEquals(WidgetConfig(), state.config)
        assertNull(state.snapshot)
    }
}
