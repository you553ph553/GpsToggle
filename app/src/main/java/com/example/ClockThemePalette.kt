package com.example

import androidx.compose.ui.graphics.Color

/**
 * Color tokens dedicated to rendering the clock face across both Android Auto (Canvas)
 * and the phone live preview (Compose).
 */
data class ClockColorsArgb(
    val outerTop: Int,
    val outerBottom: Int,
    val innerSurface: Int,
    val outerRim: Int,
    val innerRim: Int,
    val hourColor: Int,
    val minuteColor: Int,
    val accent: Int,
    val secondaryAccent: Int,
    val onSecondaryAccent: Int,
    val datePillBg: Int,
    val dateDayText: Int,
    val dateText: Int,
    val numeralColor: Int,
    val trackColor: Int,
    val swatchPrimary: Int,
    val swatchSecondary: Int,
)

internal object ClockThemePalette {

    fun swatchPreviewColors(theme: ClockColorTheme, fallbackPrimary: Int, fallbackSecondary: Int): Pair<Int, Int> {
        return when (theme) {
            ClockColorTheme.DYNAMIC -> fallbackPrimary to fallbackSecondary
            ClockColorTheme.OCEAN -> 0xFF1E88E5.toInt() to 0xFF4DD0E1.toInt()
            ClockColorTheme.CORAL -> 0xFFE65A4F.toInt() to 0xFFFFB74D.toInt()
            ClockColorTheme.EMERALD -> 0xFF1E9E63.toInt() to 0xFF81C995.toInt()
            ClockColorTheme.AMETHYST -> 0xFF7C4DFF.toInt() to 0xFFF48FB1.toInt()
            ClockColorTheme.AMBER -> 0xFFF59E0B.toInt() to 0xFFFFE082.toInt()
            ClockColorTheme.MONO -> 0xFFECEFF1.toInt() to 0xFF455A64.toInt()
        }
    }

