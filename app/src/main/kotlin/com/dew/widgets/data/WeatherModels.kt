package com.dew.widgets.data

import android.text.format.DateFormat
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

@Serializable
enum class TemperatureUnit(val symbol: String) {
    FAHRENHEIT("°F"),
    CELSIUS("°C");

    fun format(celsius: Double): Int = convert(celsius).roundToInt()

    fun convert(celsius: Double): Double = when (this) {
        CELSIUS -> celsius
        FAHRENHEIT -> celsius * 9.0 / 5.0 + 32.0
    }
}

@Serializable
enum class LocationMode {
    CURRENT_LOCATION,
    PINNED_CITY
}

@Serializable
enum class RefreshInterval(val minutes: Long, val label: String, val shortLabel: String) {
    MINUTES_30(30L, "30 min", "30m"),
    HOURS_1(60L, "1 hour", "1h"),
    HOURS_3(180L, "3 hours", "3h"),
    HOURS_6(360L, "6 hours", "6h")
}

@Serializable
data class PinnedLocation(
    val name: String,
    val admin1: String? = null,
    val countryCode: String? = null,
    val latitude: Double,
    val longitude: Double
) {
    fun shortLabel(): String = formatLocationLabel(name, admin1, countryCode) ?: name

    fun subtitle(): String = listOfNotNull(
        admin1?.takeIf { it.isNotBlank() },
        countryCode?.takeIf { it.isNotBlank() }
    ).joinToString(", ")
}

@Serializable
data class WidgetConfig(
    val locationMode: LocationMode = LocationMode.CURRENT_LOCATION,
    val pinnedLocation: PinnedLocation? = null,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.FAHRENHEIT,
    val refreshInterval: RefreshInterval = RefreshInterval.HOURS_1,
    val weatherAppPackage: String? = null
)

@Serializable
data class DailyForecast(
    val dateIso: String,
    val weatherCode: Int,
    val highCelsius: Double,
    val lowCelsius: Double,
    val precipitationProbability: Int
) {
    fun parsedDate(): LocalDate? = runCatching { LocalDate.parse(dateIso) }.getOrNull()

    fun dayPillLabel(
        today: LocalDate = LocalDate.now(),
        compactToday: Boolean = false,
        locale: Locale = Locale.getDefault()
    ): String {
        val date = parsedDate() ?: return dateIso
        return if (date == today && !compactToday) {
            "Today"
        } else {
            date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
        }
    }

    fun shortMonthDayLabel(locale: Locale = Locale.getDefault()): String {
        val date = parsedDate() ?: return ""
        return date.format(cachedMonthDayFormatter(locale))
    }

    fun isToday(today: LocalDate = LocalDate.now()): Boolean = parsedDate() == today
}

@Serializable
data class WeatherSnapshot(
    val locationLabel: String,
    val latitude: Double,
    val longitude: Double,
    val fetchedAtMillis: Long,
    val daily: List<DailyForecast>
) {
    fun isStale(nowMillis: Long, refreshInterval: RefreshInterval): Boolean {
        val thresholdMillis = (refreshInterval.minutes * 2L).coerceAtLeast(90L) * 60_000L
        return (nowMillis - fetchedAtMillis) > thresholdMillis
    }

    /**
     * Returns a compact age token (`"90m"`, `"2h"`, `"1d"`) when [isStale] holds, or `null` when
     * fresh (or on clock skew). Callers format display suffixes or TalkBack copy directly from
     * this single token.
     */
    fun staleAgeLabel(nowMillis: Long, refreshInterval: RefreshInterval): String? {
        if (!isStale(nowMillis, refreshInterval)) return null
        val ageMinutes = (nowMillis - fetchedAtMillis) / 60_000L
        if (ageMinutes < 1L) return null
        return when {
            ageMinutes >= 24L * 60L -> "${ageMinutes / (24L * 60L)}d"
            ageMinutes >= 120L -> "${ageMinutes / 60L}h"
            else -> "${ageMinutes}m"
        }
    }

    /**
     * Returns up to 7 upcoming/current days starting at [today] so cached forecasts crossing local
     * midnight never mislabel yesterday as "Today". Falls back to the cached slice if all entries
     * are older than [today].
     */
    fun activeDays(today: LocalDate = LocalDate.now()): List<DailyForecast> {
        val upcoming = daily.filter { day ->
            val parsed = day.parsedDate()
            parsed == null || !parsed.isBefore(today)
        }
        return (if (upcoming.isNotEmpty()) upcoming else daily).take(7)
    }

    fun accessibilitySummary(
        unit: TemperatureUnit,
        today: LocalDate = LocalDate.now(),
        dayCount: Int = 7,
        locale: Locale = Locale.getDefault()
    ): String {
        val days = activeDays(today).take(dayCount.coerceAtLeast(1))
        if (days.isEmpty()) return "No forecast available for $locationLabel"
        val daySummaries = days.joinToString(separator = ". ") { day ->
            val condition = WmoWeatherCode.resolve(day.weatherCode).label
            val high = unit.format(day.highCelsius)
            val low = unit.format(day.lowCelsius)
            "${day.dayPillLabel(today, locale = locale)}: $condition, high $high${unit.symbol}, low $low${unit.symbol}, ${day.precipitationProbability}% rain"
        }
        return "${days.size}-day weather forecast for $locationLabel. $daySummaries"
    }

    companion object {
        fun previewSample(today: LocalDate = LocalDate.now()): WeatherSnapshot {
            fun fToC(f: Double): Double = (f - 32.0) * 5.0 / 9.0
            val template = listOf(
                Triple(0, 64.0 to 46.0, 10),
                Triple(3, 69.0 to 50.0, 20),
                Triple(61, 58.0 to 44.0, 65),
                Triple(63, 51.0 to 39.0, 80),
                Triple(51, 60.0 to 45.0, 35),
                Triple(0, 72.0 to 52.0, 10),
                Triple(0, 75.0 to 55.0, 5)
            )
            return WeatherSnapshot(
                locationLabel = "San Francisco, CA",
                latitude = 37.7749,
                longitude = -122.4194,
                fetchedAtMillis = System.currentTimeMillis(),
                daily = template.mapIndexed { offset, (code, temps, rain) ->
                    DailyForecast(
                        dateIso = today.plusDays(offset.toLong()).toString(),
                        weatherCode = code,
                        highCelsius = fToC(temps.first),
                        lowCelsius = fToC(temps.second),
                        precipitationProbability = rain
                    )
                }
            )
        }
    }
}

