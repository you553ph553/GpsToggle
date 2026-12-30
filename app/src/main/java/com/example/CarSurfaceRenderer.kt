package com.example

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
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

private data class CircleHitTarget(
    val cx: Float,
    val cy: Float,
    val radius: Float,
)

private data class CarTileSpec(
    val id: CarTileId,
    val label: String,
    val stateBadge: String,
    @DrawableRes val iconRes: Int,
    val isActive: Boolean,
    val isWarning: Boolean,
)

/**
 * Renders 3 circular Material You toggles (GPS, Wi-Fi, Bluetooth) directly on the host Surface
 * inside NavigationTemplate, centered within onVisibleAreaChanged and updated live when
 * theme, zoom, or toggle states change.
 */
class CarSurfaceRenderer(
    private val carContext: CarContext,
) : SurfaceCallback, DefaultLifecycleObserver {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var surfaceContainer: SurfaceContainer? = null
    private var visibleArea: Rect = Rect()
    private var stableArea: Rect = Rect()
    private var hitTargets: Map<CarTileId, CircleHitTarget> = emptyMap()

    private var currentAppearance: AppearanceSettings = AppearancePreferences.getCurrentSettings(carContext)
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
        drawSurface()
    }

    override fun onStop(owner: LifecycleOwner) {
        mainHandler.removeCallbacksAndMessages(null)
        unregisterSystemObservers()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        observerJob?.cancel()
        scope.cancel()
        surfaceContainer = null
        hitTargets = emptyMap()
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
        hitTargets = emptyMap()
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
        val hitPadding = 14f
        val hitEntry = hitTargets.entries.firstOrNull { (_, target) ->
            val dx = x - target.cx
            val dy = y - target.cy
            val r = target.radius + hitPadding
            dx * dx + dy * dy <= r * r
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
                currentAppearance = updated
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

        // 1. Determine centered safe rectangle from onVisibleAreaChanged.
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

        // 2. Material You dynamic tonal background + soft radial aura centered on visibleArea.
        canvas.drawColor(palette.background)
        val auraRadius = (maxOf(safeRect.width(), safeRect.height()) * 0.68f).coerceAtLeast(120f)
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                safeRect.centerX(),
                safeRect.centerY(),
                auraRadius,
                palette.backgroundAura,
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), auraPaint)

        // 3. Build live tile models (GPS, Wi-Fi, Bluetooth).
        val tiles = buildTileSpecs()

        // 4. Compute circular geometry scaled by user zoom (80% - 150%), clamped inside visibleArea.
        val zoom = currentAppearance.tileZoom.coerceIn(
            AppearancePreferences.MIN_ZOOM,
            AppearancePreferences.MAX_ZOOM,
        )
        val baseDiameter = min(safeRect.width() / 3.55f, safeRect.height() * 0.62f).coerceAtLeast(96f)
        var diameter = baseDiameter * zoom
        var gap = (baseDiameter * 0.16f * zoom).coerceAtLeast(16f)

        val maxClusterW = safeRect.width() * 0.92f
        val maxClusterH = safeRect.height() * 0.84f
        val rawClusterW = diameter * 3f + gap * 2f

        val fitScale = min(
            if (rawClusterW > maxClusterW) maxClusterW / rawClusterW else 1f,
            if (diameter > maxClusterH) maxClusterH / diameter else 1f,
        )
        diameter *= fitScale
        gap *= fitScale
        val radius = diameter / 2f

        val totalW = diameter * 3f + gap * 2f
        val startX = safeRect.centerX() - totalW / 2f
        val centerY = safeRect.centerY()

        val newTargets = mutableMapOf<CarTileId, CircleHitTarget>()
        tiles.forEachIndexed { index, spec ->
            val cx = startX + radius + index * (diameter + gap)
            newTargets[spec.id] = CircleHitTarget(cx = cx, cy = centerY, radius = radius)

            val drawRadius = if (pressedTileId == spec.id) radius * 0.93f else radius
            drawCircularToggle(canvas, cx, centerY, drawRadius, spec, palette)
        }
        hitTargets = newTargets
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
            iconRes = if (btActive) R.drawable.ic_bt_on else R.drawable.ic_bt_off,
            isActive = btActive,
            isWarning = false,
        )

        return listOf(gpsTile, wifiTile, btTile)
    }

    private fun drawCircularToggle(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        spec: CarTileSpec,
        palette: ExpressiveColors,
    ) {
        val diameter = radius * 2f

        val bgColor = when {
            spec.isWarning -> palette.warningContainer
            spec.isActive -> palette.primary
            else -> palette.surfaceTileOff
        }
        val fgColor = when {
            spec.isWarning -> palette.onWarningContainer
            spec.isActive -> palette.onPrimary
            else -> palette.onSurface
        }
        val iconCircleBg = when {
            spec.isWarning -> Color.argb(46, Color.red(palette.warningAccent), Color.green(palette.warningAccent), Color.blue(palette.warningAccent))
            spec.isActive -> Color.argb(46, Color.red(fgColor), Color.green(fgColor), Color.blue(fgColor))
            else -> palette.secondaryContainer
        }
        val iconTint = when {
            spec.isWarning -> palette.warningAccent
            spec.isActive -> fgColor
            else -> palette.onPrimaryContainer
        }
        val badgeBg = when {
            spec.isWarning -> palette.warningAccent
            spec.isActive -> palette.onPrimary
            else -> Color.argb(30, Color.red(palette.onSurface), Color.green(palette.onSurface), Color.blue(palette.onSurface))
        }
        val badgeFg = when {
            spec.isWarning -> if (carContext.isDarkMode) 0xFF2B1800.toInt() else Color.WHITE
            spec.isActive -> palette.primary
            else -> palette.onSurface
        }

        // Soft outer halo ring for active circles (Material You emphasis).
        if (spec.isActive) {
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(
                    if (carContext.isDarkMode) 70 else 95,
                    Color.red(palette.primaryContainer),
                    Color.green(palette.primaryContainer),
                    Color.blue(palette.primaryContainer),
                )
                style = Paint.Style.STROKE
                strokeWidth = (radius * 0.11f).coerceAtLeast(6f)
            }
            canvas.drawCircle(cx, cy, radius * 1.045f, haloPaint)
        }

        // Soft elevation shadow.
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(if (carContext.isDarkMode) 65 else 28, 0, 0, 0)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy + diameter * 0.025f, radius, shadowPaint)

        // Main circular fill.
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)

        // Subtle crisp outline on OFF / warning circles.
        if (!spec.isActive) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (spec.isWarning) palette.warningAccent else palette.outlineVariant
                style = Paint.Style.STROKE
                strokeWidth = (diameter * 0.015f).coerceAtLeast(2f)
            }
            canvas.drawCircle(cx, cy, radius - strokePaint.strokeWidth / 2f, strokePaint)
        }

        // Circular icon container at upper center.
        val iconContainerR = radius * 0.34f
        val iconCenterY = cy - radius * 0.30f
        val iconCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = iconCircleBg
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, iconCenterY, iconContainerR, iconCirclePaint)

        val iconSize = (iconContainerR * 1.15f).toInt()
        val drawable = ContextCompat.getDrawable(carContext, spec.iconRes)?.mutate()
        if (drawable != null) {
            drawable.colorFilter = PorterDuffColorFilter(iconTint, PorterDuff.Mode.SRC_IN)
            drawable.setBounds(
                (cx - iconSize / 2f).toInt(),
                (iconCenterY - iconSize / 2f).toInt(),
                (cx + iconSize / 2f).toInt(),
                (iconCenterY + iconSize / 2f).toInt(),
            )
            drawable.draw(canvas)
        }

        // Bold title label centered inside circle.
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            textSize = radius * 0.25f
            typeface = displayTypeface
            textAlign = Paint.Align.CENTER
        }
        val titleY = cy + radius * 0.24f - (titlePaint.descent() + titlePaint.ascent()) / 2f
        canvas.drawText(spec.label, cx, titleY, titlePaint)

        // Compact high-contrast ON / OFF / ADB pill badge.
        val badgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = badgeFg
            textSize = radius * 0.165f
            typeface = Typeface.create(bodyTypeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val badgeTextW = badgeTextPaint.measureText(spec.stateBadge)
        val badgeH = radius * 0.29f
        val badgeW = (badgeTextW + radius * 0.28f).coerceAtLeast(radius * 0.62f)
        val badgeCenterY = cy + radius * 0.59f
        val badgeRect = RectF(
            cx - badgeW / 2f,
            badgeCenterY - badgeH / 2f,
            cx + badgeW / 2f,
            badgeCenterY + badgeH / 2f,
        )
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = badgeBg
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(badgeRect, badgeH / 2f, badgeH / 2f, badgePaint)
        val badgeTextY = badgeCenterY - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
        canvas.drawText(spec.stateBadge, cx, badgeTextY, badgeTextPaint)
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
