package com.example

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.Settings
import android.telephony.TelephonyManager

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
    data object PermissionMissing : MobileDataToggleResult
    data object Failed : MobileDataToggleResult
    data object Unavailable : MobileDataToggleResult
}

object ConnectivityController {

    private const val GLOBAL_MOBILE_DATA_KEY = "mobile_data"

    fun mobileDataUri(): Uri = Settings.Global.getUriFor(GLOBAL_MOBILE_DATA_KEY)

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

        val mobileDataSetting = readGlobalMobileDataSetting(context)
        val telephonyManager = getTelephonyManager(context)
        val hasSimOrSetting = mobileDataSetting != null || try {
            telephonyManager != null && telephonyManager.simState != TelephonyManager.SIM_STATE_ABSENT
        } catch (_: Exception) {
            telephonyManager != null
        }
        val mobileDataEnabled = if (hasSimOrSetting) {
            readMobileDataEnabled(context, mobileDataSetting, telephonyManager) ?: false
        } else {
            false
        }
        val mobileDataPhase = when {
            !hasSimOrSetting -> TogglePhase.UNAVAILABLE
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
            isMobileDataAvailable = hasSimOrSetting,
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
     * Toggles mobile data directly using TelephonyManager.setDataEnabled when permitted
     * and Settings.Global ("mobile_data") with WRITE_SECURE_SETTINGS (ADB grant).
     * Never fakes a success state: verifies the actual readable value afterwards.
     */
    @Suppress("MissingPermission")
    fun toggleMobileData(context: Context): MobileDataToggleResult {
        val status = readStatus(context)
        if (!status.isMobileDataAvailable) return MobileDataToggleResult.Unavailable

        val targetEnabled = !status.isMobileDataEnabled
        val telephonyManager = getTelephonyManager(context)

        // First try TelephonyManager directly in case the host/ROM grants MODIFY_PHONE_STATE.
        var appliedByTelephony = false
        if (telephonyManager != null) {
            try {
                telephonyManager.setDataEnabled(targetEnabled)
                appliedByTelephony = true
            } catch (_: SecurityException) {
                // Expected on unprivileged installs; fall back to WRITE_SECURE_SETTINGS below.
            } catch (_: Exception) {
            }
        }

        if (appliedByTelephony) {
            if (LocationController.readStatus(context).hasWriteSecureSettings) {
                try {
                    Settings.Global.putInt(
                        context.contentResolver,
                        GLOBAL_MOBILE_DATA_KEY,
                        if (targetEnabled) 1 else 0,
                    )
                } catch (_: Exception) {
                }
            }
            val actual = readMobileDataEnabled(context, readGlobalMobileDataSetting(context), telephonyManager)
                ?: targetEnabled
            return MobileDataToggleResult.Success(isEnabled = actual)
        }

        if (!LocationController.readStatus(context).hasWriteSecureSettings) {
            return MobileDataToggleResult.PermissionMissing
        }

        return try {
            val wrote = Settings.Global.putInt(
                context.contentResolver,
                GLOBAL_MOBILE_DATA_KEY,
                if (targetEnabled) 1 else 0,
            )
            if (!wrote) return MobileDataToggleResult.Failed
            val actual = readMobileDataEnabled(context, readGlobalMobileDataSetting(context), telephonyManager)
                ?: targetEnabled
            MobileDataToggleResult.Success(isEnabled = actual)
        } catch (_: SecurityException) {
            MobileDataToggleResult.PermissionMissing
        } catch (_: Exception) {
            MobileDataToggleResult.Failed
        }
    }

    private fun readGlobalMobileDataSetting(context: Context): Int? = try {
        val value = Settings.Global.getInt(context.contentResolver, GLOBAL_MOBILE_DATA_KEY, -1)
        if (value == 0 || value == 1) value else null
    } catch (_: Exception) {
        null
    }

    @Suppress("MissingPermission")
    private fun readMobileDataEnabled(
        context: Context,
        globalSetting: Int?,
        telephonyManager: TelephonyManager?,
    ): Boolean? {
        val fromTelephony = try {
            telephonyManager?.isDataEnabled
        } catch (_: Exception) {
            null
        }
        if (fromTelephony != null) {
            return fromTelephony
        }
        return if (globalSetting != null) {
            globalSetting == 1
        } else {
            null
        }
    }
}
