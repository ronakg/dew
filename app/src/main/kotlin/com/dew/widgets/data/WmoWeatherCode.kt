package com.dew.widgets.data

import androidx.annotation.DrawableRes
import com.dew.widgets.R

data class WeatherCondition(
    val label: String,
    @DrawableRes val iconRes: Int
)

object WmoWeatherCode {
    fun resolve(code: Int): WeatherCondition = when (code) {
        0 -> WeatherCondition("Clear sky", R.drawable.ic_wx_sunny)
        1 -> WeatherCondition("Mainly clear", R.drawable.ic_wx_mainly_clear)
        2 -> WeatherCondition("Partly cloudy", R.drawable.ic_wx_partly_cloudy_day)
        3 -> WeatherCondition("Overcast", R.drawable.ic_wx_cloud)
        45 -> WeatherCondition("Fog", R.drawable.ic_wx_fog)
        48 -> WeatherCondition("Rime fog", R.drawable.ic_wx_fog)
        51, 53, 55 -> WeatherCondition("Drizzle", R.drawable.ic_wx_rainy_light)
        56, 57 -> WeatherCondition("Freezing drizzle", R.drawable.ic_wx_rainy_light)
        61, 80 -> WeatherCondition("Light rain", R.drawable.ic_wx_rainy_light)
        63, 81 -> WeatherCondition("Rain", R.drawable.ic_wx_rainy)
        65, 82 -> WeatherCondition("Heavy rain", R.drawable.ic_wx_rainy)
        66, 67 -> WeatherCondition("Freezing rain", R.drawable.ic_wx_rainy)
        71, 85 -> WeatherCondition("Light snow", R.drawable.ic_wx_snow)
        73, 77 -> WeatherCondition("Snow", R.drawable.ic_wx_snow)
        75, 86 -> WeatherCondition("Heavy snow", R.drawable.ic_wx_snow)
        95 -> WeatherCondition("Thunderstorm", R.drawable.ic_wx_thunderstorm)
        96, 99 -> WeatherCondition("Thunderstorm & hail", R.drawable.ic_wx_thunderstorm)
        else -> WeatherCondition("Cloudy", R.drawable.ic_wx_cloud)
    }
}
