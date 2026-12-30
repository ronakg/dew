package com.dew.widgets.widgets

import android.os.Build
import com.dew.widgets.data.DailyForecast
import com.dew.widgets.widgets.GraphGeometry.GraphPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class CurveGraphGeometryTest {

    private val rainyWeek: List<DailyForecast> = listOf(
        DailyForecast("2026-12-30", 0, 18.0, 8.0, 10),
        DailyForecast("2026-12-31", 3, 21.0, 10.0, 20),
        DailyForecast("2027-01-01", 61, 14.0, 7.0, 65),
        DailyForecast("2027-01-02", 63, 11.0, 4.0, 80),
        DailyForecast("2027-01-03", 51, 16.0, 7.0, 35),
        DailyForecast("2027-01-04", 0, 22.0, 11.0, 10),
        DailyForecast("2027-01-05", 0, 24.0, 13.0, 5)
    )

    private val dryWeek: List<DailyForecast> = List(7) { idx ->
        DailyForecast("2026-12-${24 + idx}", 0, 22.0, 10.0, 5)
    }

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

        val expectedCenter = topPad + (heightPx - topPad - bottomPad) * 0.5f
        assertEquals(expectedCenter, GraphGeometry.temperatureToY(50f, 50f, 50f, topPad, bottomPad, heightPx), 0.01f)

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
    fun columnCenters_alignInLtrAndMirrorCleanlyInRtl() {
        assertEquals(22.2857f, GraphGeometry.columnCenterX(0, count = 7, width = 312f, isRtl = false), 0.01f)
        assertEquals(156f, GraphGeometry.columnCenterX(3, count = 7, width = 312f, isRtl = false), 0.01f)
        assertEquals(500f, GraphGeometry.columnCenterX(3, count = 7, width = 1000f, isRtl = false), 0.01f)

        // RTL mirrors index 0 to the rightmost column and last index to the leftmost column
        assertEquals(
            GraphGeometry.columnCenterX(6, count = 7, width = 312f, isRtl = false),
            GraphGeometry.columnCenterX(0, count = 7, width = 312f, isRtl = true),
            0.01f
        )
        assertEquals(
            GraphGeometry.columnCenterX(0, count = 7, width = 312f, isRtl = false),
            GraphGeometry.columnCenterX(6, count = 7, width = 312f, isRtl = true),
            0.01f
        )
        assertEquals(
            GraphGeometry.columnCenterX(4, count = 5, width = 250f, isRtl = false),
            GraphGeometry.columnCenterX(0, count = 5, width = 250f, isRtl = true),
            0.01f
        )
    }

    private fun BitmapBudget.totalBytesForDays(dayCount: Int): Long =
        curveMaxBytes +
            locationLabelMaxBytes +
            dayLabelMaxBytes * dayCount +
            dateRowMaxBytes +
            rainRowMaxBytes +
            rainGraphMaxBytes

    @Test
    fun fitFontSizeToWidth_clampsWideFourCharTempsWithoutDroppingBelowFloor() {
        // Fits comfortably -> unchanged
        assertEquals(
            26f,
            GraphGeometry.fitFontSizeToWidth(desiredSizePx = 26f, measuredMaxWidthPx = 42f, allowedWidthPx = 56f, minSizePx = 16f),
            0.01f
        )
        // "104°" / "-18°" exceeds narrow column -> shrinks proportionally
        assertEquals(
            20f,
            GraphGeometry.fitFontSizeToWidth(desiredSizePx = 26f, measuredMaxWidthPx = 52f, allowedWidthPx = 40f, minSizePx = 16f),
            0.01f
        )
        // Extreme squeeze respects minimum legibility floor
        assertEquals(
            16f,
            GraphGeometry.fitFontSizeToWidth(desiredSizePx = 26f, measuredMaxWidthPx = 120f, allowedWidthPx = 20f, minSizePx = 16f),
            0.01f
        )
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
        val (spaciousR, _) = GraphGeometry.todayDotMetrics(diurnalGapPx = 40f, scale = scale, isSpacious = true)
        val (tightR, tightStroke) = GraphGeometry.todayDotMetrics(diurnalGapPx = 12f, scale = scale)

        assertEquals(GraphGeometry.TODAY_NODE_RADIUS * scale, wideR, 0.01f)
        assertEquals(GraphGeometry.TODAY_NODE_STROKE * scale, wideStroke, 0.01f)
        assertEquals(GraphGeometry.SPACIOUS_TODAY_NODE_RADIUS * scale, spaciousR, 0.01f)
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
        assertTrue(GraphGeometry.slopeLiftPx(highPts, 0, isHigh = true, scale = scale) > 0f)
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

        assertEquals(
            "Denver, CO · 2h",
            GraphGeometry.ellipsizePreservingSuffix("Denver, CO", " · 2h", 200f, measure)
        )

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
    fun constrainedBitmapSizeAndAspectCompensation_preserveBudgetsPortraitRailAndWideStripAspect() {
        // Legacy API 26-27 (2 buckets): curve + vertical rail stay within 512 KiB total and rail stays portrait
        val legacyBudget = GraphGeometry.resolveBitmapBudget(
            sdkInt = Build.VERSION_CODES.O,
            sizeBucketCount = 2,
            dayCount = 7,
            showDates = false,
            rainMode = RainDisplayMode.TEXT,
            useTopBar = false
        )
        val (cwLegacy, chLegacy) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = 900,
            requestedHeightPx = 300,
            layerCount = GraphGeometry.CURVE_LAYER_COUNT,
            maxTotalBytes = legacyBudget.curveMaxBytes,
            minWidthPx = 120,
            minHeightPx = 36
        )
        val (lwLegacy, lhLegacy) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = 64,
            requestedHeightPx = 280,
            layerCount = 1,
            maxTotalBytes = legacyBudget.locationLabelMaxBytes,
            minWidthPx = 16,
            minHeightPx = 32
        )
        val curveLegacyBytes = GraphGeometry.CURVE_LAYER_COUNT.toLong() * cwLegacy * chLegacy * 4L
        val labelLegacyBytes = lwLegacy.toLong() * lhLegacy * 4L
        assertTrue(curveLegacyBytes <= legacyBudget.curveMaxBytes)
        assertTrue(labelLegacyBytes <= legacyBudget.locationLabelMaxBytes)
        assertTrue((curveLegacyBytes + labelLegacyBytes) * 2L <= GraphGeometry.LEGACY_TOTAL_IPC_MAX_BYTES)
        assertTrue("label $lwLegacy x $lhLegacy should remain portrait", lhLegacy > lwLegacy)

        // Foldable 6-bucket wide strip: constrainedBitmapSize respects byte cap and aspectCompensationScaleX
        // restores exact 1:1 display aspect under FillBounds when minHeightPx clamps height.
        val foldable6Budget = GraphGeometry.resolveBitmapBudget(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            sizeBucketCount = 6,
            dayCount = 7,
            showDates = true,
            rainMode = RainDisplayMode.BAR_GRAPH,
            useTopBar = true
        )
        val reqRowW = 1400
        val reqRowH = 34
        val (rw, rh) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = reqRowW,
            requestedHeightPx = reqRowH,
            layerCount = 1,
            maxTotalBytes = foldable6Budget.dateRowMaxBytes,
            minWidthPx = 120,
            minHeightPx = 16
        )
        assertTrue(rw.toLong() * rh.toLong() * 4L <= foldable6Budget.dateRowMaxBytes)
        val scaleXComp = GraphGeometry.aspectCompensationScaleX(rw, rh, reqRowW, reqRowH)
        val fillStretchX = reqRowW.toFloat() / rw.toFloat()
        val fillStretchY = reqRowH.toFloat() / rh.toFloat()
        // Drawn textScaleX * FillBounds horizontal stretch matches FillBounds vertical stretch (1:1 aspect)
        assertEquals(fillStretchY, scaleXComp * fillStretchX, 0.02f)

        val (gw, gh) = GraphGeometry.constrainedBitmapSize(
            requestedWidthPx = 1500,
            requestedHeightPx = 140,
            layerCount = GraphGeometry.RAIN_GRAPH_LAYER_COUNT,
            maxTotalBytes = foldable6Budget.rainGraphMaxBytes,
            minWidthPx = 120,
            minHeightPx = 32
        )
        assertTrue(
            GraphGeometry.RAIN_GRAPH_LAYER_COUNT.toLong() * gw * gh * 4L <= foldable6Budget.rainGraphMaxBytes
        )
    }

    @Test
    fun resolveBitmapBudget_enforcesIpcCeilingsAcrossApiLevelsAndFoldableBuckets() {
        val sdks = listOf(
            Build.VERSION_CODES.O,
            Build.VERSION_CODES.P,
            Build.VERSION_CODES.Q,
            Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        val bucketsList = listOf(1, 2, 3, 4, 6)
        val dayCounts = listOf(5, 7)

        for (sdk in sdks) {
            for (buckets in bucketsList) {
                for (days in dayCounts) {
                    for (rainMode in RainDisplayMode.entries) {
                        for (useTopBar in listOf(false, true)) {
                            for (showDates in listOf(false, true)) {
                                val budget = GraphGeometry.resolveBitmapBudget(
                                    sdkInt = sdk,
                                    sizeBucketCount = buckets,
                                    dayCount = days,
                                    showDates = showDates,
                                    rainMode = rainMode,
                                    useTopBar = useTopBar
                                )
                                val totalBytes = budget.totalBytesForDays(days) * buckets
                                val cap = if (sdk < Build.VERSION_CODES.P) {
                                    GraphGeometry.LEGACY_TOTAL_IPC_MAX_BYTES
                                } else {
                                    GraphGeometry.MODERN_TOTAL_IPC_MAX_BYTES
                                }
                                assertTrue(
                                    "sdk=$sdk buckets=$buckets days=$days rain=$rainMode topBar=$useTopBar dates=$showDates: total=$totalBytes > cap=$cap",
                                    totalBytes <= cap
                                )
                                if (sdk < Build.VERSION_CODES.Q) {
                                    assertEquals(0L, budget.dayLabelMaxBytes)
                                    assertEquals(0L, budget.dateRowMaxBytes)
                                    assertEquals(0L, budget.rainRowMaxBytes)
                                }
                                if (sdk < Build.VERSION_CODES.P) {
                                    assertEquals(0L, budget.rainGraphMaxBytes)
                                }
                            }
                        }
                    }
                }
            }
        }

        val tablet1Bucket = GraphGeometry.resolveBitmapBudget(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            sizeBucketCount = 1,
            dayCount = 7,
            showDates = true,
            rainMode = RainDisplayMode.BAR_GRAPH,
            useTopBar = true
        )
        val foldable4Bucket = GraphGeometry.resolveBitmapBudget(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            sizeBucketCount = 4,
            dayCount = 7,
            showDates = true,
            rainMode = RainDisplayMode.BAR_GRAPH,
            useTopBar = true
        )
        assertTrue(tablet1Bucket.totalBytesForDays(7) <= GraphGeometry.MODERN_SINGLE_BUCKET_CAP_BYTES)
        assertTrue(tablet1Bucket.curveMaxBytes > foldable4Bucket.curveMaxBytes)
        assertTrue(foldable4Bucket.totalBytesForDays(7) * 4L <= GraphGeometry.MODERN_TOTAL_IPC_MAX_BYTES)
    }

    @Test
    fun resolveLayout_adaptsColumnsVerticalChromeRainTiersAndFontScales() {
        // 1. Narrow cover screen (236x172) drops 7 -> 5 days
        val coverLayout = WidgetTokens.resolveLayout(
            widthDp = 236f,
            heightDp = 172f,
            fontScale = 1.0f,
            days = rainyWeek,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertEquals(5, coverLayout.dayCount)
        assertFalse(coverLayout.useTopBar)
        assertFalse(coverLayout.showDates)
        assertEquals(RainDisplayMode.TEXT, coverLayout.rainMode)

        // 2. Short landscape height (340x135) compacts rail slots and sheds rain % to protect curve
        val shortLayout = WidgetTokens.resolveLayout(
            widthDp = 340f,
            heightDp = 135f,
            fontScale = 1.0f,
            days = rainyWeek,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertFalse(shortLayout.isTall)
        assertFalse(shortLayout.isSpacious)
        assertEquals(WidgetTokens.COMPACT_PADDING_DP, shortLayout.cardPadDp)
        assertEquals(WidgetTokens.COMPACT_RAIL_REFRESH_HEIGHT_DP, shortLayout.railRefreshHeightDp)
        assertEquals(WidgetTokens.COMPACT_RAIL_PIN_SLOT_HEIGHT_DP, shortLayout.railPinSlotHeightDp)
        assertEquals(RainDisplayMode.NONE, shortLayout.rainMode)
        assertTrue("short curve height=${shortLayout.curveHeightDp} must stay readable", shortLayout.curveHeightDp >= 75f)

        // Short wide landscape (520x135) MUST NOT inflate to tall/spacious icons
        val shortWideLayout = WidgetTokens.resolveLayout(
            widthDp = 520f,
            heightDp = 135f,
            fontScale = 1.0f,
            days = rainyWeek,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertFalse(shortWideLayout.isTall)
        assertFalse(shortWideLayout.isSpacious)
        assertEquals(WidgetTokens.COMPACT_WEATHER_ICON_DP, shortWideLayout.weatherIconDp)

        // 3. Standard & Tall 4x2 (360x212 Pixel) preserves existing tall tokens and left rail
        val tallPixelLayout = WidgetTokens.resolveLayout(
            widthDp = 360f,
            heightDp = 212f,
            fontScale = 1.0f,
            days = rainyWeek,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertTrue(tallPixelLayout.isTall)
        assertFalse(tallPixelLayout.useTopBar)
        assertFalse(tallPixelLayout.showDates)
        assertEquals(7, tallPixelLayout.dayCount)
        assertEquals(WidgetTokens.TALL_RAIL_WIDTH_DP, tallPixelLayout.railWidthDp)
        assertEquals(WidgetTokens.TALL_WEATHER_ICON_DP, tallPixelLayout.weatherIconDp)
        assertEquals(WidgetTokens.TALL_DAY_FONT_DP, tallPixelLayout.dayRenderedDp, 0.01f)
        assertEquals(RainDisplayMode.TEXT, tallPixelLayout.rainMode)

        // 4. Expanded 4x3 (360x268) moves rail to top bar + enables short month/date under days
        val expanded4x3 = WidgetTokens.resolveLayout(
            widthDp = 360f,
            heightDp = 268f,
            fontScale = 1.0f,
            days = rainyWeek,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertTrue(expanded4x3.useTopBar)
        assertTrue(expanded4x3.showDates)
        assertTrue(expanded4x3.curveHeightDp >= WidgetTokens.CURVE_FLOOR_WITH_TOP_BAR_DP)
        assertEquals(0, expanded4x3.railWidthDp)
        assertEquals(7, expanded4x3.dayCount)
        assertEquals(RainDisplayMode.TEXT, expanded4x3.rainMode)

        // 4B. Wide tablet mid-height (540x240, 540x268) uses height-only chrome; 540x240 stays on left rail
        val tabletShort = WidgetTokens.resolveLayout(
            widthDp = 540f,
            heightDp = 240f,
            fontScale = 1.0f,
            days = rainyWeek,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertTrue(tabletShort.isTall)
        assertFalse(tabletShort.isSpacious)
        assertFalse(tabletShort.useTopBar)
        assertTrue(tabletShort.showDates)
        assertTrue(tabletShort.curveHeightDp >= WidgetTokens.CURVE_FLOOR_WITH_TOP_BAR_DP)

        val tabletMed = WidgetTokens.resolveLayout(
            widthDp = 540f,
            heightDp = 268f,
            fontScale = 1.0f,
            days = rainyWeek,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertTrue(tabletMed.isTall)
        assertFalse(tabletMed.isSpacious)
        assertTrue(tabletMed.useTopBar)
        assertTrue(tabletMed.showDates)
        assertTrue(tabletMed.curveHeightDp >= WidgetTokens.CURVE_FLOOR_WITH_TOP_BAR_DP)

        // 5. Tall 4x4 (360x350) upgrades rain % to BAR_GRAPH on API 28+, collapses to NONE on dry weeks
        val tall4x4Rainy = WidgetTokens.resolveLayout(
            widthDp = 360f,
            heightDp = 350f,
            fontScale = 1.0f,
            days = rainyWeek,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        val tall4x4Dry = WidgetTokens.resolveLayout(
            widthDp = 360f,
            heightDp = 350f,
            fontScale = 1.0f,
            days = dryWeek,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        val tall4x4Api26 = WidgetTokens.resolveLayout(
            widthDp = 360f,
            heightDp = 350f,
            fontScale = 1.0f,
            days = rainyWeek,
            sdkInt = Build.VERSION_CODES.O
        )
        assertTrue(tall4x4Rainy.isSpacious)
        assertTrue(tall4x4Rainy.useTopBar)
        assertTrue(tall4x4Rainy.showDates)
        assertEquals(RainDisplayMode.BAR_GRAPH, tall4x4Rainy.rainMode)
        assertEquals(RainDisplayMode.NONE, tall4x4Dry.rainMode)
        assertTrue("dry 4x4 curve must reclaim rain graph height", tall4x4Dry.curveHeightDp > tall4x4Rainy.curveHeightDp + 50f)
        // API 26-27 keeps BAR_GRAPH gated off to preserve 512 KiB Binder budget
        assertEquals(RainDisplayMode.TEXT, tall4x4Api26.rainMode)

        // 6. High fontScale (1.8x) on tall widget does NOT force compact padding/icons, and scales > 1.2x
        val tallLargeFont = WidgetTokens.resolveLayout(
            widthDp = 420f,
            heightDp = 280f,
            fontScale = 1.8f,
            days = rainyWeek,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertTrue(tallLargeFont.isSpacious)
        assertEquals(WidgetTokens.SPACIOUS_PADDING_DP, tallLargeFont.cardPadDp)
        assertEquals(GraphGeometry.MAX_BITMAP_FONT_SCALE, tallLargeFont.effectiveFontScale, 0.01f)
        // Bounded status text never clips at 2.0x fontScale
        val statusRendered2x = WidgetTokens.resolveLayout(
            widthDp = 360f,
            heightDp = 192f,
            fontScale = 2.0f,
            days = emptyList(),
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        ).statusFontSp * 2.0f
        assertTrue("statusRendered2x=$statusRendered2x must stay <= 16dp", statusRendered2x <= 16.05f)
    }

    @Test
    fun resolveLayout_sweepsWidthsHeightsAndFontScalesWithZeroPillOverflowOrRainFromHiddenDays() {
        // Rain only on day 6 (index 5) -> when narrow 5-day mode drops days 5..6, rain collapses to NONE
        val lateRainOnly = List(7) { idx ->
            DailyForecast("2026-12-${24 + idx}", 0, 20.0, 10.0, if (idx >= 5) 80 else 0)
        }
        val narrowLateRain = WidgetTokens.resolveLayout(
            widthDp = 236f,
            heightDp = 186f,
            fontScale = 1.0f,
            days = lateRainOnly,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertEquals(5, narrowLateRain.dayCount)
        assertEquals(RainDisplayMode.NONE, narrowLateRain.rainMode)

        // Shedding priority on borderline 240dp height at 1.5x font scale: rail stays on side to protect curve
        val tightTopBar = WidgetTokens.resolveLayout(
            widthDp = 360f,
            heightDp = 240f,
            fontScale = 1.5f,
            days = rainyWeek,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertFalse(tightTopBar.useTopBar)
        assertTrue(tightTopBar.showDates)
        assertEquals(RainDisplayMode.TEXT, tightTopBar.rainMode)

        // Borderline 5 -> 7 day flip where late rain only becomes visible in top-bar width
        val dayFlipLateRain = WidgetTokens.resolveLayout(
            widthDp = 280f,
            heightDp = 240f,
            fontScale = 1.0f,
            days = lateRainOnly,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertFalse(dayFlipLateRain.useTopBar)
        assertEquals(5, dayFlipLateRain.dayCount)
        assertEquals(RainDisplayMode.NONE, dayFlipLateRain.rainMode)

        // Borderline column growth where top-bar width uncaps row heights and drops curve below floor
        val columnGrowth = WidgetTokens.resolveLayout(
            widthDp = 335f,
            heightDp = 271f,
            fontScale = 1.2f,
            days = rainyWeek,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertFalse(columnGrowth.useTopBar)

        // Preserve higher-priority BAR_GRAPH in rail mode instead of shedding it to promote top bar
        val preserveRainGraph = WidgetTokens.resolveLayout(
            widthDp = 360f,
            heightDp = 310f,
            fontScale = 1.45f,
            days = rainyWeek,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertFalse(preserveRainGraph.useTopBar)
        assertEquals(RainDisplayMode.BAR_GRAPH, preserveRainGraph.rainMode)

        val widths = listOf(220f, 250f, 296f, 315f, 328f, 360f, 400f, 460f, 540f)
        val heights = listOf(135f, 172f, 195f, 240f, 280f, 320f, 360f)
        val scales = listOf(0.85f, 1.0f, 1.15f, 1.4f, 1.8f, 2.0f)
        for (w in widths) {
            for (h in heights) {
                for (s in scales) {
                    val layout = WidgetTokens.resolveLayout(
                        widthDp = w,
                        heightDp = h,
                        fontScale = s,
                        days = rainyWeek,
                        sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                    )
                    val colWidthDp = layout.paneWidthDp / layout.dayCount.toFloat()
                    val wedPillWidthDp = layout.dayFontSp * s * 2.09f + layout.dayPillHorizPadDp * 2f
                    assertTrue(
                        "w=$w h=$h s=$s days=${layout.dayCount}: wedPill=$wedPillWidthDp > colWidth=$colWidthDp",
                        wedPillWidthDp <= colWidthDp
                    )
                    assertTrue(
                        "w=$w h=$h s=$s: curveHeight=${layout.curveHeightDp} below floor",
                        layout.curveHeightDp >= WidgetTokens.CURVE_MIN_HEIGHT_DP
                    )
                    if (layout.useTopBar) {
                        assertTrue(
                            "w=$w h=$h s=$s: topBar curveHeight=${layout.curveHeightDp} below top-bar floor",
                            layout.curveHeightDp >= WidgetTokens.CURVE_FLOOR_WITH_TOP_BAR_DP
                        )
                    }
                }
            }
        }
    }

    @Test
    fun minReadableCurveHeightDp_matchesLabelPaddingAndScalesWithFontScale() {
        val standard1x = GraphGeometry.minReadableCurveHeightDp(isTall = false, isSpacious = false, effectiveFontScale = 1.0f)
        val (stdTop, stdBot) = GraphGeometry.tempLabelPaddingNeedPx(
            tempTextPx = GraphGeometry.TEMP_TODAY_FONT_DP,
            scale = 1f
        )
        assertEquals(2f * (stdTop + stdBot), standard1x, 0.01f)

        val tall1x = GraphGeometry.minReadableCurveHeightDp(isTall = true, isSpacious = false, effectiveFontScale = 1.0f)
        val spacious1x = GraphGeometry.minReadableCurveHeightDp(isTall = true, isSpacious = true, effectiveFontScale = 1.0f)
        val tall145x = GraphGeometry.minReadableCurveHeightDp(isTall = true, isSpacious = false, effectiveFontScale = 1.45f)
        assertTrue(standard1x < tall1x && tall1x < spacious1x)
        assertTrue(tall1x < tall145x)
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

    @Test
    fun evalCubicBezier_matchesEndpointsLinearXAndMonotoneBounds() {
        val pts = listOf(
            GraphPoint(20f, 100f),
            GraphPoint(80f, 40f),
            GraphPoint(140f, 95f),
            GraphPoint(200f, 25f)
        )
        val segs = GraphGeometry.monotoneCubicSegments(pts)

        for (i in segs.indices) {
            val p0 = pts[i]
            val s = segs[i]
            assertEquals(p0.y, GraphGeometry.evalCubicBezier(p0.y, s.c1y, s.c2y, s.endY, 0f), 1e-4f)
            assertEquals(s.endY, GraphGeometry.evalCubicBezier(p0.y, s.c1y, s.c2y, s.endY, 1f), 1e-4f)

            val minY = minOf(p0.y, s.endY)
            val maxY = maxOf(p0.y, s.endY)
            for (k in 0..12) {
                val t = k / 12f
                val bx = GraphGeometry.evalCubicBezier(p0.x, s.c1x, s.c2x, s.endX, t)
                val linearX = p0.x + (s.endX - p0.x) * t
                assertEquals("Fritsch-Carlson x(t) must be strictly linear", linearX, bx, 1e-3f)

                val by = GraphGeometry.evalCubicBezier(p0.y, s.c1y, s.c2y, s.endY, t)
                assertTrue("by=$by outside [$minY, $maxY]", by in (minY - 0.01f)..(maxY + 0.01f))
            }
        }
    }

    @Test
    fun bandIntensityFactor_enforcesRangeMonotonicitySpanDampeningAndFlatContinuity() {
        val flatExpected = GraphGeometry.BAND_GRADIENT_FLAT_NORM.pow(GraphGeometry.BAND_GRADIENT_GAMMA)

        // 1. Flat week continuity: spanC == 0 (or negative) matches spanC -> 0+ continuously
        val flatLow = GraphGeometry.bandIntensityFactor(0f, spanC = 0f)
        val flatHigh = GraphGeometry.bandIntensityFactor(1f, spanC = 0f)
        val flatNeg = GraphGeometry.bandIntensityFactor(1f, spanC = -2f)
        val nearZeroHi = GraphGeometry.bandIntensityFactor(1f, spanC = 1e-3f)
        val nearZeroLo = GraphGeometry.bandIntensityFactor(0f, spanC = 1e-3f)
        assertEquals(flatExpected, flatLow, 1e-5f)
        assertEquals(flatExpected, flatHigh, 1e-5f)
        assertEquals(flatExpected, flatNeg, 1e-5f)
        assertEquals(flatLow, nearZeroHi, 1e-3f)
        assertEquals(flatLow, nearZeroLo, 1e-3f)

        // 2. Full-range week (>= 4.5°C span): hits exact 0f and 1f endpoints and rises monotonically
        val minEnd = GraphGeometry.bandIntensityFactor(0f, spanC = 20f)
        val midPoint = GraphGeometry.bandIntensityFactor(0.5f, spanC = 20f)
        val maxEnd = GraphGeometry.bandIntensityFactor(1f, spanC = 20f)
        assertEquals(0f, minEnd, 1e-5f)
        assertEquals(1f, maxEnd, 1e-5f)
        assertTrue(minEnd < midPoint && midPoint < maxEnd)

        // 3. Narrow week dampening (2.0°C < 4.5°C): stays compressed around midpoint instead of hitting 0/1
        val narrowMin = GraphGeometry.bandIntensityFactor(0f, spanC = 2f)
        val narrowMax = GraphGeometry.bandIntensityFactor(1f, spanC = 2f)
        assertTrue("narrowMin=$narrowMin should stay > 0.10", narrowMin > 0.10f)
        assertTrue("narrowMax=$narrowMax should stay < 0.85", narrowMax < 0.85f)
        assertTrue(narrowMin < narrowMax)

        // 4. Out-of-bounds normalized inputs clamp cleanly to [0, 1]
        assertEquals(0f, GraphGeometry.bandIntensityFactor(-0.5f, spanC = 20f), 1e-5f)
        assertEquals(1f, GraphGeometry.bandIntensityFactor(1.5f, spanC = 20f), 1e-5f)

        // 5. V3 alpha/reach bounds: worst-case simultaneous peak overlap stays strictly inside fading tail past mid-stop
        assertTrue(GraphGeometry.BAND_GRADIENT_FLOOR_ALPHA in 0f..GraphGeometry.BAND_GRADIENT_PEAK_ALPHA)
        assertTrue(GraphGeometry.BAND_GRADIENT_MIN_REACH in 0f..GraphGeometry.BAND_GRADIENT_MAX_REACH)
        val peakTailStart = GraphGeometry.BAND_GRADIENT_MAX_REACH * GraphGeometry.BAND_GRADIENT_MID_STOP
        assertTrue(
            "Both halves' high-opacity core (0..midStop) must never overlap: 2 * $peakTailStart < 1.0",
            peakTailStart * 2f < 1f
        )
    }
}
