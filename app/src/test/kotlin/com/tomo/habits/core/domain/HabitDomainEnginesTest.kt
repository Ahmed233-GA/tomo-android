package com.tomo.habits.core.domain

import com.tomo.habits.core.data.BackupSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime

class HabitDomainEnginesTest {

    @Test
    fun forgivingSkipPreservesEwmaStrengthAndRhythm() {
        val start = LocalDate.of(2026, 12, 1)
        val habit = Habit(
            id = 1L,
            name = "Deep Reading",
            logType = HabitLogType.MANUAL_NOTE,
            targetValue = 15.0,
            unit = "pages",
            scheduleType = ScheduleType.DAILY,
            createdDateEpochDay = start.toEpochDay()
        )
        val entries = mutableMapOf<Long, HabitEntry>()
        for (i in 0L..9L) {
            val d = start.plusDays(i).toEpochDay()
            entries[d] = HabitEntry(1L, d, EntryStatus.DONE, value = 15.0)
        }
        val strengthDay10 = HabitStrengthCalculator.computeStrengthPercent(habit, entries, start.plusDays(9))

        val day11 = start.plusDays(10).toEpochDay()
        entries[day11] = HabitEntry(1L, day11, EntryStatus.SKIPPED)
        val strengthAfterSkip = HabitStrengthCalculator.computeStrengthPercent(habit, entries, start.plusDays(10))
        val metrics = StreakCalculator.computeMetrics(habit, entries, start.plusDays(10))

        assertEquals(strengthDay10, strengthAfterSkip)
        assertEquals(10, metrics.currentRhythmDays)
        assertEquals(1, metrics.restDaysCount)
    }

    @Test
    fun counterHabitAutoSatisfiesAtTarget() {
        val day = LocalDate.of(2026, 12, 11)
        val habit = Habit(
            id = 2L,
            name = "Hydration",
            logType = HabitLogType.COUNTER,
            targetValue = 3.0,
            unit = "cups",
            createdDateEpochDay = day.toEpochDay()
        )
        assertFalse(ScheduleEvaluator.isDaySatisfied(habit, HabitEntry(2L, day.toEpochDay(), EntryStatus.PARTIAL, value = 2.0), day))
        assertTrue(ScheduleEvaluator.isDaySatisfied(habit, HabitEntry(2L, day.toEpochDay(), EntryStatus.DONE, value = 3.0), day))
    }

    @Test
    fun reminderMathHandlesQuietHoursAndNextTrigger() {
        val zone = ZoneOffset.UTC
        val now = ZonedDateTime.of(2026, 12, 11, 14, 0, 0, 0, zone).toInstant().toEpochMilli()
        val reminder = HabitReminder(id = 1L, habitId = 1L, hour = 14, minute = 30)
        val next = ReminderMath.nextTriggerMillis(reminder, now, zone)
        assertNotNull(next)
        assertEquals(now + 30 * 60_000L, next)

        val settings = AppSettings(quietHoursEnabled = true, quietStartMinutes = 22 * 60, quietEndMinutes = 7 * 60)
        val lateNight = ZonedDateTime.of(2026, 12, 11, 23, 15, 0, 0, zone).toInstant().toEpochMilli()
        assertTrue(ReminderMath.isInQuietHours(settings, lateNight, zone))
        assertFalse(ReminderMath.isInQuietHours(settings, now, zone))
    }

    @Test
    fun backupSerializerJsonRoundTripAndCsvExport() {
        val today = LocalDate.of(2026, 12, 11).toEpochDay()
        val habit = Habit(
            id = 7L,
            name = "Deep Reading",
            logType = HabitLogType.MANUAL_NOTE,
            targetValue = 15.0,
            unit = "pages",
            personalCue = "10 pages before checking phone",
            createdDateEpochDay = today
        )
        val entry = HabitEntry(7L, today, EntryStatus.DONE, value = 18.0, note = "Chapter 4")
        val reminder = HabitReminder(3L, 7L, 14, 30)

        val json = BackupSerializer.exportJson(listOf(habit), listOf(entry), listOf(reminder))
        val (h2, e2, r2) = BackupSerializer.importJson(json)
        assertEquals(1, h2.size)
        assertEquals("Deep Reading", h2.first().name)
        assertEquals("10 pages before checking phone", h2.first().personalCue)
        assertEquals(18.0, e2.first().value, 0.001)
        assertEquals(14, r2.first().hour)

        val csv = BackupSerializer.exportCsv(listOf(habit), listOf(entry))
        assertTrue(csv.contains("Deep Reading"))
        assertTrue(csv.contains("Chapter 4"))
    }
}
