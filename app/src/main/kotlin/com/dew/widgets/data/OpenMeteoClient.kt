package com.dew.widgets.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class OpenMeteoClient(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    },
    private val httpFetcher: suspend (String) -> String = ::defaultHttpGet,
    private val clockMillis: () -> Long = System::currentTimeMillis
) {
    suspend fun fetchForecast(
        latitude: Double,
        longitude: Double,
        locationLabel: String
    ): WeatherSnapshot {
        val url = buildForecastUrl(latitude, longitude)
        val body = httpFetcher(url)
        return parseForecastJson(
            rawJson = body,
            latitude = latitude,
            longitude = longitude,
            locationLabel = locationLabel,
            fetchedAtMillis = clockMillis()
        )
    }

    suspend fun searchCities(query: String): List<PinnedLocation> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()

        val encoded = URLEncoder.encode(trimmed, Charsets.UTF_8.name())
        val url = "$GEOCODING_BASE_URL?name=$encoded&count=8&language=en&format=json"
        val body = httpFetcher(url)
        val response = json.decodeFromString<OpenMeteoGeocodingResponse>(body)
        return response.results.map { result ->
            PinnedLocation(
                name = result.name,
                admin1 = result.admin1,
                countryCode = result.countryCode,
                latitude = result.latitude,
                longitude = result.longitude
            )
        }
    }

    internal fun buildForecastUrl(latitude: Double, longitude: Double): String {
        val lat = String.format(Locale.US, "%.4f", latitude)
        val lon = String.format(Locale.US, "%.4f", longitude)
        return "$FORECAST_BASE_URL" +
            "?latitude=$lat" +
            "&longitude=$lon" +
            "&models=best_match" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            "&temperature_unit=celsius" +
            "&forecast_days=7" +
            "&timezone=auto"
    }

    internal fun parseForecastJson(
        rawJson: String,
        latitude: Double,
        longitude: Double,
        locationLabel: String,
        fetchedAtMillis: Long = clockMillis()
    ): WeatherSnapshot {
        val dto = json.decodeFromString<OpenMeteoForecastResponse>(rawJson)
        val dailyDto = dto.daily ?: throw IOException("Open-Meteo response missing daily forecast")
        val dayCount = dailyDto.time.size.coerceAtMost(7)
        if (dayCount == 0) throw IOException("Open-Meteo response returned 0 daily entries")

        val dailyList = (0 until dayCount).map { i ->
            DailyForecast(
                dateIso = dailyDto.time[i],
                weatherCode = dailyDto.weatherCode.getOrNull(i) ?: 0,
                highCelsius = dailyDto.temperature2mMax.getOrNull(i) ?: 0.0,
                lowCelsius = dailyDto.temperature2mMin.getOrNull(i) ?: 0.0,
                precipitationProbability = (dailyDto.precipitationProbabilityMax.getOrNull(i) ?: 0)
                    .coerceIn(0, 100)
            )
        }

        return WeatherSnapshot(
            locationLabel = locationLabel,
            latitude = latitude,
            longitude = longitude,
            fetchedAtMillis = fetchedAtMillis,
            daily = dailyList
        )
    }

    companion object {
        private const val FORECAST_BASE_URL = "https://api.open-meteo.com/v1/forecast"
        private const val GEOCODING_BASE_URL = "https://geocoding-api.open-meteo.com/v1/search"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 10_000

        /**
         * Cancellation-cooperative HTTP GET that disconnects the socket immediately when the
         * calling coroutine is cancelled instead of blocking Dispatchers.IO until read timeout.
         */
        private suspend fun defaultHttpGet(urlString: String): String = withContext(Dispatchers.IO) {
            val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "DewWidgets/1.0 (Android)")
            }
            suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation {
                    // Dispatch off the cancelling thread (often Main) to avoid NetworkOnMainThreadException.
                    Dispatchers.IO.dispatch(EmptyCoroutineContext) {
                        runCatching { connection.disconnect() }
                    }
                }
                try {
                    val code = connection.responseCode
                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                    val payload = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (code !in 200..299) {
                        throw IOException("HTTP $code from Open-Meteo: ${payload.take(160)}")
                    }
                    if (cont.isActive) cont.resume(payload)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    if (cont.isActive) cont.resumeWithException(e)
                } finally {
                    connection.disconnect()
                }
            }
        }
    }
}
