package com.tomo.habits.core.domain

import java.time.LocalDate
import kotlin.math.roundToInt

object StreakCalculator {

    fun computeMetrics(
        habit: Habit,
        entriesByDay: Map<Long, HabitEntry>,
        today: LocalDate,
        isPaused: Boolean = false,
        pausedSinceEpochDay: Long? = null
    ): HabitMetrics {
        val strength = HabitStrengthCalculator.computeStrengthPercent(
            habit = habit,
            entriesByDay = entriesByDay,
            asOfDate = today,
            isPaused = isPaused,
            pausedSinceEpochDay = pausedSinceEpochDay
        )
        val current = computeCurrentRhythm(habit, entriesByDay, today, isPaused, pausedSinceEpochDay)
        val best = computeBestRhythm(habit, entriesByDay, today, isPaused, pausedSinceEpochDay)
        val consistency30 = computeConsistencyPercent(
            habit = habit,
            entriesByDay = entriesByDay,
            today = today,
            windowDays = 30,
            isPaused = isPaused,
            pausedSinceEpochDay = pausedSinceEpochDay
        )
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
        today: LocalDate,
        isPaused: Boolean = false,
        pausedSinceEpochDay: Long? = null
    ): Int {
        val todayEpoch = today.toEpochDay()
        val effectiveCreated = ScheduleEvaluator.effectiveCreatedEpochDay(habit, entriesByDay)
        if (todayEpoch < effectiveCreated) return 0

        val effectivePausedFrom = HabitStrengthCalculator.resolvePausedStartEpochDay(
            isPaused = isPaused,
            pausedSinceEpochDay = pausedSinceEpochDay,
            entriesByDay = entriesByDay,
            asOfEpochDay = todayEpoch
        )

        val todayEntry = entriesByDay[todayEpoch]
        var day = if (
            ScheduleEvaluator.isDaySatisfied(habit, todayEntry, today) ||
            todayEntry?.status == EntryStatus.SKIPPED ||
            (effectivePausedFrom != null && todayEpoch >= effectivePausedFrom)
        ) {
            todayEpoch
        } else {
            todayEpoch - 1
        }

        var streak = 0
        while (day >= effectiveCreated) {
            val date = LocalDate.ofEpochDay(day)
            val entry = entriesByDay[day]
            when {
                entry?.status == EntryStatus.SKIPPED -> Unit
                ScheduleEvaluator.isDaySatisfied(habit, entry, date) -> streak++
                effectivePausedFrom != null && day >= effectivePausedFrom && entry == null -> Unit
                habit.scheduleType == ScheduleType.TIMES_PER_WEEK -> {
                    val (done, target) = ScheduleEvaluator.weeklyProgress(habit, entriesByDay, date)
                    if (done < target && date.toEpochDay() < todayEpoch) break
                }
                !ScheduleEvaluator.isDueOn(habit, date, effectiveCreated) -> Unit
                else -> break
            }
            day--
        }
        return streak
    }

    fun computeBestRhythm(
        habit: Habit,
        entriesByDay: Map<Long, HabitEntry>,
        today: LocalDate,
        isPaused: Boolean = false,
        pausedSinceEpochDay: Long? = null
    ): Int {
        val endEpoch = today.toEpochDay()
        val effectiveCreated = ScheduleEvaluator.effectiveCreatedEpochDay(habit, entriesByDay)
        if (endEpoch < effectiveCreated) return 0

        val effectivePausedFrom = HabitStrengthCalculator.resolvePausedStartEpochDay(
            isPaused = isPaused,
            pausedSinceEpochDay = pausedSinceEpochDay,
            entriesByDay = entriesByDay,
            asOfEpochDay = endEpoch
        )

        var best = 0
        var running = 0
        var day = effectiveCreated
        while (day <= endEpoch) {
            val date = LocalDate.ofEpochDay(day)
            val entry = entriesByDay[day]
            when {
                entry?.status == EntryStatus.SKIPPED -> Unit
                ScheduleEvaluator.isDaySatisfied(habit, entry, date) -> {
                    running++
                    if (running > best) best = running
                }
                effectivePausedFrom != null && day >= effectivePausedFrom && entry == null -> Unit
                habit.scheduleType == ScheduleType.TIMES_PER_WEEK -> {
                    val (done, target) = ScheduleEvaluator.weeklyProgress(habit, entriesByDay, date)
                    if (done < target) running = 0
                }
                !ScheduleEvaluator.isDueOn(habit, date, effectiveCreated) -> Unit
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
        windowDays: Int = 30,
        isPaused: Boolean = false,
        pausedSinceEpochDay: Long? = null
    ): Int {
        val endEpoch = today.toEpochDay()
        val effectiveCreated = ScheduleEvaluator.effectiveCreatedEpochDay(habit, entriesByDay)
        val startEpoch = maxOf(effectiveCreated, endEpoch - (windowDays - 1))
        if (endEpoch < startEpoch) return 0

        val effectivePausedFrom = HabitStrengthCalculator.resolvePausedStartEpochDay(
            isPaused = isPaused,
            pausedSinceEpochDay = pausedSinceEpochDay,
            entriesByDay = entriesByDay,
            asOfEpochDay = endEpoch
        )

        var dueDays = 0
        var satisfiedDays = 0
        var day = startEpoch
        while (day <= endEpoch) {
            val date = LocalDate.ofEpochDay(day)
            val entry = entriesByDay[day]
            if (entry?.status == EntryStatus.SKIPPED ||
                (effectivePausedFrom != null && day >= effectivePausedFrom && entry == null)
            ) {
                day++
                continue
            }
            if (ScheduleEvaluator.isDueOn(habit, date, effectiveCreated)) {
                dueDays++
                if (ScheduleEvaluator.isDaySatisfied(habit, entry, date)) satisfiedDays++
            }
            day++
        }
        if (dueDays == 0) return 0
        return ((satisfiedDays.toDouble() / dueDays.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    }
}
