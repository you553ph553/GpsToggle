package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

sealed interface WallpaperSaveResult {
    data object Success : WallpaperSaveResult
    data class Error(val message: String) : WallpaperSaveResult
}

/**
 * Stores a user-picked wallpaper inside internal app storage (zero storage permissions needed
 * because selection uses Android's Photo Picker with a GetContent fallback).
 * Copies the source URI once to a seekable local temp file before reading EXIF/decoding
 * to avoid multi-open failures on cloud-backed and Photo Picker URIs.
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
     * Copies [sourceUri] once, applies EXIF orientation, downscales safely, and persists
     * the resulting JPEG atomically in app-internal storage.
     */
    fun saveWallpaperFromUri(context: Context, sourceUri: Uri): WallpaperSaveResult {
        val appContext = context.applicationContext
        var tempInput: File? = null
        var tempOutput: File? = null
        var decoded: Bitmap? = null
        var oriented: Bitmap? = null
        var finalBitmap: Bitmap? = null

        return try {
            val cacheDir = appContext.cacheDir.apply { if (!exists()) mkdirs() }
            val inputFile = File.createTempFile("wallpaper_src_", ".tmp", cacheDir)
            tempInput = inputFile

            val bytesCopied = copyUriToFile(appContext, sourceUri, inputFile)
            if (bytesCopied <= 0L) {
                return WallpaperSaveResult.Error("L'image sélectionnée est vide ou illisible.")
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(inputFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return WallpaperSaveResult.Error("Format d'image non pris en charge.")
            }

            val baseSample = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE_PX)
            decoded = decodeWithOomRetry(inputFile.absolutePath, baseSample)
                ?: return WallpaperSaveResult.Error("Impossible de décoder cette image.")

            val exifMatrix = readExifTransformMatrix(inputFile.absolutePath)
            oriented = if (exifMatrix != null) {
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, exifMatrix, true)
            } else {
                decoded
            }

            finalBitmap = scaleDownIfNeeded(oriented, MAX_EDGE_PX)

            val filesDir = appContext.filesDir.apply { if (!exists()) mkdirs() }
            val outFile = File(filesDir, "$WALLPAPER_FILE_NAME.tmp")
            tempOutput = outFile
            FileOutputStream(outFile).use { out ->
                if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)) {
                    return WallpaperSaveResult.Error("Échec de l'enregistrement de l'image.")
                }
                out.flush()
            }

            if (!outFile.exists() || outFile.length() <= 0L) {
                return WallpaperSaveResult.Error("Fichier de fond d'écran vide après compression.")
            }

            val target = wallpaperFile(appContext)
            if (target.exists() && !target.delete()) {
                // Fallback overwrite if delete fails on a specific filesystem state.
                outFile.copyTo(target, overwrite = true)
                outFile.delete()
            } else if (!outFile.renameTo(target)) {
                outFile.copyTo(target, overwrite = true)
                outFile.delete()
            }
            tempOutput = null

            clearCache()
            WallpaperSaveResult.Success
        } catch (e: SecurityException) {
            WallpaperSaveResult.Error("Accès refusé à cette image : ${formatThrowable(e)}")
        } catch (e: FileNotFoundException) {
            WallpaperSaveResult.Error("Image introuvable : ${formatThrowable(e)}")
        } catch (_: OutOfMemoryError) {
            WallpaperSaveResult.Error("Mémoire insuffisante pour charger cette image.")
        } catch (e: IOException) {
            WallpaperSaveResult.Error("Erreur de lecture de l'image : ${formatThrowable(e)}")
        } catch (t: Throwable) {
            WallpaperSaveResult.Error("Erreur lors du chargement : ${formatThrowable(t)}")
        } finally {
            // Recycle only transient working bitmaps (never the cached UI/car bitmap).
            if (finalBitmap != null && finalBitmap !== oriented && finalBitmap !== decoded) {
                finalBitmap.recycle()
            }
            if (oriented != null && oriented !== decoded) {
                oriented.recycle()
            }
            if (decoded != null) {
                decoded.recycle()
            }
            try {
                tempOutput?.delete()
            } catch (_: Throwable) {
            }
            try {
                tempInput?.delete()
            } catch (_: Throwable) {
            }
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
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeFile(file.absolutePath, opts)
            } catch (_: Throwable) {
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

    private fun copyUriToFile(context: Context, sourceUri: Uri, destination: File): Long {
        val resolver = context.contentResolver
        resolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(destination).use { output ->
                return input.copyTo(output)
            }
        }
        resolver.openFileDescriptor(sourceUri, "r")?.use { pfd ->
            FileInputStream(pfd.fileDescriptor).use { input ->
                FileOutputStream(destination).use { output ->
                    return input.copyTo(output)
                }
            }
        }
        throw FileNotFoundException("Flux indisponible pour l'URI sélectionnée.")
    }

    private fun decodeWithOomRetry(path: String, initialSampleSize: Int): Bitmap? {
        var sampleSize = initialSampleSize.coerceAtLeast(1)
        repeat(2) { attempt ->
            try {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                return BitmapFactory.decodeFile(path, opts)
            } catch (oom: OutOfMemoryError) {
                if (attempt == 1) throw oom
                sampleSize *= 2
            }
        }
        return null
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val newW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun readExifTransformMatrix(filePath: String): Matrix? {
        return try {
            val exif = ExifInterface(filePath)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> Matrix().apply { postRotate(90f) }
                ExifInterface.ORIENTATION_ROTATE_180 -> Matrix().apply { postRotate(180f) }
                ExifInterface.ORIENTATION_ROTATE_270 -> Matrix().apply { postRotate(270f) }
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Matrix().apply { postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> Matrix().apply { postScale(1f, -1f) }
                ExifInterface.ORIENTATION_TRANSPOSE -> Matrix().apply {
                    postRotate(90f)
                    postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> Matrix().apply {
                    postRotate(-90f)
                    postScale(-1f, 1f)
                }
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun formatThrowable(t: Throwable): String {
        return t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
    }
}
