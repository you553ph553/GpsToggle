package com.example

import androidx.compose.ui.graphics.Color

/**
 * Shared exact proportions for the Moto Duo overlapping circle + rounded rectangle clock
 * matching the user's reference image 100%.
 */
internal object MotoOverlapGeometry {
    const val ASPECT_HEIGHT_PER_WIDTH = 0.931f

    // Front circle (top-left)
    const val CIRCLE_CX_RATIO = 0.349f
    const val CIRCLE_CY_RATIO = 0.349f
    const val CIRCLE_R_RATIO = 0.349f

    // Back rounded rectangle (bottom-right)
    const val BACK_LEFT_RATIO = 0.178f
    const val BACK_TOP_RATIO = 0.333f
    const val BACK_RIGHT_RATIO = 1.000f
    const val BACK_BOTTOM_RATIO = 0.931f
    const val BACK_CORNER_RATIO = 0.140f

    // Sculpted overlapping capsule hands (relative to circle radius)
    const val HOUR_HAND_LEN_RATIO = 0.56f
    const val HOUR_HAND_STROKE_RATIO = 0.305f
    const val MINUTE_HAND_LEN_RATIO = 0.78f
    const val MINUTE_HAND_STROKE_RATIO = 0.128f
    const val SECOND_HAND_LEN_RATIO = 0.83f
    const val SECOND_HAND_TAIL_RATIO = 0.16f
    const val SECOND_HAND_STROKE_RATIO = 0.044f
}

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
    // Dedicated exact 4-tone palette for MOTO_OVERLAP (circle + back rect + thick hour hand + slim minute hand)
    val overlapCircleBg: Int,
    val overlapBackRectBg: Int,
    val overlapHourHand: Int,
    val overlapMinuteHand: Int,
)

internal object ClockThemePalette {

