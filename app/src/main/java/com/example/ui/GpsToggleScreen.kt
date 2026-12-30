package com.example.ui

import android.Manifest
import android.app.StatusBarManager
import android.bluetooth.BluetoothAdapter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.GpsTileService
import com.example.GpsToggleViewModel
import com.example.GpsUiEvent
import com.example.GpsUiState
import com.example.R
import com.example.UpdateCheckResult

enum class HomeTab {
    TOGGLES,
    SETTINGS,
}

@Composable
fun GpsToggleScreen(
    viewModel: GpsToggleViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by rememberSaveable { mutableStateOf(HomeTab.TOGGLES) }
    var showAutoSheet by remember { mutableStateOf(false) }
    var showUpdatesSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedTab != HomeTab.TOGGLES) {
        selectedTab = HomeTab.TOGGLES
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshStatus()
        if (granted) {
            viewModel.onBluetoothClicked()
        } else {
            viewModel.emitMessage(R.string.snackbar_bt_permission_denied)
        }
    }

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

                GpsUiEvent.RequestBluetoothPermission -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    }
                }

                is GpsUiEvent.OpenBluetoothSettings -> {
                    openBluetoothPanel(context, event.requestEnable) { msgRes ->
                        viewModel.emitMessage(msgRes)
                    }
                }

                GpsUiEvent.OpenWifiPanel -> {
                    openWifiPanel(context) { msgRes ->
                        viewModel.emitMessage(msgRes)
                    }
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
            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        } catch (_: Exception) {
            viewModel.emitMessage(R.string.snackbar_settings_unavailable)
        }
    }

    val openAndroidAutoSettings: () -> Unit = {
        try {
            val intent = Intent("com.google.android.gms.car.settings")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val fallback = context.packageManager
                    .getLaunchIntentForPackage("com.google.android.projection.gearhead")
                if (fallback != null) {
                    context.startActivity(fallback)
                } else {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            } catch (_: Exception) {
                viewModel.emitMessage(R.string.snackbar_auto_settings_unavailable)
            }
        }
    }

    val openReleaseUrl: (String) -> Unit = { url ->
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
            viewModel.emitMessage(R.string.snackbar_update_link_unavailable)
        }
    }

    val requestAddTile: () -> Unit = {
        requestAddQuickSettingsTile(context) { messageResId ->
            viewModel.emitMessage(messageResId)
        }
    }

    val canRequestAddTile = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 680.dp
        val heroButtonSize = if (useNavigationRail) 216.dp else (maxWidth * 0.48f).coerceIn(176.dp, 212.dp)

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = MaterialTheme.shapes.medium,
                        containerColor = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    )
                }
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        NavigationBarItem(
                            selected = selectedTab == HomeTab.TOGGLES,
                            onClick = { selectedTab = HomeTab.TOGGLES },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == HomeTab.TOGGLES) {
                                        Icons.Rounded.Tune
                                    } else {
                                        Icons.Outlined.Tune
                                    },
                                    contentDescription = stringResource(R.string.tab_toggles),
                                )
                            },
                            label = { Text(stringResource(R.string.tab_toggles)) },
                            modifier = Modifier.testTag("nav_tab_toggles"),
                        )
                        NavigationBarItem(
                            selected = selectedTab == HomeTab.SETTINGS,
                            onClick = { selectedTab = HomeTab.SETTINGS },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == HomeTab.SETTINGS) {
                                        Icons.Rounded.Settings
                                    } else {
                                        Icons.Outlined.Settings
                                    },
                                    contentDescription = stringResource(R.string.tab_settings),
                                )
                            },
                            label = { Text(stringResource(R.string.tab_settings)) },
                            modifier = Modifier.testTag("nav_tab_settings"),
                        )
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        NavigationRailItem(
                            selected = selectedTab == HomeTab.TOGGLES,
                            onClick = { selectedTab = HomeTab.TOGGLES },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == HomeTab.TOGGLES) {
                                        Icons.Rounded.Tune
                                    } else {
                                        Icons.Outlined.Tune
                                    },
                                    contentDescription = stringResource(R.string.tab_toggles),
                                )
                            },
                            label = { Text(stringResource(R.string.tab_toggles)) },
                            modifier = Modifier.testTag("nav_tab_toggles"),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        NavigationRailItem(
                            selected = selectedTab == HomeTab.SETTINGS,
                            onClick = { selectedTab = HomeTab.SETTINGS },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == HomeTab.SETTINGS) {
                                        Icons.Rounded.Settings
                                    } else {
                                        Icons.Outlined.Settings
                                    },
                                    contentDescription = stringResource(R.string.tab_settings),
                                )
                            },
                            label = { Text(stringResource(R.string.tab_settings)) },
                            modifier = Modifier.testTag("nav_tab_settings"),
                        )
                    }
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Crossfade(
                        targetState = selectedTab,
                        label = "home_tab_transition",
                    ) { tab ->
                        when (tab) {
                            HomeTab.TOGGLES -> TogglesTabContent(
                                uiState = uiState,
                                heroButtonSize = heroButtonSize,
                                onRefreshClick = { viewModel.refreshStatus(notifyPermissionCheck = true) },
                                onGpsToggleClick = viewModel::onToggleClicked,
                                onBluetoothClick = viewModel::onBluetoothClicked,
                                onWifiClick = viewModel::onWifiClicked,
                                onOpenRelease = openReleaseUrl,
                            )

                            HomeTab.SETTINGS -> SettingsTabContent(
                                uiState = uiState,
                                canRequestAddTile = canRequestAddTile,
                                onRefreshClick = { viewModel.refreshStatus(notifyPermissionCheck = true) },
                                onCopyCommand = copyCommand,
                                onRecheckPermission = { viewModel.refreshStatus(notifyPermissionCheck = true) },
                                onToggleCommandVisibility = viewModel::toggleCommandVisibilityWhenGranted,
                                onAddTileClick = requestAddTile,
                                onAndroidAutoClick = { showAutoSheet = true },
                                onOpenLocationSettingsClick = openLocationSettings,
                                onUpdatesClick = { showUpdatesSheet = true },
                                onOpenRelease = openReleaseUrl,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAutoSheet) {
        AndroidAutoSheet(
            onDismiss = { showAutoSheet = false },
            onOpenAndroidAutoSettings = {
                showAutoSheet = false
                openAndroidAutoSettings()
            },
        )
    }

    if (showUpdatesSheet) {
        UpdatesSheet(
            currentVersion = uiState.appVersionName,
            savedRepo = uiState.githubRepo,
            updateState = uiState.updateState,
            onDismiss = { showUpdatesSheet = false },
            onSaveRepo = viewModel::saveGithubRepoAndCheck,
            onCheckNow = { viewModel.checkForUpdates(silent = false) },
            onOpenRelease = { url ->
                showUpdatesSheet = false
                openReleaseUrl(url)
            },
        )
    }
}

@Composable
private fun TogglesTabContent(
    uiState: GpsUiState,
    heroButtonSize: Dp,
    onRefreshClick: () -> Unit,
    onGpsToggleClick: () -> Unit,
    onBluetoothClick: () -> Unit,
    onWifiClick: () -> Unit,
    onOpenRelease: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        PixelTopHeader(
            hasPermission = uiState.hasWriteSecureSettings,
            onRefreshClick = onRefreshClick,
        )

        AnimatedVisibility(
            visible = uiState.updateState is UpdateCheckResult.UpdateAvailable,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            val available = uiState.updateState as? UpdateCheckResult.UpdateAvailable
            if (available != null) {
                DiscreetUpdateBanner(
                    updateAvailable = available,
                    onOpenRelease = { onOpenRelease(available.releaseUrl) },
                )
            }
        }

        PixelHeroToggleCard(
            uiState = uiState,
            buttonDiameter = heroButtonSize,
            onToggleClicked = onGpsToggleClick,
        )

        ConnectivityTogglesRow(
            connectivity = uiState.connectivity,
            onBluetoothClick = onBluetoothClick,
            onWifiClick = onWifiClick,
        )

        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun SettingsTabContent(
    uiState: GpsUiState,
    canRequestAddTile: Boolean,
    onRefreshClick: () -> Unit,
    onCopyCommand: () -> Unit,
    onRecheckPermission: () -> Unit,
    onToggleCommandVisibility: () -> Unit,
    onAddTileClick: () -> Unit,
    onAndroidAutoClick: () -> Unit,
    onOpenLocationSettingsClick: () -> Unit,
    onUpdatesClick: () -> Unit,
    onOpenRelease: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        PixelTopHeader(
            hasPermission = uiState.hasWriteSecureSettings,
            onRefreshClick = onRefreshClick,
        )

        AnimatedVisibility(
            visible = uiState.updateState is UpdateCheckResult.UpdateAvailable,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            val available = uiState.updateState as? UpdateCheckResult.UpdateAvailable
            if (available != null) {
                DiscreetUpdateBanner(
                    updateAvailable = available,
                    onOpenRelease = { onOpenRelease(available.releaseUrl) },
                )
            }
        }

        PixelAdbCard(
            hasPermission = uiState.hasWriteSecureSettings,
            adbCommand = uiState.adbCommand,
            showCommandWhenGranted = uiState.showCommandWhenGranted,
            onCopyCommand = onCopyCommand,
            onRecheckPermission = onRecheckPermission,
            onToggleCommandVisibility = onToggleCommandVisibility,
        )

        PixelSettingsMenuGroup(
            canRequestAddTile = canRequestAddTile,
            appVersionName = uiState.appVersionName,
            updateState = uiState.updateState,
            onAddTileClick = onAddTileClick,
            onAndroidAutoClick = onAndroidAutoClick,
            onOpenLocationSettingsClick = onOpenLocationSettingsClick,
            onUpdatesClick = onUpdatesClick,
        )

        PixelFooter(
            packageName = uiState.packageName,
            versionName = uiState.appVersionName,
        )
    }
}

@Composable
private fun PixelFooter(
    packageName: String,
    versionName: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = stringResource(R.string.footer_package_label, packageName, versionName),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.footer_sdk_label, Build.VERSION.RELEASE, Build.VERSION.SDK_INT),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.56f),
            textAlign = TextAlign.Center,
        )
    }
}

private fun openBluetoothPanel(
    context: Context,
    requestEnable: Boolean,
    onMessage: (Int) -> Unit,
) {
    try {
        if (requestEnable) {
            context.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            onMessage(R.string.snackbar_bt_settings_fallback)
        } else {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            onMessage(R.string.snackbar_bt_settings_fallback)
        }
    } catch (_: SecurityException) {
        try {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            onMessage(R.string.snackbar_bt_settings_fallback)
        } catch (_: Exception) {
            onMessage(R.string.snackbar_settings_unavailable)
        }
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            onMessage(R.string.snackbar_bt_settings_fallback)
        } catch (_: Exception) {
            onMessage(R.string.snackbar_settings_unavailable)
        }
    }
}

private fun openWifiPanel(
    context: Context,
    onMessage: (Int) -> Unit,
) {
    try {
        context.startActivity(Intent(Settings.Panel.ACTION_WIFI))
        onMessage(R.string.snackbar_wifi_panel_fallback)
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            onMessage(R.string.snackbar_wifi_panel_fallback)
        } catch (_: Exception) {
            onMessage(R.string.snackbar_settings_unavailable)
        }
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
