package com.tomo.habits.feature.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.tomo.habits.TomoApplication
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.widget.refreshTomoWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val habitId = intent.getLongExtra(EXTRA_HABIT_ID, -1L)
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        val notificationId = intent.getIntExtra(
            EXTRA_NOTIFICATION_ID,
            ReminderAlarmReceiver.notificationIdForHabit(habitId)
        )
        val inlineReply = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(KEY_INLINE_REPLY)
            ?.toString()
            ?.trim()
            .orEmpty()

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(RECEIVER_TIMEOUT_MS) {
                    handleAction(
                        context = context.applicationContext,
                        action = action,
                        habitId = habitId,
                        reminderId = reminderId,
                        notificationId = notificationId,
                        inlineReply = inlineReply
                    )
                } ?: Log.w(TAG, "Timed out handling notification action=$action")
            } catch (t: Throwable) {
                Log.e(TAG, "Error processing notification action=$action", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleAction(
        context: Context,
        action: String,
        habitId: Long,
        reminderId: Long,
        notificationId: Int,
        inlineReply: String
    ) {
        val notificationManager = NotificationManagerCompat.from(context)

        // Preview notifications use habitId <= 0; cancel cleanly without touching the database.
        if (habitId <= 0L) {
            notificationManager.cancel(notificationId)
            return
        }

        val app = context.applicationContext as? TomoApplication
        if (app == null) {
            notificationManager.cancel(notificationId)
            return
        }
        val repo = app.container.habitRepository
        val scheduler = ReminderScheduler(context)
        val todayEpoch = LocalDate.now().toEpochDay()

        when (action) {
            ACTION_DONE -> {
                repo.logManualEntry(
                    habitId = habitId,
                    value = null,
                    note = "",
                    markDone = true,
                    epochDay = todayEpoch
                )
                notificationManager.cancel(notificationId)
                notifyWidgetsUpdated(context)
                Log.i(TAG, "Action DONE processed for habit=$habitId")
            }
            ACTION_INCREMENT -> {
                repo.adjustCounter(
                    habitId = habitId,
                    delta = 1.0,
                    epochDay = todayEpoch
                )
                notificationManager.cancel(notificationId)
                notifyWidgetsUpdated(context)
                Log.i(TAG, "Action INCREMENT +1 processed for habit=$habitId")
            }
            ACTION_SNOOZE -> {
                notificationManager.cancel(notificationId)
                scheduler.scheduleSnooze(
                    habitId = habitId,
                    reminderId = reminderId,
                    snoozeMinutes = ReminderScheduler.DEFAULT_SNOOZE_MINUTES
                )
                Log.i(TAG, "Action SNOOZE 20m scheduled for habit=$habitId")
            }
            ACTION_SKIP -> {
                repo.markSkipped(habitId, todayEpoch)
                notificationManager.cancel(notificationId)
                notifyWidgetsUpdated(context)
                Log.i(TAG, "Action SKIP processed for habit=$habitId")
            }
            ACTION_INLINE_REPLY -> {
                if (inlineReply.isNotBlank()) {
                    val habit = repo.getHabitById(habitId)
                    val parsed = parseLeadingNumber(inlineReply)
                    val markDone = when {
                        habit == null -> true
                        parsed.value != null &&
                            (habit.logType == HabitLogType.COUNTER || habit.targetValue > 1.0) -> {
                            parsed.value >= habit.targetValue.coerceAtLeast(1.0)
                        }
                        else -> true
                    }
                    repo.logManualEntry(
                        habitId = habitId,
                        value = parsed.value,
                        note = parsed.note,
                        markDone = markDone,
                        epochDay = todayEpoch
                    )
                    notifyWidgetsUpdated(context)
                    Log.i(TAG, "Action INLINE_REPLY processed for habit=$habitId value=${parsed.value}")
                }
                notificationManager.cancel(notificationId)
            }
        }
    }

    internal data class ParsedInlineInput(
        val value: Double?,
        val note: String
    )

    companion object {
        private const val TAG = "TomoNotifAction"
        private const val RECEIVER_TIMEOUT_MS = 7_500L

        const val ACTION_DONE = "com.tomo.habits.ACTION_NOTIF_DONE"
        const val ACTION_INCREMENT = "com.tomo.habits.ACTION_NOTIF_INCREMENT"
        const val ACTION_SNOOZE = "com.tomo.habits.ACTION_NOTIF_SNOOZE"
        const val ACTION_SKIP = "com.tomo.habits.ACTION_NOTIF_SKIP"
        const val ACTION_INLINE_REPLY = "com.tomo.habits.ACTION_NOTIF_INLINE_REPLY"

        const val KEY_INLINE_REPLY = "key_tomo_inline_reply"
        const val EXTRA_HABIT_ID = "extra_habit_id"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        private val LEADING_NUMBER_REGEX = Regex("^([0-9]+(?:\\.[0-9]+)?)\\b(.*)$")

        internal fun parseLeadingNumber(raw: String): ParsedInlineInput {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ParsedInlineInput(null, "")
            val match = LEADING_NUMBER_REGEX.matchEntire(trimmed)
            return if (match != null) {
                val number = match.groupValues[1].toDoubleOrNull()
                val trailing = match.groupValues[2].trim()
                val note = if (trailing.isEmpty()) "" else trimmed
                ParsedInlineInput(value = number, note = note)
            } else {
                ParsedInlineInput(value = null, note = trimmed)
            }
        }

        internal suspend fun notifyWidgetsUpdated(context: Context) {
            runCatching {
                refreshTomoWidgets(context.applicationContext)
            }.onFailure {
                Log.w(TAG, "Widget refresh failed", it)
            }
        }
    }
}
