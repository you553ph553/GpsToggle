package com.example

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

class GpsCarScreen(carContext: CarContext) : Screen(carContext) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var locationObserver: ContentObserver? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                registerObserver()
                invalidate()
            }

            override fun onStop(owner: LifecycleOwner) {
                unregisterObserver()
            }
        })
    }

    override fun onGetTemplate(): Template {
        val status = LocationController.readStatus(carContext)
        val paneBuilder = Pane.Builder()

        val statusIconRes = if (status.isEnabled) {
            R.drawable.ic_gps_tile_on
        } else {
            R.drawable.ic_gps_tile_off
        }
        val statusTint = if (status.isEnabled) CarColor.GREEN else CarColor.DEFAULT
        val statusCarIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, statusIconRes)
        ).setTint(statusTint).build()

        val statusTitle = carContext.getString(
            if (status.isEnabled) R.string.status_location_on else R.string.status_location_off
        )
        val modeHint = carContext.getString(
            when (status.mode) {
                LocationController.LOCATION_MODE_OFF -> R.string.mode_hint_off
                LocationController.LOCATION_MODE_SENSORS_ONLY -> R.string.mode_hint_sensors
                LocationController.LOCATION_MODE_BATTERY_SAVING -> R.string.mode_hint_battery
                else -> R.string.mode_hint_on
            }
        )
        val modeSubtitle = "${carContext.getString(R.string.status_mode_value, status.mode)} · $modeHint"

        paneBuilder.addRow(
            Row.Builder()
                .setTitle(statusTitle)
                .addText(modeSubtitle)
                .setImage(statusCarIcon)
                .build()
        )

        if (!status.hasWriteSecureSettings) {
            paneBuilder.addRow(
                Row.Builder()
                    .setTitle(carContext.getString(R.string.car_permission_title))
                    .addText(carContext.getString(R.string.car_permission_subtitle))
                    .build()
            )
            paneBuilder.addAction(
                Action.Builder()
                    .setTitle(carContext.getString(R.string.car_action_refresh))
                    .setFlags(Action.FLAG_PRIMARY)
                    .setOnClickListener { invalidate() }
                    .build()
            )
        } else {
            val toggleTitle = carContext.getString(
                if (status.isEnabled) R.string.car_action_disable else R.string.car_action_enable
            )
            val toggleColor = if (status.isEnabled) CarColor.DEFAULT else CarColor.GREEN
            paneBuilder.addAction(
                Action.Builder()
                    .setTitle(toggleTitle)
                    .setBackgroundColor(toggleColor)
                    .setFlags(Action.FLAG_PRIMARY)
                    .setOnClickListener { handleToggle() }
                    .build()
            )
            paneBuilder.addAction(
                Action.Builder()
                    .setTitle(carContext.getString(R.string.car_action_refresh))
                    .setOnClickListener { invalidate() }
                    .build()
            )
        }

        return PaneTemplate.Builder(paneBuilder.build())
            .setTitle(carContext.getString(R.string.app_name))
            .setHeaderAction(Action.APP_ICON)
            .build()
    }

    private fun handleToggle() {
        val result = LocationController.toggleLocation(carContext)
        val toastMessage = when (result) {
            is ToggleResult.Success -> carContext.getString(
                if (result.isEnabled) R.string.car_toast_enabled else R.string.car_toast_disabled
            )
            is ToggleResult.PermissionMissing -> carContext.getString(R.string.car_toast_permission_missing)
            is ToggleResult.Error -> result.message
        }
        CarToast.makeText(carContext, toastMessage, CarToast.LENGTH_SHORT).show()
        invalidate()
    }

    private fun registerObserver() {
        if (locationObserver != null) return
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
            // Safe fallback if observer registration is unavailable.
        }
    }

    private fun unregisterObserver() {
        val observer = locationObserver ?: return
        try {
            carContext.contentResolver.unregisterContentObserver(observer)
        } catch (_: Exception) {
            // Ignore cleanup errors.
        }
        locationObserver = null
    }
}
