package com.dew.widgets.worker

import android.content.Context
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.dew.widgets.DewAppContainer
import com.dew.widgets.data.RefreshInterval
import com.dew.widgets.data.SyncOutcome
import java.util.concurrent.TimeUnit

class WeatherSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (inputData.getBoolean(KEY_UI_REFRESH_ONLY, false)) {
            DewAppContainer.refreshAllWidgets(applicationContext)
            return Result.success()
        }

        val outcome = DewAppContainer.createWeatherRepository(applicationContext)
            .syncWeather(ensurePeriodicSchedule = true)
        return mapOutcomeToWorkerResult(outcome, runAttemptCount)
    }

    companion object {
        internal const val PERIODIC_WORK_NAME = "dew_weather_periodic_sync"
        internal const val IMMEDIATE_WORK_NAME = "dew_weather_immediate_sync"
        internal const val STALENESS_TICK_WORK_NAME = "dew_weather_staleness_tick"
        internal const val UI_REFRESH_WORK_NAME = "dew_weather_ui_refresh"
        internal const val KEY_UI_REFRESH_ONLY = "ui_refresh_only"
        internal const val MAX_RETRIES = 3

        internal fun shouldUseExpeditedWork(sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
            return sdkInt >= Build.VERSION_CODES.S
        }

        internal fun mapOutcomeToWorkerResult(
            outcome: SyncOutcome,
            runAttemptCount: Int
        ): Result = when (outcome) {
            is SyncOutcome.Success -> Result.success()
            is SyncOutcome.Failure -> {
                if (outcome.retryable && runAttemptCount < MAX_RETRIES) {
                    Result.retry()
                } else {
                    Result.success()
                }
            }
        }

        private fun networkConstraints(): Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        fun schedulePeriodicSync(
            context: Context,
            interval: RefreshInterval,
            replaceExisting: Boolean = false
        ) {
            val workManager = WorkManager.getInstance(context)
            val policy = if (replaceExisting) {
                ExistingPeriodicWorkPolicy.UPDATE
            } else {
                ExistingPeriodicWorkPolicy.KEEP
            }

            val syncRequest = PeriodicWorkRequestBuilder<WeatherSyncWorker>(
                repeatInterval = interval.minutes,
                repeatIntervalTimeUnit = TimeUnit.MINUTES
            )
                .setConstraints(networkConstraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5L, TimeUnit.MINUTES)
                .build()

            workManager.enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, policy, syncRequest)
            ensureStalenessTick(context)
        }

        fun ensureStalenessTick(context: Context) {
            val stalenessRequest = PeriodicWorkRequestBuilder<WeatherSyncWorker>(
                repeatInterval = 60L,
                repeatIntervalTimeUnit = TimeUnit.MINUTES
            )
                .setInputData(workDataOf(KEY_UI_REFRESH_ONLY to true))
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                STALENESS_TICK_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                stalenessRequest
            )
        }

        fun enqueueImmediateSync(context: Context) {
            val builder = OneTimeWorkRequestBuilder<WeatherSyncWorker>()
                .setConstraints(networkConstraints())
            if (shouldUseExpeditedWork()) {
                builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                builder.build()
            )
        }

        fun enqueueUiRefresh(context: Context) {
            val request = OneTimeWorkRequestBuilder<WeatherSyncWorker>()
                .setInputData(workDataOf(KEY_UI_REFRESH_ONLY to true))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UI_REFRESH_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancelAllSyncs(context: Context) {
            val workManager = WorkManager.getInstance(context)
            workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
            workManager.cancelUniqueWork(IMMEDIATE_WORK_NAME)
            workManager.cancelUniqueWork(STALENESS_TICK_WORK_NAME)
            workManager.cancelUniqueWork(UI_REFRESH_WORK_NAME)
        }
    }
}
