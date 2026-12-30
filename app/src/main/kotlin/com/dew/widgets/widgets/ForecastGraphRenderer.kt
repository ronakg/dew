package com.dew.widgets.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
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
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Rain visualization tier resolved deterministically from widget dimensions, font scale,
 * API level, and active forecast precipitation probabilities.
 */
enum class RainDisplayMode {
    NONE,
    TEXT,
    BAR_GRAPH
}

/**
 * Resolved responsive layout metrics shared 1:1 between Glance (`SevenDayWeatherWidget`),
 * Compose (`WidgetPreviewCard`), and bitmap geometry calculations.
 */
data class WidgetLayoutMetrics(
    val isTall: Boolean,
    val isSpacious: Boolean,
    val useTopBar: Boolean,
    val showDates: Boolean,
    val dayCount: Int,
    val rainMode: RainDisplayMode,
    val cardPadDp: Int,
    val topBarHeightDp: Int,
    val topBarGapDp: Int,
    val railWidthDp: Int,
    val railGapDp: Int,
    val railRefreshHeightDp: Int,
    val railPinSlotHeightDp: Int,
    val railRefreshIconDp: Int,
    val railPinIconDp: Int,
    val railLabelHeightDp: Float,
    val paneWidthDp: Float,
    val curveHeightDp: Float,
    val rowGapDp: Int,
    val iconRainGapDp: Int,
    val curveTopGapDp: Int,
    val weatherIconDp: Int,
    val dayPillHorizPadDp: Int,
    val dayRenderedDp: Float,
    val dayRowHeightDp: Float,
    val dateRenderedDp: Float,
    val dateRowHeightDp: Float,
    val rainRenderedDp: Float,
    val rainRowHeightDp: Float,
    val rainGraphHeightDp: Float,
    val railCityFontDp: Float,
    val topBarCityFontDp: Float,
    val statusFontSp: Float,
    val safeFontScale: Float,
    val effectiveFontScale: Float
) {
    val paneBottomPadDp: Int
        get() = WidgetTokens.paneBottomPadDp(useTopBar = useTopBar, cardPadDp = cardPadDp)

    val dayLabelHeightDp: Float
        get() = dayRenderedDp * GraphGeometry.TEXT_LINE_HEIGHT_FACTOR

    val dayFontSp: Float
        get() = dayRenderedDp / safeFontScale

    val dateFontSp: Float
        get() = dateRenderedDp / safeFontScale

    val rainFontSp: Float
        get() = rainRenderedDp / safeFontScale

    val topBarCityFontSp: Float
        get() = topBarCityFontDp / safeFontScale

    val railLabelWidthDp: Float
        get() = if (useTopBar) {
            0f
        } else {
            (railWidthDp - WidgetTokens.RAIL_LABEL_HORIZONTAL_PAD_DP * 2f).coerceAtLeast(16f)
        }

    val topBarLabelWidthDp: Float
        get() = if (!useTopBar) {
            0f
        } else {
            (paneWidthDp -
                WidgetTokens.TOP_BAR_HORIZ_PAD_DP * 2f -
                WidgetTokens.TOP_BAR_PIN_SLOT_WIDTH_DP -
                WidgetTokens.TOP_BAR_REFRESH_SLOT_WIDTH_DP -
                WidgetTokens.TOP_BAR_ITEM_GAP_DP * 2f).coerceAtLeast(48f)
        }
}

/**
 * Unified per-size-bucket bitmap byte ceilings keeping total RemoteViews IPC strictly within
 * platform Binder/ashmem budgets across 1..6 size buckets (phones, tablets, foldables).
 */
data class BitmapBudget(
    val curveMaxBytes: Long,
    val locationLabelMaxBytes: Long,
    val dayLabelMaxBytes: Long,
    val dateRowMaxBytes: Long,
    val rainRowMaxBytes: Long,
    val rainGraphMaxBytes: Long
)

/**
 * Single source of truth for widget layout dimensions, concentric radii, typography sizes,
 * responsive breakpoints, and rain-display rules shared across Glance and Compose.
 */
object WidgetTokens {
    const val CARD_CORNER_DP = 28
    const val RAIL_CORNER_DP = 16
    const val CARD_PADDING_DP = 12
    const val COMPACT_PADDING_DP = 8
    const val SPACIOUS_PADDING_DP = 14
    const val PANE_BOTTOM_OFFSET_DP = 6

    const val RAIL_WIDTH_DP = 32
    const val COMPACT_RAIL_WIDTH_DP = 30
    const val TALL_RAIL_WIDTH_DP = 36
    const val SPACIOUS_RAIL_WIDTH_DP = 40
    const val RAIL_GAP_DP = 8
    const val COMPACT_RAIL_GAP_DP = 6
    const val SPACIOUS_RAIL_GAP_DP = 10
    const val RAIL_REFRESH_HEIGHT_DP = 40
    const val COMPACT_RAIL_REFRESH_HEIGHT_DP = 30
    const val RAIL_PIN_SLOT_HEIGHT_DP = 22
    const val COMPACT_RAIL_PIN_SLOT_HEIGHT_DP = 18
    const val RAIL_VERTICAL_PAD_DP = 4
    const val RAIL_LABEL_HORIZONTAL_PAD_DP = 4

    const val TOP_BAR_HEIGHT_DP = 30
    const val SPACIOUS_TOP_BAR_HEIGHT_DP = 34
    const val TOP_BAR_GAP_DP = 8
    const val SPACIOUS_TOP_BAR_GAP_DP = 10
    const val TOP_BAR_HORIZ_PAD_DP = 10
    const val TOP_BAR_PIN_SLOT_WIDTH_DP = 20
    const val TOP_BAR_REFRESH_SLOT_WIDTH_DP = 32
    const val TOP_BAR_ITEM_GAP_DP = 4

    const val DAY_PILL_HORIZ_PAD_DP = 5
    const val TALL_DAY_PILL_HORIZ_PAD_DP = 7
    const val SPACIOUS_DAY_PILL_HORIZ_PAD_DP = 8
    const val COMPACT_DAY_PILL_HORIZ_PAD_DP = 2
    const val DAY_PILL_VERTICAL_PAD_DP = 1

    const val ROW_GAP_DP = 7
    const val TALL_ROW_GAP_DP = 10
    const val COMPACT_ROW_GAP_DP = 2
    const val ICON_RAIN_GAP_DP = 5
    const val TALL_ICON_RAIN_GAP_DP = 6
    const val CURVE_TOP_GAP_DP = 3
    const val TALL_CURVE_TOP_GAP_DP = 4
    const val SPACIOUS_CURVE_TOP_GAP_DP = 6

    const val REFRESH_ICON_DP = 16
    const val COMPACT_REFRESH_ICON_DP = 14
    const val PIN_ICON_DP = 13
    const val COMPACT_PIN_ICON_DP = 12
    const val WEATHER_ICON_DP = 20
    const val TALL_WEATHER_ICON_DP = 24
    const val SPACIOUS_WEATHER_ICON_DP = 28
    const val COMPACT_WEATHER_ICON_DP = 18

    const val COMPACT_HEIGHT_BREAKPOINT_DP = 155f
    const val TALL_HEIGHT_BREAKPOINT_DP = 195f
    const val DATE_HEIGHT_BREAKPOINT_DP = 240f
    const val TOP_BAR_HEIGHT_BREAKPOINT_DP = 240f
    const val SPACIOUS_HEIGHT_BREAKPOINT_DP = 280f
    const val RAIN_GRAPH_HEIGHT_BREAKPOINT_DP = 310f
    const val COMPACT_WIDTH_BREAKPOINT_DP = 315f
    const val STANDARD_FONT_SCALE_HEIGHT_DP = 175f

