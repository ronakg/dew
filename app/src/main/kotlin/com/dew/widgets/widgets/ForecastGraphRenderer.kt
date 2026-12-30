package com.dew.widgets.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.Build
import android.text.TextPaint
import android.util.Log
import com.dew.widgets.R
import com.dew.widgets.data.DailyForecast
import com.dew.widgets.data.TemperatureUnit
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Resolved responsive layout metrics shared 1:1 between Glance (`SevenDayWeatherWidget`),
 * Compose (`WidgetPreviewCard`), and `GraphGeometry.estimateCurveHeightDp`.
 */
data class WidgetLayoutMetrics(
    val isTall: Boolean,
    val cardPadDp: Int,
    val railWidthDp: Int,
    val railGapDp: Int,
    val rowGapDp: Int,
    val iconRainGapDp: Int,
    val curveTopGapDp: Int,
    val weatherIconDp: Int,
    val dayPillHorizPadDp: Int,
    val dayRenderedDp: Float,
    val dayFontSp: Float,
    val rainBaseDp: Float,
    val rainFontSp: Float,
    val railCityFontDp: Float,
    val effectiveFontScale: Float
) {
    val paneBottomPadDp: Int
        get() = cardPadDp - WidgetTokens.PANE_BOTTOM_OFFSET_DP
}

/**
 * Single source of truth for widget layout dimensions, concentric radii, typography sizes,
 * compact breakpoints, and rain-display rules shared across Glance and Compose.
 */
object WidgetTokens {
    const val CARD_CORNER_DP = 28
    const val RAIL_CORNER_DP = 16
    const val CARD_PADDING_DP = 12
    const val COMPACT_PADDING_DP = 8
    const val PANE_BOTTOM_OFFSET_DP = 6
    const val RAIL_WIDTH_DP = 32
    const val TALL_RAIL_WIDTH_DP = 36
    const val RAIL_GAP_DP = 8
    const val COMPACT_RAIL_GAP_DP = 6
    const val RAIL_REFRESH_HEIGHT_DP = 40
    const val RAIL_PIN_SLOT_HEIGHT_DP = 22
    const val RAIL_VERTICAL_PAD_DP = 4
    const val RAIL_LABEL_HORIZONTAL_PAD_DP = 4
    const val DAY_PILL_HORIZ_PAD_DP = 5
    const val TALL_DAY_PILL_HORIZ_PAD_DP = 7
    const val COMPACT_DAY_PILL_HORIZ_PAD_DP = 2
    const val DAY_PILL_VERTICAL_PAD_DP = 1
    const val ROW_GAP_DP = 7
    const val TALL_ROW_GAP_DP = 10
    const val COMPACT_ROW_GAP_DP = 2
    const val ICON_RAIN_GAP_DP = 5
    const val TALL_ICON_RAIN_GAP_DP = 6
    const val CURVE_TOP_GAP_DP = 3
    const val TALL_CURVE_TOP_GAP_DP = 4

    const val REFRESH_ICON_DP = 16
    const val PIN_ICON_DP = 13
    const val WEATHER_ICON_DP = 20
    const val TALL_WEATHER_ICON_DP = 24
    const val COMPACT_WEATHER_ICON_DP = 18

    const val COMPACT_HEIGHT_BREAKPOINT_DP = 155f
    const val TALL_HEIGHT_BREAKPOINT_DP = 195f
    const val COMPACT_WIDTH_BREAKPOINT_DP = 315f
    const val COMPACT_FONT_SCALE_BREAKPOINT = 1.15f

    const val PREVIEW_CARD_HEIGHT_DP = 204
    const val CURVE_MIN_HEIGHT_DP = 56f
    const val RAIN_DISPLAY_THRESHOLD_PCT = 10

    const val DAY_FONT_DP = 13f
    const val TALL_DAY_FONT_DP = 14f
    const val DAY_COMPACT_FONT_DP = 11.5f
    const val RAIN_FONT_DP = 11f
    const val TALL_RAIN_FONT_DP = 12f
    const val STATUS_FONT_SP = 12
    const val RAIL_CITY_FONT_DP = 11.5f
    const val TALL_RAIL_CITY_FONT_DP = 12.5f

