package com.tomo.habits.feature.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.tomo.habits.TomoApplication
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.NotificationMode
import com.tomo.habits.core.domain.ReminderMath
import com.tomo.habits.widget.refreshTomoWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val habitId = intent.getLongExtra(EXTRA_HABIT_ID, -1L)
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        val notificationId = intent.getIntExtra(
            EXTRA_NOTIFICATION_ID,
            ReminderAlarmReceiver.notificationIdForHabit(habitId)
        )
        val snoozeMinutes = intent.getIntExtra(
            EXTRA_SNOOZE_MINUTES,
            ReminderScheduler.DEFAULT_SNOOZE_MINUTES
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
                        snoozeMinutes = snoozeMinutes,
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
        snoozeMinutes: Int,
        inlineReply: String
    ) {
        val notificationManager = NotificationManagerCompat.from(context)

        // Preview notifications use habitId <= 0; cancel cleanly without touching the database.
        if (habitId <= 0L) {
            notificationManager.cancel(notificationId)
            ReminderAlarmReceiver.updateGroupSummaryIfNeeded(context)
            return
        }

        val app = context.applicationContext as? TomoApplication
        if (app == null) {
            notificationManager.cancel(notificationId)
            return
        }
        val repo = app.container.habitRepository
        val settingsRepo = app.container.settingsRepository
        val scheduler = ReminderScheduler(context)
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val todayEpoch = today.toEpochDay()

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
                ReminderAlarmReceiver.updateGroupSummaryIfNeeded(context)
                notifyWidgetsUpdated(context)
                Log.i(TAG, "Action DONE processed for habit=$habitId")
            }
            ACTION_INCREMENT -> {
                val updated = repo.adjustCounter(
                    habitId = habitId,
                    delta = 1.0,
                    epochDay = todayEpoch
                )
                val settings = settingsRepo.getSettingsOnce()
                val habit = repo.getHabitById(habitId)
                val keepOpen = settings.notificationMode == NotificationMode.TOP_SHADE_INLINE &&
                    habit != null &&
                    updated != null &&
                    updated.status != EntryStatus.DONE
                if (keepOpen) {
                    val channelId = NotificationChannels.ensureReminderChannel(
                        context = context,
                        soundId = settings.notificationSoundId,
                        hapticsEnabled = settings.hapticsEnabled
                    )
                    ReminderAlarmReceiver.postReminderNotification(
                        context = context,
                        habit = habit,
                        todayEntry = updated,
                        reminderId = reminderId,
                        mode = settings.notificationMode,
                        isPreview = false,
                        channelId = channelId,
                        silentUpdate = true
                    )
                } else {
                    notificationManager.cancel(notificationId)
                    ReminderAlarmReceiver.updateGroupSummaryIfNeeded(context)
                }
                notifyWidgetsUpdated(context)
                Log.i(TAG, "Action INCREMENT +1 processed for habit=$habitId keepOpen=$keepOpen")
            }
            ACTION_SNOOZE -> {
                notificationManager.cancel(notificationId)
                ReminderAlarmReceiver.updateGroupSummaryIfNeeded(context)
                val settings = settingsRepo.getSettingsOnce()
                val nowMillis = System.currentTimeMillis()
                val dayEndMillis = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
                val events = ReminderAlarmReceiver.queryTodayBusyCalendarEvents(context, settings, today, zoneId)
                val triggerAt = if (snoozeMinutes == SNOOZE_NEXT_FREE_GAP) {
                    ReminderMath.computeNextFreeGapSnoozeMillis(
                        events = events,
                        nowMillis = nowMillis,
                        dayEndMillis = dayEndMillis
                    )
                } else {
                    ReminderMath.computeMeetingAwareSnoozeMillis(
                        events = events,
                        nowMillis = nowMillis,
                        snoozeMinutes = snoozeMinutes,
                        dayEndMillis = dayEndMillis
                    )
                }
                scheduler.scheduleSnoozeAtMillis(
                    habitId = habitId,
                    reminderId = reminderId,
                    triggerAtMillis = triggerAt
                )
                Log.i(TAG, "Action SNOOZE ($snoozeMinutes) scheduled for habit=$habitId at=$triggerAt")
            }
            ACTION_SKIP -> {
                repo.markSkipped(habitId, todayEpoch)
                notificationManager.cancel(notificationId)
                ReminderAlarmReceiver.updateGroupSummaryIfNeeded(context)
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
                ReminderAlarmReceiver.updateGroupSummaryIfNeeded(context)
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
        const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
        const val SNOOZE_NEXT_FREE_GAP = -1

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
