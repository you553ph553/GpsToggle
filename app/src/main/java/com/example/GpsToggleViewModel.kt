package com.example

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GpsUiState(
    val mode: Int = LocationController.LOCATION_MODE_OFF,
    val isEnabled: Boolean = false,
    val hasWriteSecureSettings: Boolean = false,
    val packageName: String = "",
    val adbCommand: String = "",
    val showCommandWhenGranted: Boolean = false,
    val connectivity: ConnectivityStatus = ConnectivityStatus(),
    val appVersionName: String = BuildConfig.VERSION_NAME,
    val githubRepo: String = "",
    val updateState: UpdateCheckResult = UpdateCheckResult.Idle,
)

sealed interface GpsUiEvent {
    data class ShowMessage(val textResId: Int, val formatArg: String? = null) : GpsUiEvent
    data object RequestBluetoothPermission : GpsUiEvent
    data class OpenBluetoothSettings(val requestEnable: Boolean) : GpsUiEvent
    data object OpenWifiPanel : GpsUiEvent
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
        // Silent background check on startup (shows nothing if up to date, offline, or unconfigured).
        checkForUpdates(silent = true)
    }

    fun refreshStatus(notifyPermissionCheck: Boolean = false) {
        val status = LocationController.readStatus(appContext)
        val connectivity = ConnectivityController.readStatus(appContext)
        _uiState.update { current ->
            current.copy(
                mode = status.mode,
                isEnabled = status.isEnabled,
                hasWriteSecureSettings = status.hasWriteSecureSettings,
                packageName = status.packageName,
                adbCommand = status.adbCommand,
                connectivity = connectivity,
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
        val current = ConnectivityController.readStatus(appContext)
        val wantEnable = !current.isBluetoothEnabled

        when (val result = ConnectivityController.toggleBluetooth(appContext)) {
            is SystemToggleResult.Success -> {
                refreshStatus()
                val res = if (result.enabled) {
                    R.string.snackbar_bt_enabled
                } else {
                    R.string.snackbar_bt_disabled
                }
                _events.tryEmit(GpsUiEvent.ShowMessage(res))
            }

            SystemToggleResult.PermissionRequired -> {
                _events.tryEmit(GpsUiEvent.RequestBluetoothPermission)
            }

            SystemToggleResult.OpenPanelRequired -> {
                _events.tryEmit(GpsUiEvent.OpenBluetoothSettings(requestEnable = wantEnable))
            }

            SystemToggleResult.Unavailable -> {
                _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_bt_unavailable))
            }

            is SystemToggleResult.Error -> {
                _events.tryEmit(
                    GpsUiEvent.ShowMessage(R.string.snackbar_toggle_failed, result.message)
                )
            }
        }
    }

    fun onWifiClicked() {
        when (val result = ConnectivityController.toggleWifi(appContext)) {
            is SystemToggleResult.Success -> {
                refreshStatus()
                val res = if (result.enabled) {
                    R.string.snackbar_wifi_enabled
                } else {
                    R.string.snackbar_wifi_disabled
                }
                _events.tryEmit(GpsUiEvent.ShowMessage(res))
            }

            SystemToggleResult.OpenPanelRequired,
            SystemToggleResult.PermissionRequired -> {
                _events.tryEmit(GpsUiEvent.OpenWifiPanel)
            }

            SystemToggleResult.Unavailable -> {
                _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_wifi_unavailable))
            }

            is SystemToggleResult.Error -> {
                _events.tryEmit(GpsUiEvent.OpenWifiPanel)
            }
        }
    }

    fun toggleCommandVisibilityWhenGranted() {
        _uiState.update { it.copy(showCommandWhenGranted = !it.showCommandWhenGranted) }
    }

    fun onCommandCopied() {
        _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_command_copied))
    }

    fun emitMessage(textResId: Int) {
        _events.tryEmit(GpsUiEvent.ShowMessage(textResId))
    }

    fun saveGithubRepoAndCheck(rawRepo: String): Boolean {
        val trimmed = rawRepo.trim()
        if (trimmed.isNotEmpty() && !UpdateChecker.isValidRepoSlug(trimmed)) {
            _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_repo_invalid))
            return false
        }
        UpdateChecker.saveRepo(appContext, trimmed)
        _uiState.update {
            it.copy(
                githubRepo = trimmed,
                updateState = if (trimmed.isEmpty()) UpdateCheckResult.Idle else it.updateState,
            )
        }
        if (trimmed.isNotEmpty()) {
            _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_repo_saved))
            checkForUpdates(silent = false)
        }
        return true
    }

    fun checkForUpdates(silent: Boolean = false) {
        val repo = _uiState.value.githubRepo
        if (repo.isEmpty() || !UpdateChecker.isValidRepoSlug(repo)) {
            if (!silent) {
                _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_repo_invalid))
            }
            return
        }

        _uiState.update { it.copy(updateState = UpdateCheckResult.Checking) }
        viewModelScope.launch {
            val result = UpdateChecker.checkLatestRelease(
                repoSlug = repo,
                currentVersionName = _uiState.value.appVersionName,
            )
            _uiState.update { it.copy(updateState = result) }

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

    private fun readInitialUiState(): GpsUiState {
        val status = LocationController.readStatus(appContext)
        return GpsUiState(
            mode = status.mode,
            isEnabled = status.isEnabled,
            hasWriteSecureSettings = status.hasWriteSecureSettings,
            packageName = status.packageName,
            adbCommand = status.adbCommand,
            connectivity = ConnectivityController.readStatus(appContext),
            appVersionName = BuildConfig.VERSION_NAME,
            githubRepo = UpdateChecker.getSavedRepo(appContext),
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
