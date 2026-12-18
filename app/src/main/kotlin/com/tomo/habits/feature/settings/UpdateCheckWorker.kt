package com.tomo.habits.feature.settings

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tomo.habits.core.data.SettingsRepository
import java.util.concurrent.TimeUnit

/**
 * Periodic background worker (every 24h on connected network) that checks GitHub Releases
 * for new Tomo versions and posts a clean system notification once per new release tag.
 */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settingsRepo = SettingsRepository(applicationContext)
        val installed = AppUpdateManager.getInstalledVersionName(applicationContext)
        val check = AppUpdateManager.checkForUpdate(installed)

        check.onSuccess { info ->
            settingsRepo.setLastUpdateCheckMs(System.currentTimeMillis())
            if (info.isUpdateAvailable) {
                val lastNotified = settingsRepo.getLastNotifiedUpdateVersion()
                if (info.latestVersion != lastNotified) {
                    AppUpdateManager.postUpdateNotification(applicationContext, info)
                    settingsRepo.setLastNotifiedUpdateVersion(info.latestVersion)
                    Log.i(TAG, "Posted update notification for v${info.latestVersion}")
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Background update check skipped: ${err.message}")
        }
        return Result.success()
    }

    companion object {
        private const val TAG = "TomoUpdateWorker"
        private const val UNIQUE_WORK_NAME = "tomo_auto_update_check_24h"

        fun schedulePeriodicUpdateCheck(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(24L, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            }
        }
    }
}
