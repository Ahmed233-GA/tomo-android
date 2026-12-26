package com.tomo.habits.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.tomo.habits.feature.reminders.NotificationHealthChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

const val ACTION_MIDNIGHT_WIDGET_REFRESH = "com.tomo.habits.ACTION_MIDNIGHT_WIDGET_REFRESH"

/**
 * AlarmManager-backed midnight rollover receiver that refreshes all 3 Glance widgets
 * right after local 00:01 without Doze-induced WorkManager delays.
 */
class MidnightWidgetRefreshReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_MIDNIGHT_WIDGET_REFRESH) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(RECEIVER_TIMEOUT_MS) {
                    val appContext = context.applicationContext
                    refreshTomoWidgets(appContext)
                    scheduleNextMidnight(appContext)
                    Log.i(TAG, "Midnight widget refresh completed and next midnight armed")
                } ?: Log.w(TAG, "Midnight widget refresh timed out")
            } catch (t: Throwable) {
                Log.w(TAG, "Midnight widget refresh failed", t)
                runCatching { scheduleNextMidnight(context.applicationContext) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "TomoMidnightRefresh"
        private const val RECEIVER_TIMEOUT_MS = 7_500L
    }
}

/**
 * Schedules a Doze-surviving AlarmManager trigger for local 00:01 the next day
 * to refresh all Glance widgets on date rollover.
 */
fun scheduleNextMidnight(context: Context) {
    val appContext = context.applicationContext
    val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
    val zone = ZoneId.systemDefault()
    val now = ZonedDateTime.now(zone)
    val nextMidnight = now.toLocalDate()
        .plusDays(1)
        .atTime(LocalTime.of(0, 1))
        .atZone(zone)
    val triggerAtMillis = maxOf(
        nextMidnight.toInstant().toEpochMilli(),
        System.currentTimeMillis() + 60_000L
    )

    val intent = Intent(appContext, MidnightWidgetRefreshReceiver::class.java).apply {
        action = ACTION_MIDNIGHT_WIDGET_REFRESH
    }
    val pendingIntent = PendingIntent.getBroadcast(
        appContext,
        MIDNIGHT_ALARM_REQUEST_CODE,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    try {
        if (NotificationHealthChecker.canScheduleExactAlarms(appContext)) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    } catch (_: SecurityException) {
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }
}

private const val MIDNIGHT_ALARM_REQUEST_CODE = 99_001
