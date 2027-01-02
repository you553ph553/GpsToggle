package com.example

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ClockStyle {
    DIGITAL,
    ANALOG,
}

enum class ClockFace {
    MOTO_OVERLAP,
    MOTO_LAYERED,
    MOTO_RING,
    MOTO_POSTER,
    GLASS,
    MINIMAL,
}

enum class ClockColorTheme {
    SKY,
    DYNAMIC,
    OCEAN,
    CORAL,
    EMERALD,
    AMETHYST,
    AMBER,
    MONO,
}

enum class ClockAnalogHands {
    CAPSULE,
    NEEDLE,
    MODERN,
}

enum class ClockTimeFormat {
    AUTO,
    H24,
    H12,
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
    val clockStyle: ClockStyle = ClockStyle.ANALOG,
    val clockFace: ClockFace = ClockFace.MOTO_OVERLAP,
    val clockColorTheme: ClockColorTheme = ClockColorTheme.SKY,
    val clockAnalogHands: ClockAnalogHands = ClockAnalogHands.CAPSULE,
    val clockTimeFormat: ClockTimeFormat = ClockTimeFormat.AUTO,
    val clockDigitalLayout: ClockDigitalLayout = ClockDigitalLayout.AUTO,
    val clockShowDate: Boolean = false,
    val clockShape: ClockShape = ClockShape.SQUIRCLE,
    val clockShowSeconds: Boolean = false,
    val clockShowNumerals: Boolean = false,
    val clockOpacity: Float = AppearancePreferences.DEFAULT_CLOCK_OPACITY,
    val wallpaperVersion: Long = 0L,
    val wallpaperDim: Float = AppearancePreferences.DEFAULT_WALLPAPER_DIM,
)

/**
 * Shared live preferences store synchronized between phone UI and Android Auto SurfaceRenderer
 * via StateFlow so tile zoom, clock customization, and wallpaper apply immediately.
 */
object AppearancePreferences {

    private const val PREFS_NAME = "gps_toggle_prefs"
    private const val KEY_TILE_ZOOM = "tile_zoom"
    private const val KEY_CLOCK_STYLE = "clock_style"
    private const val KEY_CLOCK_FACE = "clock_face"
    private const val KEY_CLOCK_COLOR_THEME = "clock_color_theme"
    private const val KEY_CLOCK_ANALOG_HANDS = "clock_analog_hands"
    private const val KEY_CLOCK_TIME_FORMAT = "clock_time_format"
    private const val KEY_CLOCK_LAYOUT = "clock_digital_layout"
    private const val KEY_CLOCK_SHOW_DATE = "clock_show_date"
    private const val KEY_CLOCK_SHAPE = "clock_shape"
    private const val KEY_CLOCK_SHOW_SECONDS = "clock_show_seconds"
    private const val KEY_CLOCK_SHOW_NUMERALS = "clock_show_numerals"
    private const val KEY_CLOCK_OPACITY = "clock_opacity"
    private const val KEY_WALLPAPER_VERSION = "wallpaper_version"
    private const val KEY_WALLPAPER_DIM = "wallpaper_dim"

    const val MIN_ZOOM = 0.8f
    const val MAX_ZOOM = 1.5f
    const val DEFAULT_ZOOM = 1.0f

    const val MIN_CLOCK_OPACITY = 0.35f
    const val MAX_CLOCK_OPACITY = 1.0f
    const val DEFAULT_CLOCK_OPACITY = 1.0f

    const val MIN_WALLPAPER_DIM = 0.0f
    const val MAX_WALLPAPER_DIM = 0.75f
    const val DEFAULT_WALLPAPER_DIM = 0.35f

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

    fun setClockFace(context: Context, face: ClockFace) {
        update(context) { prefs, current ->
            prefs.edit().putString(KEY_CLOCK_FACE, face.name).apply()
            current.copy(clockFace = face)
        }
    }

    fun setClockColorTheme(context: Context, theme: ClockColorTheme) {
        update(context) { prefs, current ->
            prefs.edit().putString(KEY_CLOCK_COLOR_THEME, theme.name).apply()
            current.copy(clockColorTheme = theme)
        }
    }

    fun setClockAnalogHands(context: Context, hands: ClockAnalogHands) {
        update(context) { prefs, current ->
            prefs.edit().putString(KEY_CLOCK_ANALOG_HANDS, hands.name).apply()
            current.copy(clockAnalogHands = hands)
        }
    }

