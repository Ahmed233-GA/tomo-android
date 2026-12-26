package com.tomo.habits.feature.reminders

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.tomo.habits.MainActivity
import com.tomo.habits.R
import com.tomo.habits.TomoApplication
import com.tomo.habits.core.domain.AppSettings
import com.tomo.habits.core.domain.CalendarEventBlock
import com.tomo.habits.core.domain.FreeGapScanner
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitEntry
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.NotificationMode
import com.tomo.habits.core.domain.ReminderMath
import com.tomo.habits.feature.calendar.CalendarEventQuery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId

class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderScheduler.ACTION_REMINDER_TRIGGER) return

        val reminderId = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1L)
        val habitId = intent.getLongExtra(ReminderScheduler.EXTRA_HABIT_ID, -1L)
        val isSnooze = intent.getBooleanExtra(ReminderScheduler.EXTRA_IS_SNOOZE, false)
        val isSmartDelay = intent.getBooleanExtra(ReminderScheduler.EXTRA_IS_SMART_DELAY, false)
        val deferCount = intent.getIntExtra(ReminderScheduler.EXTRA_DEFER_COUNT, 0)
        if (habitId <= 0L) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(RECEIVER_TIMEOUT_MS) {
                    handleAlarm(
                        context = context.applicationContext,
                        reminderId = reminderId,
                        habitId = habitId,
                        isSnooze = isSnooze,
                        isSmartDelay = isSmartDelay,
                        deferCount = deferCount
                    )
                } ?: Log.w(TAG, "Timed out handling alarm for habit=$habitId")
            } catch (t: Throwable) {
                Log.e(TAG, "Error handling reminder alarm", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleAlarm(
        context: Context,
        reminderId: Long,
        habitId: Long,
        isSnooze: Boolean,
        isSmartDelay: Boolean,
        deferCount: Int
    ) {
        val app = context.applicationContext as? TomoApplication ?: return
        val repo = app.container.habitRepository
        val settingsRepo = app.container.settingsRepository
        val scheduler = ReminderScheduler(context)

        val habit = repo.getHabitById(habitId) ?: return
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val todayEntry = repo.getEntry(habitId, today.toEpochDay())
        val settings = settingsRepo.getSettingsOnce()
        val nowMillis = System.currentTimeMillis()

        // Always re-arm tomorrow's recurring occurrence on regular firing so schedules never drift
        if (!isSnooze && !isSmartDelay && reminderId > 0L) {
            val reminder = repo.getReminderById(reminderId)
            if (reminder != null && reminder.isEnabled && !habit.isArchived) {
                scheduler.scheduleReminder(reminder, nowMillis + 60_000L)
            }
        }

        if (ReminderMath.shouldSuppressReminder(habit, todayEntry, today, settings, nowMillis, zoneId)) {
            Log.i(TAG, "Suppressed reminder for habit=${habit.name}")
            return
        }

        // Calendar-aware smart delay: defer to eventEnd + 5m + deterministic stagger to avoid collisions
        if (settings.smartGapDelayEnabled &&
            habit.smartGapDelayEnabled &&
            !isSnooze &&
            deferCount < ReminderScheduler.MAX_SMART_DEFERRALS
        ) {
            val todayEndMillis = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
            val events = queryTodayBusyCalendarEvents(context, settings, today, zoneId)
            val rawSmartTrigger = FreeGapScanner.computeSmartDelayTriggerMillis(events, nowMillis)
            if (rawSmartTrigger != null && rawSmartTrigger <= todayEndMillis) {
                val staggeredTrigger = ReminderMath.staggerPostMeetingTriggerMillis(
                    baseTriggerMillis = rawSmartTrigger,
                    habitId = habitId,
                    dayEndMillis = todayEndMillis
                )
                val scheduled = scheduler.scheduleSmartDelay(
                    habitId = habitId,
                    reminderId = reminderId,
                    triggerAtMillis = staggeredTrigger,
                    deferCount = deferCount + 1
                )
                if (scheduled) {
                    Log.i(TAG, "Smart-delayed habit=${habit.name} to $staggeredTrigger (defer=${deferCount + 1})")
                    return
                }
            }
        }

        if (!NotificationHealthChecker.isPostNotificationsGranted(context)) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted; skipping post for habit=${habit.name}")
            return
        }

        val channelId = NotificationChannels.ensureReminderChannel(
            context = context,
            soundId = settings.notificationSoundId,
            hapticsEnabled = settings.hapticsEnabled
        )
        postReminderNotification(
            context = context,
            habit = habit,
            todayEntry = todayEntry,
            reminderId = reminderId,
            mode = settings.notificationMode,
            isPreview = false,
            channelId = channelId
        )
    }

    companion object {
        private const val TAG = "TomoReminderReceiver"
        private const val RECEIVER_TIMEOUT_MS = 7_500L
        private const val NOTIFICATION_ID_BASE = 20_000
        const val SUMMARY_NOTIFICATION_ID = 19_999
        const val REMINDER_NOTIFICATION_GROUP = "com.tomo.habits.REMINDER_GROUP"

        fun notificationIdForHabit(habitId: Long): Int {
            val key = if (habitId > 0L) (habitId.toInt() and 0x0FFF) else 9_999
            return NOTIFICATION_ID_BASE + key
        }

        /**
         * Public preview helper for Settings so users can test active notification styles live with 1 tap.
         */
        fun previewNotification(
            context: Context,
            habit: Habit,
            mode: NotificationMode,
            soundId: String? = null,
            hapticsEnabled: Boolean = true
        ) {
            val appContext = context.applicationContext
            if (!NotificationHealthChecker.isPostNotificationsGranted(appContext)) {
                Log.w(TAG, "POST_NOTIFICATIONS not granted; preview skipped")
                return
            }
            val channelId = NotificationChannels.ensureReminderChannel(
                context = appContext,
                soundId = soundId,
                hapticsEnabled = hapticsEnabled
            )
            postReminderNotification(
                context = appContext,
                habit = habit,
                todayEntry = null,
                reminderId = 0L,
                mode = mode,
                isPreview = true,
                channelId = channelId
            )
        }

        internal fun postReminderNotification(
            context: Context,
            habit: Habit,
            todayEntry: HabitEntry?,
            reminderId: Long,
            mode: NotificationMode,
            isPreview: Boolean,
            channelId: String = NotificationChannels.CHANNEL_HABIT_REMINDERS,
            silentUpdate: Boolean = false
        ) {
            val notificationId = notificationIdForHabit(habit.id)
            val subtitle = buildSubtitle(context, habit, todayEntry, mode, isPreview)
            val isCounter = habit.logType == HabitLogType.COUNTER

            val contentIntent = when (mode) {
                NotificationMode.TOP_SHADE_INLINE -> {
                    val mainIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    PendingIntent.getActivity(
                        context,
                        notificationId,
                        mainIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                }
                NotificationMode.BOTTOM_QUICK_LOG_SHEET -> {
                    val overlayIntent = Intent(context, ReminderOverlayActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                        putExtra(ReminderOverlayActivity.EXTRA_HABIT_ID, habit.id)
                        putExtra(ReminderOverlayActivity.EXTRA_REMINDER_ID, reminderId)
                        putExtra(ReminderOverlayActivity.EXTRA_MODE, mode.name)
                        putExtra(ReminderOverlayActivity.EXTRA_IS_PREVIEW, isPreview)
                        if (isPreview || habit.id <= 0L) {
                            putExtra(ReminderOverlayActivity.EXTRA_PREVIEW_NAME, habit.name)
                            putExtra(ReminderOverlayActivity.EXTRA_PREVIEW_ICON_KEY, habit.iconKey)
                            putExtra(ReminderOverlayActivity.EXTRA_PREVIEW_LOG_TYPE, habit.logType.name)
                            putExtra(ReminderOverlayActivity.EXTRA_PREVIEW_TARGET, habit.targetValue)
                            putExtra(ReminderOverlayActivity.EXTRA_PREVIEW_UNIT, habit.unit)
                            putExtra(ReminderOverlayActivity.EXTRA_PREVIEW_CUE, habit.effectivePrompt)
                        }
                    }
                    PendingIntent.getActivity(
                        context,
                        notificationId + mode.ordinal * 100,
                        overlayIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                }
            }

            val publicPlaceholder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_stat_tomo)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(context.getString(R.string.rem_public_placeholder))
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .build()

            val promptText = habit.effectivePrompt
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_stat_tomo)
                .setContentTitle(habit.name)
                .setContentText(if (promptText.isNotBlank() && !isPreview) promptText else subtitle)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicPlaceholder)
                .setAutoCancel(!(mode == NotificationMode.TOP_SHADE_INLINE && isCounter))
                .setSilent(silentUpdate)
                .setOnlyAlertOnce(silentUpdate)
                .setGroup(REMINDER_NOTIFICATION_GROUP)
                .setContentIntent(contentIntent)

            if (promptText.isNotBlank()) {
                builder.setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText("$promptText\n$subtitle")
                )
            }

            // Primary action:
            // - Mode 1 MANUAL_NOTE: RemoteInput inline Log
            // - COUNTER: +1 (keeps Mode 1 open until target reached)
            // - CHECK / Mode 2: Done
            if (mode == NotificationMode.TOP_SHADE_INLINE && habit.logType == HabitLogType.MANUAL_NOTE) {
                val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_INLINE_REPLY)
                    .setLabel(context.getString(R.string.rem_inline_reply_hint))
                    .build()

                val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                    action = NotificationActionReceiver.ACTION_INLINE_REPLY
                    putExtra(NotificationActionReceiver.EXTRA_HABIT_ID, habit.id)
                    putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, reminderId)
                    putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                }
                val replyPendingIntent = PendingIntent.getBroadcast(
                    context,
                    notificationId * 10 + 4,
                    replyIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                val replyAction = NotificationCompat.Action.Builder(
                    0,
                    context.getString(R.string.today_status_tap_log),
                    replyPendingIntent
                )
                    .addRemoteInput(remoteInput)
                    .setAllowGeneratedReplies(false)
                    .build()
                builder.addAction(replyAction)
            } else {
                val primaryIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                    action = if (isCounter) {
                        NotificationActionReceiver.ACTION_INCREMENT
                    } else {
                        NotificationActionReceiver.ACTION_DONE
                    }
                    putExtra(NotificationActionReceiver.EXTRA_HABIT_ID, habit.id)
                    putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, reminderId)
                    putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                }
                val primaryPendingIntent = PendingIntent.getBroadcast(
                    context,
                    notificationId * 10 + 1,
                    primaryIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val primaryLabel = if (isCounter) "+1" else context.getString(R.string.common_done)
                builder.addAction(0, primaryLabel, primaryPendingIntent)
            }

            // Secondary action: Snooze (15m, meeting-aware)
            val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_SNOOZE
                putExtra(NotificationActionReceiver.EXTRA_HABIT_ID, habit.id)
                putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, reminderId)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                putExtra(NotificationActionReceiver.EXTRA_SNOOZE_MINUTES, ReminderScheduler.DEFAULT_SNOOZE_MINUTES)
            }
            val snoozePendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId * 10 + 2,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val snoozeLabel = "${context.getString(R.string.common_snooze)} ${context.getString(R.string.rem_snooze_15m)}"
            builder.addAction(0, snoozeLabel, snoozePendingIntent)

            // Tertiary action: Skip (Rest Day) — attached to Mode 1 and Mode 2 shade notifications
            val skipIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_SKIP
                putExtra(NotificationActionReceiver.EXTRA_HABIT_ID, habit.id)
                putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, reminderId)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val skipPendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId * 10 + 3,
                skipIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, context.getString(R.string.common_skip), skipPendingIntent)

            try {
                val nmCompat = NotificationManagerCompat.from(context)
                nmCompat.notify(notificationId, builder.build())
                updateGroupSummaryIfNeeded(context, channelId)
                Log.i(TAG, "Posted notification id=$notificationId mode=$mode habit=${habit.name} preview=$isPreview")
            } catch (se: SecurityException) {
                Log.w(TAG, "Notification permission revoked during notify()", se)
            }
        }

        internal fun updateGroupSummaryIfNeeded(context: Context, channelId: String? = null) {
            val sysManager = context.getSystemService(NotificationManager::class.java) ?: return
            val activeGrouped = sysManager.activeNotifications.orEmpty().filter { sbn ->
                sbn.id != SUMMARY_NOTIFICATION_ID &&
                    sbn.notification.group == REMINDER_NOTIFICATION_GROUP
            }
            val nmCompat = NotificationManagerCompat.from(context)
            if (activeGrouped.size >= 2) {
                val summaryChannel = channelId ?: NotificationChannels.reminderChannelId(null, false)
                val openAppIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val summaryPending = PendingIntent.getActivity(
                    context,
                    SUMMARY_NOTIFICATION_ID,
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val summary = NotificationCompat.Builder(context, summaryChannel)
                    .setSmallIcon(R.drawable.ic_stat_tomo)
                    .setContentTitle(context.getString(R.string.rem_group_summary_title, activeGrouped.size))
                    .setContentText(context.getString(R.string.rem_group_summary_body))
                    .setGroup(REMINDER_NOTIFICATION_GROUP)
                    .setGroupSummary(true)
                    .setSilent(true)
                    .setAutoCancel(true)
                    .setContentIntent(summaryPending)
                    .build()
                runCatching { nmCompat.notify(SUMMARY_NOTIFICATION_ID, summary) }
            } else {
                runCatching { nmCompat.cancel(SUMMARY_NOTIFICATION_ID) }
            }
        }

        private fun buildSubtitle(
            context: Context,
            habit: Habit,
            todayEntry: HabitEntry?,
            mode: NotificationMode,
            isPreview: Boolean
        ): String {
            val base = when (habit.logType) {
                HabitLogType.CHECK -> context.getString(R.string.rem_subtitle_check)
                HabitLogType.COUNTER -> {
                    val cur = (todayEntry?.value ?: 0.0).toInt()
                    val target = habit.targetValue.toInt().coerceAtLeast(1)
                    val unit = habit.unit.ifBlank { context.getString(R.string.rem_times_unit) }
                    context.getString(R.string.rem_subtitle_counter, cur, target, unit)
                }
                HabitLogType.MANUAL_NOTE -> {
                    val cur = (todayEntry?.value ?: 0.0).toInt()
                    val target = habit.targetValue.toInt().coerceAtLeast(1)
                    if (habit.targetValue > 1.0) {
                        val unit = habit.unit.ifBlank { context.getString(R.string.rem_units_unit) }
                        context.getString(R.string.rem_subtitle_manual_target, cur, target, unit)
                    } else {
                        context.getString(R.string.rem_subtitle_manual_note)
                    }
                }
            }
            if (!isPreview) return base
            val modeTag = when (mode) {
                NotificationMode.TOP_SHADE_INLINE -> context.getString(R.string.rem_preview_shade)
                NotificationMode.BOTTOM_QUICK_LOG_SHEET -> context.getString(R.string.rem_preview_sheet)
            }
            return "$modeTag · $base"
        }

        internal fun queryTodayBusyCalendarEvents(
            context: Context,
            settings: AppSettings,
            today: LocalDate = LocalDate.now(),
            zoneId: ZoneId = ZoneId.systemDefault()
        ): List<CalendarEventBlock> {
            return CalendarEventQuery.queryTodayBusyEvents(
                context = context,
                visibleCalendarIds = settings.visibleCalendarIds,
                today = today,
                zoneId = zoneId
            )
        }
    }
}
