package com.dew.widgets.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dew.widgets.DewAppContainer
import com.dew.widgets.data.LocationMode
import com.dew.widgets.data.PinnedLocation
import com.dew.widgets.data.RefreshInterval
import com.dew.widgets.data.SyncOutcome
import com.dew.widgets.data.TemperatureUnit
import com.dew.widgets.data.WeatherRepository
import com.dew.widgets.data.WeatherSnapshot
import com.dew.widgets.data.WidgetConfig
import com.dew.widgets.util.InstalledWeatherApp
import com.dew.widgets.util.WeatherAppLauncher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ConfigUiState(
    val config: WidgetConfig = WidgetConfig(),
    val snapshot: WeatherSnapshot? = null,
    val cityQuery: String = "",
    val cityResults: List<PinnedLocation> = emptyList(),
    val isSearchingCities: Boolean = false,
    val citySearchError: String? = null,
    val installedApps: List<InstalledWeatherApp>? = null,
    val hasCoarseLocation: Boolean = false,
    val hasBackgroundLocation: Boolean = false,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null
)

class ConfigViewModel internal constructor(
    application: Application,
    private val repository: WeatherRepository,
    private val discoverApps: suspend () -> List<InstalledWeatherApp>
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application = application,
        repository = DewAppContainer.createWeatherRepository(application),
        discoverApps = {
            withContext(Dispatchers.IO) {
                WeatherAppLauncher.discoverInstalledApps(application)
            }
        }
    )

    private val _uiState = MutableStateFlow(ConfigUiState())
    val uiState: StateFlow<ConfigUiState> = _uiState.asStateFlow()

    private val _configureCompletedEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val configureCompletedEvent: SharedFlow<Unit> = _configureCompletedEvent.asSharedFlow()

    private var searchJob: Job? = null
    private var loadAppsJob: Job? = null
    private var lastConfigWriteJob: Job? = null
    private var activeSyncJob: Job? = null
    private var syncGeneration: Long = 0L

    init {
        refreshPermissionFlags()
        refreshInstalledApps()
        observePreferences()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            repository.stateFlow.collect { cached ->
                _uiState.update { current ->
                    current.copy(
                        config = cached.config,
                        snapshot = cached.snapshot
                    )
                }
            }
        }
    }

    fun refreshPermissionFlags() {
        _uiState.update {
            it.copy(
                hasCoarseLocation = repository.hasCoarseLocationPermission(),
                hasBackgroundLocation = repository.hasBackgroundLocationPermission()
            )
        }
    }

    /**
     * Loads or refreshes the launchable app list off-main. Coalesces if a scan is already
     * in flight and transitions `null -> emptyList()` on failure so the picker never hangs.
     */
    fun refreshInstalledApps() {
        if (loadAppsJob?.isActive == true) return
        loadAppsJob = viewModelScope.launch {
            try {
                val apps = discoverApps()
                _uiState.update { it.copy(installedApps = apps) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { current ->
                    current.copy(installedApps = current.installedApps ?: emptyList())
                }
            }
        }
    }

    fun setLocationMode(mode: LocationMode) {
        updateConfig { it.copy(locationMode = mode) }
        if (mode == LocationMode.CURRENT_LOCATION && repository.hasCoarseLocationPermission()) {
            launchSync(
                allowConcurrentSkip = false,
                requirePinnedCity = false,
                showSuccessStatus = false,
                completeConfigureOnSuccess = false
            )
        }
    }

    fun onCityQueryChange(query: String) {
        _uiState.update { it.copy(cityQuery = query, citySearchError = null) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update { it.copy(cityResults = emptyList(), isSearchingCities = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(320L)
            _uiState.update { it.copy(isSearchingCities = true, citySearchError = null) }
            try {
                val results = repository.searchCities(query)
                _uiState.update {
                    it.copy(
                        cityResults = results,
                        isSearchingCities = false,
                        citySearchError = if (results.isEmpty()) "No matching cities found" else null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        cityResults = emptyList(),
                        isSearchingCities = false,
                        citySearchError = e.message ?: "City search failed"
                    )
                }
            }
        }
    }

    fun selectPinnedCity(location: PinnedLocation) {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                cityQuery = "",
                cityResults = emptyList(),
                isSearchingCities = false,
                citySearchError = null
            )
        }
        updateConfig {
            it.copy(
                locationMode = LocationMode.PINNED_CITY,
                pinnedLocation = location
            )
        }
        launchSync(
            allowConcurrentSkip = false,
            requirePinnedCity = false,
            showSuccessStatus = false,
            completeConfigureOnSuccess = false
        )
    }

    fun setTemperatureUnit(unit: TemperatureUnit) {
        updateConfig { it.copy(temperatureUnit = unit) }
    }

    fun setRefreshInterval(interval: RefreshInterval) {
        updateConfig { it.copy(refreshInterval = interval) }
    }

    fun setWeatherAppPackage(packageName: String?) {
        updateConfig { it.copy(weatherAppPackage = packageName) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun saveAndSync(isWidgetConfigureFlow: Boolean = false) {
        launchSync(
            allowConcurrentSkip = !isWidgetConfigureFlow,
            requirePinnedCity = true,
            showSuccessStatus = true,
            completeConfigureOnSuccess = isWidgetConfigureFlow
        )
    }

    /**
     * Single owner for `activeSyncJob` and `isSyncing`. Captures a monotonic [syncGeneration]
     * before launching so eager `Dispatchers.Main.immediate` early returns still clear `isSyncing`.
     */
    private fun launchSync(
        allowConcurrentSkip: Boolean,
        requirePinnedCity: Boolean,
        showSuccessStatus: Boolean,
        completeConfigureOnSuccess: Boolean
    ) {
        if (allowConcurrentSkip && activeSyncJob?.isActive == true) return
        activeSyncJob?.cancel()
        val generation = ++syncGeneration

        activeSyncJob = viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, statusMessage = null) }
            try {
                lastConfigWriteJob?.join()
                if (requirePinnedCity) {
                    val currentConfig = repository.getState().config
                    if (currentConfig.locationMode == LocationMode.PINNED_CITY &&
                        currentConfig.pinnedLocation == null
                    ) {
                        _uiState.update {
                            it.copy(statusMessage = "Select a city before saving the widget")
                        }
                        return@launch
                    }
                }

                val outcome = repository.saveAndSyncNow()
                val message = when (outcome) {
                    is SyncOutcome.Success -> if (showSuccessStatus) {
                        "Updated forecast for ${outcome.snapshot.locationLabel}"
                    } else {
                        null
                    }

                    is SyncOutcome.Failure -> outcome.reason
                }
                if (message != null) {
                    _uiState.update { it.copy(statusMessage = message) }
                }
                if (completeConfigureOnSuccess) {
                    _configureCompletedEvent.tryEmit(Unit)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (syncGeneration == generation) {
                    _uiState.update { it.copy(isSyncing = false) }
                }
            }
        }
    }

    private fun updateConfig(transform: (WidgetConfig) -> WidgetConfig) {
        val previous = lastConfigWriteJob
        lastConfigWriteJob = viewModelScope.launch {
            previous?.join()
            repository.updateConfig(transform)
        }
    }
}
