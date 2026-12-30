package com.example

import android.content.Context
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

    const val DEFAULT_GITHUB_REPO = "you553ph553/GpsToggle"
    private const val PREFS_NAME = "gps_toggle_prefs"
    private const val KEY_GITHUB_REPO = "github_repo"
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 5_000
    private val REPO_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")

    fun isValidRepoSlug(repo: String): Boolean = REPO_REGEX.matches(repo.trim())

    fun getSavedRepo(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_GITHUB_REPO, null)?.trim().orEmpty()
        return if (isValidRepoSlug(saved)) saved else DEFAULT_GITHUB_REPO
    }

    fun saveRepo(context: Context, repo: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val trimmed = repo.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_GITHUB_REPO).apply()
        } else {
            prefs.edit().putString(KEY_GITHUB_REPO, trimmed).apply()
        }
    }

    /**
     * Checks GitHub Releases API for a newer version tag.
     * Never downloads or installs APKs directly — callers open the release page via ACTION_VIEW.
     */
    suspend fun checkLatestRelease(
        repoSlug: String,
        currentVersionName: String,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanRepo = repoSlug.trim()
        if (!isValidRepoSlug(cleanRepo)) return@withContext UpdateCheckResult.Idle

        var connection: HttpURLConnection? = null
        try {
            val apiUrl = URL("https://api.github.com/repos/$cleanRepo/releases/latest")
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