    const val PREVIEW_CARD_HEIGHT_DP = 204
    const val CURVE_MIN_HEIGHT_DP = 36f
    const val CURVE_FLOOR_WITH_RAIN_GRAPH_DP = 92f
    const val CURVE_FLOOR_WITH_TOP_BAR_DP = 110f
    const val RAIN_GRAPH_HEIGHT_DP = 50f
    const val SPACIOUS_RAIN_GRAPH_HEIGHT_DP = 56f
    const val RAIN_DISPLAY_THRESHOLD_PCT = 10

    const val DAY_FONT_DP = 13f
    const val TALL_DAY_FONT_DP = 14f
    const val SPACIOUS_DAY_FONT_DP = 14.5f
    const val DAY_COMPACT_FONT_DP = 11.5f
    const val DATE_FONT_DP = 10.5f
    const val SPACIOUS_DATE_FONT_DP = 11f
    const val RAIN_FONT_DP = 11f
    const val TALL_RAIN_FONT_DP = 12f
    const val STATUS_FONT_SP = 12f
    const val RAIL_CITY_FONT_DP = 11.5f
    const val TALL_RAIL_CITY_FONT_DP = 12.5f
    const val SPACIOUS_RAIL_CITY_FONT_DP = 13f
    const val TOP_BAR_CITY_FONT_DP = 12.5f
    const val SPACIOUS_TOP_BAR_CITY_FONT_DP = 13.5f

    fun paneBottomPadDp(useTopBar: Boolean, cardPadDp: Int): Int =
        if (useTopBar) cardPadDp else (cardPadDp - PANE_BOTTOM_OFFSET_DP).coerceAtLeast(2)

    fun resolveLayout(
        widthDp: Float,
        heightDp: Float,
        fontScale: Float,
        days: List<DailyForecast> = emptyList(),
        sdkInt: Int = Build.VERSION.SDK_INT
    ): WidgetLayoutMetrics {
        val rail = resolveCandidateLayout(
            widthDp = widthDp,
            heightDp = heightDp,
            fontScale = fontScale,
            days = days,
            sdkInt = sdkInt,
            useTopBar = false
        )
        if (heightDp < TOP_BAR_HEIGHT_BREAKPOINT_DP) return rail

        val topBar = resolveCandidateLayout(
            widthDp = widthDp,
            heightDp = heightDp,
            fontScale = fontScale,
            days = days,
            sdkInt = sdkInt,
            useTopBar = true
        )
        val preservesInfo = (topBar.showDates || !rail.showDates) &&
            topBar.rainMode.ordinal >= rail.rainMode.ordinal
        return if (topBar.curveHeightDp >= CURVE_FLOOR_WITH_TOP_BAR_DP && preservesInfo) {
            topBar
        } else {
            rail
        }
    }