    fun resolveLayout(widthDp: Float, heightDp: Float, fontScale: Float): WidgetLayoutMetrics {
        val safeFontScale = fontScale.coerceAtLeast(0.85f)
        val effectiveFontScale = safeFontScale.coerceAtMost(GraphGeometry.MAX_BITMAP_FONT_SCALE)
        val spAdjustment = effectiveFontScale / safeFontScale

        val isCompactHeight = heightDp < COMPACT_HEIGHT_BREAKPOINT_DP ||
            safeFontScale > COMPACT_FONT_SCALE_BREAKPOINT
        val isCompactWidth = widthDp < COMPACT_WIDTH_BREAKPOINT_DP
        val isTall = !isCompactHeight && !isCompactWidth && heightDp >= TALL_HEIGHT_BREAKPOINT_DP

        val cardPadDp = if (isCompactHeight || isCompactWidth) COMPACT_PADDING_DP else CARD_PADDING_DP
        val railWidthDp = if (isTall) TALL_RAIL_WIDTH_DP else RAIL_WIDTH_DP
        val railGapDp = if (isCompactWidth) COMPACT_RAIL_GAP_DP else RAIL_GAP_DP
        val rowGapDp = when {
            isTall -> TALL_ROW_GAP_DP
            isCompactHeight -> COMPACT_ROW_GAP_DP
            else -> ROW_GAP_DP
        }
        val iconRainGapDp = when {
            isTall -> TALL_ICON_RAIN_GAP_DP
            isCompactHeight -> 0
            else -> ICON_RAIN_GAP_DP
        }
        val desiredDayDp = when {
            isTall -> TALL_DAY_FONT_DP
            isCompactWidth || isCompactHeight -> DAY_COMPACT_FONT_DP
            else -> DAY_FONT_DP
        }
        val weatherIconDp = when {
            isTall -> TALL_WEATHER_ICON_DP
            isCompactHeight -> COMPACT_WEATHER_ICON_DP
            else -> WEATHER_ICON_DP
        }
        val rainBaseDp = if (isTall) TALL_RAIN_FONT_DP else RAIN_FONT_DP
        val railCityFontDp = if (isTall) TALL_RAIL_CITY_FONT_DP else RAIL_CITY_FONT_DP

        // Derive Today pill horizontal padding from column slack so wide widgets get sleek 7dp pills
        // without ever shrinking day headings below their target size or clipping "Wed"
        val colWidthDp = ((widthDp - cardPadDp * 2f - railWidthDp - railGapDp) / 7f).coerceAtLeast(16f)
        val maxPillPad = if (isTall) TALL_DAY_PILL_HORIZ_PAD_DP else DAY_PILL_HORIZ_PAD_DP
        val dayPillHorizPadDp = if (isCompactWidth) {
            COMPACT_DAY_PILL_HORIZ_PAD_DP
        } else {
            ((colWidthDp - desiredDayDp * effectiveFontScale * 2.2f) * 0.5f)
                .toInt()
                .coerceIn(COMPACT_DAY_PILL_HORIZ_PAD_DP, maxPillPad)
        }
        val maxDayRenderedDp = ((colWidthDp - dayPillHorizPadDp * 2f) / 2.2f).coerceAtLeast(8f)
        val dayRenderedDp = min(desiredDayDp * effectiveFontScale, maxDayRenderedDp)

        val curveTopGapDp = if (isTall) TALL_CURVE_TOP_GAP_DP else CURVE_TOP_GAP_DP

        return WidgetLayoutMetrics(
            isTall = isTall,
            cardPadDp = cardPadDp,
            railWidthDp = railWidthDp,
            railGapDp = railGapDp,
            rowGapDp = rowGapDp,
            iconRainGapDp = iconRainGapDp,
            curveTopGapDp = curveTopGapDp,
            weatherIconDp = weatherIconDp,
            dayPillHorizPadDp = dayPillHorizPadDp,
            dayRenderedDp = dayRenderedDp,
            dayFontSp = dayRenderedDp / safeFontScale,
            rainBaseDp = rainBaseDp,
            rainFontSp = rainBaseDp * spAdjustment,
            railCityFontDp = railCityFontDp,
            effectiveFontScale = effectiveFontScale
        )
    }

    fun hasVisibleRain(days: List<DailyForecast>): Boolean =
        days.any { it.precipitationProbability >= RAIN_DISPLAY_THRESHOLD_PCT }

    fun rainChanceText(day: DailyForecast): String =
        if (day.precipitationProbability >= RAIN_DISPLAY_THRESHOLD_PCT) {
            "${day.precipitationProbability}%"
        } else {
            " "
        }
}

/**
 * Three white-alpha `ARGB_8888` monochrome curve layers tinted live in Glance/Compose via
 * resource-backed `ColorFilter.tint(...)`:
 * - [onSurfaceLayer]: neutral range band (`7%` alpha) + halo-cleared anchored High & Low digits (`100%` Bold)
 * - [highLayer]: semantic red High curve (`2.2dp`) + Today hollow ring
 * - [lowLayer]: semantic blue Low curve (`2.2dp`) + Today hollow ring
 */
data class CurveLayers(
    val onSurfaceLayer: Bitmap,
    val highLayer: Bitmap,
    val lowLayer: Bitmap
)

/**
 * Pure geometry, font-scaled layout budget, text-fitting, and Binder memory helpers exposed for
 * deterministic JVM unit testing.
 */
object GraphGeometry {
    const val CURVE_LAYER_COUNT = 3

    // API 26-27 inline Binder parcel limit is 1 MB; SizeMode.Exact sends portrait + landscape
    // (2 orientations) in one IPC, so cap combined per-orientation bitmaps <= 256 KB
    // (224 KB for 3 curve layers + 32 KB for vertical city label -> <= 512 KB total).
    const val LEGACY_CURVE_MAX_BYTES = 224 * 1024
    const val LEGACY_LABEL_MAX_BYTES = 32 * 1024

    // API 28+ ashmem RemoteViews transport: 2.0 MiB curve + 128 KiB label = 2.125 MiB/orientation
    // (~4.46 MB across 2 orientations, >1 MB below 720p host ceiling while delivering ~2.5x retina text).
    const val MODERN_CURVE_MAX_BYTES = 2 * 1024 * 1024
    const val MODERN_LABEL_MAX_BYTES = 128 * 1024

    // API 29+ rounded Google Sans Flex day/rain bitmap budgets (+176 KiB/orientation total).
    // API 26-28 keeps Glance Text for day/rain rows (zero extra Binder IPC overhead).
    const val MODERN_DAY_LABEL_MAX_BYTES = 16 * 1024
    const val MODERN_RAIN_ROW_MAX_BYTES = 64 * 1024

