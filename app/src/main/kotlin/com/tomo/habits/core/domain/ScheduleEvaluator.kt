package com.tomo.habits.core.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale

object ScheduleEvaluator {

    /**
     * Advances a habit's effective creation date backward when the user backfills an older day,
     * ensuring schedules, heatmaps, and EWMA reflect the backfilled date immediately.
     */
    fun withBackfilledCreatedDate(habit: Habit, epochDay: Long): Habit {
        return if (epochDay < habit.createdDateEpochDay) {
            habit.copy(createdDateEpochDay = epochDay)
        } else {
            habit
        }
    }

    fun effectiveCreatedEpochDay(habit: Habit, entriesByDay: Map<Long, HabitEntry>): Long {
        val earliestEntry = entriesByDay.keys.minOrNull()
        return if (earliestEntry != null) {
            minOf(habit.createdDateEpochDay, earliestEntry)
        } else {
            habit.createdDateEpochDay
        }
    }

    fun isDueOn(habit: Habit, date: LocalDate): Boolean {
        return isDueOn(habit, date, habit.createdDateEpochDay)
    }

    fun isDueOn(habit: Habit, date: LocalDate, effectiveCreatedEpochDay: Long): Boolean {
        val epochDay = date.toEpochDay()
        if (epochDay < effectiveCreatedEpochDay) return false
        return when (habit.scheduleType) {
            ScheduleType.DAILY -> true
            ScheduleType.SPECIFIC_DAYS -> DayOfWeekMask.contains(habit.daysOfWeekMask, date.dayOfWeek)
            ScheduleType.TIMES_PER_WEEK -> true
            ScheduleType.EVERY_N_DAYS -> {
                val interval = habit.intervalDays.coerceAtLeast(2)
                val diff = epochDay - effectiveCreatedEpochDay
                diff >= 0 && (diff % interval == 0L)
            }
        }
    }

    fun dailyTargetFrequency(habit: Habit): Double {
        return when (habit.scheduleType) {
            ScheduleType.DAILY -> 1.0
            ScheduleType.SPECIFIC_DAYS -> {
                val activeDays = DayOfWeekMask.count(habit.daysOfWeekMask).coerceIn(1, 7)
                activeDays / 7.0
            }
            ScheduleType.TIMES_PER_WEEK -> habit.timesPerWeek.coerceIn(1, 7) / 7.0
            ScheduleType.EVERY_N_DAYS -> 1.0 / habit.intervalDays.coerceAtLeast(2).toDouble()
        }
    }

    fun weeklyProgress(
        habit: Habit,
        entriesByDay: Map<Long, HabitEntry>,
        date: LocalDate
    ): Pair<Int, Int> {
        val weekStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        var done = 0
        for (offset in 0L..6L) {
            val day = weekStart.plusDays(offset)
            val entry = entriesByDay[day.toEpochDay()]
            if (isDaySatisfied(habit, entry, day)) done++
        }
        val target = when (habit.scheduleType) {
            ScheduleType.TIMES_PER_WEEK -> habit.timesPerWeek.coerceIn(1, 7)
            ScheduleType.SPECIFIC_DAYS -> DayOfWeekMask.count(habit.daysOfWeekMask).coerceIn(1, 7)
            ScheduleType.DAILY -> 7
            ScheduleType.EVERY_N_DAYS -> (7 / habit.intervalDays.coerceAtLeast(2)).coerceAtLeast(1)
        }
        return done to target
    }

    /**
     * Evaluates whether [entry] satisfies [habit] on [date].
     * Allows backfilled entries logged before [Habit.createdDateEpochDay] to count immediately.
     */
    fun isDaySatisfied(habit: Habit, entry: HabitEntry?, date: LocalDate): Boolean {
        if (entry == null) return false
        if (entry.status == EntryStatus.SKIPPED || entry.status == EntryStatus.MISSED) return false
        return when (habit.logType) {
            HabitLogType.CHECK -> entry.status == EntryStatus.DONE
            HabitLogType.COUNTER -> {
                entry.status == EntryStatus.DONE || entry.value >= habit.targetValue.coerceAtLeast(1.0)
            }
            HabitLogType.MANUAL_NOTE -> {
                entry.status == EntryStatus.DONE ||
                    (habit.targetValue > 1.0 && entry.value >= habit.targetValue) ||
                    (habit.targetValue <= 1.0 && entry.note.isNotBlank())
            }
        }
    }

    fun scheduleSummary(habit: Habit, locale: Locale = Locale.getDefault()): String = when (habit.scheduleType) {
        ScheduleType.DAILY -> "Daily"
        ScheduleType.SPECIFIC_DAYS -> DayOfWeekMask.shortLabels(habit.daysOfWeekMask, locale)
        ScheduleType.TIMES_PER_WEEK -> "${habit.timesPerWeek.coerceIn(1, 7)}x / week"
        ScheduleType.EVERY_N_DAYS -> "Every ${habit.intervalDays.coerceAtLeast(2)} days"
    }
}
