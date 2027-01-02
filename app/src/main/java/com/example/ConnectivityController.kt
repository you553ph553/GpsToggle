package com.example

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.net.wifi.WifiManager
import android.telephony.TelephonyManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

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
    data object Busy : MobileDataToggleResult
}

object ConnectivityController {

    const val MOBILE_DATA_POLL_INTERVAL_MS = 200L
    const val MOBILE_DATA_POLL_TIMEOUT_MS = 5_000L

    private val _mobileDataRefreshTick = MutableStateFlow(0L)
    val mobileDataRefreshTick: StateFlow<Long> = _mobileDataRefreshTick.asStateFlow()

    private val _isMobileDataBusy = MutableStateFlow(false)
    val isMobileDataBusy: StateFlow<Boolean> = _isMobileDataBusy.asStateFlow()

    private val mobileDataInFlight = AtomicBoolean(false)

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
     * Toggles mobile data using the persistent ShellService connection:
     * ignores concurrent clicks, reads TelephonyManager.isDataEnabled, sends the opposite command,
     * polls isDataEnabled every 200 ms (up to 5 s max), then refreshes all interfaces.
     */
    suspend fun toggleMobileDataViaShizuku(
        context: Context,
    ): MobileDataToggleResult {
        if (!mobileDataInFlight.compareAndSet(false, true)) {
            return MobileDataToggleResult.Busy
        }
        val appContext = context.applicationContext
        _isMobileDataBusy.value = true
        notifyMobileDataRefresh()

        return try {
            val telephonyManager = getTelephonyManager(appContext)
            val beforeEnabled = readMobileDataEnabled(telephonyManager)
                ?: return MobileDataToggleResult.Error("Impossible de lire TelephonyManager.isDataEnabled.")

            val targetEnabled = !beforeEnabled
            when (val cmdResult = ShizukuManager.setMobileDataEnabled(appContext, targetEnabled)) {
                is ShizukuCommandResult.Error -> return MobileDataToggleResult.Error(cmdResult.message)
                ShizukuCommandResult.Success -> Unit
            }

            val afterEnabled = pollForMobileDataState(
                targetEnabled = targetEnabled,
                intervalMs = MOBILE_DATA_POLL_INTERVAL_MS,
                maxWaitMs = MOBILE_DATA_POLL_TIMEOUT_MS,
                readState = { readMobileDataEnabled(telephonyManager) },
            )

            when {
                afterEnabled == null ->
                    MobileDataToggleResult.Error("Impossible de relire TelephonyManager.isDataEnabled.")
                afterEnabled == targetEnabled ->
                    MobileDataToggleResult.Success(isEnabled = afterEnabled)
                else ->
                    MobileDataToggleResult.Error("Délai dépassé : l'état des données mobiles n'a pas changé.")
            }
        } finally {
            _isMobileDataBusy.value = false
            mobileDataInFlight.set(false)
            notifyMobileDataRefresh()
            LocationController.requestTileUpdate(appContext)
        }
    }

    internal suspend fun pollForMobileDataState(
        targetEnabled: Boolean,
        intervalMs: Long = MOBILE_DATA_POLL_INTERVAL_MS,
        maxWaitMs: Long = MOBILE_DATA_POLL_TIMEOUT_MS,
        readState: () -> Boolean?,
    ): Boolean? {
        var lastState = readState()
        if (lastState == targetEnabled) {
            return lastState
        }
        var elapsedMs = 0L
        while (elapsedMs < maxWaitMs) {
            val stepMs = minOf(intervalMs, maxWaitMs - elapsedMs)
            delay(stepMs)
            elapsedMs += stepMs
            val current = readState()
            if (current != null) {
                lastState = current
                if (current == targetEnabled) {
                    return current
                }
            }
        }
        return lastState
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
