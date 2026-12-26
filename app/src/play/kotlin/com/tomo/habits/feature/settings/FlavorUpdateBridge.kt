package com.tomo.habits.feature.settings

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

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
 * Play Store flavor bridge: self-update checks and GitHub APK downloads are completely disabled
 * to comply with Google Play Device and Network Abuse policy.
 */
object FlavorUpdateBridge {
    const val supportsSelfUpdate: Boolean = false

    fun getInstalledVersionName(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            info.versionName ?: "1.2.0"
        }.getOrDefault("1.2.0")
    }

    fun schedulePeriodicIfEnabled(context: Context) {
        // No-op on Google Play flavor: Play Store manages all updates.
    }

    suspend fun checkNow(context: Context): Result<AppUpdateInfo?> = Result.success(null)

    fun openUpdate(context: Context, info: AppUpdateInfo) {
        // No-op on Google Play flavor.
    }

    fun postUpdateNotification(context: Context, info: AppUpdateInfo) {
        // No-op on Google Play flavor.
    }
}
