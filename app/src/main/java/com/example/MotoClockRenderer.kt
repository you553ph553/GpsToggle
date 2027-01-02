package com.example

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal data class MotoDateParts(
    val weekday: String,
    val dayMonth: String,
    val dayNumber: String,
)

internal fun formatMotoDateParts(now: Date, locale: Locale = Locale.getDefault()): MotoDateParts {
    val weekday = SimpleDateFormat("EEE", locale)
        .format(now)
        .replace(".", "")
        .uppercase(locale)
    val dayMonth = SimpleDateFormat("d MMM", locale)
        .format(now)
        .replace(".", "")
        .uppercase(locale)
    val dayNumber = SimpleDateFormat("d", locale).format(now)
    return MotoDateParts(
        weekday = weekday,
        dayMonth = dayMonth,
        dayNumber = dayNumber,
    )
}

internal fun blendArgb(colorA: Int, colorB: Int, ratio: Float): Int {
    val t = ratio.coerceIn(0f, 1f)
    val a = (Color.alpha(colorA) + (Color.alpha(colorB) - Color.alpha(colorA)) * t).toInt()
    val r = (Color.red(colorA) + (Color.red(colorB) - Color.red(colorA)) * t).toInt()
    val g = (Color.green(colorA) + (Color.green(colorB) - Color.green(colorA)) * t).toInt()
    val b = (Color.blue(colorA) + (Color.blue(colorB) - Color.blue(colorA)) * t).toInt()
    return Color.argb(a, r, g, b)
}

internal fun withAlpha(color: Int, alpha: Int): Int {
    return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}

/**
 * Renders Motorola Moto Widget Material You inspired clock faces (digital stacked,
 * digital horizontal, and analog) on the Android Auto Canvas surface.
 */
internal object MotoClockRenderer {

