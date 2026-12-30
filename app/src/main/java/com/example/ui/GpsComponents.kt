package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.GpsUiState
import com.example.LocationController
import com.example.R
import com.example.ui.theme.LocalGpsColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun GpsTopBar(
    hasPermission: Boolean,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gpsColors = LocalGpsColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(gpsColors.activeContainer)
                    .border(
                        width = 1.dp,
                        color = gpsColors.activeAccent.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = gpsColors.activeAccent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val badgeBg = if (hasPermission) gpsColors.activeContainer else gpsColors.warningContainer
            val badgeFg = if (hasPermission) gpsColors.activeAccent else gpsColors.warningAccent
            val badgeBorder = if (hasPermission) {
                gpsColors.activeAccent.copy(alpha = 0.35f)
            } else {
                gpsColors.warningBorder.copy(alpha = 0.55f)
            }
            Surface(
                shape = CircleShape,
                color = badgeBg,
                border = BorderStroke(1.dp, badgeBorder),
                modifier = Modifier.testTag("permission_status_badge"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(badgeFg),
                    )
                    Text(
                        text = stringResource(
                            if (hasPermission) R.string.permission_badge_ok
                            else R.string.permission_badge_missing
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeFg,
                        maxLines = 1,
                    )
                }
            }

            IconButton(
                onClick = onRefreshClick,
                modifier = Modifier.testTag("refresh_status_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.action_refresh_desc),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
fun GpsHeroSection(
    uiState: GpsUiState,
    buttonDiameter: Dp,
    onToggleClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gpsColors = LocalGpsColors.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val isEnabled = uiState.isEnabled
    val hasPermission = uiState.hasWriteSecureSettings

    val buttonScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "toggle_button_scale",
    )

    val accentColor by animateColorAsState(
        targetValue = if (isEnabled) gpsColors.activeAccent else gpsColors.inactiveIcon,
        animationSpec = tween(durationMillis = 260),
        label = "accent_color",
    )

    val buttonCenterTop by animateColorAsState(
        targetValue = when {
            isEnabled -> gpsColors.activeGlow
            else -> gpsColors.inactiveButtonBg
        },
        animationSpec = tween(durationMillis = 280),
        label = "button_top_color",
    )

    val buttonCenterBottom by animateColorAsState(
        targetValue = when {
            isEnabled -> gpsColors.activeAccent
            else -> MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(durationMillis = 280),
        label = "button_bottom_color",
    )

    val infiniteTransition = rememberInfiniteTransition(label = "radar_pulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_progress",
    )
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "radar_sweep",
    )

    val modeHintRes = when (uiState.mode) {
        LocationController.LOCATION_MODE_OFF -> R.string.mode_hint_off
        LocationController.LOCATION_MODE_SENSORS_ONLY -> R.string.mode_hint_sensors
        LocationController.LOCATION_MODE_BATTERY_SAVING -> R.string.mode_hint_battery
        else -> R.string.mode_hint_on
    }

    val toggleDescription = stringResource(
        when {
            !hasPermission -> R.string.toggle_content_desc_locked
            isEnabled -> R.string.toggle_content_desc_on
            else -> R.string.toggle_content_desc_off
        }
    )

    val radarSize = buttonDiameter + 96.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Status headline + mode badge
        Text(
            text = stringResource(
                if (isEnabled) R.string.status_location_on else R.string.status_location_off
            ),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("location_status_label"),
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(
                if (isEnabled) R.string.status_subtitle_on else R.string.status_subtitle_off
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
            shape = CircleShape,
            color = if (isEnabled) gpsColors.activeContainer else MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(
                width = 1.dp,
                color = if (isEnabled) gpsColors.activeAccent.copy(alpha = 0.4f) else gpsColors.cardBorder,
            ),
            modifier = Modifier.testTag("location_mode_chip"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.status_mode_value, uiState.mode),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = accentColor,
                )
                Text(
                    text = "•",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                )
                Text(
                    text = stringResource(modeHintRes),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Giant ON/OFF circular button with radar rings
        Box(
            modifier = Modifier
                .size(radarSize)
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            val ringBaseColor = if (isEnabled) gpsColors.activeAccent else gpsColors.inactiveRing
            val subtleTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                alpha = if (isEnabled) 0.25f else 0.14f,
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = size.minDimension / 2f
                val innerRadius = maxRadius * 0.69f
                val middleRadius = maxRadius * 0.84f
                val outerRadius = maxRadius * 0.98f

                // Static precision instrument rings
                drawCircle(
                    color = ringBaseColor.copy(alpha = if (isEnabled) 0.28f else 0.45f),
                    radius = innerRadius,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawCircle(
                    color = subtleTickColor,
                    radius = middleRadius,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawCircle(
                    color = subtleTickColor.copy(alpha = subtleTickColor.alpha * 0.7f),
                    radius = outerRadius,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )

                // Cardinal compass ticks on outer ring
                for (angleDeg in 0 until 360 step 45) {
                    val rad = Math.toRadians(angleDeg.toDouble())
                    val isCardinal = angleDeg % 90 == 0
                    val tickStart = middleRadius + if (isCardinal) 4.dp.toPx() else 8.dp.toPx()
                    val tickEnd = outerRadius
                    drawLine(
                        color = if (isCardinal && isEnabled) {
                            ringBaseColor.copy(alpha = 0.55f)
                        } else {
                            subtleTickColor
                        },
                        start = Offset(
                            center.x + (tickStart * kotlin.math.cos(rad)).toFloat(),
                            center.y + (tickStart * kotlin.math.sin(rad)).toFloat(),
                        ),
                        end = Offset(
                            center.x + (tickEnd * kotlin.math.cos(rad)).toFloat(),
                            center.y + (tickEnd * kotlin.math.sin(rad)).toFloat(),
                        ),
                        strokeWidth = if (isCardinal) 2.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Active expanding radar wave & rotating arc
                if (isEnabled) {
                    val waveRadius = innerRadius + (outerRadius - innerRadius) * pulseProgress
                    val waveAlpha = (1f - pulseProgress) * 0.45f
                    drawCircle(
                        color = ringBaseColor.copy(alpha = waveAlpha),
                        radius = waveRadius,
                        center = center,
                        style = Stroke(width = 2.dp.toPx()),
                    )

                    drawArc(
                        color = ringBaseColor.copy(alpha = 0.75f),
                        startAngle = sweepAngle,
                        sweepAngle = 52f,
                        useCenter = false,
                        topLeft = Offset(center.x - middleRadius, center.y - middleRadius),
                        size = androidx.compose.ui.geometry.Size(middleRadius * 2f, middleRadius * 2f),
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }

            // Main tactile button
            val shadowColor = if (isEnabled) {
                gpsColors.activeAccent.copy(alpha = 0.42f)
            } else {
                Color.Black.copy(alpha = if (gpsColors.isDark) 0.45f else 0.12f)
            }
            val borderBrush = if (isEnabled) {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.55f),
                        gpsColors.activeAccent.copy(alpha = 0.25f),
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        gpsColors.inactiveRing,
                        gpsColors.inactiveRing.copy(alpha = 0.5f),
                    )
                )
            }
            val foregroundTint = if (isEnabled) {
                gpsColors.onActiveAccent
            } else {
                MaterialTheme.colorScheme.onSurface
            }

            Box(
                modifier = Modifier
                    .scale(buttonScale)
                    .size(buttonDiameter)
                    .shadow(
                        elevation = if (isEnabled) 22.dp else 10.dp,
                        shape = CircleShape,
                        ambientColor = shadowColor,
                        spotColor = shadowColor,
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(buttonCenterTop, buttonCenterBottom),
                        )
                    )
                    .border(width = 2.5.dp, brush = borderBrush, shape = CircleShape)
                    .semantics {
                        role = Role.Switch
                        contentDescription = toggleDescription
                    }
                    .testTag("gps_toggle_button")
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true, color = foregroundTint),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleClicked()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (isEnabled) Icons.Rounded.LocationOn else Icons.Rounded.LocationOff,
                        contentDescription = null,
                        tint = foregroundTint,
                        modifier = Modifier.size(56.dp),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(if (isEnabled) R.string.toggle_on else R.string.toggle_off),
                        style = MaterialTheme.typography.displayMedium.copy(
                            letterSpacing = 2.sp,
                        ),
                        color = foregroundTint,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(
                            when {
                                !hasPermission -> R.string.toggle_action_needs_permission
                                isEnabled -> R.string.toggle_action_turn_off
                                else -> R.string.toggle_action_turn_on
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MaterialTheme.typography.bodyMedium.fontFamily,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = foregroundTint.copy(alpha = if (isEnabled) 0.85f else 0.65f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 20.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun AdbPermissionCard(
    hasPermission: Boolean,
    adbCommand: String,
    showCommandWhenGranted: Boolean,
    onCopyCommand: () -> Unit,
    onRecheckPermission: () -> Unit,
    onToggleCommandVisibility: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gpsColors = LocalGpsColors.current
    val containerColor = if (hasPermission) MaterialTheme.colorScheme.surface else gpsColors.warningContainer
    val borderColor = if (hasPermission) gpsColors.cardBorder else gpsColors.warningBorder.copy(alpha = 0.7f)
    val accentColor = if (hasPermission) gpsColors.activeAccent else gpsColors.warningAccent
    val bodyColor = if (hasPermission) MaterialTheme.colorScheme.onSurfaceVariant else gpsColors.onWarningContainer
    val titleColor = if (hasPermission) MaterialTheme.colorScheme.onSurface else gpsColors.onWarningContainer

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("adb_permission_card"),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (hasPermission) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (hasPermission) R.string.permission_card_title_ok
                            else R.string.permission_card_title_missing
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor,
                    )
                    Text(
                        text = stringResource(
                            if (hasPermission) R.string.permission_card_desc_ok
                            else R.string.permission_card_desc_missing
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = bodyColor.copy(alpha = 0.9f),
                    )
                }
            }

            if (hasPermission) {
                TextButton(
                    onClick = onToggleCommandVisibility,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("toggle_command_visibility_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (showCommandWhenGranted) R.string.permission_hide_command
                            else R.string.permission_show_command
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = if (showCommandWhenGranted) {
                            Icons.Rounded.ExpandLess
                        } else {
                            Icons.Rounded.ExpandMore
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            AnimatedVisibility(
                visible = !hasPermission || showCommandWhenGranted,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = gpsColors.terminalBackground,
                        border = BorderStroke(1.dp, gpsColors.terminalText.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Terminal,
                                    contentDescription = null,
                                    tint = gpsColors.terminalText.copy(alpha = 0.8f),
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(R.string.adb_command_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.65f),
                                )
                            }
                            SelectionContainer {
                                Text(
                                    text = adbCommand,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = MonoFontFamily,
                                        fontSize = 12.5.sp,
                                        lineHeight = 19.sp,
                                    ),
                                    color = gpsColors.terminalText,
                                    modifier = Modifier.testTag("adb_command_text"),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onCopyCommand,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (hasPermission) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    gpsColors.warningAccent
                                },
                                contentColor = if (hasPermission) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    Color.White
                                },
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_adb_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_copy_command),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (!hasPermission) {
                            OutlinedButton(
                                onClick = onRecheckPermission,
                                border = BorderStroke(1.dp, gpsColors.warningAccent.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = gpsColors.onWarningContainer,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("recheck_permission_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_recheck),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QuickSettingsTileCard(
    canRequestAddTile: Boolean,
    onAddTileClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gpsColors = LocalGpsColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, gpsColors.cardBorder),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = stringResource(R.string.tile_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(
                            if (canRequestAddTile) R.string.tile_card_desc_modern
                            else R.string.tile_card_desc_legacy
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (canRequestAddTile) {
                FilledTonalButton(
                    onClick = onAddTileClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_tile_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.action_add_tile))
                }
            }

            HorizontalDivider(color = gpsColors.cardBorder.copy(alpha = 0.7f))

            OutlinedButton(
                onClick = onOpenSettingsClick,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, gpsColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_settings_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.action_open_location_settings))
            }
        }
    }
}
