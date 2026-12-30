package com.example

import android.content.Context
import android.graphics.Color
import android.os.Build
import androidx.core.content.ContextCompat

data class ExpressiveColors(
    val background: Int,
    val surfaceTileOff: Int,
    val surfaceTileOffOverWallpaper: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val outlineVariant: Int,
    val primary: Int,
    val onPrimary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val warningContainer: Int,
    val warningAccent: Int,
    val onWarningContainer: Int,
    val wallpaperScrim: Int,
)

/**
 * Resolves Material 3 Expressive colors for Android Auto Canvas rendering using the phone's
 * dynamic wallpaper palette on Android 12+ and harmonious Pixel sage-teal fallbacks on API 26-30.
 */
object ExpressivePalette {

    fun resolve(context: Context, isDarkMode: Boolean): ExpressiveColors {
        val warningContainer = if (isDarkMode) 0xFF4A2B00.toInt() else 0xFFFFE6BF.toInt()
        val warningAccent = if (isDarkMode) 0xFFFFC166.toInt() else 0xFF9A5B00.toInt()
        val onWarningContainer = if (isDarkMode) 0xFFFFE6BF.toInt() else 0xFF321B00.toInt()
        val scrim = if (isDarkMode) Color.argb(148, 12, 16, 16) else Color.argb(136, 245, 248, 247)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return try {
                if (isDarkMode) {
                    val dynamicBg = ContextCompat.getColor(context, android.R.color.system_neutral1_900)
                    val offBg = ContextCompat.getColor(context, android.R.color.system_neutral1_800)
                    val dynamicScrim = Color.argb(148, Color.red(dynamicBg), Color.green(dynamicBg), Color.blue(dynamicBg))
                    ExpressiveColors(
                        background = dynamicBg,
                        surfaceTileOff = offBg,
                        surfaceTileOffOverWallpaper = Color.argb(214, Color.red(offBg), Color.green(offBg), Color.blue(offBg)),
                        onSurface = ContextCompat.getColor(context, android.R.color.system_neutral1_100),
                        onSurfaceVariant = ContextCompat.getColor(context, android.R.color.system_neutral2_200),
                        outlineVariant = Color.argb(95, 255, 255, 255),
                        primary = ContextCompat.getColor(context, android.R.color.system_accent1_200),
                        onPrimary = ContextCompat.getColor(context, android.R.color.system_accent1_800),
                        primaryContainer = ContextCompat.getColor(context, android.R.color.system_accent1_700),
                        onPrimaryContainer = ContextCompat.getColor(context, android.R.color.system_accent1_100),
                        warningContainer = warningContainer,
                        warningAccent = warningAccent,
                        onWarningContainer = onWarningContainer,
                        wallpaperScrim = dynamicScrim,
                    )
                } else {
                    val dynamicBg = ContextCompat.getColor(context, android.R.color.system_neutral1_100)
                    val offBg = ContextCompat.getColor(context, android.R.color.system_neutral1_50)
                    val dynamicScrim = Color.argb(136, Color.red(dynamicBg), Color.green(dynamicBg), Color.blue(dynamicBg))
                    ExpressiveColors(
                        background = dynamicBg,
                        surfaceTileOff = offBg,
                        surfaceTileOffOverWallpaper = Color.argb(220, Color.red(offBg), Color.green(offBg), Color.blue(offBg)),
                        onSurface = ContextCompat.getColor(context, android.R.color.system_neutral1_900),
                        onSurfaceVariant = ContextCompat.getColor(context, android.R.color.system_neutral2_700),
                        outlineVariant = Color.argb(60, 0, 0, 0),
                        primary = ContextCompat.getColor(context, android.R.color.system_accent1_600),
                        onPrimary = Color.WHITE,
                        primaryContainer = ContextCompat.getColor(context, android.R.color.system_accent1_100),
                        onPrimaryContainer = ContextCompat.getColor(context, android.R.color.system_accent1_900),
                        warningContainer = warningContainer,
                        warningAccent = warningAccent,
                        onWarningContainer = onWarningContainer,
                        wallpaperScrim = dynamicScrim,
                    )
                }
            } catch (_: Exception) {
                fallback(isDarkMode, warningContainer, warningAccent, onWarningContainer, scrim)
            }
        }

        return fallback(isDarkMode, warningContainer, warningAccent, onWarningContainer, scrim)
    }

    private fun fallback(
        isDarkMode: Boolean,
        warningContainer: Int,
        warningAccent: Int,
        onWarningContainer: Int,
        scrim: Int,
    ): ExpressiveColors {
        return if (isDarkMode) {
            ExpressiveColors(
                background = 0xFF0F1514.toInt(),
                surfaceTileOff = 0xFF252B2A.toInt(),
                surfaceTileOffOverWallpaper = Color.argb(214, 37, 43, 42),
                onSurface = 0xFFDFE4E2.toInt(),
                onSurfaceVariant = 0xFFBEC9C7.toInt(),
                outlineVariant = Color.argb(85, 255, 255, 255),
                primary = 0xFF7AD6D0.toInt(),
                onPrimary = 0xFF003735.toInt(),
                primaryContainer = 0xFF00504D.toInt(),
                onPrimaryContainer = 0xFF9BF2EC.toInt(),
                warningContainer = warningContainer,
                warningAccent = warningAccent,
                onWarningContainer = onWarningContainer,
                wallpaperScrim = scrim,
            )
        } else {
            ExpressiveColors(
                background = 0xFFF5F8F7.toInt(),
                surfaceTileOff = 0xFFFFFFFF.toInt(),
                surfaceTileOffOverWallpaper = Color.argb(220, 255, 255, 255),
                onSurface = 0xFF171D1C.toInt(),
                onSurfaceVariant = 0xFF3F4948.toInt(),
                outlineVariant = Color.argb(55, 0, 0, 0),
                primary = 0xFF006A66.toInt(),
                onPrimary = Color.WHITE,
                primaryContainer = 0xFFC3ECE8.toInt(),
                onPrimaryContainer = 0xFF00201F.toInt(),
                warningContainer = warningContainer,
                warningAccent = warningAccent,
                onWarningContainer = onWarningContainer,
                wallpaperScrim = scrim,
            )
        }
    }
}