    fun drawClockTile(
        context: Context,
        canvas: Canvas,
        rect: RectF,
        palette: ExpressiveColors,
        settings: AppearanceSettings,
        isDarkMode: Boolean,
        displayTypeface: Typeface,
    ) {
        if (rect.width() <= 0f || rect.height() <= 0f) return

        val now = Date()
        val is24h = DateFormat.is24HourFormat(context)
        val hourText = SimpleDateFormat(if (is24h) "HH" else "hh", Locale.getDefault()).format(now)
        val minuteText = SimpleDateFormat("mm", Locale.getDefault()).format(now)
        val secondText = SimpleDateFormat("ss", Locale.getDefault()).format(now)
        val dateParts = formatMotoDateParts(now)

        val minDim = min(rect.width(), rect.height())

        // Harmonized tonal layers inspired by Moto Widget Material You
        val outerTop = if (isDarkMode) {
            blendArgb(palette.surfaceTileOff, palette.secondaryContainer, 0.45f)
        } else {
            blendArgb(palette.secondaryContainer, Color.WHITE, 0.28f)
        }
        val outerBottom = if (isDarkMode) {
            blendArgb(palette.surfaceTileOff, palette.primaryContainer, 0.22f)
        } else {
            blendArgb(palette.secondaryContainer, palette.primaryContainer, 0.36f)
        }
        val innerSurfaceColor = if (isDarkMode) {
            blendArgb(palette.background, palette.surfaceTileOff, 0.58f)
        } else {
            blendArgb(Color.WHITE, palette.secondaryContainer, 0.26f)
        }
        val datePillBg = if (isDarkMode) {
            withAlpha(palette.background, 168)
        } else {
            withAlpha(Color.WHITE, 195)
        }
        val secPillBg = palette.tertiaryContainer
        val secPillText = palette.onTertiaryContainer

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left,
                rect.top,
                rect.right,
                rect.bottom,
                outerTop,
                outerBottom,
                Shader.TileMode.CLAMP,
            )
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(
                if (isDarkMode) palette.primary else palette.outlineVariant,
                if (isDarkMode) 68 else 110,
            )
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.012f).coerceIn(1.5f, 3.2f)
        }

        drawOuterShell(canvas, rect, settings.clockShape, minDim, bgPaint, strokePaint)

        // Subtle recessed inner tonal layer for authentic Moto Widget layered depth
        val isScalloped = settings.clockShape == ClockShape.COOKIE ||
            settings.clockShape == ClockShape.CLOVER
        val innerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(innerSurfaceColor, if (isDarkMode) 150 else 135)
            style = Paint.Style.FILL
        }
        val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.primary, if (isDarkMode) 36 else 28)
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.008f).coerceIn(1f, 2.2f)
        }

        if (settings.clockStyle == ClockStyle.ANALOG) {
            val dialR = minDim * (if (isScalloped) 0.39f else 0.43f)
            canvas.drawCircle(rect.centerX(), rect.centerY(), dialR, innerFillPaint)
            canvas.drawCircle(rect.centerX(), rect.centerY(), dialR, innerRimPaint)
            drawAnalogFace(
                canvas = canvas,
                cx = rect.centerX(),
                cy = rect.centerY(),
                dialRadius = dialR,
                now = now,
                dateParts = dateParts,
                showDate = settings.clockShowDate,
                showSeconds = settings.clockShowSeconds,
                palette = palette,
                dialBgColor = innerSurfaceColor,
                datePillBg = datePillBg,
                isDarkMode = isDarkMode,
                displayTypeface = displayTypeface,
            )
            return
        }

        // Digital recessed inner bezel
        when (settings.clockShape) {
            ClockShape.SQUIRCLE -> {
                val inset = minDim * 0.055f
                val innerRect = RectF(
                    rect.left + inset,
                    rect.top + inset,
                    rect.right - inset,
                    rect.bottom - inset,
                )
                val r = (minDim * 0.20f).coerceAtLeast(18f)
                canvas.drawRoundRect(innerRect, r, r, innerFillPaint)
                canvas.drawRoundRect(innerRect, r, r, innerRimPaint)
            }
            ClockShape.PILL -> {
                val inset = minDim * 0.055f
                val innerRect = RectF(
                    rect.left + inset,
                    rect.top + inset,
                    rect.right - inset,
                    rect.bottom - inset,
                )
                val r = min(innerRect.width(), innerRect.height()) / 2f
                canvas.drawRoundRect(innerRect, r, r, innerFillPaint)
                canvas.drawRoundRect(innerRect, r, r, innerRimPaint)
            }
            ClockShape.CIRCLE -> {
                val innerR = minDim * 0.445f
                canvas.drawCircle(rect.centerX(), rect.centerY(), innerR, innerFillPaint)
                canvas.drawCircle(rect.centerX(), rect.centerY(), innerR, innerRimPaint)
            }
            ClockShape.COOKIE, ClockShape.CLOVER -> {
                val innerR = minDim * (if (settings.clockShape == ClockShape.COOKIE) 0.41f else 0.39f)
                canvas.drawCircle(rect.centerX(), rect.centerY(), innerR, innerFillPaint)
                canvas.drawCircle(rect.centerX(), rect.centerY(), innerR, innerRimPaint)
            }
        }

        val useStacked = when (settings.clockDigitalLayout) {
            ClockDigitalLayout.STACKED -> true
            ClockDigitalLayout.HORIZONTAL -> false
            ClockDigitalLayout.AUTO -> rect.width() <= rect.height() * 1.18f
        }

        if (useStacked) {
            drawDigitalStacked(
                canvas = canvas,
                rect = rect,
                hourText = hourText,
                minuteText = minuteText,
                secondText = secondText,
                dateParts = dateParts,
                showDate = settings.clockShowDate,
                showSeconds = settings.clockShowSeconds,
                palette = palette,
                datePillBg = datePillBg,
                secPillBg = secPillBg,
                secPillText = secPillText,
                displayTypeface = displayTypeface,
            )
        } else {
            drawDigitalHorizontal(
                canvas = canvas,
                rect = rect,
                hourText = hourText,
                minuteText = minuteText,
                secondText = secondText,
                dateParts = dateParts,
                showDate = settings.clockShowDate,
                showSeconds = settings.clockShowSeconds,
                palette = palette,
                datePillBg = datePillBg,
                secPillBg = secPillBg,
                secPillText = secPillText,
                displayTypeface = displayTypeface,
            )
        }
    }

    private fun drawOuterShell(
        canvas: Canvas,
        rect: RectF,
        shape: ClockShape,
        minDim: Float,
        bgPaint: Paint,
        strokePaint: Paint,
    ) {
        when (shape) {
            ClockShape.SQUIRCLE -> {
                val r = (minDim * 0.25f).coerceAtLeast(24f)
                canvas.drawRoundRect(rect, r, r, bgPaint)
                canvas.drawRoundRect(rect, r, r, strokePaint)
            }
            ClockShape.PILL -> {
                val r = minDim / 2f
                canvas.drawRoundRect(rect, r, r, bgPaint)
                canvas.drawRoundRect(rect, r, r, strokePaint)
            }
            ClockShape.CIRCLE -> {
                val r = minDim / 2f
                canvas.drawCircle(rect.centerX(), rect.centerY(), r, bgPaint)
                canvas.drawCircle(rect.centerX(), rect.centerY(), r, strokePaint)
            }
            ClockShape.COOKIE -> {
                val path = ExpressiveButtonShape.GPS_COOKIE_12.buildAndroidPath(
                    rect.centerX(),
                    rect.centerY(),
                    minDim / 2f,
                    1f,
                )
                canvas.drawPath(path, bgPaint)
                canvas.drawPath(path, strokePaint)
            }
            ClockShape.CLOVER -> {
                val path = ExpressiveButtonShape.WIFI_CLOVER_4.buildAndroidPath(
                    rect.centerX(),
                    rect.centerY(),
                    minDim / 2f,
                    1f,
                )
                canvas.drawPath(path, bgPaint)
                canvas.drawPath(path, strokePaint)
            }
        }
    }

    private fun drawDigitalStacked(
        canvas: Canvas,
        rect: RectF,
        hourText: String,
        minuteText: String,
        secondText: String,
        dateParts: MotoDateParts,
        showDate: Boolean,
        showSeconds: Boolean,
        palette: ExpressiveColors,
        datePillBg: Int,
        secPillBg: Int,
        secPillText: Int,
        displayTypeface: Typeface,
    ) {
        val minDim = min(rect.width(), rect.height())
        val cx = rect.centerX()

        val hasBottomPills = showDate || showSeconds
        var digitSize = min(
            rect.height() * (if (hasBottomPills) 0.34f else 0.40f),
            rect.width() * 0.52f,
        )
        val hourPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            textSize = digitSize
            typeface = displayTypeface
            textAlign = Paint.Align.CENTER
            letterSpacing = -0.04f
        }
        val minutePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.primary
            textSize = digitSize
            typeface = displayTypeface
            textAlign = Paint.Align.CENTER
            letterSpacing = -0.04f
        }

        val maxDigitW = rect.width() * 0.68f
        val measuredMax = maxOf(hourPaint.measureText(hourText), minutePaint.measureText(minuteText))
        if (measuredMax > maxDigitW && measuredMax > 0f) {
            digitSize *= maxDigitW / measuredMax
            hourPaint.textSize = digitSize
            minutePaint.textSize = digitSize
        }

        // Tight Moto-style stacked numerals using optical cap height
        val capH = digitSize * 0.72f
        val lineGap = digitSize * 0.06f
        val pillH = (minDim * 0.125f).coerceIn(22f, 40f)
        val pillGap = if (hasBottomPills) (minDim * 0.06f).coerceIn(10f, 22f) else 0f
        val totalH = capH * 2f + lineGap + pillGap + (if (hasBottomPills) pillH else 0f)

        val topY = rect.centerY() - totalH / 2f
        val hourBaseline = topY + capH
        val minuteBaseline = hourBaseline + lineGap + capH

        canvas.drawText(hourText, cx, hourBaseline, hourPaint)
        canvas.drawText(minuteText, cx, minuteBaseline, minutePaint)

        if (hasBottomPills) {
            val pillCenterY = minuteBaseline + pillGap + pillH / 2f
            val pillTextSize = (pillH * 0.48f).coerceIn(11f, 20f)
            drawBottomStatusPills(
                canvas = canvas,
                centerX = cx,
                centerY = pillCenterY,
                pillH = pillH,
                textSize = pillTextSize,
                maxRowWidth = rect.width() * 0.76f,
                dateParts = dateParts,
                secondText = secondText,
                showDate = showDate,
                showSeconds = showSeconds,
                palette = palette,
                datePillBg = datePillBg,
                secPillBg = secPillBg,
                secPillText = secPillText,
                displayTypeface = displayTypeface,
            )
        }
    }

    private fun drawDigitalHorizontal(
        canvas: Canvas,
        rect: RectF,
        hourText: String,
        minuteText: String,
        secondText: String,
        dateParts: MotoDateParts,
        showDate: Boolean,
        showSeconds: Boolean,
        palette: ExpressiveColors,
        datePillBg: Int,
        secPillBg: Int,
        secPillText: Int,
        displayTypeface: Typeface,
    ) {
        val minDim = min(rect.width(), rect.height())
        val cx = rect.centerX()

        var digitSize = min(
            rect.height() * (if (showDate) 0.42f else 0.50f),
            rect.width() * (if (showSeconds) 0.27f else 0.34f),
        )
        val hourPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            textSize = digitSize
            typeface = displayTypeface
            textAlign = Paint.Align.LEFT
            letterSpacing = -0.04f
        }
        val minutePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.primary
            textSize = digitSize
            typeface = displayTypeface
            textAlign = Paint.Align.LEFT
            letterSpacing = -0.04f
        }

        fun measureRowWidth(size: Float): Float {
            hourPaint.textSize = size
            minutePaint.textSize = size
            val hw = hourPaint.measureText(hourText)
            val mw = minutePaint.measureText(minuteText)
            val colonW = size * 0.24f
            val secW = if (showSeconds) size * 0.46f else 0f
            return hw + colonW + mw + secW
        }

        val maxTimeW = rect.width() * 0.80f
        var rowW = measureRowWidth(digitSize)
        if (rowW > maxTimeW && rowW > 0f) {
            digitSize *= maxTimeW / rowW
            rowW = measureRowWidth(digitSize)
        }

        val capH = digitSize * 0.72f
        val pillH = (minDim * 0.135f).coerceIn(22f, 40f)
        val dateGap = if (showDate) (minDim * 0.065f).coerceIn(10f, 22f) else 0f
        val totalH = capH + dateGap + (if (showDate) pillH else 0f)

        val topY = rect.centerY() - totalH / 2f
        val baseline = topY + capH
        val opticalMidY = baseline - capH / 2f

        var cursorX = cx - rowW / 2f
        canvas.drawText(hourText, cursorX, baseline, hourPaint)
        cursorX += hourPaint.measureText(hourText)

        // Signature Moto stacked dot colon in primary accent
        val colonW = digitSize * 0.24f
        val dotR = (digitSize * 0.056f).coerceIn(3f, 10f)
        val dotOffset = capH * 0.21f
        val colonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.primary
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cursorX + colonW / 2f, opticalMidY - dotOffset, dotR, colonPaint)
        canvas.drawCircle(cursorX + colonW / 2f, opticalMidY + dotOffset, dotR, colonPaint)
        cursorX += colonW

        canvas.drawText(minuteText, cursorX, baseline, minutePaint)
        cursorX += minutePaint.measureText(minuteText)

        if (showSeconds) {
            val secGap = digitSize * 0.09f
            val secW = digitSize * 0.37f
            val secH = (capH * 0.56f).coerceIn(22f, 52f)
            val secRect = RectF(
                cursorX + secGap,
                opticalMidY - secH / 2f,
                cursorX + secGap + secW,
                opticalMidY + secH / 2f,
            )
            val secBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = secPillBg
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(secRect, secH / 2f, secH / 2f, secBgPaint)

            val secTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = secPillText
                textSize = secH * 0.54f
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
            }
            val secBaseline = secRect.centerY() - (secTextPaint.ascent() + secTextPaint.descent()) / 2f
            canvas.drawText(secondText, secRect.centerX(), secBaseline, secTextPaint)
        }

        if (showDate) {
            val pillCenterY = baseline + dateGap + pillH / 2f
            val pillTextSize = (pillH * 0.48f).coerceIn(11f, 20f)
            drawBottomStatusPills(
                canvas = canvas,
                centerX = cx,
                centerY = pillCenterY,
                pillH = pillH,
                textSize = pillTextSize,
                maxRowWidth = rect.width() * 0.78f,
                dateParts = dateParts,
                secondText = secondText,
                showDate = true,
                showSeconds = false,
                palette = palette,
                datePillBg = datePillBg,
                secPillBg = secPillBg,
                secPillText = secPillText,
                displayTypeface = displayTypeface,
            )
        }
    }

    private fun drawBottomStatusPills(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        pillH: Float,
        textSize: Float,
        maxRowWidth: Float,
        dateParts: MotoDateParts,
        secondText: String,
        showDate: Boolean,
        showSeconds: Boolean,
        palette: ExpressiveColors,
        datePillBg: Int,
        secPillBg: Int,
        secPillText: Int,
        displayTypeface: Typeface,
    ) {
        val gap = if (showDate && showSeconds) pillH * 0.28f else 0f
        var resolvedTextSize = textSize
        val padH = pillH * 0.48f

        val dayPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurfaceVariant
            this.textSize = resolvedTextSize
            typeface = displayTypeface
            letterSpacing = 0.06f
        }
        val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            this.textSize = resolvedTextSize
            typeface = displayTypeface
            letterSpacing = 0.04f
        }
        val secPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secPillText
            this.textSize = resolvedTextSize
            typeface = displayTypeface
            textAlign = Paint.Align.CENTER
        }

        fun calcWidth(): Triple<Float, Float, Float> {
            val dotSpace = resolvedTextSize * 0.85f
            val dateW = if (showDate) {
                padH * 2f + dayPaint.measureText(dateParts.weekday) + dotSpace + datePaint.measureText(dateParts.dayMonth)
            } else {
                0f
            }
            val secW = if (showSeconds) {
                maxOf(pillH * 1.15f, secPaint.measureText(secondText) + padH * 1.1f)
            } else {
                0f
            }
            return Triple(dateW, secW, dateW + gap + secW)
        }

        var (dateW, secW, totalW) = calcWidth()
        if (totalW > maxRowWidth && totalW > 0f) {
            val s = maxRowWidth / totalW
            resolvedTextSize *= s
            dayPaint.textSize = resolvedTextSize
            datePaint.textSize = resolvedTextSize
            secPaint.textSize = resolvedTextSize
            val shrunk = calcWidth()
            dateW = shrunk.first
            secW = shrunk.second
            totalW = shrunk.third
        }

        var cursorX = centerX - totalW / 2f
        val pillTop = centerY - pillH / 2f
        val pillBottom = centerY + pillH / 2f

        if (showDate) {
            val pillRect = RectF(cursorX, pillTop, cursorX + dateW, pillBottom)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = datePillBg
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, bgPaint)

            val baseline = centerY - (datePaint.ascent() + datePaint.descent()) / 2f
            var tx = pillRect.left + padH
            canvas.drawText(dateParts.weekday, tx, baseline, dayPaint)
            tx += dayPaint.measureText(dateParts.weekday)

            val dotSpace = resolvedTextSize * 0.85f
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.primary
                style = Paint.Style.FILL
            }
            canvas.drawCircle(tx + dotSpace / 2f, centerY, (resolvedTextSize * 0.16f).coerceIn(2f, 4f), dotPaint)
            tx += dotSpace

            canvas.drawText(dateParts.dayMonth, tx, baseline, datePaint)
            cursorX += dateW + gap
        }

        if (showSeconds) {
            val secRect = RectF(cursorX, pillTop, cursorX + secW, pillBottom)
            val secBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = secPillBg
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(secRect, pillH / 2f, pillH / 2f, secBgPaint)
            val baseline = centerY - (secPaint.ascent() + secPaint.descent()) / 2f
            canvas.drawText(secondText, secRect.centerX(), baseline, secPaint)
        }
    }

    private fun drawAnalogFace(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        dialRadius: Float,
        now: Date,
        dateParts: MotoDateParts,
        showDate: Boolean,
        showSeconds: Boolean,
        palette: ExpressiveColors,
        dialBgColor: Int,
        datePillBg: Int,
        isDarkMode: Boolean,
        displayTypeface: Typeface,
    ) {
        val cal = Calendar.getInstance().apply { time = now }
        val seconds = cal.get(Calendar.SECOND)
        val minutes = cal.get(Calendar.MINUTE) + seconds / 60f
        val hours = (cal.get(Calendar.HOUR) % 12) + minutes / 60f

        // Delicate concentric inner track ring
        val innerTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.outlineVariant, if (isDarkMode) 56 else 78)
            style = Paint.Style.STROKE
            strokeWidth = (dialRadius * 0.014f).coerceIn(1f, 2.5f)
        }
        canvas.drawCircle(cx, cy, dialRadius * 0.875f, innerTrackPaint)

        // Moto Widget indices: bold rounded capsule pills at 12/3/6/9, crisp dots in between
        val cardinalPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.onSurfaceVariant, if (isDarkMode) 115 else 105)
            style = Paint.Style.FILL
        }

        for (i in 0 until 12) {
            val angle = (i * 30.0 - 90.0) * PI / 180.0
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            if (i % 3 == 0) {
                val isTwelve = i == 0
                cardinalPillPaint.color = if (isTwelve) palette.primary else palette.onSurface
                cardinalPillPaint.strokeWidth = (dialRadius * if (isTwelve) 0.068f else 0.052f).coerceIn(2.5f, 10f)
                val inner = dialRadius * if (isTwelve) 0.785f else 0.815f
                val outer = dialRadius * 0.915f
                canvas.drawLine(
                    cx + inner * cosA,
                    cy + inner * sinA,
                    cx + outer * cosA,
                    cy + outer * sinA,
                    cardinalPillPaint,
                )
            } else {
                val rPos = dialRadius * 0.875f
                canvas.drawCircle(
                    cx + rPos * cosA,
                    cy + rPos * sinA,
                    (dialRadius * 0.025f).coerceIn(1.8f, 4.5f),
                    dotPaint,
                )
            }
        }

        // Crisp Moto cardinal numerals (12, 3, 6, 9) when dial has comfortable room
        val drawNumerals = dialRadius >= 56f
        if (drawNumerals) {
            val numSize = (dialRadius * 0.165f).coerceIn(10f, 28f)
            val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.onSurfaceVariant
                textSize = numSize
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
            }
            val numOffset = dialRadius * 0.64f
            val numMidDy = -(numPaint.ascent() + numPaint.descent()) / 2f
            canvas.drawText("12", cx, cy - numOffset + numMidDy, numPaint)
            canvas.drawText("6", cx, cy + numOffset + numMidDy, numPaint)
            canvas.drawText("3", cx + numOffset, cy + numMidDy, numPaint)
            canvas.drawText("9", cx - numOffset, cy + numMidDy, numPaint)
        }

        // Compact date pill safely positioned between pivot and the "6" marker
        if (showDate) {
            val pillLabel = "${dateParts.weekday} ${dateParts.dayNumber}"
            val pillH = (dialRadius * 0.19f).coerceIn(18f, 34f)
            val textSize = (pillH * 0.56f).coerceIn(10f, 19f)
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.onSecondaryContainer
                this.textSize = textSize
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.05f
            }
            val pillW = textPaint.measureText(pillLabel) + pillH * 0.85f
            val pillCy = cy + dialRadius * (if (drawNumerals) 0.35f else 0.44f)
            val pillRect = RectF(cx - pillW / 2f, pillCy - pillH / 2f, cx + pillW / 2f, pillCy + pillH / 2f)
            val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = datePillBg
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillBgPaint)
            val baseline = pillCy - (textPaint.ascent() + textPaint.descent()) / 2f
            canvas.drawText(pillLabel, cx, baseline, textPaint)
        }

        // Sculpted Moto capsule hour hand (with subtle counterweight)
        val hourAngle = (hours * 30.0 - 90.0) * PI / 180.0
        val hourCos = cos(hourAngle).toFloat()
        val hourSin = sin(hourAngle).toFloat()
        val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            strokeWidth = (dialRadius * 0.115f).coerceIn(6f, 20f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(
            cx - dialRadius * 0.07f * hourCos,
            cy - dialRadius * 0.07f * hourSin,
            cx + dialRadius * 0.44f * hourCos,
            cy + dialRadius * 0.44f * hourSin,
            hourPaint,
        )

        // Sculpted Moto capsule minute hand in primary accent + delicate inner hollow flute
        val minuteAngle = (minutes * 6.0 - 90.0) * PI / 180.0
        val minCos = cos(minuteAngle).toFloat()
        val minSin = sin(minuteAngle).toFloat()
        val minStroke = (dialRadius * 0.088f).coerceIn(5f, 15f)
        val minutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.primary
            strokeWidth = minStroke
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(
            cx - dialRadius * 0.08f * minCos,
            cy - dialRadius * 0.08f * minSin,
            cx + dialRadius * 0.69f * minCos,
            cy + dialRadius * 0.69f * minSin,
            minutePaint,
        )
        val minuteFlutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(dialBgColor, 155)
            strokeWidth = (minStroke * 0.30f).coerceIn(1.5f, 4.5f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(
            cx + dialRadius * 0.16f * minCos,
            cy + dialRadius * 0.16f * minSin,
            cx + dialRadius * 0.56f * minCos,
            cy + dialRadius * 0.56f * minSin,
            minuteFlutePaint,
        )

        // Signature Moto sweeping second hand with accent dot tip
        if (showSeconds) {
            val secAngle = (seconds * 6.0 - 90.0) * PI / 180.0
            val secCos = cos(secAngle).toFloat()
            val secSin = sin(secAngle).toFloat()
            val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.tertiary
                strokeWidth = (dialRadius * 0.024f).coerceIn(2f, 4.5f)
                strokeCap = Paint.Cap.ROUND
            }
            val tipDist = dialRadius * 0.78f
            canvas.drawLine(
                cx - dialRadius * 0.18f * secCos,
                cy - dialRadius * 0.18f * secSin,
                cx + tipDist * secCos,
                cy + tipDist * secSin,
                secPaint,
            )
            val secDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.tertiary
                style = Paint.Style.FILL
            }
            canvas.drawCircle(
                cx + dialRadius * 0.66f * secCos,
                cy + dialRadius * 0.66f * secSin,
                (dialRadius * 0.036f).coerceIn(2.5f, 6f),
                secDotPaint,
            )
        }

        // Two-layer bullseye center pivot cap
        val pivotOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (showSeconds) palette.tertiary else palette.primary
            style = Paint.Style.FILL
        }
        val pivotInner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dialBgColor
            style = Paint.Style.FILL
        }
        val outerR = (dialRadius * 0.072f).coerceIn(4.5f, 13f)
        canvas.drawCircle(cx, cy, outerR, pivotOuter)
        canvas.drawCircle(cx, cy, outerR * 0.42f, pivotInner)
    }
}
