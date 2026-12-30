package com.dew.widgets.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dew.widgets.R
import com.dew.widgets.data.DailyForecast
import com.dew.widgets.data.RefreshInterval
import com.dew.widgets.data.TemperatureUnit
import com.dew.widgets.data.WeatherSnapshot
import com.dew.widgets.data.WmoWeatherCode
import com.dew.widgets.ui.theme.GoogleSansFlexNumeralsFamily
import com.dew.widgets.ui.theme.GoogleSansFlexRoundedFamily
import com.dew.widgets.widgets.BitmapBudget
import com.dew.widgets.widgets.ForecastGraphRenderer
import com.dew.widgets.widgets.GraphGeometry
import com.dew.widgets.widgets.RainDisplayMode
import com.dew.widgets.widgets.WidgetLayoutMetrics
import com.dew.widgets.widgets.WidgetTokens
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Live 1:1 Compose preview of the responsive Material You Weather Widget sharing
 * `R.color.widget_*`, [WidgetTokens.resolveLayout], [WmoWeatherCode], and [ForecastGraphRenderer]
 * with Glance across all size tiers (3x2 narrow 5-day, 4x2 rail, 4x3 top bar + dates, 4x4 rain graph).
 */
@Composable
fun WidgetPreviewCard(
    snapshot: WeatherSnapshot,
    unit: TemperatureUnit,
    refreshInterval: RefreshInterval,
    modifier: Modifier = Modifier,
    previewHeightDp: Int = WidgetTokens.PREVIEW_CARD_HEIGHT_DP,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val locale = Locale.getDefault()
    val today = LocalDate.now()
    val allActiveDays = remember(snapshot, today) { snapshot.activeDays(today) }
    val staleSuffix = snapshot.staleAgeLabel(System.currentTimeMillis(), refreshInterval)
        ?.let { " · $it" }
        .orEmpty()

    val surfaceColor = colorResource(R.color.widget_surface_container)
    val railColor = colorResource(R.color.widget_rail_surface)
    val highCurveColor = colorResource(R.color.widget_high_curve)
    val lowCurveColor = colorResource(R.color.widget_low_curve)

    BoxWithConstraints(
        modifier = modifier.height(previewHeightDp.dp)
    ) {
        val layout = WidgetTokens.resolveLayout(
            widthDp = maxWidth.value,
            heightDp = maxHeight.value,
            fontScale = density.fontScale,
            days = allActiveDays
        )
        val days = remember(allActiveDays, layout.dayCount) {
            allActiveDays.take(layout.dayCount)
        }
        val budget = remember(days.size, layout.showDates, layout.rainMode, layout.useTopBar) {
            GraphGeometry.resolveBitmapBudget(
                sizeBucketCount = 1,
                dayCount = days.size.coerceAtLeast(1),
                showDates = layout.showDates,
                rainMode = layout.rainMode,
                useTopBar = layout.useTopBar
            )
        }
        val forecastSummary = remember(snapshot, unit, days.size, locale, today) {
            snapshot.accessibilitySummary(
                unit = unit,
                today = today,
                dayCount = days.size,
                locale = locale
            )
        }

        val cardModifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(WidgetTokens.CARD_CORNER_DP.dp))
            .background(surfaceColor)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        onClickLabel = onClickLabel,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .clearAndSetSemantics { contentDescription = forecastSummary }
            .padding(
                start = layout.cardPadDp.dp,
                top = layout.cardPadDp.dp,
                end = layout.cardPadDp.dp,
                bottom = layout.paneBottomPadDp.dp
            )

        if (layout.useTopBar) {
            Column(modifier = cardModifier) {
                PreviewTopBar(
                    locationLabel = snapshot.locationLabel,
                    staleSuffix = staleSuffix,
                    railColor = railColor,
                    colorScheme = colorScheme,
                    layout = layout
                )
                Spacer(modifier = Modifier.height(layout.topBarGapDp.dp))
                PreviewForecastPane(
                    days = days,
                    unit = unit,
                    layout = layout,
                    budget = budget,
                    colorScheme = colorScheme,
                    highCurveColor = highCurveColor,
                    lowCurveColor = lowCurveColor,
                    isRtl = isRtl,
                    locale = locale,
                    today = today,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        } else {
            Row(
                modifier = cardModifier,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PreviewLeftRail(
                    locationLabel = snapshot.locationLabel,
                    staleSuffix = staleSuffix,
                    railColor = railColor,
                    colorScheme = colorScheme,
                    layout = layout,
                    budget = budget
                )
                Spacer(modifier = Modifier.width(layout.railGapDp.dp))
                PreviewForecastPane(
                    days = days,
                    unit = unit,
                    layout = layout,
                    budget = budget,
                    colorScheme = colorScheme,
                    highCurveColor = highCurveColor,
                    lowCurveColor = lowCurveColor,
                    isRtl = isRtl,
                    locale = locale,
                    today = today,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun PreviewTopBar(
    locationLabel: String,
    staleSuffix: String,
    railColor: Color,
    colorScheme: ColorScheme,
    layout: WidgetLayoutMetrics
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(layout.topBarHeightDp.dp)
            .clip(RoundedCornerShape(WidgetTokens.RAIL_CORNER_DP.dp))
            .background(railColor)
            .padding(horizontal = WidgetTokens.TOP_BAR_HORIZ_PAD_DP.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(WidgetTokens.TOP_BAR_PIN_SLOT_WIDTH_DP.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_location_on),
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(layout.railPinIconDp.dp)
            )
        }

        Spacer(modifier = Modifier.width(WidgetTokens.TOP_BAR_ITEM_GAP_DP.dp))

        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = locationLabel,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
                style = TextStyle(
                    fontFamily = GoogleSansFlexRoundedFamily,
                    color = colorScheme.onSurfaceVariant,
                    fontSize = layout.topBarCityFontSp.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
            if (staleSuffix.isNotEmpty()) {
                Text(
                    text = staleSuffix,
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(
                        fontFamily = GoogleSansFlexRoundedFamily,
                        color = colorScheme.onSurfaceVariant,
                        fontSize = layout.topBarCityFontSp.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }

        Spacer(modifier = Modifier.width(WidgetTokens.TOP_BAR_ITEM_GAP_DP.dp))

        Box(
            modifier = Modifier
                .width(WidgetTokens.TOP_BAR_REFRESH_SLOT_WIDTH_DP.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_refresh),
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(layout.railRefreshIconDp.dp)
            )
        }
    }
}

@Composable
private fun PreviewLeftRail(
    locationLabel: String,
    staleSuffix: String,
    railColor: Color,
    colorScheme: ColorScheme,
    layout: WidgetLayoutMetrics,
    budget: BitmapBudget
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    Column(
        modifier = Modifier
            .width(layout.railWidthDp.dp)
            .fillMaxHeight()
            .padding(bottom = WidgetTokens.PANE_BOTTOM_OFFSET_DP.dp)
            .clip(RoundedCornerShape(WidgetTokens.RAIL_CORNER_DP.dp))
            .background(railColor)
            .padding(bottom = WidgetTokens.RAIL_VERTICAL_PAD_DP.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(layout.railRefreshHeightDp.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_refresh),
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(layout.railRefreshIconDp.dp)
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = WidgetTokens.RAIL_LABEL_HORIZONTAL_PAD_DP.dp),
            contentAlignment = Alignment.Center
        ) {
            val widthPx = with(density) { maxWidth.toPx().roundToInt() }
            val heightPx = with(density) { maxHeight.toPx().roundToInt() }
            val labelWidthDp = maxWidth.value
            val verticalLabelBitmap = remember(
                locationLabel,
                staleSuffix,
                widthPx,
                heightPx,
                labelWidthDp,
                layout.railCityFontDp,
                budget.locationLabelMaxBytes
            ) {
                ForecastGraphRenderer.renderLocationLabelBitmap(
                    locationLabel = locationLabel,
                    staleSuffix = staleSuffix,
                    targetWidthPx = widthPx,
                    targetHeightPx = heightPx,
                    referenceCrossDp = labelWidthDp,
                    cityFontDp = layout.railCityFontDp,
                    maxTotalBytes = budget.locationLabelMaxBytes,
                    vertical = true,
                    isRtl = false,
                    context = context
                ).asImageBitmap()
            }
            Image(
                bitmap = verticalLabelBitmap,
                contentDescription = null,
                colorFilter = ColorFilter.tint(colorScheme.onSurfaceVariant),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(layout.railPinSlotHeightDp.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_location_on),
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(layout.railPinIconDp.dp)
            )
        }
    }
}

@Composable
private fun PreviewForecastPane(
    days: List<DailyForecast>,
    unit: TemperatureUnit,
    layout: WidgetLayoutMetrics,
    budget: BitmapBudget,
    colorScheme: ColorScheme,
    highCurveColor: Color,
    lowCurveColor: Color,
    isRtl: Boolean,
    locale: Locale,
    today: LocalDate,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    Column(modifier = modifier) {
        // Row 1: Adaptive 5- or 7-Column Localized Day Labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(layout.dayRowHeightDp.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            days.forEach { day ->
                val isToday = day.isToday(today)
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    val pillModifier = if (isToday) {
                        Modifier
                            .clip(CircleShape)
                            .background(colorScheme.primary)
                            .padding(
                                horizontal = layout.dayPillHorizPadDp.dp,
                                vertical = WidgetTokens.DAY_PILL_VERTICAL_PAD_DP.dp
                            )
                    } else {
                        Modifier.padding(vertical = WidgetTokens.DAY_PILL_VERTICAL_PAD_DP.dp)
                    }
                    Box(modifier = pillModifier, contentAlignment = Alignment.Center) {
                        Text(
                            text = day.dayPillLabel(today, compactToday = true, locale = locale),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = GoogleSansFlexRoundedFamily,
                                color = if (isToday) colorScheme.onPrimary else colorScheme.onSurface,
                                fontSize = layout.dayFontSp.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }
            }
        }

        // Row 1B: Short Month + Date under days on expanded vertical tiers (sharing bitmap fitting with Glance)
        if (layout.showDates) {
            val dateLabels = remember(days, locale) { days.map { it.shortMonthDayLabel(locale) } }
            if (budget.dateRowMaxBytes > 0L) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(layout.dateRowHeightDp.dp)
                ) {
                    val widthPx = with(density) { maxWidth.toPx().roundToInt() }
                    val heightPx = with(density) { maxHeight.toPx().roundToInt() }
                    val rowWidthDp = maxWidth.value
                    val dateRowImage = remember(
                        dateLabels,
                        widthPx,
                        heightPx,
                        rowWidthDp,
                        layout.dateRenderedDp,
                        budget.dateRowMaxBytes,
                        isRtl
                    ) {
                        ForecastGraphRenderer.renderColumnTextRowBitmap(
                            labels = dateLabels,
                            targetWidthPx = widthPx,
                            targetHeightPx = heightPx,
                            rowWidthDp = rowWidthDp,
                            fontDp = layout.dateRenderedDp,
                            maxTotalBytes = budget.dateRowMaxBytes,
                            isRtl = isRtl,
                            tabularDigits = false,
                            context = context
                        ).asImageBitmap()
                    }
                    Image(
                        bitmap = dateRowImage,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(colorScheme.onSurfaceVariant),
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(layout.dateRowHeightDp.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dateLabels.forEach { label ->
                        Text(
                            text = label,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                            style = TextStyle(
                                fontFamily = GoogleSansFlexNumeralsFamily,
                                color = colorScheme.onSurfaceVariant,
                                fontSize = layout.dateFontSp.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(layout.rowGapDp.dp))

        // Row 2A: Official Google Noto 3D Weather Icons (full color, zero tint)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(layout.weatherIconDp.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            days.forEach { day ->
                val condition = WmoWeatherCode.resolve(day.weatherCode)
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(condition.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(layout.weatherIconDp.dp)
                    )
                }
            }
        }

        // Row 2B: Adaptive Rain Display (omitted, text row, or bar graph)
        when (layout.rainMode) {
            RainDisplayMode.NONE -> Unit

            RainDisplayMode.TEXT -> {
                if (layout.iconRainGapDp > 0) {
                    Spacer(modifier = Modifier.height(layout.iconRainGapDp.dp))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(layout.rainRowHeightDp.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    days.forEach { day ->
                        Text(
                            text = WidgetTokens.rainChanceText(day),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(1f),
                            style = TextStyle(
                                fontFamily = GoogleSansFlexNumeralsFamily,
                                color = colorScheme.onSurfaceVariant,
                                fontSize = layout.rainFontSp.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }
            }

            RainDisplayMode.BAR_GRAPH -> {
                if (layout.iconRainGapDp > 0) {
                    Spacer(modifier = Modifier.height(layout.iconRainGapDp.dp))
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(layout.rainGraphHeightDp.dp)
                ) {
                    val widthPx = with(density) { maxWidth.toPx().roundToInt() }
                    val heightPx = with(density) { maxHeight.toPx().roundToInt() }
                    val graphWidthDp = maxWidth.value
                    val rainLayers = remember(
                        days,
                        widthPx,
                        heightPx,
                        graphWidthDp,
                        layout.rainRenderedDp,
                        budget.rainGraphMaxBytes,
                        isRtl
                    ) {
                        ForecastGraphRenderer.renderRainGraphLayers(
                            days = days,
                            targetWidthPx = widthPx,
                            targetHeightPx = heightPx,
                            graphWidthDp = graphWidthDp,
                            fontDp = layout.rainRenderedDp,
                            maxTotalBytes = budget.rainGraphMaxBytes,
                            isRtl = isRtl,
                            context = context
                        )
                    }
                    val barsImage = remember(rainLayers) { rainLayers.barsLayer.asImageBitmap() }
                    val labelsImage = remember(rainLayers) { rainLayers.labelsLayer.asImageBitmap() }

                    Image(
                        bitmap = barsImage,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(lowCurveColor),
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                    Image(
                        bitmap = labelsImage,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(colorScheme.onSurfaceVariant),
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(layout.curveTopGapDp.dp))

        // Row 3: Live-Tinted 3-Layer Monotone Curves + Anchored Haloed High/Low Labels
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val widthPx = with(density) { maxWidth.toPx().roundToInt() }
            val heightPx = with(density) { maxHeight.toPx().roundToInt() }
            val curveWidthDp = maxWidth.value
            val layers = remember(
                days,
                unit,
                widthPx,
                heightPx,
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
                    unit = unit,
                    targetWidthPx = widthPx,
                    targetHeightPx = heightPx,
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
            val onSurfaceImage = remember(layers) { layers.onSurfaceLayer.asImageBitmap() }
            val lowImage = remember(layers) { layers.lowLayer.asImageBitmap() }
            val highImage = remember(layers) { layers.highLayer.asImageBitmap() }

            Image(
                bitmap = onSurfaceImage,
                contentDescription = null,
                colorFilter = ColorFilter.tint(colorScheme.onSurface),
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
            Image(
                bitmap = lowImage,
                contentDescription = null,
                colorFilter = ColorFilter.tint(lowCurveColor),
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
            Image(
                bitmap = highImage,
                contentDescription = null,
                colorFilter = ColorFilter.tint(highCurveColor),
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
