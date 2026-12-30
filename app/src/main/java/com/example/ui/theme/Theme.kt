package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Immutable
data class PixelSemanticColors(
    val warningAccent: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val terminalBackground: Color,
    val terminalText: Color,
    val isDark: Boolean,
)

private val DarkSemanticColors = PixelSemanticColors(
    warningAccent = PixelWarningDark,
    warningContainer = PixelWarningContainerDark,
    onWarningContainer = PixelOnWarningContainerDark,
    terminalBackground = PixelTerminalBgDark,
    terminalText = PixelTerminalTextDark,
    isDark = true,
)

private val LightSemanticColors = PixelSemanticColors(
    warningAccent = PixelWarningLight,
    warningContainer = PixelWarningContainerLight,
    onWarningContainer = PixelOnWarningContainerLight,
    terminalBackground = PixelTerminalBgLight,
    terminalText = PixelTerminalTextLight,
    isDark = false,
)

val LocalPixelColors = staticCompositionLocalOf { LightSemanticColors }

private val PixelDarkColorScheme = darkColorScheme(
    primary = PixelPrimaryDark,
    onPrimary = PixelOnPrimaryDark,
    primaryContainer = PixelPrimaryContainerDark,
    onPrimaryContainer = PixelOnPrimaryContainerDark,
    secondary = PixelSecondaryDark,
    onSecondary = PixelOnSecondaryDark,
    secondaryContainer = PixelSecondaryContainerDark,
    onSecondaryContainer = PixelOnSecondaryContainerDark,
    tertiary = PixelTertiaryDark,
    background = PixelBackgroundDark,
    onBackground = PixelOnSurfaceDark,
    surface = PixelSurfaceDark,
    onSurface = PixelOnSurfaceDark,
    surfaceContainerLow = PixelSurfaceContainerLowDark,
    surfaceContainer = PixelSurfaceContainerDark,
    surfaceContainerHigh = PixelSurfaceContainerHighDark,
    surfaceContainerHighest = PixelSurfaceContainerHighestDark,
    surfaceVariant = PixelSurfaceContainerHighDark,
    onSurfaceVariant = PixelOnSurfaceVariantDark,
    outline = PixelOutlineDark,
    outlineVariant = PixelOutlineVariantDark,
)

private val PixelLightColorScheme = lightColorScheme(
    primary = PixelPrimaryLight,
    onPrimary = PixelOnPrimaryLight,
    primaryContainer = PixelPrimaryContainerLight,
    onPrimaryContainer = PixelOnPrimaryContainerLight,
    secondary = PixelSecondaryLight,
    onSecondary = PixelOnSecondaryLight,
    secondaryContainer = PixelSecondaryContainerLight,
    onSecondaryContainer = PixelOnSecondaryContainerLight,
    tertiary = PixelTertiaryLight,
    background = PixelBackgroundLight,
    onBackground = PixelOnSurfaceLight,
    surface = PixelSurfaceLight,
    onSurface = PixelOnSurfaceLight,
    surfaceContainerLow = PixelSurfaceContainerLowLight,
    surfaceContainer = PixelSurfaceContainerLight,
    surfaceContainerHigh = PixelSurfaceContainerHighLight,
    surfaceContainerHighest = PixelSurfaceContainerHighestLight,
    surfaceVariant = PixelSurfaceContainerHighLight,
    onSurfaceVariant = PixelOnSurfaceVariantLight,
    outline = PixelOutlineLight,
    outlineVariant = PixelOutlineVariantLight,
)

private val PixelShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun GpsToggleTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val colorScheme = remember(context, configuration, darkTheme, dynamicColor) {
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> PixelDarkColorScheme
            else -> PixelLightColorScheme
        }
    }
    val baseSemantic = if (darkTheme) DarkSemanticColors else LightSemanticColors
    val semanticColors = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        baseSemantic.copy(terminalText = colorScheme.primary)
    } else {
        baseSemantic
    }

    CompositionLocalProvider(LocalPixelColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = GpsTypography,
            shapes = PixelShapes,
            content = content,
        )
    }
}
