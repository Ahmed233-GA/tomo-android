package com.tomo.habits.feature.settings

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tomo.habits.R
import com.tomo.habits.feature.reminders.NotificationChannels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val isUpdateAvailable: Boolean
)

/**
 * GitHub Releases update checker & notification dispatcher for Tomo.
 * Zero API key needed (public GitHub Releases); runs strictly on [Dispatchers.IO].
 */
object AppUpdateManager {
    const val GITHUB_OWNER = "Ahmed233-GA"
    const val GITHUB_REPO = "tomo-android"
    const val RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    private const val UPDATE_NOTIFICATION_ID = 90_510

    private val json = Json { ignoreUnknownKeys = true }

    fun getInstalledVersionName(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            info.versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
    }

    suspend fun checkForUpdate(currentVersion: String): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(RELEASES_API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Tomo-Android/$currentVersion")
            }
            try {
                val cleanCurrent = normalizeVersion(currentVersion)
                val code = conn.responseCode
                if (code == 404) {
                    return@runCatching AppUpdateInfo(
                        currentVersion = cleanCurrent,
                        latestVersion = cleanCurrent,
                        releaseTitle = "Tomo v$cleanCurrent",
                        releaseNotes = "You are on the latest version.",
                        releasePageUrl = RELEASES_PAGE_URL,
                        apkDownloadUrl = null,
                        isUpdateAvailable = false
                    )
                }
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.use { s ->
                    BufferedReader(InputStreamReader(s, Charsets.UTF_8)).readText()
                }.orEmpty()
                if (code !in 200..299) error("GitHub returned HTTP $code")

                val root = json.parseToJsonElement(body).jsonObject
                val rawTag = root["tag_name"]?.jsonPrimitive?.content.orEmpty()
                val latestVersion = normalizeVersion(rawTag).ifBlank { cleanCurrent }
                val title = root["name"]?.jsonPrimitive?.content.orEmpty()
                    .ifBlank { "Tomo v$latestVersion" }
                val notes = root["body"]?.jsonPrimitive?.content.orEmpty()
                    .ifBlank { "Reliability improvements and refinements." }
                val htmlUrl = root["html_url"]?.jsonPrimitive?.content.orEmpty()
                    .ifBlank { RELEASES_PAGE_URL }

                val apkUrl = root["assets"]?.jsonArray
                    ?.mapNotNull { it.jsonObject["browser_download_url"]?.jsonPrimitive?.content }
                    ?.firstOrNull { it.endsWith(".apk", ignoreCase = true) }

                val newer = isVersionNewer(latest = latestVersion, current = cleanCurrent)

                AppUpdateInfo(
                    currentVersion = cleanCurrent,
                    latestVersion = latestVersion,
                    releaseTitle = title,
                    releaseNotes = notes,
                    releasePageUrl = htmlUrl,
                    apkDownloadUrl = apkUrl,
                    isUpdateAvailable = newer
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    fun normalizeVersion(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
    }

    fun isVersionNewer(latest: String, current: String): Boolean {
        val lParts = normalizeVersion(latest).split('.').map { it.toIntOrNull() ?: 0 }
        val cParts = normalizeVersion(current).split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(lParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val l = lParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }

    fun openUpdateOnGitHub(context: Context, info: AppUpdateInfo) {
        val targetUrl = info.releasePageUrl.ifBlank { RELEASES_PAGE_URL }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun postUpdateNotification(context: Context, info: AppUpdateInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val channelId = NotificationChannels.ensureUpdatesChannel(context)
        val targetUrl = info.releasePageUrl.ifBlank { RELEASES_PAGE_URL }
        val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            UPDATE_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val summaryLine = "Tap to download on GitHub — your habits & settings stay saved."
        val expandedBody = buildString {
            append("Tomo v${info.latestVersion} is ready to install.\n")
            append(info.releaseNotes.trim().take(200))
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_tomo)
            .setContentTitle("Tomo v${info.latestVersion} is available")
            .setContentText(summaryLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedBody))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION_ID, notification)
        }
    }
}
