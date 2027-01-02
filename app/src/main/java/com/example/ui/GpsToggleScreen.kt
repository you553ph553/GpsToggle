package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ApkInstallLaunchResult
import com.example.ClockAnalogHands
import com.example.ClockColorTheme
import com.example.ClockDigitalLayout
import com.example.ClockFace
import com.example.ClockShape
import com.example.ClockStyle
import com.example.ClockTimeFormat
import com.example.GpsToggleViewModel
import com.example.GpsUiEvent
import com.example.GpsUiState
import com.example.R
import com.example.UpdateCheckResult
import com.example.UpdateChecker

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
    var notificationPermissionRequested by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.notifyPendingUpdateIfAllowed()
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationPermissionRequested) {
            val isGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!isGranted) {
                notificationPermissionRequested = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    BackHandler(enabled = selectedTab != HomeTab.TOGGLES) {
        selectedTab = HomeTab.TOGGLES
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

    val openReleaseUrl: (String) -> Unit = { url ->
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
            viewModel.emitMessage(R.string.snackbar_update_link_unavailable)
        }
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

                is GpsUiEvent.ShowText -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = event.message,
                        duration = SnackbarDuration.Long,
                    )
                }

                is GpsUiEvent.InstallApk -> {
                    when (UpdateChecker.launchApkInstaller(context, event.apkFile)) {
                        ApkInstallLaunchResult.Launched -> Unit
                        ApkInstallLaunchResult.PermissionRequired -> {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(
                                message = context.getString(R.string.snackbar_install_permission_needed),
                                duration = SnackbarDuration.Long,
                            )
                        }
                        ApkInstallLaunchResult.Failed -> {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(
                                message = context.getString(R.string.snackbar_install_launch_failed),
                                duration = SnackbarDuration.Short,
                            )
                        }
                    }
                }

                is GpsUiEvent.OpenBrowser -> openReleaseUrl(event.url)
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

    val copyDiagnosticLog: () -> Unit = {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(
            ClipData.newPlainText(
                context.getString(R.string.diagnostic_card_title),
                uiState.diagnosticLog,
            )
        )
        viewModel.onDiagnosticCopied()
    }

    // Material You inspired soft tonal backdrop derived directly from the phone's theme.
    val backdropBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f),
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.background,
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .background(backdropBrush),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 680.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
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
                                    onRefreshClick = { viewModel.refreshStatus(notifyPermissionCheck = true) },
                                    onGpsClick = viewModel::onToggleClicked,
                                    onWifiClick = viewModel::onWifiClicked,
                                    onBluetoothClick = viewModel::onBluetoothClicked,
                                    onMobileDataClick = viewModel::onMobileDataClicked,
                                    onAuthorizeShizukuClick = viewModel::requestShizukuPermission,
                                    onRunDiagnosticClick = viewModel::runMobileDataDiagnostic,
                                    onCopyDiagnosticClick = copyDiagnosticLog,
                                    onInstallClick = viewModel::downloadAndInstallUpdate,
                                )

                                HomeTab.SETTINGS -> SettingsTabContent(
                                    uiState = uiState,
                                    onRefreshClick = { viewModel.refreshStatus(notifyPermissionCheck = true) },
                                    onZoomChange = viewModel::onTileZoomChanged,
                                    onWallpaperPicked = viewModel::onWallpaperPicked,
                                    onWallpaperRemove = viewModel::onWallpaperRemoved,
                                    onWallpaperDimChange = viewModel::onWallpaperDimChanged,
                                    onClockFaceChange = viewModel::onClockFaceChanged,
                                    onClockColorThemeChange = viewModel::onClockColorThemeChanged,
                                    onClockStyleChange = viewModel::onClockStyleChanged,
                                    onClockAnalogHandsChange = viewModel::onClockAnalogHandsChanged,
                                    onClockTimeFormatChange = viewModel::onClockTimeFormatChanged,
                                    onClockLayoutChange = viewModel::onClockDigitalLayoutChanged,
                                    onClockShapeChange = viewModel::onClockShapeChanged,
                                    onClockOpacityChange = viewModel::onClockOpacityChanged,
                                    onClockShowDateChange = viewModel::onClockShowDateChanged,
                                    onClockShowSecondsChange = viewModel::onClockShowSecondsChanged,
                                    onClockShowNumeralsChange = viewModel::onClockShowNumeralsChanged,
                                    onCopyCommand = copyCommand,
                                    onRecheckPermission = { viewModel.refreshStatus(notifyPermissionCheck = true) },
                                    onToggleCommandVisibility = viewModel::toggleCommandVisibilityWhenGranted,
                                    onCheckUpdatesClick = { viewModel.checkForUpdates(silent = false) },
                                    onInstallClick = viewModel::downloadAndInstallUpdate,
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
private fun TogglesTabContent(
    uiState: GpsUiState,
    onRefreshClick: () -> Unit,
    onGpsClick: () -> Unit,
    onWifiClick: () -> Unit,
    onBluetoothClick: () -> Unit,
    onMobileDataClick: () -> Unit,
    onAuthorizeShizukuClick: () -> Unit,
    onRunDiagnosticClick: () -> Unit,
    onCopyDiagnosticClick: () -> Unit,
    onInstallClick: (UpdateCheckResult.UpdateAvailable) -> Unit,
) {
    val showBanner = uiState.updateState is UpdateCheckResult.UpdateAvailable ||
        uiState.updateState is UpdateCheckResult.Downloading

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
            visible = showBanner,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            DiscreetUpdateBanner(
                updateState = uiState.updateState,
                onInstallClick = onInstallClick,
            )
        }

        ExpressiveTogglesGrid(
            uiState = uiState,
            zoom = uiState.appearance.tileZoom,
            onGpsClick = onGpsClick,
            onWifiClick = onWifiClick,
            onBluetoothClick = onBluetoothClick,
            onMobileDataClick = onMobileDataClick,
        )

        PixelShizukuCard(
            status = uiState.shizukuStatus,
            errorMessage = uiState.shizukuError,
            onAuthorizeClick = onAuthorizeShizukuClick,
        )

        PixelDiagnosticCard(
            diagnosticLog = uiState.diagnosticLog,
            isRunning = uiState.isDiagnosticRunning,
            onTestClick = onRunDiagnosticClick,
            onCopyClick = onCopyDiagnosticClick,
        )

        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun SettingsTabContent(
    uiState: GpsUiState,
    onRefreshClick: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onWallpaperPicked: (Uri) -> Unit,
    onWallpaperRemove: () -> Unit,
    onWallpaperDimChange: (Float) -> Unit,
    onClockFaceChange: (ClockFace) -> Unit,
    onClockColorThemeChange: (ClockColorTheme) -> Unit,
    onClockStyleChange: (ClockStyle) -> Unit,
    onClockAnalogHandsChange: (ClockAnalogHands) -> Unit,
    onClockTimeFormatChange: (ClockTimeFormat) -> Unit,
    onClockLayoutChange: (ClockDigitalLayout) -> Unit,
    onClockShapeChange: (ClockShape) -> Unit,
    onClockOpacityChange: (Float) -> Unit,
    onClockShowDateChange: (Boolean) -> Unit,
    onClockShowSecondsChange: (Boolean) -> Unit,
    onClockShowNumeralsChange: (Boolean) -> Unit,
    onCopyCommand: () -> Unit,
    onRecheckPermission: () -> Unit,
    onToggleCommandVisibility: () -> Unit,
    onCheckUpdatesClick: () -> Unit,
    onInstallClick: (UpdateCheckResult.UpdateAvailable) -> Unit,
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

        TileZoomCard(
            appearance = uiState.appearance,
            onZoomChange = onZoomChange,
        )

        WallpaperOptionsCard(
            appearance = uiState.appearance,
            onWallpaperPicked = onWallpaperPicked,
            onWallpaperRemove = onWallpaperRemove,
            onWallpaperDimChange = onWallpaperDimChange,
        )

        ClockOptionsCard(
            appearance = uiState.appearance,
            onClockFaceChange = onClockFaceChange,
            onClockColorThemeChange = onClockColorThemeChange,
            onClockStyleChange = onClockStyleChange,
            onClockAnalogHandsChange = onClockAnalogHandsChange,
            onClockTimeFormatChange = onClockTimeFormatChange,
            onClockLayoutChange = onClockLayoutChange,
            onClockShapeChange = onClockShapeChange,
            onClockOpacityChange = onClockOpacityChange,
            onClockShowDateChange = onClockShowDateChange,
            onClockShowSecondsChange = onClockShowSecondsChange,
            onClockShowNumeralsChange = onClockShowNumeralsChange,
        )

        PixelAdbCard(
            hasPermission = uiState.hasWriteSecureSettings,
            adbCommand = uiState.adbCommand,
            showCommandWhenGranted = uiState.showCommandWhenGranted,
            onCopyCommand = onCopyCommand,
            onRecheckPermission = onRecheckPermission,
            onToggleCommandVisibility = onToggleCommandVisibility,
        )

        PixelUpdatesCard(
            appVersionName = uiState.appVersionName,
            updateState = uiState.updateState,
            onCheckNowClick = onCheckUpdatesClick,
            onInstallClick = onInstallClick,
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
