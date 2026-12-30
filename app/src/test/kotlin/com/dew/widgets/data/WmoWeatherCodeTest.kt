package com.dew.widgets.data

import com.dew.widgets.R
import org.junit.Assert.assertEquals
import org.junit.Test

class WmoWeatherCodeTest {

    @Test
    fun clearMainlyClearAndPartlyCloudy_mapToDistinctNoto3dIcons() {
        val clear = WmoWeatherCode.resolve(0)
        assertEquals("Clear sky", clear.label)
        assertEquals(R.drawable.ic_wx_sunny, clear.iconRes)

        val mainlyClear = WmoWeatherCode.resolve(1)
        assertEquals("Mainly clear", mainlyClear.label)
        assertEquals(R.drawable.ic_wx_mainly_clear, mainlyClear.iconRes)

        val partly = WmoWeatherCode.resolve(2)
        assertEquals("Partly cloudy", partly.label)
        assertEquals(R.drawable.ic_wx_partly_cloudy_day, partly.iconRes)
    }

    @Test
    fun overcastFogAndUnknown_mapToCloudAndFogIcons() {
        assertEquals(R.drawable.ic_wx_cloud, WmoWeatherCode.resolve(3).iconRes)
        assertEquals(R.drawable.ic_wx_fog, WmoWeatherCode.resolve(45).iconRes)
        assertEquals(R.drawable.ic_wx_fog, WmoWeatherCode.resolve(48).iconRes)
        assertEquals(R.drawable.ic_wx_cloud, WmoWeatherCode.resolve(999).iconRes)
    }

    @Test
    fun precipitationAndStorms_mapToLightRainRainSnowAndThunderstormIcons() {
        assertEquals(R.drawable.ic_wx_rainy_light, WmoWeatherCode.resolve(51).iconRes)
        assertEquals(R.drawable.ic_wx_rainy_light, WmoWeatherCode.resolve(61).iconRes)
        assertEquals(R.drawable.ic_wx_rainy_light, WmoWeatherCode.resolve(80).iconRes)
        assertEquals(R.drawable.ic_wx_rainy, WmoWeatherCode.resolve(63).iconRes)
        assertEquals(R.drawable.ic_wx_rainy, WmoWeatherCode.resolve(82).iconRes)
        assertEquals(R.drawable.ic_wx_snow, WmoWeatherCode.resolve(73).iconRes)
        assertEquals(R.drawable.ic_wx_snow, WmoWeatherCode.resolve(86).iconRes)
        assertEquals(R.drawable.ic_wx_thunderstorm, WmoWeatherCode.resolve(95).iconRes)
        assertEquals(R.drawable.ic_wx_thunderstorm, WmoWeatherCode.resolve(99).iconRes)
    }
}
