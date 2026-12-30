package com.example

import android.Manifest
import android.app.Application
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GpsToggleRobolectricTest {

    @Test
    fun `app metadata and package name match requirements`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("GPS Toggle", app.getString(R.string.app_name))
        assertEquals("com.youssef.gpstoggle", app.packageName)
    }

    @Test
    fun `adb command targets app package and WRITE_SECURE_SETTINGS`() {
        val command = LocationController.buildAdbGrantCommand("com.youssef.gpstoggle")
        assertEquals(
            "adb shell pm grant com.youssef.gpstoggle android.permission.WRITE_SECURE_SETTINGS",
            command,
        )
    }

    @Test
    fun `toggle without permission returns PermissionMissing instead of crashing`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)

        val result = LocationController.toggleLocation(app)
        assertTrue(result is ToggleResult.PermissionMissing)
        assertEquals(
            "adb shell pm grant com.youssef.gpstoggle android.permission.WRITE_SECURE_SETTINGS",
            (result as ToggleResult.PermissionMissing).adbCommand,
        )
    }

    @Test
    @Suppress("DEPRECATION")
    fun `toggle with permission switches LOCATION_MODE between 0 and 3`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)
        Settings.Secure.putInt(app.contentResolver, Settings.Secure.LOCATION_MODE, 0)

        val enableResult = LocationController.toggleLocation(app)
        assertTrue(enableResult is ToggleResult.Success)
        assertEquals(3, (enableResult as ToggleResult.Success).newMode)
        assertTrue(enableResult.isEnabled)
        assertEquals(3, LocationController.readLocationMode(app))

        val disableResult = LocationController.toggleLocation(app)
        assertTrue(disableResult is ToggleResult.Success)
        assertEquals(0, (disableResult as ToggleResult.Success).newMode)
        assertFalse(disableResult.isEnabled)
        assertEquals(0, LocationController.readLocationMode(app))
    }
}
