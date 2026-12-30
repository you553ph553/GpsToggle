package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class GpsExtendedColors(
    val activeAccent: Color,
    val activeContainer: Color,
    val activeGlow: Color,
    val onActiveAccent: Color,
    val inactiveRing: Color,
    val inactiveButtonBg: Color,
    val inactiveIcon: Color,
    val warningAccent: Color,
    val warningContainer: Color,
    val warningBorder: Color,
    val onWarningContainer: Color,
    val terminalBackground: Color,
    val terminalText: Color,
    val cardBorder: Color,
    val isDark: Boolean,
)

private val DarkExtendedColors = GpsExtendedColors(
    activeAccent = SignalEmerald,
    activeContainer = SignalEmeraldContainerDark,
    activeGlow = SignalEmeraldGlowDark,
    onActiveAccent = Color(0xFF042117),
    inactiveRing = InactiveRingDark,
    inactiveButtonBg = InactiveButtonDark,
    inactiveIcon = InactiveIconDark,
    warningAccent = AmberWarningDark,
    warningContainer = AmberContainerDark,
    warningBorder = AmberOutlineDark,
    onWarningContainer = OnAmberDark,
    terminalBackground = TerminalBgDark,
    terminalText = TerminalTextDark,
    cardBorder = ObsidianOutline,
    isDark = true,
)

private val LightExtendedColors = GpsExtendedColors(
    activeAccent = SignalEmeraldLight,
    activeContainer = SignalEmeraldContainerLight,
    activeGlow = SignalEmeraldBrightLight,
    onActiveAccent = Color.White,
    inactiveRing = InactiveRingLight,
    inactiveButtonBg = InactiveButtonLight,
    inactiveIcon = InactiveIconLight,
    warningAccent = AmberWarningLight,
    warningContainer = AmberContainerLight,
    warningBorder = AmberOutlineLight,
    onWarningContainer = OnAmberLight,
    terminalBackground = TerminalBgLight,
    terminalText = TerminalTextLight,
    cardBorder = AlabasterOutline,
    isDark = false,
)

val LocalGpsColors = staticCompositionLocalOf { DarkExtendedColors }

private val DarkColorScheme = darkColorScheme(
    primary = SignalEmerald,
    onPrimary = Color(0xFF042117),
    primaryContainer = SignalEmeraldContainerDark,
    onPrimaryContainer = SignalEmerald,
    secondary = ObsidianTextSecondary,
    onSecondary = ObsidianCanvas,
    tertiary = AmberWarningDark,
    background = ObsidianCanvas,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianTextSecondary,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline,
)

private val LightColorScheme = lightColorScheme(
    primary = SignalEmeraldLight,
    onPrimary = Color.White,
    primaryContainer = SignalEmeraldContainerLight,
    onPrimaryContainer = OnEmeraldContainerLight,
    secondary = AlabasterTextSecondary,
    onSecondary = Color.White,
    tertiary = AmberWarningLight,
    background = AlabasterCanvas,
    onBackground = AlabasterTextPrimary,
    surface = AlabasterSurface,
    onSurface = AlabasterTextPrimary,
    surfaceVariant = AlabasterSurfaceHigh,
    onSurfaceVariant = AlabasterTextSecondary,
    outline = AlabasterOutline,
    outlineVariant = AlabasterOutline,
)

private val GpsShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun GpsToggleTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalGpsColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = GpsTypography,
            shapes = GpsShapes,
            content = content,
        )
    }
}
