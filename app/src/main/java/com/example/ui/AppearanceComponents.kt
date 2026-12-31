package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.AppearancePreferences
import com.example.AppearanceSettings
import com.example.ExpressiveButtonShape
import com.example.MorphingExpressiveShape
import com.example.R
import com.example.ui.theme.LocalPixelColors
import kotlin.math.roundToInt

/**
 * Material You appearance card offering live zoom scaling (80% - 150%) with a preview
 * of the 3 expressive Android Auto shapes (12-lobe cookie, 4-lobe clover, circle).
 */
@Composable
fun TileZoomCard(
    appearance: AppearanceSettings,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val zoomPercent = (appearance.tileZoom * 100f).roundToInt()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.section_appearance),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, bottom = 2.dp),
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Live preview showing the exact 3 Material You Expressive silhouettes.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(108.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(22.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val previewSize = (48f * appearance.tileZoom.coerceIn(0.8f, 1.3f)).dp
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ExpressivePreviewBadge(
                            icon = Icons.Outlined.LocationOn,
                            shapeKind = ExpressiveButtonShape.GPS_COOKIE_12,
                            active = true,
                            size = previewSize,
                        )
                        ExpressivePreviewBadge(
                            icon = Icons.Rounded.Wifi,
                            shapeKind = ExpressiveButtonShape.WIFI_CLOVER_4,
                            active = true,
                            size = previewSize,
                        )
                        ExpressivePreviewBadge(
                            icon = Icons.Rounded.Bluetooth,
                            shapeKind = ExpressiveButtonShape.BT_FLOWER_8,
                            active = false,
                            size = previewSize,
                        )
                    }
                }

                // Zoom slider (80% - 150%)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ZoomIn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.appearance_zoom_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.appearance_zoom_value, zoomPercent),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("zoom_value_label"),
                            )
                        }
                    }

                    Slider(
                        value = appearance.tileZoom,
                        onValueChange = onZoomChange,
                        valueRange = AppearancePreferences.MIN_ZOOM..AppearancePreferences.MAX_ZOOM,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tile_zoom_slider"),
                    )

                    Text(
                        text = stringResource(R.string.appearance_zoom_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpressivePreviewBadge(
    icon: ImageVector,
    shapeKind: ExpressiveButtonShape,
    active: Boolean,
    size: Dp,
) {
    val isDark = LocalPixelColors.current.isDark
    val morph = if (active) 1f else 0f
    val shape = remember(shapeKind, morph) { MorphingExpressiveShape(shapeKind, morph) }
    val bg = if (active) {
        if (isDark) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (active) {
        if (isDark) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(size * 0.42f),
        )
    }
}
