package com.example

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ClockStyle {
    DIGITAL,
    ANALOG,
}

enum class ClockDigitalLayout {
    AUTO,
    STACKED,
    HORIZONTAL,
}

enum class ClockShape {
    SQUIRCLE,
    CIRCLE,
    PILL,
    COOKIE,
    CLOVER,
}

data class AppearanceSettings(
    val tileZoom: Float = AppearancePreferences.DEFAULT_ZOOM,
    val clockStyle: ClockStyle = ClockStyle.DIGITAL,
    val clockDigitalLayout: ClockDigitalLayout = ClockDigitalLayout.AUTO,
    val clockShowDate: Boolean = true,
    val clockShape: ClockShape = ClockShape.SQUIRCLE,
    val clockShowSeconds: Boolean = false,
)

/**
 * Shared live preferences store synchronized between phone UI and Android Auto SurfaceRenderer
 * via StateFlow so tile zoom and clock customization apply immediately without restarting the car app.
 */
object AppearancePreferences {

    private const val PREFS_NAME = "gps_toggle_prefs"
    private const val KEY_TILE_ZOOM = "tile_zoom"
    private const val KEY_CLOCK_STYLE = "clock_style"
    private const val KEY_CLOCK_LAYOUT = "clock_digital_layout"
    private const val KEY_CLOCK_SHOW_DATE = "clock_show_date"
    private const val KEY_CLOCK_SHAPE = "clock_shape"
    private const val KEY_CLOCK_SHOW_SECONDS = "clock_show_seconds"

    const val MIN_ZOOM = 0.8f
    const val MAX_ZOOM = 1.5f
    const val DEFAULT_ZOOM = 1.0f

    @Volatile
    private var initialized = false
    private val _settings = MutableStateFlow(AppearanceSettings())

    fun settingsFlow(context: Context): StateFlow<AppearanceSettings> {
        ensureInitialized(context.applicationContext)
        return _settings.asStateFlow()
    }

    fun getCurrentSettings(context: Context): AppearanceSettings {
        ensureInitialized(context.applicationContext)
        return _settings.value
    }

    fun setTileZoom(context: Context, rawZoom: Float) {
        update(context) { prefs, current ->
            val clamped = rawZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
            prefs.edit().putFloat(KEY_TILE_ZOOM, clamped).apply()
            current.copy(tileZoom = clamped)
        }
    }

    fun setClockStyle(context: Context, style: ClockStyle) {
        update(context) { prefs, current ->
            prefs.edit().putString(KEY_CLOCK_STYLE, style.name).apply()
            current.copy(clockStyle = style)
        }
    }

    fun setClockDigitalLayout(context: Context, layout: ClockDigitalLayout) {
        update(context) { prefs, current ->
            prefs.edit().putString(KEY_CLOCK_LAYOUT, layout.name).apply()
            current.copy(clockDigitalLayout = layout)
        }
    }

    fun setClockShowDate(context: Context, showDate: Boolean) {
        update(context) { prefs, current ->
            prefs.edit().putBoolean(KEY_CLOCK_SHOW_DATE, showDate).apply()
            current.copy(clockShowDate = showDate)
        }
    }

    fun setClockShape(context: Context, shape: ClockShape) {
        update(context) { prefs, current ->
            prefs.edit().putString(KEY_CLOCK_SHAPE, shape.name).apply()
            current.copy(clockShape = shape)
        }
    }

    fun setClockShowSeconds(context: Context, showSeconds: Boolean) {
        update(context) { prefs, current ->
            prefs.edit().putBoolean(KEY_CLOCK_SHOW_SECONDS, showSeconds).apply()
            current.copy(clockShowSeconds = showSeconds)
        }
    }

    private fun update(
        context: Context,
        transform: (android.content.SharedPreferences, AppearanceSettings) -> AppearanceSettings,
    ) {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _settings.value = transform(prefs, _settings.value)
    }

    private fun ensureInitialized(appContext: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedZoom = prefs.getFloat(KEY_TILE_ZOOM, DEFAULT_ZOOM).coerceIn(MIN_ZOOM, MAX_ZOOM)
            val savedStyle = prefs.getString(KEY_CLOCK_STYLE, null)
                ?.let { raw -> ClockStyle.entries.firstOrNull { it.name == raw } }
                ?: ClockStyle.DIGITAL
            val savedLayout = prefs.getString(KEY_CLOCK_LAYOUT, null)
                ?.let { raw -> ClockDigitalLayout.entries.firstOrNull { it.name == raw } }
                ?: ClockDigitalLayout.AUTO
            val savedShowDate = prefs.getBoolean(KEY_CLOCK_SHOW_DATE, true)
            val savedShape = prefs.getString(KEY_CLOCK_SHAPE, null)
                ?.let { raw -> ClockShape.entries.firstOrNull { it.name == raw } }
                ?: ClockShape.SQUIRCLE
            val savedShowSeconds = prefs.getBoolean(KEY_CLOCK_SHOW_SECONDS, false)

            _settings.value = AppearanceSettings(
                tileZoom = savedZoom,
                clockStyle = savedStyle,
                clockDigitalLayout = savedLayout,
                clockShowDate = savedShowDate,
                clockShape = savedShape,
                clockShowSeconds = savedShowSeconds,
            )
            initialized = true
        }
    }
}
