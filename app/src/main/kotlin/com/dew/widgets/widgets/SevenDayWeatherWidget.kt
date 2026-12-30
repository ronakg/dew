package com.dew.widgets.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.os.BundleCompat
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
import androidx.glance.appwidget.LocalAppWidgetOptions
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
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Concentric Material You Weather Widget adapting seamlessly across form factors, display sizes,
 * font scales, and RTL/localized layouts:
 * - Adaptive 5-day vs 7-day columns on narrow/zoomed widths
 * - Left vertical tonal rail on compact/standard heights, promoted to a horizontal top bar +
 *   short month/date row on expanded heights, and a rounded rain bar graph on tall/tablet heights
 * - Live wallpaper palette & dark/light tinting via resource-backed `ColorProvider`s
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
    val appWidgetOptions = LocalAppWidgetOptions.current
    val today = LocalDate.now()
    val nowMillis = System.currentTimeMillis()
    val fontScale = context.resources.configuration.fontScale
    val density = context.resources.displayMetrics.density.coerceIn(1.5f, 3.0f)
    val isRtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    val locale = Locale.getDefault()
    val sizeBucketCount = resolveSizeBucketCount(appWidgetOptions)

    val snapshot = state.snapshot
    val allActiveDays = snapshot?.activeDays(today).orEmpty()
    val layout = WidgetTokens.resolveLayout(
        widthDp = size.width.value,
        heightDp = size.height.value,
        fontScale = fontScale,
        days = allActiveDays
    )
    val visibleDays = allActiveDays.take(layout.dayCount)
    val budget = GraphGeometry.resolveBitmapBudget(
        sizeBucketCount = sizeBucketCount,
        dayCount = visibleDays.size.coerceAtLeast(1),
        showDates = layout.showDates,
        rainMode = layout.rainMode,
        useTopBar = layout.useTopBar
    )

    val openWeatherAction = actionStartActivity(
        WeatherLauncherActivity.createIntent(context, state.config.weatherAppPackage)
    )

    val staleAge = snapshot?.staleAgeLabel(nowMillis, state.config.refreshInterval)
    val locationLabel = resolveRailLocationLabel(state)

    val cardModifier = GlanceModifier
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
        )

    if (layout.useTopBar) {
        Column(modifier = cardModifier) {
            WidgetTopBar(
                locationLabel = locationLabel,
                staleAge = staleAge,
                layout = layout,
                budget = budget,
                density = density,
                isRtl = isRtl,
                openWeatherAction = openWeatherAction
            )
            Spacer(modifier = GlanceModifier.height(layout.topBarGapDp.dp))
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
            ) {
                ForecastPaneHost(
                    state = state,
                    snapshot = snapshot,
                    visibleDays = visibleDays,
                    layout = layout,
                    budget = budget,
                    density = density,
                    isRtl = isRtl,
                    locale = locale,
                    today = today,
                    openWeatherAction = openWeatherAction
                )
            }
        }
    } else {
        Row(
            modifier = cardModifier,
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
                    layout = layout,
                    budget = budget,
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
                ForecastPaneHost(
                    state = state,
                    snapshot = snapshot,
                    visibleDays = visibleDays,
                    layout = layout,
                    budget = budget,
                    density = density,
                    isRtl = isRtl,
                    locale = locale,
                    today = today,
                    openWeatherAction = openWeatherAction
                )
            }
        }
    }
}

@Composable
private fun ForecastPaneHost(
    state: CachedWeatherState,
    snapshot: WeatherSnapshot?,
    visibleDays: List<DailyForecast>,
    layout: WidgetLayoutMetrics,
    budget: BitmapBudget,
    density: Float,
    isRtl: Boolean,
    locale: Locale,
    today: LocalDate,
    openWeatherAction: Action
) {
    when {
        snapshot != null && visibleDays.isNotEmpty() -> {
            PopulatedForecastPane(
                snapshot = snapshot,
                days = visibleDays,
                config = state.config,
                layout = layout,
                budget = budget,
                density = density,
                isRtl = isRtl,
                locale = locale,
                today = today,
                openWeatherAction = openWeatherAction
            )
        }

        !state.lastError.isNullOrBlank() -> {
            ErrorForecastBody(
                message = state.lastError,
                statusFontSp = layout.statusFontSp
            )
        }

        else -> {
            LoadingForecastBody(statusFontSp = layout.statusFontSp)
        }
    }
}

