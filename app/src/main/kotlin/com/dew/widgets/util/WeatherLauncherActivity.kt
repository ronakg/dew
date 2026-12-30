package com.dew.widgets.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle

/**
 * Transparent zero-UI trampoline activity invoked via Glance actionStartActivity so tapping a
 * widget launches the user's preferred weather app reliably under Android 12+ BAL restrictions
 * without blocking the main thread on disk I/O.
 */
class WeatherLauncherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferredPackage = intent?.getStringExtra(EXTRA_PREFERRED_PACKAGE)
        WeatherAppLauncher.launchWeatherApp(this, preferredPackage)
        finish()
    }

    companion object {
        const val EXTRA_PREFERRED_PACKAGE = "com.dew.widgets.EXTRA_PREFERRED_PACKAGE"

        fun createIntent(context: Context, preferredPackage: String?): Intent {
            return Intent(context, WeatherLauncherActivity::class.java).apply {
                if (!preferredPackage.isNullOrBlank()) {
                    putExtra(EXTRA_PREFERRED_PACKAGE, preferredPackage)
                }
            }
        }
    }
}
