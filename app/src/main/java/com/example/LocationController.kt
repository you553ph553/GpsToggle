package com.example

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import android.service.quicksettings.TileService

data class LocationStatus(
    val mode: Int,
    val isEnabled: Boolean,
    val hasWriteSecureSettings: Boolean,
    val packageName: String,
    val adbCommand: String,
)

sealed interface ToggleResult {
    data class Success(val newMode: Int, val isEnabled: Boolean) : ToggleResult
    data class PermissionMissing(val adbCommand: String) : ToggleResult
    data class Error(val message: String) : ToggleResult
}

object LocationController {
    const val LOCATION_MODE_OFF = 0
    const val LOCATION_MODE_SENSORS_ONLY = 1
    const val LOCATION_MODE_BATTERY_SAVING = 2
    const val LOCATION_MODE_HIGH_ACCURACY = 3

    const val WRITE_SECURE_SETTINGS_PERMISSION = Manifest.permission.WRITE_SECURE_SETTINGS

    @Suppress("DEPRECATION")
    fun locationModeUri(): Uri = Settings.Secure.getUriFor(Settings.Secure.LOCATION_MODE)

    fun buildAdbGrantCommand(packageName: String): String =
        "adb shell pm grant $packageName $WRITE_SECURE_SETTINGS_PERMISSION"

    fun hasWriteSecureSettingsPermission(context: Context): Boolean = try {
        context.checkSelfPermission(WRITE_SECURE_SETTINGS_PERMISSION) ==
            PackageManager.PERMISSION_GRANTED
    } catch (_: Exception) {
        false
    }

    @Suppress("DEPRECATION")
    fun readLocationMode(context: Context): Int {
        return try {
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.LOCATION_MODE,
                LOCATION_MODE_OFF,
            )
        } catch (_: Exception) {
            val locationManager = context.getSystemService(LocationManager::class.java)
            if (locationManager?.isLocationEnabled == true) {
                LOCATION_MODE_HIGH_ACCURACY
            } else {
                LOCATION_MODE_OFF
            }
        }
    }

    fun readStatus(context: Context): LocationStatus {
        val packageName = context.packageName
        val mode = readLocationMode(context)
        val hasPermission = hasWriteSecureSettingsPermission(context)
        return LocationStatus(
            mode = mode,
            isEnabled = mode != LOCATION_MODE_OFF,
            hasWriteSecureSettings = hasPermission,
            packageName = packageName,
            adbCommand = buildAdbGrantCommand(packageName),
        )
    }

    @Suppress("DEPRECATION")
    fun setLocationEnabled(context: Context, enabled: Boolean): ToggleResult {
        val adbCommand = buildAdbGrantCommand(context.packageName)
        if (!hasWriteSecureSettingsPermission(context)) {
            return ToggleResult.PermissionMissing(adbCommand)
        }

        val targetMode = if (enabled) LOCATION_MODE_HIGH_ACCURACY else LOCATION_MODE_OFF
        return try {
            val updated = Settings.Secure.putInt(
                context.contentResolver,
                Settings.Secure.LOCATION_MODE,
                targetMode,
            )
            if (!updated) {
                ToggleResult.Error("La valeur système n'a pas pu être modifiée.")
            } else {
                requestTileUpdate(context)
                ToggleResult.Success(newMode = targetMode, isEnabled = enabled)
            }
        } catch (_: SecurityException) {
            ToggleResult.PermissionMissing(adbCommand)
        } catch (e: Exception) {
            ToggleResult.Error(e.localizedMessage ?: e.javaClass.simpleName)
        }
    }

    fun toggleLocation(context: Context): ToggleResult {
        val isCurrentlyEnabled = readLocationMode(context) != LOCATION_MODE_OFF
        return setLocationEnabled(context, enabled = !isCurrentlyEnabled)
    }

    fun requestTileUpdate(context: Context) {
        try {
            TileService.requestListeningState(
                context,
                ComponentName(context, GpsTileService::class.java),
            )
        } catch (_: Exception) {
            // Safe to ignore if the tile is not yet added or unavailable on the host.
        }
    }
}
