package com.example

import android.app.PendingIntent
import android.content.Intent
import android.database.ContentObserver
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class GpsTileService : TileService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var locationObserver: ContentObserver? = null

    override fun onStartListening() {
        super.onStartListening()
        registerLocationObserver()
        updateTileState()
    }

    override fun onStopListening() {
        unregisterLocationObserver()
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val result = LocationController.toggleLocation(this)
        updateTileState()

        if (result is ToggleResult.PermissionMissing) {
            openAppForPermission()
        }
    }

    internal fun updateTileState() {
        val tile = qsTile ?: return
        val status = LocationController.readStatus(this)

        tile.label = getString(R.string.tile_label)

        when {
            !status.hasWriteSecureSettings -> {
                tile.state = Tile.STATE_UNAVAILABLE
                tile.icon = Icon.createWithResource(this, R.drawable.ic_gps_tile_off)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.tile_subtitle_permission_missing)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    tile.stateDescription = getString(R.string.tile_state_description_missing)
                }
            }

            status.isEnabled -> {
                tile.state = Tile.STATE_ACTIVE
                tile.icon = Icon.createWithResource(this, R.drawable.ic_gps_tile_on)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.tile_subtitle_on)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    tile.stateDescription = getString(R.string.tile_state_description_on)
                }
            }

            else -> {
                tile.state = Tile.STATE_INACTIVE
                tile.icon = Icon.createWithResource(this, R.drawable.ic_gps_tile_off)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.tile_subtitle_off)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    tile.stateDescription = getString(R.string.tile_state_description_off)
                }
            }
        }

        tile.updateTile()
    }

    private fun openAppForPermission() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    REQUEST_OPEN_APP,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        } catch (_: Exception) {
            // Avoid crashing if the system restricts activity launch from the shade.
        }
    }

    private fun registerLocationObserver() {
        if (locationObserver != null) return
        val observer = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                updateTileState()
            }
        }
        try {
            contentResolver.registerContentObserver(
                LocationController.locationModeUri(),
                false,
                observer,
            )
            locationObserver = observer
        } catch (_: Exception) {
            // Safe fallback if observer registration is unavailable.
        }
    }

    private fun unregisterLocationObserver() {
        val observer = locationObserver ?: return
        try {
            contentResolver.unregisterContentObserver(observer)
        } catch (_: Exception) {
            // Ignore cleanup errors.
        }
        locationObserver = null
    }

    private companion object {
        const val REQUEST_OPEN_APP = 1001
    }
}
