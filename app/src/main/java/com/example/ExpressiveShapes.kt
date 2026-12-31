package com.example

import android.graphics.Path as AndroidPath
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Defines the four signature Material You Expressive button silhouettes:
 * - GPS: 12-lobe scalloped cookie
 * - Wi-Fi: 4-lobe organic clover
 * - Bluetooth: 8-lobe soft flower
 * - Mobile Data: 6-lobe soft scalloped hexagon
 * All smoothly morph from/to a pure circle via [morph] in 0f..1f.
 */
enum class ExpressiveButtonShape(
    val lobes: Int,
    val maxAmplitude: Float,
    val minBaseScale: Float,
) {
    GPS_COOKIE_12(lobes = 12, maxAmplitude = 0.072f, minBaseScale = 0.928f),
    WIFI_CLOVER_4(lobes = 4, maxAmplitude = 0.165f, minBaseScale = 0.835f),
    BT_FLOWER_8(lobes = 8, maxAmplitude = 0.088f, minBaseScale = 0.912f),
    DATA_HEX_6(lobes = 6, maxAmplitude = 0.105f, minBaseScale = 0.895f),
    ;

    fun buildAndroidPath(
        cx: Float,
        cy: Float,
        outerRadius: Float,
        morph: Float,
        samples: Int = 180,
    ): AndroidPath {
        val m = morph.coerceIn(0f, 1f)
        val amp = maxAmplitude * m
        val baseScale = 1f - (1f - minBaseScale) * m
        val phaseOffset = -PI / 2.0
        val path = AndroidPath()

        for (i in 0 until samples) {
            val theta = (2.0 * PI * i) / samples
            val wave = cos(lobes * (theta - phaseOffset))
            val r = outerRadius * (baseScale + amp * wave.toFloat())
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    fun buildComposePath(
        cx: Float,
        cy: Float,
        outerRadius: Float,
        morph: Float,
        samples: Int = 180,
    ): ComposePath {
        val m = morph.coerceIn(0f, 1f)
        val amp = maxAmplitude * m
        val baseScale = 1f - (1f - minBaseScale) * m
        val phaseOffset = -PI / 2.0
        val path = ComposePath()

        for (i in 0 until samples) {
            val theta = (2.0 * PI * i) / samples
            val wave = cos(lobes * (theta - phaseOffset))
            val r = outerRadius * (baseScale + amp * wave.toFloat())
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }
}

class MorphingExpressiveShape(
    private val kind: ExpressiveButtonShape,
    private val morph: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = min(size.width, size.height) / 2f
        return Outline.Generic(kind.buildComposePath(cx, cy, radius, morph))
    }
}
