package com.dew.widgets.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherAppLauncherTest {

    @Test
    fun isLikelyWeatherApp_matchesCategoryKnown3pAndKeywordsWithoutFalsePositives() {
        // Explicit CATEGORY_APP_WEATHER always matches
        assertTrue(WeatherAppLauncher.isLikelyWeatherApp("com.example.sky", "Sky", isCategoryWeather = true))

        // Popular non-keyword 3P weather apps
        assertTrue(WeatherAppLauncher.isLikelyWeatherApp("com.weawow", "Weawow", isCategoryWeather = false))
        assertTrue(WeatherAppLauncher.isLikelyWeatherApp("widget.dd.com.overdrop.free", "Overdrop", isCategoryWeather = false))
        assertTrue(WeatherAppLauncher.isLikelyWeatherApp("com.grailr.carrotweather", "CARROT", isCategoryWeather = false))
        assertTrue(WeatherAppLauncher.isLikelyWeatherApp("com.acmeaom.android.myradar", "MyRadar", isCategoryWeather = false))

        // Keyword matches in label or package
        assertTrue(WeatherAppLauncher.isLikelyWeatherApp("com.windyty.android", "Windy.com", isCategoryWeather = false))
        assertTrue(WeatherAppLauncher.isLikelyWeatherApp("org.example.app", "Local Meteo", isCategoryWeather = false))
        assertTrue(WeatherAppLauncher.isLikelyWeatherApp("org.breezyweather", "Breezy", isCategoryWeather = false))

        // False-positive guards
        assertFalse(WeatherAppLauncher.isLikelyWeatherApp("com.soundcloud.android", "SoundCloud", isCategoryWeather = false))
        assertFalse(WeatherAppLauncher.isLikelyWeatherApp("com.nextcloud.client", "Nextcloud", isCategoryWeather = false))
        assertFalse(WeatherAppLauncher.isLikelyWeatherApp("xyz.blueskyweb.app", "Bluesky", isCategoryWeather = false))
        assertFalse(WeatherAppLauncher.isLikelyWeatherApp("com.sec.android.app.sbrowser", "Samsung Internet", isCategoryWeather = false))
        assertFalse(WeatherAppLauncher.isLikelyWeatherApp("com.android.chrome", "Chrome", isCategoryWeather = false))
        assertFalse(WeatherAppLauncher.isLikelyWeatherApp("com.google.android.calendar", "Calendar", isCategoryWeather = false))
        assertFalse(WeatherAppLauncher.isLikelyWeatherApp("com.google.android.gm", "Gmail", isCategoryWeather = false))
    }

    @Test
    fun sortInstalledApps_ordersOemFallbacksThenWeatherThenAllAppsAlphabetically() {
        val unsorted = listOf(
            InstalledWeatherApp("com.android.chrome", "Chrome", isWeatherApp = false, isCategoryWeather = false),
            InstalledWeatherApp("com.weawow", "Weawow", isWeatherApp = true, isCategoryWeather = false),
            InstalledWeatherApp("com.sec.android.daemonapp", "Samsung Weather", isWeatherApp = true, isCategoryWeather = false),
            InstalledWeatherApp("com.google.android.calendar", "Calendar", isWeatherApp = false, isCategoryWeather = false),
            InstalledWeatherApp("org.breezyweather", "Breezy Weather", isWeatherApp = true, isCategoryWeather = true),
            InstalledWeatherApp("com.google.android.apps.weather", "Pixel Weather", isWeatherApp = true, isCategoryWeather = true)
        )

        val sorted = WeatherAppLauncher.sortInstalledApps(unsorted)
        assertEquals(
            listOf(
                "com.google.android.apps.weather",
                "com.sec.android.daemonapp",
                "org.breezyweather",
                "com.weawow",
                "com.google.android.calendar",
                "com.android.chrome"
            ),
            sorted.map { it.packageName }
        )
    }

    @Test
    fun resolveAutomaticTargetLabel_matchesLaunchWeatherAppPrecedence() {
        val pixel = InstalledWeatherApp("com.google.android.apps.weather", "Pixel Weather", isWeatherApp = true, isCategoryWeather = true)
        val samsung = InstalledWeatherApp("com.sec.android.daemonapp", "Samsung Weather", isWeatherApp = true, isCategoryWeather = false)
        val breezyCategory = InstalledWeatherApp("org.breezyweather", "Breezy Weather", isWeatherApp = true, isCategoryWeather = true)
        val weawowHeuristic = InstalledWeatherApp("com.weawow", "Weawow", isWeatherApp = true, isCategoryWeather = false)
        val chrome = InstalledWeatherApp("com.android.chrome", "Chrome", isWeatherApp = false, isCategoryWeather = false)

        // OEM fallback precedence: Pixel before Samsung
        assertEquals("Pixel Weather", WeatherAppLauncher.resolveAutomaticTargetLabel(listOf(samsung, pixel, breezyCategory)))
        assertEquals("Samsung Weather", WeatherAppLauncher.resolveAutomaticTargetLabel(listOf(breezyCategory, samsung)))

        // CATEGORY_APP_WEATHER app used when no OEM fallback exists
        assertEquals("Breezy Weather", WeatherAppLauncher.resolveAutomaticTargetLabel(listOf(weawowHeuristic, breezyCategory, chrome)))

        // Heuristic-only 3P app without CATEGORY_APP_WEATHER falls back to Web search (matching launchWeatherApp)
        assertEquals("Web search", WeatherAppLauncher.resolveAutomaticTargetLabel(listOf(weawowHeuristic, chrome)))
        assertEquals("Web search", WeatherAppLauncher.resolveAutomaticTargetLabel(emptyList()))
    }

    @Test
    fun duplicateLabels_flagsOnlyLabelsSharedByMultiplePackagesCaseInsensitively() {
        val apps = listOf(
            InstalledWeatherApp("com.google.android.apps.weather", "Weather", isWeatherApp = true, isCategoryWeather = true),
            InstalledWeatherApp("com.sec.android.daemonapp", "weather", isWeatherApp = true, isCategoryWeather = false),
            InstalledWeatherApp("com.weawow", "Weawow", isWeatherApp = true, isCategoryWeather = false)
        )

        val dupes = WeatherAppLauncher.duplicateLabels(apps)
        assertEquals(setOf("weather"), dupes)
    }
}