    fun setClockTimeFormat(context: Context, format: ClockTimeFormat) {
        update(context) { prefs, current ->
            prefs.edit().putString(KEY_CLOCK_TIME_FORMAT, format.name).apply()
            current.copy(clockTimeFormat = format)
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

    fun setClockShowNumerals(context: Context, showNumerals: Boolean) {
        update(context) { prefs, current ->
            prefs.edit().putBoolean(KEY_CLOCK_SHOW_NUMERALS, showNumerals).apply()
            current.copy(clockShowNumerals = showNumerals)
        }
    }

    fun setClockOpacity(context: Context, rawOpacity: Float) {
        update(context) { prefs, current ->
            val clamped = rawOpacity.coerceIn(MIN_CLOCK_OPACITY, MAX_CLOCK_OPACITY)
            prefs.edit().putFloat(KEY_CLOCK_OPACITY, clamped).apply()
            current.copy(clockOpacity = clamped)
        }
    }

    fun bumpWallpaperVersion(context: Context, hasWallpaper: Boolean) {
        update(context) { prefs, current ->
            val newVersion = if (hasWallpaper) maxOf(System.currentTimeMillis(), current.wallpaperVersion + 1L) else 0L
            prefs.edit().putLong(KEY_WALLPAPER_VERSION, newVersion).apply()
            current.copy(wallpaperVersion = newVersion)
        }
    }

    fun setWallpaperDim(context: Context, rawDim: Float) {
        update(context) { prefs, current ->
            val clamped = rawDim.coerceIn(MIN_WALLPAPER_DIM, MAX_WALLPAPER_DIM)
            prefs.edit().putFloat(KEY_WALLPAPER_DIM, clamped).apply()
            current.copy(wallpaperDim = clamped)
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
                ?: ClockStyle.ANALOG
            val savedFace = prefs.getString(KEY_CLOCK_FACE, null)
                ?.let { raw -> ClockFace.entries.firstOrNull { it.name == raw } }
                ?: ClockFace.MOTO_OVERLAP
            val savedColorTheme = prefs.getString(KEY_CLOCK_COLOR_THEME, null)
                ?.let { raw -> ClockColorTheme.entries.firstOrNull { it.name == raw } }
                ?: ClockColorTheme.SKY
            val savedAnalogHands = prefs.getString(KEY_CLOCK_ANALOG_HANDS, null)
                ?.let { raw -> ClockAnalogHands.entries.firstOrNull { it.name == raw } }
                ?: ClockAnalogHands.CAPSULE
            val savedTimeFormat = prefs.getString(KEY_CLOCK_TIME_FORMAT, null)
                ?.let { raw -> ClockTimeFormat.entries.firstOrNull { it.name == raw } }
                ?: ClockTimeFormat.AUTO
            val savedLayout = prefs.getString(KEY_CLOCK_LAYOUT, null)
                ?.let { raw -> ClockDigitalLayout.entries.firstOrNull { it.name == raw } }
                ?: ClockDigitalLayout.AUTO
            val savedShowDate = prefs.getBoolean(KEY_CLOCK_SHOW_DATE, false)
            val savedShape = prefs.getString(KEY_CLOCK_SHAPE, null)
                ?.let { raw -> ClockShape.entries.firstOrNull { it.name == raw } }
                ?: ClockShape.SQUIRCLE
            val savedShowSeconds = prefs.getBoolean(KEY_CLOCK_SHOW_SECONDS, false)
            val savedShowNumerals = prefs.getBoolean(KEY_CLOCK_SHOW_NUMERALS, false)
            val savedOpacity = prefs.getFloat(KEY_CLOCK_OPACITY, DEFAULT_CLOCK_OPACITY)
                .coerceIn(MIN_CLOCK_OPACITY, MAX_CLOCK_OPACITY)
            val savedDim = prefs.getFloat(KEY_WALLPAPER_DIM, DEFAULT_WALLPAPER_DIM)
                .coerceIn(MIN_WALLPAPER_DIM, MAX_WALLPAPER_DIM)
            val savedWallpaperVersion = if (WallpaperStorage.hasWallpaper(appContext)) {
                prefs.getLong(KEY_WALLPAPER_VERSION, 1L).coerceAtLeast(1L)
            } else {
                0L
            }

            _settings.value = AppearanceSettings(
                tileZoom = savedZoom,
                clockStyle = savedStyle,
                clockFace = savedFace,
                clockColorTheme = savedColorTheme,
                clockAnalogHands = savedAnalogHands,
                clockTimeFormat = savedTimeFormat,
                clockDigitalLayout = savedLayout,
                clockShowDate = savedShowDate,
                clockShape = savedShape,
                clockShowSeconds = savedShowSeconds,
                clockShowNumerals = savedShowNumerals,
                clockOpacity = savedOpacity,
                wallpaperVersion = savedWallpaperVersion,
                wallpaperDim = savedDim,
            )
            initialized = true
        }
    }
}
