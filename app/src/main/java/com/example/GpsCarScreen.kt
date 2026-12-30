package com.example

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.GridItem
import androidx.car.app.model.GridTemplate
import androidx.car.app.model.ItemList
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

class GpsCarScreen(carContext: CarContext) : Screen(carContext) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var locationObserver: ContentObserver? = null
    private var stateReceiver: BroadcastReceiver? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                registerObservers()
                invalidate()
            }

            override fun onStop(owner: LifecycleOwner) {
                mainHandler.removeCallbacksAndMessages(null)
                unregisterObservers()
            }
        })
    }

    override fun onGetTemplate(): Template {
        val locationStatus = LocationController.readStatus(carContext)
        val connStatus = ConnectivityController.readStatus(carContext)
        val isDark = carContext.isDarkMode

        // 1. GPS Tile
        val gpsIcon = CarTileIconFactory.createTileIcon(
            context = carContext,
            iconRes = if (locationStatus.isEnabled) R.drawable.ic_gps_tile_on else R.drawable.ic_gps_tile_off,
            isActive = locationStatus.isEnabled,
            isDarkMode = isDark,
            isWarning = !locationStatus.hasWriteSecureSettings,
        )
        val gpsSubtitle = when {
            !locationStatus.hasWriteSecureSettings -> carContext.getString(R.string.car_status_adb_required)
            locationStatus.isEnabled -> carContext.getString(R.string.car_status_on)
            else -> carContext.getString(R.string.car_status_off)
        }
        val gpsItem = GridItem.Builder()
            .setTitle(carContext.getString(R.string.toggle_gps_short))
            .setText(gpsSubtitle)
            .setImage(gpsIcon, GridItem.IMAGE_TYPE_LARGE)
            .setOnClickListener { handleGpsToggle() }
            .build()

        // 2. Bluetooth Tile
        val btActive = connStatus.isBluetoothEnabled || connStatus.bluetoothPhase == TogglePhase.TURNING_ON
        val btIcon = CarTileIconFactory.createTileIcon(
            context = carContext,
            iconRes = if (btActive) R.drawable.ic_bt_on else R.drawable.ic_bt_off,
            isActive = btActive,
            isDarkMode = isDark,
        )
        val btSubtitle = when (connStatus.bluetoothPhase) {
            TogglePhase.ON -> carContext.getString(R.string.car_status_on)
            TogglePhase.OFF -> carContext.getString(R.string.car_status_off)
            TogglePhase.TURNING_ON -> carContext.getString(R.string.toggle_state_turning_on)
            TogglePhase.TURNING_OFF -> carContext.getString(R.string.toggle_state_turning_off)
            TogglePhase.UNAVAILABLE -> carContext.getString(R.string.car_status_unavailable)
        }
        val btItem = GridItem.Builder()
            .setTitle(carContext.getString(R.string.toggle_bluetooth_title))
            .setText(btSubtitle)
            .setImage(btIcon, GridItem.IMAGE_TYPE_LARGE)
            .setOnClickListener { handleBluetoothToggle() }
            .build()

        // 3. Wi-Fi Tile
        val wifiActive = connStatus.isWifiEnabled || connStatus.wifiPhase == TogglePhase.TURNING_ON
        val wifiIcon = CarTileIconFactory.createTileIcon(
            context = carContext,
            iconRes = if (wifiActive) R.drawable.ic_wifi_on else R.drawable.ic_wifi_off,
            isActive = wifiActive,
            isDarkMode = isDark,
        )
        val wifiSubtitle = when (connStatus.wifiPhase) {
            TogglePhase.ON -> carContext.getString(R.string.car_status_on)
            TogglePhase.OFF -> carContext.getString(R.string.car_status_off)
            TogglePhase.TURNING_ON -> carContext.getString(R.string.toggle_state_turning_on)
            TogglePhase.TURNING_OFF -> carContext.getString(R.string.toggle_state_turning_off)
            TogglePhase.UNAVAILABLE -> carContext.getString(R.string.car_status_unavailable)
        }
        val wifiItem = GridItem.Builder()
            .setTitle(carContext.getString(R.string.toggle_wifi_title))
            .setText(wifiSubtitle)
            .setImage(wifiIcon, GridItem.IMAGE_TYPE_LARGE)
            .setOnClickListener { handleWifiToggle() }
            .build()

        // Exactly 3 balanced tiles for clean centered presentation inside GridTemplate.
        val itemList = ItemList.Builder()
            .addItem(gpsItem)
            .addItem(btItem)
            .addItem(wifiItem)
            .build()

        val refreshAction = Action.Builder()
            .setIcon(
                CarIcon.Builder(
                    IconCompat.createWithResource(carContext, R.drawable.ic_car_refresh)
                ).build()
            )
            .setOnClickListener { invalidate() }
            .build()

        return GridTemplate.Builder()
            .setTitle(carContext.getString(R.string.app_name))
            .setHeaderAction(Action.APP_ICON)
            .setActionStrip(
                ActionStrip.Builder()
                    .addAction(refreshAction)
                    .build()
            )
            .setSingleList(itemList)
            .build()
    }

    private fun handleGpsToggle() {
        val result = LocationController.toggleLocation(carContext)
        val message = when (result) {
            is ToggleResult.Success -> carContext.getString(
                if (result.isEnabled) R.string.car_toast_enabled else R.string.car_toast_disabled
            )
            is ToggleResult.PermissionMissing -> carContext.getString(R.string.car_toast_permission_missing)
            is ToggleResult.Error -> result.message
        }
        CarToast.makeText(carContext, message, CarToast.LENGTH_SHORT).show()
        invalidate()
    }

    private fun handleBluetoothToggle() {
        val result = ConnectivityController.toggleBluetooth(carContext)
        val messageRes = when (result) {
            is SystemToggleResult.Success -> {
                scheduleRealStateRefresh()
                if (result.requestedEnabled) R.string.snackbar_bt_enabling else R.string.snackbar_bt_disabling
            }
            SystemToggleResult.Failed -> R.string.snackbar_bt_failed
            SystemToggleResult.Unavailable -> R.string.car_toast_bt_unavailable
        }
        CarToast.makeText(carContext, carContext.getString(messageRes), CarToast.LENGTH_SHORT).show()
        invalidate()
    }

    private fun handleWifiToggle() {
        val result = ConnectivityController.toggleWifi(carContext)
        val messageRes = when (result) {
            is SystemToggleResult.Success -> {
                scheduleRealStateRefresh()
                if (result.requestedEnabled) R.string.snackbar_wifi_enabling else R.string.snackbar_wifi_disabling
            }
            SystemToggleResult.Failed -> R.string.snackbar_wifi_failed
            SystemToggleResult.Unavailable -> R.string.car_toast_wifi_unavailable
        }
        CarToast.makeText(carContext, carContext.getString(messageRes), CarToast.LENGTH_SHORT).show()
        invalidate()
    }

    private fun scheduleRealStateRefresh() {
        mainHandler.postDelayed({ invalidate() }, 700L)
        mainHandler.postDelayed({ invalidate() }, 1800L)
    }

    private fun registerObservers() {
        if (locationObserver == null) {
            val observer = object : ContentObserver(mainHandler) {
                override fun onChange(selfChange: Boolean) {
                    invalidate()
                }
            }
            try {
                carContext.contentResolver.registerContentObserver(
                    LocationController.locationModeUri(),
                    false,
                    observer,
                )
                locationObserver = observer
            } catch (_: Exception) {
            }
        }

        if (stateReceiver == null) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    invalidate()
                }
            }
            val filter = IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            }
            try {
                carContext.registerReceiver(receiver, filter)
                stateReceiver = receiver
            } catch (_: Exception) {
            }
        }
    }

    private fun unregisterObservers() {
        locationObserver?.let {
            try {
                carContext.contentResolver.unregisterContentObserver(it)
            } catch (_: Exception) {
            }
            locationObserver = null
        }
        stateReceiver?.let {
            try {
                carContext.unregisterReceiver(it)
            } catch (_: Exception) {
            }
            stateReceiver = null
        }
    }
}
