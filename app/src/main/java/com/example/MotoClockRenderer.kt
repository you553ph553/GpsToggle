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

internal fun resolveUse24Hour(context: Context, timeFormat: ClockTimeFormat): Boolean {
    return when (timeFormat) {
        ClockTimeFormat.H24 -> true
        ClockTimeFormat.H12 -> false
        ClockTimeFormat.AUTO -> DateFormat.is24HourFormat(context)
    }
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
 * Renders Motorola Moto Widget Material You inspired clock faces (Moto Layered, Ring,
 * Poster, Glass, Minimal) across all shapes, color themes, digital layouts, and analog hand styles.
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
        val cal = Calendar.getInstance().apply { time = now }
        val is24h = resolveUse24Hour(context, settings.clockTimeFormat)
        val hourText = SimpleDateFormat(if (is24h) "HH" else "hh", Locale.getDefault()).format(now)
        val minuteText = SimpleDateFormat("mm", Locale.getDefault()).format(now)
        val secondText = SimpleDateFormat("ss", Locale.getDefault()).format(now)
        val amPmText = if (is24h) null else {
            if (cal.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
        }
        val dateParts = formatMotoDateParts(now)
        val minDim = min(rect.width(), rect.height())

        val clockColors = ClockThemePalette.resolve(
            theme = settings.clockColorTheme,
            face = settings.clockFace,
            basePalette = palette,
            isDarkMode = isDarkMode,
            opacity = settings.clockOpacity,
        )

        if (settings.clockFace == ClockFace.MOTO_OVERLAP) {
            drawMotoOverlapClock(
                canvas = canvas,
                rect = rect,
                cal = cal,
                hourText = hourText,
                minuteText = minuteText,
                dateParts = dateParts,
                settings = settings,
                colors = clockColors,
                displayTypeface = displayTypeface,
            )
            return
        }

        val isMinimal = settings.clockFace == ClockFace.MINIMAL
        val isRing = settings.clockFace == ClockFace.MOTO_RING
        val isPoster = settings.clockFace == ClockFace.MOTO_POSTER
        val isScalloped = settings.clockShape == ClockShape.COOKIE ||
            settings.clockShape == ClockShape.CLOVER

        // 1. Outer shell (skip for MINIMAL floating look)
        if (!isMinimal) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    rect.left,
                    rect.top,
                    rect.right,
                    rect.bottom,
                    clockColors.outerTop,
                    clockColors.outerBottom,
                    Shader.TileMode.CLAMP,
                )
                style = Paint.Style.FILL
            }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = clockColors.outerRim
                style = Paint.Style.STROKE
                strokeWidth = (minDim * if (isRing) 0.020f else 0.013f).coerceIn(1.5f, 4.5f)
            }
            drawOuterShell(canvas, rect, settings.clockShape, minDim, bgPaint, strokePaint)
        }

        // 2. Inner recessed tonal layer (for MOTO_LAYERED and GLASS)
        val hasInnerLayer = Color.alpha(clockColors.innerSurface) > 0 && !isMinimal && !isRing && !isPoster
        if (hasInnerLayer) {
            val innerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = clockColors.innerSurface
                style = Paint.Style.FILL
            }
            val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = clockColors.innerRim
                style = Paint.Style.STROKE
                strokeWidth = (minDim * 0.008f).coerceIn(1f, 2.2f)
            }
            if (settings.clockStyle == ClockStyle.ANALOG) {
                val dialR = minDim * (if (isScalloped) 0.39f else 0.43f)
                canvas.drawCircle(rect.centerX(), rect.centerY(), dialR, innerFillPaint)
                canvas.drawCircle(rect.centerX(), rect.centerY(), dialR, innerRimPaint)
            } else {
                drawDigitalInnerBezel(canvas, rect, settings.clockShape, minDim, innerFillPaint, innerRimPaint)
            }
        }

        // 3. MOTO_RING signature minute progress sweep arc
        if (isRing) {
            val seconds = cal.get(Calendar.SECOND)
            val minuteFrac = (cal.get(Calendar.MINUTE) + seconds / 60f) / 60f
            val sweepAngle = (minuteFrac * 360f).coerceIn(6f, 360f)
            val ringPad = (minDim * 0.055f).coerceAtLeast(10f)
            val arcStroke = (minDim * 0.026f).coerceIn(4f, 10f)
            val arcRect = if (settings.clockShape == ClockShape.SQUIRCLE || settings.clockShape == ClockShape.PILL) {
                val r = min(rect.width(), rect.height()) / 2f - ringPad
                RectF(rect.centerX() - r, rect.centerY() - r, rect.centerX() + r, rect.centerY() + r)
            } else {
                val r = minDim * (if (isScalloped) 0.37f else 0.435f)
                RectF(rect.centerX() - r, rect.centerY() - r, rect.centerX() + r, rect.centerY() + r)
            }
            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = clockColors.trackColor
                style = Paint.Style.STROKE
                strokeWidth = arcStroke
                strokeCap = Paint.Cap.ROUND
            }
            val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = clockColors.accent
                style = Paint.Style.STROKE
                strokeWidth = arcStroke
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(arcRect, 0f, 360f, false, trackPaint)
            canvas.drawArc(arcRect, -90f, sweepAngle, false, sweepPaint)
        }

        // 4. Clock face content (analog or digital)
        if (settings.clockStyle == ClockStyle.ANALOG) {
            val dialR = minDim * (if (isScalloped) 0.385f else if (isRing) 0.39f else 0.425f)
            drawAnalogFace(
                canvas = canvas,
                cx = rect.centerX(),
                cy = rect.centerY(),
                dialRadius = dialR,
                cal = cal,
                dateParts = dateParts,
                showDate = settings.clockShowDate,
                showSeconds = settings.clockShowSeconds,
                showNumerals = settings.clockShowNumerals,
                handsStyle = settings.clockAnalogHands,
                colors = clockColors,
                isMinimal = isMinimal,
                isPoster = isPoster,
                displayTypeface = displayTypeface,
            )
            return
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
                amPmText = amPmText,
                dateParts = dateParts,
                showDate = settings.clockShowDate,
                showSeconds = settings.clockShowSeconds,
                colors = clockColors,
                isMinimal = isMinimal,
                isPoster = isPoster,
                displayTypeface = displayTypeface,
            )
        } else {
            drawDigitalHorizontal(
                canvas = canvas,
                rect = rect,
                hourText = hourText,
                minuteText = minuteText,
                secondText = secondText,
                amPmText = amPmText,
                dateParts = dateParts,
                showDate = settings.clockShowDate,
                showSeconds = settings.clockShowSeconds,
                colors = clockColors,
                isMinimal = isMinimal,
                isPoster = isPoster,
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

    private fun drawDigitalInnerBezel(
        canvas: Canvas,
        rect: RectF,
        shape: ClockShape,
        minDim: Float,
        innerFillPaint: Paint,
        innerRimPaint: Paint,
    ) {
        when (shape) {
            ClockShape.SQUIRCLE -> {
                val inset = minDim * 0.055f
                val innerRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
                val r = (minDim * 0.20f).coerceAtLeast(18f)
                canvas.drawRoundRect(innerRect, r, r, innerFillPaint)
                canvas.drawRoundRect(innerRect, r, r, innerRimPaint)
            }
            ClockShape.PILL -> {
                val inset = minDim * 0.055f
                val innerRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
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
                val innerR = minDim * (if (shape == ClockShape.COOKIE) 0.41f else 0.39f)
                canvas.drawCircle(rect.centerX(), rect.centerY(), innerR, innerFillPaint)
                canvas.drawCircle(rect.centerX(), rect.centerY(), innerR, innerRimPaint)
            }
        }
    }

    private fun drawDigitalStacked(
        canvas: Canvas,
        rect: RectF,
        hourText: String,
        minuteText: String,
        secondText: String,
        amPmText: String?,
        dateParts: MotoDateParts,
        showDate: Boolean,
        showSeconds: Boolean,
        colors: ClockColorsArgb,
        isMinimal: Boolean,
        isPoster: Boolean,
        displayTypeface: Typeface,
    ) {
        val minDim = min(rect.width(), rect.height())
        val cx = rect.centerX()

        val hasBottomPills = showDate || showSeconds || amPmText != null
        var digitSize = min(
            rect.height() * (if (isPoster) 0.38f else if (hasBottomPills) 0.335f else 0.41f),
            rect.width() * (if (isPoster) 0.56f else 0.50f),
        )
        val hourPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.hourColor
            textSize = digitSize
            typeface = displayTypeface
            textAlign = Paint.Align.CENTER
            letterSpacing = if (isPoster) -0.055f else -0.04f
            if (isMinimal) setShadowLayer(12f, 0f, 3f, withAlpha(Color.BLACK, 130))
        }
        val minutePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.minuteColor
            textSize = digitSize
            typeface = displayTypeface
            textAlign = Paint.Align.CENTER
            letterSpacing = if (isPoster) -0.055f else -0.04f
            if (isMinimal) setShadowLayer(12f, 0f, 3f, withAlpha(Color.BLACK, 130))
        }

        val maxDigitW = rect.width() * (if (isPoster) 0.76f else 0.66f)
        val measuredMax = maxOf(hourPaint.measureText(hourText), minutePaint.measureText(minuteText))
        if (measuredMax > maxDigitW && measuredMax > 0f) {
            digitSize *= maxDigitW / measuredMax
            hourPaint.textSize = digitSize
            minutePaint.textSize = digitSize
        }

        val capH = digitSize * 0.72f
        val lineGap = digitSize * (if (isPoster) 0.03f else 0.06f)
        val pillH = (minDim * 0.12f).coerceIn(22f, 38f)
        val pillGap = if (hasBottomPills) (minDim * 0.055f).coerceIn(10f, 20f) else 0f
        val totalH = capH * 2f + lineGap + pillGap + (if (hasBottomPills) pillH else 0f)

        val topY = rect.centerY() - totalH / 2f
        val hourBaseline = topY + capH
        val minuteBaseline = hourBaseline + lineGap + capH

        if (isPoster) {
            // Subtle horizontal poster divider pill behind minutes
            val minW = minutePaint.measureText(minuteText) + digitSize * 0.24f
            val minPadY = digitSize * 0.11f
            val minRect = RectF(
                cx - minW / 2f,
                minuteBaseline - capH - minPadY * 0.55f,
                cx + minW / 2f,
                minuteBaseline + minPadY,
            )
            val posterPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(colors.hourColor, 34)
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(minRect, minRect.height() * 0.34f, minRect.height() * 0.34f, posterPillPaint)
        }

        canvas.drawText(hourText, cx, hourBaseline, hourPaint)
        canvas.drawText(minuteText, cx, minuteBaseline, minutePaint)

        if (hasBottomPills) {
            val pillCenterY = minuteBaseline + pillGap + pillH / 2f
            val pillTextSize = (pillH * 0.48f).coerceIn(11f, 19f)
            drawBottomStatusPills(
                canvas = canvas,
                centerX = cx,
                centerY = pillCenterY,
                pillH = pillH,
                textSize = pillTextSize,
                maxRowWidth = rect.width() * 0.78f,
                dateParts = dateParts,
                secondText = secondText,
                amPmText = amPmText,
                showDate = showDate,
                showSeconds = showSeconds,
                colors = colors,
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
        amPmText: String?,
        dateParts: MotoDateParts,
        showDate: Boolean,
        showSeconds: Boolean,
        colors: ClockColorsArgb,
        isMinimal: Boolean,
        isPoster: Boolean,
        displayTypeface: Typeface,
    ) {
        val minDim = min(rect.width(), rect.height())
        val cx = rect.centerX()

        var digitSize = min(
            rect.height() * (if (showDate) 0.42f else 0.50f),
            rect.width() * (if (showSeconds) 0.27f else 0.34f),
        )
        val hourPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.hourColor
            textSize = digitSize
            typeface = displayTypeface
            textAlign = Paint.Align.LEFT
            letterSpacing = if (isPoster) -0.055f else -0.04f
            if (isMinimal) setShadowLayer(12f, 0f, 3f, withAlpha(Color.BLACK, 130))
        }
        val minutePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.minuteColor
            textSize = digitSize
            typeface = displayTypeface
            textAlign = Paint.Align.LEFT
            letterSpacing = if (isPoster) -0.055f else -0.04f
            if (isMinimal) setShadowLayer(12f, 0f, 3f, withAlpha(Color.BLACK, 130))
        }

        fun measureRowWidth(size: Float): Float {
            hourPaint.textSize = size
            minutePaint.textSize = size
            val hw = hourPaint.measureText(hourText)
            val mw = minutePaint.measureText(minuteText)
            val colonW = size * 0.24f
            val secW = if (showSeconds) size * 0.45f else 0f
            val amPmW = if (amPmText != null && !showSeconds) size * 0.34f else 0f
            return hw + colonW + mw + secW + amPmW
        }

        val maxTimeW = rect.width() * 0.82f
        var rowW = measureRowWidth(digitSize)
        if (rowW > maxTimeW && rowW > 0f) {
            digitSize *= maxTimeW / rowW
            rowW = measureRowWidth(digitSize)
        }

        val capH = digitSize * 0.72f
        val pillH = (minDim * 0.135f).coerceIn(22f, 38f)
        val hasBottomPills = showDate || (showSeconds && amPmText != null)
        val dateGap = if (hasBottomPills) (minDim * 0.065f).coerceIn(10f, 22f) else 0f
        val totalH = capH + dateGap + (if (hasBottomPills) pillH else 0f)

        val topY = rect.centerY() - totalH / 2f
        val baseline = topY + capH
        val opticalMidY = baseline - capH / 2f

        var cursorX = cx - rowW / 2f
        canvas.drawText(hourText, cursorX, baseline, hourPaint)
        cursorX += hourPaint.measureText(hourText)

        val colonW = digitSize * 0.24f
        val dotR = (digitSize * 0.056f).coerceIn(3f, 10f)
        val dotOffset = capH * 0.21f
        val colonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isPoster) colors.hourColor else colors.accent
            style = Paint.Style.FILL
            if (isMinimal) setShadowLayer(8f, 0f, 2f, withAlpha(Color.BLACK, 120))
        }
        canvas.drawCircle(cursorX + colonW / 2f, opticalMidY - dotOffset, dotR, colonPaint)
        canvas.drawCircle(cursorX + colonW / 2f, opticalMidY + dotOffset, dotR, colonPaint)
        cursorX += colonW

        canvas.drawText(minuteText, cursorX, baseline, minutePaint)
        cursorX += minutePaint.measureText(minuteText)

        if (showSeconds) {
            val secGap = digitSize * 0.09f
            val secW = digitSize * 0.36f
            val secH = (capH * 0.56f).coerceIn(22f, 52f)
            val secRect = RectF(cursorX + secGap, opticalMidY - secH / 2f, cursorX + secGap + secW, opticalMidY + secH / 2f)
            val secBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isPoster) colors.datePillBg else colors.secondaryAccent
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(secRect, secH / 2f, secH / 2f, secBgPaint)

            val secTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isPoster) colors.dateText else colors.onSecondaryAccent
                textSize = secH * 0.54f
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
            }
            val secBaseline = secRect.centerY() - (secTextPaint.ascent() + secTextPaint.descent()) / 2f
            canvas.drawText(secondText, secRect.centerX(), secBaseline, secTextPaint)
        } else if (amPmText != null) {
            val tagGap = digitSize * 0.08f
            val tagW = digitSize * 0.26f
            val tagH = (capH * 0.42f).coerceIn(18f, 38f)
            val tagRect = RectF(cursorX + tagGap, opticalMidY - tagH / 2f, cursorX + tagGap + tagW, opticalMidY + tagH / 2f)
            val tagBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.datePillBg
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(tagRect, tagH / 2f, tagH / 2f, tagBg)
            val tagPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.dateText
                textSize = tagH * 0.54f
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
            }
            val tagBase = tagRect.centerY() - (tagPaint.ascent() + tagPaint.descent()) / 2f
            canvas.drawText(amPmText, tagRect.centerX(), tagBase, tagPaint)
        }

        if (hasBottomPills) {
            val pillCenterY = baseline + dateGap + pillH / 2f
            val pillTextSize = (pillH * 0.48f).coerceIn(11f, 19f)
            drawBottomStatusPills(
                canvas = canvas,
                centerX = cx,
                centerY = pillCenterY,
                pillH = pillH,
                textSize = pillTextSize,
                maxRowWidth = rect.width() * 0.78f,
                dateParts = dateParts,
                secondText = secondText,
                amPmText = if (showSeconds) amPmText else null,
                showDate = showDate,
                showSeconds = false,
                colors = colors,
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
        amPmText: String?,
        showDate: Boolean,
        showSeconds: Boolean,
        colors: ClockColorsArgb,
        displayTypeface: Typeface,
    ) {
        val gap = pillH * 0.24f
        var resolvedTextSize = textSize
        val padH = pillH * 0.46f

        val dayPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.dateDayText
            this.textSize = resolvedTextSize
            typeface = displayTypeface
            letterSpacing = 0.06f
        }
        val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.dateText
            this.textSize = resolvedTextSize
            typeface = displayTypeface
            letterSpacing = 0.04f
        }
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.onSecondaryAccent
            this.textSize = resolvedTextSize
            typeface = displayTypeface
            textAlign = Paint.Align.CENTER
        }

        val itemsCount = (if (showDate) 1 else 0) + (if (showSeconds) 1 else 0) + (if (amPmText != null) 1 else 0)
        val totalGap = if (itemsCount > 1) gap * (itemsCount - 1) else 0f

        fun measureWidths(): Triple<Float, Float, Float> {
            val dotSpace = resolvedTextSize * 0.85f
            val dateW = if (showDate) {
                padH * 2f + dayPaint.measureText(dateParts.weekday) + dotSpace + datePaint.measureText(dateParts.dayMonth)
            } else 0f
            val secW = if (showSeconds) maxOf(pillH * 1.15f, badgePaint.measureText(secondText) + padH * 1.0f) else 0f
            val amW = if (amPmText != null) maxOf(pillH * 1.25f, datePaint.measureText(amPmText) + padH * 1.0f) else 0f
            return Triple(dateW, secW, amW)
        }

        var (dateW, secW, amW) = measureWidths()
        var totalW = dateW + secW + amW + totalGap
        if (totalW > maxRowWidth && totalW > 0f) {
            val s = maxRowWidth / totalW
            resolvedTextSize *= s
            dayPaint.textSize = resolvedTextSize
            datePaint.textSize = resolvedTextSize
            badgePaint.textSize = resolvedTextSize
            val shrunk = measureWidths()
            dateW = shrunk.first
            secW = shrunk.second
            amW = shrunk.third
            totalW = dateW + secW + amW + totalGap
        }

        var cursorX = centerX - totalW / 2f
        val pillTop = centerY - pillH / 2f
        val pillBottom = centerY + pillH / 2f

        if (showDate) {
            val pillRect = RectF(cursorX, pillTop, cursorX + dateW, pillBottom)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.datePillBg
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, bgPaint)

            val baseline = centerY - (datePaint.ascent() + datePaint.descent()) / 2f
            var tx = pillRect.left + padH
            canvas.drawText(dateParts.weekday, tx, baseline, dayPaint)
            tx += dayPaint.measureText(dateParts.weekday)

            val dotSpace = resolvedTextSize * 0.85f
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.accent
                style = Paint.Style.FILL
            }
            canvas.drawCircle(tx + dotSpace / 2f, centerY, (resolvedTextSize * 0.16f).coerceIn(2f, 4f), dotPaint)
            tx += dotSpace

            canvas.drawText(dateParts.dayMonth, tx, baseline, datePaint)
            cursorX += dateW + gap
        }

        if (amPmText != null) {
            val amRect = RectF(cursorX, pillTop, cursorX + amW, pillBottom)
            val amBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.datePillBg
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(amRect, pillH / 2f, pillH / 2f, amBg)
            datePaint.textAlign = Paint.Align.CENTER
            val baseline = centerY - (datePaint.ascent() + datePaint.descent()) / 2f
            canvas.drawText(amPmText, amRect.centerX(), baseline, datePaint)
            datePaint.textAlign = Paint.Align.LEFT
            cursorX += amW + gap
        }

        if (showSeconds) {
            val secRect = RectF(cursorX, pillTop, cursorX + secW, pillBottom)
            val secBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.secondaryAccent
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(secRect, pillH / 2f, pillH / 2f, secBgPaint)
            val baseline = centerY - (badgePaint.ascent() + badgePaint.descent()) / 2f
            canvas.drawText(secondText, secRect.centerX(), baseline, badgePaint)
        }
    }

    private fun drawAnalogFace(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        dialRadius: Float,
        cal: Calendar,
        dateParts: MotoDateParts,
        showDate: Boolean,
        showSeconds: Boolean,
        showNumerals: Boolean,
        handsStyle: ClockAnalogHands,
        colors: ClockColorsArgb,
        isMinimal: Boolean,
        isPoster: Boolean,
        displayTypeface: Typeface,
    ) {
        val seconds = cal.get(Calendar.SECOND)
        val minutes = cal.get(Calendar.MINUTE) + seconds / 60f
        val hours = (cal.get(Calendar.HOUR) % 12) + minutes / 60f

        if (!isMinimal) {
            val innerTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.trackColor
                style = Paint.Style.STROKE
                strokeWidth = (dialRadius * 0.014f).coerceIn(1f, 2.5f)
            }
            canvas.drawCircle(cx, cy, dialRadius * 0.875f, innerTrackPaint)
        }

        val cardinalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = if (handsStyle == ClockAnalogHands.MODERN) Paint.Cap.SQUARE else Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(colors.numeralColor, if (isMinimal) 160 else 120)
            style = Paint.Style.FILL
        }

        for (i in 0 until 12) {
            val angle = (i * 30.0 - 90.0) * PI / 180.0
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            if (i % 3 == 0) {
                val isTwelve = i == 0
                cardinalPaint.color = if (isTwelve && !isPoster) colors.accent else colors.hourColor
                cardinalPaint.strokeWidth = when (handsStyle) {
                    ClockAnalogHands.NEEDLE -> (dialRadius * if (isTwelve) 0.036f else 0.026f).coerceIn(2f, 6f)
                    ClockAnalogHands.MODERN -> (dialRadius * if (isTwelve) 0.080f else 0.060f).coerceIn(3f, 12f)
                    ClockAnalogHands.CAPSULE -> (dialRadius * if (isTwelve) 0.068f else 0.052f).coerceIn(2.5f, 10f)
                }
                val inner = dialRadius * if (isTwelve) 0.785f else 0.815f
                val outer = dialRadius * 0.915f
                canvas.drawLine(
                    cx + inner * cosA,
                    cy + inner * sinA,
                    cx + outer * cosA,
                    cy + outer * sinA,
                    cardinalPaint,
                )
            } else {
                val rPos = dialRadius * 0.875f
                canvas.drawCircle(
                    cx + rPos * cosA,
                    cy + rPos * sinA,
                    (dialRadius * 0.024f).coerceIn(1.8f, 4.5f),
                    dotPaint,
                )
            }
        }

        val drawNumerals = showNumerals && dialRadius >= 56f
        if (drawNumerals) {
            val numSize = (dialRadius * 0.165f).coerceIn(10f, 28f)
            val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.numeralColor
                textSize = numSize
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
                if (isMinimal) setShadowLayer(8f, 0f, 2f, withAlpha(Color.BLACK, 130))
            }
            val numOffset = dialRadius * 0.64f
            val numMidDy = -(numPaint.ascent() + numPaint.descent()) / 2f
            canvas.drawText("12", cx, cy - numOffset + numMidDy, numPaint)
            canvas.drawText("6", cx, cy + numOffset + numMidDy, numPaint)
            canvas.drawText("3", cx + numOffset, cy + numMidDy, numPaint)
            canvas.drawText("9", cx - numOffset, cy + numMidDy, numPaint)
        }

        if (showDate) {
            val pillLabel = "${dateParts.weekday} ${dateParts.dayNumber}"
            val pillH = (dialRadius * 0.19f).coerceIn(18f, 34f)
            val textSize = (pillH * 0.56f).coerceIn(10f, 19f)
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.dateText
                this.textSize = textSize
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.05f
            }
            val pillW = textPaint.measureText(pillLabel) + pillH * 0.85f
            val pillCy = cy + dialRadius * (if (drawNumerals) 0.35f else 0.44f)
            val pillRect = RectF(cx - pillW / 2f, pillCy - pillH / 2f, cx + pillW / 2f, pillCy + pillH / 2f)
            val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.datePillBg
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillBgPaint)
            val baseline = pillCy - (textPaint.ascent() + textPaint.descent()) / 2f
            canvas.drawText(pillLabel, cx, baseline, textPaint)
        }

        val hourAngle = (hours * 30.0 - 90.0) * PI / 180.0
        val hourCos = cos(hourAngle).toFloat()
        val hourSin = sin(hourAngle).toFloat()
        val minuteAngle = (minutes * 6.0 - 90.0) * PI / 180.0
        val minCos = cos(minuteAngle).toFloat()
        val minSin = sin(minuteAngle).toFloat()

        val handCap = if (handsStyle == ClockAnalogHands.MODERN) Paint.Cap.BUTT else Paint.Cap.ROUND
        val hourWidth = when (handsStyle) {
            ClockAnalogHands.CAPSULE -> (dialRadius * 0.115f).coerceIn(6f, 20f)
            ClockAnalogHands.NEEDLE -> (dialRadius * 0.048f).coerceIn(3f, 9f)
            ClockAnalogHands.MODERN -> (dialRadius * 0.135f).coerceIn(7f, 22f)
        }
        val minWidth = when (handsStyle) {
            ClockAnalogHands.CAPSULE -> (dialRadius * 0.088f).coerceIn(5f, 15f)
            ClockAnalogHands.NEEDLE -> (dialRadius * 0.032f).coerceIn(2.5f, 6.5f)
            ClockAnalogHands.MODERN -> (dialRadius * 0.098f).coerceIn(5.5f, 16f)
        }

        val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.hourColor
            strokeWidth = hourWidth
            strokeCap = handCap
            if (isMinimal) setShadowLayer(10f, 0f, 3f, withAlpha(Color.BLACK, 120))
        }
        canvas.drawLine(
            cx - dialRadius * 0.07f * hourCos,
            cy - dialRadius * 0.07f * hourSin,
            cx + dialRadius * (if (handsStyle == ClockAnalogHands.NEEDLE) 0.50f else 0.44f) * hourCos,
            cy + dialRadius * (if (handsStyle == ClockAnalogHands.NEEDLE) 0.50f else 0.44f) * hourSin,
            hourPaint,
        )

        val minutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.minuteColor
            strokeWidth = minWidth
            strokeCap = handCap
            if (isMinimal) setShadowLayer(10f, 0f, 3f, withAlpha(Color.BLACK, 120))
        }
        val minLen = if (handsStyle == ClockAnalogHands.NEEDLE) 0.74f else 0.69f
        canvas.drawLine(
            cx - dialRadius * 0.08f * minCos,
            cy - dialRadius * 0.08f * minSin,
            cx + dialRadius * minLen * minCos,
            cy + dialRadius * minLen * minSin,
            minutePaint,
        )

        if (handsStyle == ClockAnalogHands.CAPSULE) {
            val fluteColor = if (Color.alpha(colors.innerSurface) > 60) colors.innerSurface else colors.outerTop
            val minuteFlutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(if (Color.alpha(fluteColor) > 40) fluteColor else Color.BLACK, 155)
                strokeWidth = (minWidth * 0.30f).coerceIn(1.5f, 4.5f)
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(
                cx + dialRadius * 0.16f * minCos,
                cy + dialRadius * 0.16f * minSin,
                cx + dialRadius * 0.56f * minCos,
                cy + dialRadius * 0.56f * minSin,
                minuteFlutePaint,
            )
        } else if (handsStyle == ClockAnalogHands.MODERN) {
            val tipDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.secondaryAccent
                style = Paint.Style.FILL
            }
            canvas.drawCircle(
                cx + dialRadius * 0.61f * minCos,
                cy + dialRadius * 0.61f * minSin,
                (minWidth * 0.30f).coerceIn(2f, 5f),
                tipDot,
            )
        }

        if (showSeconds) {
            val secAngle = (seconds * 6.0 - 90.0) * PI / 180.0
            val secCos = cos(secAngle).toFloat()
            val secSin = sin(secAngle).toFloat()
            val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isPoster) colors.hourColor else colors.secondaryAccent
                strokeWidth = (dialRadius * 0.024f).coerceIn(2f, 4.5f)
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(
                cx - dialRadius * 0.18f * secCos,
                cy - dialRadius * 0.18f * secSin,
                cx + dialRadius * 0.78f * secCos,
                cy + dialRadius * 0.78f * secSin,
                secPaint,
            )
            val secDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isPoster) colors.hourColor else colors.secondaryAccent
                style = Paint.Style.FILL
            }
            canvas.drawCircle(
                cx + dialRadius * 0.66f * secCos,
                cy + dialRadius * 0.66f * secSin,
                (dialRadius * 0.036f).coerceIn(2.5f, 6f),
                secDotPaint,
            )
        }

        val pivotOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (showSeconds && !isPoster) colors.secondaryAccent else colors.accent
            style = Paint.Style.FILL
        }
        val pivotHoleColor = if (Color.alpha(colors.innerSurface) > 80) {
            colors.innerSurface
        } else if (Color.alpha(colors.outerTop) > 80) {
            colors.outerTop
        } else {
            Color.BLACK
        }
        val pivotInner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(pivotHoleColor, 235)
            style = Paint.Style.FILL
        }
        val outerR = (dialRadius * 0.072f).coerceIn(4.5f, 13f)
        canvas.drawCircle(cx, cy, outerR, pivotOuter)
        canvas.drawCircle(cx, cy, outerR * 0.42f, pivotInner)
    }

    /**
     * Exact reproduction of the user's reference Moto clock:
     * - Back shape: flat rounded rectangle (bottom-right) in soft sky accent.
     * - Front shape: flat solid circle (top-left) overlapping the rectangle's corner.
     * - Hour hand: thick flat rounded capsule drawn underneath.
     * - Minute hand: sleeker darker flat rounded capsule drawn directly on top, no center pin.
     * Zero strokes, zero gradients, zero ticks, zero clutter.
     */
    private fun drawMotoOverlapClock(
        canvas: Canvas,
        rect: RectF,
        cal: Calendar,
        hourText: String,
        minuteText: String,
        dateParts: MotoDateParts,
        settings: AppearanceSettings,
        colors: ClockColorsArgb,
        displayTypeface: Typeface,
    ) {
        val ratio = MotoOverlapGeometry.ASPECT_HEIGHT_PER_WIDTH
        val compW = min(rect.width(), rect.height() / ratio)
        val compH = compW * ratio
        val ox = rect.centerX() - compW / 2f
        val oy = rect.centerY() - compH / 2f

        // 1. Back rounded rectangle (bottom-right)
        val backRect = RectF(
            ox + compW * MotoOverlapGeometry.BACK_LEFT_RATIO,
            oy + compW * MotoOverlapGeometry.BACK_TOP_RATIO,
            ox + compW * MotoOverlapGeometry.BACK_RIGHT_RATIO,
            oy + compW * MotoOverlapGeometry.BACK_BOTTOM_RATIO,
        )
        val backCorner = compW * MotoOverlapGeometry.BACK_CORNER_RATIO
        val backPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.overlapBackRectBg
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(backRect, backCorner, backCorner, backPaint)

        // 2. Front circle (top-left), overlapping the top-left corner of the rounded rectangle
        val cx = ox + compW * MotoOverlapGeometry.CIRCLE_CX_RATIO
        val cy = oy + compW * MotoOverlapGeometry.CIRCLE_CY_RATIO
        val circleR = compW * MotoOverlapGeometry.CIRCLE_R_RATIO
        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.overlapCircleBg
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, circleR, circlePaint)

        if (settings.clockStyle == ClockStyle.ANALOG) {
            val seconds = cal.get(Calendar.SECOND)
            val minutes = cal.get(Calendar.MINUTE) + seconds / 60f
            val hours = (cal.get(Calendar.HOUR) % 12) + minutes / 60f

            // Hour hand FIRST (underneath), thick rounded capsule
            val hourAngle = (hours * 30.0 - 90.0) * PI / 180.0
            val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.overlapHourHand
                strokeWidth = circleR * MotoOverlapGeometry.HOUR_HAND_STROKE_RATIO
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(
                cx,
                cy,
                cx + circleR * MotoOverlapGeometry.HOUR_HAND_LEN_RATIO * cos(hourAngle).toFloat(),
                cy + circleR * MotoOverlapGeometry.HOUR_HAND_LEN_RATIO * sin(hourAngle).toFloat(),
                hourPaint,
            )

            // Minute hand SECOND (directly on top), sleeker darker rounded capsule, NO pivot dot
            val minuteAngle = (minutes * 6.0 - 90.0) * PI / 180.0
            val minutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.overlapMinuteHand
                strokeWidth = circleR * MotoOverlapGeometry.MINUTE_HAND_STROKE_RATIO
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(
                cx,
                cy,
                cx + circleR * MotoOverlapGeometry.MINUTE_HAND_LEN_RATIO * cos(minuteAngle).toFloat(),
                cy + circleR * MotoOverlapGeometry.MINUTE_HAND_LEN_RATIO * sin(minuteAngle).toFloat(),
                minutePaint,
            )

            // Optional thin second hand (only when user enables it)
            if (settings.clockShowSeconds) {
                val secAngle = (seconds * 6.0 - 90.0) * PI / 180.0
                val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colors.secondaryAccent
                    strokeWidth = (circleR * MotoOverlapGeometry.SECOND_HAND_STROKE_RATIO).coerceAtLeast(2f)
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine(
                    cx - circleR * MotoOverlapGeometry.SECOND_HAND_TAIL_RATIO * cos(secAngle).toFloat(),
                    cy - circleR * MotoOverlapGeometry.SECOND_HAND_TAIL_RATIO * sin(secAngle).toFloat(),
                    cx + circleR * MotoOverlapGeometry.SECOND_HAND_LEN_RATIO * cos(secAngle).toFloat(),
                    cy + circleR * MotoOverlapGeometry.SECOND_HAND_LEN_RATIO * sin(secAngle).toFloat(),
                    secPaint,
                )
            }

            // Optional clean date placed inside the empty bottom-right area of the back rectangle
            if (settings.clockShowDate) {
                val dateLabel = "${dateParts.weekday} ${dateParts.dayNumber}"
                val dateSize = (backRect.height() * 0.145f).coerceIn(12f, 28f)
                val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colors.overlapMinuteHand
                    textSize = dateSize
                    typeface = displayTypeface
                    textAlign = Paint.Align.RIGHT
                    letterSpacing = 0.04f
                }
                val rightX = backRect.right - backRect.width() * 0.09f
                val baselineY = backRect.bottom - backRect.height() * 0.13f
                canvas.drawText(dateLabel, rightX, baselineY, datePaint)
            }
        } else {
            // Digital variant keeping the exact overlapping circle + rounded rectangle silhouette
            var hourSize = circleR * 1.02f
            val hourPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.overlapMinuteHand
                textSize = hourSize
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
                letterSpacing = -0.045f
            }
            val maxHourW = circleR * 1.48f
            val hw = hourPaint.measureText(hourText)
            if (hw > maxHourW && hw > 0f) {
                hourSize *= maxHourW / hw
                hourPaint.textSize = hourSize
            }
            val hourBaseline = cy - (hourPaint.ascent() + hourPaint.descent()) / 2f
            canvas.drawText(hourText, cx, hourBaseline, hourPaint)

            // Minutes anchored in the open bottom-right quadrant of the back rectangle
            val minSize = (backRect.height() * 0.38f).coerceIn(22f, circleR * 0.88f)
            val minPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.overlapMinuteHand
                textSize = minSize
                typeface = displayTypeface
                textAlign = Paint.Align.RIGHT
                letterSpacing = -0.04f
            }
            val minRight = backRect.right - backRect.width() * 0.09f
            val minBottom = if (settings.clockShowDate) {
                backRect.bottom - backRect.height() * 0.28f
            } else {
                backRect.bottom - backRect.height() * 0.13f
            }
            canvas.drawText(minuteText, minRight, minBottom, minPaint)

            if (settings.clockShowDate) {
                val dateLabel = "${dateParts.weekday} ${dateParts.dayNumber}"
                val dateSize = (backRect.height() * 0.13f).coerceIn(11f, 24f)
                val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(colors.overlapMinuteHand, 210)
                    textSize = dateSize
                    typeface = displayTypeface
                    textAlign = Paint.Align.RIGHT
                    letterSpacing = 0.04f
                }
                canvas.drawText(dateLabel, minRight, backRect.bottom - backRect.height() * 0.10f, datePaint)
            }
        }
    }
}
