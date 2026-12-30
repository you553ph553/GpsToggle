package com.example

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppearanceSettings(
    val tileZoom: Float = AppearancePreferences.DEFAULT_ZOOM,
)

/**
 * Shared live preferences store synchronized between phone UI and Android Auto SurfaceRenderer
 * via StateFlow so tile zoom changes apply immediately without restarting the car app.
 */
object AppearancePreferences {

    private const val PREFS_NAME = "gps_toggle_prefs"
    private const val KEY_TILE_ZOOM = "tile_zoom"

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
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        val clamped = rawZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putFloat(KEY_TILE_ZOOM, clamped).apply()
        _settings.value = _settings.value.copy(tileZoom = clamped)
    }

    private fun ensureInitialized(appContext: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedZoom = prefs.getFloat(KEY_TILE_ZOOM, DEFAULT_ZOOM).coerceIn(MIN_ZOOM, MAX_ZOOM)
            _settings.value = AppearanceSettings(tileZoom = savedZoom)
            initialized = true
        }
    }
}
