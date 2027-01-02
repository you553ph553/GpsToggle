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
    MOBILE_DATA,
    companion object {
        private const val SHIZUKU_CLIENT_ID = "car_session"
    }
}

enum class CarLayoutMode {
    SPLIT_CLOCK_ONLY,
    FULL_TOGGLES_AND_CLOCK,
}

internal fun resolveCarLayoutMode(
    surfaceWidth: Int,
    surfaceHeight: Int,
    visibleArea: Rect,
): CarLayoutMode {
    if (surfaceWidth <= 0 || surfaceHeight <= 0) {
        return CarLayoutMode.FULL_TOGGLES_AND_CLOCK
    }
    if (surfaceWidth < 520) {
        return CarLayoutMode.SPLIT_CLOCK_ONLY
    }
    if (visibleArea.isEmpty) {
        return CarLayoutMode.FULL_TOGGLES_AND_CLOCK
    }
    val visW = visibleArea.width().coerceIn(0, surfaceWidth).toFloat()
    val visH = visibleArea.height().coerceIn(0, surfaceHeight).toFloat()
    val widthRatio = visW / surfaceWidth.toFloat()
    val heightRatio = visH / surfaceHeight.toFloat()
    return if (widthRatio < 0.74f || heightRatio < 0.62f || (widthRatio * heightRatio) < 0.62f) {
        CarLayoutMode.SPLIT_CLOCK_ONLY
    } else {
        CarLayoutMode.FULL_TOGGLES_AND_CLOCK
    }
}

private data class CarHitZone(
    val rect: RectF,
)

private data class CarTileSpec(
    val id: CarTileId,
    val shapeKind: ExpressiveButtonShape,
    val labelText: String,
    @DrawableRes val iconRes: Int,
    val isActive: Boolean,
    val isWarning: Boolean,
)

/**
 * Renders an adaptive Material You Expressive Android Auto surface:
 * - Split view: large clock only (horizontal or stacked to fit the card).
 * - Full app: 2x2 grid of toggles (GPS, Wi-Fi, Bluetooth, Mobile Data) + 1x1 clock tile.
 */
