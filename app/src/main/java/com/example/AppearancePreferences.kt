package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class AppearanceSettings(
    val wallpaperPath: String? = null,
    val wallpaperVersion: Long = 0L,
    val tileZoom: Float = AppearancePreferences.DEFAULT_ZOOM,
)

/**
 * Shared live preferences store synchronized between phone UI and Android Auto SurfaceRenderer
 * via StateFlow so wallpaper and zoom changes apply immediately without restarting the car app.
 */
object AppearancePreferences {

    private const val PREFS_NAME = "gps_toggle_prefs"
    private const val KEY_WALLPAPER_VERSION = "wallpaper_version"
    private const val KEY_TILE_ZOOM = "tile_zoom"
    private const val WALLPAPER_FILENAME = "custom_wallpaper.jpg"
    private const val MAX_WALLPAPER_DIMENSION_PX = 1920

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

    suspend fun saveWallpaperFromUri(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@withContext false

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext false

            var sampleSize = 1
            while (
                bounds.outWidth / sampleSize > MAX_WALLPAPER_DIMENSION_PX ||
                bounds.outHeight / sampleSize > MAX_WALLPAPER_DIMENSION_PX
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext false

            val targetFile = wallpaperFile(appContext)
            FileOutputStream(targetFile).use { out ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            decoded.recycle()

            val newVersion = System.currentTimeMillis()
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putLong(KEY_WALLPAPER_VERSION, newVersion).apply()

            _settings.value = _settings.value.copy(
                wallpaperPath = targetFile.absolutePath,
                wallpaperVersion = newVersion,
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    fun clearWallpaper(context: Context) {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        try {
            val file = wallpaperFile(appContext)
            if (file.exists()) {
                file.delete()
            }
        } catch (_: Exception) {
        }
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putLong(KEY_WALLPAPER_VERSION, 0L).apply()
        _settings.value = _settings.value.copy(
            wallpaperPath = null,
            wallpaperVersion = 0L,
        )
    }

    fun loadWallpaperBitmap(context: Context, maxSizePx: Int = MAX_WALLPAPER_DIMENSION_PX): Bitmap? {
        return try {
            val file = wallpaperFile(context.applicationContext)
            if (!file.exists() || file.length() <= 0L) return null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (
                bounds.outWidth / sampleSize > maxSizePx ||
                bounds.outHeight / sampleSize > maxSizePx
            ) {
                sampleSize *= 2
            }

            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sampleSize },
            )
        } catch (_: Exception) {
            null
        }
    }

    fun wallpaperFile(context: Context): File = File(context.filesDir, WALLPAPER_FILENAME)

    private fun ensureInitialized(appContext: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedZoom = prefs.getFloat(KEY_TILE_ZOOM, DEFAULT_ZOOM).coerceIn(MIN_ZOOM, MAX_ZOOM)
            val file = wallpaperFile(appContext)
            val exists = file.exists() && file.length() > 0L
            val version = if (exists) {
                prefs.getLong(KEY_WALLPAPER_VERSION, file.lastModified()).coerceAtLeast(1L)
            } else {
                0L
            }
            _settings.value = AppearanceSettings(
                wallpaperPath = if (exists) file.absolutePath else null,
                wallpaperVersion = version,
                tileZoom = savedZoom,
            )
            initialized = true
        }
    }
}
