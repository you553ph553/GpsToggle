package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.AppearanceSettings
import com.example.ClockAnalogHands
import com.example.ClockDigitalLayout
import com.example.ClockFace
import com.example.ClockShape
import com.example.ClockStyle
import com.example.ClockThemePalette
import com.example.ExpressiveButtonShape
import com.example.ExpressivePalette
import com.example.MorphingExpressiveShape
import com.example.MotoOverlapGeometry
import com.example.WallpaperStorage
import com.example.formatMotoDateParts
import com.example.resolveUse24Hour
import com.example.toComposeColor
import com.example.ui.theme.LocalPixelColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
internal fun ClockLivePreview(appearance: AppearanceSettings) {
    val context = LocalContext.current
    val isDark = LocalPixelColors.current.isDark
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(appearance.clockShowSeconds, appearance.clockFace) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            val needsSecondsTick = appearance.clockShowSeconds || appearance.clockFace == ClockFace.MOTO_RING
            val waitMs = if (needsSecondsTick) {
                (1_000L - (nowMillis % 1_000L)) + 20L
            } else {
                (60_000L - (nowMillis % 60_000L)) + 50L
            }
            delay(waitMs)
        }
    }

    val basePalette = remember(context, isDark) { ExpressivePalette.resolve(context, isDark) }
    val clockColors = remember(appearance.clockColorTheme, appearance.clockFace, appearance.clockOpacity, basePalette, isDark) {
        ClockThemePalette.resolve(
            theme = appearance.clockColorTheme,
            face = appearance.clockFace,
            basePalette = basePalette,
            isDarkMode = isDark,
            opacity = appearance.clockOpacity,
        )
    }

    val wallpaperBitmap = remember(context, appearance.wallpaperVersion) {
        if (appearance.wallpaperVersion > 0L) {
            WallpaperStorage.loadCachedBitmap(context, appearance.wallpaperVersion)
        } else {
            null
        }
    }

    val outerShape = remember(appearance.clockShape) {
        when (appearance.clockShape) {
            ClockShape.SQUIRCLE -> RoundedCornerShape(36.dp)
            ClockShape.CIRCLE -> CircleShape
            ClockShape.PILL -> RoundedCornerShape(50)
            ClockShape.COOKIE -> MorphingExpressiveShape(ExpressiveButtonShape.GPS_COOKIE_12, 1f)
            ClockShape.CLOVER -> MorphingExpressiveShape(ExpressiveButtonShape.WIFI_CLOVER_4, 1f)
        }
    }
    val innerShape = remember(appearance.clockShape) {
        when (appearance.clockShape) {
            ClockShape.SQUIRCLE -> RoundedCornerShape(28.dp)
            ClockShape.PILL -> RoundedCornerShape(50)
            ClockShape.CIRCLE, ClockShape.COOKIE, ClockShape.CLOVER -> CircleShape
        }
    }

    val isMinimal = appearance.clockFace == ClockFace.MINIMAL
    val isRing = appearance.clockFace == ClockFace.MOTO_RING
    val isPoster = appearance.clockFace == ClockFace.MOTO_POSTER
    val isScalloped = appearance.clockShape == ClockShape.COOKIE || appearance.clockShape == ClockShape.CLOVER

    val previewH = 152.dp
    val previewW = if (appearance.clockShape == ClockShape.PILL ||
        (appearance.clockStyle == ClockStyle.DIGITAL && appearance.clockDigitalLayout == ClockDigitalLayout.HORIZONTAL)
    ) {
        242.dp
    } else {
        152.dp
    }

    val innerPad = when {
        appearance.clockStyle == ClockStyle.ANALOG && isScalloped -> 16.dp
        appearance.clockStyle == ClockStyle.ANALOG -> 10.dp
        appearance.clockShape == ClockShape.COOKIE -> 13.dp
        appearance.clockShape == ClockShape.CLOVER -> 16.dp
        else -> 8.dp
    }

    val date = remember(nowMillis) { Date(nowMillis) }
    val cal = remember(nowMillis) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val is24h = remember(context, appearance.clockTimeFormat) {
        resolveUse24Hour(context, appearance.clockTimeFormat)
    }
    val hourText = remember(nowMillis, is24h) {
        SimpleDateFormat(if (is24h) "HH" else "hh", Locale.getDefault()).format(date)
    }
    val minuteText = remember(nowMillis) {
        SimpleDateFormat("mm", Locale.getDefault()).format(date)
    }
    val secondText = remember(nowMillis) {
        SimpleDateFormat("ss", Locale.getDefault()).format(date)
    }
    val amPmText = if (is24h) null else if (cal.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
    val dateParts = remember(nowMillis) { formatMotoDateParts(date) }

    val colorScheme = MaterialTheme.colorScheme
    val outerTopColor = clockColors.outerTop.toComposeColor()
    val outerBottomColor = clockColors.outerBottom.toComposeColor()
    val innerBezelColor = clockColors.innerSurface.toComposeColor()
    val outerRimColor = clockColors.outerRim.toComposeColor()
    val innerRimColor = clockColors.innerRim.toComposeColor()
    val hourColor = clockColors.hourColor.toComposeColor()
    val minuteColor = clockColors.minuteColor.toComposeColor()
    val accentColor = clockColors.accent.toComposeColor()
    val secondaryAccent = clockColors.secondaryAccent.toComposeColor()
    val onSecondaryAccent = clockColors.onSecondaryAccent.toComposeColor()
    val datePillBg = clockColors.datePillBg.toComposeColor()
    val dateDayColor = clockColors.dateDayText.toComposeColor()
    val dateTextColor = clockColors.dateText.toComposeColor()
    val numeralColor = clockColors.numeralColor.toComposeColor()
    val trackColor = clockColors.trackColor.toComposeColor()
    val hasInnerLayer = android.graphics.Color.alpha(clockColors.innerSurface) > 0 && !isMinimal && !isRing && !isPoster

    val textShadow = if (isMinimal) {
        Shadow(color = Color.Black.copy(alpha = 0.55f), offset = Offset(0f, 2f), blurRadius = 10f)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(192.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(colorScheme.background)
            .border(
                width = 1.dp,
                color = colorScheme.outlineVariant.copy(alpha = 0.42f),
                shape = RoundedCornerShape(22.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (wallpaperBitmap != null) {
            Image(
                bitmap = wallpaperBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = appearance.wallpaperDim)),
            )
        }

        if (appearance.clockFace == ClockFace.MOTO_OVERLAP) {
            MotoOverlapClockPreview(
                cal = cal,
                hourText = hourText,
                minuteText = minuteText,
                dateLabel = "${dateParts.weekday} ${dateParts.dayNumber}",
                isAnalog = appearance.clockStyle == ClockStyle.ANALOG,
                showDate = appearance.clockShowDate,
                showSeconds = appearance.clockShowSeconds,
                circleBg = clockColors.overlapCircleBg.toComposeColor(),
                backRectBg = clockColors.overlapBackRectBg.toComposeColor(),
                hourHandColor = clockColors.overlapHourHand.toComposeColor(),
                minuteHandColor = clockColors.overlapMinuteHand.toComposeColor(),
                secondHandColor = clockColors.secondaryAccent.toComposeColor(),
            )
            return@Box
        }

        Box(
            modifier = Modifier
                .size(width = previewW, height = previewH)
                .then(
                    if (!isMinimal) {
                        Modifier
                            .clip(outerShape)
                            .background(Brush.linearGradient(listOf(outerTopColor, outerBottomColor)))
                            .border(
                                width = if (isRing) 1.6.dp else 1.dp,
                                color = outerRimColor,
                                shape = outerShape,
                            )
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (isRing) {
                val minuteFrac = (cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f) / 60f
                val sweep = (minuteFrac * 360f).coerceIn(6f, 360f)
                Canvas(modifier = Modifier.fillMaxSize().padding(if (isScalloped) 16.dp else 9.dp)) {
                    val d = min(size.width, size.height)
                    val topLeft = Offset((size.width - d) / 2f, (size.height - d) / 2f)
                    val stroke = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(trackColor, 0f, 360f, false, topLeft, Size(d, d), style = stroke)
                    drawArc(accentColor, -90f, sweep, false, topLeft, Size(d, d), style = stroke)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (hasInnerLayer || appearance.clockStyle == ClockStyle.ANALOG) innerPad else 4.dp)
                    .then(
                        if (hasInnerLayer) {
                            Modifier
                                .clip(innerShape)
                                .background(innerBezelColor)
                                .border(0.8.dp, innerRimColor, innerShape)
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (appearance.clockStyle == ClockStyle.ANALOG) {
                    AnalogClockPreview(
                        nowMillis = nowMillis,
                        showDate = appearance.clockShowDate,
                        showSeconds = appearance.clockShowSeconds,
                        showNumerals = appearance.clockShowNumerals,
                        handsStyle = appearance.clockAnalogHands,
                        dateLabel = "${dateParts.weekday} ${dateParts.dayNumber}",
                        handColor = hourColor,
                        minuteColor = minuteColor,
                        secondColor = if (isPoster) hourColor else secondaryAccent,
                        accentColor = accentColor,
                        numeralColor = numeralColor,
                        trackColor = trackColor,
                        isMinimal = isMinimal,
                        isPoster = isPoster,
                        dialBgColor = when {
                            android.graphics.Color.alpha(clockColors.innerSurface) > 60 -> innerBezelColor
                            android.graphics.Color.alpha(clockColors.outerTop) > 60 -> outerTopColor
                            else -> Color.Black
                        },
                        datePillBg = datePillBg,
                        dateTextColor = dateTextColor,
                    )
                } else {
                    val useHorizontal = appearance.clockDigitalLayout == ClockDigitalLayout.HORIZONTAL ||
                        (appearance.clockDigitalLayout == ClockDigitalLayout.AUTO && previewW > 180.dp)
                    if (useHorizontal) {
                        HorizontalDigitalPreview(
                            hourText = hourText,
                            minuteText = minuteText,
                            secondText = secondText,
                            amPmText = amPmText,
                            showDate = appearance.clockShowDate,
                            showSeconds = appearance.clockShowSeconds,
                            dateWeekday = dateParts.weekday,
                            dateDayMonth = dateParts.dayMonth,
                            hourColor = hourColor,
                            minuteColor = minuteColor,
                            colonColor = if (isPoster) hourColor else accentColor,
                            secBg = if (isPoster) datePillBg else secondaryAccent,
                            secText = if (isPoster) dateTextColor else onSecondaryAccent,
                            datePillBg = datePillBg,
                            dateDayColor = dateDayColor,
                            dateTextColor = dateTextColor,
                            dotColor = accentColor,
                            shadow = textShadow,
                        )
                    } else {
                        StackedDigitalPreview(
                            hourText = hourText,
                            minuteText = minuteText,
                            secondText = secondText,
                            amPmText = amPmText,
                            showDate = appearance.clockShowDate,
                            showSeconds = appearance.clockShowSeconds,
                            dateWeekday = dateParts.weekday,
                            dateDayMonth = dateParts.dayMonth,
                            hourColor = hourColor,
                            minuteColor = minuteColor,
                            secBg = secondaryAccent,
                            secText = onSecondaryAccent,
                            datePillBg = datePillBg,
                            dateDayColor = dateDayColor,
                            dateTextColor = dateTextColor,
                            dotColor = accentColor,
                            isPoster = isPoster,
                            shadow = textShadow,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StackedDigitalPreview(
    hourText: String,
    minuteText: String,
    secondText: String,
    amPmText: String?,
    showDate: Boolean,
    showSeconds: Boolean,
    dateWeekday: String,
    dateDayMonth: String,
    hourColor: Color,
    minuteColor: Color,
    secBg: Color,
    secText: Color,
    datePillBg: Color,
    dateDayColor: Color,
    dateTextColor: Color,
    dotColor: Color,
    isPoster: Boolean,
    shadow: Shadow?,
) {
    val hasPills = showDate || showSeconds || amPmText != null
    val digitSp = if (isPoster) 40.sp else if (hasPills) 36.sp else 44.sp
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (isPoster) (-4).dp else (-7).dp),
    ) {
        Text(
            text = hourText,
            style = MaterialTheme.typography.displayMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = digitSp,
                letterSpacing = (-1.6).sp,
                lineHeight = digitSp,
                shadow = shadow,
            ),
            color = hourColor,
        )
        Box(
            modifier = if (isPoster) {
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(hourColor.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp)
            } else {
                Modifier
            },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = minuteText,
                style = MaterialTheme.typography.displayMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = digitSp,
                    letterSpacing = (-1.6).sp,
                    lineHeight = digitSp,
                    shadow = shadow,
                ),
                color = minuteColor,
            )
        }
        if (hasPills) {
            Row(
                modifier = Modifier.padding(top = 11.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showDate) {
                    MotoDatePill(
                        weekday = dateWeekday,
                        dayMonth = dateDayMonth,
                        pillBg = datePillBg,
                        dayColor = dateDayColor,
                        dateColor = dateTextColor,
                        dotColor = dotColor,
                        compact = true,
                    )
                }
                if (amPmText != null) {
                    SmallBadgePill(text = amPmText, bg = datePillBg, fg = dateTextColor)
                }
                if (showSeconds) {
                    SmallBadgePill(text = secondText, bg = secBg, fg = secText)
                }
            }
        }
    }
}

@Composable
private fun HorizontalDigitalPreview(
    hourText: String,
    minuteText: String,
    secondText: String,
    amPmText: String?,
    showDate: Boolean,
    showSeconds: Boolean,
    dateWeekday: String,
    dateDayMonth: String,
    hourColor: Color,
    minuteColor: Color,
    colonColor: Color,
    secBg: Color,
    secText: Color,
    datePillBg: Color,
    dateDayColor: Color,
    dateTextColor: Color,
    dotColor: Color,
    shadow: Shadow?,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val digitSp = if (showSeconds) 38.sp else 44.sp
            Text(
                text = hourText,
                style = MaterialTheme.typography.displayMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = digitSp,
                    letterSpacing = (-1.6).sp,
                    lineHeight = 40.sp,
                    shadow = shadow,
                ),
                color = hourColor,
                maxLines = 1,
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 2.dp),
            ) {
                Box(modifier = Modifier.size(5.5.dp).clip(CircleShape).background(colonColor))
                Box(modifier = Modifier.size(5.5.dp).clip(CircleShape).background(colonColor))
            }
            Text(
                text = minuteText,
                style = MaterialTheme.typography.displayMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = digitSp,
                    letterSpacing = (-1.6).sp,
                    lineHeight = 40.sp,
                    shadow = shadow,
                ),
                color = minuteColor,
                maxLines = 1,
            )
            if (showSeconds) {
                SmallBadgePill(text = secondText, bg = secBg, fg = secText, large = true)
            } else if (amPmText != null) {
                SmallBadgePill(text = amPmText, bg = datePillBg, fg = dateTextColor)
            }
        }
        if (showDate || (showSeconds && amPmText != null)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showDate) {
                    MotoDatePill(
                        weekday = dateWeekday,
                        dayMonth = dateDayMonth,
                        pillBg = datePillBg,
                        dayColor = dateDayColor,
                        dateColor = dateTextColor,
                        dotColor = dotColor,
                    )
                }
                if (showSeconds && amPmText != null) {
                    SmallBadgePill(text = amPmText, bg = datePillBg, fg = dateTextColor)
                }
            }
        }
    }
}

