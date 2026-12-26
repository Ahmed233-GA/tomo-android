package com.tomo.habits.core.domain

import com.tomo.habits.core.data.BackupSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
    fun backfillBeforeCreatedDateReflectsImmediatelyInUiAndEwma() {
        val today = LocalDate.of(2026, 12, 20)
        val habit = Habit(
            id = 5L,
            name = "Morning Walk",
            logType = HabitLogType.CHECK,
            scheduleType = ScheduleType.DAILY,
            createdDateEpochDay = today.toEpochDay()
        )

        // Backfill 5 days BEFORE createdDateEpochDay
        val entries = mutableMapOf<Long, HabitEntry>()
        for (offset in 5L downTo 0L) {
            val day = today.minusDays(offset)
            entries[day.toEpochDay()] = HabitEntry(5L, day.toEpochDay(), EntryStatus.DONE, value = 1.0)
        }

        val olderDay = today.minusDays(5)
        assertTrue(ScheduleEvaluator.isDaySatisfied(habit, entries[olderDay.toEpochDay()], olderDay))

        val updatedHabit = ScheduleEvaluator.withBackfilledCreatedDate(habit, olderDay.toEpochDay())
        assertEquals(olderDay.toEpochDay(), updatedHabit.createdDateEpochDay)

        val metrics = StreakCalculator.computeMetrics(habit, entries, today)
        assertTrue("Expected positive EWMA strength from backfilled days", metrics.strengthPercent > 20)
        assertEquals(6, metrics.currentRhythmDays)
        assertEquals(6, metrics.totalCompleted)
        assertEquals(100, metrics.consistency30dPercent)

        val history = HabitStrengthCalculator.computeStrengthHistory(habit, entries, today, windowDays = 7)
        assertEquals(7, history.size)
        assertTrue("Strength history should rise across backfilled days", history.last() > history.first())
    }

    @Test
    fun vacationOffModeFreezesEwmaRhythmAndSuppressesReminders() {
        val start = LocalDate.of(2026, 12, 1)
        val habit = Habit(
            id = 9L,
            name = "Workout",
            logType = HabitLogType.CHECK,
            scheduleType = ScheduleType.DAILY,
            createdDateEpochDay = start.toEpochDay()
        )
        val entries = mutableMapOf<Long, HabitEntry>()
        for (i in 0L..9L) {
            val d = start.plusDays(i).toEpochDay()
            entries[d] = HabitEntry(9L, d, EntryStatus.DONE, value = 1.0)
        }
        val day10 = start.plusDays(9)
        val baselineMetrics = StreakCalculator.computeMetrics(habit, entries, day10)

        // 5 unlogged days later WITH Off Mode enabled starting day 11
        val day15 = start.plusDays(14)
        val vacationStart = start.plusDays(10).toEpochDay()
        val frozenMetrics = StreakCalculator.computeMetrics(
            habit = habit,
            entriesByDay = entries,
            today = day15,
            isPaused = true,
            pausedSinceEpochDay = vacationStart
        )
        val decayedMetrics = StreakCalculator.computeMetrics(
            habit = habit,
            entriesByDay = entries,
            today = day15,
            isPaused = false
        )

        assertEquals(baselineMetrics.strengthPercent, frozenMetrics.strengthPercent)
        assertEquals(10, frozenMetrics.currentRhythmDays)
        assertEquals(baselineMetrics.consistency30dPercent, frozenMetrics.consistency30dPercent)
        assertTrue(decayedMetrics.strengthPercent < frozenMetrics.strengthPercent)
        assertEquals(0, decayedMetrics.currentRhythmDays)

        // Also works when vacationStartEpochDay is null (auto-infers from last entry + 1)
        val inferredFrozen = HabitStrengthCalculator.computeStrengthPercent(
            habit = habit,
            entriesByDay = entries,
            asOfDate = day15,
            isPaused = true,
            pausedSinceEpochDay = null
        )
        assertEquals(baselineMetrics.strengthPercent, inferredFrozen)

        // Reminders suppressed during Off Mode
        val settings = AppSettings(globalVacationMode = true)
        val now = ZonedDateTime.of(2026, 12, 15, 9, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        assertTrue(ReminderMath.shouldSuppressReminder(habit, null, day15, settings, now, ZoneOffset.UTC))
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
    fun reminderMathHandlesQuietHoursNextTriggerStaggerAndMeetingAwareSnooze() {
        val zone = ZoneOffset.UTC
        val now = ZonedDateTime.of(2026, 12, 11, 14, 0, 0, 0, zone).toInstant().toEpochMilli()
        val dayEnd = ZonedDateTime.of(2026, 12, 11, 23, 59, 59, 0, zone).toInstant().toEpochMilli()
        val reminder = HabitReminder(id = 1L, habitId = 1L, hour = 14, minute = 30)
        val next = ReminderMath.nextTriggerMillis(reminder, now, zone)
        assertNotNull(next)
        assertEquals(now + 30 * 60_000L, next)

        val settings = AppSettings(quietHoursEnabled = true, quietStartMinutes = 22 * 60, quietEndMinutes = 7 * 60)
        val lateNight = ZonedDateTime.of(2026, 12, 11, 23, 15, 0, 0, zone).toInstant().toEpochMilli()
        assertTrue(ReminderMath.isInQuietHours(settings, lateNight, zone))
        assertFalse(ReminderMath.isInQuietHours(settings, now, zone))

        // Post-meeting collision staggering separates two habits deferred past the same meeting
        val basePostMeeting = now + 60 * 60_000L
        val trigA = ReminderMath.staggerPostMeetingTriggerMillis(basePostMeeting, habitId = 1L, dayEndMillis = dayEnd)
        val trigB = ReminderMath.staggerPostMeetingTriggerMillis(basePostMeeting, habitId = 2L, dayEndMillis = dayEnd)
        assertNotEquals(trigA, trigB)
        assertTrue(ReminderMath.isInCollisionWindow(trigA, trigB))

        // Meeting-aware snooze pushes past an active meeting instead of firing inside it
        val meetingStart = now + 10 * 60_000L
        val meetingEnd = now + 50 * 60_000L
        val events = listOf(
            CalendarEventBlock(
                eventId = 10L,
                calendarId = 1L,
                title = "Standup",
                startMillis = meetingStart,
                endMillis = meetingEnd,
                allDay = false,
                calendarName = "Work"
            )
        )
        val snooze15 = ReminderMath.computeMeetingAwareSnoozeMillis(events, now, snoozeMinutes = 15, dayEndMillis = dayEnd)
        assertEquals(meetingEnd + 5 * 60_000L, snooze15)

        val nextGap = ReminderMath.computeNextFreeGapSnoozeMillis(events, now, dayEndMillis = dayEnd)
        assertEquals(meetingEnd + 5 * 60_000L, nextGap)
    }

    @Test
    fun durationFormattingAndDynamicQuickLogPresetsWorkAccurately() {
        assertEquals("0m", DurationFormatHelper.formatMinutes(0))
        assertEquals("45m", DurationFormatHelper.formatMinutes(45))
        assertEquals("2h", DurationFormatHelper.formatMinutes(120))
        assertEquals("9h 38m", DurationFormatHelper.formatMinutes(578))
        assertEquals("6h 17m", DurationFormatHelper.formatMinutes(377))

        assertEquals(listOf(1, 2, 3), ReminderMath.quickLogPresetsForTarget(3.0))
        assertEquals(listOf(10, 15, 20), ReminderMath.quickLogPresetsForTarget(20.0))
        assertEquals(listOf(50, 75, 100), ReminderMath.quickLogPresetsForTarget(100.0))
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
