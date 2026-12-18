package com.tomo.habits.core.domain

import java.time.LocalDate
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Exponentially Weighted Moving Average (EWMA) Habit Strength engine.
 * S_t = S_{t-1} * m + x_t * (1 - m), where m = 0.5^(sqrt(f) / 13).
 * Forgiving Skip (Rest Day) and non-due days hold S_t = S_{t-1} neutrally.
 */
object HabitStrengthCalculator {

    fun decayMultiplier(dailyFrequency: Double): Double {
        val f = dailyFrequency.coerceIn(1.0 / 30.0, 1.0)
        return 0.5.pow(sqrt(f) / 13.0)
    }

    fun computeStrengthPercent(
        habit: Habit,
        entriesByDay: Map<Long, HabitEntry>,
        asOfDate: LocalDate
    ): Int {
        val endEpoch = asOfDate.toEpochDay()
        val startEpoch = minOf(
            habit.createdDateEpochDay,
            entriesByDay.keys.minOrNull() ?: habit.createdDateEpochDay
        )
        if (endEpoch < startEpoch) return 0

        val multiplier = decayMultiplier(ScheduleEvaluator.dailyTargetFrequency(habit))
        var score = 0.0

        var day = startEpoch
        while (day <= endEpoch) {
            val localDate = LocalDate.ofEpochDay(day)
            val entry = entriesByDay[day]

            if (entry?.status == EntryStatus.SKIPPED) {
                day++
                continue
            }

            val isDue = ScheduleEvaluator.isDueOn(habit, localDate)
            val x = completionRatio(habit, entry, localDate, isDue)
            if (x != null) {
                score = score * multiplier + x * (1.0 - multiplier)
            }
            day++
        }

        return (score * 100.0).roundToInt().coerceIn(0, 100)
    }

    fun computeStrengthHistory(
        habit: Habit,
        entriesByDay: Map<Long, HabitEntry>,
        asOfDate: LocalDate,
        windowDays: Int = 30
    ): List<Float> {
        val safeWindow = windowDays.coerceAtLeast(1)
        val endEpoch = asOfDate.toEpochDay()
        val windowStartEpoch = endEpoch - (safeWindow - 1)
        val startEpoch = minOf(
            habit.createdDateEpochDay,
            entriesByDay.keys.minOrNull() ?: habit.createdDateEpochDay,
            windowStartEpoch
        )

        val multiplier = decayMultiplier(ScheduleEvaluator.dailyTargetFrequency(habit))
        var score = 0.0
        val result = ArrayList<Float>(safeWindow)

        var day = startEpoch
        while (day <= endEpoch) {
            val localDate = LocalDate.ofEpochDay(day)
            val entry = entriesByDay[day]
            if (day >= habit.createdDateEpochDay && entry?.status != EntryStatus.SKIPPED) {
                val isDue = ScheduleEvaluator.isDueOn(habit, localDate)
                val x = completionRatio(habit, entry, localDate, isDue)
                if (x != null) {
                    score = score * multiplier + x * (1.0 - multiplier)
                }
            }
            if (day >= windowStartEpoch) {
                result.add(score.toFloat().coerceIn(0f, 1f))
            }
            day++
        }
        return result
    }

    private fun completionRatio(
        habit: Habit,
        entry: HabitEntry?,
        date: LocalDate,
        isDue: Boolean
    ): Double? {
        if (date.toEpochDay() < habit.createdDateEpochDay && entry == null) return null

        return when (habit.logType) {
            HabitLogType.CHECK -> {
                when {
                    entry?.status == EntryStatus.DONE -> 1.0
                    !isDue -> null
                    else -> 0.0
                }
            }
            HabitLogType.COUNTER, HabitLogType.MANUAL_NOTE -> {
                val target = habit.targetValue.coerceAtLeast(1.0)
                when {
                    entry?.status == EntryStatus.DONE -> 1.0
                    entry != null && entry.value > 0.0 -> (entry.value / target).coerceIn(0.0, 1.0)
                    entry != null && entry.note.isNotBlank() -> 1.0
                    !isDue -> null
                    else -> 0.0
                }
            }
        }
    }
}
