package com.tomo.habits.core.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

object ReminderMath {

    private const val STAGGER_BUCKET_WINDOW_MS = 60_000L
    private const val STAGGER_STEP_MS = 30_000L
    private const val MAX_STAGGER_SLOTS = 6

    fun nextTriggerMillis(
        reminder: HabitReminder,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (!reminder.isEnabled) return null
        val mask = reminder.daysOfWeekMask and DayOfWeekMask.ALL_DAYS
        if (mask == 0) return null

        val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zoneId)
        val targetTime = LocalTime.of(reminder.hour.coerceIn(0, 23), reminder.minute.coerceIn(0, 59))

        for (dayOffset in 0L..7L) {
            val candidateDate: LocalDate = now.toLocalDate().plusDays(dayOffset)
            if (!DayOfWeekMask.contains(mask, candidateDate.dayOfWeek)) continue
            val candidate = ZonedDateTime.of(candidateDate, targetTime, zoneId)
            val candidateMillis = candidate.toInstant().toEpochMilli()
            if (candidateMillis > nowMillis) {
                return candidateMillis
            }
        }
        return null
    }

    fun isInQuietHours(
        settings: AppSettings,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (!settings.quietHoursEnabled) return false
        val localTime = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zoneId).toLocalTime()
        val currentMinutes = localTime.hour * 60 + localTime.minute
        val start = settings.quietStartMinutes.coerceIn(0, 1439)
        val end = settings.quietEndMinutes.coerceIn(0, 1439)
        return when {
            start == end -> false
            start < end -> currentMinutes in start until end
            else -> currentMinutes >= start || currentMinutes < end
        }
    }

    fun shouldSuppressReminder(
        habit: Habit,
        todayEntry: HabitEntry?,
        today: LocalDate,
        settings: AppSettings,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (habit.isArchived) return true
        if (settings.globalVacationMode) return true
        if (isInQuietHours(settings, nowMillis, zoneId)) return true
        if (todayEntry?.status == EntryStatus.SKIPPED) return true
        if (ScheduleEvaluator.isDaySatisfied(habit, todayEntry, today)) return true
        return false
    }

    fun snoozeTriggerMillis(nowMillis: Long, snoozeMinutes: Int = 15): Long {
        return nowMillis + snoozeMinutes.coerceAtLeast(1) * 60_000L
    }

    /**
     * Computes a meeting-aware snooze trigger:
     * If [nowMillis + snoozeMinutes] lands inside an active calendar meeting, pushes the trigger
     * cleanly to 5 minutes after that meeting finishes (within today).
     */
    fun computeMeetingAwareSnoozeMillis(
        events: List<CalendarEventBlock>,
        nowMillis: Long,
        snoozeMinutes: Int,
        dayEndMillis: Long
    ): Long {
        val base = snoozeTriggerMillis(nowMillis, snoozeMinutes)
        val postMeeting = FreeGapScanner.computeSmartDelayTriggerMillis(events, base)
        return if (postMeeting != null && postMeeting <= dayEndMillis) {
            postMeeting
        } else {
            base
        }
    }

    /**
     * Computes trigger timestamp for "Next Free Gap" snooze:
     * If currently busy, fires right after the current meeting block (+5m).
     * If currently free, skips ahead to the next free gap after the next upcoming meeting,
     * falling back to +60m if the rest of the day is open.
     */
    fun computeNextFreeGapSnoozeMillis(
        events: List<CalendarEventBlock>,
        nowMillis: Long,
        dayEndMillis: Long,
        fallbackMinutes: Int = 60
    ): Long {
        val merged = FreeGapScanner.mergeBusyBlocks(events)
        val currentlyBusy = merged.firstOrNull { nowMillis in it.startMillis until it.endMillis }
        if (currentlyBusy != null) {
            val afterBusy = currentlyBusy.endMillis + 5 * 60_000L
            return if (afterBusy <= dayEndMillis) afterBusy else snoozeTriggerMillis(nowMillis, fallbackMinutes)
        }
        val nextMeeting = merged.firstOrNull { it.startMillis > nowMillis && it.endMillis < dayEndMillis }
        if (nextMeeting != null) {
            val afterNext = nextMeeting.endMillis + 5 * 60_000L
            if (afterNext <= dayEndMillis) return afterNext
        }
        return snoozeTriggerMillis(nowMillis, fallbackMinutes)
    }

    /**
     * Deterministic lightweight stagger offset so multiple habits deferred past the same calendar
     * meeting do not collide in the exact same millisecond while still bundling cleanly in the shade.
     */
    fun staggerPostMeetingTriggerMillis(
        baseTriggerMillis: Long,
        habitId: Long,
        dayEndMillis: Long
    ): Long {
        val slot = ((habitId.coerceAtLeast(0L) % MAX_STAGGER_SLOTS).toInt())
        val staggered = baseTriggerMillis + (slot * STAGGER_STEP_MS)
        return if (staggered <= dayEndMillis) staggered else baseTriggerMillis
    }

    /**
     * Derives 3 sensible Quick-Log preset chips dynamically from [targetValue].
     * Kills hardcoded [10, 15, 20] chips for habits with targets like 1, 3, 5, 30, 100.
     */
    fun quickLogPresetsForTarget(targetValue: Double): List<Int> {
        val target = targetValue.roundToInt().coerceAtLeast(1)
        return when {
            target <= 1 -> listOf(1, 2, 3)
            target == 2 -> listOf(1, 2, 3)
            target == 3 -> listOf(1, 2, 3)
            target <= 6 -> listOf(1, (target / 2).coerceAtLeast(2), target).distinct().sorted()
            else -> {
                val half = (target * 0.5).roundToInt().coerceAtLeast(1)
                val threeQuarter = (target * 0.75).roundToInt().coerceAtLeast(half + 1)
                val finalTarget = maxOf(target, threeQuarter + 1)
                listOf(half, threeQuarter, finalTarget).distinct().sorted()
            }
        }
    }

    /**
     * Returns true when two timestamps fall within the same collision bucket window.
     */
    fun isInCollisionWindow(triggerA: Long, triggerB: Long): Boolean {
        return kotlin.math.abs(triggerA - triggerB) <= STAGGER_BUCKET_WINDOW_MS
    }
}
