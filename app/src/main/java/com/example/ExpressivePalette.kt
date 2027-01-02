package com.example

import android.content.Context
import android.graphics.Color
import android.os.Build
import androidx.core.content.ContextCompat

data class ExpressiveColors(
    val background: Int,
    val backgroundAura: Int,
    val surfaceTileOff: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val outlineVariant: Int,
    val primary: Int,
    val onPrimary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val secondaryContainer: Int,
    val onSecondaryContainer: Int,
    val tertiary: Int,
    val tertiaryContainer: Int,
    val onTertiaryContainer: Int,
    val warningContainer: Int,
    val warningAccent: Int,
    val onWarningContainer: Int,
)

/**
 * Resolves Material You dynamic colors from the phone's active theme on Android 12+
 * with harmonious Pixel blue fallbacks on API 26-30.
 */
object ExpressivePalette {

    fun resolve(context: Context, isDarkMode: Boolean): ExpressiveColors {
        val warningContainer = if (isDarkMode) 0xFF4A2B00.toInt() else 0xFFFFE6BF.toInt()
        val warningAccent = if (isDarkMode) 0xFFFFC166.toInt() else 0xFF9A5B00.toInt()
        val onWarningContainer = if (isDarkMode) 0xFFFFE6BF.toInt() else 0xFF321B00.toInt()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return try {
                if (isDarkMode) {
                    val primaryContainer = ContextCompat.getColor(context, android.R.color.system_accent1_700)
                    ExpressiveColors(
                        background = ContextCompat.getColor(context, android.R.color.system_neutral1_900),
                        backgroundAura = Color.argb(64, Color.red(primaryContainer), Color.green(primaryContainer), Color.blue(primaryContainer)),
                        surfaceTileOff = ContextCompat.getColor(context, android.R.color.system_neutral1_800),
                        onSurface = ContextCompat.getColor(context, android.R.color.system_neutral1_100),
                        onSurfaceVariant = ContextCompat.getColor(context, android.R.color.system_neutral2_200),
                        outlineVariant = ContextCompat.getColor(context, android.R.color.system_neutral2_600),
                        primary = ContextCompat.getColor(context, android.R.color.system_accent1_200),
                        onPrimary = ContextCompat.getColor(context, android.R.color.system_accent1_800),
                        primaryContainer = primaryContainer,
                        onPrimaryContainer = ContextCompat.getColor(context, android.R.color.system_accent1_100),
                        secondaryContainer = ContextCompat.getColor(context, android.R.color.system_accent2_700),
                        onSecondaryContainer = ContextCompat.getColor(context, android.R.color.system_accent2_100),
                        tertiary = ContextCompat.getColor(context, android.R.color.system_accent3_200),
                        tertiaryContainer = ContextCompat.getColor(context, android.R.color.system_accent3_700),
                        onTertiaryContainer = ContextCompat.getColor(context, android.R.color.system_accent3_100),
                        warningContainer = warningContainer,
                        warningAccent = warningAccent,
                        onWarningContainer = onWarningContainer,
                    )
                } else {
                    val primaryContainer = ContextCompat.getColor(context, android.R.color.system_accent1_100)
                    ExpressiveColors(
                        background = ContextCompat.getColor(context, android.R.color.system_neutral1_50),
                        backgroundAura = Color.argb(120, Color.red(primaryContainer), Color.green(primaryContainer), Color.blue(primaryContainer)),
                        surfaceTileOff = ContextCompat.getColor(context, android.R.color.system_neutral1_100),
                        onSurface = ContextCompat.getColor(context, android.R.color.system_neutral1_900),
                        onSurfaceVariant = ContextCompat.getColor(context, android.R.color.system_neutral2_700),
                        outlineVariant = ContextCompat.getColor(context, android.R.color.system_neutral2_200),
                        primary = ContextCompat.getColor(context, android.R.color.system_accent1_600),
                        onPrimary = Color.WHITE,
                        primaryContainer = primaryContainer,
                        onPrimaryContainer = ContextCompat.getColor(context, android.R.color.system_accent1_900),
                        secondaryContainer = ContextCompat.getColor(context, android.R.color.system_accent2_100),
                        onSecondaryContainer = ContextCompat.getColor(context, android.R.color.system_accent2_900),
                        tertiary = ContextCompat.getColor(context, android.R.color.system_accent3_600),
                        tertiaryContainer = ContextCompat.getColor(context, android.R.color.system_accent3_100),
                        onTertiaryContainer = ContextCompat.getColor(context, android.R.color.system_accent3_900),
                        warningContainer = warningContainer,
                        warningAccent = warningAccent,
                        onWarningContainer = onWarningContainer,
                    )
                }
            } catch (_: Exception) {
                fallback(isDarkMode, warningContainer, warningAccent, onWarningContainer)
            }
        }

        return fallback(isDarkMode, warningContainer, warningAccent, onWarningContainer)
    }

    private fun fallback(
        isDarkMode: Boolean,
        warningContainer: Int,
        warningAccent: Int,
        onWarningContainer: Int,
    ): ExpressiveColors {
        return if (isDarkMode) {
            val primaryContainer = 0xFF0842A0.toInt()
            ExpressiveColors(
                background = 0xFF121417.toInt(),
                backgroundAura = Color.argb(40, 168, 199, 250),
                surfaceTileOff = 0xFF282A2E.toInt(),
                onSurface = 0xFFE6E8EC.toInt(),
                onSurfaceVariant = 0xFFB8BCC2.toInt(),
                outlineVariant = 0xFF3C4046.toInt(),
                primary = 0xFFA8C7FA.toInt(),
                onPrimary = 0xFF062E6F.toInt(),
                primaryContainer = primaryContainer,
                onPrimaryContainer = 0xFFD3E3FD.toInt(),
                secondaryContainer = 0xFF282B30.toInt(),
                onSecondaryContainer = 0xFFD3E3FD.toInt(),
                tertiary = 0xFF9AC5FF.toInt(),
                tertiaryContainer = 0xFF24436E.toInt(),
                onTertiaryContainer = 0xFFD9E9FF.toInt(),
                warningContainer = warningContainer,
                warningAccent = warningAccent,
                onWarningContainer = onWarningContainer,
            )
        } else {
            val primaryContainer = 0xFFA8C7FA.toInt()
            ExpressiveColors(
                background = 0xFFF6F9FF.toInt(),
                backgroundAura = Color.argb(72, 168, 199, 250),
                surfaceTileOff = 0xFFE3EAF6.toInt(),
                onSurface = 0xFF171C24.toInt(),
                onSurfaceVariant = 0xFF434C5C.toInt(),
                outlineVariant = 0xFFC3CBD8.toInt(),
                primary = 0xFF0B57D0.toInt(),
                onPrimary = Color.WHITE,
                primaryContainer = primaryContainer,
                onPrimaryContainer = 0xFF041E49.toInt(),
                secondaryContainer = 0xFFD3E3FD.toInt(),
                onSecondaryContainer = 0xFF082E6F.toInt(),
                tertiary = 0xFF3E5F90.toInt(),
                tertiaryContainer = 0xFFDCE8FC.toInt(),
                onTertiaryContainer = 0xFF102A52.toInt(),
                warningContainer = warningContainer,
                warningAccent = warningAccent,
                onWarningContainer = onWarningContainer,
            )
        }
    }
}
