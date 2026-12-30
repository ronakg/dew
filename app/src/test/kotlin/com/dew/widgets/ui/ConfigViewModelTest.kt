package com.dew.widgets.ui

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import com.dew.widgets.data.Coordinates
import com.dew.widgets.data.LocationMode
import com.dew.widgets.data.LocationSource
import com.dew.widgets.data.OpenMeteoClient
import com.dew.widgets.data.WeatherRepository
import com.dew.widgets.data.WidgetPreferencesRepository
import com.dew.widgets.util.InstalledWeatherApp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class ConfigViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class StubLocationSource : LocationSource {
        override fun hasCoarseLocationPermission(): Boolean = false
        override fun hasBackgroundLocationPermission(): Boolean = false
        override suspend fun getBestAvailableLocation(): Coordinates? = null
        override suspend fun reverseGeocodeLabel(latitude: Double, longitude: Double): String = "Local"
    }

    private fun createRepo(name: String, scope: CoroutineScope): WeatherRepository {
        val ds = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(tempFolder.newFolder(), "$name.preferences_pb") }
        )
        return WeatherRepository(
            preferences = WidgetPreferencesRepository(ds),
            client = OpenMeteoClient(httpFetcher = { """{"daily":{}}""" }),
            locationSource = StubLocationSource(),
            onReschedulePeriodic = { _, _ -> },
            onEnqueueImmediate = {},
            onRefreshWidgets = {}
        )
    }

    @Test
    fun saveAndSync_clearsIsSyncingOnSynchronousMissingPinnedCityEarlyReturn() = runTest(testDispatcher) {
        val repo = createRepo("sync_early_return", backgroundScope)
        repo.updateConfig { it.copy(locationMode = LocationMode.PINNED_CITY, pinnedLocation = null) }

        val vm = ConfigViewModel(
            application = Application(),
            repository = repo,
            discoverApps = { emptyList() }
        )
        try {
            vm.saveAndSync(isWidgetConfigureFlow = true)

            assertFalse(
                "isSyncing must reset even on immediate synchronous early return",
                vm.uiState.value.isSyncing
            )
            assertEquals("Select a city before saving the widget", vm.uiState.value.statusMessage)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun refreshInstalledApps_handlesDiscoveryFailureAndCoalescesInFlightScans() = runTest(testDispatcher) {
        val repo = createRepo("apps_failure_coalesce", backgroundScope)
        val firstScanGate = CompletableDeferred<List<InstalledWeatherApp>>()
        var callCount = 0

        val vm = ConfigViewModel(
            application = Application(),
            repository = repo,
            discoverApps = {
                callCount++
                when (callCount) {
                    1 -> firstScanGate.await()
                    else -> throw RuntimeException("Binder failure")
                }
            }
        )
        try {
            // While scan 1 is suspended, installedApps stays null and a second call coalesces
            assertNull(vm.uiState.value.installedApps)
            vm.refreshInstalledApps()
            assertEquals(1, callCount)

            val loaded = listOf(
                InstalledWeatherApp("com.weawow", "Weawow", isWeatherApp = true, isCategoryWeather = false)
            )
            firstScanGate.complete(loaded)
            assertEquals(loaded, vm.uiState.value.installedApps)

            // Subsequent scan failure preserves prior non-null list
            vm.refreshInstalledApps()
            assertEquals(2, callCount)
            assertEquals(loaded, vm.uiState.value.installedApps)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun refreshInstalledApps_transitionsNullToEmptyListOnInitialFailure() = runTest(testDispatcher) {
        val repo = createRepo("apps_initial_fail", backgroundScope)
        val vm = ConfigViewModel(
            application = Application(),
            repository = repo,
            discoverApps = { throw RuntimeException("PM dead") }
        )
        try {
            assertNotNull("Picker must not stay stuck in loading state on initial failure", vm.uiState.value.installedApps)
            assertEquals(emptyList<InstalledWeatherApp>(), vm.uiState.value.installedApps)
        } finally {
            vm.viewModelScope.cancel()
        }
    }
}
