package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.car.app.model.CarIcon
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat

/**
 * Renders minimalist Material You rounded squircle (active) and circular (inactive)
 * tile icons using the device's dynamic wallpaper colors on Android 12+ so Android Auto
 * matches the phone's palette as closely as the Car App Library allows.
 */
object CarTileIconFactory {

    private const val TILE_SIZE_PX = 256
    private const val ICON_SIZE_PX = 112

    fun createTileIcon(
        context: Context,
        @DrawableRes iconRes: Int,
        isActive: Boolean,
        isDarkMode: Boolean,
        isWarning: Boolean = false,
    ): CarIcon {
        val (bgColor, fgColor) = resolveColors(
            context = context,
            isActive = isActive,
            isDarkMode = isDarkMode,
            isWarning = isWarning,
        )

        val bitmap = Bitmap.createBitmap(TILE_SIZE_PX, TILE_SIZE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Material 3 Expressive morph: rounded squircle when active, soft circle when inactive.
        val cornerRadius = if (isActive) 72f else TILE_SIZE_PX / 2f
        val pad = 10f
        val rect = RectF(pad, pad, TILE_SIZE_PX - pad, TILE_SIZE_PX - pad)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)

        // Subtle inner ring for active or warning tiles for crisp legibility on car displays.
        if (isActive || isWarning) {
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fgColor
                alpha = 46
                style = Paint.Style.STROKE
                strokeWidth = 4f
            }
            val insetRect = RectF(rect.left + 2f, rect.top + 2f, rect.right - 2f, rect.bottom - 2f)
            canvas.drawRoundRect(insetRect, cornerRadius - 2f, cornerRadius - 2f, ringPaint)
        }

        val drawable = ContextCompat.getDrawable(context, iconRes)?.mutate()
        if (drawable != null) {
            drawable.colorFilter = PorterDuffColorFilter(fgColor, PorterDuff.Mode.SRC_IN)
            val left = (TILE_SIZE_PX - ICON_SIZE_PX) / 2
            val top = (TILE_SIZE_PX - ICON_SIZE_PX) / 2
            drawable.setBounds(left, top, left + ICON_SIZE_PX, top + ICON_SIZE_PX)
            drawable.draw(canvas)
        }

        return CarIcon.Builder(IconCompat.createWithBitmap(bitmap)).build()
    }

    private fun resolveColors(
        context: Context,
        isActive: Boolean,
        isDarkMode: Boolean,
        isWarning: Boolean,
    ): Pair<Int, Int> {
        if (isWarning) {
            return if (isDarkMode) {
                0xFF472A00.toInt() to 0xFFFFC166.toInt()
            } else {
                0xFFFFE6BF.toInt() to 0xFF9A5B00.toInt()
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return try {
                val bgRes = when {
                    isActive && isDarkMode -> android.R.color.system_accent1_200
                    isActive && !isDarkMode -> android.R.color.system_accent1_600
                    !isActive && isDarkMode -> android.R.color.system_neutral1_800
                    else -> android.R.color.system_neutral1_100
                }
                val fgRes = when {
                    isActive && isDarkMode -> android.R.color.system_accent1_800
                    isActive && !isDarkMode -> android.R.color.white
                    !isActive && isDarkMode -> android.R.color.system_neutral1_200
                    else -> android.R.color.system_neutral1_700
                }
                ContextCompat.getColor(context, bgRes) to ContextCompat.getColor(context, fgRes)
            } catch (_: Exception) {
                fallbackColors(isActive, isDarkMode)
            }
        }

        return fallbackColors(isActive, isDarkMode)
    }

    private fun fallbackColors(isActive: Boolean, isDarkMode: Boolean): Pair<Int, Int> {
        return when {
            isActive && isDarkMode -> 0xFF7AD6D0.toInt() to 0xFF003735.toInt()
            isActive && !isDarkMode -> 0xFF006A66.toInt() to 0xFFFFFFFF.toInt()
            !isActive && isDarkMode -> 0xFF252B2A.toInt() to 0xFFBEC9C7.toInt()
            else -> 0xFFDDE5E4.toInt() to 0xFF3F4948.toInt()
        }
    }
}
