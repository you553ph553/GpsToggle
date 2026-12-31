package com.example

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object UpdateNotificationManager {

    const val CHANNEL_ID = "gps_toggle_updates"
    const val NOTIFICATION_ID_UPDATE_AVAILABLE = 4201
    const val NOTIFICATION_ID_DOWNLOADING = 4202
    const val ACTION_DOWNLOAD_INSTALL_UPDATE = "com.youssef.gpstoggle.action.DOWNLOAD_INSTALL_UPDATE"

    internal const val EXTRA_UPDATE_VERSION_TAG = "extra_update_version_tag"
    internal const val EXTRA_UPDATE_RELEASE_URL = "extra_update_release_url"
    internal const val EXTRA_UPDATE_APK_URL = "extra_update_apk_url"

    private const val PREFS_NAME = "gps_toggle_update_prefs"
    private const val KEY_LAST_NOTIFIED_TAG = "last_notified_version_tag"
    private const val REQUEST_CODE_UPDATE_TAP = 4201

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.update_notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.update_notification_channel_desc)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun canPostNotifications(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    internal fun shouldNotifyForVersion(
        lastNotifiedTag: String?,
        remoteTag: String,
        currentVersionName: String,
    ): Boolean {
        if (!UpdateChecker.isNewerVersion(remoteTag = remoteTag, currentVersion = currentVersionName)) {
            return false
        }
        if (lastNotifiedTag.isNullOrBlank()) {
            return true
        }
        return UpdateChecker.isNewerVersion(remoteTag = remoteTag, currentVersion = lastNotifiedTag)
    }

    fun buildUpdateIntent(
        context: Context,
        available: UpdateCheckResult.UpdateAvailable,
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            action = ACTION_DOWNLOAD_INSTALL_UPDATE
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_UPDATE_VERSION_TAG, available.versionTag)
            putExtra(EXTRA_UPDATE_RELEASE_URL, available.releaseUrl)
            if (!available.apkDownloadUrl.isNullOrBlank()) {
                putExtra(EXTRA_UPDATE_APK_URL, available.apkDownloadUrl)
            }
        }
    }

    fun extractUpdateFromIntent(intent: Intent?): UpdateCheckResult.UpdateAvailable? {
        if (intent == null || intent.action != ACTION_DOWNLOAD_INSTALL_UPDATE) {
            return null
        }
        val versionTag = intent.getStringExtra(EXTRA_UPDATE_VERSION_TAG)?.trim().orEmpty()
        val releaseUrl = intent.getStringExtra(EXTRA_UPDATE_RELEASE_URL)?.trim().orEmpty()
        val rawApkUrl = intent.getStringExtra(EXTRA_UPDATE_APK_URL)?.trim()

        if (versionTag.isEmpty() || !releaseUrl.startsWith("https://github.com/")) {
            return null
        }
        val validApkUrl = when {
            rawApkUrl.isNullOrEmpty() -> null
            UpdateChecker.isValidApkDownloadUrl(rawApkUrl) -> rawApkUrl
            else -> return null
        }
        return UpdateCheckResult.UpdateAvailable(
            versionTag = versionTag,
            releaseUrl = releaseUrl,
            apkDownloadUrl = validApkUrl,
        )
    }

    fun clearUpdateExtras(intent: Intent?) {
        if (intent == null || intent.action != ACTION_DOWNLOAD_INSTALL_UPDATE) return
        intent.action = Intent.ACTION_MAIN
        intent.removeExtra(EXTRA_UPDATE_VERSION_TAG)
        intent.removeExtra(EXTRA_UPDATE_RELEASE_URL)
        intent.removeExtra(EXTRA_UPDATE_APK_URL)
    }

    fun maybeNotifyNewVersion(
        context: Context,
        available: UpdateCheckResult.UpdateAvailable,
        currentVersionName: String,
        force: Boolean = false,
    ): Boolean {
        val lastTag = getLastNotifiedTag(context)
        if (!force && !shouldNotifyForVersion(lastTag, available.versionTag, currentVersionName)) {
            return false
        }
        if (!UpdateChecker.isNewerVersion(available.versionTag, currentVersionName)) {
            return false
        }
        if (!canPostNotifications(context)) {
            return false
        }

        ensureChannel(context)
        val tapIntent = buildUpdateIntent(context, available)
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_UPDATE_TAP,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_gps_tile_on)
            .setContentTitle(context.getString(R.string.update_notification_title, available.versionTag))
            .setContentText(context.getString(R.string.update_notification_body))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.update_notification_body))
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(
                R.drawable.ic_gps_tile_on,
                context.getString(R.string.update_notification_action_install),
                pendingIntent,
            )
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_UPDATE_AVAILABLE, notification)
            setLastNotifiedTag(context, available.versionTag)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showDownloadingNotification(
        context: Context,
        versionTag: String,
        progress: Float,
    ) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val percent = (progress * 100f).toInt().coerceIn(0, 100)
        val indeterminate = progress <= 0f
        val contentText = if (indeterminate) {
            context.getString(R.string.update_notification_downloading_indeterminate)
        } else {
            context.getString(R.string.update_notification_downloading_percent, percent)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_gps_tile_on)
            .setContentTitle(context.getString(R.string.update_notification_downloading_title, versionTag))
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, percent, indeterminate)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_DOWNLOADING, notification)
        } catch (_: SecurityException) {
            // Permission revoked mid-download.
        }
    }

    fun cancelUpdateNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_UPDATE_AVAILABLE)
    }

    fun cancelDownloadingNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_DOWNLOADING)
    }

    internal fun getLastNotifiedTag(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_NOTIFIED_TAG, null)
    }

    internal fun setLastNotifiedTag(context: Context, tag: String?) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_NOTIFIED_TAG, tag)
            .apply()
    }
}
