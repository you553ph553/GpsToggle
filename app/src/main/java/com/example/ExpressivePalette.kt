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
    val warningContainer: Int,
    val warningAccent: Int,
    val onWarningContainer: Int,
)

/**
 * Resolves Material You dynamic colors from the phone's active theme on Android 12+
 * with harmonious Pixel sage-teal fallbacks on API 26-30.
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
            val primaryContainer = 0xFF00504D.toInt()
            ExpressiveColors(
                background = 0xFF0F1514.toInt(),
                backgroundAura = Color.argb(64, Color.red(primaryContainer), Color.green(primaryContainer), Color.blue(primaryContainer)),
                surfaceTileOff = 0xFF1E2625.toInt(),
                onSurface = 0xFFDFE4E2.toInt(),
                onSurfaceVariant = 0xFFBEC9C7.toInt(),
                outlineVariant = 0xFF3F4948.toInt(),
                primary = 0xFF7AD6D0.toInt(),
                onPrimary = 0xFF003735.toInt(),
                primaryContainer = primaryContainer,
                onPrimaryContainer = 0xFF9BF2EC.toInt(),
                secondaryContainer = 0xFF324B49.toInt(),
                warningContainer = warningContainer,
                warningAccent = warningAccent,
                onWarningContainer = onWarningContainer,
            )
        } else {
            val primaryContainer = 0xFFC3ECE8.toInt()
            ExpressiveColors(
                background = 0xFFF5F8F7.toInt(),
                backgroundAura = Color.argb(120, Color.red(primaryContainer), Color.green(primaryContainer), Color.blue(primaryContainer)),
                surfaceTileOff = 0xFFEAF0EF.toInt(),
                onSurface = 0xFF171D1C.toInt(),
                onSurfaceVariant = 0xFF3F4948.toInt(),
                outlineVariant = 0xFFBEC9C7.toInt(),
                primary = 0xFF006A66.toInt(),
                onPrimary = Color.WHITE,
                primaryContainer = primaryContainer,
                onPrimaryContainer = 0xFF00201F.toInt(),
                secondaryContainer = 0xFFCCE8E5.toInt(),
                warningContainer = warningContainer,
                warningAccent = warningAccent,
                onWarningContainer = onWarningContainer,
            )
        }
    }
}