    const val TODAY_NODE_RADIUS = 3.2f
    const val TODAY_NODE_STROKE = 2.0f
    const val TIGHT_TODAY_NODE_RADIUS = 2.2f
    const val TIGHT_TODAY_NODE_STROKE = 1.6f
    const val TIGHT_GAP_THRESHOLD_DP = 11f
    const val TIGHT_LABEL_GAP_THRESHOLD_DP = 10f

    const val LABEL_HALO_STROKE_DP = 3.5f
    const val CURVE_STROKE_DP = 2.2f
    const val TEMP_TODAY_FONT_DP = 13.0f
    const val TEMP_DAY_FONT_DP = 12.5f
    const val TEMP_TALL_TODAY_FONT_DP = 13.5f
    const val TEMP_TALL_DAY_FONT_DP = 13.0f
    const val MAX_BITMAP_FONT_SCALE = 1.2f

    // Numeral/degree vertical bounds for Google Sans Flex (glyf ymin=-0.02em..ymax=0.74em)
    const val TEMP_CAP_HEIGHT_FACTOR = 0.76f
    const val TEMP_DESCENT_FACTOR = 0.05f
    const val TODAY_LABEL_OFFSET_DP = 7.5f
    const val HIGH_LABEL_DAY_OFFSET_DP = 6.5f
    const val LOW_LABEL_DAY_OFFSET_DP = 4.5f

    private const val TEXT_LINE_HEIGHT_FACTOR = 1.36f
    private const val RAIN_LINE_HEIGHT_FACTOR = 1.22f

    fun curveMaxBytes(sdkInt: Int = Build.VERSION.SDK_INT): Long =
        if (sdkInt < Build.VERSION_CODES.P) LEGACY_CURVE_MAX_BYTES.toLong() else MODERN_CURVE_MAX_BYTES.toLong()

    fun labelMaxBytes(sdkInt: Int = Build.VERSION.SDK_INT): Long =
        if (sdkInt < Build.VERSION_CODES.P) LEGACY_LABEL_MAX_BYTES.toLong() else MODERN_LABEL_MAX_BYTES.toLong()

    fun dayLabelMaxBytes(sdkInt: Int = Build.VERSION.SDK_INT): Long =
        if (sdkInt >= Build.VERSION_CODES.Q) MODERN_DAY_LABEL_MAX_BYTES.toLong() else 0L

    fun rainRowMaxBytes(sdkInt: Int = Build.VERSION.SDK_INT): Long =
        if (sdkInt >= Build.VERSION_CODES.Q) MODERN_RAIN_ROW_MAX_BYTES.toLong() else 0L

    fun dayLabelHeightDp(layout: WidgetLayoutMetrics): Float =
        layout.dayRenderedDp * TEXT_LINE_HEIGHT_FACTOR

    fun dayRowHeightDp(layout: WidgetLayoutMetrics): Float =
        dayLabelHeightDp(layout) + WidgetTokens.DAY_PILL_VERTICAL_PAD_DP * 2f

    fun rainRowHeightDp(layout: WidgetLayoutMetrics): Float =
        layout.rainBaseDp * layout.effectiveFontScale * RAIN_LINE_HEIGHT_FACTOR

    fun columnCenterX(index: Int, count: Int = 7, width: Float): Float {
        return ((index + 0.5f) / count.coerceAtLeast(1).toFloat()) * width
    }

    /**
     * Estimates the remaining live vertical dp height available to the `defaultWeight()` curve Box
     * inside the right 7-day forecast column using the exact resolved [layout] metrics.
     */
    fun estimateCurveHeightDp(
        widgetHeightDp: Float,
        layout: WidgetLayoutMetrics,
        hasAnyRain: Boolean
    ): Float {
        val dayRowDp = dayRowHeightDp(layout)
        val rainSlotDp = if (hasAnyRain) layout.iconRainGapDp + rainRowHeightDp(layout) else 0f
        val chromeDp = (layout.cardPadDp + layout.paneBottomPadDp).toFloat() +
            dayRowDp +
            layout.rowGapDp +
            layout.weatherIconDp +
            rainSlotDp +
            layout.curveTopGapDp
        return (widgetHeightDp - chromeDp).coerceAtLeast(WidgetTokens.CURVE_MIN_HEIGHT_DP)
    }

    /**
     * Estimates the vertical dp height available to the rotated city label inside the left rail
     * between the top refresh hit target and bottom location pin (matching 1x bottom rail padding).
     */
    fun estimateRailLabelHeightDp(widgetHeightDp: Float, cardPadDp: Float): Float {
        val railInnerHeight = widgetHeightDp - cardPadDp * 2f
        val reserved = WidgetTokens.RAIL_REFRESH_HEIGHT_DP +
            WidgetTokens.RAIL_PIN_SLOT_HEIGHT_DP +
            WidgetTokens.RAIL_VERTICAL_PAD_DP
        return (railInnerHeight - reserved).coerceAtLeast(32f)
    }

    fun highLabelMinY(tempTextPx: Float, haloHalfPx: Float): Float =
        tempTextPx * TEMP_CAP_HEIGHT_FACTOR + haloHalfPx + 1f

    fun lowLabelMaxY(heightPx: Float, tempTextPx: Float, haloHalfPx: Float): Float =
        heightPx - tempTextPx * TEMP_DESCENT_FACTOR - haloHalfPx - 1f