    fun swatchPreviewColors(theme: ClockColorTheme, fallbackPrimary: Int, fallbackSecondary: Int): Pair<Int, Int> {
        return when (theme) {
            ClockColorTheme.SKY -> 0xFF83D4FF.toInt() to 0xFF005B80.toInt()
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
        val seed = when (theme) {
            ClockColorTheme.SKY -> ThemeSeed(
                primary = 0xFF4AB8EA.toInt(),
                secondary = 0xFF005B80.toInt(),
                onSecondary = android.graphics.Color.WHITE,
                surfaceDark = 0xFF0D2E42.toInt(),
                surfaceLight = 0xFFE6F4FC.toInt(),
                overlapCircle = 0xFFE6F4FC.toInt(),
                overlapBackRect = 0xFF83D4FF.toInt(),
                overlapHour = 0xFF4AB8EA.toInt(),
                overlapMinute = 0xFF005B80.toInt(),
            )
            ClockColorTheme.DYNAMIC -> ThemeSeed(
                primary = basePalette.primary,
                secondary = basePalette.tertiary,
                onSecondary = basePalette.onTertiaryContainer,
                surfaceDark = blendArgb(basePalette.surfaceTileOff, basePalette.secondaryContainer, 0.45f),
                surfaceLight = blendArgb(basePalette.secondaryContainer, android.graphics.Color.WHITE, 0.28f),
                overlapCircle = blendArgb(android.graphics.Color.WHITE, basePalette.primary, 0.14f),
                overlapBackRect = blendArgb(basePalette.primary, android.graphics.Color.WHITE, 0.42f),
                overlapHour = blendArgb(basePalette.primary, android.graphics.Color.WHITE, 0.16f),
                overlapMinute = blendArgb(basePalette.primary, 0xFF041421.toInt(), 0.56f),
            )
            ClockColorTheme.OCEAN -> ThemeSeed(
                primary = if (isDarkMode) 0xFF7CC4FF.toInt() else 0xFF0A66C2.toInt(),
                secondary = if (isDarkMode) 0xFF4DD0E1.toInt() else 0xFF00838F.toInt(),
                onSecondary = if (isDarkMode) 0xFF062E35.toInt() else android.graphics.Color.WHITE,
                surfaceDark = 0xFF0E2439.toInt(),
                surfaceLight = 0xFFD9ECFF.toInt(),
                overlapCircle = 0xFFE8F3FF.toInt(),
                overlapBackRect = 0xFF7FBFFF.toInt(),
                overlapHour = 0xFF3E95EE.toInt(),
                overlapMinute = 0xFF063C74.toInt(),
            )
            ClockColorTheme.CORAL -> ThemeSeed(
                primary = if (isDarkMode) 0xFFFF9A8B.toInt() else 0xFFD1453A.toInt(),
                secondary = if (isDarkMode) 0xFFFFCF70.toInt() else 0xFFBF6D00.toInt(),
                onSecondary = if (isDarkMode) 0xFF3E2200.toInt() else android.graphics.Color.WHITE,
                surfaceDark = 0xFF331B1C.toInt(),
                surfaceLight = 0xFFFFE5DF.toInt(),
                overlapCircle = 0xFFFFF0ED.toInt(),
                overlapBackRect = 0xFFFFAD9F.toInt(),
                overlapHour = 0xFFF27366.toInt(),
                overlapMinute = 0xFF7D1F17.toInt(),
            )
            ClockColorTheme.EMERALD -> ThemeSeed(
                primary = if (isDarkMode) 0xFF76E0A7.toInt() else 0xFF157A4C.toInt(),
                secondary = if (isDarkMode) 0xFFB5E67A.toInt() else 0xFF4E7A16.toInt(),
                onSecondary = if (isDarkMode) 0xFF142A00.toInt() else android.graphics.Color.WHITE,
                surfaceDark = 0xFF102A21.toInt(),
                surfaceLight = 0xFFDDF5E8.toInt(),
                overlapCircle = 0xFFE9FAF0.toInt(),
                overlapBackRect = 0xFF8BE2B6.toInt(),
                overlapHour = 0xFF38C183.toInt(),
                overlapMinute = 0xFF084B30.toInt(),
            )
            ClockColorTheme.AMETHYST -> ThemeSeed(
                primary = if (isDarkMode) 0xFFC5B3FF.toInt() else 0xFF6538E6.toInt(),
                secondary = if (isDarkMode) 0xFFF48FB1.toInt() else 0xFFAD1457.toInt(),
                onSecondary = if (isDarkMode) 0xFF3B0820.toInt() else android.graphics.Color.WHITE,
                surfaceDark = 0xFF211839.toInt(),
                surfaceLight = 0xFFECE4FF.toInt(),
                overlapCircle = 0xFFF3EEFF.toInt(),
                overlapBackRect = 0xFFC3A8FF.toInt(),
                overlapHour = 0xFF8A63F6.toInt(),
                overlapMinute = 0xFF33157B.toInt(),
            )
            ClockColorTheme.AMBER -> ThemeSeed(
                primary = if (isDarkMode) 0xFFFFD57E.toInt() else 0xFFB46900.toInt(),
                secondary = if (isDarkMode) 0xFFFFAB70.toInt() else 0xFFC2410C.toInt(),
                onSecondary = if (isDarkMode) 0xFF3E1800.toInt() else android.graphics.Color.WHITE,
                surfaceDark = 0xFF2E2212.toInt(),
                surfaceLight = 0xFFFFF0CF.toInt(),
                overlapCircle = 0xFFFFF7E5.toInt(),
                overlapBackRect = 0xFFFFD67E.toInt(),
                overlapHour = 0xFFF2AA33.toInt(),
                overlapMinute = 0xFF6E3B00.toInt(),
            )
            ClockColorTheme.MONO -> ThemeSeed(
                primary = if (isDarkMode) 0xFFFFFFFF.toInt() else 0xFF111318.toInt(),
                secondary = if (isDarkMode) 0xFFB0BEC5.toInt() else 0xFF455A64.toInt(),
                onSecondary = if (isDarkMode) 0xFF111318.toInt() else android.graphics.Color.WHITE,
                surfaceDark = 0xFF1D2026.toInt(),
                surfaceLight = 0xFFECEFF4.toInt(),
                overlapCircle = 0xFFF2F5F8.toInt(),
                overlapBackRect = 0xFFB8C4CE.toInt(),
                overlapHour = 0xFF7B8A97.toInt(),
                overlapMinute = 0xFF182028.toInt(),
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
            ClockFace.MOTO_OVERLAP -> {
                rawOuterTop = seed.overlapCircle
                rawOuterBottom = seed.overlapBackRect
                rawInner = 0x00000000
                outerRim = 0x00000000
                innerRim = 0x00000000
                hourColor = seed.overlapHour
                minuteColor = seed.overlapMinute
                datePillBg = withAlpha(seed.overlapMinute, 28)
                dateDayText = withAlpha(seed.overlapMinute, 185)
                dateText = seed.overlapMinute
                numeralColor = withAlpha(seed.overlapMinute, 160)
                trackColor = withAlpha(seed.overlapMinute, 40)
            }
            ClockFace.MOTO_LAYERED -> {
                rawOuterTop = if (isDarkMode) seed.surfaceDark else seed.surfaceLight
                rawOuterBottom = if (isDarkMode) blendArgb(seed.surfaceDark, seed.primary, 0.20f) else blendArgb(seed.surfaceLight, seed.primary, 0.24f)
                rawInner = if (isDarkMode) blendArgb(0xFF0E1014.toInt(), seed.surfaceDark, 0.52f) else blendArgb(android.graphics.Color.WHITE, seed.surfaceLight, 0.28f)
                outerRim = withAlpha(if (isDarkMode) seed.primary else basePalette.outlineVariant, if (isDarkMode) 76 else 115)
                innerRim = withAlpha(seed.primary, if (isDarkMode) 44 else 36)
                hourColor = if (isDarkMode) 0xFFF2F4F8.toInt() else 0xFF141820.toInt()
                minuteColor = seed.primary
                datePillBg = if (isDarkMode) withAlpha(0xFF0A0C10.toInt(), 170) else withAlpha(android.graphics.Color.WHITE, 200)
                dateDayText = if (isDarkMode) 0xFFB8C0CC.toInt() else 0xFF475060.toInt()
                dateText = hourColor
                numeralColor = dateDayText
                trackColor = withAlpha(hourColor, if (isDarkMode) 56 else 44)
            }
            ClockFace.MOTO_RING -> {
                rawOuterTop = if (isDarkMode) blendArgb(0xFF101318.toInt(), seed.surfaceDark, 0.72f) else blendArgb(android.graphics.Color.WHITE, seed.surfaceLight, 0.42f)
                rawOuterBottom = rawOuterTop
                rawInner = 0x00000000
                outerRim = withAlpha(seed.primary, if (isDarkMode) 96 else 80)
                innerRim = withAlpha(seed.primary, 38)
                hourColor = if (isDarkMode) 0xFFF6F8FC.toInt() else 0xFF131720.toInt()
                minuteColor = seed.primary
                datePillBg = withAlpha(seed.primary, if (isDarkMode) 48 else 32)
                dateDayText = if (isDarkMode) 0xFFC5CCD6.toInt() else 0xFF3E4756.toInt()
                dateText = hourColor
                numeralColor = dateDayText
                trackColor = withAlpha(seed.primary, if (isDarkMode) 60 else 48)
            }
            ClockFace.MOTO_POSTER -> {
                rawOuterTop = if (isDarkMode) blendArgb(seed.primary, 0xFF0D0F14.toInt(), 0.28f) else seed.primary
                rawOuterBottom = if (isDarkMode) blendArgb(seed.secondary, 0xFF0D0F14.toInt(), 0.34f) else blendArgb(seed.primary, seed.secondary, 0.38f)
                rawInner = 0x00000000
                outerRim = withAlpha(android.graphics.Color.WHITE, 64)
                innerRim = 0x00000000
                val onPoster = if (isColorLight(rawOuterTop)) 0xFF10141C.toInt() else android.graphics.Color.WHITE
                hourColor = onPoster
                minuteColor = if (isColorLight(rawOuterTop)) blendArgb(0xFF10141C.toInt(), seed.primary, 0.25f) else withAlpha(android.graphics.Color.WHITE, 232)
                datePillBg = if (isColorLight(rawOuterTop)) withAlpha(0xFF10141C.toInt(), 30) else withAlpha(android.graphics.Color.WHITE, 54)
                dateDayText = withAlpha(onPoster, 210)
                dateText = onPoster
                numeralColor = withAlpha(onPoster, 210)
                trackColor = withAlpha(onPoster, 80)
            }
            ClockFace.GLASS -> {
                rawOuterTop = withAlpha(blendArgb(0xFF141820.toInt(), seed.surfaceDark, 0.35f), 142)
                rawOuterBottom = withAlpha(blendArgb(0xFF0A0D12.toInt(), seed.primary, 0.14f), 118)
                rawInner = withAlpha(android.graphics.Color.WHITE, 18)
                outerRim = withAlpha(android.graphics.Color.WHITE, 110)
                innerRim = withAlpha(android.graphics.Color.WHITE, 40)
                hourColor = android.graphics.Color.WHITE
                minuteColor = if (theme == ClockColorTheme.MONO) 0xFFE2E8F0.toInt() else seed.primary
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
                minuteColor = seed.primary
                datePillBg = withAlpha(if (isDarkMode) 0xFF000000.toInt() else 0xFF1A1F28.toInt(), 110)
                dateDayText = 0xFFD8DEE8.toInt()
                dateText = android.graphics.Color.WHITE
                numeralColor = if (useLightText) 0xFFE5EAF2.toInt() else 0xFF3E4756.toInt()
                trackColor = withAlpha(hourColor, 85)
            }
        }

        val (swatch1, swatch2) = swatchPreviewColors(theme, basePalette.primary, basePalette.tertiary)
        return ClockColorsArgb(
            outerTop = scaleAlpha(rawOuterTop, alphaInt),
            outerBottom = scaleAlpha(rawOuterBottom, alphaInt),
            innerSurface = scaleAlpha(rawInner, alphaInt),
            outerRim = outerRim,
            innerRim = innerRim,
            hourColor = hourColor,
            minuteColor = minuteColor,
            accent = seed.primary,
            secondaryAccent = seed.secondary,
            onSecondaryAccent = seed.onSecondary,
            datePillBg = datePillBg,
            dateDayText = dateDayText,
            dateText = dateText,
            numeralColor = numeralColor,
            trackColor = trackColor,
            swatchPrimary = swatch1,
            swatchSecondary = swatch2,
            overlapCircleBg = scaleAlpha(seed.overlapCircle, alphaInt),
            overlapBackRectBg = scaleAlpha(seed.overlapBackRect, alphaInt),
            overlapHourHand = seed.overlapHour,
            overlapMinuteHand = seed.overlapMinute,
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
        val overlapCircle: Int,
        val overlapBackRect: Int,
        val overlapHour: Int,
        val overlapMinute: Int,
    )
}

internal fun Int.toComposeColor(): Color = Color(this)
