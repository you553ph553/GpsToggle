package com.example.ui

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.AppearanceSettings
import com.example.ClockDigitalLayout
import com.example.ClockShape
import com.example.ClockStyle
import com.example.ExpressiveButtonShape
import com.example.MorphingExpressiveShape
import com.example.R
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClockOptionsCard(
    appearance: AppearanceSettings,
    onClockStyleChange: (ClockStyle) -> Unit,
    onClockLayoutChange: (ClockDigitalLayout) -> Unit,
    onClockShapeChange: (ClockShape) -> Unit,
    onClockShowDateChange: (Boolean) -> Unit,
    onClockShowSecondsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.section_clock),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, bottom = 2.dp),
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("clock_options_card"),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ClockLivePreview(appearance = appearance)

                // Style: Numérique / Analogique
                OptionChipSection(title = stringResource(R.string.clock_style_title)) {
                    FilterChip(
                        selected = appearance.clockStyle == ClockStyle.DIGITAL,
                        onClick = { onClockStyleChange(ClockStyle.DIGITAL) },
                        label = { Text(stringResource(R.string.clock_style_digital)) },
                        modifier = Modifier.testTag("clock_style_digital_chip"),
                    )
                    FilterChip(
                        selected = appearance.clockStyle == ClockStyle.ANALOG,
                        onClick = { onClockStyleChange(ClockStyle.ANALOG) },
                        label = { Text(stringResource(R.string.clock_style_analog)) },
                        modifier = Modifier.testTag("clock_style_analog_chip"),
                    )
                }

                // Digital layout: Auto / Empilée / Horizontale
                if (appearance.clockStyle == ClockStyle.DIGITAL) {
                    OptionChipSection(title = stringResource(R.string.clock_layout_title)) {
                        FilterChip(
                            selected = appearance.clockDigitalLayout == ClockDigitalLayout.AUTO,
                            onClick = { onClockLayoutChange(ClockDigitalLayout.AUTO) },
                            label = { Text(stringResource(R.string.clock_layout_auto)) },
                            modifier = Modifier.testTag("clock_layout_auto_chip"),
                        )
                        FilterChip(
                            selected = appearance.clockDigitalLayout == ClockDigitalLayout.STACKED,
                            onClick = { onClockLayoutChange(ClockDigitalLayout.STACKED) },
                            label = { Text(stringResource(R.string.clock_layout_stacked)) },
                            modifier = Modifier.testTag("clock_layout_stacked_chip"),
                        )
                        FilterChip(
                            selected = appearance.clockDigitalLayout == ClockDigitalLayout.HORIZONTAL,
                            onClick = { onClockLayoutChange(ClockDigitalLayout.HORIZONTAL) },
                            label = { Text(stringResource(R.string.clock_layout_horizontal)) },
                            modifier = Modifier.testTag("clock_layout_horizontal_chip"),
                        )
                    }
                }

                // Shape selector
                OptionChipSection(title = stringResource(R.string.clock_shape_title)) {
                    ClockShape.entries.forEach { shape ->
                        val labelRes = when (shape) {
                            ClockShape.SQUIRCLE -> R.string.clock_shape_squircle
                            ClockShape.CIRCLE -> R.string.clock_shape_circle
                            ClockShape.PILL -> R.string.clock_shape_pill
                            ClockShape.COOKIE -> R.string.clock_shape_cookie
                            ClockShape.CLOVER -> R.string.clock_shape_clover
                        }
                        FilterChip(
                            selected = appearance.clockShape == shape,
                            onClick = { onClockShapeChange(shape) },
                            label = { Text(stringResource(labelRes)) },
                            modifier = Modifier.testTag("clock_shape_${shape.name.lowercase()}_chip"),
                        )
                    }
                }

                // Date toggle
                ClockSwitchRow(
                    label = stringResource(R.string.clock_option_date),
                    checked = appearance.clockShowDate,
                    onCheckedChange = onClockShowDateChange,
                    testTag = "clock_show_date_switch",
                )

                // Seconds toggle
                ClockSwitchRow(
                    label = stringResource(R.string.clock_option_seconds),
                    checked = appearance.clockShowSeconds,
                    onCheckedChange = onClockShowSecondsChange,
                    testTag = "clock_show_seconds_switch",
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionChipSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun ClockSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun ClockLivePreview(appearance: AppearanceSettings) {
    val context = LocalContext.current
    val isDark = LocalPixelColors.current.isDark
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(appearance.clockShowSeconds) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            val waitMs = if (appearance.clockShowSeconds) {
                (1_000L - (nowMillis % 1_000L)) + 20L
            } else {
                (60_000L - (nowMillis % 60_000L)) + 50L
            }
            delay(waitMs)
        }
    }

    val colorScheme = MaterialTheme.colorScheme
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

    val outerTopColor = if (isDark) {
        androidx.compose.ui.graphics.lerp(colorScheme.surfaceContainerHigh, colorScheme.secondaryContainer, 0.45f)
    } else {
        androidx.compose.ui.graphics.lerp(colorScheme.secondaryContainer, Color.White, 0.28f)
    }
    val outerBottomColor = if (isDark) {
        androidx.compose.ui.graphics.lerp(colorScheme.surfaceContainerHigh, colorScheme.primaryContainer, 0.25f)
    } else {
        androidx.compose.ui.graphics.lerp(colorScheme.secondaryContainer, colorScheme.primaryContainer, 0.36f)
    }
    val innerBezelColor = if (isDark) {
        androidx.compose.ui.graphics.lerp(colorScheme.background, colorScheme.surfaceContainerHigh, 0.58f).copy(alpha = 0.62f)
    } else {
        androidx.compose.ui.graphics.lerp(Color.White, colorScheme.secondaryContainer, 0.26f).copy(alpha = 0.58f)
    }
    val dialSolidColor = if (isDark) {
        androidx.compose.ui.graphics.lerp(colorScheme.background, colorScheme.surfaceContainerHigh, 0.58f)
    } else {
        androidx.compose.ui.graphics.lerp(Color.White, colorScheme.secondaryContainer, 0.26f)
    }
    val datePillBg = if (isDark) {
        colorScheme.background.copy(alpha = 0.68f)
    } else {
        Color.White.copy(alpha = 0.78f)
    }
    val outerRimColor = if (isDark) {
        colorScheme.primary.copy(alpha = 0.28f)
    } else {
        colorScheme.outlineVariant.copy(alpha = 0.45f)
    }
    val innerRimColor = colorScheme.primary.copy(alpha = if (isDark) 0.16f else 0.12f)

    val previewH = 148.dp
    val previewW = if (appearance.clockShape == ClockShape.PILL ||
        (appearance.clockStyle == ClockStyle.DIGITAL && appearance.clockDigitalLayout == ClockDigitalLayout.HORIZONTAL)
    ) {
        236.dp
    } else {
        148.dp
    }

    val isScalloped = appearance.clockShape == ClockShape.COOKIE || appearance.clockShape == ClockShape.CLOVER
    val innerPad = when {
        appearance.clockStyle == ClockStyle.ANALOG && isScalloped -> 16.dp
        appearance.clockStyle == ClockStyle.ANALOG -> 10.dp
        appearance.clockShape == ClockShape.COOKIE -> 13.dp
        appearance.clockShape == ClockShape.CLOVER -> 16.dp
        else -> 8.dp
    }

    val date = remember(nowMillis) { Date(nowMillis) }
    val is24h = remember(context) { DateFormat.is24HourFormat(context) }
    val hourText = remember(nowMillis, is24h) {
        SimpleDateFormat(if (is24h) "HH" else "hh", Locale.getDefault()).format(date)
    }
    val minuteText = remember(nowMillis) {
        SimpleDateFormat("mm", Locale.getDefault()).format(date)
    }
    val secondText = remember(nowMillis) {
        SimpleDateFormat("ss", Locale.getDefault()).format(date)
    }
    val dateParts = remember(nowMillis) { com.example.formatMotoDateParts(date) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(184.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(colorScheme.background)
            .border(
                width = 1.dp,
                color = colorScheme.outlineVariant.copy(alpha = 0.42f),
                shape = RoundedCornerShape(22.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = previewW, height = previewH)
                .clip(outerShape)
                .background(
                    androidx.compose.ui.graphics.Brush.linearGradient(
                        colors = listOf(outerTopColor, outerBottomColor),
                    ),
                )
                .border(width = 1.dp, color = outerRimColor, shape = outerShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPad)
                    .clip(innerShape)
                    .background(innerBezelColor)
                    .border(width = 0.8.dp, color = innerRimColor, shape = innerShape),
                contentAlignment = Alignment.Center,
            ) {
                if (appearance.clockStyle == ClockStyle.ANALOG) {
                    AnalogClockPreview(
                        nowMillis = nowMillis,
                        showDate = appearance.clockShowDate,
                        showSeconds = appearance.clockShowSeconds,
                        dateLabel = "${dateParts.weekday} ${dateParts.dayNumber}",
                        handColor = colorScheme.onSurface,
                        minuteColor = colorScheme.primary,
                        secondColor = colorScheme.tertiary,
                        numeralColor = colorScheme.onSurfaceVariant,
                        trackColor = colorScheme.outlineVariant.copy(alpha = if (isDark) 0.25f else 0.32f),
                        dialBgColor = dialSolidColor,
                        datePillBg = datePillBg,
                        dateTextColor = colorScheme.onSecondaryContainer,
                    )
                } else {
                    val useHorizontal = appearance.clockDigitalLayout == ClockDigitalLayout.HORIZONTAL ||
                        (appearance.clockDigitalLayout == ClockDigitalLayout.AUTO && previewW > 180.dp)
                    if (useHorizontal) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = hourText,
                                    style = MaterialTheme.typography.displayMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (appearance.clockShowSeconds) 38.sp else 44.sp,
                                        letterSpacing = (-1.6).sp,
                                        lineHeight = 40.sp,
                                    ),
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                )
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(horizontal = 2.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.5.dp)
                                            .clip(CircleShape)
                                            .background(colorScheme.primary),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(5.5.dp)
                                            .clip(CircleShape)
                                            .background(colorScheme.primary),
                                    )
                                }
                                Text(
                                    text = minuteText,
                                    style = MaterialTheme.typography.displayMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (appearance.clockShowSeconds) 38.sp else 44.sp,
                                        letterSpacing = (-1.6).sp,
                                        lineHeight = 40.sp,
                                    ),
                                    color = colorScheme.primary,
                                    maxLines = 1,
                                )
                                if (appearance.clockShowSeconds) {
                                    Box(
                                        modifier = Modifier
                                            .padding(start = 2.dp)
                                            .clip(CircleShape)
                                            .background(colorScheme.tertiaryContainer)
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = secondText,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                            ),
                                            color = colorScheme.onTertiaryContainer,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            if (appearance.clockShowDate) {
                                MotoDatePill(
                                    weekday = dateParts.weekday,
                                    dayMonth = dateParts.dayMonth,
                                    pillBg = datePillBg,
                                    dayColor = colorScheme.onSurfaceVariant,
                                    dateColor = colorScheme.onSurface,
                                    dotColor = colorScheme.primary,
                                )
                            }
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy((-8).dp),
                        ) {
                            Text(
                                text = hourText,
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (appearance.clockShowDate || appearance.clockShowSeconds) 38.sp else 44.sp,
                                    letterSpacing = (-1.5).sp,
                                    lineHeight = 38.sp,
                                ),
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = minuteText,
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (appearance.clockShowDate || appearance.clockShowSeconds) 38.sp else 44.sp,
                                    letterSpacing = (-1.5).sp,
                                    lineHeight = 38.sp,
                                ),
                                color = colorScheme.primary,
                            )
                            if (appearance.clockShowDate || appearance.clockShowSeconds) {
                                Row(
                                    modifier = Modifier.padding(top = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (appearance.clockShowDate) {
                                        MotoDatePill(
                                            weekday = dateParts.weekday,
                                            dayMonth = dateParts.dayMonth,
                                            pillBg = datePillBg,
                                            dayColor = colorScheme.onSurfaceVariant,
                                            dateColor = colorScheme.onSurface,
                                            dotColor = colorScheme.primary,
                                            compact = true,
                                        )
                                    }
                                    if (appearance.clockShowSeconds) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(colorScheme.tertiaryContainer)
                                                .padding(horizontal = 6.dp, vertical = 2.5.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = secondText,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 8.5.sp,
                                                ),
                                                color = colorScheme.onTertiaryContainer,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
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
    val fontSize = if (compact) 8.sp else 10.sp
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(pillBg)
            .padding(horizontal = if (compact) 6.dp else 10.dp, vertical = if (compact) 2.5.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.5.dp),
    ) {
        Text(
            text = weekday,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                letterSpacing = 0.5.sp,
            ),
            color = dayColor,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .size(if (compact) 3.dp else 3.5.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = dayMonth,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                letterSpacing = 0.4.sp,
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
    dateLabel: String,
    handColor: Color,
    minuteColor: Color,
    secondColor: Color,
    numeralColor: Color,
    trackColor: Color,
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

            drawCircle(
                color = trackColor,
                radius = radius * 0.88f,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )

            for (i in 0 until 12) {
                val angle = (i * 30.0 - 90.0) * PI / 180.0
                val cosA = cos(angle).toFloat()
                val sinA = sin(angle).toFloat()
                if (i % 3 == 0) {
                    val isTwelve = i == 0
                    val inner = radius * if (isTwelve) 0.78f else 0.82f
                    val outer = radius * 0.92f
                    drawLine(
                        color = if (isTwelve) minuteColor else handColor,
                        start = Offset(center.x + inner * cosA, center.y + inner * sinA),
                        end = Offset(center.x + outer * cosA, center.y + outer * sinA),
                        strokeWidth = if (isTwelve) 3.4.dp.toPx() else 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                } else {
                    val rPos = radius * 0.88f
                    drawCircle(
                        color = numeralColor.copy(alpha = 0.48f),
                        radius = 1.4.dp.toPx(),
                        center = Offset(center.x + rPos * cosA, center.y + rPos * sinA),
                    )
                }
            }

            // Sculpted capsule hour hand
            val hourAngle = (hours * 30.0 - 90.0) * PI / 180.0
            val hourCos = cos(hourAngle).toFloat()
            val hourSin = sin(hourAngle).toFloat()
            drawLine(
                color = handColor,
                start = Offset(center.x - radius * 0.07f * hourCos, center.y - radius * 0.07f * hourSin),
                end = Offset(center.x + radius * 0.44f * hourCos, center.y + radius * 0.44f * hourSin),
                strokeWidth = 5.6.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Sculpted capsule minute hand with hollow inner flute
            val minuteAngle = (minutes * 6.0 - 90.0) * PI / 180.0
            val minCos = cos(minuteAngle).toFloat()
            val minSin = sin(minuteAngle).toFloat()
            drawLine(
                color = minuteColor,
                start = Offset(center.x - radius * 0.08f * minCos, center.y - radius * 0.08f * minSin),
                end = Offset(center.x + radius * 0.69f * minCos, center.y + radius * 0.69f * minSin),
                strokeWidth = 4.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = dialBgColor.copy(alpha = 0.62f),
                start = Offset(center.x + radius * 0.16f * minCos, center.y + radius * 0.16f * minSin),
                end = Offset(center.x + radius * 0.56f * minCos, center.y + radius * 0.56f * minSin),
                strokeWidth = 1.3.dp.toPx(),
                cap = StrokeCap.Round,
            )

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

            // Bullseye center pivot
            drawCircle(
                color = if (showSeconds) secondColor else minuteColor,
                radius = 4.dp.toPx(),
                center = center,
            )
            drawCircle(
                color = dialBgColor,
                radius = 1.7.dp.toPx(),
                center = center,
            )
        }

        // Cardinal numerals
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

        if (showDate) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 35.dp)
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
