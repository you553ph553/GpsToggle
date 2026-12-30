package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ConnectivityStatus
import com.example.R
import com.example.ui.theme.LocalPixelColors

@Composable
fun ConnectivityTogglesRow(
    connectivity: ConnectivityStatus,
    onBluetoothClick: () -> Unit,
    onWifiClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val btSubtitle = when {
        !connectivity.isBluetoothAvailable -> stringResource(R.string.toggle_state_unavailable)
        !connectivity.hasBluetoothPermission -> stringResource(R.string.toggle_state_permission)
        connectivity.isBluetoothEnabled -> stringResource(R.string.toggle_state_on)
        else -> stringResource(R.string.toggle_state_off)
    }

    val wifiSubtitle = when {
        !connectivity.isWifiAvailable -> stringResource(R.string.toggle_state_unavailable)
        connectivity.isWifiEnabled -> stringResource(R.string.toggle_state_on)
        else -> stringResource(R.string.toggle_state_off)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.section_connectivity),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, bottom = 2.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PixelQuickToggleTile(
                title = stringResource(R.string.toggle_bluetooth_title),
                subtitle = btSubtitle,
                icon = if (connectivity.isBluetoothEnabled) {
                    Icons.Rounded.Bluetooth
                } else {
                    Icons.Rounded.BluetoothDisabled
                },
                isActive = connectivity.isBluetoothEnabled,
                isWarning = connectivity.isBluetoothAvailable && !connectivity.hasBluetoothPermission,
                contentDesc = stringResource(R.string.toggle_bt_content_desc),
                testTag = "bluetooth_toggle_button",
                onClick = onBluetoothClick,
                modifier = Modifier.weight(1f),
            )

            PixelQuickToggleTile(
                title = stringResource(R.string.toggle_wifi_title),
                subtitle = wifiSubtitle,
                icon = if (connectivity.isWifiEnabled) {
                    Icons.Rounded.Wifi
                } else {
                    Icons.Rounded.WifiOff
                },
                isActive = connectivity.isWifiEnabled,
                isWarning = false,
                contentDesc = stringResource(R.string.toggle_wifi_content_desc),
                testTag = "wifi_toggle_button",
                onClick = onWifiClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PixelQuickToggleTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isActive: Boolean,
    isWarning: Boolean,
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
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "quick_tile_scale",
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            isWarning -> pixelColors.warningContainer
            isActive -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(220),
        label = "quick_tile_bg",
    )

    val iconBg by animateColorAsState(
        targetValue = when {
            isWarning -> pixelColors.warningAccent.copy(alpha = 0.2f)
            isActive -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceContainerLowest
        },
        animationSpec = tween(220),
        label = "quick_tile_icon_bg",
    )

    val iconTint by animateColorAsState(
        targetValue = when {
            isWarning -> pixelColors.warningAccent
            isActive -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(220),
        label = "quick_tile_icon_fg",
    )

    val textColor = when {
        isWarning -> pixelColors.onWarningContainer
        isActive -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    val iconCorner by animateDpAsState(
        targetValue = if (isActive) 14.dp else 22.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "quick_tile_icon_shape",
    )

    val tileShape = RoundedCornerShape(28.dp)
    Surface(
        modifier = modifier
            .scale(scale)
            .clip(tileShape)
            .semantics {
                role = Role.Switch
                contentDescription = contentDesc
            }
            .testTag(testTag)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
            ),
        shape = tileShape,
        color = containerColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(iconCorner))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