// --- Open-Meteo Wire DTOs (strictly matching rendered 7-day fields) ---

@Serializable
internal data class OpenMeteoForecastResponse(
    val daily: OpenMeteoDailyDto? = null
)

@Serializable
internal data class OpenMeteoDailyDto(
    val time: List<String> = emptyList(),
    @SerialName("weather_code") val weatherCode: List<Int?> = emptyList(),
    @SerialName("temperature_2m_max") val temperature2mMax: List<Double?> = emptyList(),
    @SerialName("temperature_2m_min") val temperature2mMin: List<Double?> = emptyList(),
    @SerialName("precipitation_probability_max") val precipitationProbabilityMax: List<Int?> = emptyList()
)

@Serializable
internal data class OpenMeteoGeocodingResponse(
    val results: List<OpenMeteoGeocodingResultDto> = emptyList()
)

@Serializable
internal data class OpenMeteoGeocodingResultDto(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val admin1: String? = null,
    @SerialName("country_code") val countryCode: String? = null
)

private val cachedMonthDayFormatters = ConcurrentHashMap<Locale, DateTimeFormatter>()

private fun cachedMonthDayFormatter(locale: Locale): DateTimeFormatter {
    return cachedMonthDayFormatters.computeIfAbsent(locale) { loc ->
        val pattern = runCatching { DateFormat.getBestDateTimePattern(loc, "MMMd") }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "MMM d"
        runCatching { DateTimeFormatter.ofPattern(pattern, loc) }
            .getOrElse { DateTimeFormatter.ofPattern("MMM d", loc) }
    }
}

private val US_STATE_ABBREVIATIONS = mapOf(
    "alabama" to "AL", "alaska" to "AK", "arizona" to "AZ", "arkansas" to "AR",
    "california" to "CA", "colorado" to "CO", "connecticut" to "CT", "delaware" to "DE",
    "district of columbia" to "DC", "florida" to "FL", "georgia" to "GA", "hawaii" to "HI",
    "idaho" to "ID", "illinois" to "IL", "indiana" to "IN", "iowa" to "IA",
    "kansas" to "KS", "kentucky" to "KY", "louisiana" to "LA", "maine" to "ME",
    "maryland" to "MD", "massachusetts" to "MA", "michigan" to "MI", "minnesota" to "MN",
    "mississippi" to "MS", "missouri" to "MO", "montana" to "MT", "nebraska" to "NE",
    "nevada" to "NV", "new hampshire" to "NH", "new jersey" to "NJ", "new mexico" to "NM",
    "new york" to "NY", "north carolina" to "NC", "north dakota" to "ND", "ohio" to "OH",
    "oklahoma" to "OK", "oregon" to "OR", "pennsylvania" to "PA", "rhode island" to "RI",
    "south carolina" to "SC", "south dakota" to "SD", "tennessee" to "TN", "texas" to "TX",
    "utah" to "UT", "vermont" to "VT", "virginia" to "VA", "washington" to "WA",
    "west virginia" to "WV", "wisconsin" to "WI", "wyoming" to "WY"
)

fun formatLocationLabel(city: String?, admin1: String?, countryCode: String?): String? {
    val cleanCity = city?.trim()?.takeIf { it.isNotBlank() }
    val region = abbreviateRegion(admin1?.trim(), countryCode?.trim())
    return when {
        cleanCity != null && !region.isNullOrBlank() && !cleanCity.equals(region, ignoreCase = true) ->
            "$cleanCity, $region"
        cleanCity != null -> cleanCity
        !region.isNullOrBlank() -> region
        else -> null
    }
}

internal fun abbreviateRegion(admin1: String?, countryCode: String?): String? {
    if (!admin1.isNullOrBlank()) {
        if (countryCode.equals("US", ignoreCase = true) || admin1.lowercase(Locale.US) in US_STATE_ABBREVIATIONS) {
            US_STATE_ABBREVIATIONS[admin1.lowercase(Locale.US)]?.let { return it }
        }
        if (admin1.length <= 3) return admin1
    }
    return countryCode?.takeIf { it.isNotBlank() } ?: admin1
}
