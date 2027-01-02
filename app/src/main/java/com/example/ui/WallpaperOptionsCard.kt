package com.example.ui

import android.content.ActivityNotFoundException
import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.AppearancePreferences
import com.example.AppearanceSettings
import com.example.R
import com.example.WallpaperStorage
import kotlin.math.roundToInt

@Composable
fun WallpaperOptionsCard(
    appearance: AppearanceSettings,
    onWallpaperPicked: (Uri) -> Unit,
    onWallpaperRemove: () -> Unit,
    onWallpaperDimChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onWallpaperError: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onWallpaperPicked(uri)
        }
    }
    val fallbackPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            onWallpaperPicked(uri)
        }
    }
    val launchImagePicker: () -> Unit = {
        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        try {
            pickerLauncher.launch(request)
        } catch (_: ActivityNotFoundException) {
            try {
                fallbackPickerLauncher.launch("image/*")
            } catch (_: Throwable) {
                onWallpaperError?.invoke(context.getString(R.string.snackbar_wallpaper_failed))
            }
        } catch (_: SecurityException) {
            try {
                fallbackPickerLauncher.launch("image/*")
            } catch (_: Throwable) {
                onWallpaperError?.invoke(context.getString(R.string.snackbar_wallpaper_failed))
            }
        } catch (_: IllegalStateException) {
            try {
                fallbackPickerLauncher.launch("image/*")
            } catch (_: Throwable) {
                onWallpaperError?.invoke(context.getString(R.string.snackbar_wallpaper_failed))
            }
        }
    }

    val wallpaperBitmap = remember(context, appearance.wallpaperVersion) {
        if (appearance.wallpaperVersion > 0L) {
            WallpaperStorage.loadCachedBitmap(context, appearance.wallpaperVersion)
        } else {
            null
        }
    }
    val hasWallpaper = wallpaperBitmap != null

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.section_wallpaper),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, bottom = 2.dp),
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wallpaper_options_card"),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(128.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(20.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (wallpaperBitmap != null) {
                        Image(
                            bitmap = wallpaperBitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.wallpaper_preview_desc),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = appearance.wallpaperDim)),
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Wallpaper,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = stringResource(R.string.wallpaper_card_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(
                        if (hasWallpaper) R.string.wallpaper_card_desc_active
                        else R.string.wallpaper_card_desc_empty,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = launchImagePicker,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("wallpaper_choose_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (hasWallpaper) R.string.wallpaper_action_change
                                else R.string.wallpaper_action_choose,
                            ),
                        )
                    }

                    if (hasWallpaper) {
                        FilledTonalButton(
                            onClick = onWallpaperRemove,
                            modifier = Modifier.testTag("wallpaper_remove_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.wallpaper_action_remove))
                        }
                    }
                }

                if (hasWallpaper) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.wallpaper_dim_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(
                                    R.string.wallpaper_dim_value,
                                    (appearance.wallpaperDim * 100f).roundToInt(),
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = appearance.wallpaperDim,
                            onValueChange = onWallpaperDimChange,
                            valueRange = AppearancePreferences.MIN_WALLPAPER_DIM..AppearancePreferences.MAX_WALLPAPER_DIM,
                            modifier = Modifier.testTag("wallpaper_dim_slider"),
                        )
                    }
                }
            }
        }
    }
}
