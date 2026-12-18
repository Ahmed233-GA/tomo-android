package com.tomo.habits.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

private const val UNIQUE_MIDNIGHT_WIDGET_WORK = "tomo_midnight_widget_refresh"

class MidnightWidgetRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            refreshTomoWidgets(applicationContext)
            scheduleNextMidnight(applicationContext)
            Result.success()
        } catch (_: Throwable) {
            scheduleNextMidnight(applicationContext)
            Result.retry()
        }
    }

    companion object {
        fun scheduleNextMidnight(context: Context) {
            com.tomo.habits.widget.scheduleNextMidnight(context)
        }
    }
}

fun scheduleNextMidnight(context: Context) {
    val zone = ZoneId.systemDefault()
    val now = ZonedDateTime.now(zone)
    val nextMidnight = now.toLocalDate()
        .plusDays(1)
        .atTime(LocalTime.of(0, 1))
        .atZone(zone)
    val delayMillis = Duration.between(now, nextMidnight)
        .toMillis()
        .coerceAtLeast(60_000L)

    val request = OneTimeWorkRequestBuilder<MidnightWidgetRefreshWorker>()
        .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
        .build()

    WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
        UNIQUE_MIDNIGHT_WIDGET_WORK,
        ExistingWorkPolicy.REPLACE,
        request
    )
}
