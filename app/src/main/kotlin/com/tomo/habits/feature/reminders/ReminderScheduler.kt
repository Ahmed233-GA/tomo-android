package com.tomo.habits.feature.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.tomo.habits.core.data.HabitRepository
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitReminder
import com.tomo.habits.core.domain.NotificationMode
import com.tomo.habits.core.domain.ReminderMath

class ReminderScheduler(private val context: Context) {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(AlarmManager::class.java)

    fun scheduleReminder(
        reminder: HabitReminder,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!reminder.isEnabled || reminder.id <= 0L) {
            cancelReminder(reminder.id)
            return false
        }
        val triggerAt = ReminderMath.nextTriggerMillis(reminder, nowMillis) ?: return false
        return scheduleAtMillis(
            reminderId = reminder.id,
            habitId = reminder.habitId,
            triggerAtMillis = triggerAt,
            isSnooze = false,
            isSmartDelay = false,
            deferCount = 0
        )
    }

    fun scheduleSnooze(
        habitId: Long,
        reminderId: Long,
        snoozeMinutes: Int = DEFAULT_SNOOZE_MINUTES
    ): Boolean {
        val triggerAt = ReminderMath.snoozeTriggerMillis(
            nowMillis = System.currentTimeMillis(),
            snoozeMinutes = snoozeMinutes
        )
        return scheduleSnoozeAtMillis(
            habitId = habitId,
            reminderId = reminderId,
            triggerAtMillis = triggerAt
        )
    }

    fun scheduleSnoozeAtMillis(
        habitId: Long,
        reminderId: Long,
        triggerAtMillis: Long
    ): Boolean {
        val safeTrigger = maxOf(triggerAtMillis, System.currentTimeMillis() + 60_000L)
        return scheduleAtMillis(
            reminderId = reminderId,
            habitId = habitId,
            triggerAtMillis = safeTrigger,
            isSnooze = true,
            isSmartDelay = false,
            deferCount = 0
        )
    }

    fun scheduleSmartDelay(
        habitId: Long,
        reminderId: Long,
        triggerAtMillis: Long,
        deferCount: Int
    ): Boolean {
        val clampedDeferCount = deferCount.coerceAtLeast(1)
        if (clampedDeferCount > MAX_SMART_DEFERRALS) {
            Log.w(TAG, "Smart delay capped at $MAX_SMART_DEFERRALS deferrals for habit=$habitId")
            return false
        }
        val safeTrigger = maxOf(triggerAtMillis, System.currentTimeMillis() + 60_000L)
        return scheduleAtMillis(
            reminderId = reminderId,
            habitId = habitId,
            triggerAtMillis = safeTrigger,
            isSnooze = false,
            isSmartDelay = true,
            deferCount = clampedDeferCount
        )
    }

    fun scheduleAtMillis(
        reminderId: Long,
        habitId: Long,
        triggerAtMillis: Long,
        isSnooze: Boolean,
        isSmartDelay: Boolean = false,
        deferCount: Int = 0
    ): Boolean {
        val manager = alarmManager ?: return false
        val pendingIntent = buildAlarmPendingIntent(
            reminderId = reminderId,
            habitId = habitId,
            isSnooze = isSnooze,
            isSmartDelay = isSmartDelay,
            deferCount = deferCount
        )
        return try {
            if (NotificationHealthChecker.canScheduleExactAlarms(context)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
            Log.i(
                TAG,
                "Scheduled reminder=$reminderId habit=$habitId snooze=$isSnooze smartDelay=$isSmartDelay defer=$deferCount at=$triggerAtMillis"
            )
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm denied, falling back to setAndAllowWhileIdle", se)
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            true
        }
    }

    fun cancelReminder(reminderId: Long) {
        if (reminderId <= 0L) return
        val manager = alarmManager ?: return
        val regular = buildAlarmPendingIntent(reminderId, 0L, isSnooze = false, isSmartDelay = false, deferCount = 0)
        val snooze = buildAlarmPendingIntent(reminderId, 0L, isSnooze = true, isSmartDelay = false, deferCount = 0)
        val smartDelay = buildAlarmPendingIntent(reminderId, 0L, isSnooze = false, isSmartDelay = true, deferCount = 0)
        manager.cancel(regular)
        manager.cancel(snooze)
        manager.cancel(smartDelay)
        regular.cancel()
        snooze.cancel()
        smartDelay.cancel()
    }

    suspend fun rescheduleAllEnabled(repository: HabitRepository): Int {
        val reminders = repository.getEnabledRemindersOnce()
        var count = 0
        val now = System.currentTimeMillis()
        for (reminder in reminders) {
            if (scheduleReminder(reminder, now)) count++
        }
        Log.i(TAG, "Rescheduled $count active reminders")
        return count
    }

    private fun buildAlarmPendingIntent(
        reminderId: Long,
        habitId: Long,
        isSnooze: Boolean,
        isSmartDelay: Boolean,
        deferCount: Int
    ): PendingIntent {
        val baseKey = (if (reminderId > 0L) reminderId else habitId).toInt() and 0x000F_FFFF
        val requestCode = when {
            isSnooze -> SNOOZE_REQUEST_OFFSET + baseKey
            isSmartDelay -> SMART_DELAY_REQUEST_OFFSET + baseKey
            else -> baseKey
        }
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_REMINDER_TRIGGER
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_HABIT_ID, habitId)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
            putExtra(EXTRA_IS_SMART_DELAY, isSmartDelay)
            putExtra(EXTRA_DEFER_COUNT, deferCount)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val TAG = "TomoReminderScheduler"
        private const val SNOOZE_REQUEST_OFFSET = 1_000_000
        private const val SMART_DELAY_REQUEST_OFFSET = 2_000_000

        const val DEFAULT_SNOOZE_MINUTES = 15
        const val MAX_SMART_DEFERRALS = 2

        const val ACTION_REMINDER_TRIGGER = "com.tomo.habits.ACTION_REMINDER_TRIGGER"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_HABIT_ID = "extra_habit_id"
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
        const val EXTRA_IS_SMART_DELAY = "extra_is_smart_delay"
        const val EXTRA_DEFER_COUNT = "extra_defer_count"

        fun previewNotification(context: Context, habit: Habit, mode: NotificationMode) {
            ReminderAlarmReceiver.previewNotification(context, habit, mode)
        }
    }
}