    /**
     * Computes asymmetric top/bottom padding inside the curve bitmap so anchored High/Low digits,
     * halos, and slope-aware lifts never clip top or bottom edges while reserving >= 32% of height
     * for the temperature curves and using 100% of available plot height across all non-zero ranges.
     */
    fun curveVerticalPaddingPx(
        heightPx: Float,
        tempTextPx: Float,
        scale: Float
    ): Pair<Float, Float> {
        val maxPad = heightPx * 0.34f
        val minPad = (TODAY_NODE_RADIUS + TODAY_NODE_STROKE + 1f) * scale
        val haloHalf = (LABEL_HALO_STROKE_DP * 0.5f) * scale
        val topNeed = highLabelMinY(tempTextPx, haloHalf) + TODAY_LABEL_OFFSET_DP * scale
        val bottomNeed = (heightPx - lowLabelMaxY(heightPx, tempTextPx, haloHalf)) +
            tempTextPx * TEMP_CAP_HEIGHT_FACTOR +
            TODAY_LABEL_OFFSET_DP * scale
        val topPad = topNeed.coerceIn(minPad, max(minPad, maxPad))
        val bottomPad = bottomNeed.coerceIn(minPad, max(minPad, maxPad))
        return topPad to bottomPad
    }

    /**
     * Maps a temperature value to a strictly true-scale Y pixel coordinate within `[topPad, height - bottomPad]`.
     * Flat temperature weeks (`maxVal == minVal`) center vertically so High/Low labels retain symmetric room.
     */
    fun temperatureToY(
        value: Float,
        minVal: Float,
        maxVal: Float,
        topPad: Float,
        bottomPad: Float,
        height: Float
    ): Float {
        val plotHeight = (height - topPad - bottomPad).coerceAtLeast(1f)
        val range = maxVal - minVal
        if (range < 1e-4f) {
            return topPad + plotHeight * 0.5f
        }
        val normalized = ((maxVal - value) / range).coerceIn(0f, 1f)
        return topPad + normalized * plotHeight
    }

    /**
     * Returns `(radiusPx, strokePx)` for Today's hollow dots, shrinking smoothly on tight diurnal
     * swings (`< 11dp`) so High and Low rings never fuse.
     */
    fun todayDotMetrics(diurnalGapPx: Float, scale: Float): Pair<Float, Float> {
        return if (diurnalGapPx < TIGHT_GAP_THRESHOLD_DP * scale) {
            (TIGHT_TODAY_NODE_RADIUS * scale) to (TIGHT_TODAY_NODE_STROKE * scale)
        } else {
            (TODAY_NODE_RADIUS * scale) to (TODAY_NODE_STROKE * scale)
        }
    }

    /**
     * Slope-aware vertical lift pushing anchored digits clear of steep adjacent curve segments.
     */
    fun slopeLiftPx(points: List<GraphPoint>, index: Int, isHigh: Boolean, scale: Float): Float {
        var push = 0f
        val threshold = 8f * scale
        val maxLift = 3.5f * scale
        if (index > 0) {
            val dy = points[index - 1].y - points[index].y
            if (isHigh && dy < -threshold) push = max(push, min(maxLift, abs(dy) * 0.14f))
            if (!isHigh && dy > threshold) push = max(push, min(maxLift, abs(dy) * 0.14f))
        }
        if (index < points.lastIndex) {
            val dy = points[index + 1].y - points[index].y
            if (isHigh && dy < -threshold) push = max(push, min(maxLift, abs(dy) * 0.14f))
            if (!isHigh && dy > threshold) push = max(push, min(maxLift, abs(dy) * 0.14f))
        }
        return push
    }

    /**
     * Symmetric outward push applied to High/Low labels on tight diurnal swings (`< 10dp`) without
     * altering true-scale curve vertex positions.
     */
    fun tightSwingLabelPushPx(diurnalGapPx: Float, scale: Float): Float {
        val threshold = TIGHT_LABEL_GAP_THRESHOLD_DP * scale
        return if (diurnalGapPx < threshold) (threshold - diurnalGapPx) * 0.45f else 0f
    }

    /**
     * Clamps a centered text label's X coordinate so neither glyph nor halo clips at left/right edges.
     */
    fun clampLabelX(centerX: Float, halfTextWidth: Float, haloHalfPx: Float, width: Float): Float {
        val margin = halfTextWidth + haloHalfPx + 1f
        return if (margin * 2f >= width) {
            width * 0.5f
        } else {
            centerX.coerceIn(margin, width - margin)
        }
    }

    /**
     * Ellipsizes only [label] when `label + suffix` exceeds [maxWidthPx] so a quiet stale suffix
     * (e.g., `" · 2h"`) remains visible even on compact widget heights.
     */
    fun ellipsizePreservingSuffix(
        label: String,
        suffix: String,
        maxWidthPx: Float,
        measureWidth: (String) -> Float
    ): String {
        val full = label + suffix
        if (maxWidthPx <= 0f || measureWidth(full) <= maxWidthPx) return full

        val ellipsis = "…"
        if (suffix.isNotEmpty() && measureWidth(ellipsis + suffix) > maxWidthPx) {
            var lo = 0
            var hi = suffix.length
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                if (measureWidth(suffix.substring(0, mid) + ellipsis) <= maxWidthPx) {
                    lo = mid
                } else {
                    hi = mid - 1
                }
            }
            return if (lo > 0) suffix.substring(0, lo).trimEnd() + ellipsis else ""
        }

