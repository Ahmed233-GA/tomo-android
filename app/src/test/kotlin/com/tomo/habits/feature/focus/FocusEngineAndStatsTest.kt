package com.tomo.habits.feature.focus

import com.tomo.habits.core.domain.ActiveFocusState
import com.tomo.habits.core.domain.FocusMode
import com.tomo.habits.core.domain.FocusPhase
import com.tomo.habits.core.domain.FocusSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime

class FocusEngineAndStatsTest {

    private val zone = ZoneOffset.UTC

    private fun millisAt(date: LocalDate, hour: Int, minute: Int = 0): Long {
        return ZonedDateTime.of(date.year, date.monthValue, date.dayOfMonth, hour, minute, 0, 0, zone)
            .toInstant()
            .toEpochMilli()
    }

    @Test
    fun activeFocusStateComputesElapsedAndRemainingAcrossPauseResumeAndOverflow() {
        val inactive = ActiveFocusState(isActive = false, targetDurationSeconds = 25 * 60)
        assertEquals(0, inactive.currentElapsedSeconds(100_000L))
        assertEquals(25 * 60, inactive.currentRemainingSeconds(100_000L))

        val running = ActiveFocusState(
            isActive = true,
            isRunning = true,
            phase = FocusPhase.WORK,
            mode = FocusMode.POMODORO,
            targetDurationSeconds = 25 * 60,
            segmentStartElapsedMs = 10_000L,
            accumulatedSeconds = 120
        )
        // +95s live delta -> 215s elapsed, 1285s remaining
        assertEquals(215, running.currentElapsedSeconds(105_000L))
        assertEquals(1500 - 215, running.currentRemainingSeconds(105_000L))

        // Negative clock delta clamps safely
        assertEquals(120, running.currentElapsedSeconds(5_000L))

        // Paused state ignores live elapsedRealtime progression
        val paused = running.copy(isRunning = false, accumulatedSeconds = 300, segmentStartElapsedMs = 0L)
        assertEquals(300, paused.currentElapsedSeconds(999_000L))
        assertEquals(1200, paused.currentRemainingSeconds(999_000L))

        // Elapsed past target clamps remaining at 0
        assertEquals(0, running.currentRemainingSeconds(10_000L + 2_000_000L))
    }

    @Test
    fun activeFocusStateReconcilesElapsedWallClockAfterReboot() {
        val startedWall = 1_700_000_000_000L
        val stateBeforeReboot = ActiveFocusState(
            isActive = true,
            isRunning = true,
            phase = FocusPhase.WORK,
            mode = FocusMode.POMODORO,
            targetDurationSeconds = 25 * 60,
            segmentStartElapsedMs = 9_500_000L,
            accumulatedSeconds = 60,
            sessionStartedWallMs = startedWall
        )
        // After reboot, elapsedRealtime resets to 45_000ms while 10 minutes wall time passed
        val reconciled = stateBeforeReboot.reconcileAfterReboot(
            nowWallMs = startedWall + 600_000L,
            nowElapsedMs = 45_000L
        )
        assertEquals(600, reconciled.accumulatedSeconds)
        assertEquals(45_000L, reconciled.segmentStartElapsedMs)
        assertEquals(900, reconciled.currentRemainingSeconds(45_000L))
    }

    @Test
    fun formatDurationSummaryFormatsHoursAndMinutesCleanly() {
        assertEquals("0m", FocusStatsCalculator.formatDurationSummary(0))
        assertEquals("25m", FocusStatsCalculator.formatDurationSummary(25))
        assertEquals("1h", FocusStatsCalculator.formatDurationSummary(60))
        assertEquals("6h 17m", FocusStatsCalculator.formatDurationSummary(377))
        assertEquals("9h 38m", FocusStatsCalculator.formatDurationSummary(578))
    }

    @Test
    fun todayFocusSummaryFiltersSumsAndSortsChronologically() {
        val today = LocalDate.of(2026, 12, 18)
        val yesterday = today.minusDays(1)

        val empty = FocusStatsCalculator.todayFocusSummary(emptyList(), zone, today)
        assertEquals(0, empty.totalMinutes)
        assertEquals(0, empty.sessionCount)
        assertTrue(empty.todaySessionsSorted.isEmpty())

        val afternoon = FocusSession(
            id = 2L,
            habitId = 10L,
            habitName = "Deep Reading",
            startTimeMillis = millisAt(today, 14, 30),
            endTimeMillis = millisAt(today, 14, 55),
            durationMinutes = 25
        )
        val morning = FocusSession(
            id = 1L,
            habitId = 10L,
            habitName = "Deep Reading",
            startTimeMillis = millisAt(today, 9, 0),
            endTimeMillis = millisAt(today, 9, 45),
            durationMinutes = 45
        )
        val prevDay = FocusSession(
            id = 3L,
            habitId = 10L,
            habitName = "Deep Reading",
            startTimeMillis = millisAt(yesterday, 20, 0),
            endTimeMillis = millisAt(yesterday, 20, 30),
            durationMinutes = 30
        )

        val summary = FocusStatsCalculator.todayFocusSummary(
            sessions = listOf(afternoon, prevDay, morning),
            zoneId = zone,
            today = today
        )

        assertEquals(70, summary.totalMinutes)
        assertEquals(2, summary.sessionCount)
        assertEquals(listOf(morning, afternoon), summary.todaySessionsSorted)
    }

