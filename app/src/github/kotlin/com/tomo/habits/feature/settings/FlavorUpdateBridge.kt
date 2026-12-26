package com.tomo.habits.feature.settings

import android.content.Context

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
 * GitHub sideload flavor bridge: delegates to [AppUpdateManager] and [UpdateCheckWorker].
 */
object FlavorUpdateBridge {
    const val supportsSelfUpdate: Boolean = true

    fun getInstalledVersionName(context: Context): String =
        AppUpdateManager.getInstalledVersionName(context)

    fun schedulePeriodicIfEnabled(context: Context) {
        UpdateCheckWorker.schedulePeriodicUpdateCheck(context)
    }

    suspend fun checkNow(context: Context): Result<AppUpdateInfo?> {
        val current = AppUpdateManager.getInstalledVersionName(context)
        return AppUpdateManager.checkForUpdate(current).map { it }
    }

    fun openUpdate(context: Context, info: AppUpdateInfo) {
        AppUpdateManager.openUpdateOnGitHub(context, info)
    }

    fun postUpdateNotification(context: Context, info: AppUpdateInfo) {
        AppUpdateManager.postUpdateNotification(context, info)
    }
}
