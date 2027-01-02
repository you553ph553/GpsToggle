package com.example

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.net.wifi.WifiManager
import android.telephony.TelephonyManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TogglePhase {
    ON,
    OFF,
    TURNING_ON,
    TURNING_OFF,
    UNAVAILABLE,
}

data class ConnectivityStatus(
    val isBluetoothAvailable: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val bluetoothPhase: TogglePhase = TogglePhase.OFF,
    val isWifiAvailable: Boolean = false,
    val isWifiEnabled: Boolean = false,
    val wifiPhase: TogglePhase = TogglePhase.OFF,
    val isMobileDataAvailable: Boolean = false,
    val isMobileDataEnabled: Boolean = false,
    val mobileDataPhase: TogglePhase = TogglePhase.OFF,
)

sealed interface SystemToggleResult {
    data class Success(val requestedEnabled: Boolean) : SystemToggleResult
    data object Failed : SystemToggleResult
    data object Unavailable : SystemToggleResult
}

sealed interface MobileDataToggleResult {
    data class Success(val isEnabled: Boolean) : MobileDataToggleResult
    data class Error(val message: String) : MobileDataToggleResult
}

object ConnectivityController {

    private val _mobileDataRefreshTick = MutableStateFlow(0L)
    val mobileDataRefreshTick: StateFlow<Long> = _mobileDataRefreshTick.asStateFlow()

    fun notifyMobileDataRefresh() {
        _mobileDataRefreshTick.value += 1L
    }

    fun getBluetoothAdapter(context: Context): BluetoothAdapter? = try {
        context.getSystemService(BluetoothManager::class.java)?.adapter
    } catch (_: Exception) {
        null
    }

    fun getWifiManager(context: Context): WifiManager? = try {
        context.applicationContext.getSystemService(WifiManager::class.java)
    } catch (_: Exception) {
        null
    }

    fun getTelephonyManager(context: Context): TelephonyManager? = try {
        context.applicationContext.getSystemService(TelephonyManager::class.java)
    } catch (_: Exception) {
        null
    }

    @Suppress("MissingPermission")
    fun readStatus(context: Context): ConnectivityStatus {
        val btAdapter = getBluetoothAdapter(context)
        val btPhase = if (btAdapter == null) {
            TogglePhase.UNAVAILABLE
        } else {
            try {
                when (btAdapter.state) {
                    BluetoothAdapter.STATE_ON -> TogglePhase.ON
                    BluetoothAdapter.STATE_TURNING_ON -> TogglePhase.TURNING_ON
                    BluetoothAdapter.STATE_TURNING_OFF -> TogglePhase.TURNING_OFF
                    else -> TogglePhase.OFF
                }
            } catch (_: Exception) {
                TogglePhase.OFF
            }
        }
        val btEnabled = if (btAdapter != null) {
            try {
                btAdapter.isEnabled
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }

        val wifiManager = getWifiManager(context)
        val wifiPhase = if (wifiManager == null) {
            TogglePhase.UNAVAILABLE
        } else {
            try {
                when (wifiManager.wifiState) {
                    WifiManager.WIFI_STATE_ENABLED -> TogglePhase.ON
                    WifiManager.WIFI_STATE_ENABLING -> TogglePhase.TURNING_ON
                    WifiManager.WIFI_STATE_DISABLING -> TogglePhase.TURNING_OFF
                    else -> TogglePhase.OFF
                }
            } catch (_: Exception) {
                TogglePhase.OFF
            }
        }
        val wifiEnabled = if (wifiManager != null) {
            try {
                wifiManager.isWifiEnabled
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }

        val telephonyManager = getTelephonyManager(context)
        val isDataEnabled = readMobileDataEnabled(telephonyManager)
        val hasMobileData = isDataEnabled != null || try {
            telephonyManager != null && telephonyManager.simState != TelephonyManager.SIM_STATE_ABSENT
        } catch (_: Exception) {
            false
        }
        val mobileDataEnabled = isDataEnabled ?: false
        val mobileDataPhase = when {
            !hasMobileData -> TogglePhase.UNAVAILABLE
            mobileDataEnabled -> TogglePhase.ON
            else -> TogglePhase.OFF
        }

        return ConnectivityStatus(
            isBluetoothAvailable = btAdapter != null,
            isBluetoothEnabled = btEnabled,
            bluetoothPhase = btPhase,
            isWifiAvailable = wifiManager != null,
            isWifiEnabled = wifiEnabled,
            wifiPhase = wifiPhase,
            isMobileDataAvailable = hasMobileData,
            isMobileDataEnabled = mobileDataEnabled,
            mobileDataPhase = mobileDataPhase,
        )
    }

    @Suppress("DEPRECATION", "MissingPermission")
    fun toggleBluetooth(context: Context): SystemToggleResult {
        val adapter = getBluetoothAdapter(context) ?: return SystemToggleResult.Unavailable
        return try {
            val targetEnabled = !adapter.isEnabled
            val ok = if (targetEnabled) adapter.enable() else adapter.disable()
            if (ok) {
                SystemToggleResult.Success(requestedEnabled = targetEnabled)
            } else {
                SystemToggleResult.Failed
            }
        } catch (_: SecurityException) {
            SystemToggleResult.Failed
        } catch (_: Exception) {
            SystemToggleResult.Failed
        }
    }

    @Suppress("DEPRECATION")
    fun toggleWifi(context: Context): SystemToggleResult {
        val wifiManager = getWifiManager(context) ?: return SystemToggleResult.Unavailable
        return try {
            val targetEnabled = !wifiManager.isWifiEnabled
            val ok = wifiManager.setWifiEnabled(targetEnabled)
            if (ok) {
                SystemToggleResult.Success(requestedEnabled = targetEnabled)
            } else {
                SystemToggleResult.Failed
            }
        } catch (_: SecurityException) {
            SystemToggleResult.Failed
        } catch (_: Exception) {
            SystemToggleResult.Failed
        }
    }

    /**
     * Toggles mobile data using the exact same shared flow as "Tester les données":
     * reads TelephonyManager.isDataEnabled, sends the opposite command via ShellService,
     * waits 3 seconds, re-reads TelephonyManager.isDataEnabled, and refreshes all three interfaces.
     */
    suspend fun toggleMobileDataViaShizuku(
        context: Context,
        onProgress: ((String) -> Unit)? = null,
    ): MobileDataToggleResult {
        val outcome = MobileDataDiagnostic.toggleAndLog(context, onProgress)
        return if (outcome.isSuccess && outcome.isEnabledAfter != null) {
            MobileDataToggleResult.Success(isEnabled = outcome.isEnabledAfter)
        } else {
            MobileDataToggleResult.Error(outcome.errorMessage ?: "Échec du basculement des données mobiles.")
        }
    }

    @Suppress("MissingPermission")
    private fun readMobileDataEnabled(
        telephonyManager: TelephonyManager?,
    ): Boolean? = try {
        telephonyManager?.isDataEnabled
    } catch (_: Exception) {
        null
    }
}
