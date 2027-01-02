package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Stores a user-picked wallpaper inside internal app storage (zero storage permissions needed
 * because selection uses Android's Photo Picker). Downscales images to avoid OOM on car displays.
 */
object WallpaperStorage {

    private const val WALLPAPER_FILE_NAME = "car_wallpaper.jpg"
    private const val MAX_EDGE_PX = 1920

    @Volatile
    private var cachedVersion: Long = -1L

    @Volatile
    private var cachedBitmap: Bitmap? = null

    fun wallpaperFile(context: Context): File {
        return File(context.applicationContext.filesDir, WALLPAPER_FILE_NAME)
    }

    fun hasWallpaper(context: Context): Boolean {
        val file = wallpaperFile(context)
        return file.exists() && file.length() > 0L
    }

    /**
     * Reads, rotates (EXIF), downscales, and persists the image from [sourceUri].
     * Returns true on success.
     */
    fun saveWallpaperFromUri(context: Context, sourceUri: Uri): Boolean {
        val appContext = context.applicationContext
        val resolver = appContext.contentResolver
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return false

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE_PX)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return false

            val rotationDegrees = readExifRotationDegrees(appContext, sourceUri)
            val oriented = if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val finalBitmap = scaleDownIfNeeded(oriented, MAX_EDGE_PX)
            val target = wallpaperFile(appContext)
            val temp = File(appContext.filesDir, "$WALLPAPER_FILE_NAME.tmp")
            FileOutputStream(temp).use { out ->
                if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)) {
                    finalBitmap.recycle()
                    temp.delete()
                    return false
                }
            }
            if (target.exists()) target.delete()
            val moved = temp.renameTo(target)
            if (!moved) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            finalBitmap.recycle()
            clearCache()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun deleteWallpaper(context: Context) {
        try {
            val file = wallpaperFile(context)
            if (file.exists()) file.delete()
        } catch (_: Exception) {
        }
        clearCache()
    }

    fun loadCachedBitmap(context: Context, version: Long): Bitmap? {
        if (version <= 0L && !hasWallpaper(context)) {
            clearCache()
            return null
        }
        val existing = cachedBitmap
        if (existing != null && !existing.isRecycled && cachedVersion == version) {
            return existing
        }
        return synchronized(this) {
            val recheck = cachedBitmap
            if (recheck != null && !recheck.isRecycled && cachedVersion == version) {
                return recheck
            }
            val file = wallpaperFile(context)
            if (!file.exists() || file.length() <= 0L) {
                cachedBitmap = null
                cachedVersion = version
                return null
            }
            val bmp = try {
                BitmapFactory.decodeFile(file.absolutePath)
            } catch (_: Exception) {
                null
            }
            cachedBitmap = bmp
            cachedVersion = version
            bmp
        }
    }

    fun clearCache() {
        synchronized(this) {
            cachedBitmap = null
            cachedVersion = -1L
        }
    }

    internal fun computeInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        val longest = max(width, height)
        while ((longest / sample) > maxEdge * 2) {
            sample *= 2
        }
        return sample
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val newW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Float {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }
    }
}