    private fun resolveCandidateLayout(
        widthDp: Float,
        heightDp: Float,
        fontScale: Float,
        days: List<DailyForecast>,
        sdkInt: Int,
        useTopBar: Boolean
    ): WidgetLayoutMetrics {
        val safeFontScale = fontScale.coerceAtLeast(0.85f)
        val maxFontScale = when {
            heightDp >= TOP_BAR_HEIGHT_BREAKPOINT_DP -> GraphGeometry.MAX_BITMAP_FONT_SCALE
            heightDp >= STANDARD_FONT_SCALE_HEIGHT_DP -> 1.35f
            else -> 1.25f
        }
        val effectiveFontScale = safeFontScale.coerceAtMost(maxFontScale)

        val isCompactHeight = heightDp < COMPACT_HEIGHT_BREAKPOINT_DP
        val isCompactWidth = widthDp < COMPACT_WIDTH_BREAKPOINT_DP
        val isSpacious = !isCompactHeight && heightDp >= SPACIOUS_HEIGHT_BREAKPOINT_DP
        val isTall = !isCompactHeight && !isCompactWidth && heightDp >= TALL_HEIGHT_BREAKPOINT_DP

        val cardPadDp = when {
            isCompactHeight || isCompactWidth -> COMPACT_PADDING_DP
            isSpacious -> SPACIOUS_PADDING_DP
            else -> CARD_PADDING_DP
        }
        val topBarHeightDp = if (useTopBar) {
            if (isSpacious) SPACIOUS_TOP_BAR_HEIGHT_DP else TOP_BAR_HEIGHT_DP
        } else {
            0
        }
        val topBarGapDp = if (useTopBar) {
            if (isSpacious) SPACIOUS_TOP_BAR_GAP_DP else TOP_BAR_GAP_DP
        } else {
            0
        }

        val railWidthDp = if (useTopBar) {
            0
        } else {
            when {
                isSpacious -> SPACIOUS_RAIL_WIDTH_DP
                isTall -> TALL_RAIL_WIDTH_DP
                widthDp < 260f -> COMPACT_RAIL_WIDTH_DP
                else -> RAIL_WIDTH_DP
            }
        }
        val railGapDp = if (useTopBar) {
            0
        } else {
            when {
                isCompactWidth -> COMPACT_RAIL_GAP_DP
                isSpacious -> SPACIOUS_RAIL_GAP_DP
                else -> RAIL_GAP_DP
            }
        }
        val railRefreshHeightDp = if (isCompactHeight) COMPACT_RAIL_REFRESH_HEIGHT_DP else RAIL_REFRESH_HEIGHT_DP
        val railPinSlotHeightDp = if (isCompactHeight) COMPACT_RAIL_PIN_SLOT_HEIGHT_DP else RAIL_PIN_SLOT_HEIGHT_DP
        val railRefreshIconDp = if (isCompactHeight) COMPACT_REFRESH_ICON_DP else REFRESH_ICON_DP
        val railPinIconDp = if (isCompactHeight) COMPACT_PIN_ICON_DP else PIN_ICON_DP

        val paneWidthDp = (widthDp - cardPadDp * 2f - railWidthDp - railGapDp).coerceAtLeast(150f)

        val minColWidthFor7 = 32.5f + (effectiveFontScale - 1.0f).coerceAtLeast(0f) * 14f
        val dayCount = if (paneWidthDp / 7f < minColWidthFor7) 5 else 7
        val colWidthDp = (paneWidthDp / dayCount.toFloat()).coerceAtLeast(16f)

        val desiredDayDp = when {
            isSpacious -> SPACIOUS_DAY_FONT_DP
            isTall -> TALL_DAY_FONT_DP
            isCompactWidth || isCompactHeight -> DAY_COMPACT_FONT_DP
            else -> DAY_FONT_DP
        }
        val maxPillPad = when {
            isSpacious -> SPACIOUS_DAY_PILL_HORIZ_PAD_DP
            isTall -> TALL_DAY_PILL_HORIZ_PAD_DP
            else -> DAY_PILL_HORIZ_PAD_DP
        }
        val dayPillHorizPadDp = if (isCompactWidth && dayCount == 7) {
            COMPACT_DAY_PILL_HORIZ_PAD_DP
        } else {
            ((colWidthDp - desiredDayDp * effectiveFontScale * 2.2f) * 0.5f)
                .toInt()
                .coerceIn(COMPACT_DAY_PILL_HORIZ_PAD_DP, maxPillPad)
        }
        val maxDayRenderedDp = ((colWidthDp - dayPillHorizPadDp * 2f) / 2.2f).coerceAtLeast(8.5f)
        val dayRenderedDp = min(desiredDayDp * effectiveFontScale, maxDayRenderedDp)
        val dayLabelHeightDp = dayRenderedDp * GraphGeometry.TEXT_LINE_HEIGHT_FACTOR
        val dayRowHeightDp = dayLabelHeightDp + DAY_PILL_VERTICAL_PAD_DP * 2f

        val desiredDateDp = if (isSpacious) SPACIOUS_DATE_FONT_DP else DATE_FONT_DP
        val dateRenderedDp = min(
            desiredDateDp * effectiveFontScale,
            ((colWidthDp - 4f) / 3.55f).coerceAtLeast(8.5f)
        )
        val dateRowHeightDp = dateRenderedDp * GraphGeometry.TEXT_LINE_HEIGHT_FACTOR

        val baseWeatherIconDp = when {
            isSpacious -> SPACIOUS_WEATHER_ICON_DP
            isTall -> TALL_WEATHER_ICON_DP
            isCompactHeight -> COMPACT_WEATHER_ICON_DP
            else -> WEATHER_ICON_DP
        }
        val weatherIconDp = min(baseWeatherIconDp, (colWidthDp * 0.68f).toInt().coerceAtLeast(16))

        val rowGapDp = when {
            isSpacious || isTall -> TALL_ROW_GAP_DP
            isCompactHeight -> COMPACT_ROW_GAP_DP
            else -> ROW_GAP_DP
        }
        val iconRainGapDp = when {
            isSpacious || isTall -> TALL_ICON_RAIN_GAP_DP
            isCompactHeight -> 0
            else -> ICON_RAIN_GAP_DP
        }
        val curveTopGapDp = when {
            isSpacious -> SPACIOUS_CURVE_TOP_GAP_DP
            isTall -> TALL_CURVE_TOP_GAP_DP
            else -> CURVE_TOP_GAP_DP
        }

        val rainBaseDp = if (isSpacious || isTall) TALL_RAIN_FONT_DP else RAIN_FONT_DP
        val rainRenderedDp = min(
            rainBaseDp * effectiveFontScale,
            ((colWidthDp - 4f) / 2.65f).coerceAtLeast(8.5f)
        )
        val rainRowHeightDp = rainRenderedDp * GraphGeometry.RAIN_LINE_HEIGHT_FACTOR
        val rainGraphHeightDp = if (isSpacious) SPACIOUS_RAIN_GRAPH_HEIGHT_DP else RAIN_GRAPH_HEIGHT_DP

        val railCityBaseDp = when {
            isSpacious -> SPACIOUS_RAIL_CITY_FONT_DP
            isTall -> TALL_RAIL_CITY_FONT_DP
            else -> RAIL_CITY_FONT_DP
        }
        val railCityFontDp = railCityBaseDp * effectiveFontScale
        val topBarCityBaseDp = if (isSpacious) SPACIOUS_TOP_BAR_CITY_FONT_DP else TOP_BAR_CITY_FONT_DP
        val topBarCityFontDp = min(
            topBarCityBaseDp * effectiveFontScale,
            ((if (topBarHeightDp > 0) topBarHeightDp else TOP_BAR_HEIGHT_DP) * 0.50f).coerceAtLeast(12f)
        )
        val railLabelHeightDp = if (useTopBar) {
            0f
        } else {
            val railInnerHeight = heightDp - cardPadDp * 2f
            val reserved = railRefreshHeightDp + railPinSlotHeightDp + RAIL_VERTICAL_PAD_DP
            (railInnerHeight - reserved).coerceAtLeast(24f)
        }

        val visibleDays = days.take(dayCount)
        val hasAnyRain = hasVisibleRain(visibleDays)
        val paneBottomPadDp = paneBottomPadDp(useTopBar = useTopBar, cardPadDp = cardPadDp)
        val baseChromeDp = (cardPadDp + paneBottomPadDp + topBarHeightDp + topBarGapDp).toFloat() +
            dayRowHeightDp +
            rowGapDp +
            weatherIconDp +
            curveTopGapDp
        val rainTextSlotDp = iconRainGapDp + rainRowHeightDp
        val rainGraphSlotDp = iconRainGapDp + rainGraphHeightDp

        // Strict vertical shedding priority: days/icons -> temp graph -> rain % -> date -> rain bar graph -> top bar promotion
        val minCurveDp = GraphGeometry.minReadableCurveHeightDp(
            isTall = isTall,
            isSpacious = isSpacious,
            effectiveFontScale = effectiveFontScale
        )
        val rainGraphCurveFloorDp = max(CURVE_FLOOR_WITH_RAIN_GRAPH_DP, minCurveDp)

        val canFitRainText = hasAnyRain &&
            (heightDp - baseChromeDp - rainTextSlotDp) >= minCurveDp
        val rainCostForDates = if (canFitRainText) rainTextSlotDp else 0f
        val showDates = heightDp >= DATE_HEIGHT_BREAKPOINT_DP &&
            (heightDp - baseChromeDp - rainCostForDates - dateRowHeightDp) >= minCurveDp
        val dateSlotDp = if (showDates) dateRowHeightDp else 0f

        val canFitRainGraph = hasAnyRain &&
            heightDp >= RAIN_GRAPH_HEIGHT_BREAKPOINT_DP &&
            sdkInt >= Build.VERSION_CODES.P &&
            (heightDp - baseChromeDp - dateSlotDp - rainGraphSlotDp) >= rainGraphCurveFloorDp

        val rainMode = when {
            !hasAnyRain -> RainDisplayMode.NONE
            canFitRainGraph -> RainDisplayMode.BAR_GRAPH
            canFitRainText -> RainDisplayMode.TEXT
            else -> RainDisplayMode.NONE
        }
        val actualRainSlotDp = when (rainMode) {
            RainDisplayMode.NONE -> 0f
            RainDisplayMode.TEXT -> rainTextSlotDp
            RainDisplayMode.BAR_GRAPH -> rainGraphSlotDp
        }
        val curveHeightDp = (heightDp - baseChromeDp - dateSlotDp - actualRainSlotDp)
            .coerceAtLeast(CURVE_MIN_HEIGHT_DP)

        val statusMaxDp = if (isCompactHeight) 14f else 16f
        val statusFontSp = min(STATUS_FONT_SP * safeFontScale, statusMaxDp) / safeFontScale

        return WidgetLayoutMetrics(
            isTall = isTall,
            isSpacious = isSpacious,
            useTopBar = useTopBar,
            showDates = showDates,
            dayCount = dayCount,
            rainMode = rainMode,
            cardPadDp = cardPadDp,
            topBarHeightDp = topBarHeightDp,
            topBarGapDp = topBarGapDp,
            railWidthDp = railWidthDp,
            railGapDp = railGapDp,
            railRefreshHeightDp = railRefreshHeightDp,
            railPinSlotHeightDp = railPinSlotHeightDp,
            railRefreshIconDp = railRefreshIconDp,
            railPinIconDp = railPinIconDp,
            railLabelHeightDp = railLabelHeightDp,
            paneWidthDp = paneWidthDp,
            curveHeightDp = curveHeightDp,
            rowGapDp = rowGapDp,
            iconRainGapDp = iconRainGapDp,
            curveTopGapDp = curveTopGapDp,
            weatherIconDp = weatherIconDp,
            dayPillHorizPadDp = dayPillHorizPadDp,
            dayRenderedDp = dayRenderedDp,
            dayRowHeightDp = dayRowHeightDp,
            dateRenderedDp = dateRenderedDp,
            dateRowHeightDp = dateRowHeightDp,
            rainRenderedDp = rainRenderedDp,
            rainRowHeightDp = rainRowHeightDp,
            rainGraphHeightDp = rainGraphHeightDp,
            railCityFontDp = railCityFontDp,
            topBarCityFontDp = topBarCityFontDp,
            statusFontSp = statusFontSp,
            safeFontScale = safeFontScale,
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
 * - [onSurfaceLayer]: halo-cleared anchored High & Low digits (`100%` Bold)
 * - [highLayer]: span-dampened semantic red High half-band gradient + High curve + Today hollow ring
 * - [lowLayer]: span-dampened semantic blue Low half-band gradient + Low curve + Today hollow ring
 */
data class CurveLayers(
    val onSurfaceLayer: Bitmap,
    val highLayer: Bitmap,
    val lowLayer: Bitmap
)

/**
 * Two white-alpha `ARGB_8888` monochrome rain bar graph layers tinted live in Glance/Compose:
 * - [barsLayer]: subtle capsule track (`14%` alpha) + filled rounded rain bars (`100%` alpha), tinted `widget_low_curve`
 * - [labelsLayer]: tabular `%` labels above bars (`100%` alpha), tinted `onSurfaceVariant`
 */
data class RainGraphLayers(
    val barsLayer: Bitmap,
    val labelsLayer: Bitmap
)

/**
 * Pure geometry, font-scaled layout budget, text-fitting, and Binder memory helpers exposed for
 * deterministic JVM unit testing.
 */
object GraphGeometry {
    const val CURVE_LAYER_COUNT = 3
    const val RAIN_GRAPH_LAYER_COUNT = 2

    // API 26-27 inline Binder parcel limit is 1 MB; keep total across all size buckets <= 512 KiB.
    const val LEGACY_TOTAL_IPC_MAX_BYTES = 512 * 1024L

    // API 28+ ashmem RemoteViews limit: keep total across 1..6 size buckets <= 4.4 MiB (safe on 720p
    // hosts and 4-bucket foldables), while capping single-bucket devices at 2.4 MiB for crisp tablets.
    const val MODERN_TOTAL_IPC_MAX_BYTES = 4_400 * 1024L
    const val MODERN_SINGLE_BUCKET_CAP_BYTES = 2_400 * 1024L

    const val TODAY_NODE_RADIUS = 3.2f
    const val TODAY_NODE_STROKE = 2.0f
    const val SPACIOUS_TODAY_NODE_RADIUS = 3.5f
    const val TIGHT_TODAY_NODE_RADIUS = 2.2f
    const val TIGHT_TODAY_NODE_STROKE = 1.6f
    const val TIGHT_GAP_THRESHOLD_DP = 11f
    const val TIGHT_LABEL_GAP_THRESHOLD_DP = 10f

    const val LABEL_HALO_STROKE_DP = 3.5f
    const val CURVE_STROKE_DP = 2.2f
    const val SPACIOUS_CURVE_STROKE_DP = 2.5f
    const val BAND_GRADIENT_FLOOR_ALPHA = 0.10f
    const val BAND_GRADIENT_PEAK_ALPHA = 0.40f
    const val BAND_GRADIENT_MID_STOP = 0.68f
    const val BAND_GRADIENT_MID_RATIO = 0.24f
    const val BAND_GRADIENT_MIN_FULL_SPAN_C = 4.5f
    const val BAND_GRADIENT_FLAT_NORM = 0.45f
    const val BAND_GRADIENT_GAMMA = 1.12f
    const val BAND_GRADIENT_MIN_REACH = 0.28f
    const val BAND_GRADIENT_MAX_REACH = 0.54f
    const val TEMP_TODAY_FONT_DP = 13.0f
    const val TEMP_DAY_FONT_DP = 12.5f
    const val TEMP_TALL_TODAY_FONT_DP = 13.5f
    const val TEMP_TALL_DAY_FONT_DP = 13.0f
    const val TEMP_SPACIOUS_TODAY_FONT_DP = 14.5f
    const val TEMP_SPACIOUS_DAY_FONT_DP = 13.5f
    const val MAX_BITMAP_FONT_SCALE = 1.45f

    // Numeral/degree vertical bounds for Google Sans Flex (glyf ymin=-0.02em..ymax=0.74em)
    const val TEMP_CAP_HEIGHT_FACTOR = 0.76f
    const val TEMP_DESCENT_FACTOR = 0.05f
    const val TODAY_LABEL_OFFSET_DP = 7.5f
    const val HIGH_LABEL_DAY_OFFSET_DP = 6.5f
    const val LOW_LABEL_DAY_OFFSET_DP = 4.5f

    const val TEXT_LINE_HEIGHT_FACTOR = 1.36f
    const val RAIN_LINE_HEIGHT_FACTOR = 1.22f

    /**
     * Allocates exact per-bucket bitmap byte ceilings across every active bitmap layer so
     * `budget.totalPerBucketBytes(dayCount) * sizeBucketCount` stays unconditionally within the
     * platform IPC ceiling across API 26–35 and 1..6 size buckets (including foldables).
     */
    fun resolveBitmapBudget(
        sdkInt: Int = Build.VERSION.SDK_INT,
        sizeBucketCount: Int = 2,
        dayCount: Int = 7,
        showDates: Boolean = false,
        rainMode: RainDisplayMode = RainDisplayMode.TEXT,
        useTopBar: Boolean = false
    ): BitmapBudget {
        val buckets = sizeBucketCount.coerceIn(1, 6)
        val safeDays = dayCount.coerceIn(1, 7)
        val isLegacy = sdkInt < Build.VERSION_CODES.P
        val usesCustomTextBitmaps = sdkInt >= Build.VERSION_CODES.Q

        val perBucketCap = if (isLegacy) {
            LEGACY_TOTAL_IPC_MAX_BYTES / buckets
        } else {
            min(MODERN_SINGLE_BUCKET_CAP_BYTES, MODERN_TOTAL_IPC_MAX_BYTES / buckets)
        }

        val curveWeight = 76L
        // Vertical left rail always uses a rotated bitmap; horizontal top bar uses a bitmap on API 29+
        // and zero-byte Glance Text on API 26-28.
        val locationWeight = if (!useTopBar || usesCustomTextBitmaps) 6L else 0L
        val dayTotalWeight = if (usesCustomTextBitmaps) 5L else 0L
        val dateRowWeight = if (usesCustomTextBitmaps && showDates) 3L else 0L
        val rainRowWeight = if (usesCustomTextBitmaps && rainMode == RainDisplayMode.TEXT) 3L else 0L
        val rainGraphWeight = if (!isLegacy && rainMode == RainDisplayMode.BAR_GRAPH) 10L else 0L
        val totalWeight = curveWeight + locationWeight + dayTotalWeight + dateRowWeight + rainRowWeight + rainGraphWeight

        val locationBytes = if (locationWeight > 0L) (perBucketCap * locationWeight) / totalWeight else 0L
        val dayBytesPerLabel = if (dayTotalWeight > 0L) ((perBucketCap * dayTotalWeight) / totalWeight) / safeDays else 0L
        val dateRowBytes = if (dateRowWeight > 0L) (perBucketCap * dateRowWeight) / totalWeight else 0L
        val rainRowBytes = if (rainRowWeight > 0L) (perBucketCap * rainRowWeight) / totalWeight else 0L
        val rainGraphBytes = if (rainGraphWeight > 0L) (perBucketCap * rainGraphWeight) / totalWeight else 0L
        val otherBytes = locationBytes + dayBytesPerLabel * safeDays + dateRowBytes + rainRowBytes + rainGraphBytes
        val curveBytes = (perBucketCap - otherBytes).coerceAtLeast(1L)

        return BitmapBudget(
            curveMaxBytes = curveBytes,
            locationLabelMaxBytes = locationBytes,
            dayLabelMaxBytes = dayBytesPerLabel,
            dateRowMaxBytes = dateRowBytes,
            rainRowMaxBytes = rainRowBytes,
            rainGraphMaxBytes = rainGraphBytes
        )
    }

    fun columnCenterX(index: Int, count: Int = 7, width: Float, isRtl: Boolean = false): Float {
        val safeCount = count.coerceAtLeast(1)
        val visualIndex = if (isRtl) (safeCount - 1 - index) else index
        return ((visualIndex + 0.5f) / safeCount.toFloat()) * width
    }

    /**
     * Horizontal compensation factor (`renderedAspect / targetAspect`) applied to `textScaleX`
     * and bar widths when [constrainedBitmapSize] clamps height up to `minHeightPx` on wide
     * multi-bucket strips, preserving natural 1:1 glyph and rounded-cap proportions under `FillBounds`.
     */
    fun aspectCompensationScaleX(
        safeW: Int,
        safeH: Int,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): Float {
        if (safeW <= 0 || safeH <= 0 || targetWidthPx <= 0 || targetHeightPx <= 0) return 1f
        val renderedAspect = safeW.toFloat() / safeH.toFloat()
        val targetAspect = targetWidthPx.toFloat() / targetHeightPx.toFloat()
        return (renderedAspect / targetAspect).coerceIn(0.5f, 2.0f)
    }

    /**
     * Uniformly scales a requested font size down when the widest formatted label across columns
     * would otherwise exceed the available per-column width (guarding `"104°"`, `"-18°"`, `"100%"`,
     * and wider localized abbreviations against collision).
     */
    fun fitFontSizeToWidth(
        desiredSizePx: Float,
        measuredMaxWidthPx: Float,
        allowedWidthPx: Float,
        minSizePx: Float
    ): Float {
        if (measuredMaxWidthPx <= 0f || measuredMaxWidthPx <= allowedWidthPx) return desiredSizePx
        val shrink = (allowedWidthPx / measuredMaxWidthPx).coerceIn(0f, 1f)
        return max(minSizePx, desiredSizePx * shrink)
    }

    fun highLabelMinY(tempTextPx: Float, haloHalfPx: Float): Float =
        tempTextPx * TEMP_CAP_HEIGHT_FACTOR + haloHalfPx + 1f

    fun lowLabelMaxY(heightPx: Float, tempTextPx: Float, haloHalfPx: Float): Float =
        heightPx - tempTextPx * TEMP_DESCENT_FACTOR - haloHalfPx - 1f

    fun todayTempFontDp(isTall: Boolean, isSpacious: Boolean): Float = when {
        isSpacious -> TEMP_SPACIOUS_TODAY_FONT_DP
        isTall -> TEMP_TALL_TODAY_FONT_DP
        else -> TEMP_TODAY_FONT_DP
    }

    /**
     * Unclamped `(topNeed, bottomNeed)` vertical padding needed by anchored High/Low labels,
     * halos, and today dot offsets at the given rendered font size and density scale.
     */
    fun tempLabelPaddingNeedPx(tempTextPx: Float, scale: Float): Pair<Float, Float> {
        val haloHalf = (LABEL_HALO_STROKE_DP * 0.5f) * scale
        val topNeed = highLabelMinY(tempTextPx, haloHalf) + TODAY_LABEL_OFFSET_DP * scale
        val bottomNeed = (tempTextPx * TEMP_DESCENT_FACTOR + haloHalf + 1f) +
            tempTextPx * TEMP_CAP_HEIGHT_FACTOR +
            TODAY_LABEL_OFFSET_DP * scale
        return topNeed to bottomNeed
    }

    /**
     * Minimum curve box height keeping the plotted band at least as tall as High + Low label
     * padding combined (`2 * (topNeed + bottomNeed)`), scaling automatically with font scale.
     */
    fun minReadableCurveHeightDp(
        isTall: Boolean,
        isSpacious: Boolean,
        effectiveFontScale: Float
    ): Float {
        val tempTextDp = todayTempFontDp(isTall = isTall, isSpacious = isSpacious) *
            effectiveFontScale.coerceIn(0.85f, MAX_BITMAP_FONT_SCALE)
        val (topNeed, bottomNeed) = tempLabelPaddingNeedPx(tempTextPx = tempTextDp, scale = 1f)
        return 2f * (topNeed + bottomNeed)
    }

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
        val (topNeed, bottomNeed) = tempLabelPaddingNeedPx(tempTextPx = tempTextPx, scale = scale)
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
     * Span-dampened perceptual intensity factor in `[0, 1]` for a normalized `[0, 1]` position
     * along the week's High (`0` = coolest High, `1` = hottest High) or Low (`0` = mildest Low,
     * `1` = coldest Low) curve. Spreads narrower than [BAND_GRADIENT_MIN_FULL_SPAN_C] compress
     * proportionally toward [BAND_GRADIENT_FLAT_NORM] so small temperature ripples stay calm while
     * real fronts span the full floor-to-peak range.
     */
    fun bandIntensityFactor(normalized: Float, spanC: Float): Float {
        val clamped = normalized.coerceIn(0f, 1f)
        val spanFactor = (spanC / BAND_GRADIENT_MIN_FULL_SPAN_C).coerceIn(0f, 1f)
        val dampened = BAND_GRADIENT_FLAT_NORM + (clamped - BAND_GRADIENT_FLAT_NORM) * spanFactor
        return dampened.pow(BAND_GRADIENT_GAMMA)
    }

    /**
     * Evaluates a 1D cubic Bezier coordinate at parameter [t] in `[0, 1]`.
     */
    fun evalCubicBezier(p0: Float, c1: Float, c2: Float, p3: Float, t: Float): Float {
        val ct = t.coerceIn(0f, 1f)
        val u = 1f - ct
        val uu = u * u
        val tt = ct * ct
        return uu * u * p0 + 3f * uu * ct * c1 + 3f * u * tt * c2 + tt * ct * p3
    }

    /**
     * Returns `(radiusPx, strokePx)` for Today's hollow dots, shrinking smoothly on tight diurnal
     * swings (`< 11dp`) so High and Low rings never fuse.
     */
    fun todayDotMetrics(
        diurnalGapPx: Float,
        scale: Float,
        isSpacious: Boolean = false
    ): Pair<Float, Float> {
        return if (diurnalGapPx < TIGHT_GAP_THRESHOLD_DP * scale) {
            (TIGHT_TODAY_NODE_RADIUS * scale) to (TIGHT_TODAY_NODE_STROKE * scale)
        } else {
            val baseRadius = if (isSpacious) SPACIOUS_TODAY_NODE_RADIUS else TODAY_NODE_RADIUS
            (baseRadius * scale) to (TODAY_NODE_STROKE * scale)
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
     * Single SSOT bitmap dimension cap shared by curve layers, rain graphs, row text, and location labels.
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
 * graph, 2-layer rain bar graph, unified column text rows (rain % and dates), day pills, and
 * vertical/horizontal location labels.
 */
object ForecastGraphRenderer {

    private const val BAND_GRADIENT_SUBSTEPS_PER_SEGMENT = 12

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
        maxWidthDp: Float,
        density: Float,
        maxTotalBytes: Long,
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
        val measuredDp = paint.measureText(text) + 2f
        val allowedDp = maxWidthDp.coerceAtLeast(fontDp)
        val fittedFontDp = GraphGeometry.fitFontSizeToWidth(
            desiredSizePx = fontDp,
            measuredMaxWidthPx = measuredDp,
            allowedWidthPx = allowedDp,
            minSizePx = 8f
        )
        paint.textSize = fittedFontDp
        val textWidthDp = min(allowedDp, (paint.measureText(text) + 2f).coerceAtLeast(fittedFontDp))
        val (safeW, safeH) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = (textWidthDp * density).toInt(),
            requestedHeightPx = (heightDp * density).toInt(),
            layerCount = 1,
            maxTotalBytes = maxTotalBytes,
            minWidthPx = 16,
            minHeightPx = 16
        )
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val scale = safeH.toFloat() / heightDp.coerceAtLeast(1f)
        paint.textSize = fittedFontDp * scale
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

    /**
     * Unified single-row column text renderer used for both the rain `%` text row and the
     * expanded short month+date row, clamping font size to column width and mirroring in RTL.
     */
    fun renderColumnTextRowBitmap(
        labels: List<String>,
        targetWidthPx: Int,
        targetHeightPx: Int,
        rowWidthDp: Float,
        fontDp: Float,
        maxTotalBytes: Long,
        isRtl: Boolean = false,
        tabularDigits: Boolean = true,
        context: Context
    ): Bitmap {
        val (safeW, safeH) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = targetWidthPx,
            requestedHeightPx = targetHeightPx,
            layerCount = 1,
            maxTotalBytes = maxTotalBytes,
            minWidthPx = 120,
            minHeightPx = 16
        )
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        if (labels.isEmpty()) return bitmap

        val scaleX = (safeW.toFloat() / rowWidthDp.coerceAtLeast(140f)).coerceAtLeast(0.55f)
        val aspectScaleX = GraphGeometry.aspectCompensationScaleX(safeW, safeH, targetWidthPx, targetHeightPx)
        val scaleY = scaleX / aspectScaleX
        val colWidthPx = safeW.toFloat() / labels.size.toFloat()
        val paint = createFlexTextPaint(
            context = context,
            weight = 500,
            roundness = 50,
            fallbackFamily = "sans-serif-medium",
            fallbackStyle = Typeface.NORMAL,
            tabularDigits = tabularDigits
        ).apply {
            color = Color.WHITE
            textScaleX = aspectScaleX
            textSize = fontDp * scaleY
        }

        val maxMeasuredPx = labels.maxOfOrNull { if (it.isBlank()) 0f else paint.measureText(it) } ?: 0f
        paint.textSize = GraphGeometry.fitFontSizeToWidth(
            desiredSizePx = paint.textSize,
            measuredMaxWidthPx = maxMeasuredPx,
            allowedWidthPx = (colWidthPx - 3f * scaleX).coerceAtLeast(8f),
            minSizePx = 7.5f * scaleY
        )

        val canvas = Canvas(bitmap)
        labels.forEachIndexed { index, label ->
            if (label.isNotBlank()) {
                renderCenteredBitmapText(
                    canvas = canvas,
                    text = label,
                    centerX = GraphGeometry.columnCenterX(index, labels.size, safeW.toFloat(), isRtl),
                    heightPx = safeH.toFloat(),
                    paint = paint
                )
            }
        }
        return bitmap
    }

    /**
     * Renders 2 live-tintable monochrome layers for the tallest vertical tier's rain bar graph:
     * rounded vertical tracks + filled bars on [RainGraphLayers.barsLayer] and `%` labels above
     * each bar on [RainGraphLayers.labelsLayer], mirrored cleanly in RTL.
     */
    fun renderRainGraphLayers(
        days: List<DailyForecast>,
        targetWidthPx: Int,
        targetHeightPx: Int,
        graphWidthDp: Float,
        fontDp: Float,
        maxTotalBytes: Long,
        isRtl: Boolean = false,
        context: Context
    ): RainGraphLayers {
        val (safeW, safeH) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = targetWidthPx,
            requestedHeightPx = targetHeightPx,
            layerCount = GraphGeometry.RAIN_GRAPH_LAYER_COUNT,
            maxTotalBytes = maxTotalBytes,
            minWidthPx = 120,
            minHeightPx = 32
        )
        val barsBitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val labelsBitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val slice = days.take(7)
        if (slice.isEmpty()) return RainGraphLayers(barsBitmap, labelsBitmap)

        val width = safeW.toFloat()
        val height = safeH.toFloat()
        val scaleX = (width / graphWidthDp.coerceAtLeast(140f)).coerceAtLeast(0.55f)
        val aspectScaleX = GraphGeometry.aspectCompensationScaleX(safeW, safeH, targetWidthPx, targetHeightPx)
        val scaleY = scaleX / aspectScaleX
        val colWidthPx = width / slice.size.toFloat()

        val labelPaint = createFlexTextPaint(
            context = context,
            weight = 600,
            roundness = 50,
            fallbackFamily = "sans-serif-medium",
            fallbackStyle = Typeface.BOLD,
            tabularDigits = true
        ).apply {
            color = Color.WHITE
            textScaleX = aspectScaleX
            textSize = fontDp * scaleY
        }
        val maxLabelWidthPx = slice.maxOfOrNull { day ->
            val txt = WidgetTokens.rainChanceText(day)
            if (txt.isBlank()) 0f else labelPaint.measureText(txt)
        } ?: 0f
        labelPaint.textSize = GraphGeometry.fitFontSizeToWidth(
            desiredSizePx = labelPaint.textSize,
            measuredMaxWidthPx = maxLabelWidthPx,
            allowedWidthPx = (colWidthPx - 4f * scaleX).coerceAtLeast(8f),
            minSizePx = 8f * scaleY
        )

        val fm = labelPaint.fontMetrics
        val labelLineHeightPx = (fm.descent - fm.ascent) + 3f * scaleY
        val bottomPadPx = 2f * scaleY
        val maxBarHeightPx = (height - labelLineHeightPx - bottomPadPx).coerceAtLeast(10f * scaleY)
        val barWidthPx = (colWidthPx * 0.34f).coerceIn(10f * scaleX, 18f * scaleX)
        val cornerRadiusY = min((barWidthPx / aspectScaleX) * 0.45f, 6f * scaleY)
        val cornerRadiusX = cornerRadiusY * aspectScaleX
        val barBottomPx = height - bottomPadPx
        val trackTopPx = barBottomPx - maxBarHeightPx
        val labelBaselinePx = (trackTopPx - 3f * scaleY - fm.descent).coerceAtLeast(-fm.ascent + 1f)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = whiteWithAlpha(0.14f)
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }

        val barsCanvas = Canvas(barsBitmap)
        val labelsCanvas = Canvas(labelsBitmap)
        val rect = RectF()

        slice.forEachIndexed { index, day ->
            val cx = GraphGeometry.columnCenterX(index, slice.size, width, isRtl)
            val left = cx - barWidthPx * 0.5f
            val right = cx + barWidthPx * 0.5f

            rect.set(left, trackTopPx, right, barBottomPx)
            barsCanvas.drawRoundRect(rect, cornerRadiusX, cornerRadiusY, trackPaint)

            val pct = day.precipitationProbability.coerceIn(0, 100)
            if (pct >= WidgetTokens.RAIN_DISPLAY_THRESHOLD_PCT) {
                val minFillPx = (barWidthPx / aspectScaleX) * 0.65f
                val fillHeightPx = max(minFillPx, (pct / 100f) * maxBarHeightPx)
                    .coerceAtMost(maxBarHeightPx)
                rect.set(left, barBottomPx - fillHeightPx, right, barBottomPx)
                barsCanvas.drawRoundRect(rect, cornerRadiusX, cornerRadiusY, fillPaint)
                labelsCanvas.drawText("${pct}%", cx, labelBaselinePx, labelPaint)
            }
        }

        return RainGraphLayers(barsLayer = barsBitmap, labelsLayer = labelsBitmap)
    }

    fun renderCurveLayers(
        days: List<DailyForecast>,
        unit: TemperatureUnit,
        targetWidthPx: Int,
        targetHeightPx: Int,
        curveWidthDp: Float,
        effectiveFontScale: Float = 1f,
        isTall: Boolean = false,
        isSpacious: Boolean = false,
        maxTotalBytes: Long,
        isRtl: Boolean = false,
        today: LocalDate = LocalDate.now(),
        context: Context
    ): CurveLayers {
        val (safeW, safeH) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = targetWidthPx,
            requestedHeightPx = targetHeightPx,
            layerCount = GraphGeometry.CURVE_LAYER_COUNT,
            maxTotalBytes = maxTotalBytes,
            minWidthPx = 120,
            minHeightPx = 36
        )
        val onSurfaceBitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val highBitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val lowBitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)

