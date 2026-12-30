package com.dew.widgets.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

sealed interface SyncOutcome {
    data class Success(val snapshot: WeatherSnapshot) : SyncOutcome
    data class Failure(val reason: String, val retryable: Boolean) : SyncOutcome
}

/**
 * Single domain & sync coordinator owned by the data layer. Presentation (`ui/`), WorkManager
 * (`worker/`), and Glance actions delegate config updates, city search, syncing, and widget
 * refreshes here so no presentation class depends on transport, storage, WorkManager, or Glance.
 */
class WeatherRepository internal constructor(
    private val preferences: WidgetPreferencesRepository,
    private val client: OpenMeteoClient,
    private val locationSource: LocationSource,
    private val onReschedulePeriodic: (RefreshInterval, Boolean) -> Unit,
    private val onEnqueueImmediate: () -> Unit,
    private val onRefreshWidgets: suspend () -> Unit
) {
    val stateFlow: Flow<CachedWeatherState> = preferences.stateFlow

    suspend fun getState(): CachedWeatherState = preferences.getState()

    fun hasCoarseLocationPermission(): Boolean = locationSource.hasCoarseLocationPermission()

    fun hasBackgroundLocationPermission(): Boolean = locationSource.hasBackgroundLocationPermission()

    suspend fun searchCities(query: String): List<PinnedLocation> = client.searchCities(query)

    /**
     * Atomically updates [WidgetConfig], reschedules periodic sync if the cadence changed, and
     * pushes updated UI state to all placed widgets.
     */
    suspend fun updateConfig(transform: (WidgetConfig) -> WidgetConfig): WidgetConfig {
        var previousInterval: RefreshInterval? = null
        val updated = preferences.updateConfig { current ->
            previousInterval = current.refreshInterval
            transform(current)
        }
        if (previousInterval != null && previousInterval != updated.refreshInterval) {
            onReschedulePeriodic(updated.refreshInterval, true)
        }
        onRefreshWidgets()
        return updated
    }

    /**
     * Performs a weather sync for the active location mode, guards against stale mid-flight
     * overwrites when config changes concurrently, persists the result, and updates all widgets.
     */
    suspend fun syncWeather(ensurePeriodicSchedule: Boolean = false): SyncOutcome {
        val state = preferences.getState()
        val config = state.config

        if (ensurePeriodicSchedule) {
            onReschedulePeriodic(config.refreshInterval, false)
        }

        val resolved = resolveTargetLocation(config, state.snapshot)
        if (resolved == null) {
            val outcome = when {
                config.locationMode == LocationMode.PINNED_CITY -> SyncOutcome.Failure(
                    reason = "Pick a city in Dew Widgets setup",
                    retryable = false
                )

                !locationSource.hasCoarseLocationPermission() -> SyncOutcome.Failure(
                    reason = "Allow location or pin a city in Dew Widgets",
                    retryable = false
                )

                else -> SyncOutcome.Failure(
                    reason = "Location unavailable — tap to retry or pin a city",
                    retryable = true
                )
            }
            preferences.recordSyncError(outcome.reason)
            onRefreshWidgets()
            return outcome
        }

        return try {
            val snapshot = client.fetchForecast(
                latitude = resolved.latitude,
                longitude = resolved.longitude,
                locationLabel = resolved.label
            )
            preferences.saveSnapshotIfTargetMatches(
                snapshot = snapshot,
                expectedMode = config.locationMode,
                expectedPinned = config.pinnedLocation
            )
            onRefreshWidgets()
            SyncOutcome.Success(snapshot)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = e.message?.takeIf { it.isNotBlank() } ?: "Weather update failed"
            preferences.recordSyncError(message)
            onRefreshWidgets()
            SyncOutcome.Failure(reason = message, retryable = true)
        }
    }

    /**
     * Ensures periodic sync is updated to the active cadence, runs an immediate sync, and queues
     * a network-constrained WorkManager fallback if the immediate attempt fails transiently.
     */
    suspend fun saveAndSyncNow(): SyncOutcome {
        val config = preferences.getConfig()
        onReschedulePeriodic(config.refreshInterval, true)
        val outcome = syncWeather(ensurePeriodicSchedule = false)
        if (outcome is SyncOutcome.Failure && outcome.retryable) {
            onEnqueueImmediate()
        }
        return outcome
    }

    private suspend fun resolveTargetLocation(
        config: WidgetConfig,
        cachedSnapshot: WeatherSnapshot?
    ): ResolvedLocation? {
        return when (config.locationMode) {
            LocationMode.PINNED_CITY -> {
                val pinned = config.pinnedLocation ?: return null
                ResolvedLocation(
                    latitude = pinned.latitude,
                    longitude = pinned.longitude,
                    label = pinned.shortLabel()
                )
            }

            LocationMode.CURRENT_LOCATION -> {
                // Never mask revoked location permission with stale or cross-mode pinned data.
                if (!locationSource.hasCoarseLocationPermission()) return null

                val coords = locationSource.getBestAvailableLocation()
                if (coords != null) {
                    val label = locationSource.reverseGeocodeLabel(coords.latitude, coords.longitude)
                    ResolvedLocation(coords.latitude, coords.longitude, label)
                } else if (cachedSnapshot != null) {
                    ResolvedLocation(
                        latitude = cachedSnapshot.latitude,
                        longitude = cachedSnapshot.longitude,
                        label = cachedSnapshot.locationLabel
                    )
                } else {
                    null
                }
            }
        }
    }

    private data class ResolvedLocation(
        val latitude: Double,
        val longitude: Double,
        val label: String
    )
}
