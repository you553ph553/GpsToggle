package com.example

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateCheckResult {
    data object Idle : UpdateCheckResult
    data object Checking : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(val versionTag: String, val releaseUrl: String) : UpdateCheckResult
    data object Failed : UpdateCheckResult
}

object UpdateChecker {

    const val GITHUB_REPO = "you553ph553/GpsToggle"
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 5_000

    /**
     * Checks the fixed GitHub Releases repository for a newer version tag.
     * Never downloads or installs APKs directly — callers open the release page via ACTION_VIEW.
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

            if (isNewerVersion(remoteTag = tagName, currentVersion = currentVersionName)) {
                UpdateCheckResult.UpdateAvailable(versionTag = tagName, releaseUrl = htmlUrl)
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (_: Exception) {
            UpdateCheckResult.Failed
        } finally {
            connection?.disconnect()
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