        val logicalSlice = days.take(7)
        if (logicalSlice.isEmpty()) return CurveLayers(onSurfaceBitmap, highBitmap, lowBitmap)

        // Reverse visual order in RTL so X coordinates stay strictly increasing for monotoneCubicSegments
        // while column 0 (Today) sits on the right edge matching Glance/Compose RTL Row ordering.
        val slice = if (isRtl) logicalSlice.asReversed() else logicalSlice

        val width = safeW.toFloat()
        val height = safeH.toFloat()
        val scale = (width / curveWidthDp.coerceAtLeast(140f)).coerceAtLeast(0.55f)
        val safeFontScale = effectiveFontScale.coerceIn(0.85f, GraphGeometry.MAX_BITMAP_FONT_SCALE)

        val count = slice.size
        val colWidth = width / count.toFloat()
        val colXs = FloatArray(count) { i -> GraphGeometry.columnCenterX(i, count, width, isRtl = false) }

        val todayFontDp = GraphGeometry.todayTempFontDp(isTall = isTall, isSpacious = isSpacious)
        val dayFontDp = when {
            isSpacious -> GraphGeometry.TEMP_SPACIOUS_DAY_FONT_DP
            isTall -> GraphGeometry.TEMP_TALL_DAY_FONT_DP
            else -> GraphGeometry.TEMP_DAY_FONT_DP
        }
        var tempTodaySizePx = min(todayFontDp * scale * safeFontScale, colWidth * 0.44f)
        var tempDaySizePx = min(dayFontDp * scale * safeFontScale, colWidth * 0.42f)