    @Test
    fun weeklyFocusTrendReturnsSevenDaysEndingTodayWithAggregatedMinutes() {
        val today = LocalDate.of(2026, 12, 18)

        val emptyTrend = FocusStatsCalculator.weeklyFocusTrend(emptyList(), zone, today)
        assertEquals(7, emptyTrend.size)
        assertTrue(emptyTrend.all { it.minutes == 0 })
        assertEquals(1, emptyTrend.count { it.isToday })
        assertEquals(today, emptyTrend.last().date)
        assertTrue(emptyTrend.last().isToday)

        val sessions = listOf(
            FocusSession(
                id = 1L,
                startTimeMillis = millisAt(today.minusDays(7), 10, 0),
                endTimeMillis = millisAt(today.minusDays(7), 10, 30),
                durationMinutes = 30
            ),
            FocusSession(
                id = 2L,
                startTimeMillis = millisAt(today.minusDays(6), 8, 0),
                endTimeMillis = millisAt(today.minusDays(6), 8, 25),
                durationMinutes = 25
            ),
            FocusSession(
                id = 3L,
                startTimeMillis = millisAt(today, 9, 0),
                endTimeMillis = millisAt(today, 9, 25),
                durationMinutes = 25
            ),
            FocusSession(
                id = 4L,
                startTimeMillis = millisAt(today, 16, 0),
                endTimeMillis = millisAt(today, 16, 20),
                durationMinutes = 20
            )
        )

        val trend = FocusStatsCalculator.weeklyFocusTrend(sessions, zone, today)
        assertEquals(7, trend.size)
        assertEquals(today.minusDays(6), trend.first().date)
        assertEquals(25, trend.first().minutes)
        assertFalse(trend.first().isToday)

        assertEquals(today, trend.last().date)
        assertEquals(45, trend.last().minutes)
        assertTrue(trend.last().isToday)
        assertEquals(0, trend[3].minutes)
    }

    @Test
    fun mostFocusedWindowHandlesEmptyAndFindsBestTwoHourBucket() {
        assertNull(FocusStatsCalculator.mostFocusedWindow(emptyList(), zone))
        assertNull(
            FocusStatsCalculator.mostFocusedWindow(
                listOf(FocusSession(startTimeMillis = 0L, endTimeMillis = 0L, durationMinutes = 0)),
                zone
            )
        )

        val day = LocalDate.of(2026, 12, 18)
        val singleMorning = listOf(
            FocusSession(
                startTimeMillis = millisAt(day, 9, 15),
                endTimeMillis = millisAt(day, 9, 40),
                durationMinutes = 25
            )
        )
        val singlePeak = FocusStatsCalculator.mostFocusedWindow(singleMorning, zone)
        assertNotNull(singlePeak)
        assertEquals("09:00 – 11:00 AM", singlePeak!!.label)
        assertEquals(25, singlePeak.totalMinutes)
        assertEquals(100, singlePeak.sharePercent)

        val mixed = listOf(
            FocusSession(
                startTimeMillis = millisAt(day, 9, 10),
                endTimeMillis = millisAt(day, 9, 35),
                durationMinutes = 25
            ),
            FocusSession(
                startTimeMillis = millisAt(day, 10, 20),
                endTimeMillis = millisAt(day, 10, 55),
                durationMinutes = 35
            ),
            FocusSession(
                startTimeMillis = millisAt(day, 15, 0),
                endTimeMillis = millisAt(day, 15, 20),
                durationMinutes = 20
            )
        )
        val mixedPeak = FocusStatsCalculator.mostFocusedWindow(mixed, zone)
        assertNotNull(mixedPeak)
        assertEquals(9, mixedPeak!!.startHour)
        assertEquals(11, mixedPeak.endHour)
        assertEquals("09:00 – 11:00 AM", mixedPeak.label)
        assertEquals(60, mixedPeak.totalMinutes)
        assertEquals(75, mixedPeak.sharePercent)

        val crossNoon = listOf(
            FocusSession(
                startTimeMillis = millisAt(day, 11, 30),
                endTimeMillis = millisAt(day, 11, 55),
                durationMinutes = 25
            ),
            FocusSession(
                startTimeMillis = millisAt(day, 12, 15),
                endTimeMillis = millisAt(day, 12, 40),
                durationMinutes = 25
            )
        )
        val noonPeak = FocusStatsCalculator.mostFocusedWindow(crossNoon, zone)
        assertNotNull(noonPeak)
        assertEquals("11:00 AM – 01:00 PM", noonPeak!!.label)
    }
}
