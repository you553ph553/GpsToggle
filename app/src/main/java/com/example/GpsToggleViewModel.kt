package com.example

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class GpsUiState(
    val mode: Int = LocationController.LOCATION_MODE_OFF,
    val isEnabled: Boolean = false,
    val hasWriteSecureSettings: Boolean = false,
    val packageName: String = "",
    val adbCommand: String = "",
    val showCommandWhenGranted: Boolean = false,
)

sealed interface GpsUiEvent {
    data class ShowMessage(val textResId: Int, val formatArg: String? = null) : GpsUiEvent
}

class GpsToggleViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _uiState = MutableStateFlow(readUiState())
    val uiState: StateFlow<GpsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<GpsUiEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<GpsUiEvent> = _events.asSharedFlow()

    private val locationObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            refreshStatus()
        }
    }

    private val modeChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshStatus()
        }
    }

    private var observersRegistered = false

    init {
        registerSystemObservers()
    }

    fun refreshStatus(notifyPermissionCheck: Boolean = false) {
        val status = LocationController.readStatus(appContext)
        _uiState.update { current ->
            current.copy(
                mode = status.mode,
                isEnabled = status.isEnabled,
                hasWriteSecureSettings = status.hasWriteSecureSettings,
                packageName = status.packageName,
                adbCommand = status.adbCommand,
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

    fun toggleCommandVisibilityWhenGranted() {
        _uiState.update { it.copy(showCommandWhenGranted = !it.showCommandWhenGranted) }
    }

    fun onCommandCopied() {
        _events.tryEmit(GpsUiEvent.ShowMessage(R.string.snackbar_command_copied))
    }

    fun emitMessage(textResId: Int) {
        _events.tryEmit(GpsUiEvent.ShowMessage(textResId))
    }

    private fun readUiState(): GpsUiState {
        val status = LocationController.readStatus(appContext)
        return GpsUiState(
            mode = status.mode,
            isEnabled = status.isEnabled,
            hasWriteSecureSettings = status.hasWriteSecureSettings,
            packageName = status.packageName,
            adbCommand = status.adbCommand,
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
            }
            appContext.registerReceiver(modeChangedReceiver, filter)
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
                appContext.unregisterReceiver(modeChangedReceiver)
            } catch (_: Exception) {
            }
            observersRegistered = false
        }
        super.onCleared()
    }
}
