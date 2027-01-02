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

    val shape = remember(appearance.clockShape) {
        when (appearance.clockShape) {
            ClockShape.SQUIRCLE -> RoundedCornerShape(32.dp)
            ClockShape.CIRCLE -> CircleShape
            ClockShape.PILL -> RoundedCornerShape(50)
            ClockShape.COOKIE -> MorphingExpressiveShape(ExpressiveButtonShape.GPS_COOKIE_12, 1f)
            ClockShape.CLOVER -> MorphingExpressiveShape(ExpressiveButtonShape.WIFI_CLOVER_4, 1f)
        }
    }

    val containerColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val timeColor = MaterialTheme.colorScheme.onSurface
    val accentColor = MaterialTheme.colorScheme.primary
    val secondColor = MaterialTheme.colorScheme.tertiary
    val dateColor = MaterialTheme.colorScheme.onSurfaceVariant

    val previewW = if (appearance.clockShape == ClockShape.PILL ||
        (appearance.clockStyle == ClockStyle.DIGITAL && appearance.clockDigitalLayout == ClockDigitalLayout.HORIZONTAL)
    ) {
        212.dp
    } else {
        132.dp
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
    val dateText = remember(nowMillis) {
        SimpleDateFormat("EEE d MMM", Locale.getDefault())
            .format(date)
            .replace(".", "")
            .uppercase(Locale.getDefault())
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(164.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(22.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = previewW, height = 132.dp)
                .clip(shape)
                .background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            if (appearance.clockStyle == ClockStyle.ANALOG) {
                AnalogClockPreview(
                    nowMillis = nowMillis,
                    showDate = appearance.clockShowDate,
                    showSeconds = appearance.clockShowSeconds,
                    dateText = dateText,
                    handColor = timeColor,
                    minuteColor = accentColor,
                    secondColor = secondColor,
                    dateColor = dateColor,
                )
            } else {
                val useHorizontal = appearance.clockDigitalLayout == ClockDigitalLayout.HORIZONTAL ||
                    (appearance.clockDigitalLayout == ClockDigitalLayout.AUTO && previewW > 160.dp)
                if (useHorizontal) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val line = if (appearance.clockShowSeconds) {
                            "$hourText:$minuteText:$secondText"
                        } else {
                            "$hourText:$minuteText"
                        }
                        Text(
                            text = line,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = if (appearance.clockShowSeconds) 34.sp else 42.sp,
                            ),
                            color = timeColor,
                            maxLines = 1,
                        )
                        if (appearance.clockShowDate) {
                            Text(
                                text = dateText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                ),
                                color = dateColor,
                                maxLines = 1,
                            )
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy((-4).dp),
                    ) {
                        Text(
                            text = hourText,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontWeight = FontWeight.Bold,
                                lineHeight = 36.sp,
                            ),
                            color = timeColor,
                        )
                        Text(
                            text = minuteText,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontWeight = FontWeight.Bold,
                                lineHeight = 36.sp,
                            ),
                            color = accentColor,
                        )
                        if (appearance.clockShowSeconds) {
                            Text(
                                text = secondText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = secondColor,
                            )
                        }
                        if (appearance.clockShowDate) {
                            Text(
                                text = dateText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    letterSpacing = 0.6.sp,
                                ),
                                color = dateColor,
                                modifier = Modifier.padding(top = 4.dp),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalogClockPreview(
    nowMillis: Long,
    showDate: Boolean,
    showSeconds: Boolean,
    dateText: String,
    handColor: Color,
    minuteColor: Color,
    secondColor: Color,
    dateColor: Color,
) {
    val cal = remember(nowMillis) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val seconds = cal.get(Calendar.SECOND)
    val minutes = cal.get(Calendar.MINUTE) + seconds / 60f
    val hours = (cal.get(Calendar.HOUR) % 12) + minutes / 60f

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            val radius = min(size.width, size.height) / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            drawCircle(
                color = handColor.copy(alpha = 0.16f),
                radius = radius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx()),
            )

            for (i in 0 until 12) {
                val angle = (i * 30.0 - 90.0) * PI / 180.0
                val isMajor = i % 3 == 0
                val inner = radius * if (isMajor) 0.78f else 0.86f
                val outer = radius * 0.94f
                drawLine(
                    color = if (isMajor) handColor.copy(alpha = 0.85f) else handColor.copy(alpha = 0.35f),
                    start = Offset(center.x + inner * cos(angle).toFloat(), center.y + inner * sin(angle).toFloat()),
                    end = Offset(center.x + outer * cos(angle).toFloat(), center.y + outer * sin(angle).toFloat()),
                    strokeWidth = if (isMajor) 2.5.dp.toPx() else 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            val hourAngle = (hours * 30.0 - 90.0) * PI / 180.0
            drawLine(
                color = handColor,
                start = center,
                end = Offset(
                    center.x + radius * 0.48f * cos(hourAngle).toFloat(),
                    center.y + radius * 0.48f * sin(hourAngle).toFloat(),
                ),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round,
            )

            val minuteAngle = (minutes * 6.0 - 90.0) * PI / 180.0
            drawLine(
                color = minuteColor,
                start = center,
                end = Offset(
                    center.x + radius * 0.70f * cos(minuteAngle).toFloat(),
                    center.y + radius * 0.70f * sin(minuteAngle).toFloat(),
                ),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )

            if (showSeconds) {
                val secAngle = (seconds * 6.0 - 90.0) * PI / 180.0
                drawLine(
                    color = secondColor,
                    start = Offset(
                        center.x - radius * 0.14f * cos(secAngle).toFloat(),
                        center.y - radius * 0.14f * sin(secAngle).toFloat(),
                    ),
                    end = Offset(
                        center.x + radius * 0.78f * cos(secAngle).toFloat(),
                        center.y + radius * 0.78f * sin(secAngle).toFloat(),
                    ),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            drawCircle(
                color = if (showSeconds) secondColor else minuteColor,
                radius = 3.8.dp.toPx(),
                center = center,
            )
        }

        if (showDate) {
            Text(
                text = dateText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.5.sp,
                ),
                color = dateColor,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 26.dp),
                maxLines = 1,
            )
        }
    }
}