        var lo = 0
        var hi = label.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            val candidate = label.substring(0, mid).trimEnd() + ellipsis + suffix
            if (measureWidth(candidate) <= maxWidthPx) {
                lo = mid
            } else {
                hi = mid - 1
            }
        }
        val prefix = label.substring(0, lo).trimEnd()
        return if (prefix.isNotEmpty()) "$prefix$ellipsis$suffix" else "$ellipsis$suffix"
    }

    /**
     * Single SSOT bitmap dimension cap shared by curve layers and vertical rail labels.
     * Preserves aspect ratio while unconditionally enforcing `layerCount * w * h * 4L <= maxTotalBytes`.
     */
    fun constrainedBitmapSize(
        requestedWidthPx: Int,
        requestedHeightPx: Int,
        layerCount: Int,
        maxTotalBytes: Long,
        minWidthPx: Int,
        minHeightPx: Int
    ): Pair<Int, Int> {
        val layers = layerCount.coerceAtLeast(1).toLong()
        val maxPixelsPerLayer = (maxTotalBytes / (layers * 4L)).coerceAtLeast(1L)

        var w = requestedWidthPx.coerceAtLeast(minWidthPx)
        var h = requestedHeightPx.coerceAtLeast(minHeightPx)

        if (w.toLong() * h.toLong() > maxPixelsPerLayer) {
            val scale = sqrt(maxPixelsPerLayer.toDouble() / (w.toDouble() * h.toDouble()))
            w = (w * scale).toInt().coerceAtLeast(minWidthPx)
            h = (h * scale).toInt().coerceAtLeast(minHeightPx)
            if (w.toLong() * h.toLong() > maxPixelsPerLayer) {
                if (w >= h) {
                    w = (maxPixelsPerLayer / h.toLong()).toInt().coerceAtLeast(1)
                } else {
                    h = (maxPixelsPerLayer / w.toLong()).toInt().coerceAtLeast(1)
                }
            }
        }
        return w to h
    }

    /**
     * Fritsch-Carlson monotone cubic Hermite interpolation to cubic Bezier segments.
     * Curves strictly remain inside local extrema with zero overshoot.
     */
    fun monotoneCubicSegments(points: List<GraphPoint>): List<CubicSegment> {
        val n = points.size
        if (n < 2) return emptyList()

        val dx = FloatArray(n - 1) { i -> (points[i + 1].x - points[i].x).coerceAtLeast(0.001f) }
        val dy = FloatArray(n - 1) { i -> points[i + 1].y - points[i].y }
        val secant = FloatArray(n - 1) { i -> dy[i] / dx[i] }

        val tangent = FloatArray(n)
        tangent[0] = secant[0]
        tangent[n - 1] = secant[n - 2]
        for (i in 1 until n - 1) {
            tangent[i] = if (secant[i - 1] * secant[i] <= 0f) {
                0f
            } else {
                (secant[i - 1] + secant[i]) * 0.5f
            }
        }

        for (i in 0 until n - 1) {
            if (abs(secant[i]) < 1e-6f) {
                tangent[i] = 0f
                tangent[i + 1] = 0f
            } else {
                val alpha = tangent[i] / secant[i]
                val beta = tangent[i + 1] / secant[i]
                val sumSq = alpha * alpha + beta * beta
                if (sumSq > 9f) {
                    val tau = 3f / sqrt(sumSq)
                    tangent[i] = tau * alpha * secant[i]
                    tangent[i + 1] = tau * beta * secant[i]
                } else if (sign(alpha) < 0f || sign(beta) < 0f) {
                    tangent[i] = 0f
                    tangent[i + 1] = 0f
                }
            }
        }

        return buildList(n - 1) {
            for (i in 0 until n - 1) {
                val h = dx[i]
                val p1 = points[i]
                val p2 = points[i + 1]
                add(
                    CubicSegment(
                        c1x = p1.x + h / 3f,
                        c1y = p1.y + (tangent[i] * h) / 3f,
                        c2x = p2.x - h / 3f,
                        c2y = p2.y - (tangent[i + 1] * h) / 3f,
                        endX = p2.x,
                        endY = p2.y
                    )
                )
            }
        }
    }

    data class GraphPoint(
        val x: Float,
        val y: Float
    )

    data class CubicSegment(
        val c1x: Float,
        val c1y: Float,
        val c2x: Float,
        val c2y: Float,
        val endX: Float,
        val endY: Float
    )
}

/**
 * Renders live-tintable monochrome `ARGB_8888` bitmaps for the 3-layer anchored temperature curve
 * graph and the rotated `-90°` left-rail city label.
 */
object ForecastGraphRenderer {

    private data class AnchoredLabel(
        val text: String,
        val x: Float,
        val baselineY: Float,
        val textSizePx: Float
    )

    private data class TypefaceKey(val weight: Int, val roundness: Int)

    private val cachedTypefaces = ConcurrentHashMap<TypefaceKey, Typeface>()