        val haloStrokePx = GraphGeometry.LABEL_HALO_STROKE_DP * scale
        val haloHalfPx = haloStrokePx * 0.5f

        val todayIndex = slice.indexOfFirst { it.isToday(today) }.takeIf { it >= 0 }

        // Hoist paint before curveVerticalPaddingPx so 4-char temp clamping (measured at each
        // day's actual target size, including Today) drives vertical headroom and reuses labelPaint.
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
        val allowedTempWidthPx = (colWidth - haloStrokePx - 2f * scale).coerceAtLeast(8f * scale)
        var shrinkRatio = 1f
        for (i in slice.indices) {
            labelPaint.textSize = if (i == todayIndex) tempTodaySizePx else tempDaySizePx
            val widestPx = max(
                labelPaint.measureText("${unit.format(slice[i].highCelsius)}°"),
                labelPaint.measureText("${unit.format(slice[i].lowCelsius)}°")
            )
            if (widestPx > allowedTempWidthPx && widestPx > 0f) {
                shrinkRatio = min(shrinkRatio, allowedTempWidthPx / widestPx)
            }
        }
        if (shrinkRatio < 1f) {
            tempDaySizePx = max(8f * scale, tempDaySizePx * shrinkRatio)
            tempTodaySizePx = max(8.5f * scale, tempTodaySizePx * shrinkRatio)
        }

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

