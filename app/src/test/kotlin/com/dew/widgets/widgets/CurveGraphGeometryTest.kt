package com.dew.widgets.widgets

import android.os.Build
import com.dew.widgets.data.DailyForecast
import com.dew.widgets.widgets.GraphGeometry.GraphPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CurveGraphGeometryTest {

    @Test
    fun curveVerticalPaddingAndTemperatureToY_preserveLabelHeadroomAndCenterFlatWeeks() {
        val heightPx = 240f
        val scale = 2.0f
        val tempTextPx = 26f
        val (topPad, bottomPad) = GraphGeometry.curveVerticalPaddingPx(
            heightPx = heightPx,
            tempTextPx = tempTextPx,
            scale = scale
        )

        val haloHalf = (GraphGeometry.LABEL_HALO_STROKE_DP * 0.5f) * scale
        val expectedTopNeed = GraphGeometry.highLabelMinY(tempTextPx, haloHalf) +
            GraphGeometry.TODAY_LABEL_OFFSET_DP * scale
        val expectedBottomNeed = (heightPx - GraphGeometry.lowLabelMaxY(heightPx, tempTextPx, haloHalf)) +
            tempTextPx * GraphGeometry.TEMP_CAP_HEIGHT_FACTOR +
            GraphGeometry.TODAY_LABEL_OFFSET_DP * scale
        assertEquals(expectedTopNeed, topPad, 0.01f)
        assertEquals(expectedBottomNeed, bottomPad, 0.01f)
        assertTrue("topPad=$topPad must clear high cap height", topPad >= tempTextPx * GraphGeometry.TEMP_CAP_HEIGHT_FACTOR)
        assertTrue(
            "bottomPad=$bottomPad must clear low numeral bounds",
            bottomPad >= tempTextPx * (GraphGeometry.TEMP_CAP_HEIGHT_FACTOR + GraphGeometry.TEMP_DESCENT_FACTOR)
        )
        assertTrue("plotHeight must stay >= 32% of height", (heightPx - topPad - bottomPad) >= heightPx * 0.31f)

        val maxY = GraphGeometry.temperatureToY(66f, 42f, 66f, topPad, bottomPad, heightPx)
        val minY = GraphGeometry.temperatureToY(42f, 42f, 66f, topPad, bottomPad, heightPx)
        assertEquals(topPad, maxY, 0.01f)
        assertEquals(heightPx - bottomPad, minY, 0.01f)

        // Zero-range week centers vertically instead of pinning both curves to top edge
        val expectedCenter = topPad + (heightPx - topPad - bottomPad) * 0.5f
        assertEquals(expectedCenter, GraphGeometry.temperatureToY(50f, 50f, 50f, topPad, bottomPad, heightPx), 0.01f)

        // Unclamped Today high peak and low trough across legacy, standard, and retina scales
        for (testScale in listOf(0.7f, 1.0f, 2.0f, 3.0f)) {
            val testH = 115f * testScale
            val testText = GraphGeometry.TEMP_TALL_TODAY_FONT_DP * testScale
            val testHaloHalf = (GraphGeometry.LABEL_HALO_STROKE_DP * 0.5f) * testScale
            val (tPad, bPad) = GraphGeometry.curveVerticalPaddingPx(
                heightPx = testH,
                tempTextPx = testText,
                scale = testScale
            )
            val hMinY = GraphGeometry.highLabelMinY(testText, testHaloHalf)
            val hUnclamped = tPad - GraphGeometry.TODAY_LABEL_OFFSET_DP * testScale
            assertTrue("scale=$testScale: hUnclamped=$hUnclamped < hMinY=$hMinY", hUnclamped >= hMinY - 0.01f)

            val lMaxY = GraphGeometry.lowLabelMaxY(testH, testText, testHaloHalf)
            val lUnclamped = (testH - bPad) + testText * GraphGeometry.TEMP_CAP_HEIGHT_FACTOR +
                GraphGeometry.TODAY_LABEL_OFFSET_DP * testScale
            assertTrue("scale=$testScale: lUnclamped=$lUnclamped > lMaxY=$lMaxY", lUnclamped <= lMaxY + 0.01f)
        }
    }

    @Test
    fun columnCenters_alignWithSevenEqualColumnsAcrossAnyWidth() {
        assertEquals(22.2857f, GraphGeometry.columnCenterX(0, count = 7, width = 312f), 0.01f)
        assertEquals(156f, GraphGeometry.columnCenterX(3, count = 7, width = 312f), 0.01f)
        assertEquals(500f, GraphGeometry.columnCenterX(3, count = 7, width = 1000f), 0.01f)
    }

    @Test
    fun monotoneCubicSegments_neverOvershootSharpExtrema() {
        val pts = listOf(
            GraphPoint(0f, 80f),
            GraphPoint(60f, 80f),
            GraphPoint(120f, 16f),
            GraphPoint(180f, 80f),
            GraphPoint(240f, 16f)
        )
        val segs = GraphGeometry.monotoneCubicSegments(pts)
        assertEquals(4, segs.size)

        for (i in segs.indices) {
            val minY = minOf(pts[i].y, pts[i + 1].y)
            val maxY = maxOf(pts[i].y, pts[i + 1].y)
            assertTrue("c1y=${segs[i].c1y} outside [$minY, $maxY]", segs[i].c1y in (minY - 0.01f)..(maxY + 0.01f))
            assertTrue("c2y=${segs[i].c2y} outside [$minY, $maxY]", segs[i].c2y in (minY - 0.01f)..(maxY + 0.01f))
        }
    }

    @Test
    fun todayDotMetrics_andTightSwingPush_adaptOnTightDiurnalSwings() {
        val scale = 2.0f
        val (wideR, wideStroke) = GraphGeometry.todayDotMetrics(diurnalGapPx = 40f, scale = scale)
        val (tightR, tightStroke) = GraphGeometry.todayDotMetrics(diurnalGapPx = 12f, scale = scale)

        assertEquals(GraphGeometry.TODAY_NODE_RADIUS * scale, wideR, 0.01f)
        assertEquals(GraphGeometry.TODAY_NODE_STROKE * scale, wideStroke, 0.01f)
        assertEquals(GraphGeometry.TIGHT_TODAY_NODE_RADIUS * scale, tightR, 0.01f)
        assertEquals(GraphGeometry.TIGHT_TODAY_NODE_STROKE * scale, tightStroke, 0.01f)
        assertTrue(tightR < wideR)

        assertEquals(0f, GraphGeometry.tightSwingLabelPushPx(diurnalGapPx = 30f, scale = scale), 0.01f)
        assertTrue(GraphGeometry.tightSwingLabelPushPx(diurnalGapPx = 6f, scale = scale) > 0f)
    }

    @Test
    fun slopeLiftAndClampLabelX_preventSteepCurveAndEdgeClipping() {
        val scale = 2.0f
        val highPts = listOf(GraphPoint(20f, 90f), GraphPoint(60f, 30f), GraphPoint(100f, 90f))
        // Index 0 has much higher neighbor (smaller y=30), so High label lifts upward
        assertTrue(GraphGeometry.slopeLiftPx(highPts, 0, isHigh = true, scale = scale) > 0f)
        // Peak at index 1 has lower neighbors (larger y=90), so High label does not need upward lift
        assertEquals(0f, GraphGeometry.slopeLiftPx(highPts, 1, isHigh = true, scale = scale), 0.01f)

        val clampedLeft = GraphGeometry.clampLabelX(centerX = 10f, halfTextWidth = 18f, haloHalfPx = 3.5f, width = 300f)
        val clampedRight = GraphGeometry.clampLabelX(centerX = 292f, halfTextWidth = 18f, haloHalfPx = 3.5f, width = 300f)
        assertTrue("clampedLeft=$clampedLeft must clear halfText+halo", clampedLeft >= 22.5f)
        assertTrue("clampedRight=$clampedRight must clear right edge", clampedRight <= 277.5f)
    }

    @Test
    fun ellipsizePreservingSuffix_keepsStaleAgeSuffixVisibleOnLongCities() {
        val charWidth = 8f
        val measure: (String) -> Float = { it.length * charWidth }

        // Fits without truncation
        assertEquals(
            "Denver, CO · 2h",
            GraphGeometry.ellipsizePreservingSuffix("Denver, CO", " · 2h", 200f, measure)
        )

        // Long city truncated while preserving " · 2h"
        val fitted = GraphGeometry.ellipsizePreservingSuffix(
            label = "San Francisco, CA",
            suffix = " · 2h",
            maxWidthPx = 12 * charWidth,
            measureWidth = measure
        )
        assertTrue("fitted='$fitted' must end with stale suffix", fitted.endsWith(" · 2h"))
        assertTrue("fitted='$fitted' must include ellipsis", fitted.contains("…"))
        assertTrue("fitted width must stay within budget", measure(fitted) <= 12 * charWidth)
    }

    @Test
    fun constrainedBitmapSize_capsCombinedCurveAndVerticalLabelWithinBinderBudgets() {
        // API 26-27: 3 curve layers (<= 224 KB) + 1 vertical label (<= 32 KB) <= 256 KB/orientation (<= 512 KB x2)
        val (cwLegacy, chLegacy) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = 900,
            requestedHeightPx = 300,
            layerCount = GraphGeometry.CURVE_LAYER_COUNT,
            maxTotalBytes = GraphGeometry.curveMaxBytes(Build.VERSION_CODES.O),
            minWidthPx = 120,
            minHeightPx = 36
        )
        val (lwLegacy, lhLegacy) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = 64,
            requestedHeightPx = 280,
            layerCount = 1,
            maxTotalBytes = GraphGeometry.labelMaxBytes(Build.VERSION_CODES.O),
            minWidthPx = 16,
            minHeightPx = 32
        )
        val curveLegacyBytes = GraphGeometry.CURVE_LAYER_COUNT.toLong() * cwLegacy * chLegacy * 4L
        val labelLegacyBytes = lwLegacy.toLong() * lhLegacy * 4L
        assertTrue(curveLegacyBytes <= GraphGeometry.LEGACY_CURVE_MAX_BYTES)
        assertTrue(labelLegacyBytes <= GraphGeometry.LEGACY_LABEL_MAX_BYTES)
        assertTrue((curveLegacyBytes + labelLegacyBytes) * 2L <= 512 * 1024)
        // Portrait vertical label stays portrait (never distorted to 120px landscape width)
        assertTrue("label $lwLegacy x $lhLegacy should remain portrait", lhLegacy > lwLegacy)

        // API 28+: 3 curve layers (<= 2.0 MiB) + 1 vertical label (<= 128 KiB) stays >1 MB below 720p ceiling
        val (cwModern, chModern) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = 1200,
            requestedHeightPx = 400,
            layerCount = GraphGeometry.CURVE_LAYER_COUNT,
            maxTotalBytes = GraphGeometry.curveMaxBytes(Build.VERSION_CODES.UPSIDE_DOWN_CAKE),
            minWidthPx = 120,
            minHeightPx = 36
        )
        val curveModernBytes = GraphGeometry.CURVE_LAYER_COUNT.toLong() * cwModern * chModern * 4L
        assertTrue(curveModernBytes <= GraphGeometry.MODERN_CURVE_MAX_BYTES)

        // API 26-28 adds zero day/rain bitmap overhead (Glance Text fallback)
        assertEquals(0L, GraphGeometry.dayLabelMaxBytes(Build.VERSION_CODES.O))
        assertEquals(0L, GraphGeometry.rainRowMaxBytes(Build.VERSION_CODES.P))

        // API 29+ combined budget: curve + rail + 7*day + rain = 2352 KiB/orientation (< 2.3 MiB)
        val modernTotalPerOrientation = GraphGeometry.curveMaxBytes(Build.VERSION_CODES.Q) +
            GraphGeometry.labelMaxBytes(Build.VERSION_CODES.Q) +
            7L * GraphGeometry.dayLabelMaxBytes(Build.VERSION_CODES.Q) +
            GraphGeometry.rainRowMaxBytes(Build.VERSION_CODES.Q)
        assertTrue(modernTotalPerOrientation <= 2352 * 1024L)
    }

    @Test
    fun rowHeightHelpers_matchEstimateCurveHeightDp() {
        val standardLayout = WidgetTokens.resolveLayout(widthDp = 360f, heightDp = 186f, fontScale = 1.0f)
        val dryCurveHeight = GraphGeometry.estimateCurveHeightDp(186f, standardLayout, hasAnyRain = false)
        val wetCurveHeight = GraphGeometry.estimateCurveHeightDp(186f, standardLayout, hasAnyRain = true)
        assertEquals(WidgetTokens.ICON_RAIN_GAP_DP, standardLayout.iconRainGapDp)
        assertEquals(
            GraphGeometry.rainRowHeightDp(standardLayout) + standardLayout.iconRainGapDp,
            dryCurveHeight - wetCurveHeight,
            0.01f
        )
        assertTrue(GraphGeometry.dayRowHeightDp(standardLayout) > standardLayout.dayRenderedDp)

        val compactLayout = WidgetTokens.resolveLayout(widthDp = 360f, heightDp = 135f, fontScale = 1.0f)
        val dryCompact = GraphGeometry.estimateCurveHeightDp(135f, compactLayout, hasAnyRain = false)
        val wetCompact = GraphGeometry.estimateCurveHeightDp(135f, compactLayout, hasAnyRain = true)
        assertEquals(0, compactLayout.iconRainGapDp)
        assertEquals(GraphGeometry.rainRowHeightDp(compactLayout), dryCompact - wetCompact, 0.01f)
    }

    @Test
    fun resolveLayoutAndEstimateHeights_fitWedPillAcrossAllWidthsHeightsAndFontScales() {
        val tallWidePixelLayout = WidgetTokens.resolveLayout(widthDp = 400f, heightDp = 212f, fontScale = 1.0f)
        val tallPixelLayout = WidgetTokens.resolveLayout(widthDp = 360f, heightDp = 212f, fontScale = 1.0f)
        val standardLayout = WidgetTokens.resolveLayout(widthDp = 360f, heightDp = 186f, fontScale = 1.0f)
        val previewPhoneLayout = WidgetTokens.resolveLayout(widthDp = 328f, heightDp = 186f, fontScale = 1.0f)
        val narrowTallLayout = WidgetTokens.resolveLayout(widthDp = 296f, heightDp = 212f, fontScale = 1.0f)
        val compactHeightLayout = WidgetTokens.resolveLayout(widthDp = 360f, heightDp = 135f, fontScale = 1.0f)
        val tallLargeFontLayout = WidgetTokens.resolveLayout(widthDp = 360f, heightDp = 212f, fontScale = 1.8f)

        // Tall Pixel 4x2 scales proportionally and earns full 7dp pill pad on wide Pixel 11 Pro XL
        assertTrue(tallWidePixelLayout.isTall)
        assertEquals(WidgetTokens.TALL_DAY_PILL_HORIZ_PAD_DP, tallWidePixelLayout.dayPillHorizPadDp)
        assertEquals(WidgetTokens.TALL_DAY_FONT_DP, tallWidePixelLayout.dayRenderedDp, 0.01f)
        assertEquals(WidgetTokens.TALL_CURVE_TOP_GAP_DP, tallWidePixelLayout.curveTopGapDp)

        assertTrue(tallPixelLayout.isTall)
        assertEquals(WidgetTokens.TALL_RAIL_WIDTH_DP, tallPixelLayout.railWidthDp)
        assertEquals(WidgetTokens.TALL_WEATHER_ICON_DP, tallPixelLayout.weatherIconDp)
        assertEquals(WidgetTokens.TALL_DAY_FONT_DP, tallPixelLayout.dayRenderedDp, 0.01f)
        assertEquals(WidgetTokens.TALL_RAIN_FONT_DP, tallPixelLayout.rainBaseDp, 0.01f)
        assertEquals(WidgetTokens.TALL_RAIL_CITY_FONT_DP, tallPixelLayout.railCityFontDp, 0.01f)
        assertEquals(WidgetTokens.TALL_ROW_GAP_DP, tallPixelLayout.rowGapDp)
        assertEquals(WidgetTokens.TALL_ICON_RAIN_GAP_DP, tallPixelLayout.iconRainGapDp)

        // Mutually exclusive 3-tier partition: narrow or large fontScale disables tall tier
        assertFalse(standardLayout.isTall)
        assertFalse(narrowTallLayout.isTall)
        assertFalse(tallLargeFontLayout.isTall)
        assertEquals(WidgetTokens.RAIL_WIDTH_DP, narrowTallLayout.railWidthDp)
        assertEquals(WidgetTokens.RAIL_WIDTH_DP, tallLargeFontLayout.railWidthDp)

        assertEquals(WidgetTokens.DAY_FONT_DP, standardLayout.dayRenderedDp, 0.01f)
        assertEquals(WidgetTokens.DAY_FONT_DP, previewPhoneLayout.dayRenderedDp, 0.01f)
        assertEquals(WidgetTokens.DAY_PILL_HORIZ_PAD_DP, standardLayout.dayPillHorizPadDp)
        assertEquals(WidgetTokens.COMPACT_DAY_PILL_HORIZ_PAD_DP, narrowTallLayout.dayPillHorizPadDp)
        assertEquals(WidgetTokens.COMPACT_PADDING_DP, narrowTallLayout.cardPadDp)
        assertEquals(WidgetTokens.CARD_PADDING_DP - WidgetTokens.PANE_BOTTOM_OFFSET_DP, standardLayout.paneBottomPadDp)
        assertEquals(WidgetTokens.CARD_PADDING_DP - WidgetTokens.PANE_BOTTOM_OFFSET_DP, tallPixelLayout.paneBottomPadDp)
        assertEquals(WidgetTokens.COMPACT_PADDING_DP - WidgetTokens.PANE_BOTTOM_OFFSET_DP, compactHeightLayout.paneBottomPadDp)
        assertEquals(WidgetTokens.ROW_GAP_DP, standardLayout.rowGapDp)
        assertEquals(WidgetTokens.ICON_RAIN_GAP_DP, standardLayout.iconRainGapDp)
        assertEquals(WidgetTokens.COMPACT_ROW_GAP_DP, compactHeightLayout.rowGapDp)
        assertEquals(0, compactHeightLayout.iconRainGapDp)
        assertEquals(WidgetTokens.CURVE_TOP_GAP_DP, standardLayout.curveTopGapDp)
        assertEquals(WidgetTokens.CURVE_TOP_GAP_DP, compactHeightLayout.curveTopGapDp)

        // Exhaustive width x height x fontScale sweep verifying "Wed" (~2.09em Roboto Bold) + Today pill never clips
        val widths = listOf(220f, 250f, 296f, 315f, 328f, 360f, 400f, 448f)
        val heights = listOf(135f, 186f, 212f)
        val scales = listOf(1.0f, 1.15f, 1.8f)
        for (w in widths) {
            for (h in heights) {
                for (s in scales) {
                    val layout = WidgetTokens.resolveLayout(widthDp = w, heightDp = h, fontScale = s)
                    val colWidthDp = (w - layout.cardPadDp * 2f - layout.railWidthDp - layout.railGapDp) / 7f
                    val wedPillWidthDp = layout.dayFontSp * s * 2.09f + layout.dayPillHorizPadDp * 2f
                    assertTrue(
                        "width=$w height=$h scale=$s: wedPill=$wedPillWidthDp > colWidth=$colWidthDp",
                        wedPillWidthDp <= colWidthDp
                    )
                }
            }
        }

        // Rendered rain font size (rainFontSp * fontScale) stays capped at MAX_BITMAP_FONT_SCALE (1.2x)
        assertEquals(
            WidgetTokens.RAIN_FONT_DP * GraphGeometry.MAX_BITMAP_FONT_SCALE,
            tallLargeFontLayout.rainFontSp * 1.8f,
            0.05f
        )

        val rainyCurve = GraphGeometry.estimateCurveHeightDp(
            widgetHeightDp = 212f,
            layout = tallPixelLayout,
            hasAnyRain = true
        )
        val dryCurve = GraphGeometry.estimateCurveHeightDp(
            widgetHeightDp = 212f,
            layout = tallPixelLayout,
            hasAnyRain = false
        )
        val scaledFontCurve = GraphGeometry.estimateCurveHeightDp(
            widgetHeightDp = 186f,
            layout = tallLargeFontLayout,
            hasAnyRain = true
        )

        assertTrue("dryCurve=$dryCurve must exceed rainyCurve=$rainyCurve", dryCurve > rainyCurve)
        assertTrue("rainyCurve=$rainyCurve should exceed 100dp on 212dp Pixel 4x2", rainyCurve > 100f)
        assertTrue("scaledFontCurve=$scaledFontCurve must obey min floor", scaledFontCurve >= WidgetTokens.CURVE_MIN_HEIGHT_DP)
        assertEquals(
            186f - 24f - WidgetTokens.RAIL_REFRESH_HEIGHT_DP - WidgetTokens.RAIL_PIN_SLOT_HEIGHT_DP - WidgetTokens.RAIL_VERTICAL_PAD_DP,
            GraphGeometry.estimateRailLabelHeightDp(widgetHeightDp = 186f, cardPadDp = 12f),
            0.01f
        )
    }

    @Test
    fun rainChanceHelpers_hideBelowThresholdAndCollapseDryWeeks() {
        val dryDay = DailyForecast("2026-04-14", 0, 20.0, 10.0, 9)
        val wetDay = DailyForecast("2026-04-15", 61, 18.0, 9.0, 10)

        assertFalse(WidgetTokens.hasVisibleRain(listOf(dryDay)))
        assertTrue(WidgetTokens.hasVisibleRain(listOf(dryDay, wetDay)))
        assertEquals(" ", WidgetTokens.rainChanceText(dryDay))
        assertEquals("10%", WidgetTokens.rainChanceText(wetDay))
    }
}
