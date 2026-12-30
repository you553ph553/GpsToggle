package com.example

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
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
 * Renders 3 sculpted circular Android 17 Material You toggles (GPS, Wi-Fi, Bluetooth)
 * directly on the Android Auto host Surface inside NavigationTemplate, centered within
 * onVisibleAreaChanged and styled with Google Sans Flex / Google Sans + phone dynamic colors.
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
            ResourcesCompat.getFont(carContext, R.font.google_sans_flex)
                ?.let { Typeface.create(it, Typeface.BOLD) }
                ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        } catch (_: Exception) {
            Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }

    private val bodyTypeface: Typeface by lazy {
        try {
            ResourcesCompat.getFont(carContext, R.font.google_sans)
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
        }, 170L)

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

        // 2. Material You dynamic tonal background + subtle ambient radial glow.
        canvas.drawColor(palette.background)
        val auraRadius = (maxOf(safeRect.width(), safeRect.height()) * 0.72f).coerceAtLeast(140f)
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
        val baseDiameter = min(safeRect.width() / 3.55f, safeRect.height() * 0.64f).coerceAtLeast(98f)
        var diameter = baseDiameter * zoom
        var gap = (baseDiameter * 0.17f * zoom).coerceAtLeast(18f)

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

            val isPressed = pressedTileId == spec.id
            val drawRadius = if (isPressed) radius * 0.935f else radius
            drawAndroid17CircularButton(canvas, cx, centerY, drawRadius, spec, palette, isPressed)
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

    private fun drawAndroid17CircularButton(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        spec: CarTileSpec,
        palette: ExpressiveColors,
        isPressed: Boolean,
    ) {
        val diameter = radius * 2f
        val isDark = carContext.isDarkMode

        val baseColor = when {
            spec.isWarning -> palette.warningContainer
            spec.isActive -> palette.primary
            else -> palette.surfaceTileOff
        }
        val fgColor = when {
            spec.isWarning -> palette.onWarningContainer
            spec.isActive -> palette.onPrimary
            else -> palette.onSurface
        }

        // High-contrast Android 17 inner icon disc (solid onPrimary when ON, tonal secondaryContainer when OFF).
        val iconDiscBg = when {
            spec.isWarning -> withAlpha(palette.warningAccent, 54)
            spec.isActive -> palette.onPrimary
            else -> palette.secondaryContainer
        }
        val iconTint = when {
            spec.isWarning -> palette.warningAccent
            spec.isActive -> palette.primary
            else -> palette.onPrimaryContainer
        }
        val badgeBg = when {
            spec.isWarning -> palette.warningAccent
            spec.isActive -> palette.onPrimary
            else -> withAlpha(palette.onSurface, 26)
        }
        val badgeFg = when {
            spec.isWarning -> if (isDark) 0xFF2B1800.toInt() else Color.WHITE
            spec.isActive -> palette.primary
            else -> withAlpha(palette.onSurface, 224)
        }
        val dotColor = when {
            spec.isWarning -> if (isDark) 0xFF2B1800.toInt() else Color.WHITE
            spec.isActive -> palette.primary
            else -> withAlpha(palette.onSurface, 125)
        }

        // 1. Dual-layer expressive outer tonal ring when ON (or subtle focus ring when pressed).
        if (spec.isActive) {
            val outerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(palette.primaryContainer, if (isDark) 58 else 85)
                style = Paint.Style.STROKE
                strokeWidth = (radius * 0.14f).coerceAtLeast(8f)
            }
            canvas.drawCircle(cx, cy, radius * 1.07f, outerGlowPaint)

            val crispRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(palette.primary, if (isDark) 110 else 90)
                style = Paint.Style.STROKE
                strokeWidth = (radius * 0.025f).coerceAtLeast(2.5f)
            }
            canvas.drawCircle(cx, cy, radius * 1.035f, crispRingPaint)
        }

        // 2. Sculpted elevation shadow (tinted with primary when ON for Material You depth).
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (spec.isActive) {
                withAlpha(palette.primary, if (isDark) 52 else 46)
            } else {
                Color.argb(if (isDark) 72 else 30, 0, 0, 0)
            }
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy + diameter * 0.03f, radius * 0.99f, shadowPaint)

        // 3. Diagonal tonal gradient fill (Android 17 Material You sculpted surface).
        val lightTone = blendColors(baseColor, Color.WHITE, if (isDark) 0.10f else 0.18f)
        val deepTone = blendColors(baseColor, Color.BLACK, if (spec.isActive) 0.10f else 0.04f)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - radius * 0.7f,
                cy - radius * 0.75f,
                cx + radius * 0.7f,
                cy + radius * 0.75f,
                intArrayOf(lightTone, baseColor, deepTone),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)

        // 4. Tactile inner specular highlight stroke / crisp outline.
        val rimStrokeWidth = (diameter * 0.015f).coerceAtLeast(2f)
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when {
                spec.isWarning -> withAlpha(palette.warningAccent, 185)
                spec.isActive -> Color.argb(if (isDark) 62 else 88, 255, 255, 255)
                else -> withAlpha(palette.outlineVariant, if (isDark) 150 else 175)
            }
            style = Paint.Style.STROKE
            strokeWidth = rimStrokeWidth
        }
        canvas.drawCircle(cx, cy, radius - rimStrokeWidth / 2f, rimPaint)

        // Pressed ripple wash feedback
        if (isPressed) {
            val pressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(fgColor, 36)
                style = Paint.Style.FILL
            }
            canvas.drawCircle(cx, cy, radius, pressPaint)
        }

        // 5. Morphing inner icon disc (rounded squircle when ON, pure circle when OFF).
        val iconContainerR = radius * 0.34f
        val iconCenterY = cy - radius * 0.31f
        val iconDiscPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = iconDiscBg
            style = Paint.Style.FILL
        }
        if (spec.isActive && !spec.isWarning) {
            val sqRect = RectF(
                cx - iconContainerR,
                iconCenterY - iconContainerR,
                cx + iconContainerR,
                iconCenterY + iconContainerR,
            )
            val sqCorner = iconContainerR * 0.66f
            canvas.drawRoundRect(sqRect, sqCorner, sqCorner, iconDiscPaint)
        } else {
            canvas.drawCircle(cx, iconCenterY, iconContainerR, iconDiscPaint)
        }

        val iconSize = (iconContainerR * 1.12f).toInt()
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

        // 6. Crisp Google Sans Flex display label.
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            textSize = radius * 0.245f
            typeface = displayTypeface
            textAlign = Paint.Align.CENTER
            letterSpacing = -0.02f
        }
        val titleY = cy + radius * 0.23f - (titlePaint.descent() + titlePaint.ascent()) / 2f
        canvas.drawText(spec.label, cx, titleY, titlePaint)

        // 7. Android 17 pill badge with live status dot + Google Sans Bold text.
        val badgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = badgeFg
            textSize = radius * 0.155f
            typeface = Typeface.create(bodyTypeface, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            letterSpacing = 0.04f
        }
        val dotR = (radius * 0.046f).coerceAtLeast(3.5f)
        val dotGap = radius * 0.065f
        val textW = badgeTextPaint.measureText(spec.stateBadge)
        val contentW = dotR * 2f + dotGap + textW
        val badgeH = radius * 0.285f
        val badgeW = (contentW + radius * 0.26f).coerceAtLeast(radius * 0.66f)
        val badgeCenterY = cy + radius * 0.585f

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

        val contentStartX = cx - contentW / 2f
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dotColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(contentStartX + dotR, badgeCenterY, dotR, dotPaint)

        val badgeTextY = badgeCenterY - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
        canvas.drawText(spec.stateBadge, contentStartX + dotR * 2f + dotGap, badgeTextY, badgeTextPaint)
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun blendColors(from: Int, to: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(from) * inv + Color.red(to) * ratio).toInt().coerceIn(0, 255)
        val g = (Color.green(from) * inv + Color.green(to) * ratio).toInt().coerceIn(0, 255)
        val b = (Color.blue(from) * inv + Color.blue(to) * ratio).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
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
