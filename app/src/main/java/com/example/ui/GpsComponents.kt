package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.UpdateCheckResult
import com.example.ui.theme.LocalPixelColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun PixelTopHeader(
    hasPermission: Boolean,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pixelColors = LocalPixelColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val badgeBg = if (hasPermission) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                pixelColors.warningContainer
            }
            val badgeFg = if (hasPermission) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                pixelColors.onWarningContainer
            }
            Surface(
                shape = CircleShape,
                color = badgeBg,
                modifier = Modifier.testTag("permission_status_badge"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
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

            FilledTonalIconButton(
                onClick = onRefreshClick,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier.testTag("refresh_status_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.action_refresh_desc),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun DiscreetUpdateBanner(
    updateAvailable: UpdateCheckResult.UpdateAvailable,
    onOpenRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("update_available_banner"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.tertiary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.update_banner_title, updateAvailable.versionTag),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    text = stringResource(R.string.update_banner_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onOpenRelease,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.testTag("update_banner_open_button"),
            ) {
                Text(stringResource(R.string.action_download))
            }
        }
    }
}

@Composable
fun PixelHeroToggleCard(
    uiState: GpsUiState,
    buttonDiameter: Dp,
    onToggleClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val isEnabled = uiState.isEnabled
    val hasPermission = uiState.hasWriteSecureSettings

    val cardBg by animateColorAsState(
        targetValue = if (isEnabled) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(durationMillis = 300),
        label = "pixel_hero_bg",
    )

    val cardFg by animateColorAsState(
        targetValue = if (isEnabled) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 260),
        label = "pixel_hero_fg",
    )

    val buttonBg by animateColorAsState(
        targetValue = if (isEnabled) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        animationSpec = tween(durationMillis = 260),
        label = "pixel_btn_bg",
    )

    val buttonFg by animateColorAsState(
        targetValue = if (isEnabled) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 260),
        label = "pixel_btn_fg",
    )

    // Material 3 Expressive morphing corner radius: soft circle when OFF, bold Pixel squircle when ON
    val cornerRadius by animateDpAsState(
        targetValue = if (isEnabled) 52.dp else buttonDiameter / 2f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "pixel_btn_morph",
    )

    val buttonScale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "pixel_btn_scale",
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pixel_pulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pixel_pulse_progress",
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

    val primaryColor = MaterialTheme.colorScheme.primary

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = cardBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(
                    if (isEnabled) R.string.status_location_on else R.string.status_location_off
                ),
                style = MaterialTheme.typography.headlineMedium,
                color = cardFg,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("location_status_label"),
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(
                    if (isEnabled) R.string.status_subtitle_on else R.string.status_subtitle_off
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = cardFg.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                shape = CircleShape,
                color = if (isEnabled) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.1f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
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
                        color = cardFg,
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelMedium,
                        color = cardFg.copy(alpha = 0.45f),
                    )
                    Text(
                        text = stringResource(modeHintRes),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = cardFg.copy(alpha = 0.85f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Box(
                modifier = Modifier.size(buttonDiameter + 56.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isEnabled) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val minR = size.minDimension * 0.36f
                        val maxR = size.minDimension * 0.49f
                        val currentR = minR + (maxR - minR) * pulseProgress
                        val alpha = (1f - pulseProgress) * 0.32f
                        drawCircle(
                            color = primaryColor.copy(alpha = alpha),
                            radius = currentR,
                            center = center,
                            style = Stroke(width = 3.dp.toPx()),
                        )
                    }
                }

                val morphShape = RoundedCornerShape(cornerRadius)
                Box(
                    modifier = Modifier
                        .scale(buttonScale)
                        .size(buttonDiameter)
                        .clip(morphShape)
                        .background(buttonBg)
                        .semantics {
                            role = Role.Switch
                            contentDescription = toggleDescription
                        }
                        .testTag("gps_toggle_button")
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(bounded = true, color = buttonFg),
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
                            imageVector = if (isEnabled) {
                                Icons.Rounded.LocationOn
                            } else {
                                Icons.Rounded.LocationOff
                            },
                            contentDescription = null,
                            tint = buttonFg,
                            modifier = Modifier.size(52.dp),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(if (isEnabled) R.string.toggle_on else R.string.toggle_off),
                            style = MaterialTheme.typography.displayMedium.copy(letterSpacing = 2.sp),
                            color = buttonFg,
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
                            color = buttonFg.copy(alpha = if (isEnabled) 0.88f else 0.68f),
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
}

@Composable
fun PixelAdbCard(
    hasPermission: Boolean,
    adbCommand: String,
    showCommandWhenGranted: Boolean,
    onCopyCommand: () -> Unit,
    onRecheckPermission: () -> Unit,
    onToggleCommandVisibility: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pixelColors = LocalPixelColors.current
    val containerColor = if (hasPermission) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        pixelColors.warningContainer
    }
    val accentColor = if (hasPermission) {
        MaterialTheme.colorScheme.primary
    } else {
        pixelColors.warningAccent
    }
    val textColor = if (hasPermission) {
        MaterialTheme.colorScheme.onSurface
    } else {
        pixelColors.onWarningContainer
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("adb_permission_card"),
        shape = RoundedCornerShape(28.dp),
        color = containerColor,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (hasPermission) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.WarningAmber
                        },
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (hasPermission) R.string.permission_card_title_ok
                            else R.string.permission_card_title_missing
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = textColor,
                    )
                    Text(
                        text = stringResource(
                            if (hasPermission) R.string.permission_card_desc_ok
                            else R.string.permission_card_desc_missing
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor.copy(alpha = 0.8f),
                    )
                }

                if (hasPermission) {
                    TextButton(
                        onClick = onToggleCommandVisibility,
                        modifier = Modifier.testTag("toggle_command_visibility_button"),
                    ) {
                        Text(
                            text = stringResource(
                                if (showCommandWhenGranted) R.string.permission_hide_command
                                else R.string.permission_show_command
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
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
            }

            AnimatedVisibility(
                visible = !hasPermission || showCommandWhenGranted,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = pixelColors.terminalBackground,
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
                                    tint = pixelColors.terminalText.copy(alpha = 0.85f),
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(R.string.adb_command_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.7f),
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
                                    color = pixelColors.terminalText,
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
                                    pixelColors.warningAccent
                                },
                                contentColor = if (hasPermission) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    if (pixelColors.isDark) Color(0xFF2E1900) else Color.White
                                },
                            ),
                            shape = CircleShape,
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
                                shape = CircleShape,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = textColor),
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
fun PixelSettingsMenuGroup(
    canRequestAddTile: Boolean,
    appVersionName: String,
    updateState: UpdateCheckResult,
    onAddTileClick: () -> Unit,
    onAndroidAutoClick: () -> Unit,
    onOpenLocationSettingsClick: () -> Unit,
    onUpdatesClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val updateSubtitle = when (updateState) {
        is UpdateCheckResult.Checking -> stringResource(R.string.menu_update_subtitle_checking)
        is UpdateCheckResult.UpToDate -> stringResource(R.string.menu_update_subtitle_uptodate, appVersionName)
        is UpdateCheckResult.UpdateAvailable -> stringResource(R.string.menu_update_subtitle_available, updateState.versionTag)
        else -> stringResource(R.string.menu_update_subtitle_default, appVersionName)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.section_shortcuts),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, bottom = 2.dp),
        )

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            PixelGroupedRow(
                icon = Icons.Rounded.Tune,
                iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                title = stringResource(R.string.menu_tile_title),
                subtitle = stringResource(
                    if (canRequestAddTile) R.string.menu_tile_desc_modern
                    else R.string.menu_tile_desc_legacy
                ),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                onClick = if (canRequestAddTile) onAddTileClick else null,
                trailing = if (canRequestAddTile) {
                    {
                        FilledTonalButton(
                            onClick = onAddTileClick,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("add_tile_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.action_add_tile),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                } else {
                    null
                },
            )

            PixelGroupedRow(
                icon = Icons.Rounded.DirectionsCar,
                iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                title = stringResource(R.string.menu_auto_title),
                subtitle = stringResource(R.string.menu_auto_desc),
                shape = RoundedCornerShape(6.dp),
                onClick = onAndroidAutoClick,
                modifier = Modifier.testTag("android_auto_menu_row"),
            )

            PixelGroupedRow(
                icon = Icons.Rounded.Settings,
                iconContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                title = stringResource(R.string.menu_settings_title),
                subtitle = stringResource(R.string.menu_settings_desc),
                shape = RoundedCornerShape(6.dp),
                onClick = onOpenLocationSettingsClick,
                modifier = Modifier.testTag("open_settings_button"),
            )

            PixelGroupedRow(
                icon = Icons.Rounded.SystemUpdate,
                iconContainerColor = if (updateState is UpdateCheckResult.UpdateAvailable) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                iconTint = if (updateState is UpdateCheckResult.UpdateAvailable) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                title = stringResource(R.string.menu_update_title),
                subtitle = updateSubtitle,
                shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                onClick = onUpdatesClick,
                modifier = Modifier.testTag("updates_menu_row"),
            )
        }
    }
}

@Composable
private fun PixelGroupedRow(
    icon: ImageVector,
    iconContainerColor: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    shape: Shape,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            ),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            when {
                trailing != null -> trailing()
                onClick != null -> Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