@Composable
private fun SmallBadgePill(text: String, bg: Color, fg: Color, large: Boolean = false) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = if (large) 7.dp else 5.5.dp, vertical = if (large) 3.dp else 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = if (large) 10.5.sp else 8.sp,
            ),
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun MotoDatePill(
    weekday: String,
    dayMonth: String,
    pillBg: Color,
    dayColor: Color,
    dateColor: Color,
    dotColor: Color,
    compact: Boolean = false,
) {
    val fontSize = if (compact) 7.5.sp else 10.sp
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(pillBg)
            .padding(horizontal = if (compact) 5.5.dp else 10.dp, vertical = if (compact) 2.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.5.dp),
    ) {
        Text(
            text = weekday,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                letterSpacing = 0.4.sp,
            ),
            color = dayColor,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .size(if (compact) 2.8.dp else 3.5.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = dayMonth,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                letterSpacing = 0.35.sp,
            ),
            color = dateColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun AnalogClockPreview(
    nowMillis: Long,
    showDate: Boolean,
    showSeconds: Boolean,
    showNumerals: Boolean,
    handsStyle: ClockAnalogHands,
    dateLabel: String,
    handColor: Color,
    minuteColor: Color,
    secondColor: Color,
    accentColor: Color,
    numeralColor: Color,
    trackColor: Color,
    isMinimal: Boolean,
    isPoster: Boolean,
    dialBgColor: Color,
    datePillBg: Color,
    dateTextColor: Color,
) {
    val cal = remember(nowMillis) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val seconds = cal.get(Calendar.SECOND)
    val minutes = cal.get(Calendar.MINUTE) + seconds / 60f
    val hours = (cal.get(Calendar.HOUR) % 12) + minutes / 60f

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(5.dp)) {
            val radius = min(size.width, size.height) / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            if (!isMinimal) {
                drawCircle(
                    color = trackColor,
                    radius = radius * 0.88f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }

            val tickCap = if (handsStyle == ClockAnalogHands.MODERN) StrokeCap.Square else StrokeCap.Round
            for (i in 0 until 12) {
                val angle = (i * 30.0 - 90.0) * PI / 180.0
                val cosA = cos(angle).toFloat()
                val sinA = sin(angle).toFloat()
                if (i % 3 == 0) {
                    val isTwelve = i == 0
                    val inner = radius * if (isTwelve) 0.78f else 0.82f
                    val outer = radius * 0.92f
                    val w = when (handsStyle) {
                        ClockAnalogHands.NEEDLE -> if (isTwelve) 2.dp else 1.5.dp
                        ClockAnalogHands.MODERN -> if (isTwelve) 4.dp else 3.dp
                        ClockAnalogHands.CAPSULE -> if (isTwelve) 3.4.dp else 2.6.dp
                    }
                    drawLine(
                        color = if (isTwelve && !isPoster) accentColor else handColor,
                        start = Offset(center.x + inner * cosA, center.y + inner * sinA),
                        end = Offset(center.x + outer * cosA, center.y + outer * sinA),
                        strokeWidth = w.toPx(),
                        cap = tickCap,
                    )
                } else {
                    val rPos = radius * 0.88f
                    drawCircle(
                        color = numeralColor.copy(alpha = 0.52f),
                        radius = 1.4.dp.toPx(),
                        center = Offset(center.x + rPos * cosA, center.y + rPos * sinA),
                    )
                }
            }

            val handCap = if (handsStyle == ClockAnalogHands.MODERN) StrokeCap.Butt else StrokeCap.Round
            val hourW = when (handsStyle) {
                ClockAnalogHands.CAPSULE -> 5.6.dp
                ClockAnalogHands.NEEDLE -> 2.4.dp
                ClockAnalogHands.MODERN -> 6.8.dp
            }
            val minW = when (handsStyle) {
                ClockAnalogHands.CAPSULE -> 4.2.dp
                ClockAnalogHands.NEEDLE -> 1.8.dp
                ClockAnalogHands.MODERN -> 4.8.dp
            }

            val hourAngle = (hours * 30.0 - 90.0) * PI / 180.0
            val hourCos = cos(hourAngle).toFloat()
            val hourSin = sin(hourAngle).toFloat()
            drawLine(
                color = handColor,
                start = Offset(center.x - radius * 0.07f * hourCos, center.y - radius * 0.07f * hourSin),
                end = Offset(center.x + radius * 0.44f * hourCos, center.y + radius * 0.44f * hourSin),
                strokeWidth = hourW.toPx(),
                cap = handCap,
            )

            val minuteAngle = (minutes * 6.0 - 90.0) * PI / 180.0
            val minCos = cos(minuteAngle).toFloat()
            val minSin = sin(minuteAngle).toFloat()
            drawLine(
                color = minuteColor,
                start = Offset(center.x - radius * 0.08f * minCos, center.y - radius * 0.08f * minSin),
                end = Offset(center.x + radius * (if (handsStyle == ClockAnalogHands.NEEDLE) 0.74f else 0.69f) * minCos, center.y + radius * (if (handsStyle == ClockAnalogHands.NEEDLE) 0.74f else 0.69f) * minSin),
                strokeWidth = minW.toPx(),
                cap = handCap,
            )

            if (handsStyle == ClockAnalogHands.CAPSULE) {
                drawLine(
                    color = dialBgColor.copy(alpha = 0.62f),
                    start = Offset(center.x + radius * 0.16f * minCos, center.y + radius * 0.16f * minSin),
                    end = Offset(center.x + radius * 0.56f * minCos, center.y + radius * 0.56f * minSin),
                    strokeWidth = 1.3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            } else if (handsStyle == ClockAnalogHands.MODERN) {
                drawCircle(
                    color = secondColor,
                    radius = 1.8.dp.toPx(),
                    center = Offset(center.x + radius * 0.61f * minCos, center.y + radius * 0.61f * minSin),
                )
            }

            if (showSeconds) {
                val secAngle = (seconds * 6.0 - 90.0) * PI / 180.0
                val secCos = cos(secAngle).toFloat()
                val secSin = sin(secAngle).toFloat()
                drawLine(
                    color = secondColor,
                    start = Offset(center.x - radius * 0.18f * secCos, center.y - radius * 0.18f * secSin),
                    end = Offset(center.x + radius * 0.78f * secCos, center.y + radius * 0.78f * secSin),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = secondColor,
                    radius = 2.2.dp.toPx(),
                    center = Offset(center.x + radius * 0.66f * secCos, center.y + radius * 0.66f * secSin),
                )
            }

            drawCircle(
                color = if (showSeconds && !isPoster) secondColor else accentColor,
                radius = 4.dp.toPx(),
                center = center,
            )
            drawCircle(
                color = dialBgColor.copy(alpha = 0.92f),
                radius = 1.7.dp.toPx(),
                center = center,
            )
        }

        if (showNumerals) {
            Text(
                text = "12",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 8.5.sp),
                color = numeralColor,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp),
            )
            Text(
                text = "6",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 8.5.sp),
                color = numeralColor,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
            )
            Text(
                text = "3",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 8.5.sp),
                color = numeralColor,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 20.dp),
            )
            Text(
                text = "9",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 8.5.sp),
                color = numeralColor,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 20.dp),
            )
        }

        if (showDate) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (showNumerals) 35.dp else 28.dp)
                    .clip(CircleShape)
                    .background(datePillBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 7.5.sp,
                        letterSpacing = 0.4.sp,
                    ),
                    color = dateTextColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MotoOverlapClockPreview(
    cal: Calendar,
    hourText: String,
    minuteText: String,
    dateLabel: String,
    isAnalog: Boolean,
    showDate: Boolean,
    showSeconds: Boolean,
    circleBg: Color,
    backRectBg: Color,
    hourHandColor: Color,
    minuteHandColor: Color,
    secondHandColor: Color,
) {
    val compW = 166.dp
    val compH = compW * MotoOverlapGeometry.ASPECT_HEIGHT_PER_WIDTH
    val backLeft = compW * MotoOverlapGeometry.BACK_LEFT_RATIO
    val backTop = compW * MotoOverlapGeometry.BACK_TOP_RATIO
    val backW = compW * (MotoOverlapGeometry.BACK_RIGHT_RATIO - MotoOverlapGeometry.BACK_LEFT_RATIO)
    val backH = compW * (MotoOverlapGeometry.BACK_BOTTOM_RATIO - MotoOverlapGeometry.BACK_TOP_RATIO)
    val circleSize = compW * (MotoOverlapGeometry.CIRCLE_R_RATIO * 2f)

    Box(modifier = Modifier.size(width = compW, height = compH)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            // Back rounded rectangle (bottom-right)
            val bLeft = w * MotoOverlapGeometry.BACK_LEFT_RATIO
            val bTop = w * MotoOverlapGeometry.BACK_TOP_RATIO
            val bRight = w * MotoOverlapGeometry.BACK_RIGHT_RATIO
            val bBottom = w * MotoOverlapGeometry.BACK_BOTTOM_RATIO
            val bCorner = w * MotoOverlapGeometry.BACK_CORNER_RATIO
            drawRoundRect(
                color = backRectBg,
                topLeft = Offset(bLeft, bTop),
                size = Size(bRight - bLeft, bBottom - bTop),
                cornerRadius = CornerRadius(bCorner, bCorner),
            )

            // Front circle (top-left)
            val cx = w * MotoOverlapGeometry.CIRCLE_CX_RATIO
            val cy = w * MotoOverlapGeometry.CIRCLE_CY_RATIO
            val circleR = w * MotoOverlapGeometry.CIRCLE_R_RATIO
            drawCircle(
                color = circleBg,
                radius = circleR,
                center = Offset(cx, cy),
            )

            if (isAnalog) {
                val seconds = cal.get(Calendar.SECOND)
                val minutes = cal.get(Calendar.MINUTE) + seconds / 60f
                val hours = (cal.get(Calendar.HOUR) % 12) + minutes / 60f

                // Hour hand underneath (thick flat rounded capsule)
                val hourAngle = (hours * 30.0 - 90.0) * PI / 180.0
                drawLine(
                    color = hourHandColor,
                    start = Offset(cx, cy),
                    end = Offset(
                        cx + circleR * MotoOverlapGeometry.HOUR_HAND_LEN_RATIO * cos(hourAngle).toFloat(),
                        cy + circleR * MotoOverlapGeometry.HOUR_HAND_LEN_RATIO * sin(hourAngle).toFloat(),
                    ),
                    strokeWidth = circleR * MotoOverlapGeometry.HOUR_HAND_STROKE_RATIO,
                    cap = StrokeCap.Round,
                )

                // Minute hand on top (sleeker darker rounded capsule, no center pin)
                val minuteAngle = (minutes * 6.0 - 90.0) * PI / 180.0
                drawLine(
                    color = minuteHandColor,
                    start = Offset(cx, cy),
                    end = Offset(
                        cx + circleR * MotoOverlapGeometry.MINUTE_HAND_LEN_RATIO * cos(minuteAngle).toFloat(),
                        cy + circleR * MotoOverlapGeometry.MINUTE_HAND_LEN_RATIO * sin(minuteAngle).toFloat(),
                    ),
                    strokeWidth = circleR * MotoOverlapGeometry.MINUTE_HAND_STROKE_RATIO,
                    cap = StrokeCap.Round,
                )

                if (showSeconds) {
                    val secAngle = (seconds * 6.0 - 90.0) * PI / 180.0
                    drawLine(
                        color = secondHandColor,
                        start = Offset(
                            cx - circleR * MotoOverlapGeometry.SECOND_HAND_TAIL_RATIO * cos(secAngle).toFloat(),
                            cy - circleR * MotoOverlapGeometry.SECOND_HAND_TAIL_RATIO * sin(secAngle).toFloat(),
                        ),
                        end = Offset(
                            cx + circleR * MotoOverlapGeometry.SECOND_HAND_LEN_RATIO * cos(secAngle).toFloat(),
                            cy + circleR * MotoOverlapGeometry.SECOND_HAND_LEN_RATIO * sin(secAngle).toFloat(),
                        ),
                        strokeWidth = (circleR * MotoOverlapGeometry.SECOND_HAND_STROKE_RATIO).coerceAtLeast(1.5.dp.toPx()),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        if (!isAnalog) {
            Box(
                modifier = Modifier.size(circleSize),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = hourText,
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 44.sp,
                        letterSpacing = (-1.6).sp,
                    ),
                    color = minuteHandColor,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .offset(x = backLeft, y = backTop)
                    .size(width = backW, height = backH)
                    .padding(end = 12.dp, bottom = if (showDate) 24.dp else 10.dp),
                contentAlignment = Alignment.BottomEnd,
            ) {
                Text(
                    text = minuteText,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 30.sp,
                        letterSpacing = (-1.2).sp,
                    ),
                    color = minuteHandColor,
                    maxLines = 1,
                )
            }
        }

        if (showDate) {
            Box(
                modifier = Modifier
                    .offset(x = backLeft, y = backTop)
                    .size(width = backW, height = backH)
                    .padding(end = 12.dp, bottom = 9.dp),
                contentAlignment = Alignment.BottomEnd,
            ) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 0.5.sp,
                    ),
                    color = if (isAnalog) minuteHandColor else minuteHandColor.copy(alpha = 0.85f),
                    maxLines = 1,
                )
            }
        }
    }
}
