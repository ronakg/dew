package com.dew.widgets.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dew.widgets.R

@OptIn(ExperimentalTextApi::class)
private fun googleSansFlex(roundness: Float): FontFamily = FontFamily(
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(400),
            FontVariation.Setting("ROND", roundness)
        )
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(500),
            FontVariation.Setting("ROND", roundness)
        )
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(600),
            FontVariation.Setting("ROND", roundness)
        )
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(700),
            FontVariation.Setting("ROND", roundness)
        )
    )
)

val GoogleSansFlexFamily = googleSansFlex(roundness = 0f)
val GoogleSansFlexNumeralsFamily = googleSansFlex(roundness = 50f)
val GoogleSansFlexRoundedFamily = googleSansFlex(roundness = 100f)

private val BaseTypography = Typography()

val Typography = BaseTypography.copy(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = GoogleSansFlexRoundedFamily),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = GoogleSansFlexRoundedFamily),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = GoogleSansFlexRoundedFamily),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = GoogleSansFlexRoundedFamily),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = GoogleSansFlexRoundedFamily),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = GoogleSansFlexRoundedFamily),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = GoogleSansFlexRoundedFamily),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = GoogleSansFlexRoundedFamily),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = GoogleSansFlexFamily),
    bodyLarge = TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.25.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
    ),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = GoogleSansFlexFamily),
    labelLarge = TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum"
    ),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = GoogleSansFlexFamily),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = GoogleSansFlexFamily)
)