    fun resolve(
        theme: ClockColorTheme,
        face: ClockFace,
        basePalette: ExpressiveColors,
        isDarkMode: Boolean,
        opacity: Float,
    ): ClockColorsArgb {
        val (primary, secondary, onSecondary, surfaceDark, surfaceLight) = when (theme) {
            ClockColorTheme.DYNAMIC -> ThemeSeed(
                primary = basePalette.primary,
                secondary = basePalette.tertiary,
                onSecondary = basePalette.onTertiaryContainer,
                surfaceDark = blendArgb(basePalette.surfaceTileOff, basePalette.secondaryContainer, 0.45f),
                surfaceLight = blendArgb(basePalette.secondaryContainer, android.graphics.Color.WHITE, 0.28f),
            )
            ClockColorTheme.OCEAN -> ThemeSeed(
                primary = if (isDarkMode) 0xFF7CC4FF.toInt() else 0xFF0A66C2.toInt(),
                secondary = if (isDarkMode) 0xFF4DD0E1.toInt() else 0xFF00838F.toInt(),
                onSecondary = if (isDarkMode) 0xFF062E35.toInt() else android.graphics.Color.WHITE,
                surfaceDark = 0xFF0E2439.toInt(),
                surfaceLight = 0xFFD9ECFF.toInt(),
            )
            ClockColorTheme.CORAL -> ThemeSeed(
                primary = if (isDarkMode) 0xFFFF9A8B.toInt() else 0xFFD1453A.toInt(),
                secondary = if (isDarkMode) 0xFFFFCF70.toInt() else 0xFFBF6D00.toInt(),
                onSecondary = if (isDarkMode) 0xFF3E2200.toInt() else android.graphics.Color.WHITE,
                surfaceDark = 0xFF331B1C.toInt(),
                surfaceLight = 0xFFFFE5DF.toInt(),
            )
            ClockColorTheme.EMERALD -> ThemeSeed(
                primary = if (isDarkMode) 0xFF76E0A7.toInt() else 0xFF157A4C.toInt(),
                secondary = if (isDarkMode) 0xFFB5E67A.toInt() else 0xFF4E7A16.toInt(),
                onSecondary = if (isDarkMode) 0xFF142A00.toInt() else android.graphics.Color.WHITE,
                surfaceDark = 0xFF102A21.toInt(),
                surfaceLight = 0xFFDDF5E8.toInt(),
            )
            ClockColorTheme.AMETHYST -> ThemeSeed(
                primary = if (isDarkMode) 0xFFC5B3FF.toInt() else 0xFF6538E6.toInt(),
                secondary = if (isDarkMode) 0xFFF48FB1.toInt() else 0xFFAD1457.toInt(),
                onSecondary = if (isDarkMode) 0xFF3B0820.toInt() else android.graphics.Color.WHITE,
                surfaceDark = 0xFF211839.toInt(),
                surfaceLight = 0xFFECE4FF.toInt(),
            )
            ClockColorTheme.AMBER -> ThemeSeed(
                primary = if (isDarkMode) 0xFFFFD57E.toInt() else 0xFFB46900.toInt(),
                secondary = if (isDarkMode) 0xFFFFAB70.toInt() else 0xFFC2410C.toInt(),
                onSecondary = if (isDarkMode) 0xFF3E1800.toInt() else android.graphics.Color.WHITE,
                surfaceDark = 0xFF2E2212.toInt(),
                surfaceLight = 0xFFFFF0CF.toInt(),
            )
            ClockColorTheme.MONO -> ThemeSeed(
                primary = if (isDarkMode) 0xFFFFFFFF.toInt() else 0xFF111318.toInt(),
                secondary = if (isDarkMode) 0xFFB0BEC5.toInt() else 0xFF455A64.toInt(),
                onSecondary = if (isDarkMode) 0xFF111318.toInt() else android.graphics.Color.WHITE,
                surfaceDark = 0xFF1D2026.toInt(),
                surfaceLight = 0xFFECEFF4.toInt(),
            )
        }

        val clampedOpacity = opacity.coerceIn(
            AppearancePreferences.MIN_CLOCK_OPACITY,
            AppearancePreferences.MAX_CLOCK_OPACITY,
        )
        val useLightText = isDarkMode || face == ClockFace.GLASS || face == ClockFace.MINIMAL
        val alphaInt = (clampedOpacity * 255f).toInt()

        val rawOuterTop: Int
        val rawOuterBottom: Int
        val rawInner: Int
        val outerRim: Int
        val innerRim: Int
        val hourColor: Int
        val minuteColor: Int
        val datePillBg: Int
        val dateDayText: Int
        val dateText: Int
        val numeralColor: Int
        val trackColor: Int

        when (face) {
            ClockFace.MOTO_LAYERED -> {
                rawOuterTop = if (isDarkMode) surfaceDark else surfaceLight
                rawOuterBottom = if (isDarkMode) blendArgb(surfaceDark, primary, 0.20f) else blendArgb(surfaceLight, primary, 0.24f)
                rawInner = if (isDarkMode) blendArgb(0xFF0E1014.toInt(), surfaceDark, 0.52f) else blendArgb(android.graphics.Color.WHITE, surfaceLight, 0.28f)
                outerRim = withAlpha(if (isDarkMode) primary else basePalette.outlineVariant, if (isDarkMode) 76 else 115)
                innerRim = withAlpha(primary, if (isDarkMode) 44 else 36)
                hourColor = if (isDarkMode) 0xFFF2F4F8.toInt() else 0xFF141820.toInt()
                minuteColor = primary
                datePillBg = if (isDarkMode) withAlpha(0xFF0A0C10.toInt(), 170) else withAlpha(android.graphics.Color.WHITE, 200)
                dateDayText = if (isDarkMode) 0xFFB8C0CC.toInt() else 0xFF475060.toInt()
                dateText = hourColor
                numeralColor = dateDayText
                trackColor = withAlpha(hourColor, if (isDarkMode) 56 else 44)
            }
            ClockFace.MOTO_RING -> {
                rawOuterTop = if (isDarkMode) blendArgb(0xFF101318.toInt(), surfaceDark, 0.72f) else blendArgb(android.graphics.Color.WHITE, surfaceLight, 0.42f)
                rawOuterBottom = rawOuterTop
                rawInner = if (isDarkMode) 0x00000000 else 0x00000000
                outerRim = withAlpha(primary, if (isDarkMode) 96 else 80)
                innerRim = withAlpha(primary, 38)
                hourColor = if (isDarkMode) 0xFFF6F8FC.toInt() else 0xFF131720.toInt()
                minuteColor = primary
                datePillBg = withAlpha(primary, if (isDarkMode) 48 else 32)
                dateDayText = if (isDarkMode) 0xFFC5CCD6.toInt() else 0xFF3E4756.toInt()
                dateText = hourColor
                numeralColor = dateDayText
                trackColor = withAlpha(primary, if (isDarkMode) 60 else 48)
            }
            ClockFace.MOTO_POSTER -> {
                // High-energy color-blocked Moto editorial poster face
                rawOuterTop = if (isDarkMode) blendArgb(primary, 0xFF0D0F14.toInt(), 0.28f) else primary
                rawOuterBottom = if (isDarkMode) blendArgb(secondary, 0xFF0D0F14.toInt(), 0.34f) else blendArgb(primary, secondary, 0.38f)
                rawInner = 0x00000000
                outerRim = withAlpha(android.graphics.Color.WHITE, 64)
                innerRim = 0x00000000
                val onPoster = if (isColorLight(rawOuterTop)) 0xFF10141C.toInt() else android.graphics.Color.WHITE
                hourColor = onPoster
                minuteColor = if (isColorLight(rawOuterTop)) blendArgb(0xFF10141C.toInt(), primary, 0.25f) else withAlpha(android.graphics.Color.WHITE, 232)
                datePillBg = if (isColorLight(rawOuterTop)) withAlpha(0xFF10141C.toInt(), 30) else withAlpha(android.graphics.Color.WHITE, 54)
                dateDayText = withAlpha(onPoster, 210)
                dateText = onPoster
                numeralColor = withAlpha(onPoster, 210)
                trackColor = withAlpha(onPoster, 80)
            }
            ClockFace.GLASS -> {
                rawOuterTop = withAlpha(blendArgb(0xFF141820.toInt(), surfaceDark, 0.35f), 142)
                rawOuterBottom = withAlpha(blendArgb(0xFF0A0D12.toInt(), primary, 0.14f), 118)
                rawInner = withAlpha(android.graphics.Color.WHITE, 18)
                outerRim = withAlpha(android.graphics.Color.WHITE, 110)
                innerRim = withAlpha(android.graphics.Color.WHITE, 40)
                hourColor = android.graphics.Color.WHITE
                minuteColor = if (theme == ClockColorTheme.MONO) 0xFFE2E8F0.toInt() else primary
                datePillBg = withAlpha(android.graphics.Color.WHITE, 40)
                dateDayText = 0xFFDCE3EC.toInt()
                dateText = android.graphics.Color.WHITE
                numeralColor = 0xFFDCE3EC.toInt()
                trackColor = withAlpha(android.graphics.Color.WHITE, 78)
            }
            ClockFace.MINIMAL -> {
                rawOuterTop = 0x00000000
                rawOuterBottom = 0x00000000
                rawInner = 0x00000000
                outerRim = 0x00000000
                innerRim = 0x00000000
                hourColor = if (useLightText) android.graphics.Color.WHITE else 0xFF141820.toInt()
                minuteColor = primary
                datePillBg = withAlpha(if (isDarkMode) 0xFF000000.toInt() else 0xFF1A1F28.toInt(), 110)
                dateDayText = 0xFFD8DEE8.toInt()
                dateText = android.graphics.Color.WHITE
                numeralColor = if (useLightText) 0xFFE5EAF2.toInt() else 0xFF3E4756.toInt()
                trackColor = withAlpha(hourColor, 85)
            }
        }

        val finalOuterTop = scaleAlpha(rawOuterTop, alphaInt)
        val finalOuterBottom = scaleAlpha(rawOuterBottom, alphaInt)
        val finalInner = scaleAlpha(rawInner, alphaInt)

        val (swatch1, swatch2) = swatchPreviewColors(theme, basePalette.primary, basePalette.tertiary)
        return ClockColorsArgb(
            outerTop = finalOuterTop,
            outerBottom = finalOuterBottom,
            innerSurface = finalInner,
            outerRim = outerRim,
            innerRim = innerRim,
            hourColor = hourColor,
            minuteColor = minuteColor,
            accent = primary,
            secondaryAccent = secondary,
            onSecondaryAccent = onSecondary,
            datePillBg = datePillBg,
            dateDayText = dateDayText,
            dateText = dateText,
            numeralColor = numeralColor,
            trackColor = trackColor,
            swatchPrimary = swatch1,
            swatchSecondary = swatch2,
        )
    }

    private fun scaleAlpha(color: Int, factorAlpha: Int): Int {
        val baseA = android.graphics.Color.alpha(color)
        if (baseA == 0) return color
        val scaled = ((baseA * factorAlpha) / 255).coerceIn(0, 255)
        return withAlpha(color, scaled)
    }

    private fun isColorLight(color: Int): Boolean {
        val r = android.graphics.Color.red(color) / 255.0
        val g = android.graphics.Color.green(color) / 255.0
        val b = android.graphics.Color.blue(color) / 255.0
        val lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
        return lum > 0.62
    }

    private data class ThemeSeed(
        val primary: Int,
        val secondary: Int,
        val onSecondary: Int,
        val surfaceDark: Int,
        val surfaceLight: Int,
    )
}

internal fun Int.toComposeColor(): Color = Color(this)
