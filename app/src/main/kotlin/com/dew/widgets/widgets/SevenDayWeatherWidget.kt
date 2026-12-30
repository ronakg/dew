package com.dew.widgets.widgets

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.dew.widgets.DewAppContainer
import com.dew.widgets.MainActivity
import com.dew.widgets.R
import com.dew.widgets.data.CachedWeatherState
import com.dew.widgets.data.DailyForecast
import com.dew.widgets.data.WeatherSnapshot
import com.dew.widgets.data.WidgetConfig
import com.dew.widgets.data.WmoWeatherCode
import com.dew.widgets.util.WeatherLauncherActivity
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Concentric Material You 4x2 7-Day Weather Widget with a vertical left tonal rail,
 * official Google Noto 3D weather icons, and 3-layer anchored true-scale temperature curves.
 *
 * Every structural surface, text label, and monochrome bitmap layer is tinted live via Android
 * resource-backed `ColorProvider`s so wallpaper palette changes and dark/light switches recolor
 * immediately inside the launcher without waking the app process.
 */
class SevenDayWeatherWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val stateFlow = DewAppContainer.observeWeatherState(context)
        val initialState = DewAppContainer.getWeatherState(context)

        provideContent {
            val state by stateFlow.collectAsState(initial = initialState)
            GlanceTheme {
                SevenDayWidgetRoot(state = state)
            }
        }
    }
}

@Composable
private fun SevenDayWidgetRoot(state: CachedWeatherState) {
    val context = LocalContext.current
    val size = LocalSize.current
    val today = LocalDate.now()
    val nowMillis = System.currentTimeMillis()
    val fontScale = context.resources.configuration.fontScale
    val density = context.resources.displayMetrics.density.coerceIn(1.5f, 3.0f)
    val layout = WidgetTokens.resolveLayout(size.width.value, size.height.value, fontScale)

    val openWeatherAction = actionStartActivity(
        WeatherLauncherActivity.createIntent(context, state.config.weatherAppPackage)
    )

    val snapshot = state.snapshot
    val staleAge = snapshot?.staleAgeLabel(nowMillis, state.config.refreshInterval)
    val locationLabel = resolveRailLocationLabel(state)

    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(
                imageProvider = ImageProvider(R.drawable.bg_rounded_28dp),
                contentScale = ContentScale.FillBounds,
                colorFilter = ColorFilter.tint(ColorProvider(R.color.widget_surface_container))
            )
            .padding(
                start = layout.cardPadDp.dp,
                top = layout.cardPadDp.dp,
                end = layout.cardPadDp.dp,
                bottom = layout.paneBottomPadDp.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = GlanceModifier
                .width(layout.railWidthDp.dp)
                .fillMaxHeight()
                .padding(bottom = WidgetTokens.PANE_BOTTOM_OFFSET_DP.dp)
        ) {
            WidgetLeftRail(
                locationLabel = locationLabel,
                staleAge = staleAge,
                widgetHeightDp = size.height.value,
                layout = layout,
                density = density,
                openWeatherAction = openWeatherAction
            )
        }

        Spacer(modifier = GlanceModifier.width(layout.railGapDp.dp))

        Box(
            modifier = GlanceModifier
                .defaultWeight()
                .fillMaxHeight()
        ) {
            val activeDays = snapshot?.activeDays(today).orEmpty()
            when {
                snapshot != null && activeDays.isNotEmpty() -> {
                    PopulatedForecastPane(
                        snapshot = snapshot,
                        days = activeDays,
                        config = state.config,
                        widgetSize = size,
                        layout = layout,
                        density = density,
                        today = today,
                        openWeatherAction = openWeatherAction
                    )
                }

                !state.lastError.isNullOrBlank() -> {
                    ErrorForecastBody(message = state.lastError)
                }

                else -> {
                    LoadingForecastBody()
                }
            }
        }
    }
}

