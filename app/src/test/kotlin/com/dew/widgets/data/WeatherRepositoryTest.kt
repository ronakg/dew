package com.dew.widgets.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class WeatherRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeLocationSource(
        var coarseGranted: Boolean = true,
        var bgGranted: Boolean = false,
        var coords: Coordinates? = Coordinates(37.7749, -122.4194),
        var label: String = "San Francisco, CA"
    ) : LocationSource {
        override fun hasCoarseLocationPermission(): Boolean = coarseGranted
        override fun hasBackgroundLocationPermission(): Boolean = bgGranted
        override suspend fun getBestAvailableLocation(): Coordinates? = if (coarseGranted) coords else null
        override suspend fun reverseGeocodeLabel(latitude: Double, longitude: Double): String = label
    }

    private fun sampleForecastJson(): String = """
        {
          "daily": {
            "time": ["2026-04-14", "2026-04-15"],
            "weather_code": [0, 61],
            "temperature_2m_max": [18.0, 15.0],
            "temperature_2m_min": [10.0, 9.0],
            "precipitation_probability_max": [10, 60]
          }
        }
    """.trimIndent()

    private fun createPrefs(name: String): WidgetPreferencesRepository {
        val ds = PreferenceDataStoreFactory.create(
            produceFile = { File(tempFolder.newFolder(), "$name.preferences_pb") }
        )
        return WidgetPreferencesRepository(ds)
    }

    @Test
    fun syncWeather_revokedLocationPermissionNeverFallsBackToCachedOrPinned() = runTest {
        val prefs = createPrefs("revoked_perm")
        val sf = PinnedLocation("San Francisco", "California", "US", 37.7749, -122.4194)
        prefs.updateConfig { it.copy(locationMode = LocationMode.CURRENT_LOCATION, pinnedLocation = sf) }
        prefs.saveSnapshotIfTargetMatches(
            snapshot = WeatherSnapshot.previewSample(),
            expectedMode = LocationMode.CURRENT_LOCATION,
            expectedPinned = sf
        )

        var httpCalls = 0
        val repo = WeatherRepository(
            preferences = prefs,
            client = OpenMeteoClient(httpFetcher = {
                httpCalls++
                sampleForecastJson()
            }),
            locationSource = FakeLocationSource(coarseGranted = false),
            onReschedulePeriodic = { _, _ -> },
            onEnqueueImmediate = {},
            onRefreshWidgets = {}
        )

        val outcome = repo.syncWeather()
        assertTrue(outcome is SyncOutcome.Failure)
        val failure = outcome as SyncOutcome.Failure
        assertFalse(failure.retryable)
        assertTrue(failure.reason.contains("Allow location"))
        assertEquals(0, httpCalls)
    }

    @Test
    fun syncWeather_missingPinnedCityIsNotRetryable() = runTest {
        val prefs = createPrefs("missing_city")
        prefs.updateConfig { it.copy(locationMode = LocationMode.PINNED_CITY, pinnedLocation = null) }

        val repo = WeatherRepository(
            preferences = prefs,
            client = OpenMeteoClient(httpFetcher = { sampleForecastJson() }),
            locationSource = FakeLocationSource(coarseGranted = true),
            onReschedulePeriodic = { _, _ -> },
            onEnqueueImmediate = {},
            onRefreshWidgets = {}
        )

        val outcome = repo.syncWeather()
        assertTrue(outcome is SyncOutcome.Failure)
        assertFalse((outcome as SyncOutcome.Failure).retryable)
    }

    @Test
    fun syncWeather_httpFailurePreservesCachedSnapshotAndRecordsError() = runTest {
        val prefs = createPrefs("http_fail")
        val sf = PinnedLocation("San Francisco", "California", "US", 37.7749, -122.4194)
        prefs.updateConfig { it.copy(locationMode = LocationMode.PINNED_CITY, pinnedLocation = sf) }
        prefs.saveSnapshotIfTargetMatches(WeatherSnapshot.previewSample(), LocationMode.PINNED_CITY, sf)

        var refreshCount = 0
        val repo = WeatherRepository(
            preferences = prefs,
            client = OpenMeteoClient(httpFetcher = { throw IOException("Network offline") }),
            locationSource = FakeLocationSource(),
            onReschedulePeriodic = { _, _ -> },
            onEnqueueImmediate = {},
            onRefreshWidgets = { refreshCount++ }
        )

        val outcome = repo.syncWeather()
        assertTrue(outcome is SyncOutcome.Failure)
        assertTrue((outcome as SyncOutcome.Failure).retryable)
        assertEquals("San Francisco, CA", prefs.getState().snapshot?.locationLabel)
        assertEquals("Network offline", prefs.getState().lastError)
        assertEquals(1, refreshCount)
    }

    @Test
    fun syncWeather_rethrowsCancellationWithoutWritingLastError() = runTest {
        val prefs = createPrefs("cancel_sync")
        val sf = PinnedLocation("San Francisco", "California", "US", 37.7749, -122.4194)
        prefs.updateConfig { it.copy(locationMode = LocationMode.PINNED_CITY, pinnedLocation = sf) }

        val repo = WeatherRepository(
            preferences = prefs,
            client = OpenMeteoClient(httpFetcher = { throw CancellationException("job cancelled") }),
            locationSource = FakeLocationSource(),
            onReschedulePeriodic = { _, _ -> },
            onEnqueueImmediate = {},
            onRefreshWidgets = {}
        )

        var caughtCancel = false
        try {
            repo.syncWeather()
        } catch (_: CancellationException) {
            caughtCancel = true
        }
        assertTrue(caughtCancel)
        assertNull(prefs.getState().lastError)
    }

    @Test
    fun syncWeather_midFlightCitySwitchPreventsStaleOverwrite() = runTest {
        val prefs = createPrefs("mid_flight")
        val sf = PinnedLocation("San Francisco", "California", "US", 37.7749, -122.4194)
        val nyc = PinnedLocation("New York", "New York", "US", 40.7128, -74.0060)
        prefs.updateConfig { it.copy(locationMode = LocationMode.PINNED_CITY, pinnedLocation = sf) }

        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val repo = WeatherRepository(
            preferences = prefs,
            client = OpenMeteoClient(httpFetcher = {
                started.complete(Unit)
                gate.await()
                sampleForecastJson()
            }),
            locationSource = FakeLocationSource(),
            onReschedulePeriodic = { _, _ -> },
            onEnqueueImmediate = {},
            onRefreshWidgets = {}
        )

        val inFlight = async { repo.syncWeather() }
        started.await()

        // User switches pinned city to NYC while SF network call is still in flight
        repo.updateConfig { it.copy(pinnedLocation = nyc) }
        gate.complete(Unit)
        inFlight.await()

        // SF response must not overwrite state after target switched to NYC
        assertNull(prefs.getState().snapshot)
    }

    @Test
    fun updateConfig_reschedulesPeriodicOnlyWhenIntervalChanges() = runTest {
        val prefs = createPrefs("reschedule")
        val rescheduled = mutableListOf<Pair<RefreshInterval, Boolean>>()
        var widgetRefreshes = 0

        val repo = WeatherRepository(
            preferences = prefs,
            client = OpenMeteoClient(httpFetcher = { sampleForecastJson() }),
            locationSource = FakeLocationSource(),
            onReschedulePeriodic = { interval, replace -> rescheduled.add(interval to replace) },
            onEnqueueImmediate = {},
            onRefreshWidgets = { widgetRefreshes++ }
        )

        repo.updateConfig { it.copy(temperatureUnit = TemperatureUnit.CELSIUS) }
        assertTrue(rescheduled.isEmpty())
        assertEquals(1, widgetRefreshes)

        repo.updateConfig { it.copy(refreshInterval = RefreshInterval.HOURS_6) }
        assertEquals(listOf(RefreshInterval.HOURS_6 to true), rescheduled)
        assertEquals(2, widgetRefreshes)
    }

    @Test
    fun syncWeather_ensurePeriodicScheduleUsesPersistedNonDefaultInterval() = runTest {
        val prefs = createPrefs("persisted_interval")
        val sf = PinnedLocation("San Francisco", "California", "US", 37.7749, -122.4194)
        prefs.updateConfig {
            it.copy(
                locationMode = LocationMode.PINNED_CITY,
                pinnedLocation = sf,
                refreshInterval = RefreshInterval.HOURS_6
            )
        }

        val scheduled = mutableListOf<Pair<RefreshInterval, Boolean>>()
        val repo = WeatherRepository(
            preferences = prefs,
            client = OpenMeteoClient(httpFetcher = { sampleForecastJson() }),
            locationSource = FakeLocationSource(),
            onReschedulePeriodic = { interval, replace -> scheduled.add(interval to replace) },
            onEnqueueImmediate = {},
            onRefreshWidgets = {}
        )

        val outcome = repo.syncWeather(ensurePeriodicSchedule = true)
        assertTrue(outcome is SyncOutcome.Success)
        assertEquals(listOf(RefreshInterval.HOURS_6 to false), scheduled)
    }
}
