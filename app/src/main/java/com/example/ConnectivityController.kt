package com.example

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.Settings
import android.telephony.TelephonyManager

import kotlinx.coroutines.delay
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

    private const val GLOBAL_MOBILE_DATA_KEY = "mobile_data"
    const val MOBILE_DATA_REFRESH_DELAY_MS = 1000L

    private val _mobileDataRefreshTick = MutableStateFlow(0L)
    val mobileDataRefreshTick: StateFlow<Long> = _mobileDataRefreshTick.asStateFlow()

    fun notifyMobileDataRefresh() {
        _mobileDataRefreshTick.value += 1L
    }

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
     * Toggles mobile data exclusively via the Shizuku AIDL UserService ("svc data enable" /
     * "svc data disable"). Waits 1 second after execution, re-reads Settings.Global "mobile_data",
     * notifies phone/Android Auto observers, and refreshes the Quick Settings tile.
     * Never writes "mobile_data" directly and never fakes a success result.
     */
    suspend fun toggleMobileDataViaShizuku(context: Context): MobileDataToggleResult {
        val status = readStatus(context)
        if (!status.isMobileDataAvailable) {
            return MobileDataToggleResult.Error(context.getString(R.string.snackbar_data_unavailable))
        }

        val targetEnabled = !status.isMobileDataEnabled
        val commandResult = ShizukuManager.setMobileDataEnabled(context, enable = targetEnabled)
        if (commandResult is ShizukuCommandResult.Error) {
            return MobileDataToggleResult.Error(commandResult.message)
        }

        delay(MOBILE_DATA_REFRESH_DELAY_MS)

        val rereadSetting = readGlobalMobileDataSetting(context)
        val updatedEnabled = when {
            rereadSetting != null -> rereadSetting == 1
            else -> readMobileDataEnabled(null, getTelephonyManager(context))
        }

        notifyMobileDataRefresh()
        LocationController.requestTileUpdate(context)

        return if (updatedEnabled != null) {
            MobileDataToggleResult.Success(isEnabled = updatedEnabled)
        } else {
            MobileDataToggleResult.Error("Impossible de relire Settings.Global \"mobile_data\".")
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
    ): Boolean? = readMobileDataEnabled(globalSetting, telephonyManager)

    @Suppress("MissingPermission")
    private fun readMobileDataEnabled(
        globalSetting: Int?,
        telephonyManager: TelephonyManager?,
    ): Boolean? {
        if (globalSetting != null) {
            return globalSetting == 1
        }
        return try {
            telephonyManager?.isDataEnabled
        } catch (_: Exception) {
            null
        }
    }
}
