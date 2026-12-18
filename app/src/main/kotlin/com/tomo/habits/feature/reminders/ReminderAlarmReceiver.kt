package com.tomo.habits.feature.reminders

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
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

        // Calendar-aware smart delay: defer to eventEnd + 5m (capped at MAX_SMART_DEFERRALS = 2)
        if (settings.smartGapDelayEnabled &&
            habit.smartGapDelayEnabled &&
            !isSnooze &&
            deferCount < ReminderScheduler.MAX_SMART_DEFERRALS
        ) {
            val todayEndMillis = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
            val events = queryTodayBusyCalendarEvents(context, settings, today, zoneId)
            val smartTriggerMillis = FreeGapScanner.computeSmartDelayTriggerMillis(events, nowMillis)
            if (smartTriggerMillis != null && smartTriggerMillis <= todayEndMillis) {
                val scheduled = scheduler.scheduleSmartDelay(
                    habitId = habitId,
                    reminderId = reminderId,
                    triggerAtMillis = smartTriggerMillis,
                    deferCount = deferCount + 1
                )
                if (scheduled) {
                    Log.i(TAG, "Smart-delayed habit=${habit.name} to $smartTriggerMillis (defer=${deferCount + 1})")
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

        fun notificationIdForHabit(habitId: Long): Int {
            val key = if (habitId > 0L) (habitId.toInt() and 0x0FFF) else 9_999
            return NOTIFICATION_ID_BASE + key
        }

        /**
         * Public preview helper for Settings so users can test all 3 notification modes live with 1 tap.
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
            channelId: String = NotificationChannels.CHANNEL_HABIT_REMINDERS
        ) {
            val notificationId = notificationIdForHabit(habit.id)
            val subtitle = buildSubtitle(habit, todayEntry, mode, isPreview)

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
                NotificationMode.BOTTOM_QUICK_LOG_SHEET,
                NotificationMode.FULL_SCREEN_FOCUS_CARD -> {
                    val overlayIntent = Intent(context, ReminderOverlayActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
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
                            putExtra(ReminderOverlayActivity.EXTRA_PREVIEW_CUE, habit.question.ifBlank { habit.personalCue })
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
                .setContentTitle("Tomo")
                .setContentText("Habit reminder")
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .build()

            val promptText = habit.question.trim().ifBlank { habit.personalCue.trim() }
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_stat_tomo)
                .setContentTitle(habit.name)
                .setContentText(if (promptText.isNotBlank() && !isPreview) promptText else subtitle)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicPlaceholder)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)

            if (promptText.isNotBlank()) {
                builder.setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText("$promptText\n$subtitle")
                )
            }

            // Mode 1 adds native RemoteInput inline reply using an EXPLICIT Intent + FLAG_MUTABLE (Android 14+ safe)
            if (mode == NotificationMode.TOP_SHADE_INLINE) {
                val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_INLINE_REPLY)
                    .setLabel("Log note or value…")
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
                val replyAction = NotificationCompat.Action.Builder(0, "Log", replyPendingIntent)
                    .addRemoteInput(remoteInput)
                    .setAllowGeneratedReplies(false)
                    .build()
                builder.addAction(replyAction)
            }

            // Primary quick shade action: Done ✓ (or +1 for COUNTER)
            val isCounter = habit.logType == HabitLogType.COUNTER
            val primaryIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = if (isCounter) NotificationActionReceiver.ACTION_INCREMENT else NotificationActionReceiver.ACTION_DONE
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
            builder.addAction(0, if (isCounter) "+1" else "Done ✓", primaryPendingIntent)

            // Secondary quick shade action: Snooze 20m
            val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_SNOOZE
                putExtra(NotificationActionReceiver.EXTRA_HABIT_ID, habit.id)
                putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, reminderId)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val snoozePendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId * 10 + 2,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Snooze 20m", snoozePendingIntent)

            try {
                NotificationManagerCompat.from(context).notify(notificationId, builder.build())
                Log.i(TAG, "Posted notification id=$notificationId mode=$mode habit=${habit.name} preview=$isPreview")
            } catch (se: SecurityException) {
                Log.w(TAG, "Notification permission revoked during notify()", se)
            }
        }

        private fun buildSubtitle(
            habit: Habit,
            todayEntry: HabitEntry?,
            mode: NotificationMode,
            isPreview: Boolean
        ): String {
            val base = when (habit.logType) {
                HabitLogType.CHECK -> "Ready for today's check-in"
                HabitLogType.COUNTER -> {
                    val cur = (todayEntry?.value ?: 0.0).toInt()
                    val target = habit.targetValue.toInt().coerceAtLeast(1)
                    val unit = habit.unit.ifBlank { "times" }
                    "$cur / $target $unit today"
                }
                HabitLogType.MANUAL_NOTE -> {
                    val cur = (todayEntry?.value ?: 0.0).toInt()
                    val target = habit.targetValue.toInt().coerceAtLeast(1)
                    if (habit.targetValue > 1.0) {
                        val unit = habit.unit.ifBlank { "units" }
                        "$cur / $target $unit · Tap to log"
                    } else {
                        "Tap to log a quick note"
                    }
                }
            }
            if (!isPreview) return base
            val modeTag = when (mode) {
                NotificationMode.TOP_SHADE_INLINE -> "Preview · Shade Inline"
                NotificationMode.BOTTOM_QUICK_LOG_SHEET -> "Preview · Tap to open Quick Sheet"
                NotificationMode.FULL_SCREEN_FOCUS_CARD -> "Preview · Tap to open Focus Card"
            }
            return "$modeTag · $base"
        }

        /**
         * Inline lightweight CalendarContract.Instances helper so feature/reminders has ZERO
         * cross-package dependency on feature/calendar.
         */
        internal fun queryTodayBusyCalendarEvents(
            context: Context,
            settings: AppSettings,
            today: LocalDate = LocalDate.now(),
            zoneId: ZoneId = ZoneId.systemDefault()
        ): List<CalendarEventBlock> {
            val hasReadPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CALENDAR
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasReadPermission) return emptyList()

            val dayStart = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val dayEnd = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
            val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(uriBuilder, dayStart)
            ContentUris.appendId(uriBuilder, dayEnd)

            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.CALENDAR_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
                CalendarContract.Instances.STATUS,
                CalendarContract.Instances.SELF_ATTENDEE_STATUS,
                CalendarContract.Instances.AVAILABILITY
            )

            return try {
                val results = mutableListOf<CalendarEventBlock>()
                context.contentResolver.query(
                    uriBuilder.build(),
                    projection,
                    "${CalendarContract.Instances.VISIBLE} = 1",
                    null,
                    "${CalendarContract.Instances.BEGIN} ASC"
                )?.use { cursor ->
                    val idxEventId = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                    val idxCalId = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_ID)
                    val idxTitle = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                    val idxBegin = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                    val idxEnd = cursor.getColumnIndex(CalendarContract.Instances.END)
                    val idxAllDay = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                    val idxCalName = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)
                    val idxStatus = cursor.getColumnIndex(CalendarContract.Instances.STATUS)
                    val idxAttendee = cursor.getColumnIndex(CalendarContract.Instances.SELF_ATTENDEE_STATUS)
                    val idxAvailability = cursor.getColumnIndex(CalendarContract.Instances.AVAILABILITY)

                    while (cursor.moveToNext()) {
                        val status = if (idxStatus >= 0) cursor.getInt(idxStatus) else CalendarContract.Events.STATUS_CONFIRMED
                        val attendeeStatus = if (idxAttendee >= 0) cursor.getInt(idxAttendee) else CalendarContract.Attendees.ATTENDEE_STATUS_ACCEPTED
                        val availability = if (idxAvailability >= 0) cursor.getInt(idxAvailability) else CalendarContract.Events.AVAILABILITY_BUSY

                        if (status == CalendarContract.Events.STATUS_CANCELED) continue
                        if (attendeeStatus == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue
                        if (availability == CalendarContract.Events.AVAILABILITY_FREE) continue

                        val calId = if (idxCalId >= 0) cursor.getLong(idxCalId) else 0L
                        if (settings.visibleCalendarIds.isNotEmpty() && calId !in settings.visibleCalendarIds) {
                            continue
                        }
                        val calName = if (idxCalName >= 0) cursor.getString(idxCalName).orEmpty() else ""
                        val isTomoMirror = (settings.habitsCalendarId != null && calId == settings.habitsCalendarId) ||
                            calName.equals("Habits", ignoreCase = true) ||
                            calName.equals("Tomo Habits", ignoreCase = true)

                        val allDay = idxAllDay >= 0 && cursor.getInt(idxAllDay) == 1
                        val startMs = if (idxBegin >= 0) cursor.getLong(idxBegin) else 0L
                        val endMs = if (idxEnd >= 0) cursor.getLong(idxEnd) else 0L
                        if (endMs <= startMs) continue

                        results.add(
                            CalendarEventBlock(
                                eventId = if (idxEventId >= 0) cursor.getLong(idxEventId) else 0L,
                                calendarId = calId,
                                title = if (idxTitle >= 0) cursor.getString(idxTitle).orEmpty().ifBlank { "Busy" } else "Busy",
                                startMillis = startMs,
                                endMillis = endMs,
                                allDay = allDay,
                                calendarName = calName,
                                isTomoMirror = isTomoMirror
                            )
                        )
                    }
                }
                results
            } catch (se: SecurityException) {
                Log.w(TAG, "READ_CALENDAR permission missing during query", se)
                emptyList()
            } catch (t: Throwable) {
                Log.w(TAG, "CalendarContract query failed", t)
                emptyList()
            }
        }
    }
}
