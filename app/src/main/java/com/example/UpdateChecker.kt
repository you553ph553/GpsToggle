package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateCheckResult {
    data object Idle : UpdateCheckResult
    data object Checking : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(
        val versionTag: String,
        val releaseUrl: String,
        val apkDownloadUrl: String? = null,
    ) : UpdateCheckResult
    data class Downloading(
        val versionTag: String,
        val progress: Float,
        val releaseUrl: String,
        val apkDownloadUrl: String,
    ) : UpdateCheckResult
    data object Failed : UpdateCheckResult
}

sealed interface ApkInstallLaunchResult {
    data object Launched : ApkInstallLaunchResult
    data object PermissionRequired : ApkInstallLaunchResult
    data object Failed : ApkInstallLaunchResult
}

object UpdateChecker {

    const val GITHUB_REPO = "you553ph553/GpsToggle"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_REDIRECTS = 5
    private const val UPDATES_SUBDIR = "updates"
    private const val APK_FILENAME = "gps-toggle-update.apk"
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    internal fun isValidApkDownloadUrl(url: String): Boolean {
        val clean = url.trim()
        return clean.startsWith("https://github.com/$GITHUB_REPO/releases/download/") &&
            clean.endsWith(".apk", ignoreCase = true)
    }

    /**
     * Checks the fixed GitHub Releases repository for a newer version tag and extracts the
     * direct .apk release asset URL so the app can download and launch the system installer.
     */
    suspend fun checkLatestRelease(
        currentVersionName: String,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val apiUrl = URL("https://api.github.com/repos/$GITHUB_REPO/releases/latest")
            connection = (apiUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "GPS-Toggle-Android")
            }

            if (connection.responseCode !in 200..299) {
                return@withContext UpdateCheckResult.Failed
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            val htmlUrl = json.optString("html_url", "").trim()

            if (tagName.isEmpty() || !htmlUrl.startsWith("https://github.com/")) {
                return@withContext UpdateCheckResult.Failed
            }

            var apkUrl: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val candidate = asset.optString("browser_download_url", "").trim()
                    if (isValidApkDownloadUrl(candidate)) {
                        apkUrl = candidate
                        break
                    }
                }
            }

            if (isNewerVersion(remoteTag = tagName, currentVersion = currentVersionName)) {
                UpdateCheckResult.UpdateAvailable(
                    versionTag = tagName,
                    releaseUrl = htmlUrl,
                    apkDownloadUrl = apkUrl,
                )
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (_: Exception) {
            UpdateCheckResult.Failed
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Streams the APK directly from GitHub Releases into cacheDir/updates/ while reporting
     * progress in 0f..1f. Verifies ZIP/APK magic bytes ('PK') before returning the file.
     */
    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (Float) -> Unit,
    ): File? = withContext(Dispatchers.IO) {
        if (!isValidApkDownloadUrl(apkUrl)) return@withContext null

        val updatesDir = File(context.cacheDir, UPDATES_SUBDIR).apply {
            if (!exists()) mkdirs()
        }
        val targetFile = File(updatesDir, APK_FILENAME)
        val tempFile = File(updatesDir, "$APK_FILENAME.tmp")
        if (tempFile.exists()) tempFile.delete()

        var connection: HttpURLConnection? = null
        try {
            var currentUrl = apkUrl
            var redirectCount = 0

            while (true) {
                if (!currentUrl.startsWith("https://")) return@withContext null
                connection?.disconnect()
                connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("User-Agent", "GPS-Toggle-Android")
                }

                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")?.trim().orEmpty()
                    if (location.isEmpty() || redirectCount >= MAX_REDIRECTS) {
                        return@withContext null
                    }
                    currentUrl = if (location.startsWith("http")) {
                        location
                    } else {
                        URL(URL(currentUrl), location).toString()
                    }
                    redirectCount++
                    continue
                }

                if (code !in 200..299) return@withContext null
                break
            }

            val totalBytes = connection.contentLengthLong
            var downloadedBytes = 0L
            var lastReported = -1f

            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0L) {
                            val progress = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            if (progress - lastReported >= 0.02f || progress >= 1f) {
                                lastReported = progress
                                onProgress(progress)
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (downloadedBytes < 100L || !hasZipMagicHeader(tempFile)) {
                tempFile.delete()
                return@withContext null
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            targetFile
        } catch (_: Exception) {
            tempFile.delete()
            null
        } finally {
            connection?.disconnect()
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): ApkInstallLaunchResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return ApkInstallLaunchResult.Failed
        }
        return try {
            if (!context.packageManager.canRequestPackageInstalls()) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(permIntent)
                return ApkInstallLaunchResult.PermissionRequired
            }

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            ApkInstallLaunchResult.Launched
        } catch (_: Exception) {
            ApkInstallLaunchResult.Failed
        }
    }

    private fun hasZipMagicHeader(file: File): Boolean {
        return try {
            file.inputStream().use { input ->
                val header = ByteArray(2)
                input.read(header) == 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }

    internal fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = extractNumericVersionParts(remoteTag)
        val currentParts = extractNumericVersionParts(currentVersion)
        if (remoteParts.isEmpty() || currentParts.isEmpty()) return false

        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun extractNumericVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        val core = cleaned.substringBefore('-').substringBefore('+')
        return core.split('.').mapNotNull { it.trim().toIntOrNull() }
    }
}
