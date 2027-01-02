package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.AppearancePreferences
import com.example.AppearanceSettings
import com.example.ClockAnalogHands
import com.example.ClockColorTheme
import com.example.ClockDigitalLayout
import com.example.ClockFace
import com.example.ClockShape
import com.example.ClockStyle
import com.example.ClockThemePalette
import com.example.ClockTimeFormat
import com.example.R
import com.example.toComposeColor
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClockOptionsCard(
    appearance: AppearanceSettings,
    onClockFaceChange: (ClockFace) -> Unit,
    onClockColorThemeChange: (ClockColorTheme) -> Unit,
    onClockStyleChange: (ClockStyle) -> Unit,
    onClockAnalogHandsChange: (ClockAnalogHands) -> Unit,
    onClockTimeFormatChange: (ClockTimeFormat) -> Unit,
    onClockLayoutChange: (ClockDigitalLayout) -> Unit,
    onClockShapeChange: (ClockShape) -> Unit,
    onClockOpacityChange: (Float) -> Unit,
    onClockShowDateChange: (Boolean) -> Unit,
    onClockShowSecondsChange: (Boolean) -> Unit,
    onClockShowNumeralsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fallbackPrimary = MaterialTheme.colorScheme.primary.toArgb()
    val fallbackSecondary = MaterialTheme.colorScheme.tertiary.toArgb()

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

                // Face selector (Moto Duo, Moto Empilé, Anneau, Poster, Verre, Minimal)
                OptionChipSection(title = stringResource(R.string.clock_face_title)) {
                    ClockFace.entries.forEach { face ->
                        val labelRes = when (face) {
                            ClockFace.MOTO_OVERLAP -> R.string.clock_face_moto_overlap
                            ClockFace.MOTO_LAYERED -> R.string.clock_face_moto_layered
                            ClockFace.MOTO_RING -> R.string.clock_face_moto_ring
                            ClockFace.MOTO_POSTER -> R.string.clock_face_moto_poster
                            ClockFace.GLASS -> R.string.clock_face_glass
                            ClockFace.MINIMAL -> R.string.clock_face_minimal
                        }
                        FilterChip(
                            selected = appearance.clockFace == face,
                            onClick = { onClockFaceChange(face) },
                            label = { Text(stringResource(labelRes)) },
                            modifier = Modifier.testTag("clock_face_${face.name.lowercase()}_chip"),
                        )
                    }
                }

                // Color swatch picker
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.clock_color_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ClockColorTheme.entries.forEach { theme ->
                            val labelRes = when (theme) {
                                ClockColorTheme.SKY -> R.string.clock_color_sky
                                ClockColorTheme.DYNAMIC -> R.string.clock_color_dynamic
                                ClockColorTheme.OCEAN -> R.string.clock_color_ocean
                                ClockColorTheme.CORAL -> R.string.clock_color_coral
                                ClockColorTheme.EMERALD -> R.string.clock_color_emerald
                                ClockColorTheme.AMETHYST -> R.string.clock_color_amethyst
                                ClockColorTheme.AMBER -> R.string.clock_color_amber
                                ClockColorTheme.MONO -> R.string.clock_color_mono
                            }
                            val label = stringResource(labelRes)
                            val (c1, c2) = remember(theme, fallbackPrimary, fallbackSecondary) {
                                ClockThemePalette.swatchPreviewColors(theme, fallbackPrimary, fallbackSecondary)
                            }
                            val selected = appearance.clockColorTheme == theme
                            val ringColor = MaterialTheme.colorScheme.primary
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { onClockColorThemeChange(theme) }
                                    .semantics { contentDescription = label }
                                    .testTag("clock_color_${theme.name.lowercase()}_swatch"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .then(
                                            if (selected) {
                                                Modifier.border(2.5.dp, ringColor, CircleShape).padding(3.dp)
                                            } else {
                                                Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                            },
                                        )
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(c1.toComposeColor(), c2.toComposeColor()))),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        val iconTint = if (theme == ClockColorTheme.MONO || theme == ClockColorTheme.AMBER) {
                                            Color(0xFF141820)
                                        } else {
                                            Color.White
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = iconTint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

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

                // Digital options
                if (appearance.clockStyle == ClockStyle.DIGITAL) {
                    if (appearance.clockFace != ClockFace.MOTO_OVERLAP) {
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

                    OptionChipSection(title = stringResource(R.string.clock_time_format_title)) {
                        ClockTimeFormat.entries.forEach { fmt ->
                            val labelRes = when (fmt) {
                                ClockTimeFormat.AUTO -> R.string.clock_time_format_auto
                                ClockTimeFormat.H24 -> R.string.clock_time_format_24h
                                ClockTimeFormat.H12 -> R.string.clock_time_format_12h
                            }
                            FilterChip(
                                selected = appearance.clockTimeFormat == fmt,
                                onClick = { onClockTimeFormatChange(fmt) },
                                label = { Text(stringResource(labelRes)) },
                                modifier = Modifier.testTag("clock_format_${fmt.name.lowercase()}_chip"),
                            )
                        }
                    }
                } else if (appearance.clockFace != ClockFace.MOTO_OVERLAP) {
                    // Analog hands style
                    OptionChipSection(title = stringResource(R.string.clock_hands_title)) {
                        ClockAnalogHands.entries.forEach { hands ->
                            val labelRes = when (hands) {
                                ClockAnalogHands.CAPSULE -> R.string.clock_hands_capsule
                                ClockAnalogHands.NEEDLE -> R.string.clock_hands_needle
                                ClockAnalogHands.MODERN -> R.string.clock_hands_modern
                            }
                            FilterChip(
                                selected = appearance.clockAnalogHands == hands,
                                onClick = { onClockAnalogHandsChange(hands) },
                                label = { Text(stringResource(labelRes)) },
                                modifier = Modifier.testTag("clock_hands_${hands.name.lowercase()}_chip"),
                            )
                        }
                    }
                }

                // Shape selector (hidden when Minimal or Moto Duo define their own geometry)
                if (appearance.clockFace != ClockFace.MINIMAL) {
                    if (appearance.clockFace != ClockFace.MOTO_OVERLAP) {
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
                    }

                    // Background opacity slider
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.clock_opacity_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(
                                    R.string.clock_opacity_value,
                                    (appearance.clockOpacity * 100f).roundToInt(),
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = appearance.clockOpacity,
                            onValueChange = onClockOpacityChange,
                            valueRange = AppearancePreferences.MIN_CLOCK_OPACITY..AppearancePreferences.MAX_CLOCK_OPACITY,
                            modifier = Modifier.testTag("clock_opacity_slider"),
                        )
                    }
                }

                ClockSwitchRow(
                    label = stringResource(R.string.clock_option_date),
                    checked = appearance.clockShowDate,
                    onCheckedChange = onClockShowDateChange,
                    testTag = "clock_show_date_switch",
                )

                ClockSwitchRow(
                    label = stringResource(R.string.clock_option_seconds),
                    checked = appearance.clockShowSeconds,
                    onCheckedChange = onClockShowSecondsChange,
                    testTag = "clock_show_seconds_switch",
                )

                if (appearance.clockStyle == ClockStyle.ANALOG && appearance.clockFace != ClockFace.MOTO_OVERLAP) {
                    ClockSwitchRow(
                        label = stringResource(R.string.clock_option_numerals),
                        checked = appearance.clockShowNumerals,
                        onCheckedChange = onClockShowNumeralsChange,
                        testTag = "clock_show_numerals_switch",
                    )
                }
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
