package com.dew.widgets.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.core.graphics.drawable.toBitmap
import java.util.Locale

data class InstalledWeatherApp(
    val packageName: String,
    val label: String,
    val isWeatherApp: Boolean,
    val isCategoryWeather: Boolean
)

object WeatherAppLauncher {
    val FALLBACK_PACKAGES = listOf(
        "com.google.android.apps.weather", // Pixel Weather
        "com.sec.android.daemonapp",       // Samsung Weather
        "net.oneplus.weather"              // OnePlus Weather
    )

    // Popular 3P weather apps whose package/display name may omit generic weather keywords
    private val NON_KEYWORD_WEATHER_PACKAGES = setOf(
        "com.weawow",
        "widget.dd.com.overdrop.free",
        "widget.dd.com.overdrop.pro",
        "com.grailr.carrotweather",
        "com.acmeaom.android.myradar",
        "com.aws.android"
    )

    private val WEATHER_KEYWORDS = listOf(
        "weather",
        "forecast",
        "meteo",
        "radar",
        "windy",
        "climat",
        "barometer"
    )

    const val WEB_FALLBACK_URL = "https://www.google.com/search?q=weather"

    /**
     * Launches the user's preferred app (if installed) or falls back through
     * Pixel -> Samsung -> OnePlus -> CATEGORY_APP_WEATHER -> Google Weather web search.
     * Pure main-thread safe helper with zero DataStore or blocking I/O.
     */
    fun launchWeatherApp(context: Context, preferredPackage: String? = null): Boolean {
        val pm = context.packageManager

        if (!preferredPackage.isNullOrBlank()) {
            if (launchSpecificPackage(context, pm, preferredPackage)) return true
        }

        for (pkg in FALLBACK_PACKAGES) {
            if (pkg == preferredPackage) continue
            if (launchSpecificPackage(context, pm, pkg)) return true
        }

        val categoryIntent = Intent.makeMainSelectorActivity(
            Intent.ACTION_MAIN,
            Intent.CATEGORY_APP_WEATHER
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (categoryIntent.resolveActivity(pm) != null && startSafely(context, categoryIntent)) {
            return true
        }

        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(WEB_FALLBACK_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafely(context, webIntent)
    }

    /**
     * Discovers all launchable apps (plus CATEGORY_APP_WEATHER & OEM weather fallbacks) so users
     * can pick any 1P or 3P app. Call strictly from a background dispatcher (`Dispatchers.IO`).
     */
    fun discoverInstalledApps(context: Context): List<InstalledWeatherApp> {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val discovered = linkedMapOf<String, InstalledWeatherApp>()

        // 1. Query CATEGORY_APP_WEATHER first so isCategoryWeather is preserved accurately
        val categoryQuery = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_WEATHER)
        for (info in queryActivities(pm, categoryQuery)) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == selfPkg || pkg in discovered) continue
            val label = runCatching { info.loadLabel(pm).toString().trim() }
                .getOrNull()
                .orEmpty()
                .ifBlank { pkg }
            discovered[pkg] = InstalledWeatherApp(
                packageName = pkg,
                label = label,
                isWeatherApp = true,
                isCategoryWeather = true
            )
        }

        // 2. Ensure launchable OEM weather fallbacks are present even if lacking CATEGORY_LAUNCHER
        for (pkg in FALLBACK_PACKAGES) {
            if (pkg in discovered) continue
            val hasLaunchIntent = runCatching { pm.getLaunchIntentForPackage(pkg) != null }
                .getOrDefault(false)
            if (hasLaunchIntent) {
                val label = resolveAppLabel(pm, pkg) ?: pkg
                discovered[pkg] = InstalledWeatherApp(
                    packageName = pkg,
                    label = label,
                    isWeatherApp = true,
                    isCategoryWeather = false
                )
            }
        }

        // 3. Query all launchable apps (covers any 3P weather app without CATEGORY_APP_WEATHER)
        val launcherQuery = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        for (info in queryActivities(pm, launcherQuery)) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == selfPkg || pkg in discovered) continue
            val label = runCatching { info.loadLabel(pm).toString().trim() }
                .getOrNull()
                .orEmpty()
                .ifBlank { pkg }
            discovered[pkg] = InstalledWeatherApp(
                packageName = pkg,
                label = label,
                isWeatherApp = isLikelyWeatherApp(pkg, label, isCategoryWeather = false),
                isCategoryWeather = false
            )
        }

        return sortInstalledApps(discovered.values.toList())
    }

    /**
     * Loads and scales an installed app icon directly to [sizePx] x [sizePx].
     * Call strictly off the main thread (`Dispatchers.IO`).
     */
    fun loadAppIconBitmap(context: Context, packageName: String, sizePx: Int): Bitmap? {
        val safeSize = sizePx.coerceIn(24, 192)
        return runCatching {
            context.packageManager
                .getApplicationIcon(packageName)
                .toBitmap(width = safeSize, height = safeSize, config = Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }

    fun isLikelyWeatherApp(
        packageName: String,
        label: String,
        isCategoryWeather: Boolean
    ): Boolean {
        if (isCategoryWeather) return true
        if (packageName in FALLBACK_PACKAGES || packageName in NON_KEYWORD_WEATHER_PACKAGES) return true
        val lowerLabel = label.lowercase(Locale.US)
        val lowerPkg = packageName.lowercase(Locale.US)
        return WEATHER_KEYWORDS.any { keyword ->
            lowerLabel.contains(keyword) || lowerPkg.contains(keyword)
        }
    }

    fun sortInstalledApps(apps: List<InstalledWeatherApp>): List<InstalledWeatherApp> {
        return apps.sortedWith(
            compareBy<InstalledWeatherApp>(
                { !it.isWeatherApp },
                { FALLBACK_PACKAGES.indexOf(it.packageName).let { idx -> if (idx >= 0) idx else Int.MAX_VALUE } },
                { it.label.lowercase(Locale.US) },
                { it.packageName }
            )
        )
    }

    /**
     * Matches [launchWeatherApp] Automatic precedence 1:1:
     * OEM [FALLBACK_PACKAGES] in order -> first [InstalledWeatherApp.isCategoryWeather] app -> `"Web search"`.
     */
    fun resolveAutomaticTargetLabel(apps: List<InstalledWeatherApp>): String {
        for (pkg in FALLBACK_PACKAGES) {
            apps.firstOrNull { it.packageName == pkg }?.let { return it.label }
        }
        apps.firstOrNull { it.isCategoryWeather }?.let { return it.label }
        return "Web search"
    }

    /**
     * Returns display labels shared by 2+ installed apps so the picker shows package IDs
     * only when needed for disambiguation.
     */
    fun duplicateLabels(apps: List<InstalledWeatherApp>): Set<String> {
        return apps
            .groupingBy { it.label.lowercase(Locale.US) }
            .eachCount()
            .filterValues { it > 1 }
            .keys
    }

    private fun launchSpecificPackage(context: Context, pm: PackageManager, pkg: String): Boolean {
        val launchIntent = pm.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (startSafely(context, launchIntent)) return true
        }
        val weatherCategoryIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_APP_WEATHER)
            .setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (weatherCategoryIntent.resolveActivity(pm) != null &&
            startSafely(context, weatherCategoryIntent)
        ) {
            return true
        }
        return false
    }

    private fun queryActivities(pm: PackageManager, intent: Intent) =
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        }.getOrDefault(emptyList())

    private fun resolveAppLabel(pm: PackageManager, packageName: String): String? {
        return runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(appInfo).toString().trim().takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun startSafely(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
