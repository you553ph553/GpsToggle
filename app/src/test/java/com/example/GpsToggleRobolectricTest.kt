package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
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
    fun `app metadata, package name, and sdk targets match requirements`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("AAToggles", app.getString(R.string.app_name))
        assertEquals("AAToggles", app.getString(R.string.tile_label))
        assertEquals("com.youssef.gpstoggle", app.packageName)
        assertEquals(28, app.applicationInfo.targetSdkVersion)
        assertEquals(26, app.applicationInfo.minSdkVersion)
        assertEquals("3.2", BuildConfig.VERSION_NAME)
        assertEquals(32, BuildConfig.VERSION_CODE)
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
    fun `navigation template requires action strip and accepts APP_ICON without refresh button`() {
        val mapActionStrip = androidx.car.app.model.ActionStrip.Builder()
            .addAction(androidx.car.app.model.Action.PAN)
            .build()

        // Confirm omitting actionStrip crashes on Car App Library 1.7.0
        var threwWithoutStrip = false
        try {
            androidx.car.app.navigation.model.NavigationTemplate.Builder()
                .setMapActionStrip(mapActionStrip)
                .build()
        } catch (_: IllegalStateException) {
            threwWithoutStrip = true
        }
        assertTrue(threwWithoutStrip)

        // Confirm Action.APP_ICON is accepted cleanly as a minimal non-refresh action
        val actionStripWithAppIcon = androidx.car.app.model.ActionStrip.Builder()
            .addAction(androidx.car.app.model.Action.APP_ICON)
            .build()
        val template = androidx.car.app.navigation.model.NavigationTemplate.Builder()
            .setActionStrip(actionStripWithAppIcon)
            .setMapActionStrip(mapActionStrip)
            .build()
        assertEquals(1, template.actionStrip?.actions?.size)
        assertEquals(androidx.car.app.model.Action.TYPE_APP_ICON, template.actionStrip?.actions?.first()?.type)
    }

    @Test
    fun `clock preferences persist style, face, colors, hands, format, layout, shape, numerals, opacity, date, and seconds`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        AppearancePreferences.setClockStyle(app, ClockStyle.ANALOG)
        AppearancePreferences.setClockFace(app, ClockFace.MOTO_POSTER)
        AppearancePreferences.setClockColorTheme(app, ClockColorTheme.CORAL)
        AppearancePreferences.setClockAnalogHands(app, ClockAnalogHands.MODERN)
        AppearancePreferences.setClockTimeFormat(app, ClockTimeFormat.H12)
        AppearancePreferences.setClockDigitalLayout(app, ClockDigitalLayout.HORIZONTAL)
        AppearancePreferences.setClockShape(app, ClockShape.COOKIE)
        AppearancePreferences.setClockShowDate(app, false)
        AppearancePreferences.setClockShowSeconds(app, true)
        AppearancePreferences.setClockShowNumerals(app, false)
        AppearancePreferences.setClockOpacity(app, 0.2f) // should clamp to MIN_CLOCK_OPACITY (0.35f)
        AppearancePreferences.setWallpaperDim(app, 1.5f) // should clamp to MAX_WALLPAPER_DIM (0.75f)

        val saved = AppearancePreferences.getCurrentSettings(app)
        assertEquals(ClockStyle.ANALOG, saved.clockStyle)
        assertEquals(ClockFace.MOTO_POSTER, saved.clockFace)
        assertEquals(ClockColorTheme.CORAL, saved.clockColorTheme)
        assertEquals(ClockAnalogHands.MODERN, saved.clockAnalogHands)
        assertEquals(ClockTimeFormat.H12, saved.clockTimeFormat)
        assertEquals(ClockDigitalLayout.HORIZONTAL, saved.clockDigitalLayout)
        assertEquals(ClockShape.COOKIE, saved.clockShape)
        assertFalse(saved.clockShowDate)
        assertTrue(saved.clockShowSeconds)
        assertFalse(saved.clockShowNumerals)
        assertEquals(AppearancePreferences.MIN_CLOCK_OPACITY, saved.clockOpacity, 0.001f)
        assertEquals(AppearancePreferences.MAX_WALLPAPER_DIM, saved.wallpaperDim, 0.001f)

        // Verify palette resolution across all faces and themes
        val baseDark = ExpressivePalette.resolve(app, isDarkMode = true)
        ClockFace.entries.forEach { face ->
            ClockColorTheme.entries.forEach { theme ->
                val resolved = ClockThemePalette.resolve(theme, face, baseDark, isDarkMode = true, opacity = 0.85f)
                assertTrue(resolved.hourColor != 0)
            }
        }
        assertEquals(2, WallpaperStorage.computeInSampleSize(4000, 3000, 1920))
        assertEquals(1, WallpaperStorage.computeInSampleSize(1920, 1080, 1920))

        // Restore defaults
        AppearancePreferences.setClockStyle(app, ClockStyle.ANALOG)
        AppearancePreferences.setClockFace(app, ClockFace.MOTO_OVERLAP)
        AppearancePreferences.setClockColorTheme(app, ClockColorTheme.SKY)
        AppearancePreferences.setClockAnalogHands(app, ClockAnalogHands.CAPSULE)
        AppearancePreferences.setClockTimeFormat(app, ClockTimeFormat.AUTO)
        AppearancePreferences.setClockDigitalLayout(app, ClockDigitalLayout.AUTO)
        AppearancePreferences.setClockShape(app, ClockShape.SQUIRCLE)
        AppearancePreferences.setClockShowDate(app, false)
        AppearancePreferences.setClockShowSeconds(app, false)
        AppearancePreferences.setClockShowNumerals(app, false)
        AppearancePreferences.setClockOpacity(app, AppearancePreferences.DEFAULT_CLOCK_OPACITY)
        AppearancePreferences.setWallpaperDim(app, AppearancePreferences.DEFAULT_WALLPAPER_DIM)
    }

    @Test
    fun `update checker uses fixed repo you553ph553 GpsToggle and compares versions`() {
        assertEquals("you553ph553/GpsToggle", UpdateChecker.GITHUB_REPO)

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
    fun `appearance preferences clamp zoom between 80 and 150 percent`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        AppearancePreferences.setTileZoom(app, 0.5f)
        assertEquals(0.8f, AppearancePreferences.getCurrentSettings(app).tileZoom, 0.001f)

        AppearancePreferences.setTileZoom(app, 1.35f)
        assertEquals(1.35f, AppearancePreferences.getCurrentSettings(app).tileZoom, 0.001f)

        AppearancePreferences.setTileZoom(app, 2.0f)
        assertEquals(1.5f, AppearancePreferences.getCurrentSettings(app).tileZoom, 0.001f)

        AppearancePreferences.setTileZoom(app, AppearancePreferences.DEFAULT_ZOOM)
        assertEquals(1.0f, AppearancePreferences.getCurrentSettings(app).tileZoom, 0.001f)
    }

    @Test
    fun `expressive palette resolves distinct light and dark Material You colors`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dark = ExpressivePalette.resolve(app, isDarkMode = true)
        val light = ExpressivePalette.resolve(app, isDarkMode = false)

        assertTrue(dark.background != light.background)
        assertTrue(dark.surfaceTileOff != light.surfaceTileOff)
        assertTrue(dark.backgroundAura != light.backgroundAura)
        assertTrue(dark.secondaryContainer != light.secondaryContainer)
    }

    @Test
    fun `expressive button shapes generate non-empty android and compose paths`() {
        assertEquals(4, ExpressiveButtonShape.entries.size)
        ExpressiveButtonShape.entries.forEach { shape ->
            val onPath = shape.buildAndroidPath(cx = 100f, cy = 100f, outerRadius = 80f, morph = 1f)
            val offPath = shape.buildAndroidPath(cx = 100f, cy = 100f, outerRadius = 80f, morph = 0f)
            val composePath = shape.buildComposePath(cx = 100f, cy = 100f, outerRadius = 80f, morph = 1f)
            assertFalse(onPath.isEmpty)
            assertFalse(offPath.isEmpty)
            assertFalse(composePath.isEmpty)
        }
    }

    @Test
    fun `shizuku provider is registered with required authority and permissions`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val pm = app.packageManager
        val pkgInfo = pm.getPackageInfo(app.packageName, PackageManager.GET_PROVIDERS)
        val provider = pkgInfo.providers?.firstOrNull {
            it.name == "rikka.shizuku.ShizukuProvider"
        }
        assertTrue("Expected rikka.shizuku.ShizukuProvider in manifest", provider != null)
        assertEquals("com.youssef.gpstoggle.shizuku", provider!!.authority)
        assertTrue(provider.exported)
        assertTrue(provider.enabled)
        assertFalse(provider.multiprocess)
        assertEquals("android.permission.INTERACT_ACROSS_USERS_FULL", provider.readPermission)
        assertEquals("android.permission.INTERACT_ACROSS_USERS_FULL", provider.writePermission)
    }

    @Test
    fun `mobile data reads only TelephonyManager isDataEnabled ignoring stale mobile_data setting`() = kotlinx.coroutines.test.runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val pm = app.packageManager
        val pkgInfo = pm.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue(perms.contains(Manifest.permission.ACCESS_NETWORK_STATE))

        val tm = app.getSystemService(android.telephony.TelephonyManager::class.java)
        // Simulate ROM where mobile_data is stuck at 1 while real isDataEnabled is false
        Settings.Global.putInt(app.contentResolver, "mobile_data", 1)
        shadowOf(tm).setDataEnabled(false)
        val offStatus = ConnectivityController.readStatus(app)
        assertTrue(offStatus.isMobileDataAvailable)
        assertFalse(offStatus.isMobileDataEnabled)
        assertEquals(TogglePhase.OFF, offStatus.mobileDataPhase)

        Settings.Global.putInt(app.contentResolver, "mobile_data", 0)
        shadowOf(tm).setDataEnabled(true)
        val onStatus = ConnectivityController.readStatus(app)
        assertTrue(onStatus.isMobileDataAvailable)
        assertTrue(onStatus.isMobileDataEnabled)
        assertEquals(TogglePhase.ON, onStatus.mobileDataPhase)

        val result = ConnectivityController.toggleMobileDataViaShizuku(app)
        assertTrue(result is MobileDataToggleResult.Error)
        assertEquals("Shizuku non démarré.", (result as MobileDataToggleResult.Error).message)
    }

    @Test
    fun `shell service rejects commands outside mobile data allowlist`() {
        val service = ShellService()
        val response = service.run("id")
        assertTrue(response.startsWith(ShellService.ERR_PREFIX))
        assertTrue(response.contains("non autorisée"))
    }

    @Test
    fun `mobile data polling stops early when target reached and respects max wait`() = kotlinx.coroutines.test.runTest {
        var readsEarly = 0
        val earlyResult = ConnectivityController.pollForMobileDataState(
            targetEnabled = true,
            intervalMs = 200L,
            maxWaitMs = 5_000L,
            readState = {
                readsEarly += 1
                readsEarly >= 3
            },
        )
        assertEquals(true, earlyResult)
        assertEquals(3, readsEarly)

        var readsImmediate = 0
        val immediateResult = ConnectivityController.pollForMobileDataState(
            targetEnabled = false,
            intervalMs = 200L,
            maxWaitMs = 5_000L,
            readState = {
                readsImmediate += 1
                false
            },
        )
        assertEquals(false, immediateResult)
        assertEquals(1, readsImmediate)

        var readsTimeout = 0
        val timeoutResult = ConnectivityController.pollForMobileDataState(
            targetEnabled = true,
            intervalMs = 200L,
            maxWaitMs = 5_000L,
            readState = {
                readsTimeout += 1
                false
            },
        )
        assertEquals(false, timeoutResult)
        // 1 initial read + 25 interval reads (5000ms / 200ms)
        assertEquals(26, readsTimeout)
    }

    @Test
    fun `wallpaper storage saves valid local file once and reports errors cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val missingFile = java.io.File(app.cacheDir, "does_not_exist.jpg")
        val missingResult = WallpaperStorage.saveWallpaperFromUri(app, android.net.Uri.fromFile(missingFile))
        assertTrue(missingResult is WallpaperSaveResult.Error)

        val validFile = java.io.File(app.cacheDir, "test_wallpaper.png")
        val bmp = android.graphics.Bitmap.createBitmap(120, 80, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.CYAN)
        java.io.FileOutputStream(validFile).use { out ->
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()

        try {
            val savedResult = WallpaperStorage.saveWallpaperFromUri(app, android.net.Uri.fromFile(validFile))
            assertTrue(savedResult is WallpaperSaveResult.Success)
            assertTrue(WallpaperStorage.hasWallpaper(app))
        } finally {
            validFile.delete()
            WallpaperStorage.deleteWallpaper(app)
        }
    }

    @Test
    fun `android auto layout selects clock only in split view and 2x2 plus clock in full screen`() {
        // Full-screen Android Auto displays (accounting for slim system rail/bar)
        assertEquals(
            CarLayoutMode.FULL_TOGGLES_AND_CLOCK,
            resolveCarLayoutMode(1280, 720, android.graphics.Rect(100, 48, 1280, 672)),
        )
        assertEquals(
            CarLayoutMode.FULL_TOGGLES_AND_CLOCK,
            resolveCarLayoutMode(1920, 720, android.graphics.Rect(110, 48, 1920, 672)),
        )
        assertEquals(
            CarLayoutMode.FULL_TOGGLES_AND_CLOCK,
            resolveCarLayoutMode(800, 480, android.graphics.Rect(80, 64, 800, 416)),
        )

        // Coolwalk split view cards
        assertEquals(
            CarLayoutMode.SPLIT_CLOCK_ONLY,
            resolveCarLayoutMode(1280, 720, android.graphics.Rect(860, 48, 1280, 672)),
        )
        assertEquals(
            CarLayoutMode.SPLIT_CLOCK_ONLY,
            resolveCarLayoutMode(1280, 720, android.graphics.Rect(860, 48, 1280, 348)),
        )
        assertEquals(
            CarLayoutMode.SPLIT_CLOCK_ONLY,
            resolveCarLayoutMode(1280, 720, android.graphics.Rect(100, 48, 860, 672)),
        )
        assertEquals(
            CarLayoutMode.SPLIT_CLOCK_ONLY,
            resolveCarLayoutMode(420, 620, android.graphics.Rect(0, 0, 420, 620)),
        )
    }

    @Test
    fun `in-app updater declares install permission, file provider, and validates apk urls`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val pm = app.packageManager

        val pkgInfo = pm.getPackageInfo(
            app.packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_PROVIDERS,
        )
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue(perms.contains(Manifest.permission.REQUEST_INSTALL_PACKAGES))

        val provider = pkgInfo.providers?.firstOrNull {
            it.authority == "com.youssef.gpstoggle.fileprovider"
        }
        assertTrue("Expected FileProvider authority com.youssef.gpstoggle.fileprovider", provider != null)
        assertFalse(provider!!.exported)
        assertTrue(provider.grantUriPermissions)

        assertTrue(
            UpdateChecker.isValidApkDownloadUrl(
                "https://github.com/you553ph553/GpsToggle/releases/download/v1.2/GPS-Toggle-v1.2.apk"
            )
        )
        assertFalse(
            UpdateChecker.isValidApkDownloadUrl(
                "http://github.com/you553ph553/GpsToggle/releases/download/v1.2/GPS-Toggle-v1.2.apk"
            )
        )
        assertFalse(
            UpdateChecker.isValidApkDownloadUrl(
                "https://evil.example.com/you553ph553/GpsToggle/releases/download/v1.2/app.apk"
            )
        )
        assertFalse(
            UpdateChecker.isValidApkDownloadUrl(
                "https://github.com/you553ph553/GpsToggle/releases/download/v1.2/notes.txt"
            )
        )
    }

    @Test
    fun `update notification triggers once per higher version and validates intent extras`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val pm = app.packageManager

        val pkgInfo = pm.getPackageInfo(
            app.packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_ACTIVITIES,
        )
        assertTrue(pkgInfo.requestedPermissions?.toSet().orEmpty().contains(Manifest.permission.POST_NOTIFICATIONS))
        val mainActivity = pkgInfo.activities?.firstOrNull { it.name == MainActivity::class.java.name }
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, mainActivity?.launchMode)

        assertTrue(UpdateNotificationManager.shouldNotifyForVersion(null, "v1.1", "1.0"))
        assertFalse(UpdateNotificationManager.shouldNotifyForVersion("v1.1", "v1.1", "1.0"))
        assertTrue(UpdateNotificationManager.shouldNotifyForVersion("v1.1", "v1.2", "1.0"))
        assertFalse(UpdateNotificationManager.shouldNotifyForVersion("v1.2", "v1.1", "1.0"))
        assertFalse(UpdateNotificationManager.shouldNotifyForVersion(null, "v1.0", "1.0"))

        val available = UpdateCheckResult.UpdateAvailable(
            versionTag = "v1.5",
            releaseUrl = "https://github.com/you553ph553/GpsToggle/releases/tag/v1.5",
            apkDownloadUrl = "https://github.com/you553ph553/GpsToggle/releases/download/v1.5/GPS-Toggle-v1.5.apk",
        )
        val intent = UpdateNotificationManager.buildUpdateIntent(app, available)
        val parsed = UpdateNotificationManager.extractUpdateFromIntent(intent)
        assertEquals(available, parsed)

        UpdateNotificationManager.clearUpdateExtras(intent)
        assertEquals(null, UpdateNotificationManager.extractUpdateFromIntent(intent))

        val untrustedApkIntent = Intent(app, MainActivity::class.java).apply {
            action = UpdateNotificationManager.ACTION_DOWNLOAD_INSTALL_UPDATE
            putExtra(UpdateNotificationManager.EXTRA_UPDATE_VERSION_TAG, "v9.9")
            putExtra(UpdateNotificationManager.EXTRA_UPDATE_RELEASE_URL, "https://github.com/you553ph553/GpsToggle/releases/tag/v9.9")
            putExtra(UpdateNotificationManager.EXTRA_UPDATE_APK_URL, "https://evil.example.com/fake.apk")
        }
        assertEquals(null, UpdateNotificationManager.extractUpdateFromIntent(untrustedApkIntent))

        // Reset deduplication state and verify posting creates channel + notification + persists tag.
        UpdateNotificationManager.setLastNotifiedTag(app, null)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifManager = app.getSystemService(NotificationManager::class.java)
        shadowOf(notifManager).setNotificationsEnabled(true)

        assertTrue(UpdateNotificationManager.maybeNotifyNewVersion(app, available, currentVersionName = "1.0"))
        assertEquals("v1.5", UpdateNotificationManager.getLastNotifiedTag(app))
        assertTrue(notifManager.getNotificationChannel(UpdateNotificationManager.CHANNEL_ID) != null)
        assertFalse(UpdateNotificationManager.maybeNotifyNewVersion(app, available, currentVersionName = "1.0"))

        val nextRelease = available.copy(
            versionTag = "v1.6",
            releaseUrl = "https://github.com/you553ph553/GpsToggle/releases/tag/v1.6",
            apkDownloadUrl = "https://github.com/you553ph553/GpsToggle/releases/download/v1.6/GPS-Toggle-v1.6.apk",
        )
        assertTrue(UpdateNotificationManager.maybeNotifyNewVersion(app, nextRelease, currentVersionName = "1.0"))
        assertEquals("v1.6", UpdateNotificationManager.getLastNotifiedTag(app))
    }
}