@Composable
private fun WidgetLeftRail(
    locationLabel: String,
    staleAge: String?,
    widgetHeightDp: Float,
    layout: WidgetLayoutMetrics,
    density: Float,
    openWeatherAction: Action
) {
    val context = LocalContext.current
    val staleSuffix = staleAge?.let { " · $it" }.orEmpty()
    val railLabelWidthDp = layout.railWidthDp - WidgetTokens.RAIL_LABEL_HORIZONTAL_PAD_DP * 2f
    val railLabelHeightDp = GraphGeometry.estimateRailLabelHeightDp(widgetHeightDp, layout.cardPadDp.toFloat())
    val labelWidthPx = (railLabelWidthDp * density).roundToInt()
    val labelHeightPx = (railLabelHeightDp * density).roundToInt()

    val verticalLabelBitmap = remember(
        locationLabel,
        staleSuffix,
        labelWidthPx,
        labelHeightPx,
        railLabelWidthDp,
        layout.railCityFontDp,
        layout.effectiveFontScale
    ) {
        ForecastGraphRenderer.renderVerticalLabelBitmap(
            locationLabel = locationLabel,
            staleSuffix = staleSuffix,
            targetWidthPx = labelWidthPx,
            targetHeightPx = labelHeightPx,
            labelWidthDp = railLabelWidthDp,
            cityFontDp = layout.railCityFontDp,
            effectiveFontScale = layout.effectiveFontScale,
            context = context
        )
    }

    val refreshDesc = if (staleAge != null) {
        "Forecast is stale, updated $staleAge ago, tap to refresh"
    } else {
        "Refresh weather forecast"
    }
    val railLocationDesc = if (staleAge != null) {
        "$locationLabel, updated $staleAge ago, tap to open weather app"
    } else {
        "$locationLabel, tap to open weather app"
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(
                imageProvider = ImageProvider(R.drawable.bg_rounded_16dp),
                contentScale = ContentScale.FillBounds,
                colorFilter = ColorFilter.tint(ColorProvider(R.color.widget_rail_surface))
            )
            .padding(bottom = WidgetTokens.RAIL_VERTICAL_PAD_DP.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Expanded full-rail-top refresh hit target (32 x 40dp), calm neutral icon
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(WidgetTokens.RAIL_REFRESH_HEIGHT_DP.dp)
                .semantics { contentDescription = refreshDesc }
                .clickable(actionRunCallback<RefreshWeatherAction>()),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_refresh),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                modifier = GlanceModifier.size(WidgetTokens.REFRESH_ICON_DP.dp)
            )
        }

        // Lower rail: rotated city label + primary location pin -> open weather app
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .semantics { contentDescription = railLocationDesc }
                .clickable(openWeatherAction),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .padding(horizontal = WidgetTokens.RAIL_LABEL_HORIZONTAL_PAD_DP.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(verticalLabelBitmap),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                    contentScale = ContentScale.Fit,
                    modifier = GlanceModifier.fillMaxSize()
                )
            }

            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(WidgetTokens.RAIL_PIN_SLOT_HEIGHT_DP.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_location_on),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                    modifier = GlanceModifier.size(WidgetTokens.PIN_ICON_DP.dp)
                )
            }
        }
    }
}

