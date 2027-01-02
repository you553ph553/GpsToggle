package com.example

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class GpsUiState(
    val mode: Int = LocationController.LOCATION_MODE_OFF,
    val isEnabled: Boolean = false,
    val hasWriteSecureSettings: Boolean = false,
    val packageName: String = "",
    val adbCommand: String = "",
    val showCommandWhenGranted: Boolean = false,
    val connectivity: ConnectivityStatus = ConnectivityStatus(),
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_RUNNING,
    val shizukuError: String? = null,
    val isMobileDataBusy: Boolean = false,
    val diagnosticLog: String = "",
    val isDiagnosticRunning: Boolean = false,
    val appearance: AppearanceSettings = AppearanceSettings(),
    val appVersionName: String = BuildConfig.VERSION_NAME,
    val updateState: UpdateCheckResult = UpdateCheckResult.Idle,
)

sealed interface GpsUiEvent {
    data class ShowMessage(val textResId: Int, val formatArg: String? = null) : GpsUiEvent
    data class ShowText(val message: String) : GpsUiEvent
    data class InstallApk(val apkFile: File) : GpsUiEvent
    data class OpenBrowser(val url: String) : GpsUiEvent
}

class GpsToggleViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _uiState = MutableStateFlow(readInitialUiState())
    val uiState: StateFlow<GpsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<GpsUiEvent>(extraBufferCapacity = 6)
    val events: SharedFlow<GpsUiEvent> = _events.asSharedFlow()

    private val locationObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            refreshStatus()
        }
    }

    private val stateChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshStatus()
        }
    }

    private var observersRegistered = false

    init {
        registerSystemObservers()
        observeAppearanceSettings()
        observeShizukuState()
        // Silent background check on startup (shows nothing if up to date, offline, or unconfigured).
        checkForUpdates(silent = true)
    }

    private fun observeAppearanceSettings() {
        viewModelScope.launch {
            AppearancePreferences.settingsFlow(appContext).collectLatest { settings ->
                _uiState.update { it.copy(appearance = settings) }
            }
        }
    }

    private fun observeShizukuState() {
        viewModelScope.launch {
            ShizukuManager.status.collectLatest { shizukuStatus ->
                _uiState.update { it.copy(shizukuStatus = shizukuStatus) }
            }
        }
        viewModelScope.launch {
            ShizukuManager.lastError.collectLatest { shizukuError ->
                _uiState.update { it.copy(shizukuError = shizukuError) }
            }
        }
        viewModelScope.launch {
            ConnectivityController.mobileDataRefreshTick.collectLatest {
                refreshStatus()
            }
        }
    }

    fun onTileZoomChanged(zoom: Float) {
        AppearancePreferences.setTileZoom(appContext, zoom)
    }

    fun onClockStyleChanged(style: ClockStyle) {
        AppearancePreferences.setClockStyle(appContext, style)
    }

    fun onClockFaceChanged(face: ClockFace) {
        AppearancePreferences.setClockFace(appContext, face)
    }

    fun onClockColorThemeChanged(theme: ClockColorTheme) {
        AppearancePreferences.setClockColorTheme(appContext, theme)
    }

    fun onClockAnalogHandsChanged(hands: ClockAnalogHands) {
        AppearancePreferences.setClockAnalogHands(appContext, hands)
    }

    fun onClockTimeFormatChanged(format: ClockTimeFormat) {
        AppearancePreferences.setClockTimeFormat(appContext, format)
    }

    fun onClockDigitalLayoutChanged(layout: ClockDigitalLayout) {
        AppearancePreferences.setClockDigitalLayout(appContext, layout)
    }

    fun onClockShapeChanged(shape: ClockShape) {
        AppearancePreferences.setClockShape(appContext, shape)
    }

    fun onClockOpacityChanged(opacity: Float) {
        AppearancePreferences.setClockOpacity(appContext, opacity)
    }

    fun onClockShowDateChanged(showDate: Boolean) {
        AppearancePreferences.setClockShowDate(appContext, showDate)
    }

    fun onClockShowSecondsChanged(showSeconds: Boolean) {
        AppearancePreferences.setClockShowSeconds(appContext, showSeconds)
    }

    fun onClockShowNumeralsChanged(showNumerals: Boolean) {
        AppearancePreferences.setClockShowNumerals(appContext, showNumerals)
    }

    fun onWallpaperPicked(uri: Uri) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                WallpaperStorage.saveWallpaperFromUri(appContext, uri)
            }
            if (saved) {
                AppearancePreferences.bumpWallpaperVersion(appContext, hasWallpaper = true)
                _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_wallpaper_updated))
            } else {
                _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_wallpaper_failed))
            }
        }
    }

    fun onWallpaperRemoved() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                WallpaperStorage.deleteWallpaper(appContext)
            }
            AppearancePreferences.bumpWallpaperVersion(appContext, hasWallpaper = false)
            _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_wallpaper_removed))
        }
    }

    fun onWallpaperDimChanged(dim: Float) {
        AppearancePreferences.setWallpaperDim(appContext, dim)
    }

    fun refreshStatus(notifyPermissionCheck: Boolean = false) {
        val status = LocationController.readStatus(appContext)
        val connectivity = ConnectivityController.readStatus(appContext)
        val shizukuStatus = ShizukuManager.refreshStatus()
        _uiState.update { current ->
            current.copy(
                mode = status.mode,
                isEnabled = status.isEnabled,
                hasWriteSecureSettings = status.hasWriteSecureSettings,
                packageName = status.packageName,
                adbCommand = status.adbCommand,
                connectivity = connectivity,
                shizukuStatus = shizukuStatus,
                shizukuError = ShizukuManager.lastError.value,
            )
        }
        LocationController.requestTileUpdate(appContext)

        if (notifyPermissionCheck) {
            val messageRes = if (status.hasWriteSecureSettings) {
                R.string.snackbar_permission_granted
            } else {
                R.string.snackbar_permission_still_missing
            }
            _events.tryEmit(GpsUiEvent.ShowMessage(messageRes))
        }
    }

    fun onToggleClicked() {
        val result = LocationController.toggleLocation(appContext)
        refreshStatus()

        when (result) {
            is ToggleResult.Success -> {
                val res = if (result.isEnabled) {
                    R.string.snackbar_gps_enabled
                } else {
                    R.string.snackbar_gps_disabled
                }
                _events.tryEmit(GpsUiEvent.ShowMessage(res))
            }

            is ToggleResult.PermissionMissing -> {
                _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_permission_still_missing))
            }

            is ToggleResult.Error -> {
                _events.tryEmit(
                    GpsUiEvent.ShowMessage(
                        textResId = R.string.snackbar_toggle_failed,
                        formatArg = result.message,
                    )
                )
            }
        }
    }

    fun onBluetoothClicked() {
        val result = ConnectivityController.toggleBluetooth(appContext)
        refreshStatus()

        when (result) {
            is SystemToggleResult.Success -> {
                scheduleRealStateSync()
                val res = if (result.requestedEnabled) {
                    R.string.snackbar_bt_enabling
                } else {
                    R.string.snackbar_bt_disabling
                }
                _events.tryEmit(GpsUiEvent.ShowMessage(res))
            }

            SystemToggleResult.Failed -> {
                _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_bt_failed))
            }

            SystemToggleResult.Unavailable -> {
                _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_bt_unavailable))
            }
        }
    }

    fun onWifiClicked() {
        val result = ConnectivityController.toggleWifi(appContext)
        refreshStatus()

        when (result) {
            is SystemToggleResult.Success -> {
                scheduleRealStateSync()
                val res = if (result.requestedEnabled) {
                    R.string.snackbar_wifi_enabling
                } else {
                    R.string.snackbar_wifi_disabling
                }
                _events.tryEmit(GpsUiEvent.ShowMessage(res))
            }

            SystemToggleResult.Failed -> {
                _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_wifi_failed))
            }

            SystemToggleResult.Unavailable -> {
                _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_wifi_unavailable))
            }
        }
    }

    fun requestShizukuPermission() {
        val error = ShizukuManager.requestPermission()
        refreshStatus()
        if (error != null) {
            _events.tryEmit(GpsUiEvent.ShowText(error))
        }
    }

    fun onMobileDataClicked() {
        if (_uiState.value.isMobileDataBusy) return
        _uiState.update { it.copy(isMobileDataBusy = true) }
        viewModelScope.launch {
            try {
                val result = ConnectivityController.toggleMobileDataViaShizuku(appContext)
                refreshStatus()
                when (result) {
                    is MobileDataToggleResult.Success -> {
                        val res = if (result.isEnabled) {
                            R.string.snackbar_data_enabled
                        } else {
                            R.string.snackbar_data_disabled
                        }
                        _events.tryEmit(GpsUiEvent.ShowMessage(res))
                    }

                    is MobileDataToggleResult.Error -> {
                        _events.tryEmit(GpsUiEvent.ShowText(result.message))
                    }
                }
            } finally {
                _uiState.update { it.copy(isMobileDataBusy = false) }
            }
        }
    }

    private fun scheduleRealStateSync() {
        viewModelScope.launch {
            delay(650)
            refreshStatus()
            delay(1200)
            refreshStatus()
        }
    }

    fun toggleCommandVisibilityWhenGranted() {
        _uiState.update { it.copy(showCommandWhenGranted = !it.showCommandWhenGranted) }
    }

    fun onCommandCopied() {
        _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_command_copied))
    }

    fun onDiagnosticCopied() {
        _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_diagnostic_copied))
    }

    fun runMobileDataDiagnostic() {
        if (_uiState.value.isDiagnosticRunning) return
        _uiState.update { it.copy(isDiagnosticRunning = true, diagnosticLog = "") }
        viewModelScope.launch {
            try {
                val finalLog = MobileDataDiagnostic.run(appContext) { partialLog ->
                    _uiState.update { it.copy(diagnosticLog = partialLog) }
                }
                _uiState.update { it.copy(diagnosticLog = finalLog) }
                refreshStatus()
            } finally {
                _uiState.update { it.copy(isDiagnosticRunning = false) }
            }
        }
    }

    fun emitMessage(textResId: Int) {
        _events.tryEmit(GpsUiEvent.ShowMessage(textResId))
    }

    fun checkForUpdates(silent: Boolean = false) {
        if (_uiState.value.updateState is UpdateCheckResult.Downloading) return
        _uiState.update { it.copy(updateState = UpdateCheckResult.Checking) }
        viewModelScope.launch {
            val result = UpdateChecker.checkLatestRelease(
                currentVersionName = _uiState.value.appVersionName,
            )
            _uiState.update { it.copy(updateState = result) }

            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    UpdateNotificationManager.maybeNotifyNewVersion(
                        context = appContext,
                        available = result,
                        currentVersionName = _uiState.value.appVersionName,
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    UpdateNotificationManager.cancelUpdateNotification(appContext)
                }
                else -> Unit
            }

            if (!silent) {
                when (result) {
                    is UpdateCheckResult.UpToDate -> {
                        _events.tryEmit(
                            GpsUiEvent.ShowMessage(
                                R.string.snackbar_up_to_date,
                                _uiState.value.appVersionName,
                            )
                        )
                    }
                    is UpdateCheckResult.Failed -> {
                        _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_update_check_failed))
                    }
                    else -> Unit
                }
            }
        }
    }

    fun notifyPendingUpdateIfAllowed() {
        val available = _uiState.value.updateState as? UpdateCheckResult.UpdateAvailable ?: return
        UpdateNotificationManager.maybeNotifyNewVersion(
            context = appContext,
            available = available,
            currentVersionName = _uiState.value.appVersionName,
        )
    }

    fun startUpdateFromNotification(available: UpdateCheckResult.UpdateAvailable) {
        if (!UpdateChecker.isNewerVersion(available.versionTag, _uiState.value.appVersionName)) {
            UpdateNotificationManager.cancelUpdateNotification(appContext)
            _events.tryEmit(
                GpsUiEvent.ShowMessage(
                    R.string.update_notification_already_current,
                    _uiState.value.appVersionName,
                )
            )
            return
        }
        if (_uiState.value.updateState is UpdateCheckResult.Downloading) return
        _uiState.update { it.copy(updateState = available) }
        downloadAndInstallUpdate(available)
    }

    fun downloadAndInstallUpdate(available: UpdateCheckResult.UpdateAvailable) {
        if (_uiState.value.updateState is UpdateCheckResult.Downloading) return
        UpdateNotificationManager.cancelUpdateNotification(appContext)

        val apkUrl = available.apkDownloadUrl
        if (apkUrl.isNullOrBlank()) {
            _events.tryEmit(GpsUiEvent.OpenBrowser(available.releaseUrl))
            return
        }

        _uiState.update {
            it.copy(
                updateState = UpdateCheckResult.Downloading(
                    versionTag = available.versionTag,
                    progress = 0f,
                    releaseUrl = available.releaseUrl,
                    apkDownloadUrl = apkUrl,
                )
            )
        }
        UpdateNotificationManager.showDownloadingNotification(appContext, available.versionTag, 0f)

        viewModelScope.launch {
            var lastNotifiedPercent = -1
            val apkFile = try {
                UpdateChecker.downloadApk(
                    context = appContext,
                    apkUrl = apkUrl,
                    onProgress = { progress ->
                        _uiState.update { current ->
                            val state = current.updateState
                            if (state is UpdateCheckResult.Downloading) {
                                current.copy(updateState = state.copy(progress = progress))
                            } else {
                                current
                            }
                        }
                        val percent = (progress * 100f).toInt().coerceIn(0, 100)
                        if (percent != lastNotifiedPercent) {
                            lastNotifiedPercent = percent
                            UpdateNotificationManager.showDownloadingNotification(
                                context = appContext,
                                versionTag = available.versionTag,
                                progress = progress,
                            )
                        }
                    },
                )
            } finally {
                UpdateNotificationManager.cancelDownloadingNotification(appContext)
            }

            _uiState.update { it.copy(updateState = available) }

            if (apkFile != null) {
                _events.tryEmit(GpsUiEvent.InstallApk(apkFile))
            } else {
                _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_update_download_failed))
            }
        }
    }

    private fun readInitialUiState(): GpsUiState {
        val status = LocationController.readStatus(appContext)
        return GpsUiState(
            mode = status.mode,
            isEnabled = status.isEnabled,
            hasWriteSecureSettings = status.hasWriteSecureSettings,
            packageName = status.packageName,
            adbCommand = status.adbCommand,
            connectivity = ConnectivityController.readStatus(appContext),
            shizukuStatus = ShizukuManager.refreshStatus(),
            shizukuError = ShizukuManager.lastError.value,
            appearance = AppearancePreferences.getCurrentSettings(appContext),
            appVersionName = BuildConfig.VERSION_NAME,
        )
    }

    private fun registerSystemObservers() {
        if (observersRegistered) return
        try {
            appContext.contentResolver.registerContentObserver(
                LocationController.locationModeUri(),
                false,
                locationObserver,
            )
            val filter = IntentFilter().apply {
                addAction(LocationManager.MODE_CHANGED_ACTION)
                addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            }
            appContext.registerReceiver(stateChangedReceiver, filter)
            observersRegistered = true
        } catch (_: Exception) {
            // Do not crash if observer registration is restricted in a test environment.
        }
    }

    override fun onCleared() {
        if (observersRegistered) {
            try {
                appContext.contentResolver.unregisterContentObserver(locationObserver)
            } catch (_: Exception) {
            }
            try {
                appContext.unregisterReceiver(stateChangedReceiver)
            } catch (_: Exception) {
            }
            observersRegistered = false
        }
        super.onCleared()
    }
}
