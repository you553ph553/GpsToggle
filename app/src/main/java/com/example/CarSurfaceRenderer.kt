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
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.text.TextPaint
import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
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
        startAppearanceObservation()
    }

    override fun onStart(owner: LifecycleOwner) {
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
        scope.cancel()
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
        scope.launch {
            val result = ConnectivityController.toggleMobileDataViaShizuku(carContext)
            LocationController.requestTileUpdate(carContext)
            val message = when (result) {
                is MobileDataToggleResult.Success -> carContext.getString(
                    if (result.isEnabled) R.string.snackbar_data_enabled else R.string.snackbar_data_disabled
                )
                is MobileDataToggleResult.Error -> result.message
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
        val intervalMs = if (currentAppearance.clockShowSeconds) 1_000L else 60_000L
        val delayMs = (intervalMs - (now % intervalMs)) + 40L
        mainHandler.postDelayed(clockTickRunnable, delayMs)
    }

    private fun startAppearanceObservation() {
        observerJob?.cancel()
        observerJob = scope.launch {
            AppearancePreferences.settingsFlow(carContext).collectLatest { updated ->
                val secondsChanged = updated.clockShowSeconds != currentAppearance.clockShowSeconds
                currentAppearance = updated
                if (secondsChanged) {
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

        // Clean flat Material You background matching the phone theme.
        canvas.drawColor(palette.background)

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
        val needsSquare = currentAppearance.clockStyle == ClockStyle.ANALOG ||
            currentAppearance.clockShape == ClockShape.CIRCLE ||
            currentAppearance.clockShape == ClockShape.COOKIE ||
            currentAppearance.clockShape == ClockShape.CLOVER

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

        val needsSquare = currentAppearance.clockStyle == ClockStyle.ANALOG ||
            currentAppearance.clockShape == ClockShape.CIRCLE ||
            currentAppearance.clockShape == ClockShape.COOKIE ||
            currentAppearance.clockShape == ClockShape.CLOVER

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
        drawClockTile(canvas, cardRect, palette, currentAppearance)
    }

    private fun drawClockTile(
        canvas: Canvas,
        rect: RectF,
        palette: ExpressiveColors,
        settings: AppearanceSettings,
    ) {
        val now = Date()
        val is24h = DateFormat.is24HourFormat(carContext)
        val hourText = SimpleDateFormat(if (is24h) "HH" else "hh", Locale.getDefault()).format(now)
        val minuteText = SimpleDateFormat("mm", Locale.getDefault()).format(now)
        val secondText = SimpleDateFormat("ss", Locale.getDefault()).format(now)
        val dateText = SimpleDateFormat("EEE d MMM", Locale.getDefault())
            .format(now)
            .replace(".", "")
            .uppercase(Locale.getDefault())

        val minDim = min(rect.width(), rect.height())
        val isDark = carContext.isDarkMode
        val containerColor = if (isDark) palette.surfaceTileOff else palette.secondaryContainer
        val timeColor = palette.onSurface
        val accentColor = palette.primary
        val secondColor = palette.warningAccent
        val dateColor = palette.onSurfaceVariant

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = containerColor
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(
                if (isDark) 52 else 30,
                Color.red(accentColor),
                Color.green(accentColor),
                Color.blue(accentColor),
            )
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.014f).coerceIn(1.5f, 3.5f)
        }

        // Draw chosen clock shape silhouette
        when (settings.clockShape) {
            ClockShape.SQUIRCLE -> {
                val r = (minDim * 0.24f).coerceAtLeast(24f)
                canvas.drawRoundRect(rect, r, r, bgPaint)
                canvas.drawRoundRect(rect, r, r, strokePaint)
            }
            ClockShape.PILL -> {
                val r = minDim / 2f
                canvas.drawRoundRect(rect, r, r, bgPaint)
                canvas.drawRoundRect(rect, r, r, strokePaint)
            }
            ClockShape.CIRCLE -> {
                val r = minDim / 2f
                canvas.drawCircle(rect.centerX(), rect.centerY(), r, bgPaint)
                canvas.drawCircle(rect.centerX(), rect.centerY(), r, strokePaint)
            }
            ClockShape.COOKIE -> {
                val path = ExpressiveButtonShape.GPS_COOKIE_12.buildAndroidPath(
                    rect.centerX(),
                    rect.centerY(),
                    minDim / 2f,
                    1f,
                )
                canvas.drawPath(path, bgPaint)
                canvas.drawPath(path, strokePaint)
            }
            ClockShape.CLOVER -> {
                val path = ExpressiveButtonShape.WIFI_CLOVER_4.buildAndroidPath(
                    rect.centerX(),
                    rect.centerY(),
                    minDim / 2f,
                    1f,
                )
                canvas.drawPath(path, bgPaint)
                canvas.drawPath(path, strokePaint)
            }
        }

        if (settings.clockStyle == ClockStyle.ANALOG) {
            drawAnalogClockFace(
                canvas = canvas,
                rect = rect,
                now = now,
                dateText = dateText,
                showDate = settings.clockShowDate,
                showSeconds = settings.clockShowSeconds,
                handColor = timeColor,
                minuteColor = accentColor,
                secondColor = secondColor,
                dateColor = dateColor,
            )
            return
        }

        val useStacked = when (settings.clockDigitalLayout) {
            ClockDigitalLayout.STACKED -> true
            ClockDigitalLayout.HORIZONTAL -> false
            ClockDigitalLayout.AUTO -> rect.width() <= rect.height() * 1.18f
        }

        val cx = rect.centerX()
        if (useStacked) {
            var digitSize = min(rect.height() * 0.36f, rect.width() * 0.50f)
            val dateSize = (minDim * 0.088f).coerceIn(13f, 26f)
            val secSize = (minDim * 0.095f).coerceIn(13f, 26f)

            val hourPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = timeColor
                textSize = digitSize
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
                letterSpacing = -0.02f
            }
            val minutePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                textSize = digitSize
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
                letterSpacing = -0.02f
            }
            val maxTextWidth = rect.width() * 0.72f
            val measuredMax = maxOf(hourPaint.measureText(hourText), minutePaint.measureText(minuteText))
            if (measuredMax > maxTextWidth && measuredMax > 0f) {
                digitSize *= maxTextWidth / measuredMax
                hourPaint.textSize = digitSize
                minutePaint.textSize = digitSize
            }

            val secPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = secondColor
                textSize = secSize
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
            }
            val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = dateColor
                textSize = dateSize
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.05f
            }

            val lineHeight = digitSize * 0.85f
            val extraGap = if (settings.clockShowSeconds || settings.clockShowDate) rect.height() * 0.05f else 0f
            val secBlock = if (settings.clockShowSeconds) secSize * 0.95f else 0f
            val dateBlock = if (settings.clockShowDate) dateSize * 0.95f + (if (settings.clockShowSeconds) rect.height() * 0.025f else 0f) else 0f
            val blockHeight = lineHeight * 2f + extraGap + secBlock + dateBlock
            val topY = rect.centerY() - blockHeight / 2f

            val hourBaseline = topY - hourPaint.ascent() * 0.80f
            val minuteBaseline = hourBaseline + lineHeight
            canvas.drawText(hourText, cx, hourBaseline, hourPaint)
            canvas.drawText(minuteText, cx, minuteBaseline, minutePaint)

            var nextY = minuteBaseline + extraGap
            if (settings.clockShowSeconds) {
                nextY += secSize * 0.85f
                canvas.drawText(secondText, cx, nextY, secPaint)
            }
            if (settings.clockShowDate) {
                nextY += dateSize * 0.88f + if (settings.clockShowSeconds) rect.height() * 0.025f else 0f
                canvas.drawText(dateText, cx, nextY, datePaint)
            }
        } else {
            val fullTimeText = if (settings.clockShowSeconds) {
                "$hourText:$minuteText:$secondText"
            } else {
                "$hourText:$minuteText"
            }
            var timeSize = min(rect.height() * 0.42f, rect.width() * 0.28f)
            val dateSize = (minDim * 0.092f).coerceIn(13f, 26f)

            val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = timeColor
                textSize = timeSize
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
                letterSpacing = -0.02f
            }
            val maxTimeW = rect.width() * 0.78f
            val measuredW = timePaint.measureText(fullTimeText)
            if (measuredW > maxTimeW && measuredW > 0f) {
                timeSize *= maxTimeW / measuredW
                timePaint.textSize = timeSize
            }

            val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = dateColor
                textSize = dateSize
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.06f
            }

            val dateGap = if (settings.clockShowDate) rect.height() * 0.06f else 0f
            val totalH = timeSize * 0.78f + dateGap + if (settings.clockShowDate) dateSize * 0.88f else 0f
            val topY = rect.centerY() - totalH / 2f
            val timeBaseline = topY + timeSize * 0.76f
            canvas.drawText(fullTimeText, cx, timeBaseline, timePaint)

            if (settings.clockShowDate) {
                val dateBaseline = timeBaseline + dateGap + dateSize * 0.88f
                canvas.drawText(dateText, cx, dateBaseline, datePaint)
            }
        }
    }

    private fun drawAnalogClockFace(
        canvas: Canvas,
        rect: RectF,
        now: Date,
        dateText: String,
        showDate: Boolean,
        showSeconds: Boolean,
        handColor: Int,
        minuteColor: Int,
        secondColor: Int,
        dateColor: Int,
    ) {
        val cal = Calendar.getInstance().apply { time = now }
        val seconds = cal.get(Calendar.SECOND)
        val minutes = cal.get(Calendar.MINUTE) + seconds / 60f
        val hours = (cal.get(Calendar.HOUR) % 12) + minutes / 60f

        val cx = rect.centerX()
        val cy = rect.centerY()
        val dialRadius = min(rect.width(), rect.height()) * 0.39f

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(42, Color.red(handColor), Color.green(handColor), Color.blue(handColor))
            style = Paint.Style.STROKE
            strokeWidth = (dialRadius * 0.032f).coerceIn(2f, 5f)
        }
        canvas.drawCircle(cx, cy, dialRadius, ringPaint)

        for (i in 0 until 12) {
            val angle = (i * 30.0 - 90.0) * PI / 180.0
            val isMajor = i % 3 == 0
            val inner = dialRadius * if (isMajor) 0.76f else 0.85f
            val outer = dialRadius * 0.94f
            val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isMajor) {
                    Color.argb(220, Color.red(handColor), Color.green(handColor), Color.blue(handColor))
                } else {
                    Color.argb(95, Color.red(handColor), Color.green(handColor), Color.blue(handColor))
                }
                strokeWidth = (dialRadius * if (isMajor) 0.055f else 0.028f).coerceIn(2f, 9f)
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(
                cx + inner * cos(angle).toFloat(),
                cy + inner * sin(angle).toFloat(),
                cx + outer * cos(angle).toFloat(),
                cy + outer * sin(angle).toFloat(),
                tickPaint,
            )
        }

        if (showDate) {
            val dateSize = (dialRadius * 0.21f).coerceIn(13f, 26f)
            val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = dateColor
                textSize = dateSize
                typeface = displayTypeface
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.04f
            }
            canvas.drawText(dateText, cx, cy + dialRadius * 0.50f, datePaint)
        }

        val hourAngle = (hours * 30.0 - 90.0) * PI / 180.0
        val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = handColor
            strokeWidth = (dialRadius * 0.088f).coerceIn(5f, 15f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(
            cx,
            cy,
            cx + dialRadius * 0.48f * cos(hourAngle).toFloat(),
            cy + dialRadius * 0.48f * sin(hourAngle).toFloat(),
            hourPaint,
        )

        val minuteAngle = (minutes * 6.0 - 90.0) * PI / 180.0
        val minutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = minuteColor
            strokeWidth = (dialRadius * 0.062f).coerceIn(4f, 11f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(
            cx,
            cy,
            cx + dialRadius * 0.70f * cos(minuteAngle).toFloat(),
            cy + dialRadius * 0.70f * sin(minuteAngle).toFloat(),
            minutePaint,
        )

        if (showSeconds) {
            val secAngle = (seconds * 6.0 - 90.0) * PI / 180.0
            val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = secondColor
                strokeWidth = (dialRadius * 0.028f).coerceIn(2f, 5f)
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(
                cx - dialRadius * 0.14f * cos(secAngle).toFloat(),
                cy - dialRadius * 0.14f * sin(secAngle).toFloat(),
                cx + dialRadius * 0.78f * cos(secAngle).toFloat(),
                cy + dialRadius * 0.78f * sin(secAngle).toFloat(),
                secPaint,
            )
        }

        val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (showSeconds) secondColor else minuteColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, (dialRadius * 0.07f).coerceIn(4f, 12f), capPaint)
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
        val dataWarning = conn.isMobileDataAvailable && shizukuStatus != ShizukuStatus.READY
        val dataActive = conn.isMobileDataEnabled || conn.mobileDataPhase == TogglePhase.TURNING_ON
        val dataState = when {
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
            color = if (spec.isActive) palette.onSurface else palette.onSurfaceVariant
            textSize = labelTextSize
            typeface = displayTypeface
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.01f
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
}
