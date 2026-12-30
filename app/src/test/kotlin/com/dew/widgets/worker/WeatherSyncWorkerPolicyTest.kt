package com.dew.widgets.worker

import android.os.Build
import androidx.work.ListenableWorker
import com.dew.widgets.data.SyncOutcome
import com.dew.widgets.data.WeatherSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherSyncWorkerPolicyTest {

    @Test
    fun shouldUseExpeditedWork_disabledOnApi26Through30AndEnabledOnApi31Plus() {
        assertFalse(WeatherSyncWorker.shouldUseExpeditedWork(Build.VERSION_CODES.O))
        assertFalse(WeatherSyncWorker.shouldUseExpeditedWork(Build.VERSION_CODES.Q))
        assertFalse(WeatherSyncWorker.shouldUseExpeditedWork(Build.VERSION_CODES.R))
        assertTrue(WeatherSyncWorker.shouldUseExpeditedWork(Build.VERSION_CODES.S))
        assertTrue(WeatherSyncWorker.shouldUseExpeditedWork(Build.VERSION_CODES.VANILLA_ICE_CREAM))
    }

    @Test
    fun mapOutcomeToWorkerResult_respectsRetryableFlagAndRetryBudget() {
        assertEquals(
            ListenableWorker.Result.success(),
            WeatherSyncWorker.mapOutcomeToWorkerResult(
                SyncOutcome.Success(WeatherSnapshot.previewSample()),
                runAttemptCount = 0
            )
        )
        assertEquals(
            ListenableWorker.Result.retry(),
            WeatherSyncWorker.mapOutcomeToWorkerResult(
                SyncOutcome.Failure("timeout", retryable = true),
                runAttemptCount = 0
            )
        )
        assertEquals(
            ListenableWorker.Result.success(),
            WeatherSyncWorker.mapOutcomeToWorkerResult(
                SyncOutcome.Failure("timeout", retryable = true),
                runAttemptCount = WeatherSyncWorker.MAX_RETRIES
            )
        )
        assertEquals(
            ListenableWorker.Result.success(),
            WeatherSyncWorker.mapOutcomeToWorkerResult(
                SyncOutcome.Failure("permission denied", retryable = false),
                runAttemptCount = 0
            )
        )
    }
}
