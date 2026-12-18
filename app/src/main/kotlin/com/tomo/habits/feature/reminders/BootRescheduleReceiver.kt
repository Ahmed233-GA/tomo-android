package com.tomo.habits.feature.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.tomo.habits.TomoApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class BootRescheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ALLOWED_ACTIONS) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(RECEIVER_TIMEOUT_MS) {
                    val appContext = context.applicationContext
                    NotificationChannels.ensureCreated(appContext)
                    val app = appContext as? TomoApplication ?: return@withTimeoutOrNull
                    val count = ReminderScheduler(appContext)
                        .rescheduleAllEnabled(app.container.habitRepository)
                    NotificationActionReceiver.notifyWidgetsUpdated(appContext)
                    Log.i(TAG, "Rescheduled $count reminders on broadcast=$action")
                } ?: Log.w(TAG, "Timed out rescheduling reminders on broadcast=$action")
            } catch (t: Throwable) {
                Log.e(TAG, "Error rescheduling on $action", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "TomoBootReschedule"
        private const val RECEIVER_TIMEOUT_MS = 7_500L
        private val ALLOWED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
    }
}
