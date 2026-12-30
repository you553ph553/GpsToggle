package com.example

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.text.TextPaint
import androidx.annotation.DrawableRes
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.min

enum class CarTileId {
    GPS,
    WIFI,
    BLUETOOTH,
}

private data class CarTileSpec(
    val id: CarTileId,
    val label: String,
    val stateBadge: String,
    val subtitle: String,
    @DrawableRes val iconRes: Int,
    val isActive: Boolean,
    val isWarning: Boolean,
)

/**
 * Renders the full Material 3 Expressive Android Auto interface directly on the host Surface
 * inside NavigationTemplate, centered within onVisibleAreaChanged and updated live when
 * wallpaper, zoom, theme, or toggle states change.
 */
class CarSurfaceRenderer(
    private val carContext: CarContext,
) : SurfaceCallback, DefaultLifecycleObserver {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var surfaceContainer: SurfaceContainer? = null
    private var visibleArea: Rect = Rect()
    private var stableArea: Rect = Rect()
    private var hitBoxes: Map<CarTileId, RectF> = emptyMap()

    private var currentAppearance: AppearanceSettings = AppearancePreferences.getCurrentSettings(carContext)
    private var loadedWallpaperVersion: Long = -1L
    private var wallpaperBitmap: Bitmap? = null
    private var pressedTileId: CarTileId? = null

    private var observerJob: Job? = null
    private var locationObserver: ContentObserver? = null
    private var stateReceiver: BroadcastReceiver? = null

    private val displayTypeface: Typeface by lazy {
        try {
            ResourcesCompat.getFont(carContext, R.font.space_grotesk)
                ?.let { Typeface.create(it, Typeface.BOLD) }
                ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        } catch (_: Exception) {
            Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }

    private val bodyTypeface: Typeface by lazy {
        try {
            ResourcesCompat.getFont(carContext, R.font.plus_jakarta_sans)
                ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        } catch (_: Exception) {
            Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
    }

    override fun onCreate(owner: LifecycleOwner) {
        try {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
        } catch (_: Exception) {
        }
        startAppearanceObservation()
    }

    override fun onStart(owner: LifecycleOwner) {
        registerSystemObservers()
        refreshWallpaperIfNeeded()
        drawSurface()
    }

    override fun onStop(owner: LifecycleOwner) {
        mainHandler.removeCallbacksAndMessages(null)
        unregisterSystemObservers()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        observerJob?.cancel()
        scope.cancel()
        recycleWallpaper()
        surfaceContainer = null
        hitBoxes = emptyMap()
    }

    fun onConfigurationUpdated() {
        drawSurface()
    }

    fun forceRedraw() {
        refreshWallpaperIfNeeded()
        drawSurface()
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        this.surfaceContainer = surfaceContainer
        refreshWallpaperIfNeeded()
        drawSurface()
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        this.surfaceContainer = null
        hitBoxes = emptyMap()
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        this.visibleArea = Rect(visibleArea)
        drawSurface()
    }

    override fun onStableAreaChanged(stableArea: Rect) {
        this.stableArea = Rect(stableArea)
        drawSurface()
    }

    override fun onClick(x: Float, y: Float) {
        val hitPadding = 12f
        val hitEntry = hitBoxes.entries.firstOrNull { (_, rect) ->
            x >= rect.left - hitPadding &&
                x <= rect.right + hitPadding &&
                y >= rect.top - hitPadding &&
                y <= rect.bottom + hitPadding
        } ?: return

        pressedTileId = hitEntry.key
        drawSurface()
        mainHandler.postDelayed({
            pressedTileId = null
            drawSurface()
        }, 160L)

        when (hitEntry.key) {
            CarTileId.GPS -> handleGpsToggle()
            CarTileId.WIFI -> handleWifiToggle()
            CarTileId.BLUETOOTH -> handleBluetoothToggle()
        }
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
        drawSurface()
    }

    private fun handleWifiToggle() {
        val result = ConnectivityController.toggleWifi(carContext)
        val msgRes = when (result) {
            is SystemToggleResult.Success -> {
                scheduleDelayedRedraw()
                if (result.requestedEnabled) R.string.snackbar_wifi_enabling else R.string.snackbar_wifi_disabling
            }
            SystemToggleResult.Failed -> R.string.snackbar_wifi_failed
            SystemToggleResult.Unavailable -> R.string.car_toast_wifi_unavailable
        }
        CarToast.makeText(carContext, carContext.getString(msgRes), CarToast.LENGTH_SHORT).show()
        drawSurface()
    }

    private fun handleBluetoothToggle() {
        val result = ConnectivityController.toggleBluetooth(carContext)
        val msgRes = when (result) {
            is SystemToggleResult.Success -> {
                scheduleDelayedRedraw()
                if (result.requestedEnabled) R.string.snackbar_bt_enabling else R.string.snackbar_bt_disabling
            }
            SystemToggleResult.Failed -> R.string.snackbar_bt_failed
            SystemToggleResult.Unavailable -> R.string.car_toast_bt_unavailable
        }
        CarToast.makeText(carContext, carContext.getString(msgRes), CarToast.LENGTH_SHORT).show()
        drawSurface()
    }

    private fun scheduleDelayedRedraw() {
        mainHandler.postDelayed({ drawSurface() }, 700L)
        mainHandler.postDelayed({ drawSurface() }, 1800L)
    }

    private fun startAppearanceObservation() {
        observerJob?.cancel()
        observerJob = scope.launch {
            AppearancePreferences.settingsFlow(carContext).collectLatest { updated ->
                val wallpaperChanged = updated.wallpaperVersion != currentAppearance.wallpaperVersion
                currentAppearance = updated
                if (wallpaperChanged) {
                    refreshWallpaperIfNeeded()
                }
                drawSurface()
            }
        }
    }

    private fun refreshWallpaperIfNeeded() {
        val targetVersion = currentAppearance.wallpaperVersion
        if (targetVersion == loadedWallpaperVersion) return

        recycleWallpaper()
        wallpaperBitmap = if (targetVersion > 0L) {
            AppearancePreferences.loadWallpaperBitmap(carContext)
        } else {
            null
        }
        loadedWallpaperVersion = targetVersion
    }

    private fun recycleWallpaper() {
        wallpaperBitmap?.let {
            if (!it.isRecycled) {
                it.recycle()
            }
        }
        wallpaperBitmap = null
    }

    private fun drawSurface() {
        val container = surfaceContainer ?: return
        val surface = container.surface ?: return
        if (!surface.isValid || container.width <= 0 || container.height <= 0) return

        var canvas: Canvas? = null
        try {
            canvas = surface.lockCanvas(null) ?: return
            renderScene(canvas, container.width, container.height)
        } catch (_: Exception) {
            // Avoid crashing if the host tears down the surface mid-frame.
        } finally {
            if (canvas != null) {
                try {
                    surface.unlockCanvasAndPost(canvas)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun renderScene(canvas: Canvas, width: Int, height: Int) {
        val palette = ExpressivePalette.resolve(carContext, carContext.isDarkMode)
        val hasWallpaper = wallpaperBitmap != null && wallpaperBitmap?.isRecycled == false

        // 1. Background fill or custom wallpaper with readability veil.
        canvas.drawColor(palette.background)
        val bmp = wallpaperBitmap
        if (bmp != null && !bmp.isRecycled) {
            drawCenterCropBitmap(canvas, bmp, width, height)
            val scrimPaint = Paint().apply {
                color = palette.wallpaperScrim
                style = Paint.Style.FILL
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
        }

        // 2. Determine centered safe rectangle from onVisibleAreaChanged.
        val safeRect = if (!visibleArea.isEmpty) {
            RectF(
                visibleArea.left.coerceAtLeast(0).toFloat(),
                visibleArea.top.coerceAtLeast(0).toFloat(),
                visibleArea.right.coerceAtMost(width).toFloat(),
                visibleArea.bottom.coerceAtMost(height).toFloat(),
            )
        } else {
            RectF(0f, 0f, width.toFloat(), height.toFloat())
        }

        if (safeRect.width() <= 0f || safeRect.height() <= 0f) {
            safeRect.set(0f, 0f, width.toFloat(), height.toFloat())
        }

        // 3. Build live tile models (GPS, Wi-Fi, Bluetooth).
        val tiles = buildTileSpecs()

        // 4. Compute responsive geometry scaled by user zoom (80% - 150%), clamped cleanly inside visibleArea.
        val zoom = currentAppearance.tileZoom.coerceIn(
            AppearancePreferences.MIN_ZOOM,
            AppearancePreferences.MAX_ZOOM,
        )
        val baseUnit = min(safeRect.width() / 3.55f, safeRect.height() * 0.62f).coerceAtLeast(100f)
        var tileW = baseUnit * 0.94f * zoom
        var tileH = baseUnit * 1.02f * zoom
        var gap = (baseUnit * 0.14f * zoom).coerceAtLeast(14f)

        val maxClusterW = safeRect.width() * 0.92f
        val maxClusterH = safeRect.height() * 0.84f
        val rawClusterW = tileW * 3f + gap * 2f

        val fitScale = min(
            if (rawClusterW > maxClusterW) maxClusterW / rawClusterW else 1f,
            if (tileH > maxClusterH) maxClusterH / tileH else 1f,
        )
        tileW *= fitScale
        tileH *= fitScale
        gap *= fitScale

        val totalW = tileW * 3f + gap * 2f
        val startX = safeRect.centerX() - totalW / 2f
        val topY = safeRect.centerY() - tileH / 2f

        val newHitBoxes = mutableMapOf<CarTileId, RectF>()
        tiles.forEachIndexed { index, spec ->
            val left = startX + index * (tileW + gap)
            val rect = RectF(left, topY, left + tileW, topY + tileH)
            newHitBoxes[spec.id] = rect

            val drawRect = if (pressedTileId == spec.id) {
                val insetX = tileW * 0.03f
                val insetY = tileH * 0.03f
                RectF(rect.left + insetX, rect.top + insetY, rect.right - insetX, rect.bottom - insetY)
            } else {
                rect
            }

            drawExpressiveTile(canvas, drawRect, spec, palette, hasWallpaper)
        }
        hitBoxes = newHitBoxes
    }

    private fun buildTileSpecs(): List<CarTileSpec> {
        val loc = LocationController.readStatus(carContext)
        val conn = ConnectivityController.readStatus(carContext)

        val gpsTile = CarTileSpec(
            id = CarTileId.GPS,
            label = carContext.getString(R.string.toggle_gps_short),
            stateBadge = when {
                !loc.hasWriteSecureSettings -> carContext.getString(R.string.badge_adb)
                loc.isEnabled -> carContext.getString(R.string.badge_on)
                else -> carContext.getString(R.string.badge_off)
            },
            subtitle = when {
                !loc.hasWriteSecureSettings -> carContext.getString(R.string.car_status_adb_required)
                loc.isEnabled -> carContext.getString(R.string.car_status_on)
                else -> carContext.getString(R.string.car_status_off)
            },
            iconRes = if (loc.isEnabled) R.drawable.ic_gps_tile_on else R.drawable.ic_gps_tile_off,
            isActive = loc.isEnabled,
            isWarning = !loc.hasWriteSecureSettings,
        )

        val wifiActive = conn.isWifiEnabled || conn.wifiPhase == TogglePhase.TURNING_ON
        val wifiTile = CarTileSpec(
            id = CarTileId.WIFI,
            label = carContext.getString(R.string.toggle_wifi_title),
            stateBadge = when (conn.wifiPhase) {
                TogglePhase.ON -> carContext.getString(R.string.badge_on)
                TogglePhase.OFF -> carContext.getString(R.string.badge_off)
                TogglePhase.TURNING_ON, TogglePhase.TURNING_OFF -> carContext.getString(R.string.badge_turning)
                TogglePhase.UNAVAILABLE -> carContext.getString(R.string.car_status_unavailable)
            },
            subtitle = when (conn.wifiPhase) {
                TogglePhase.ON -> carContext.getString(R.string.car_status_on)
                TogglePhase.OFF -> carContext.getString(R.string.car_status_off)
                TogglePhase.TURNING_ON -> carContext.getString(R.string.toggle_state_turning_on)
                TogglePhase.TURNING_OFF -> carContext.getString(R.string.toggle_state_turning_off)
                TogglePhase.UNAVAILABLE -> carContext.getString(R.string.car_status_unavailable)
            },
            iconRes = if (wifiActive) R.drawable.ic_wifi_on else R.drawable.ic_wifi_off,
            isActive = wifiActive,
            isWarning = false,
        )

        val btActive = conn.isBluetoothEnabled || conn.bluetoothPhase == TogglePhase.TURNING_ON
        val btTile = CarTileSpec(
            id = CarTileId.BLUETOOTH,
            label = carContext.getString(R.string.toggle_bluetooth_title),
            stateBadge = when (conn.bluetoothPhase) {
                TogglePhase.ON -> carContext.getString(R.string.badge_on)
                TogglePhase.OFF -> carContext.getString(R.string.badge_off)
                TogglePhase.TURNING_ON, TogglePhase.TURNING_OFF -> carContext.getString(R.string.badge_turning)
                TogglePhase.UNAVAILABLE -> carContext.getString(R.string.car_status_unavailable)
            },
            subtitle = when (conn.bluetoothPhase) {
                TogglePhase.ON -> carContext.getString(R.string.car_status_on)
                TogglePhase.OFF -> carContext.getString(R.string.car_status_off)
                TogglePhase.TURNING_ON -> carContext.getString(R.string.toggle_state_turning_on)
                TogglePhase.TURNING_OFF -> carContext.getString(R.string.toggle_state_turning_off)
                TogglePhase.UNAVAILABLE -> carContext.getString(R.string.car_status_unavailable)
            },
            iconRes = if (btActive) R.drawable.ic_bt_on else R.drawable.ic_bt_off,
            isActive = btActive,
            isWarning = false,
        )

        return listOf(gpsTile, wifiTile, btTile)
    }

    private fun drawExpressiveTile(
        canvas: Canvas,
        rect: RectF,
        spec: CarTileSpec,
        palette: ExpressiveColors,
        hasWallpaper: Boolean,
    ) {
        val minDim = min(rect.width(), rect.height())
        // Expressive morph: bold rounded squircle when ON, even softer capsule/round when OFF.
        val cornerRadius = when {
            spec.isActive -> minDim * 0.26f
            spec.isWarning -> minDim * 0.28f
            else -> minDim * 0.36f
        }

        val bgColor = when {
            spec.isWarning -> palette.warningContainer
            spec.isActive -> palette.primary
            hasWallpaper -> palette.surfaceTileOffOverWallpaper
            else -> palette.surfaceTileOff
        }
        val fgColor = when {
            spec.isWarning -> palette.onWarningContainer
            spec.isActive -> palette.onPrimary
            else -> palette.onSurface
        }
        val iconCircleBg = when {
            spec.isWarning -> Color.argb(46, Color.red(palette.warningAccent), Color.green(palette.warningAccent), Color.blue(palette.warningAccent))
            spec.isActive -> Color.argb(48, Color.red(fgColor), Color.green(fgColor), Color.blue(fgColor))
            else -> Color.argb(26, Color.red(fgColor), Color.green(fgColor), Color.blue(fgColor))
        }
        val badgeBg = when {
            spec.isWarning -> palette.warningAccent
            spec.isActive -> palette.onPrimary
            else -> Color.argb(38, Color.red(palette.onSurface), Color.green(palette.onSurface), Color.blue(palette.onSurface))
        }
        val badgeFg = when {
            spec.isWarning -> if (carContext.isDarkMode) 0xFF2B1800.toInt() else Color.WHITE
            spec.isActive -> palette.primary
            else -> palette.onSurface
        }

        // Soft elevation shadow over wallpaper.
        if (hasWallpaper || spec.isActive) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(if (carContext.isDarkMode) 75 else 38, 0, 0, 0)
                style = Paint.Style.FILL
            }
            val shadowRect = RectF(rect.left, rect.top + minDim * 0.03f, rect.right, rect.bottom + minDim * 0.035f)
            canvas.drawRoundRect(shadowRect, cornerRadius, cornerRadius, shadowPaint)
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, fillPaint)

        // Subtle crisp outline for OFF tiles or high-contrast readability over wallpaper.
        if (!spec.isActive) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (spec.isWarning) palette.warningAccent else palette.outlineVariant
                style = Paint.Style.STROKE
                strokeWidth = (minDim * 0.012f).coerceAtLeast(2f)
            }
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, strokePaint)
        }

        val centerX = rect.centerX()

        // Icon badge at upper center.
        val iconContainerR = minDim * 0.19f
        val iconCenterY = rect.top + rect.height() * 0.30f
        val iconCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = iconCircleBg
            style = Paint.Style.FILL
        }
        val iconShapeRadius = if (spec.isActive) iconContainerR * 0.64f else iconContainerR
        val iconRect = RectF(
            centerX - iconContainerR,
            iconCenterY - iconContainerR,
            centerX + iconContainerR,
            iconCenterY + iconContainerR,
        )
        canvas.drawRoundRect(iconRect, iconShapeRadius, iconShapeRadius, iconCirclePaint)

        val iconSize = (iconContainerR * 1.12f).toInt()
        val drawable = ContextCompat.getDrawable(carContext, spec.iconRes)?.mutate()
        if (drawable != null) {
            val iconTint = if (spec.isWarning) palette.warningAccent else fgColor
            drawable.colorFilter = PorterDuffColorFilter(iconTint, PorterDuff.Mode.SRC_IN)
            drawable.setBounds(
                (centerX - iconSize / 2f).toInt(),
                (iconCenterY - iconSize / 2f).toInt(),
                (centerX + iconSize / 2f).toInt(),
                (iconCenterY + iconSize / 2f).toInt(),
            )
            drawable.draw(canvas)
        }

        // Bold title text.
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            textSize = minDim * 0.135f
            typeface = displayTypeface
            textAlign = Paint.Align.CENTER
        }
        val titleY = rect.top + rect.height() * 0.63f - (titlePaint.descent() + titlePaint.ascent()) / 2f
        canvas.drawText(spec.label, centerX, titleY, titlePaint)

        // High-contrast ON / OFF / ADB pill badge.
        val badgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = badgeFg
            textSize = minDim * 0.088f
            typeface = Typeface.create(bodyTypeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val badgeTextW = badgeTextPaint.measureText(spec.stateBadge)
        val badgeH = minDim * 0.165f
        val badgeW = (badgeTextW + minDim * 0.16f).coerceAtLeast(minDim * 0.34f)
        val badgeCenterY = rect.top + rect.height() * 0.83f
        val badgeRect = RectF(
            centerX - badgeW / 2f,
            badgeCenterY - badgeH / 2f,
            centerX + badgeW / 2f,
            badgeCenterY + badgeH / 2f,
        )
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = badgeBg
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(badgeRect, badgeH / 2f, badgeH / 2f, badgePaint)
        val badgeTextY = badgeCenterY - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
        canvas.drawText(spec.stateBadge, centerX, badgeTextY, badgeTextPaint)
    }

    private fun drawCenterCropBitmap(canvas: Canvas, bitmap: Bitmap, targetW: Int, targetH: Int) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        if (bw <= 0f || bh <= 0f) return

        val scale = maxOf(targetW / bw, targetH / bh)
        val dx = (targetW - bw * scale) / 2f
        val dy = (targetH - bh * scale) / 2f

        val matrix = Matrix().apply {
            postScale(scale, scale)
            postTranslate(dx, dy)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, matrix, paint)
    }

    private fun registerSystemObservers() {
        if (locationObserver == null) {
            val observer = object : ContentObserver(mainHandler) {
                override fun onChange(selfChange: Boolean) {
                    drawSurface()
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
                    drawSurface()
                }
            }
            val filter = IntentFilter().apply {
                addAction(LocationManager.MODE_CHANGED_ACTION)
                addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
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

    private fun unregisterSystemObservers() {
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
