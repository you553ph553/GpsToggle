package com.example

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
    fun `app metadata, package name, and sdk targets match requirements`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("GPS Toggle", app.getString(R.string.app_name))
        assertEquals("com.youssef.gpstoggle", app.packageName)
        assertEquals(28, app.applicationInfo.targetSdkVersion)
        assertEquals(26, app.applicationInfo.minSdkVersion)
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

    @Test
    fun `android auto car app service and metadata are registered`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val pm = app.packageManager
        val appInfo = pm.getApplicationInfo(app.packageName, PackageManager.GET_META_DATA)
        assertTrue((appInfo.metaData?.getInt("com.google.android.gms.car.application", 0) ?: 0) != 0)
        assertEquals(1, appInfo.metaData?.getInt("androidx.car.app.minCarApiLevel"))

        val carIntent = Intent("androidx.car.app.CarAppService")
            .setPackage(app.packageName)
            .addCategory("androidx.car.app.category.IOT")
        val services = pm.queryIntentServices(carIntent, 0)
        assertTrue("Expected GpsCarAppService to resolve for Android Auto", services.isNotEmpty())
    }

    @Test
    fun `update checker validates repo slugs and compares versions`() {
        assertTrue(UpdateChecker.isValidRepoSlug("youssef/gps-toggle"))
        assertFalse(UpdateChecker.isValidRepoSlug("invalid repo/with space"))
        assertFalse(UpdateChecker.isValidRepoSlug("only-owner"))

        assertTrue(UpdateChecker.isNewerVersion("v1.1", "1.0"))
        assertTrue(UpdateChecker.isNewerVersion("v2.0.0-debug", "1.9.9"))
        assertFalse(UpdateChecker.isNewerVersion("v1.0-debug", "1.0"))
        assertFalse(UpdateChecker.isNewerVersion("v0.9", "1.0"))
    }

    @Test
    @Suppress("DEPRECATION")
    fun `wifi direct toggle updates real WifiManager state`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val wifiManager = app.getSystemService(WifiManager::class.java)
        wifiManager.isWifiEnabled = false

        val enableResult = ConnectivityController.toggleWifi(app)
        assertTrue(enableResult is SystemToggleResult.Success)
        assertTrue((enableResult as SystemToggleResult.Success).requestedEnabled)
        assertTrue(ConnectivityController.readStatus(app).isWifiEnabled)

        val disableResult = ConnectivityController.toggleWifi(app)
        assertTrue(disableResult is SystemToggleResult.Success)
        assertFalse((disableResult as SystemToggleResult.Success).requestedEnabled)
        assertFalse(ConnectivityController.readStatus(app).isWifiEnabled)
    }

    @Test
    fun `car tile icon factory creates Material You bitmaps cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val iconOnDark = CarTileIconFactory.createTileIcon(
            context = app,
            iconRes = R.drawable.ic_gps_tile_on,
            isActive = true,
            isDarkMode = true,
        )
        val iconOffLight = CarTileIconFactory.createTileIcon(
            context = app,
            iconRes = R.drawable.ic_wifi_off,
            isActive = false,
            isDarkMode = false,
        )
        val iconBtWarn = CarTileIconFactory.createTileIcon(
            context = app,
            iconRes = R.drawable.ic_bt_off,
            isActive = false,
            isDarkMode = true,
            isWarning = true,
        )
        assertNotNull(iconOnDark.icon)
        assertNotNull(iconOffLight.icon)
        assertNotNull(iconBtWarn.icon)
    }
}
