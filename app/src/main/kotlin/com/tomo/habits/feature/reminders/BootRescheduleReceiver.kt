package com.tomo.habits.feature.reminders

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.tomo.habits.TomoApplication
import com.tomo.habits.core.domain.FocusMode
import com.tomo.habits.core.domain.FocusPhase
import com.tomo.habits.feature.focus.FocusTimerService
import com.tomo.habits.widget.scheduleNextMidnight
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
                    val app = appContext as? TomoApplication ?: return@withTimeoutOrNull
                    val settings = app.container.settingsRepository.getSettingsOnce()
                    NotificationChannels.ensureCreated(
                        context = appContext,
                        activeSoundId = settings.notificationSoundId,
                        hapticsEnabled = settings.hapticsEnabled
                    )

                    val count = ReminderScheduler(appContext)
                        .rescheduleAllEnabled(app.container.habitRepository)

                    // Reconcile any active Focus timer across reboot / clock change via wall-clock sanity check
                    val focusState = app.container.settingsRepository.getActiveFocusStateOnce()
                    if (focusState.isActive && focusState.isRunning) {
                        val nowWall = System.currentTimeMillis()
                        val nowElapsed = SystemClock.elapsedRealtime()
                        val reconciled = if (action == Intent.ACTION_BOOT_COMPLETED ||
                            focusState.segmentStartElapsedMs > nowElapsed
                        ) {
                            focusState.reconcileAfterReboot(nowWall, nowElapsed)
                        } else {
                            focusState
                        }
                        app.container.settingsRepository.saveActiveFocusState(reconciled)

                        val isCountdown = reconciled.mode == FocusMode.POMODORO || reconciled.phase != FocusPhase.WORK
                        if (isCountdown) {
                            val remainingSec = reconciled.currentRemainingSeconds(nowElapsed)
                            if (remainingSec <= 0) {
                                FocusTimerService.triggerCompletionCheck(appContext)
                            } else {
                                FocusTimerService.scheduleCompletionAlarm(appContext, remainingSec * 1000L)
                            }
                        }
                    }

                    scheduleNextMidnight(appContext)
                    NotificationActionReceiver.notifyWidgetsUpdated(appContext)
                    Log.i(TAG, "Rescheduled $count reminders & reconciled state on broadcast=$action")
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

        const val ACTION_EXACT_ALARM_STATE_CHANGED =
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED

        private val ALLOWED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_DATE_CHANGED,
            ACTION_EXACT_ALARM_STATE_CHANGED
        )
    }
}
