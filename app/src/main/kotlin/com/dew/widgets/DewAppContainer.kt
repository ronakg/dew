package com.dew.widgets

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.dew.widgets.data.CachedWeatherState
import com.dew.widgets.data.LocationProvider
import com.dew.widgets.data.OpenMeteoClient
import com.dew.widgets.data.WeatherRepository
import com.dew.widgets.data.WidgetPreferencesRepository
import com.dew.widgets.widgets.SevenDayWeatherWidget
import com.dew.widgets.worker.WeatherSyncWorker
import kotlinx.coroutines.flow.Flow

/**
 * Top-level composition root wiring `data/`, `worker/`, and `widgets/` so no feature package
 * depends directly on another feature package's transport, storage, or scheduling internals.
 */
object DewAppContainer {
    suspend fun refreshAllWidgets(context: Context) {
        SevenDayWeatherWidget().updateAll(context.applicationContext)
    }

    fun observeWeatherState(context: Context): Flow<CachedWeatherState> {
        return WidgetPreferencesRepository(context.applicationContext).stateFlow
    }

    suspend fun getWeatherState(context: Context): CachedWeatherState {
        return WidgetPreferencesRepository(context.applicationContext).getState()
    }

    fun requestImmediateSync(context: Context) {
        WeatherSyncWorker.enqueueImmediateSync(context.applicationContext)
    }

    fun onWidgetEnabledOrUpdated(context: Context) {
        val appContext = context.applicationContext
        WeatherSyncWorker.ensureStalenessTick(appContext)
        WeatherSyncWorker.enqueueImmediateSync(appContext)
    }

    fun onWidgetDateOrTimezoneChanged(context: Context) {
        WeatherSyncWorker.enqueueUiRefresh(context.applicationContext)
    }

    fun onWidgetDisabled(context: Context) {
        WeatherSyncWorker.cancelAllSyncs(context.applicationContext)
    }

    fun createWeatherRepository(context: Context): WeatherRepository {
        val appContext = context.applicationContext
        return WeatherRepository(
            preferences = WidgetPreferencesRepository(appContext),
            client = OpenMeteoClient(),
            locationSource = LocationProvider(appContext),
            onReschedulePeriodic = { interval, replace ->
                WeatherSyncWorker.schedulePeriodicSync(appContext, interval, replace)
            },
            onEnqueueImmediate = {
                WeatherSyncWorker.enqueueImmediateSync(appContext)
            },
            onRefreshWidgets = {
                refreshAllWidgets(appContext)
            }
        )
    }
}
