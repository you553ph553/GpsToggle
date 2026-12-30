package com.example.ui

import android.app.StatusBarManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.GpsTileService
import com.example.GpsToggleViewModel
import com.example.GpsUiEvent
import com.example.R
import com.example.ui.theme.LocalGpsColors

@Composable
fun GpsToggleScreen(
    viewModel: GpsToggleViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val gpsColors = LocalGpsColors.current

    // Refresh state whenever returning to foreground (e.g., after running ADB or changing system settings).
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is GpsUiEvent.ShowMessage -> {
                    val message = if (event.formatArg != null) {
                        context.getString(event.textResId, event.formatArg)
                    } else {
                        context.getString(event.textResId)
                    }
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = message,
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
    }

    val copyCommand: () -> Unit = {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(
            ClipData.newPlainText(
                context.getString(R.string.adb_command_label),
                uiState.adbCommand,
            )
        )
        viewModel.onCommandCopied()
    }

    val openLocationSettings: () -> Unit = {
        try {
            val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            context.startActivity(intent)
        } catch (_: Exception) {
            viewModel.emitMessage(R.string.snackbar_settings_unavailable)
        }
    }

    val requestAddTile: () -> Unit = {
        requestAddQuickSettingsTile(context) { messageResId ->
            viewModel.emitMessage(messageResId)
        }
    }

    val canRequestAddTile = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val backgroundBrush = Brush.verticalGradient(
        colors = if (uiState.isEnabled) {
            listOf(
                gpsColors.activeContainer.copy(alpha = if (gpsColors.isDark) 0.55f else 0.72f),
                MaterialTheme.colorScheme.background,
                MaterialTheme.colorScheme.background,
            )
        } else {
            listOf(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (gpsColors.isDark) 0.25f else 0.4f),
                MaterialTheme.colorScheme.background,
                MaterialTheme.colorScheme.background,
            )
        },
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.onBackground,
                    contentColor = MaterialTheme.colorScheme.background,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
                .padding(innerPadding),
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                val isWideLayout = maxWidth >= 680.dp
                val heroButtonSize = if (isWideLayout) 224.dp else (maxWidth * 0.52f).coerceIn(184.dp, 224.dp)

                if (isWideLayout) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 1040.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 28.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        GpsTopBar(
                            hasPermission = uiState.hasWriteSecureSettings,
                            onRefreshClick = { viewModel.refreshStatus(notifyPermissionCheck = true) },
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GpsHeroSection(
                                uiState = uiState,
                                buttonDiameter = heroButtonSize,
                                onToggleClicked = viewModel::onToggleClicked,
                                modifier = Modifier.weight(1f),
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                AdbPermissionCard(
                                    hasPermission = uiState.hasWriteSecureSettings,
                                    adbCommand = uiState.adbCommand,
                                    showCommandWhenGranted = uiState.showCommandWhenGranted,
                                    onCopyCommand = copyCommand,
                                    onRecheckPermission = {
                                        viewModel.refreshStatus(notifyPermissionCheck = true)
                                    },
                                    onToggleCommandVisibility = viewModel::toggleCommandVisibilityWhenGranted,
                                )

                                QuickSettingsTileCard(
                                    canRequestAddTile = canRequestAddTile,
                                    onAddTileClick = requestAddTile,
                                    onOpenSettingsClick = openLocationSettings,
                                )
                            }
                        }

                        GpsFooter(packageName = uiState.packageName)
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 560.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        GpsTopBar(
                            hasPermission = uiState.hasWriteSecureSettings,
                            onRefreshClick = { viewModel.refreshStatus(notifyPermissionCheck = true) },
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        GpsHeroSection(
                            uiState = uiState,
                            buttonDiameter = heroButtonSize,
                            onToggleClicked = viewModel::onToggleClicked,
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        AdbPermissionCard(
                            hasPermission = uiState.hasWriteSecureSettings,
                            adbCommand = uiState.adbCommand,
                            showCommandWhenGranted = uiState.showCommandWhenGranted,
                            onCopyCommand = copyCommand,
                            onRecheckPermission = {
                                viewModel.refreshStatus(notifyPermissionCheck = true)
                            },
                            onToggleCommandVisibility = viewModel::toggleCommandVisibilityWhenGranted,
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        QuickSettingsTileCard(
                            canRequestAddTile = canRequestAddTile,
                            onAddTileClick = requestAddTile,
                            onOpenSettingsClick = openLocationSettings,
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        GpsFooter(packageName = uiState.packageName)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun GpsFooter(packageName: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = stringResource(R.string.footer_package_label, packageName),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.footer_sdk_label, Build.VERSION.RELEASE, Build.VERSION.SDK_INT),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            textAlign = TextAlign.Center,
        )
    }
}

private fun requestAddQuickSettingsTile(
    context: Context,
    onResult: (Int) -> Unit,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        onResult(R.string.snackbar_tile_not_added)
        return
    }
    try {
        val statusBarManager = context.getSystemService(StatusBarManager::class.java)
        if (statusBarManager == null) {
            onResult(R.string.snackbar_tile_not_added)
            return
        }
        statusBarManager.requestAddTileService(
            ComponentName(context, GpsTileService::class.java),
            context.getString(R.string.tile_label),
            Icon.createWithResource(context, R.drawable.ic_gps_tile_on),
            context.mainExecutor,
        ) { resultCode ->
            val msgRes = when (resultCode) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> R.string.snackbar_tile_added
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> R.string.snackbar_tile_already_added
                else -> R.string.snackbar_tile_not_added
            }
            onResult(msgRes)
        }
    } catch (_: Exception) {
        onResult(R.string.snackbar_tile_not_added)
    }
}