        val labels = buildList(count * 2) {
            for (i in slice.indices) {
                val isToday = i == todayIndex
                val tempSize = if (isToday) tempTodaySizePx else tempDaySizePx
                labelPaint.textSize = tempSize
                val diurnalGap = lowPoints[i].y - highPoints[i].y
                val tightPush = GraphGeometry.tightSwingLabelPushPx(diurnalGap, scale)

                val hText = "${unit.format(slice[i].highCelsius)}°"
                val hHalfW = labelPaint.measureText(hText) * 0.5f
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
                val lHalfW = labelPaint.measureText(lText) * 0.5f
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
        val curveCanvases = arrayOf(highCanvas, lowCanvas)

        // 1. Draw span-dampened split range gradients onto highLayer/lowLayer + equal-weight curves
        if (highSegs.isNotEmpty() && lowSegs.size == highSegs.size) {
            val bandPath = Path(highPath).apply {
                lineTo(lowPoints.last().x, lowPoints.last().y)
                for (i in lowSegs.lastIndex downTo 0) {
                    val seg = lowSegs[i]
                    val prev = lowPoints[i]
                    cubicTo(seg.c2x, seg.c2y, seg.c1x, seg.c1y, prev.x, prev.y)
                }
                close()
            }
            drawSplitRangeBand(
                highCanvas = highCanvas,
                lowCanvas = lowCanvas,
                bandPath = bandPath,
                highPoints = highPoints,
                lowPoints = lowPoints,
                highSegs = highSegs,
                lowSegs = lowSegs,
                highSpanC = (maxTempC - slice.minOf { it.highCelsius }.toFloat()).coerceAtLeast(0f),
                lowSpanC = (slice.maxOf { it.lowCelsius }.toFloat() - minTempC).coerceAtLeast(0f)
            )
        }

        val curveStrokeDp = if (isSpacious) GraphGeometry.SPACIOUS_CURVE_STROKE_DP else GraphGeometry.CURVE_STROKE_DP
        val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = curveStrokeDp * scale
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }
        highCanvas.drawPath(highPath, curvePaint)
        lowCanvas.drawPath(lowPath, curvePaint)

        // 2. Clear Today's hollow dot interiors across curve layers, then stroke rings cleanly
        if (todayIndex != null) {
            val todayHigh = highPoints[todayIndex]
            val todayLow = lowPoints[todayIndex]
            val (todayR, todayStroke) = GraphGeometry.todayDotMetrics(
                diurnalGapPx = todayLow.y - todayHigh.y,
                scale = scale,
                isSpacious = isSpacious
            )

            for (canvas in curveCanvases) {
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

        // 3. Clear full glyph interiors + halos across curve layers AFTER rings
        for (label in labels) {
            haloClearPaint.textSize = label.textSizePx
            for (canvas in curveCanvases) {
                canvas.drawText(label.text, label.x, label.baselineY, haloClearPaint)
            }
        }

        // 4. Draw equal-prominence Bold 100% alpha High & Low digits on onSurfaceLayer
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
     * Unified location label bitmap renderer for both the `-90°` vertical left rail (`vertical = true`)
     * and the start-aligned horizontal top bar (`vertical = false`), preserving [staleSuffix]
     * (e.g., `" · 2h"`) by ellipsizing only [locationLabel] and aligning to the start edge in RTL.
     */
    fun renderLocationLabelBitmap(
        locationLabel: String,
        staleSuffix: String,
        targetWidthPx: Int,
        targetHeightPx: Int,
        referenceCrossDp: Float,
        cityFontDp: Float,
        maxTotalBytes: Long,
        vertical: Boolean = true,
        isRtl: Boolean = false,
        context: Context
    ): Bitmap {
        val (safeW, safeH) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = targetWidthPx,
            requestedHeightPx = targetHeightPx,
            layerCount = 1,
            maxTotalBytes = maxTotalBytes,
            minWidthPx = if (vertical) 16 else 48,
            minHeightPx = if (vertical) 32 else 16
        )
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        if (locationLabel.isBlank() && staleSuffix.isBlank()) return bitmap

        val crossPx = (if (vertical) safeW else safeH).toFloat()
        val scale = (crossPx / referenceCrossDp.coerceAtLeast(16f)).coerceAtLeast(0.6f)
        val textSizePx = min(cityFontDp * scale, crossPx * 0.62f)

        val textPaint = createFlexTextPaint(
            context = context,
            weight = if (vertical) 500 else 600,
            roundness = 100,
            fallbackFamily = "sans-serif-medium",
            fallbackStyle = if (vertical) Typeface.NORMAL else Typeface.BOLD
        ).apply {
            color = Color.WHITE
            textSize = textSizePx
            letterSpacing = -0.01f
            textAlign = when {
                vertical -> Paint.Align.CENTER
                isRtl -> Paint.Align.RIGHT
                else -> Paint.Align.LEFT
            }
        }

        val mainAxisPx = (if (vertical) safeH else safeW).toFloat()
        val availLengthPx = (mainAxisPx - 4f * scale).coerceAtLeast(8f)
        val fitted = GraphGeometry.ellipsizePreservingSuffix(
            label = locationLabel,
            suffix = staleSuffix,
            maxWidthPx = availLengthPx,
            measureWidth = textPaint::measureText
        )

        val canvas = Canvas(bitmap)
        val fm = textPaint.fontMetrics
        if (vertical) {
            canvas.save()
            canvas.translate(safeW * 0.5f, safeH * 0.5f)
            canvas.rotate(-90f)
            val baselineY = -(fm.ascent + fm.descent) * 0.5f
            canvas.drawText(fitted, 0f, baselineY, textPaint)
            canvas.restore()
        } else {
            val baselineY = safeH * 0.5f - (fm.ascent + fm.descent) * 0.5f
            val anchorX = if (isRtl) safeW - 2f * scale else 2f * scale
            canvas.drawText(fitted, anchorX, baselineY, textPaint)
        }

        return bitmap
    }

    private fun drawSplitRangeBand(
        highCanvas: Canvas,
        lowCanvas: Canvas,
        bandPath: Path,
        highPoints: List<GraphGeometry.GraphPoint>,
        lowPoints: List<GraphGeometry.GraphPoint>,
        highSegs: List<GraphGeometry.CubicSegment>,
        lowSegs: List<GraphGeometry.CubicSegment>,
        highSpanC: Float,
        lowSpanC: Float
    ) {
        val segCount = highSegs.size
        val sampleCount = segCount * BAND_GRADIENT_SUBSTEPS_PER_SEGMENT + 1
        val highMinY = highPoints.minOf { it.y }
        val highMaxY = highPoints.maxOf { it.y }
        val highSpanY = highMaxY - highMinY
        val lowMinY = lowPoints.minOf { it.y }
        val lowMaxY = lowPoints.maxOf { it.y }
        val lowSpanY = lowMaxY - lowMinY

        val xs = FloatArray(sampleCount)
        val yHighs = FloatArray(sampleCount)
        val yLows = FloatArray(sampleCount)
        val hiFactors = FloatArray(sampleCount)
        val loFactors = FloatArray(sampleCount)

        var idx = 0
        for (s in 0 until segCount) {
            val hp0 = highPoints[s]
            val hSeg = highSegs[s]
            val lp0 = lowPoints[s]
            val lSeg = lowSegs[s]
            val startStep = if (s == 0) 0 else 1
            for (k in startStep..BAND_GRADIENT_SUBSTEPS_PER_SEGMENT) {
                val t = k.toFloat() / BAND_GRADIENT_SUBSTEPS_PER_SEGMENT.toFloat()
                val x = hp0.x + (hSeg.endX - hp0.x) * t
                val yH = GraphGeometry.evalCubicBezier(hp0.y, hSeg.c1y, hSeg.c2y, hSeg.endY, t)
                val yL = GraphGeometry.evalCubicBezier(lp0.y, lSeg.c1y, lSeg.c2y, lSeg.endY, t)
                val normH = if (highSpanY < 1e-4f) 0.5f else (highMaxY - yH) / highSpanY
                val normL = if (lowSpanY < 1e-4f) 0.5f else (yL - lowMinY) / lowSpanY

                xs[idx] = x
                yHighs[idx] = yH
                yLows[idx] = yL
                hiFactors[idx] = GraphGeometry.bandIntensityFactor(normH, highSpanC)
                loFactors[idx] = GraphGeometry.bandIntensityFactor(normL, lowSpanC)
                idx++
            }
        }

        val indices = ShortArray((sampleCount - 1) * 12)
        for (i in 0 until sampleCount - 1) {
            val b = i * 3
            val n = b + 3
            val o = i * 12
            // Outer quad (y0 -> yMid)
            indices[o] = b.toShort()
            indices[o + 1] = (b + 1).toShort()
            indices[o + 2] = n.toShort()
            indices[o + 3] = (b + 1).toShort()
            indices[o + 4] = (n + 1).toShort()
            indices[o + 5] = n.toShort()
            // Inner quad (yMid -> yEnd)
            indices[o + 6] = (b + 1).toShort()
            indices[o + 7] = (b + 2).toShort()
            indices[o + 8] = (n + 1).toShort()
            indices[o + 9] = (b + 2).toShort()
            indices[o + 10] = (n + 2).toShort()
            indices[o + 11] = (n + 1).toShort()
        }

        val verts = FloatArray(sampleCount * 6)
        val colors = IntArray(sampleCount * 3)
        val meshPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
        }

        drawHalfBandGradient(
            canvas = highCanvas,
            bandPath = bandPath,
            xs = xs,
            anchorYs = yHighs,
            oppositeYs = yLows,
            factors = hiFactors,
            directionSign = 1f,
            verts = verts,
            colors = colors,
            indices = indices,
            meshPaint = meshPaint
        )
        drawHalfBandGradient(
            canvas = lowCanvas,
            bandPath = bandPath,
            xs = xs,
            anchorYs = yLows,
            oppositeYs = yHighs,
            factors = loFactors,
            directionSign = -1f,
            verts = verts,
            colors = colors,
            indices = indices,
            meshPaint = meshPaint
        )
    }

    private fun drawHalfBandGradient(
        canvas: Canvas,
        bandPath: Path,
        xs: FloatArray,
        anchorYs: FloatArray,
        oppositeYs: FloatArray,
        factors: FloatArray,
        directionSign: Float,
        verts: FloatArray,
        colors: IntArray,
        indices: ShortArray,
        meshPaint: Paint
    ) {
        val sampleCount = xs.size
        val alphaSpan = GraphGeometry.BAND_GRADIENT_PEAK_ALPHA - GraphGeometry.BAND_GRADIENT_FLOOR_ALPHA
        val reachSpan = GraphGeometry.BAND_GRADIENT_MAX_REACH - GraphGeometry.BAND_GRADIENT_MIN_REACH
        val clearWhite = whiteWithAlpha(0f)

        for (i in 0 until sampleCount) {
            val x = xs[i]
            val y0 = anchorYs[i]
            val span = ((oppositeYs[i] - y0) * directionSign).coerceAtLeast(0f)
            val factor = factors[i]
            val alpha = GraphGeometry.BAND_GRADIENT_FLOOR_ALPHA + alphaSpan * factor
            val reach = GraphGeometry.BAND_GRADIENT_MIN_REACH + reachSpan * factor
            val reachDelta = directionSign * span * reach

            val vOff = i * 6
            verts[vOff] = x
            verts[vOff + 1] = y0
            verts[vOff + 2] = x
            verts[vOff + 3] = y0 + reachDelta * GraphGeometry.BAND_GRADIENT_MID_STOP
            verts[vOff + 4] = x
            verts[vOff + 5] = y0 + reachDelta

            val cOff = i * 3
            colors[cOff] = whiteWithAlpha(alpha)
            colors[cOff + 1] = whiteWithAlpha(alpha * GraphGeometry.BAND_GRADIENT_MID_RATIO)
            colors[cOff + 2] = clearWhite
        }

        canvas.save()
        canvas.clipPath(bandPath)
        canvas.drawVertices(
            Canvas.VertexMode.TRIANGLES,
            sampleCount * 6,
            verts,
            0,
            null,
            0,
            colors,
            0,
            indices,
            0,
            indices.size,
            meshPaint
        )
        canvas.restore()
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
