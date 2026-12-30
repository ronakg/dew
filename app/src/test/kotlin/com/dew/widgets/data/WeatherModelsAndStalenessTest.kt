package com.dew.widgets.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class WeatherModelsAndStalenessTest {

    @Test
    fun formatLocationLabel_abbreviatesUsStatesAndDeduplicatesCityRegion() {
        assertEquals("San Francisco, CA", formatLocationLabel("San Francisco", "California", "US"))
        assertEquals("Tokyo, JP", formatLocationLabel("Tokyo", "Tokyo", "JP"))
        assertEquals("Singapore", formatLocationLabel("Singapore", null, "Singapore"))
    }

    @Test
    fun isStale_enforcesMinimumFloorAndDoubleIntervalThreshold() {
        val fetchedAt = 1_000_000L
        val snapshot = WeatherSnapshot(
            locationLabel = "San Francisco, CA",
            latitude = 37.77,
            longitude = -122.42,
            fetchedAtMillis = fetchedAt,
            daily = emptyList()
        )

        // 30-min interval has 90-min floor (5_400_000 ms)
        assertFalse(snapshot.isStale(fetchedAt + 89 * 60_000L, RefreshInterval.MINUTES_30))
        assertTrue(snapshot.isStale(fetchedAt + 91 * 60_000L, RefreshInterval.MINUTES_30))

        // 3-hour interval has 6-hour (360-min) threshold
        assertFalse(snapshot.isStale(fetchedAt + 359 * 60_000L, RefreshInterval.HOURS_3))
        assertTrue(snapshot.isStale(fetchedAt + 361 * 60_000L, RefreshInterval.HOURS_3))
    }

    @Test
    fun staleAgeLabel_formatsMinutesHoursDaysAndReturnsNullWhenFreshOrSkewed() {
        val fetchedAt = 1_000_000L
        val snapshot = WeatherSnapshot(
            locationLabel = "San Francisco, CA",
            latitude = 37.77,
            longitude = -122.42,
            fetchedAtMillis = fetchedAt,
            daily = emptyList()
        )

        assertEquals(null, snapshot.staleAgeLabel(fetchedAt - 60_000L, RefreshInterval.MINUTES_30))
        assertEquals(null, snapshot.staleAgeLabel(fetchedAt + 89 * 60_000L, RefreshInterval.MINUTES_30))
        assertEquals("91m", snapshot.staleAgeLabel(fetchedAt + 91 * 60_000L, RefreshInterval.MINUTES_30))
        assertEquals("2h", snapshot.staleAgeLabel(fetchedAt + 121 * 60_000L, RefreshInterval.HOURS_1))
        assertEquals("23h", snapshot.staleAgeLabel(fetchedAt + 23 * 60 * 60_000L, RefreshInterval.HOURS_1))
        assertEquals("1d", snapshot.staleAgeLabel(fetchedAt + 24 * 60 * 60_000L, RefreshInterval.HOURS_1))
    }

    @Test
    fun activeDaysAndDayPillLabel_rollOverAcrossMidnight() {
        val fetchDay = LocalDate.of(2026, 4, 14) // Tuesday
        val nextDay = LocalDate.of(2026, 4, 15)  // Wednesday
        val snapshot = WeatherSnapshot.previewSample(today = fetchDay)

        // On fetch day, index 0 is Today (Tue), or compact 3-letter "Tue" on narrow widgets
        val sameDaySlice = snapshot.activeDays(fetchDay)
        assertEquals(7, sameDaySlice.size)
        assertEquals("Today", sameDaySlice[0].dayPillLabel(fetchDay, locale = Locale.US))
        assertEquals("Tue", sameDaySlice[0].dayPillLabel(fetchDay, compactToday = true, locale = Locale.US))
        assertEquals("Apr 14", sameDaySlice[0].shortMonthDayLabel(locale = Locale.US))
        // Non-US locales resolve localized day and month names instead of hardcoded Locale.US
        assertFalse(
            sameDaySlice[0].dayPillLabel(fetchDay, compactToday = true, locale = Locale.GERMANY)
                .equals("Tue", ignoreCase = true)
        )
        assertTrue(sameDaySlice[0].shortMonthDayLabel(locale = Locale.FRANCE).contains("14"))
        assertTrue(sameDaySlice[0].isToday(fetchDay))

        // After midnight, yesterday (2026-04-14) is dropped and 2026-04-15 becomes Today
        val rolledSlice = snapshot.activeDays(nextDay)
        assertEquals(6, rolledSlice.size)
        assertEquals("2026-04-15", rolledSlice[0].dateIso)
        assertEquals("Today", rolledSlice[0].dayPillLabel(nextDay, locale = Locale.US))
        assertFalse(snapshot.daily[0].isToday(nextDay))
        assertEquals("Tue", snapshot.daily[0].dayPillLabel(nextDay, locale = Locale.US))
    }

    @Test
    fun accessibilitySummary_includesConditionsTemperaturesAndRespectsVisibleDayCount() {
        val today = LocalDate.of(2026, 4, 14)
        val snapshot = WeatherSnapshot.previewSample(today = today)
        val summary7 = snapshot.accessibilitySummary(TemperatureUnit.FAHRENHEIT, today, dayCount = 7, locale = Locale.US)
        val summary5 = snapshot.accessibilitySummary(TemperatureUnit.FAHRENHEIT, today, dayCount = 5, locale = Locale.US)

        assertTrue(summary7.startsWith("7-day weather forecast for San Francisco, CA"))
        assertTrue(summary7.contains("Today: Clear sky, high 64°F, low 46°F, 10% rain"))
        assertTrue(summary7.contains("80% rain"))
        assertTrue(summary5.startsWith("5-day weather forecast for San Francisco, CA"))
        assertFalse(summary5.contains("75°F"))
    }

    @Test
    fun refreshInterval_exposesConsistentFullAndShortLabels() {
        assertEquals(listOf("30m", "1h", "3h", "6h"), RefreshInterval.entries.map { it.shortLabel })
        assertEquals(listOf("30 min", "1 hour", "3 hours", "6 hours"), RefreshInterval.entries.map { it.label })
    }
}
