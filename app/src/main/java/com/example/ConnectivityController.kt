package com.example

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build

data class ConnectivityStatus(
    val isBluetoothAvailable: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val hasBluetoothPermission: Boolean = true,
    val isWifiAvailable: Boolean = false,
    val isWifiEnabled: Boolean = false,
)

sealed interface SystemToggleResult {
    data class Success(val enabled: Boolean) : SystemToggleResult
    data object PermissionRequired : SystemToggleResult
    data object OpenPanelRequired : SystemToggleResult
    data object Unavailable : SystemToggleResult
    data class Error(val message: String) : SystemToggleResult
}

object ConnectivityController {

    fun requiresBluetoothConnectPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun hasBluetoothConnectPermission(context: Context): Boolean {
        if (!requiresBluetoothConnectPermission()) return true
        return try {
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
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

    fun readStatus(context: Context): ConnectivityStatus {
        val btAdapter = getBluetoothAdapter(context)
        val hasBtPermission = hasBluetoothConnectPermission(context)
        val btEnabled = if (btAdapter != null && hasBtPermission) {
            try {
                btAdapter.isEnabled
            } catch (_: SecurityException) {
                false
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }

        val wifiManager = getWifiManager(context)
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
            hasBluetoothPermission = hasBtPermission,
            isWifiAvailable = wifiManager != null,
            isWifiEnabled = wifiEnabled,
        )
    }

    fun toggleBluetooth(context: Context): SystemToggleResult {
        val adapter = getBluetoothAdapter(context) ?: return SystemToggleResult.Unavailable
        if (!hasBluetoothConnectPermission(context)) {
            return SystemToggleResult.PermissionRequired
        }

        val targetEnabled = try {
            !adapter.isEnabled
        } catch (_: SecurityException) {
            return SystemToggleResult.PermissionRequired
        }

        // Android 13+ (API 33) blocks direct enable()/disable() for third-party apps.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return SystemToggleResult.OpenPanelRequired
        }

        return try {
            @Suppress("DEPRECATION")
            val ok = if (targetEnabled) adapter.enable() else adapter.disable()
            if (ok) {
                SystemToggleResult.Success(targetEnabled)
            } else {
                SystemToggleResult.OpenPanelRequired
            }
        } catch (_: SecurityException) {
            SystemToggleResult.PermissionRequired
        } catch (e: Exception) {
            SystemToggleResult.Error(e.localizedMessage ?: e.javaClass.simpleName)
        }
    }

    fun toggleWifi(context: Context): SystemToggleResult {
        val wifiManager = getWifiManager(context) ?: return SystemToggleResult.Unavailable
        val targetEnabled = try {
            !wifiManager.isWifiEnabled
        } catch (_: Exception) {
            return SystemToggleResult.OpenPanelRequired
        }

        return try {
            @Suppress("DEPRECATION")
            val ok = wifiManager.setWifiEnabled(targetEnabled)
            if (ok) {
                SystemToggleResult.Success(targetEnabled)
            } else {
                // Expected on Android 10+ (API 29+) unless app holds privileged rights.
                SystemToggleResult.OpenPanelRequired
            }
        } catch (_: SecurityException) {
            SystemToggleResult.OpenPanelRequired
        } catch (_: Exception) {
            SystemToggleResult.OpenPanelRequired
        }
    }
}
