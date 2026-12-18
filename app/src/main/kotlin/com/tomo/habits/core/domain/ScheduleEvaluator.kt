package com.tomo.habits.core.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

object ScheduleEvaluator {

    fun isDueOn(habit: Habit, date: LocalDate): Boolean {
        val epochDay = date.toEpochDay()
        if (epochDay < habit.createdDateEpochDay) return false
        return when (habit.scheduleType) {
            ScheduleType.DAILY -> true
            ScheduleType.SPECIFIC_DAYS -> DayOfWeekMask.contains(habit.daysOfWeekMask, date.dayOfWeek)
            ScheduleType.TIMES_PER_WEEK -> true
            ScheduleType.EVERY_N_DAYS -> {
                val interval = habit.intervalDays.coerceAtLeast(2)
                val diff = epochDay - habit.createdDateEpochDay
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

    fun isDaySatisfied(habit: Habit, entry: HabitEntry?, date: LocalDate): Boolean {
        if (date.toEpochDay() < habit.createdDateEpochDay) return false
        if (entry == null) return false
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

    fun scheduleSummary(habit: Habit): String = when (habit.scheduleType) {
        ScheduleType.DAILY -> "Daily"
        ScheduleType.SPECIFIC_DAYS -> DayOfWeekMask.shortLabels(habit.daysOfWeekMask)
        ScheduleType.TIMES_PER_WEEK -> "${habit.timesPerWeek.coerceIn(1, 7)}x / week"
        ScheduleType.EVERY_N_DAYS -> "Every ${habit.intervalDays.coerceAtLeast(2)} days"
    }
}
