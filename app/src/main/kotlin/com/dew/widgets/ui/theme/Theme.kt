package com.dew.widgets.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val FallbackLightColorScheme = lightColorScheme()
private val FallbackDarkColorScheme = darkColorScheme()

@Immutable
data class DewSurfaces(
    val page: Color,
    val card: Color,
    val control: Color
)

private val LocalDewSurfaces = staticCompositionLocalOf {
    DewSurfaces(
        page = FallbackLightColorScheme.surfaceContainer,
        card = FallbackLightColorScheme.surfaceContainerLowest,
        control = FallbackLightColorScheme.surfaceContainerHigh
    )
}

object DewTheme {
    val surfaces: DewSurfaces
        @Composable
        @ReadOnlyComposable
        get() = LocalDewSurfaces.current
}

@Composable
fun DewWidgetsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDarkColorScheme
        else -> FallbackLightColorScheme
    }

    val surfaces = if (darkTheme) {
        DewSurfaces(
            page = colorScheme.surfaceContainerLowest,
            card = colorScheme.surfaceContainerHigh,
            control = colorScheme.surfaceContainerHighest
        )
    } else {
        DewSurfaces(
            page = colorScheme.surfaceContainer,
            card = colorScheme.surfaceContainerLowest,
            control = colorScheme.surfaceContainerHigh
        )
    }

    CompositionLocalProvider(LocalDewSurfaces provides surfaces) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
