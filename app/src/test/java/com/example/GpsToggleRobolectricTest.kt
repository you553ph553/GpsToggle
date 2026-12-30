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
import org.junit.Assert.assertNull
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
    fun `android auto navigation service, api level 5, and surface permissions are registered`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val pm = app.packageManager
        val appInfo = pm.getApplicationInfo(app.packageName, PackageManager.GET_META_DATA)
        assertTrue((appInfo.metaData?.getInt("com.google.android.gms.car.application", 0) ?: 0) != 0)
        assertEquals(5, appInfo.metaData?.getInt("androidx.car.app.minCarApiLevel"))

        val carIntent = Intent("androidx.car.app.CarAppService")
            .setPackage(app.packageName)
            .addCategory("androidx.car.app.category.NAVIGATION")
        val services = pm.queryIntentServices(carIntent, 0)
        assertTrue("Expected GpsCarAppService to resolve for NAVIGATION category", services.isNotEmpty())

        val pkgInfo = pm.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue(perms.contains("androidx.car.app.NAVIGATION_TEMPLATES"))
        assertTrue(perms.contains("androidx.car.app.ACCESS_SURFACE"))
    }

    @Test
    fun `update checker defaults to you553ph553 GpsToggle and validates repo slugs`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("you553ph553/GpsToggle", UpdateChecker.DEFAULT_GITHUB_REPO)
        assertEquals("you553ph553/GpsToggle", UpdateChecker.getSavedRepo(app))

        UpdateChecker.saveRepo(app, "other/repo")
        assertEquals("other/repo", UpdateChecker.getSavedRepo(app))
        UpdateChecker.saveRepo(app, "")
        assertEquals("you553ph553/GpsToggle", UpdateChecker.getSavedRepo(app))

        assertTrue(UpdateChecker.isValidRepoSlug("you553ph553/GpsToggle"))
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
    fun `appearance preferences clamp zoom between 80 and 150 percent and clear wallpaper`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        AppearancePreferences.setTileZoom(app, 0.5f)
        assertEquals(0.8f, AppearancePreferences.getCurrentSettings(app).tileZoom, 0.001f)

        AppearancePreferences.setTileZoom(app, 1.35f)
        assertEquals(1.35f, AppearancePreferences.getCurrentSettings(app).tileZoom, 0.001f)

        AppearancePreferences.setTileZoom(app, 2.0f)
        assertEquals(1.5f, AppearancePreferences.getCurrentSettings(app).tileZoom, 0.001f)

        AppearancePreferences.setTileZoom(app, AppearancePreferences.DEFAULT_ZOOM)
        assertEquals(1.0f, AppearancePreferences.getCurrentSettings(app).tileZoom, 0.001f)

        val wallpaperFile = AppearancePreferences.wallpaperFile(app)
        wallpaperFile.writeBytes(byteArrayOf(1, 2, 3))
        AppearancePreferences.clearWallpaper(app)
        assertFalse(wallpaperFile.exists())
        assertNull(AppearancePreferences.getCurrentSettings(app).wallpaperPath)
    }

    @Test
    fun `expressive palette resolves distinct light and dark colors`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dark = ExpressivePalette.resolve(app, isDarkMode = true)
        val light = ExpressivePalette.resolve(app, isDarkMode = false)

        assertTrue(dark.background != light.background)
        assertTrue(dark.surfaceTileOff != light.surfaceTileOff)
        assertTrue(dark.wallpaperScrim != light.wallpaperScrim)
    }
}