    private fun resolveTypeface(
        context: Context,
        weight: Int,
        roundness: Int,
        fallbackFamily: String,
        fallbackStyle: Int
    ): Typeface {
        val key = TypefaceKey(weight, roundness)
        cachedTypefaces[key]?.let { return it }
        val resources = context.applicationContext?.resources ?: context.resources
        val resolved = runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                    val font = Font.Builder(resources, R.font.google_sans_flex)
                        .setWeight(weight)
                        .setFontVariationSettings("'wght' $weight, 'ROND' $roundness")
                        .build()
                    val family = FontFamily.Builder(font).build()
                    Typeface.CustomFallbackBuilder(family)
                        .setSystemFallback("sans-serif")
                        .build()
                }

                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                    Typeface.create(resources.getFont(R.font.google_sans_flex), weight, false)
                }

                else -> null
            }
        }.onFailure { error ->
            Log.w(
                "ForecastGraphRenderer",
                "Failed to load google_sans_flex (wght=$weight, ROND=$roundness)",
                error
            )
        }.getOrNull() ?: return Typeface.create(fallbackFamily, fallbackStyle)
        cachedTypefaces.putIfAbsent(key, resolved)
        return resolved
    }

    data class DayLabelBitmap(
        val bitmap: Bitmap,
        val widthDp: Float
    )

    private fun createFlexTextPaint(
        context: Context,
        weight: Int,
        roundness: Int,
        fallbackFamily: String,
        fallbackStyle: Int,
        tabularDigits: Boolean = false
    ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = resolveTypeface(
            context = context,
            weight = weight,
            roundness = roundness,
            fallbackFamily = fallbackFamily,
            fallbackStyle = fallbackStyle
        )
        fontVariationSettings = "'wght' $weight, 'ROND' $roundness"
        if (tabularDigits) fontFeatureSettings = "tnum"
        textAlign = Paint.Align.CENTER
    }

    private fun renderCenteredBitmapText(
        canvas: Canvas,
        text: String,
        centerX: Float,
        heightPx: Float,
        paint: TextPaint
    ) {
        val fm = paint.fontMetrics
        val baselineY = heightPx * 0.5f - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(text, centerX, baselineY, paint)
    }

    fun renderDayLabelBitmap(
        text: String,
        fontDp: Float,
        heightDp: Float,
        density: Float,
        context: Context
    ): DayLabelBitmap {
        val paint = createFlexTextPaint(
            context = context,
            weight = 700,
            roundness = 100,
            fallbackFamily = "sans-serif",
            fallbackStyle = Typeface.BOLD
        ).apply {
            color = Color.WHITE
            textSize = fontDp
        }
        val textWidthDp = (paint.measureText(text) + 2f).coerceAtLeast(fontDp)
        val (safeW, safeH) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = (textWidthDp * density).toInt(),
            requestedHeightPx = (heightDp * density).toInt(),
            layerCount = 1,
            maxTotalBytes = GraphGeometry.MODERN_DAY_LABEL_MAX_BYTES.toLong(),
            minWidthPx = 16,
            minHeightPx = 16
        )
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val scale = safeH.toFloat() / heightDp.coerceAtLeast(1f)
        paint.textSize = fontDp * scale
        renderCenteredBitmapText(
            canvas = Canvas(bitmap),
            text = text,
            centerX = safeW * 0.5f,
            heightPx = safeH.toFloat(),
            paint = paint
        )
        return DayLabelBitmap(
            bitmap = bitmap,
            widthDp = textWidthDp
        )
    }

    fun renderRainRowBitmap(
        days: List<DailyForecast>,
        targetWidthPx: Int,
        targetHeightPx: Int,
        rowWidthDp: Float,
        rainFontDp: Float,
        effectiveFontScale: Float,
        context: Context
    ): Bitmap {
        val (safeW, safeH) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = targetWidthPx,
            requestedHeightPx = targetHeightPx,
            layerCount = 1,
            maxTotalBytes = GraphGeometry.MODERN_RAIN_ROW_MAX_BYTES.toLong(),
            minWidthPx = 120,
            minHeightPx = 16
        )
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val slice = days.take(7)
        if (slice.isEmpty()) return bitmap

        val scale = (safeW.toFloat() / rowWidthDp.coerceAtLeast(140f)).coerceAtLeast(0.55f)
        val safeFontScale = effectiveFontScale.coerceIn(0.85f, GraphGeometry.MAX_BITMAP_FONT_SCALE)
        val paint = createFlexTextPaint(
            context = context,
            weight = 500,
            roundness = 50,
            fallbackFamily = "sans-serif-medium",
            fallbackStyle = Typeface.NORMAL,
            tabularDigits = true
        ).apply {
            color = Color.WHITE
            textSize = rainFontDp * scale * safeFontScale
        }
        val canvas = Canvas(bitmap)
        slice.forEachIndexed { index, day ->
            val label = WidgetTokens.rainChanceText(day)
            if (label.isNotBlank()) {
                renderCenteredBitmapText(
                    canvas = canvas,
                    text = label,
                    centerX = GraphGeometry.columnCenterX(index, slice.size, safeW.toFloat()),
                    heightPx = safeH.toFloat(),
                    paint = paint
                )
            }
        }
        return bitmap
    }

    fun renderCurveLayers(
        days: List<DailyForecast>,
        unit: TemperatureUnit,
        targetWidthPx: Int,
        targetHeightPx: Int,
        curveWidthDp: Float,
        effectiveFontScale: Float = 1f,
        isTall: Boolean = false,
        today: LocalDate = LocalDate.now(),
        context: Context
    ): CurveLayers {
        val (safeW, safeH) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = targetWidthPx,
            requestedHeightPx = targetHeightPx,
            layerCount = GraphGeometry.CURVE_LAYER_COUNT,
            maxTotalBytes = GraphGeometry.curveMaxBytes(),
            minWidthPx = 120,
            minHeightPx = 36
        )
        val onSurfaceBitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val highBitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val lowBitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)

        val slice = days.take(7)
        if (slice.isEmpty()) return CurveLayers(onSurfaceBitmap, highBitmap, lowBitmap)

        val width = safeW.toFloat()
        val height = safeH.toFloat()
        val scale = (width / curveWidthDp.coerceAtLeast(140f)).coerceAtLeast(0.55f)
        val safeFontScale = effectiveFontScale.coerceIn(0.85f, GraphGeometry.MAX_BITMAP_FONT_SCALE)

        val count = slice.size
        val colWidth = width / count.toFloat()
        val colXs = FloatArray(count) { i -> GraphGeometry.columnCenterX(i, count, width) }

        val todayFontDp = if (isTall) GraphGeometry.TEMP_TALL_TODAY_FONT_DP else GraphGeometry.TEMP_TODAY_FONT_DP
        val dayFontDp = if (isTall) GraphGeometry.TEMP_TALL_DAY_FONT_DP else GraphGeometry.TEMP_DAY_FONT_DP
        val tempTodaySizePx = min(todayFontDp * scale * safeFontScale, colWidth * 0.44f)
        val tempDaySizePx = min(dayFontDp * scale * safeFontScale, colWidth * 0.42f)

        val maxTempC = slice.maxOf { it.highCelsius }.toFloat()
        val minTempC = slice.minOf { it.lowCelsius }.toFloat()

        val (topPad, bottomPad) = GraphGeometry.curveVerticalPaddingPx(
            heightPx = height,
            tempTextPx = tempTodaySizePx,
            scale = scale
        )

        val highPoints = List(count) { i ->
            GraphGeometry.GraphPoint(
                colXs[i],
                GraphGeometry.temperatureToY(slice[i].highCelsius.toFloat(), minTempC, maxTempC, topPad, bottomPad, height)
            )
        }
        val lowPoints = List(count) { i ->
            GraphGeometry.GraphPoint(
                colXs[i],
                GraphGeometry.temperatureToY(slice[i].lowCelsius.toFloat(), minTempC, maxTempC, topPad, bottomPad, height)
            )
        }

        val highSegs = GraphGeometry.monotoneCubicSegments(highPoints)
        val lowSegs = GraphGeometry.monotoneCubicSegments(lowPoints)
        val highPath = buildMonotonePath(highPoints, highSegs)
        val lowPath = buildMonotonePath(lowPoints, lowSegs)
        val bandPath = Path(highPath).apply {
            lineTo(lowPoints.last().x, lowPoints.last().y)
            for (i in lowSegs.lastIndex downTo 0) {
                val seg = lowSegs[i]
                val prev = lowPoints[i]
                cubicTo(seg.c2x, seg.c2y, seg.c1x, seg.c1y, prev.x, prev.y)
            }
            close()
        }

        val todayIndex = slice.indexOfFirst { it.isToday(today) }.takeIf { it >= 0 }
        val haloStrokePx = GraphGeometry.LABEL_HALO_STROKE_DP * scale
        val haloHalfPx = haloStrokePx * 0.5f

        val measurePaint = createFlexTextPaint(
            context = context,
            weight = 700,
            roundness = 50,
            fallbackFamily = "sans-serif",
            fallbackStyle = Typeface.BOLD,
            tabularDigits = true
        )

        val labels = buildList(count * 2) {
            for (i in slice.indices) {
                val isToday = i == todayIndex
                val tempSize = if (isToday) tempTodaySizePx else tempDaySizePx
                measurePaint.textSize = tempSize
                val diurnalGap = lowPoints[i].y - highPoints[i].y
                val tightPush = GraphGeometry.tightSwingLabelPushPx(diurnalGap, scale)

                val hText = "${unit.format(slice[i].highCelsius)}°"
                val hHalfW = measurePaint.measureText(hText) * 0.5f
                val hBaseOffset = (if (isToday) GraphGeometry.TODAY_LABEL_OFFSET_DP else GraphGeometry.HIGH_LABEL_DAY_OFFSET_DP) * scale
                val hLift = GraphGeometry.slopeLiftPx(highPoints, i, isHigh = true, scale = scale)
                val hMinY = GraphGeometry.highLabelMinY(tempSize, haloHalfPx)
                val hY = (highPoints[i].y - hBaseOffset - hLift - tightPush).coerceAtLeast(hMinY)
                add(
                    AnchoredLabel(
                        text = hText,
                        x = GraphGeometry.clampLabelX(highPoints[i].x, hHalfW, haloHalfPx, width),
                        baselineY = hY,
                        textSizePx = tempSize
                    )
                )

                val lText = "${unit.format(slice[i].lowCelsius)}°"
                val lHalfW = measurePaint.measureText(lText) * 0.5f
                val lCapHeight = tempSize * GraphGeometry.TEMP_CAP_HEIGHT_FACTOR
                val lBaseOffset = lCapHeight + (if (isToday) GraphGeometry.TODAY_LABEL_OFFSET_DP else GraphGeometry.LOW_LABEL_DAY_OFFSET_DP) * scale
                val lLift = GraphGeometry.slopeLiftPx(lowPoints, i, isHigh = false, scale = scale)
                val lMaxY = GraphGeometry.lowLabelMaxY(height, tempSize, haloHalfPx)
                val lY = (lowPoints[i].y + lBaseOffset + lLift + tightPush).coerceAtMost(lMaxY)
                add(
                    AnchoredLabel(
                        text = lText,
                        x = GraphGeometry.clampLabelX(lowPoints[i].x, lHalfW, haloHalfPx, width),
                        baselineY = lY,
                        textSizePx = tempSize
                    )
                )
            }
        }

        val clearFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        val haloClearPaint = createFlexTextPaint(
            context = context,
            weight = 700,
            roundness = 50,
            fallbackFamily = "sans-serif",
            fallbackStyle = Typeface.BOLD,
            tabularDigits = true
        ).apply {
            style = Paint.Style.FILL_AND_STROKE
            strokeWidth = haloStrokePx
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }

        val onSurfaceCanvas = Canvas(onSurfaceBitmap)
        val highCanvas = Canvas(highBitmap)
        val lowCanvas = Canvas(lowBitmap)
        val allCanvases = arrayOf(onSurfaceCanvas, highCanvas, lowCanvas)

        // 1. Draw neutral range band (onSurface @ 8%) + equal-weight 2.2dp High/Low curves
        val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = whiteWithAlpha(0.08f)
        }
        onSurfaceCanvas.drawPath(bandPath, bandPaint)

        val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = GraphGeometry.CURVE_STROKE_DP * scale
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }
        highCanvas.drawPath(highPath, curvePaint)
        lowCanvas.drawPath(lowPath, curvePaint)

        // 2. Clear Today's hollow dot interiors across all 3 layers, then stroke rings cleanly
        if (todayIndex != null) {
            val todayHigh = highPoints[todayIndex]
            val todayLow = lowPoints[todayIndex]
            val (todayR, todayStroke) = GraphGeometry.todayDotMetrics(todayLow.y - todayHigh.y, scale)

            for (canvas in allCanvases) {
                canvas.drawCircle(todayHigh.x, todayHigh.y, todayR, clearFillPaint)
                canvas.drawCircle(todayLow.x, todayLow.y, todayR, clearFillPaint)
            }

            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = todayStroke
                color = Color.WHITE
            }
            highCanvas.drawCircle(todayHigh.x, todayHigh.y, todayR, ringPaint)
            lowCanvas.drawCircle(todayLow.x, todayLow.y, todayR, ringPaint)
        }

        // 3. Clear full glyph interiors + 3.5dp halos across all 3 layers AFTER rings so anchored
        //    digits stay legible even when Today's ring sits close on compact heights.
        for (label in labels) {
            haloClearPaint.textSize = label.textSizePx
            for (canvas in allCanvases) {
                canvas.drawText(label.text, label.x, label.baselineY, haloClearPaint)
            }
        }

        // 4. Draw equal-prominence Bold 100% alpha High & Low digits on onSurfaceLayer
        val labelPaint = createFlexTextPaint(
            context = context,
            weight = 700,
            roundness = 50,
            fallbackFamily = "sans-serif",
            fallbackStyle = Typeface.BOLD,
            tabularDigits = true
        ).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        for (label in labels) {
            labelPaint.textSize = label.textSizePx
            onSurfaceCanvas.drawText(label.text, label.x, label.baselineY, labelPaint)
        }

        return CurveLayers(
            onSurfaceLayer = onSurfaceBitmap,
            highLayer = highBitmap,
            lowLayer = lowBitmap
        )
    }

    /**
     * Renders a compact white-alpha `-90°` rotated bottom-to-top city label for the left tonal
     * rail, preserving [staleSuffix] (e.g., `" · 2h"`) by ellipsizing only [locationLabel].
     */
    fun renderVerticalLabelBitmap(
        locationLabel: String,
        staleSuffix: String,
        targetWidthPx: Int,
        targetHeightPx: Int,
        labelWidthDp: Float,
        cityFontDp: Float = WidgetTokens.RAIL_CITY_FONT_DP,
        effectiveFontScale: Float = 1f,
        context: Context
    ): Bitmap {
        val (safeW, safeH) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = targetWidthPx,
            requestedHeightPx = targetHeightPx,
            layerCount = 1,
            maxTotalBytes = GraphGeometry.labelMaxBytes(),
            minWidthPx = 16,
            minHeightPx = 32
        )
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        if (locationLabel.isBlank() && staleSuffix.isBlank()) return bitmap

        val scale = (safeW.toFloat() / labelWidthDp.coerceAtLeast(16f)).coerceAtLeast(0.6f)
        val safeFontScale = effectiveFontScale.coerceIn(0.85f, GraphGeometry.MAX_BITMAP_FONT_SCALE)
        val textSizePx = min(
            cityFontDp * scale * safeFontScale,
            safeW * 0.62f
        )

        val textPaint = createFlexTextPaint(
            context = context,
            weight = 500,
            roundness = 100,
            fallbackFamily = "sans-serif-medium",
            fallbackStyle = Typeface.NORMAL
        ).apply {
            color = Color.WHITE
            textSize = textSizePx
            letterSpacing = -0.01f
        }

        val availLengthPx = (safeH - 4f * scale).coerceAtLeast(8f)
        val fitted = GraphGeometry.ellipsizePreservingSuffix(
            label = locationLabel,
            suffix = staleSuffix,
            maxWidthPx = availLengthPx,
            measureWidth = textPaint::measureText
        )

        val canvas = Canvas(bitmap)
        canvas.save()
        canvas.translate(safeW * 0.5f, safeH * 0.5f)
        canvas.rotate(-90f)
        val fm = textPaint.fontMetrics
        val baselineY = -(fm.ascent + fm.descent) * 0.5f
        canvas.drawText(fitted, 0f, baselineY, textPaint)
        canvas.restore()

        return bitmap
    }

    private fun whiteWithAlpha(alphaFraction: Float): Int {
        val alpha = (alphaFraction.coerceIn(0f, 1f) * 255f).toInt()
        return (alpha shl 24) or 0x00FFFFFF
    }

    private fun buildMonotonePath(
        points: List<GraphGeometry.GraphPoint>,
        segments: List<GraphGeometry.CubicSegment>
    ): Path {
        val path = Path()
        if (points.isEmpty()) return path
        path.moveTo(points.first().x, points.first().y)
        for (seg in segments) {
            path.cubicTo(seg.c1x, seg.c1y, seg.c2x, seg.c2y, seg.endX, seg.endY)
        }
        return path
    }
}
