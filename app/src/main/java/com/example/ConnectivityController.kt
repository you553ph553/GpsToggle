package com.example

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.net.wifi.WifiManager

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
)

sealed interface SystemToggleResult {
    data class Success(val requestedEnabled: Boolean) : SystemToggleResult
    data object Failed : SystemToggleResult
    data object Unavailable : SystemToggleResult
}

object ConnectivityController {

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

        return ConnectivityStatus(
            isBluetoothAvailable = btAdapter != null,
            isBluetoothEnabled = btEnabled,
            bluetoothPhase = btPhase,
            isWifiAvailable = wifiManager != null,
            isWifiEnabled = wifiEnabled,
            wifiPhase = wifiPhase,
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
}