@Composable
private fun WidgetTopBar(
    locationLabel: String,
    staleAge: String?,
    layout: WidgetLayoutMetrics,
    budget: BitmapBudget,
    density: Float,
    isRtl: Boolean,
    openWeatherAction: Action
) {
    val context = LocalContext.current
    val staleSuffix = staleAge?.let { " · $it" }.orEmpty()
    val labelWidthPx = (layout.topBarLabelWidthDp * density).roundToInt()
    val labelHeightPx = (layout.topBarHeightDp * density).roundToInt()

    val refreshDesc = refreshAccessibilityDescription(staleAge)
    val locationDesc = locationAccessibilityDescription(locationLabel, staleAge)

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(layout.topBarHeightDp.dp)
            .background(
                imageProvider = ImageProvider(R.drawable.bg_rounded_16dp),
                contentScale = ContentScale.FillBounds,
                colorFilter = ColorFilter.tint(ColorProvider(R.color.widget_rail_surface))
            )
            .padding(horizontal = WidgetTokens.TOP_BAR_HORIZ_PAD_DP.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier
                .defaultWeight()
                .fillMaxHeight()
                .semantics { contentDescription = locationDesc }
                .clickable(openWeatherAction),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier
                    .width(WidgetTokens.TOP_BAR_PIN_SLOT_WIDTH_DP.dp)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_location_on),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                    modifier = GlanceModifier.size(layout.railPinIconDp.dp)
                )
            }

            Spacer(modifier = GlanceModifier.width(WidgetTokens.TOP_BAR_ITEM_GAP_DP.dp))

            if (budget.locationLabelMaxBytes > 0L) {
                val labelBitmap = remember(
                    locationLabel,
                    staleSuffix,
                    labelWidthPx,
                    labelHeightPx,
                    layout.topBarHeightDp,
                    layout.topBarCityFontDp,
                    budget.locationLabelMaxBytes,
                    isRtl
                ) {
                    ForecastGraphRenderer.renderLocationLabelBitmap(
                        locationLabel = locationLabel,
                        staleSuffix = staleSuffix,
                        targetWidthPx = labelWidthPx,
                        targetHeightPx = labelHeightPx,
                        referenceCrossDp = layout.topBarHeightDp.toFloat(),
                        cityFontDp = layout.topBarCityFontDp,
                        maxTotalBytes = budget.locationLabelMaxBytes,
                        vertical = false,
                        isRtl = isRtl,
                        context = context
                    )
                }
                Box(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .fillMaxHeight(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Image(
                        provider = ImageProvider(labelBitmap),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier.fillMaxSize()
                    )
                }
            } else {
                Text(
                    text = locationLabel + staleSuffix,
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = layout.topBarCityFontSp.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }

        Spacer(modifier = GlanceModifier.width(WidgetTokens.TOP_BAR_ITEM_GAP_DP.dp))

        Box(
            modifier = GlanceModifier
                .width(WidgetTokens.TOP_BAR_REFRESH_SLOT_WIDTH_DP.dp)
                .fillMaxHeight()
                .semantics { contentDescription = refreshDesc }
                .clickable(actionRunCallback<RefreshWeatherAction>()),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_refresh),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                modifier = GlanceModifier.size(layout.railRefreshIconDp.dp)
            )
        }
    }
}

