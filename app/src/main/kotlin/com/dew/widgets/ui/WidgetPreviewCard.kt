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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dew.widgets.R
import com.dew.widgets.data.RefreshInterval
import com.dew.widgets.data.TemperatureUnit
import com.dew.widgets.data.WeatherSnapshot
import com.dew.widgets.data.WmoWeatherCode
import com.dew.widgets.ui.theme.GoogleSansFlexNumeralsFamily
import com.dew.widgets.ui.theme.GoogleSansFlexRoundedFamily
import com.dew.widgets.widgets.ForecastGraphRenderer
import com.dew.widgets.widgets.WidgetTokens
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Live 1:1 Compose preview of the concentric left-rail 7-Day Weather Widget sharing
 * `R.color.widget_*`, [WidgetTokens.resolveLayout], [WmoWeatherCode], and [ForecastGraphRenderer]
 * with Glance.
 */
@Composable
fun WidgetPreviewCard(
    snapshot: WeatherSnapshot,
    unit: TemperatureUnit,
    refreshInterval: RefreshInterval,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val density = LocalDensity.current
    val today = LocalDate.now()
    val days = remember(snapshot, today) { snapshot.activeDays(today) }
    val hasAnyRain = remember(days) { WidgetTokens.hasVisibleRain(days) }
    val staleSuffix = snapshot.staleAgeLabel(System.currentTimeMillis(), refreshInterval)
        ?.let { " · $it" }
        .orEmpty()
    val forecastSummary = remember(snapshot, unit, today) {
        snapshot.accessibilitySummary(unit, today)
    }

    val surfaceColor = colorResource(R.color.widget_surface_container)
    val railColor = colorResource(R.color.widget_rail_surface)
    val highCurveColor = colorResource(R.color.widget_high_curve)
    val lowCurveColor = colorResource(R.color.widget_low_curve)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(WidgetTokens.PREVIEW_CARD_HEIGHT_DP.dp)
    ) {
        val layout = WidgetTokens.resolveLayout(
            widthDp = maxWidth.value,
            heightDp = WidgetTokens.PREVIEW_CARD_HEIGHT_DP.toFloat(),
            fontScale = density.fontScale
        )

        Row(
            modifier = Modifier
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
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left vertical tonal rail (concentric 16dp corner radius)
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
                        .height(WidgetTokens.RAIL_REFRESH_HEIGHT_DP.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(WidgetTokens.REFRESH_ICON_DP.dp)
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
                        snapshot.locationLabel,
                        staleSuffix,
                        widthPx,
                        heightPx,
                        labelWidthDp,
                        layout.railCityFontDp,
                        layout.effectiveFontScale
                    ) {
                        ForecastGraphRenderer.renderVerticalLabelBitmap(
                            locationLabel = snapshot.locationLabel,
                            staleSuffix = staleSuffix,
                            targetWidthPx = widthPx,
                            targetHeightPx = heightPx,
                            labelWidthDp = labelWidthDp,
                            cityFontDp = layout.railCityFontDp,
                            effectiveFontScale = layout.effectiveFontScale,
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
                        .height(WidgetTokens.RAIL_PIN_SLOT_HEIGHT_DP.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_location_on),
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(WidgetTokens.PIN_ICON_DP.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(layout.railGapDp.dp))

            // Right 7-day forecast column
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                // Row 1: 7-Column 3-Letter Day Labels
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                                    text = day.dayPillLabel(today, compactToday = true),
                                    maxLines = 1,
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

                Spacer(modifier = Modifier.height(layout.rowGapDp.dp))

                // Row 2A: Official Google Noto 3D Weather Icons (full color, zero tint)
                Row(
                    modifier = Modifier.fillMaxWidth(),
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

                // Row 2B: Subdued full-opacity rain % row (omitted on dry weeks)
                if (hasAnyRain) {
                    if (layout.iconRainGapDp > 0) {
                        Spacer(modifier = Modifier.height(layout.iconRainGapDp.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        days.forEach { day ->
                            Text(
                                text = WidgetTokens.rainChanceText(day),
                                maxLines = 1,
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
    }
}
