package com.dew.widgets.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.LocalDate
import java.util.Locale

class OpenMeteoClientTest {

    @Test
    fun buildForecastUrl_containsOnlyRenderedDailyFieldsAndBestMatch() {
        val client = OpenMeteoClient()
        val url = client.buildForecastUrl(37.7749, -122.4194)

        assertTrue(url.startsWith("https://api.open-meteo.com/v1/forecast"))
        assertTrue(url.contains("models=best_match"))
        assertTrue(url.contains("forecast_days=7"))
        assertTrue(url.contains("temperature_unit=celsius"))
        assertTrue(url.contains("daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"))
        assertFalse(url.contains("current="))
        assertFalse(url.contains("hourly="))
    }

    @Test
    fun parseForecastJson_handlesNullablePrecipitationAndClampsBounds() {
        val client = OpenMeteoClient()
        val raw = """
            {
              "daily": {
                "time": [
                  "2026-04-14", "2026-04-15", "2026-04-16",
                  "2026-04-17", "2026-04-18", "2026-04-19", "2026-04-20"
                ],
                "weather_code": [0, 3, 61, 63, 51, 0, 0],
                "temperature_2m_max": [14.4, 16.1, 12.8, 11.1, 13.9, 17.2, 18.9],
                "temperature_2m_min": [7.8, 8.9, 6.7, 5.6, 7.2, 9.4, 10.6],
                "precipitation_probability_max": [null, 20, 65, 130, -5, 10, 5]
              }
            }
        """.trimIndent()

        val snapshot = client.parseForecastJson(
            rawJson = raw,
            latitude = 37.7749,
            longitude = -122.4194,
            locationLabel = "San Francisco, CA",
            fetchedAtMillis = 1_700_000_000_000L
        )

        assertEquals("San Francisco, CA", snapshot.locationLabel)
        assertEquals(7, snapshot.daily.size)
        assertEquals(0, snapshot.daily[0].precipitationProbability)
        assertEquals(100, snapshot.daily[3].precipitationProbability)
        assertEquals(0, snapshot.daily[4].precipitationProbability)
        assertEquals("Today", snapshot.daily[0].dayPillLabel(LocalDate.of(2026, 4, 14), locale = Locale.US))
        assertEquals("Wed", snapshot.daily[1].dayPillLabel(LocalDate.of(2026, 4, 14), locale = Locale.US))
        assertEquals(58, TemperatureUnit.FAHRENHEIT.format(snapshot.daily[0].highCelsius))
        assertEquals(14, TemperatureUnit.CELSIUS.format(snapshot.daily[0].highCelsius))
    }

    @Test(expected = IOException::class)
    fun parseForecastJson_throwsOnMissingDailyPayload() {
        OpenMeteoClient().parseForecastJson("{}", 0.0, 0.0, "Nowhere")
    }

    @Test(expected = IOException::class)
    fun parseForecastJson_throwsOnEmptyDailyEntries() {
        OpenMeteoClient().parseForecastJson("""{"daily":{"time":[]}}""", 0.0, 0.0, "Nowhere")
    }

    @Test(expected = SerializationException::class)
    fun parseForecastJson_throwsOnMalformedJson() {
        OpenMeteoClient().parseForecastJson("{not valid json", 0.0, 0.0, "Nowhere")
    }

    @Test
    fun searchCities_shortQuerySkipsNetworkCall() = runTest {
        var fetcherCalls = 0
        val client = OpenMeteoClient(httpFetcher = {
            fetcherCalls++
            "{}"
        })

        assertTrue(client.searchCities("a").isEmpty())
        assertTrue(client.searchCities("   ").isEmpty())
        assertEquals(0, fetcherCalls)
    }

    @Test(expected = IOException::class)
    fun fetchForecast_propagatesHttpFailure() = runTest {
        val client = OpenMeteoClient(httpFetcher = { throw IOException("HTTP 503") })
        client.fetchForecast(37.7749, -122.4194, "San Francisco, CA")
    }

    @Test(expected = CancellationException::class)
    fun fetchForecast_propagatesCancellationException() = runTest {
        val client = OpenMeteoClient(httpFetcher = { throw CancellationException("cancelled") })
        client.fetchForecast(37.7749, -122.4194, "San Francisco, CA")
    }
}