@Composable
private fun WidgetLeftRail(
    locationLabel: String,
    staleAge: String?,
    layout: WidgetLayoutMetrics,
    budget: BitmapBudget,
    density: Float,
    openWeatherAction: Action
) {
    val context = LocalContext.current
    val staleSuffix = staleAge?.let { " · $it" }.orEmpty()
    val railLabelWidthDp = layout.railLabelWidthDp
    val labelWidthPx = (railLabelWidthDp * density).roundToInt()
    val labelHeightPx = (layout.railLabelHeightDp * density).roundToInt()

    val verticalLabelBitmap = remember(
        locationLabel,
        staleSuffix,
        labelWidthPx,
        labelHeightPx,
        railLabelWidthDp,
        layout.railCityFontDp,
        budget.locationLabelMaxBytes
    ) {
        ForecastGraphRenderer.renderLocationLabelBitmap(
            locationLabel = locationLabel,
            staleSuffix = staleSuffix,
            targetWidthPx = labelWidthPx,
            targetHeightPx = labelHeightPx,
            referenceCrossDp = railLabelWidthDp,
            cityFontDp = layout.railCityFontDp,
            maxTotalBytes = budget.locationLabelMaxBytes,
            vertical = true,
            isRtl = false,
            context = context
        )
    }

    val refreshDesc = refreshAccessibilityDescription(staleAge)
    val railLocationDesc = locationAccessibilityDescription(locationLabel, staleAge)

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
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(layout.railRefreshHeightDp.dp)
                .semantics { contentDescription = refreshDesc }
                .clickable(actionRunCallback<RefreshWeatherAction>()),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_refresh),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                modifier = GlanceModifier.size(layout.railRefreshIconDp.dp)
            )
        }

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
                    .height(layout.railPinSlotHeightDp.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_location_on),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                    modifier = GlanceModifier.size(layout.railPinIconDp.dp)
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
    layout: WidgetLayoutMetrics,
    budget: BitmapBudget,
    density: Float,
    isRtl: Boolean,
    locale: Locale,
    today: LocalDate,
    openWeatherAction: Action
) {
    val context = LocalContext.current
    val curveWidthDp = layout.paneWidthDp
    val curveHeightDp = layout.curveHeightDp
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
        layout.isSpacious,
        budget.curveMaxBytes,
        isRtl,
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
            isSpacious = layout.isSpacious,
            maxTotalBytes = budget.curveMaxBytes,
            isRtl = isRtl,
            today = today,
            context = context
        )
    }

    val forecastSummary = remember(snapshot, config.temperatureUnit, days.size, locale, today) {
        snapshot.accessibilitySummary(
            unit = config.temperatureUnit,
            today = today,
            dayCount = days.size,
            locale = locale
        )
    }

    val colWidthDp = curveWidthDp / days.size.coerceAtLeast(1).toFloat()

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .semantics { contentDescription = forecastSummary }
            .clickable(openWeatherAction)
    ) {
        // Row 1: Adaptive 5- or 7-Column Localized Day Labels
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(layout.dayRowHeightDp.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            days.forEach { day ->
                val isToday = day.isToday(today)
                val labelText = day.dayPillLabel(today, compactToday = true, locale = locale)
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
                        if (budget.dayLabelMaxBytes > 0L) {
                            val maxPillTextWidthDp = (colWidthDp - layout.dayPillHorizPadDp * 2f).coerceAtLeast(layout.dayRenderedDp)
                            val dayBitmap = remember(
                                labelText,
                                layout.dayRenderedDp,
                                layout.dayLabelHeightDp,
                                maxPillTextWidthDp,
                                density,
                                budget.dayLabelMaxBytes
                            ) {
                                ForecastGraphRenderer.renderDayLabelBitmap(
                                    text = labelText,
                                    fontDp = layout.dayRenderedDp,
                                    heightDp = layout.dayLabelHeightDp,
                                    maxWidthDp = maxPillTextWidthDp,
                                    density = density,
                                    maxTotalBytes = budget.dayLabelMaxBytes,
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
                                    .height(layout.dayLabelHeightDp.dp)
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

        // Row 1B: Short Month + Date under days on expanded vertical tiers
        if (layout.showDates) {
            val dateLabels = remember(days, locale) { days.map { it.shortMonthDayLabel(locale) } }
            GlanceColumnTextRow(
                labels = dateLabels,
                rowWidthPx = curveWidthPx,
                rowWidthDp = curveWidthDp,
                rowHeightDp = layout.dateRowHeightDp,
                fontDp = layout.dateRenderedDp,
                fontSp = layout.dateFontSp,
                maxTotalBytes = budget.dateRowMaxBytes,
                density = density,
                isRtl = isRtl,
                tabularDigits = false
            )
        }

        Spacer(modifier = GlanceModifier.height(layout.rowGapDp.dp))

        // Row 2A: Official Google Noto 3D Weather Icons (full color, zero tint)
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(layout.weatherIconDp.dp),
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

        // Row 2B: Adaptive Rain Display (omitted on dry weeks or tight heights, text row, or bar graph)
        when (layout.rainMode) {
            RainDisplayMode.NONE -> Unit

            RainDisplayMode.TEXT -> {
                if (layout.iconRainGapDp > 0) {
                    Spacer(modifier = GlanceModifier.height(layout.iconRainGapDp.dp))
                }
                val rainLabels = remember(days) { days.map(WidgetTokens::rainChanceText) }
                GlanceColumnTextRow(
                    labels = rainLabels,
                    rowWidthPx = curveWidthPx,
                    rowWidthDp = curveWidthDp,
                    rowHeightDp = layout.rainRowHeightDp,
                    fontDp = layout.rainRenderedDp,
                    fontSp = layout.rainFontSp,
                    maxTotalBytes = budget.rainRowMaxBytes,
                    density = density,
                    isRtl = isRtl,
                    tabularDigits = true
                )
            }

            RainDisplayMode.BAR_GRAPH -> {
                if (layout.iconRainGapDp > 0) {
                    Spacer(modifier = GlanceModifier.height(layout.iconRainGapDp.dp))
                }
                val rainGraphHeightPx = (layout.rainGraphHeightDp * density).roundToInt()
                val rainGraphLayers = remember(
                    days,
                    curveWidthPx,
                    rainGraphHeightPx,
                    curveWidthDp,
                    layout.rainRenderedDp,
                    budget.rainGraphMaxBytes,
                    isRtl
                ) {
                    ForecastGraphRenderer.renderRainGraphLayers(
                        days = days,
                        targetWidthPx = curveWidthPx,
                        targetHeightPx = rainGraphHeightPx,
                        graphWidthDp = curveWidthDp,
                        fontDp = layout.rainRenderedDp,
                        maxTotalBytes = budget.rainGraphMaxBytes,
                        isRtl = isRtl,
                        context = context
                    )
                }
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(layout.rainGraphHeightDp.dp)
                ) {
                    Image(
                        provider = ImageProvider(rainGraphLayers.barsLayer),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(ColorProvider(R.color.widget_low_curve)),
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier.fillMaxSize()
                    )
                    Image(
                        provider = ImageProvider(rainGraphLayers.labelsLayer),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier.fillMaxSize()
                    )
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
private fun GlanceColumnTextRow(
    labels: List<String>,
    rowWidthPx: Int,
    rowWidthDp: Float,
    rowHeightDp: Float,
    fontDp: Float,
    fontSp: Float,
    maxTotalBytes: Long,
    density: Float,
    isRtl: Boolean,
    tabularDigits: Boolean
) {
    val context = LocalContext.current
    if (maxTotalBytes > 0L) {
        val rowBitmap = remember(
            labels,
            rowWidthPx,
            rowHeightDp,
            rowWidthDp,
            fontDp,
            maxTotalBytes,
            isRtl,
            tabularDigits,
            density
        ) {
            ForecastGraphRenderer.renderColumnTextRowBitmap(
                labels = labels,
                targetWidthPx = rowWidthPx,
                targetHeightPx = (rowHeightDp * density).roundToInt(),
                rowWidthDp = rowWidthDp,
                fontDp = fontDp,
                maxTotalBytes = maxTotalBytes,
                isRtl = isRtl,
                tabularDigits = tabularDigits,
                context = context
            )
        }
        Image(
            provider = ImageProvider(rowBitmap),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(rowHeightDp.dp)
        )
    } else {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(rowHeightDp.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            labels.forEach { label ->
                Text(
                    text = label,
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = fontSp.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                )
            }
        }
    }
}

@Composable
private fun LoadingForecastBody(statusFontSp: Float) {
    Box(
        modifier = GlanceModifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Updating 7-day forecast…",
                maxLines = 2,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = statusFontSp.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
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
                    maxLines = 1,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSecondaryContainer,
                        fontSize = statusFontSp.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun ErrorForecastBody(message: String, statusFontSp: Float) {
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
                    fontSize = statusFontSp.sp,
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
                        maxLines = 1,
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimary,
                            fontSize = statusFontSp.sp,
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
                        maxLines = 1,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSecondaryContainer,
                            fontSize = statusFontSp.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

private fun resolveSizeBucketCount(options: Bundle): Int {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val sizes = BundleCompat.getParcelableArrayList(
            options,
            AppWidgetManager.OPTION_APPWIDGET_SIZES,
            SizeF::class.java
        )
        if (!sizes.isNullOrEmpty()) {
            return sizes.size.coerceIn(1, 6)
        }
    }
    return 2
}

private fun refreshAccessibilityDescription(staleAge: String?): String = if (staleAge != null) {
    "Forecast is stale, updated $staleAge ago, tap to refresh"
} else {
    "Refresh weather forecast"
}

private fun locationAccessibilityDescription(locationLabel: String, staleAge: String?): String =
    if (staleAge != null) {
        "$locationLabel, updated $staleAge ago, tap to open weather app"
    } else {
        "$locationLabel, tap to open weather app"
    }

private fun resolveRailLocationLabel(state: CachedWeatherState): String {
    state.snapshot?.locationLabel?.takeIf { it.isNotBlank() }?.let { return it }
    state.config.pinnedLocation?.shortLabel()?.takeIf { it.isNotBlank() }?.let { return it }
    return "Dew Widgets"
}