@Composable
private fun PopulatedForecastPane(
    snapshot: WeatherSnapshot,
    days: List<DailyForecast>,
    config: WidgetConfig,
    widgetSize: DpSize,
    layout: WidgetLayoutMetrics,
    density: Float,
    today: LocalDate,
    openWeatherAction: Action
) {
    val context = LocalContext.current
    val hasAnyRain = remember(days) { WidgetTokens.hasVisibleRain(days) }
    val curveWidthDp = (
        widgetSize.width.value - layout.cardPadDp * 2f - layout.railWidthDp - layout.railGapDp
        ).coerceAtLeast(150f)
    val curveHeightDp = GraphGeometry.estimateCurveHeightDp(
        widgetHeightDp = widgetSize.height.value,
        layout = layout,
        hasAnyRain = hasAnyRain
    )
    val curveWidthPx = (curveWidthDp * density).roundToInt()
    val curveHeightPx = (curveHeightDp * density).roundToInt()

    val curveLayers = remember(
        days,
        config.temperatureUnit,
        curveWidthPx,
        curveHeightPx,
        curveWidthDp,
        layout.effectiveFontScale,
        layout.isTall,
        today
    ) {
        ForecastGraphRenderer.renderCurveLayers(
            days = days,
            unit = config.temperatureUnit,
            targetWidthPx = curveWidthPx,
            targetHeightPx = curveHeightPx,
            curveWidthDp = curveWidthDp,
            effectiveFontScale = layout.effectiveFontScale,
            isTall = layout.isTall,
            today = today,
            context = context
        )
    }

    val forecastSummary = remember(snapshot, config.temperatureUnit, today) {
        snapshot.accessibilitySummary(config.temperatureUnit, today)
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .semantics { contentDescription = forecastSummary }
            .clickable(openWeatherAction)
    ) {
        // Row 1: 7-Column 3-Letter Day Labels (Google Sans Flex rounded bitmaps on API 29+,
        // Glance Text fallback on API 26-28 to preserve legacy Binder budgets)
        val useRoundedBitmaps = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val dayLabelHeightDp = GraphGeometry.dayLabelHeightDp(layout)
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            days.forEach { day ->
                val isToday = day.isToday(today)
                val labelText = day.dayPillLabel(today, compactToday = true)
                Box(
                    modifier = GlanceModifier.defaultWeight(),
                    contentAlignment = Alignment.Center
                ) {
                    val pillModifier = if (isToday) {
                        GlanceModifier
                            .background(
                                imageProvider = ImageProvider(R.drawable.bg_pill),
                                contentScale = ContentScale.FillBounds,
                                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary)
                            )
                            .padding(
                                horizontal = layout.dayPillHorizPadDp.dp,
                                vertical = WidgetTokens.DAY_PILL_VERTICAL_PAD_DP.dp
                            )
                    } else {
                        GlanceModifier.padding(vertical = WidgetTokens.DAY_PILL_VERTICAL_PAD_DP.dp)
                    }
                    Box(modifier = pillModifier, contentAlignment = Alignment.Center) {
                        val contentColor = if (isToday) {
                            GlanceTheme.colors.onPrimary
                        } else {
                            GlanceTheme.colors.onSurface
                        }
                        if (useRoundedBitmaps) {
                            val dayBitmap = remember(labelText, layout.dayRenderedDp, dayLabelHeightDp, density) {
                                ForecastGraphRenderer.renderDayLabelBitmap(
                                    text = labelText,
                                    fontDp = layout.dayRenderedDp,
                                    heightDp = dayLabelHeightDp,
                                    density = density,
                                    context = context
                                )
                            }
                            Image(
                                provider = ImageProvider(dayBitmap.bitmap),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(contentColor),
                                contentScale = ContentScale.Fit,
                                modifier = GlanceModifier
                                    .width(dayBitmap.widthDp.dp)
                                    .height(dayLabelHeightDp.dp)
                            )
                        } else {
                            Text(
                                text = labelText,
                                maxLines = 1,
                                style = TextStyle(
                                    color = contentColor,
                                    fontSize = layout.dayFontSp.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = GlanceModifier.height(layout.rowGapDp.dp))

        // Row 2A: Official Google Noto 3D Weather Icons (full color, zero tint)
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            days.forEach { day ->
                val condition = WmoWeatherCode.resolve(day.weatherCode)
                Box(
                    modifier = GlanceModifier.defaultWeight(),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(condition.iconRes),
                        contentDescription = null,
                        modifier = GlanceModifier.size(layout.weatherIconDp.dp)
                    )
                }
            }
        }

        // Row 2B: Subdued full-opacity rain % row (omitted entirely on dry weeks)
        if (hasAnyRain) {
            if (layout.iconRainGapDp > 0) {
                Spacer(modifier = GlanceModifier.height(layout.iconRainGapDp.dp))
            }
            if (useRoundedBitmaps) {
                val rainRowHeightDp = GraphGeometry.rainRowHeightDp(layout)
                val rainRowBitmap = remember(
                    days,
                    curveWidthPx,
                    rainRowHeightDp,
                    curveWidthDp,
                    layout.rainBaseDp,
                    layout.effectiveFontScale,
                    density
                ) {
                    ForecastGraphRenderer.renderRainRowBitmap(
                        days = days,
                        targetWidthPx = curveWidthPx,
                        targetHeightPx = (rainRowHeightDp * density).roundToInt(),
                        rowWidthDp = curveWidthDp,
                        rainFontDp = layout.rainBaseDp,
                        effectiveFontScale = layout.effectiveFontScale,
                        context = context
                    )
                }
                Image(
                    provider = ImageProvider(rainRowBitmap),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                    contentScale = ContentScale.FillBounds,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(rainRowHeightDp.dp)
                )
            } else {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    days.forEach { day ->
                        Text(
                            text = WidgetTokens.rainChanceText(day),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurfaceVariant,
                                fontSize = layout.rainFontSp.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }
            }
        }

        Spacer(modifier = GlanceModifier.height(layout.curveTopGapDp.dp))

        // Row 3: Live-Tinted 3-Layer Monotone Curves + Anchored Haloed High/Low Labels
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
        ) {
            Image(
                provider = ImageProvider(curveLayers.onSurfaceLayer),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface),
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxSize()
            )
            Image(
                provider = ImageProvider(curveLayers.lowLayer),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(R.color.widget_low_curve)),
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxSize()
            )
            Image(
                provider = ImageProvider(curveLayers.highLayer),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(R.color.widget_high_curve)),
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun LoadingForecastBody() {
    Box(
        modifier = GlanceModifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Updating 7-day forecast…",
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = WidgetTokens.STATUS_FONT_SP.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Spacer(modifier = GlanceModifier.height(8.dp))
            Box(
                modifier = GlanceModifier
                    .background(
                        imageProvider = ImageProvider(R.drawable.bg_pill),
                        contentScale = ContentScale.FillBounds,
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.secondaryContainer)
                    )
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .clickable(actionRunCallback<RefreshWeatherAction>())
            ) {
                Text(
                    text = "Refresh now",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSecondaryContainer,
                        fontSize = WidgetTokens.STATUS_FONT_SP.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun ErrorForecastBody(message: String) {
    Box(
        modifier = GlanceModifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                maxLines = 2,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = WidgetTokens.STATUS_FONT_SP.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            )
            Spacer(modifier = GlanceModifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = GlanceModifier
                        .background(
                            imageProvider = ImageProvider(R.drawable.bg_pill),
                            contentScale = ContentScale.FillBounds,
                            colorFilter = ColorFilter.tint(GlanceTheme.colors.primary)
                        )
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .clickable(actionRunCallback<RefreshWeatherAction>())
                ) {
                    Text(
                        text = "Retry",
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimary,
                            fontSize = WidgetTokens.STATUS_FONT_SP.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                Spacer(modifier = GlanceModifier.width(8.dp))
                Box(
                    modifier = GlanceModifier
                        .background(
                            imageProvider = ImageProvider(R.drawable.bg_pill),
                            contentScale = ContentScale.FillBounds,
                            colorFilter = ColorFilter.tint(GlanceTheme.colors.secondaryContainer)
                        )
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .clickable(actionStartActivity<MainActivity>())
                ) {
                    Text(
                        text = "Setup",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSecondaryContainer,
                            fontSize = WidgetTokens.STATUS_FONT_SP.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

private fun resolveRailLocationLabel(state: CachedWeatherState): String {
    state.snapshot?.locationLabel?.takeIf { it.isNotBlank() }?.let { return it }
    state.config.pinnedLocation?.shortLabel()?.takeIf { it.isNotBlank() }?.let { return it }
    return "Dew Widgets"
}
