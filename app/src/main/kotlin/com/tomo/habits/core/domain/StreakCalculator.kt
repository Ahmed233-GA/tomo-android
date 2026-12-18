package com.tomo.habits.core.domain

import java.time.LocalDate
import kotlin.math.roundToInt

object StreakCalculator {

    fun computeMetrics(
        habit: Habit,
        entriesByDay: Map<Long, HabitEntry>,
        today: LocalDate
    ): HabitMetrics {
        val strength = HabitStrengthCalculator.computeStrengthPercent(habit, entriesByDay, today)
        val current = computeCurrentRhythm(habit, entriesByDay, today)
        val best = computeBestRhythm(habit, entriesByDay, today)
        val consistency30 = computeConsistencyPercent(habit, entriesByDay, today, windowDays = 30)
        val totalCompleted = entriesByDay.values.count { entry ->
            ScheduleEvaluator.isDaySatisfied(habit, entry, LocalDate.ofEpochDay(entry.epochDay))
        }
        val restDays = entriesByDay.values.count { it.status == EntryStatus.SKIPPED }
        return HabitMetrics(
            strengthPercent = strength,
            currentRhythmDays = current,
            bestRhythmDays = maxOf(best, current),
            consistency30dPercent = consistency30,
            totalCompleted = totalCompleted,
            restDaysCount = restDays
        )
    }

    fun computeCurrentRhythm(
        habit: Habit,
        entriesByDay: Map<Long, HabitEntry>,
        today: LocalDate
    ): Int {
        val todayEpoch = today.toEpochDay()
        val startEpoch = minOf(
            habit.createdDateEpochDay,
            entriesByDay.keys.minOrNull() ?: habit.createdDateEpochDay
        )
        if (todayEpoch < startEpoch) return 0

        val todayEntry = entriesByDay[todayEpoch]
        var day = if (
            ScheduleEvaluator.isDaySatisfied(habit, todayEntry, today) ||
            todayEntry?.status == EntryStatus.SKIPPED
        ) {
            todayEpoch
        } else {
            todayEpoch - 1
        }

        var streak = 0
        while (day >= startEpoch) {
            val date = LocalDate.ofEpochDay(day)
            val entry = entriesByDay[day]
            when {
                entry?.status == EntryStatus.SKIPPED -> Unit
                ScheduleEvaluator.isDaySatisfied(habit, entry, date) -> streak++
                habit.scheduleType == ScheduleType.TIMES_PER_WEEK -> {
                    val (done, target) = ScheduleEvaluator.weeklyProgress(habit, entriesByDay, date)
                    if (done < target && date.toEpochDay() < todayEpoch) break
                }
                !ScheduleEvaluator.isDueOn(habit, date) -> Unit
                else -> break
            }
            day--
        }
        return streak
    }

    fun computeBestRhythm(
        habit: Habit,
        entriesByDay: Map<Long, HabitEntry>,
        today: LocalDate
    ): Int {
        val endEpoch = today.toEpochDay()
        val startEpoch = minOf(
            habit.createdDateEpochDay,
            entriesByDay.keys.minOrNull() ?: habit.createdDateEpochDay
        )
        if (endEpoch < startEpoch) return 0

        var best = 0
        var running = 0
        var day = startEpoch
        while (day <= endEpoch) {
            val date = LocalDate.ofEpochDay(day)
            val entry = entriesByDay[day]
            when {
                entry?.status == EntryStatus.SKIPPED -> Unit
                ScheduleEvaluator.isDaySatisfied(habit, entry, date) -> {
                    running++
                    if (running > best) best = running
                }
                habit.scheduleType == ScheduleType.TIMES_PER_WEEK -> {
                    val (done, target) = ScheduleEvaluator.weeklyProgress(habit, entriesByDay, date)
                    if (done < target) running = 0
                }
                !ScheduleEvaluator.isDueOn(habit, date) -> Unit
                else -> running = 0
            }
            day++
        }
        return best
    }

    fun computeConsistencyPercent(
        habit: Habit,
        entriesByDay: Map<Long, HabitEntry>,
        today: LocalDate,
        windowDays: Int = 30
    ): Int {
        val endEpoch = today.toEpochDay()
        val startEpoch = maxOf(habit.createdDateEpochDay, endEpoch - (windowDays - 1))
        if (endEpoch < startEpoch) return 0

        var dueDays = 0
        var satisfiedDays = 0
        var day = startEpoch
        while (day <= endEpoch) {
            val date = LocalDate.ofEpochDay(day)
            val entry = entriesByDay[day]
            if (entry?.status == EntryStatus.SKIPPED) {
                day++
                continue
            }
            if (ScheduleEvaluator.isDueOn(habit, date)) {
                dueDays++
                if (ScheduleEvaluator.isDaySatisfied(habit, entry, date)) satisfiedDays++
            }
            day++
        }
        if (dueDays == 0) return 0
        return ((satisfiedDays.toDouble() / dueDays.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    }
}
