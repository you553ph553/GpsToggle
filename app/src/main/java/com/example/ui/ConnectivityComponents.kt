package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Wifi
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
import com.example.ExpressiveButtonShape
import com.example.GpsUiState
import com.example.LocationController
import com.example.MorphingExpressiveShape
import com.example.R
import com.example.ShizukuStatus
import com.example.TogglePhase
import com.example.ui.theme.LocalPixelColors

/**
 * Phone-side Material You Expressive toggles in a 2x2 grid mirroring Android Auto:
 * - Row 1: GPS (12-lobe cookie) | Wi-Fi (4-lobe clover)
 * - Row 2: Bluetooth (8-lobe flower) | Données mobiles (6-lobe soft hexagon)
 * Each button smoothly morphs to a clean circle when OFF.
 */
@Composable
fun ExpressiveTogglesGrid(
    uiState: GpsUiState,
    zoom: Float,
    onGpsClick: () -> Unit,
    onWifiClick: () -> Unit,
    onBluetoothClick: () -> Unit,
    onMobileDataClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clampedZoom = zoom.coerceIn(0.8f, 1.5f)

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
    val gpsDetail = if (!uiState.hasWriteSecureSettings) {
        stringResource(R.string.car_status_adb_required)
    } else {
        stringResource(R.string.status_mode_value, uiState.mode) + " · " + stringResource(modeHintRes)
    }

    val wifiActive = uiState.connectivity.isWifiEnabled ||
        uiState.connectivity.wifiPhase == TogglePhase.TURNING_ON
    val wifiBadge = when (uiState.connectivity.wifiPhase) {
        TogglePhase.ON -> stringResource(R.string.badge_on)
        TogglePhase.OFF -> stringResource(R.string.badge_off)
        TogglePhase.TURNING_ON, TogglePhase.TURNING_OFF -> stringResource(R.string.badge_turning)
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

    val dataActive = uiState.connectivity.isMobileDataEnabled ||
        uiState.connectivity.mobileDataPhase == TogglePhase.TURNING_ON
    val dataWarning = uiState.connectivity.isMobileDataAvailable &&
        uiState.shizukuStatus != ShizukuStatus.READY
    val dataBadge = when {
        uiState.isMobileDataBusy -> stringResource(R.string.badge_in_progress)
        dataWarning -> stringResource(R.string.badge_shizuku)
        uiState.connectivity.mobileDataPhase == TogglePhase.ON -> stringResource(R.string.badge_on)
        uiState.connectivity.mobileDataPhase == TogglePhase.OFF -> stringResource(R.string.badge_off)
        uiState.connectivity.mobileDataPhase == TogglePhase.TURNING_ON ||
            uiState.connectivity.mobileDataPhase == TogglePhase.TURNING_OFF -> stringResource(R.string.badge_turning)
        else -> stringResource(R.string.car_status_unavailable)
    }

    val colGap = (16f * clampedZoom).coerceIn(12f, 22f).dp
    val rowGap = (22f * clampedZoom).coerceIn(16f, 28f).dp

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(36.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // Centered 2x2 Material You Expressive grid mirroring Android Auto
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val perSlotMax = ((maxWidth - colGap) / 2f).coerceAtLeast(88.dp)
                val targetSize = (116f * clampedZoom).dp
                val shapeSize = if (targetSize < perSlotMax) targetSize else perSlotMax

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(rowGap),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(colGap),
                        verticalAlignment = Alignment.Top,
                    ) {
                        ExpressiveShapeToggleItem(
                            title = "${stringResource(R.string.toggle_gps_short)} $gpsBadge",
                            icon = Icons.Outlined.LocationOn,
                            iconScale = 0.43f,
                            shapeKind = ExpressiveButtonShape.GPS_COOKIE_12,
                            shapeSize = shapeSize,
                            isActive = uiState.isEnabled,
                            isWarning = !uiState.hasWriteSecureSettings,
                            contentDesc = stringResource(
                                when {
                                    !uiState.hasWriteSecureSettings -> R.string.toggle_content_desc_locked
                                    uiState.isEnabled -> R.string.toggle_content_desc_on
                                    else -> R.string.toggle_content_desc_off
                                }
                            ),
                            testTag = "gps_toggle_button",
                            onClick = onGpsClick,
                            modifier = Modifier.weight(1f),
                        )

                        ExpressiveShapeToggleItem(
                            title = "${stringResource(R.string.toggle_wifi_title)} $wifiBadge",
                            icon = Icons.Rounded.Wifi,
                            iconScale = 0.39f,
                            shapeKind = ExpressiveButtonShape.WIFI_CLOVER_4,
                            shapeSize = shapeSize,
                            isActive = wifiActive,
                            isWarning = false,
                            contentDesc = stringResource(R.string.toggle_wifi_content_desc),
                            testTag = "wifi_toggle_button",
                            onClick = onWifiClick,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(colGap),
                        verticalAlignment = Alignment.Top,
                    ) {
                        ExpressiveShapeToggleItem(
                            title = "${stringResource(R.string.toggle_bluetooth_title)} $btBadge",
                            icon = Icons.Rounded.Bluetooth,
                            iconScale = 0.41f,
                            shapeKind = ExpressiveButtonShape.BT_FLOWER_8,
                            shapeSize = shapeSize,
                            isActive = btActive,
                            isWarning = false,
                            contentDesc = stringResource(R.string.toggle_bt_content_desc),
                            testTag = "bluetooth_toggle_button",
                            onClick = onBluetoothClick,
                            modifier = Modifier.weight(1f),
                        )

                        ExpressiveShapeToggleItem(
                            title = "${stringResource(R.string.toggle_data_title)} $dataBadge",
                            icon = Icons.Rounded.SwapVert,
                            iconScale = 0.44f,
                            shapeKind = ExpressiveButtonShape.DATA_HEX_6,
                            shapeSize = shapeSize,
                            isActive = dataActive,
                            isWarning = dataWarning,
                            enabled = !uiState.isMobileDataBusy,
                            contentDesc = stringResource(R.string.toggle_data_content_desc),
                            testTag = "mobile_data_toggle_button",
                            onClick = onMobileDataClick,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Discreet live GPS mode summary pill below the 3 expressive buttons
            Surface(
                shape = RoundedCornerShape(50),
                color = if (!uiState.hasWriteSecureSettings) {
                    LocalPixelColors.current.warningContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            ) {
                Text(
                    text = gpsDetail,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (!uiState.hasWriteSecureSettings) {
                        LocalPixelColors.current.onWarningContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ExpressiveShapeToggleItem(
    title: String,
    icon: ImageVector,
    iconScale: Float,
    shapeKind: ExpressiveButtonShape,
    shapeSize: Dp,
    isActive: Boolean,
    isWarning: Boolean,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val pixelColors = LocalPixelColors.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val morph by animateFloatAsState(
        targetValue = if (isActive || isWarning) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "shape_morph",
    )

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "shape_press_scale",
    )

    val fillColor by animateColorAsState(
        targetValue = when {
            isWarning -> pixelColors.warningContainer
            isActive -> if (pixelColors.isDark) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primaryContainer
            }
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(220),
        label = "shape_fill",
    )

    val iconTint by animateColorAsState(
        targetValue = when {
            isWarning -> pixelColors.warningAccent
            isActive -> if (pixelColors.isDark) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            }
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(220),
        label = "shape_icon_tint",
    )

    val labelColor by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(220),
        label = "shape_label",
    )

    val shape = remember(shapeKind, morph) { MorphingExpressiveShape(shapeKind, morph) }

    Column(
        modifier = modifier
            .semantics {
                role = Role.Switch
                contentDescription = contentDesc
            }
            .testTag(testTag)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .scale(pressScale)
                .size(shapeSize)
                .clip(shape)
                .background(fillColor)
                .then(
                    if (isWarning) {
                        Modifier.border(
                            width = 2.dp,
                            color = pixelColors.warningAccent,
                            shape = shape,
                        )
                    } else {
                        Modifier
                    }
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = iconTint),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onClick()
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(shapeSize * iconScale),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
            ),
            color = labelColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
