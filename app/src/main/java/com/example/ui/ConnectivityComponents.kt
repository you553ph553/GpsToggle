package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.GpsUiState
import com.example.LocationController
import com.example.R
import com.example.TogglePhase
import com.example.ui.theme.LocalPixelColors

/**
 * Android 17 Material You (Material 3 Expressive) toggle controls:
 * - Sculpted hero GPS horizontal pill/squircle with morphing icon disc & active pulse ring
 * - Paired Wi-Fi & Bluetooth Quick Settings tiles with spring shape-morphing (pill OFF ↔ squircle ON),
 *   subtle tonal gradients, specular highlight rims, and Google Sans Flex / Google Sans typography.
 */
@Composable
fun ExpressiveTogglesGrid(
    uiState: GpsUiState,
    zoom: Float,
    onGpsClick: () -> Unit,
    onWifiClick: () -> Unit,
    onBluetoothClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clampedZoom = zoom.coerceIn(0.8f, 1.5f)
    val heroHeight = (128f * clampedZoom).coerceIn(104f, 168f).dp
    val subTileHeight = (162f * clampedZoom).coerceIn(132f, 208f).dp
    val gap = (14f * clampedZoom).coerceIn(10f, 18f).dp

    val modeHintRes = when (uiState.mode) {
        LocationController.LOCATION_MODE_OFF -> R.string.mode_hint_off
        LocationController.LOCATION_MODE_SENSORS_ONLY -> R.string.mode_hint_sensors
        LocationController.LOCATION_MODE_BATTERY_SAVING -> R.string.mode_hint_battery
        else -> R.string.mode_hint_on
    }

    val gpsBadge = when {
        !uiState.hasWriteSecureSettings -> stringResource(R.string.badge_adb)
        uiState.isEnabled -> stringResource(R.string.badge_on)
        else -> stringResource(R.string.badge_off)
    }

    val gpsSubtitle = if (!uiState.hasWriteSecureSettings) {
        stringResource(R.string.car_status_adb_required)
    } else {
        stringResource(R.string.status_mode_value, uiState.mode) +
            " · " + stringResource(modeHintRes)
    }

    val wifiActive = uiState.connectivity.isWifiEnabled ||
        uiState.connectivity.wifiPhase == TogglePhase.TURNING_ON
    val wifiBadge = when (uiState.connectivity.wifiPhase) {
        TogglePhase.ON -> stringResource(R.string.badge_on)
        TogglePhase.OFF -> stringResource(R.string.badge_off)
        TogglePhase.TURNING_ON, TogglePhase.TURNING_OFF -> stringResource(R.string.badge_turning)
        TogglePhase.UNAVAILABLE -> stringResource(R.string.toggle_state_unavailable)
    }
    val wifiSubtitle = when (uiState.connectivity.wifiPhase) {
        TogglePhase.ON -> stringResource(R.string.toggle_state_on)
        TogglePhase.OFF -> stringResource(R.string.toggle_state_off)
        TogglePhase.TURNING_ON -> stringResource(R.string.toggle_state_turning_on)
        TogglePhase.TURNING_OFF -> stringResource(R.string.toggle_state_turning_off)
        TogglePhase.UNAVAILABLE -> stringResource(R.string.toggle_state_unavailable)
    }

    val btActive = uiState.connectivity.isBluetoothEnabled ||
        uiState.connectivity.bluetoothPhase == TogglePhase.TURNING_ON
    val btBadge = when (uiState.connectivity.bluetoothPhase) {
        TogglePhase.ON -> stringResource(R.string.badge_on)
        TogglePhase.OFF -> stringResource(R.string.badge_off)
        TogglePhase.TURNING_ON, TogglePhase.TURNING_OFF -> stringResource(R.string.badge_turning)
        TogglePhase.UNAVAILABLE -> stringResource(R.string.toggle_state_unavailable)
    }
    val btSubtitle = when (uiState.connectivity.bluetoothPhase) {
        TogglePhase.ON -> stringResource(R.string.toggle_state_on)
        TogglePhase.OFF -> stringResource(R.string.toggle_state_off)
        TogglePhase.TURNING_ON -> stringResource(R.string.toggle_state_turning_on)
        TogglePhase.TURNING_OFF -> stringResource(R.string.toggle_state_turning_off)
        TogglePhase.UNAVAILABLE -> stringResource(R.string.toggle_state_unavailable)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(gap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Android 17 Material You Expanded Hero GPS Button
        ExpressiveHeroQsButton(
            title = stringResource(R.string.toggle_gps_short),
            subtitle = gpsSubtitle,
            badgeText = gpsBadge,
            icon = if (uiState.isEnabled) Icons.Rounded.LocationOn else Icons.Rounded.LocationOff,
            isActive = uiState.isEnabled,
            isWarning = !uiState.hasWriteSecureSettings,
            tileHeight = heroHeight,
            zoom = clampedZoom,
            contentDesc = stringResource(
                when {
                    !uiState.hasWriteSecureSettings -> R.string.toggle_content_desc_locked
                    uiState.isEnabled -> R.string.toggle_content_desc_on
                    else -> R.string.toggle_content_desc_off
                }
            ),
            testTag = "gps_toggle_button",
            onClick = onGpsClick,
            modifier = Modifier.fillMaxWidth(),
        )

        // Paired Android 17 Material You Quick Settings Tiles (Wi-Fi & Bluetooth)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            ExpressiveCompactQsButton(
                title = stringResource(R.string.toggle_wifi_title),
                subtitle = wifiSubtitle,
                badgeText = wifiBadge,
                icon = if (wifiActive) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                isActive = wifiActive,
                tileHeight = subTileHeight,
                zoom = clampedZoom,
                contentDesc = stringResource(R.string.toggle_wifi_content_desc),
                testTag = "wifi_toggle_button",
                onClick = onWifiClick,
                modifier = Modifier.weight(1f),
            )

            ExpressiveCompactQsButton(
                title = stringResource(R.string.toggle_bluetooth_title),
                subtitle = btSubtitle,
                badgeText = btBadge,
                icon = if (btActive) Icons.Rounded.Bluetooth else Icons.Rounded.BluetoothDisabled,
                isActive = btActive,
                tileHeight = subTileHeight,
                zoom = clampedZoom,
                contentDesc = stringResource(R.string.toggle_bt_content_desc),
                testTag = "bluetooth_toggle_button",
                onClick = onBluetoothClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ExpressiveHeroQsButton(
    title: String,
    subtitle: String,
    badgeText: String,
    icon: ImageVector,
    isActive: Boolean,
    isWarning: Boolean,
    tileHeight: Dp,
    zoom: Float,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pixelColors = LocalPixelColors.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "hero_qs_scale",
    )

    // Signature Android 17 morph: stadium pill when OFF -> sculpted squircle when ON
    val cornerRadius by animateDpAsState(
        targetValue = when {
            isPressed -> 24.dp
            isActive -> (32f * zoom).coerceIn(26f, 40f).dp
            isWarning -> (32f * zoom).coerceIn(26f, 40f).dp
            else -> tileHeight / 2f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "hero_qs_corner",
    )

    val baseBg by animateColorAsState(
        targetValue = when {
            isWarning -> pixelColors.warningContainer
            isActive -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(240),
        label = "hero_qs_bg",
    )

    val fgColor by animateColorAsState(
        targetValue = when {
            isWarning -> pixelColors.onWarningContainer
            isActive -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(240),
        label = "hero_qs_fg",
    )

    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            lerp(baseBg, Color.White, if (pixelColors.isDark) 0.08f else 0.16f),
            baseBg,
            lerp(baseBg, Color.Black, if (isActive) 0.08f else 0.03f),
        ),
    )

    val rimColor = when {
        isWarning -> pixelColors.warningAccent.copy(alpha = 0.65f)
        isActive -> Color.White.copy(alpha = if (pixelColors.isDark) 0.24f else 0.34f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }

    val iconDiscSize = (64f * zoom).coerceIn(52f, 78f).dp
    val iconDiscCorner by animateDpAsState(
        targetValue = if (isActive) iconDiscSize * 0.32f else iconDiscSize / 2f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "hero_icon_corner",
    )

    val iconDiscBg by animateColorAsState(
        targetValue = when {
            isWarning -> pixelColors.warningAccent.copy(alpha = 0.24f)
            isActive -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.secondaryContainer
        },
        animationSpec = tween(220),
        label = "hero_icon_bg",
    )

    val iconTint by animateColorAsState(
        targetValue = when {
            isWarning -> pixelColors.warningAccent
            isActive -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSecondaryContainer
        },
        animationSpec = tween(220),
        label = "hero_icon_tint",
    )

    val infiniteTransition = rememberInfiniteTransition(label = "gps_pulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "gps_pulse_progress",
    )

    val shape = RoundedCornerShape(cornerRadius)
    val elevation = if (isActive) 8.dp else 1.dp

    Box(
        modifier = modifier
            .scale(scale)
            .height(tileHeight)
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = if (isActive) MaterialTheme.colorScheme.primary else Color.Black,
                spotColor = if (isActive) MaterialTheme.colorScheme.primary else Color.Black,
            )
            .clip(shape)
            .background(gradientBrush)
            .border(width = 1.25.dp, color = rimColor, shape = shape)
            .semantics {
                role = Role.Switch
                contentDescription = contentDesc
            }
            .testTag(testTag)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = fgColor),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = (18f * zoom).coerceIn(14f, 24f).dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Sculpted icon disc with active subtle pulse ring
            Box(
                modifier = Modifier.size(iconDiscSize + 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isActive && !isWarning) {
                    val pulseTint = MaterialTheme.colorScheme.onPrimary
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val minR = size.minDimension * 0.40f
                        val maxR = size.minDimension * 0.50f
                        val r = minR + (maxR - minR) * pulseProgress
                        val alpha = (1f - pulseProgress) * 0.42f
                        drawCircle(
                            color = pulseTint.copy(alpha = alpha),
                            radius = r,
                            center = center,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(iconDiscSize)
                        .clip(RoundedCornerShape(iconDiscCorner))
                        .background(iconDiscBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(iconDiscSize * 0.50f),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = (23f * zoom).coerceIn(19f, 27f).sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = (13f * zoom).coerceIn(11.5f, 14.5f).sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = fgColor.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            ExpressiveStatusPill(
                text = badgeText,
                isActive = isActive,
                isWarning = isWarning,
                accentColor = MaterialTheme.colorScheme.primary,
                onAccentColor = MaterialTheme.colorScheme.onPrimary,
                onSurfaceColor = MaterialTheme.colorScheme.onSurface,
                warningAccent = pixelColors.warningAccent,
                isDark = pixelColors.isDark,
            )
        }
    }
}

@Composable
private fun ExpressiveCompactQsButton(
    title: String,
    subtitle: String,
    badgeText: String,
    icon: ImageVector,
    isActive: Boolean,
    tileHeight: Dp,
    zoom: Float,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pixelColors = LocalPixelColors.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.945f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "compact_qs_scale",
    )

    // Signature Android 17 morph: soft ultra-pill when OFF -> sculpted squircle when ON
    val cornerRadius by animateDpAsState(
        targetValue = when {
            isPressed -> 22.dp
            isActive -> (28f * zoom).coerceIn(24f, 36f).dp
            else -> (48f * zoom).coerceIn(38f, 62f).dp
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "compact_qs_corner",
    )

    val baseBg by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(240),
        label = "compact_qs_bg",
    )

    val fgColor by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(240),
        label = "compact_qs_fg",
    )

    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            lerp(baseBg, Color.White, if (pixelColors.isDark) 0.08f else 0.16f),
            baseBg,
            lerp(baseBg, Color.Black, if (isActive) 0.08f else 0.03f),
        ),
    )

    val rimColor = if (isActive) {
        Color.White.copy(alpha = if (pixelColors.isDark) 0.24f else 0.34f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }

    val iconDiscSize = (50f * zoom).coerceIn(42f, 62f).dp
    val iconDiscCorner by animateDpAsState(
        targetValue = if (isActive) iconDiscSize * 0.34f else iconDiscSize / 2f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "compact_icon_corner",
    )

    val iconDiscBg by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        animationSpec = tween(220),
        label = "compact_icon_bg",
    )

    val iconTint by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
        animationSpec = tween(220),
        label = "compact_icon_tint",
    )

    val shape = RoundedCornerShape(cornerRadius)
    val elevation = if (isActive) 7.dp else 1.dp

    Box(
        modifier = modifier
            .scale(scale)
            .height(tileHeight)
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = if (isActive) MaterialTheme.colorScheme.primary else Color.Black,
                spotColor = if (isActive) MaterialTheme.colorScheme.primary else Color.Black,
            )
            .clip(shape)
            .background(gradientBrush)
            .border(width = 1.25.dp, color = rimColor, shape = shape)
            .semantics {
                role = Role.Switch
                contentDescription = contentDesc
            }
            .testTag(testTag)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = fgColor),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding((16f * zoom).coerceIn(13f, 20f).dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top row: Android 17 Quick Settings icon disc + live pill badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(iconDiscSize)
                        .clip(RoundedCornerShape(iconDiscCorner))
                        .background(iconDiscBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(iconDiscSize * 0.52f),
                    )
                }

                ExpressiveStatusPill(
                    text = badgeText,
                    isActive = isActive,
                    isWarning = false,
                    accentColor = MaterialTheme.colorScheme.primary,
                    onAccentColor = MaterialTheme.colorScheme.onPrimary,
                    onSurfaceColor = MaterialTheme.colorScheme.onSurface,
                    warningAccent = pixelColors.warningAccent,
                    isDark = pixelColors.isDark,
                )
            }

            // Bottom anchored Google Sans Flex / Google Sans text block
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = (20f * zoom).coerceIn(17f, 24f).sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = (12.5f * zoom).coerceIn(11f, 14f).sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = fgColor.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ExpressiveStatusPill(
    text: String,
    isActive: Boolean,
    isWarning: Boolean,
    accentColor: Color,
    onAccentColor: Color,
    onSurfaceColor: Color,
    warningAccent: Color,
    isDark: Boolean,
) {
    val bgColor = when {
        isWarning -> warningAccent
        isActive -> onAccentColor
        else -> onSurfaceColor.copy(alpha = 0.10f)
    }
    val fgColor = when {
        isWarning -> if (isDark) Color(0xFF2B1800) else Color.White
        isActive -> accentColor
        else -> onSurfaceColor.copy(alpha = 0.85f)
    }
    val dotColor = when {
        isWarning -> if (isDark) Color(0xFF2B1800) else Color.White
        isActive -> accentColor
        else -> onSurfaceColor.copy(alpha = 0.45f)
    }

    Surface(
        shape = CircleShape,
        color = bgColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                ),
                color = fgColor,
                maxLines = 1,
            )
        }
    }
}