class CarSurfaceRenderer(
    private val carContext: CarContext,
) : SurfaceCallback, DefaultLifecycleObserver {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var surfaceContainer: SurfaceContainer? = null
    private var visibleArea: Rect = Rect()
    private var stableArea: Rect = Rect()
    private var hitZones: Map<CarTileId, CarHitZone> = emptyMap()

    private var currentAppearance: AppearanceSettings = AppearancePreferences.getCurrentSettings(carContext)
    private var pressedTileId: CarTileId? = null

    private var observerJob: Job? = null
    private var shizukuObserverJob: Job? = null
    private var dataRefreshObserverJob: Job? = null
    private var dataBusyObserverJob: Job? = null
    private var locationObserver: ContentObserver? = null
    private var stateReceiver: BroadcastReceiver? = null

    private val clockTickRunnable = object : Runnable {
        override fun run() {
            drawSurface()
            scheduleNextClockTick()
        }
    }

    private val displayTypeface: Typeface by lazy {
        try {
            ResourcesCompat.getFont(carContext, R.font.google_sans_flex)
                ?.let { Typeface.create(it, Typeface.BOLD) }
                ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        } catch (_: Exception) {
            Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }

    override fun onCreate(owner: LifecycleOwner) {
        try {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
        } catch (_: Exception) {
        }
        ShizukuManager.retainClient(SHIZUKU_CLIENT_ID, carContext)
        startAppearanceObservation()
    }

    override fun onStart(owner: LifecycleOwner) {
        ShizukuManager.prewarm(carContext)
        registerSystemObservers()
        drawSurface()
        scheduleNextClockTick()
    }

    override fun onStop(owner: LifecycleOwner) {
        mainHandler.removeCallbacksAndMessages(null)
        unregisterSystemObservers()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        observerJob?.cancel()
        shizukuObserverJob?.cancel()
        dataRefreshObserverJob?.cancel()
        dataBusyObserverJob?.cancel()
        scope.cancel()
        ShizukuManager.releaseClient(SHIZUKU_CLIENT_ID)
        surfaceContainer = null
        hitZones = emptyMap()
    }

    fun onConfigurationUpdated() {
        drawSurface()
    }

    fun forceRedraw() {
        drawSurface()
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        this.surfaceContainer = surfaceContainer
        drawSurface()
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        this.surfaceContainer = null
        hitZones = emptyMap()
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
        val hitPadding = 16f
        val hitEntry = hitZones.entries.firstOrNull { (_, zone) ->
            x >= zone.rect.left - hitPadding &&
                x <= zone.rect.right + hitPadding &&
                y >= zone.rect.top - hitPadding &&
                y <= zone.rect.bottom + hitPadding
        } ?: return

        if (hitEntry.key == CarTileId.MOBILE_DATA && ConnectivityController.isMobileDataBusy.value) {
            return
        }

        if (hitEntry.key == CarTileId.MOBILE_DATA && ConnectivityController.isMobileDataBusy.value) {
            return
        }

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
            CarTileId.MOBILE_DATA -> handleMobileDataToggle()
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

    private fun handleMobileDataToggle() {
        if (ConnectivityController.isMobileDataBusy.value) return
        scope.launch {
            val result = ConnectivityController.toggleMobileDataViaShizuku(carContext)
            val message = when (result) {
                is MobileDataToggleResult.Success -> carContext.getString(
                    if (result.isEnabled) R.string.snackbar_data_enabled else R.string.snackbar_data_disabled
                )
                is MobileDataToggleResult.Error -> result.message
                MobileDataToggleResult.Busy -> return@launch
            }
            CarToast.makeText(carContext, message, CarToast.LENGTH_SHORT).show()
            drawSurface()
        }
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

    private fun scheduleNextClockTick() {
        mainHandler.removeCallbacks(clockTickRunnable)
        val now = System.currentTimeMillis()
        val needsSecondTicks = currentAppearance.clockShowSeconds || currentAppearance.clockFace == ClockFace.MOTO_RING
        val intervalMs = if (needsSecondTicks) 1_000L else 60_000L
        val delayMs = (intervalMs - (now % intervalMs)) + 40L
        mainHandler.postDelayed(clockTickRunnable, delayMs)
    }

    private fun startAppearanceObservation() {
        observerJob?.cancel()
        observerJob = scope.launch {
            AppearancePreferences.settingsFlow(carContext).collectLatest { updated ->
                val tickChanged = updated.clockShowSeconds != currentAppearance.clockShowSeconds ||
                    (updated.clockFace == ClockFace.MOTO_RING) != (currentAppearance.clockFace == ClockFace.MOTO_RING)
                currentAppearance = updated
                if (tickChanged) {
                    scheduleNextClockTick()
                }
                drawSurface()
            }
        }
        shizukuObserverJob?.cancel()
        shizukuObserverJob = scope.launch {
            ShizukuManager.status.collectLatest {
                drawSurface()
            }
        }
        dataRefreshObserverJob?.cancel()
        dataRefreshObserverJob = scope.launch {
            ConnectivityController.mobileDataRefreshTick.collectLatest {
                drawSurface()
            }
        }
        dataBusyObserverJob?.cancel()
        dataBusyObserverJob = scope.launch {
            ConnectivityController.isMobileDataBusy.collectLatest {
                drawSurface()
            }
        }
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

        // Clean Material You background matching the phone theme, or user-picked wallpaper.
        canvas.drawColor(palette.background)
        val wallpaperBitmap = if (currentAppearance.wallpaperVersion > 0L) {
            WallpaperStorage.loadCachedBitmap(carContext, currentAppearance.wallpaperVersion)
        } else {
            null
        }
        val hasWallpaper = wallpaperBitmap != null
        if (wallpaperBitmap != null) {
            drawCenterCropWallpaper(canvas, wallpaperBitmap, width.toFloat(), height.toFloat(), currentAppearance.wallpaperDim)
        }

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

        val layoutMode = resolveCarLayoutMode(width, height, visibleArea)
        if (layoutMode == CarLayoutMode.SPLIT_CLOCK_ONLY) {
            hitZones = emptyMap()
            drawSplitViewClock(canvas, safeRect, palette)
            return
        }

        val tiles = buildTileSpecs()

        // Balanced 50/50 split: 4 toggles centered in one half, clock centered in the other half.
        // The clock footprint matches the total size of the 4 toggles block.
        val zoom = currentAppearance.tileZoom.coerceIn(
            AppearancePreferences.MIN_ZOOM,
            AppearancePreferences.MAX_ZOOM,
        )
        val isWide = safeRect.width() >= safeRect.height()
        val slotW = if (isWide) safeRect.width() / 2f else safeRect.width()
        val slotH = if (isWide) safeRect.height() else safeRect.height() / 2f
        val maxGridW = slotW * 0.86f
        val maxGridH = slotH * 0.84f

        val baseDiameter = min(maxGridW / 2.45f, maxGridH / 2.65f).coerceAtLeast(64f)
        var diameter = baseDiameter * zoom
        var colGap = (baseDiameter * 0.36f * zoom).coerceAtLeast(18f)
        var rowGap = (baseDiameter * 0.18f * zoom).coerceAtLeast(12f)
        var labelGap = (diameter * 0.12f).coerceAtLeast(8f)
        var labelTextSize = (diameter * 0.165f).coerceAtLeast(12f)

        val cellH = diameter + labelGap + labelTextSize * 1.22f
        val rawGridW = diameter * 2f + colGap
        val rawGridH = cellH * 2f + rowGap

        val fitScale = min(
            if (rawGridW > maxGridW) maxGridW / rawGridW else 1f,
            if (rawGridH > maxGridH) maxGridH / rawGridH else 1f,
        )
        diameter *= fitScale
        colGap *= fitScale
        rowGap *= fitScale
        labelGap *= fitScale
        labelTextSize *= fitScale

        val radius = diameter / 2f
        val fittedCellH = diameter + labelGap + labelTextSize * 1.22f
        val fittedGridW = diameter * 2f + colGap
        val fittedGridH = fittedCellH * 2f + rowGap

        val gridCenterX = if (isWide) safeRect.left + slotW / 2f else safeRect.centerX()
        val gridCenterY = if (isWide) safeRect.centerY() else safeRect.top + slotH / 2f
        val gridStartX = gridCenterX - fittedGridW / 2f
        val gridStartY = gridCenterY - fittedGridH / 2f

        val newZones = mutableMapOf<CarTileId, CarHitZone>()
        tiles.forEachIndexed { index, spec ->
            val col = index % 2
            val row = index / 2
            val cx = gridStartX + radius + col * (diameter + colGap)
            val shapeCenterY = gridStartY + radius + row * (fittedCellH + rowGap)
            val isPressed = pressedTileId == spec.id
            val drawRadius = if (isPressed) radius * 0.93f else radius

            drawExpressiveButton(
                canvas = canvas,
                cx = cx,
                cy = shapeCenterY,
                radius = drawRadius,
                spec = spec,
                palette = palette,
                isPressed = isPressed,
                labelGap = labelGap,
                labelTextSize = labelTextSize,
                hasWallpaper = hasWallpaper,
            )

            val zone = RectF(
                cx - radius,
                shapeCenterY - radius,
                cx + radius,
                shapeCenterY + radius + labelGap + labelTextSize * 1.4f,
            )
            newZones[spec.id] = CarHitZone(zone)
        }
        hitZones = newZones

        val clockCenterX = if (isWide) safeRect.left + slotW + slotW / 2f else safeRect.centerX()
        val clockCenterY = if (isWide) safeRect.centerY() else safeRect.top + slotH + slotH / 2f
        val needsSquare = currentAppearance.clockFace != ClockFace.MOTO_OVERLAP && (
            currentAppearance.clockStyle == ClockStyle.ANALOG ||
                currentAppearance.clockShape == ClockShape.CIRCLE ||
                currentAppearance.clockShape == ClockShape.COOKIE ||
                currentAppearance.clockShape == ClockShape.CLOVER
            )

        val clockW: Float
        val clockH: Float
        if (needsSquare) {
            val side = min(fittedGridW, fittedGridH)
            clockW = side
            clockH = side
        } else {
            clockW = fittedGridW
            clockH = fittedGridH
        }
        val clockRect = RectF(
            clockCenterX - clockW / 2f,
            clockCenterY - clockH / 2f,
            clockCenterX + clockW / 2f,
            clockCenterY + clockH / 2f,
        )
        drawClockTile(canvas, clockRect, palette, currentAppearance)
    }

    private fun drawSplitViewClock(
        canvas: Canvas,
        safeRect: RectF,
        palette: ExpressiveColors,
    ) {
        val pad = min(safeRect.width(), safeRect.height()) * 0.08f
        val availRect = RectF(
            safeRect.left + pad,
            safeRect.top + pad,
            safeRect.right - pad,
            safeRect.bottom - pad,
        )
        if (availRect.width() <= 0f || availRect.height() <= 0f) return

        val needsSquare = currentAppearance.clockFace != ClockFace.MOTO_OVERLAP && (
            currentAppearance.clockStyle == ClockStyle.ANALOG ||
                currentAppearance.clockShape == ClockShape.CIRCLE ||
                currentAppearance.clockShape == ClockShape.COOKIE ||
                currentAppearance.clockShape == ClockShape.CLOVER
            )

        val cardRect = if (needsSquare) {
            val side = min(availRect.width(), availRect.height())
            RectF(
                availRect.centerX() - side / 2f,
                availRect.centerY() - side / 2f,
                availRect.centerX() + side / 2f,
                availRect.centerY() + side / 2f,
            )
        } else {
            availRect
        }
        MotoClockRenderer.drawClockTile(
            context = carContext,
            canvas = canvas,
            rect = cardRect,
            palette = palette,
            settings = currentAppearance,
            isDarkMode = carContext.isDarkMode,
            displayTypeface = displayTypeface,
        )
    }

    private fun drawClockTile(
        canvas: Canvas,
        rect: RectF,
        palette: ExpressiveColors,
        settings: AppearanceSettings,
    ) {
        MotoClockRenderer.drawClockTile(
            context = carContext,
            canvas = canvas,
            rect = rect,
            palette = palette,
            settings = settings,
            isDarkMode = carContext.isDarkMode,
            displayTypeface = displayTypeface,
        )
    }

    private fun buildTileSpecs(): List<CarTileSpec> {
        val loc = LocationController.readStatus(carContext)
        val conn = ConnectivityController.readStatus(carContext)

        val gpsState = when {
            !loc.hasWriteSecureSettings -> carContext.getString(R.string.badge_adb)
            loc.isEnabled -> carContext.getString(R.string.badge_on)
            else -> carContext.getString(R.string.badge_off)
        }
        val gpsTile = CarTileSpec(
            id = CarTileId.GPS,
            shapeKind = ExpressiveButtonShape.GPS_COOKIE_12,
            labelText = "${carContext.getString(R.string.toggle_gps_short)} $gpsState",
            iconRes = R.drawable.ic_gps_pin_outline,
            isActive = loc.isEnabled,
            isWarning = !loc.hasWriteSecureSettings,
        )

        val wifiActive = conn.isWifiEnabled || conn.wifiPhase == TogglePhase.TURNING_ON
        val wifiState = when (conn.wifiPhase) {
            TogglePhase.ON -> carContext.getString(R.string.badge_on)
            TogglePhase.OFF -> carContext.getString(R.string.badge_off)
            TogglePhase.TURNING_ON, TogglePhase.TURNING_OFF -> carContext.getString(R.string.badge_turning)
            TogglePhase.UNAVAILABLE -> carContext.getString(R.string.car_status_unavailable)
        }
        val wifiTile = CarTileSpec(
            id = CarTileId.WIFI,
            shapeKind = ExpressiveButtonShape.WIFI_CLOVER_4,
            labelText = "${carContext.getString(R.string.toggle_wifi_title)} $wifiState",
            iconRes = R.drawable.ic_wifi_on,
            isActive = wifiActive,
            isWarning = false,
        )

        val btActive = conn.isBluetoothEnabled || conn.bluetoothPhase == TogglePhase.TURNING_ON
        val btState = when (conn.bluetoothPhase) {
            TogglePhase.ON -> carContext.getString(R.string.badge_on)
            TogglePhase.OFF -> carContext.getString(R.string.badge_off)
            TogglePhase.TURNING_ON, TogglePhase.TURNING_OFF -> carContext.getString(R.string.badge_turning)
            TogglePhase.UNAVAILABLE -> carContext.getString(R.string.car_status_unavailable)
        }
        val btTile = CarTileSpec(
            id = CarTileId.BLUETOOTH,
            shapeKind = ExpressiveButtonShape.BT_FLOWER_8,
            labelText = "${carContext.getString(R.string.toggle_bluetooth_title)} $btState",
            iconRes = R.drawable.ic_bt_on,
            isActive = btActive,
            isWarning = false,
        )

        val shizukuStatus = ShizukuManager.refreshStatus()
        val isDataBusy = ConnectivityController.isMobileDataBusy.value
        val dataWarning = conn.isMobileDataAvailable && shizukuStatus != ShizukuStatus.READY
        val dataActive = conn.isMobileDataEnabled || conn.mobileDataPhase == TogglePhase.TURNING_ON
        val dataState = when {
            isDataBusy -> carContext.getString(R.string.badge_in_progress)
            dataWarning -> carContext.getString(R.string.badge_shizuku)
            conn.mobileDataPhase == TogglePhase.ON -> carContext.getString(R.string.badge_on)
            conn.mobileDataPhase == TogglePhase.OFF -> carContext.getString(R.string.badge_off)
            conn.mobileDataPhase == TogglePhase.TURNING_ON ||
                conn.mobileDataPhase == TogglePhase.TURNING_OFF -> carContext.getString(R.string.badge_turning)
            else -> carContext.getString(R.string.car_status_unavailable)
        }
        val dataTile = CarTileSpec(
            id = CarTileId.MOBILE_DATA,
            shapeKind = ExpressiveButtonShape.DATA_HEX_6,
            labelText = "${carContext.getString(R.string.toggle_data_title)} $dataState",
            iconRes = R.drawable.ic_mobile_data,
            isActive = dataActive,
            isWarning = dataWarning,
        )

        return listOf(gpsTile, wifiTile, btTile, dataTile)
    }

    private fun drawCenterCropWallpaper(
        canvas: Canvas,
        bitmap: Bitmap,
        canvasWidth: Float,
        canvasHeight: Float,
        dimAmount: Float,
    ) {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return
        val scale = maxOf(canvasWidth / bitmap.width.toFloat(), canvasHeight / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = (canvasWidth - drawW) / 2f
        val top = (canvasHeight - drawH) / 2f
        val dst = RectF(left, top, left + drawW, top + drawH)
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, null, dst, bmpPaint)

        val dimAlpha = (dimAmount.coerceIn(0f, 0.85f) * 255f).toInt()
        if (dimAlpha > 0) {
            canvas.drawColor(Color.argb(dimAlpha, 0, 0, 0))
        }
    }

    private fun drawExpressiveButton(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        spec: CarTileSpec,
        palette: ExpressiveColors,
        isPressed: Boolean,
        labelGap: Float,
        labelTextSize: Float,
        hasWallpaper: Boolean,
    ) {
        val isDark = carContext.isDarkMode
        val morph = if (spec.isActive || spec.isWarning) 1f else 0f

        val fillColor = when {
            spec.isWarning -> palette.warningContainer
            spec.isActive -> if (isDark) palette.primary else palette.primaryContainer
            else -> palette.surfaceTileOff
        }
        val iconColor = when {
            spec.isWarning -> palette.warningAccent
            spec.isActive -> if (isDark) palette.onPrimary else palette.onPrimaryContainer
            else -> palette.onSurfaceVariant
        }

        // Build Material You Expressive silhouette (12-lobe cookie, 4-lobe clover, 8-lobe flower, or clean circle when OFF).
        val shapePath = spec.shapeKind.buildAndroidPath(cx, cy, radius, morph)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }
        canvas.drawPath(shapePath, fillPaint)

        // Subtle crisp outline on warning state or pressed feedback wash.
        if (spec.isWarning) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.warningAccent
                style = Paint.Style.STROKE
                strokeWidth = (radius * 0.04f).coerceAtLeast(3f)
            }
            canvas.drawPath(shapePath, strokePaint)
        }
        if (isPressed) {
            val pressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(42, Color.red(iconColor), Color.green(iconColor), Color.blue(iconColor))
                style = Paint.Style.FILL
            }
            canvas.drawPath(shapePath, pressPaint)
        }

        // Centered clean icon matching the preview's bold silhouette balance.
        val iconScale = when (spec.id) {
            CarTileId.GPS -> 0.80f
            CarTileId.WIFI -> 0.72f
            CarTileId.BLUETOOTH -> 0.78f
            CarTileId.MOBILE_DATA -> 0.80f
        }
        val iconSize = (radius * iconScale).toInt()
        val drawable = ContextCompat.getDrawable(carContext, spec.iconRes)?.mutate()
        if (drawable != null) {
            drawable.colorFilter = PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN)
            drawable.setBounds(
                (cx - iconSize / 2f).toInt(),
                (cy - iconSize / 2f).toInt(),
                (cx + iconSize / 2f).toInt(),
                (cy + iconSize / 2f).toInt(),
            )
            drawable.draw(canvas)
        }

        // Clean bold Google Sans Flex label directly beneath the shape ("GPS ON", "Wi-Fi ON", "Bluetooth OFF").
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when {
                hasWallpaper && spec.isActive -> Color.WHITE
                hasWallpaper -> Color.argb(235, 240, 244, 248)
                spec.isActive -> palette.onSurface
                else -> palette.onSurfaceVariant
            }
            textSize = labelTextSize
            typeface = displayTypeface
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.01f
            if (hasWallpaper) {
                setShadowLayer(8f, 0f, 2f, Color.argb(175, 0, 0, 0))
            }
        }
        val labelTop = cy + radius + labelGap
        val labelBaseline = labelTop - labelPaint.ascent()
        canvas.drawText(spec.labelText, cx, labelBaseline, labelPaint)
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
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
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

    companion object {
        private const val SHIZUKU_CLIENT_ID = "car_session"
    }
}
