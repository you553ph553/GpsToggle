package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.style.TextAlign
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
 * Phone-side Material 3 Expressive tiles matching the Android Auto Surface renderer:
 * 3 bold rounded tiles (GPS, Wi-Fi, Bluetooth) with dynamic colors, high-contrast ON/OFF badges,
 * wallpaper translucency support, and live zoom scaling (80% - 150%).
 */
@Composable
fun ExpressiveTogglesGrid(
    uiState: GpsUiState,
    hasWallpaper: Boolean,
    zoom: Float,
    onGpsClick: () -> Unit,
    onWifiClick: () -> Unit,
    onBluetoothClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clampedZoom = zoom.coerceIn(0.8f, 1.5f)
    val heroHeight = (196f * clampedZoom).coerceIn(156f, 250f).dp
    val subTileHeight = (176f * clampedZoom).coerceIn(140f, 224f).dp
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

    val gpsSubtitle = stringResource(R.string.status_mode_value, uiState.mode) +
        " · " + stringResource(modeHintRes)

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
        // Large primary GPS Expressive Tile
        ExpressiveTileCard(
            title = stringResource(R.string.toggle_gps_short),
            subtitle = gpsSubtitle,
            badgeText = gpsBadge,
            icon = if (uiState.isEnabled) Icons.Rounded.LocationOn else Icons.Rounded.LocationOff,
            isActive = uiState.isEnabled,
            isWarning = !uiState.hasWriteSecureSettings,
            hasWallpaper = hasWallpaper,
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

        // Paired Wi-Fi & Bluetooth Expressive Tiles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            ExpressiveTileCard(
                title = stringResource(R.string.toggle_wifi_title),
                subtitle = wifiSubtitle,
                badgeText = wifiBadge,
                icon = if (wifiActive) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                isActive = wifiActive,
                isWarning = false,
                hasWallpaper = hasWallpaper,
                tileHeight = subTileHeight,
                zoom = clampedZoom,
                contentDesc = stringResource(R.string.toggle_wifi_content_desc),
                testTag = "wifi_toggle_button",
                onClick = onWifiClick,
                modifier = Modifier.weight(1f),
            )

            ExpressiveTileCard(
                title = stringResource(R.string.toggle_bluetooth_title),
                subtitle = btSubtitle,
                badgeText = btBadge,
                icon = if (btActive) Icons.Rounded.Bluetooth else Icons.Rounded.BluetoothDisabled,
                isActive = btActive,
                isWarning = false,
                hasWallpaper = hasWallpaper,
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
private fun ExpressiveTileCard(
    title: String,
    subtitle: String,
    badgeText: String,
    icon: ImageVector,
    isActive: Boolean,
    isWarning: Boolean,
    hasWallpaper: Boolean,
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
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "expressive_tile_scale",
    )

    // Material 3 Expressive morphing corners: bold squircle when ON, softer pill-round when OFF.
    val cornerRadius by animateDpAsState(
        targetValue = when {
            isActive -> (34f * zoom).coerceIn(28f, 44f).dp
            isWarning -> (36f * zoom).coerceIn(30f, 44f).dp
            else -> (48f * zoom).coerceIn(38f, 62f).dp
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "expressive_tile_corner",
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            isWarning -> pixelColors.warningContainer.copy(alpha = if (hasWallpaper) 0.92f else 1f)
            isActive -> MaterialTheme.colorScheme.primary
            hasWallpaper -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.84f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(240),
        label = "expressive_tile_bg",
    )

    val fgColor by animateColorAsState(
        targetValue = when {
            isWarning -> pixelColors.onWarningContainer
            isActive -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(240),
        label = "expressive_tile_fg",
    )

    val iconBg = when {
        isWarning -> pixelColors.warningAccent.copy(alpha = 0.22f)
        isActive -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.20f)
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
    }

    val badgeBg = when {
        isWarning -> pixelColors.warningAccent
        isActive -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    }

    val badgeFg = when {
        isWarning -> if (pixelColors.isDark) Color(0xFF2B1800) else Color.White
        isActive -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    val shape = RoundedCornerShape(cornerRadius)
    val borderStroke = if (!isActive) {
        BorderStroke(
            width = 1.dp,
            color = if (isWarning) {
                pixelColors.warningAccent.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (hasWallpaper) 0.65f else 0.45f)
            },
        )
    } else {
        null
    }

    val iconBoxSize = (54f * zoom).coerceIn(44f, 66f).dp
    val iconCorner by animateDpAsState(
        targetValue = if (isActive) iconBoxSize * 0.34f else iconBoxSize / 2f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "expressive_icon_corner",
    )

    Surface(
        modifier = modifier
            .scale(scale)
            .height(tileHeight)
            .clip(shape)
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
        shape = shape,
        color = containerColor,
        border = borderStroke,
        shadowElevation = if (hasWallpaper || isActive) 4.dp else 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(iconBoxSize)
                    .clip(RoundedCornerShape(iconCorner))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isWarning) pixelColors.warningAccent else fgColor,
                    modifier = Modifier.size(iconBoxSize * 0.54f),
                )
            }

            Spacer(modifier = Modifier.height((10f * zoom).coerceIn(8f, 14f).dp))

            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = (20f * zoom).coerceIn(17f, 24f).sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )

            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MaterialTheme.typography.bodyMedium.fontFamily,
                    fontSize = (11.5f * zoom).coerceIn(10.5f, 13f).sp,
                ),
                color = fgColor.copy(alpha = 0.80f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height((10f * zoom).coerceIn(6f, 12f).dp))

            Surface(
                shape = CircleShape,
                color = badgeBg,
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = (12f * zoom).coerceIn(11f, 14f).sp,
                    ),
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                )
            }
        }
    }
}
