package com.tomo.habits.core.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object ReminderMath {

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
        if (isInQuietHours(settings, nowMillis, zoneId)) return true
        if (todayEntry?.status == EntryStatus.SKIPPED) return true
        if (ScheduleEvaluator.isDaySatisfied(habit, todayEntry, today)) return true
        return false
    }

    fun snoozeTriggerMillis(nowMillis: Long, snoozeMinutes: Int = 20): Long {
        return nowMillis + snoozeMinutes.coerceAtLeast(1) * 60_000L
    }
}
