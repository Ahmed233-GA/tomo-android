package com.tomo.habits.feature.focus

import com.tomo.habits.core.domain.FocusSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

data class TodayFocusSummary(
    val totalMinutes: Int,
    val sessionCount: Int,
    val todaySessionsSorted: List<FocusSession>
)

data class DailyFocusBar(
    val date: LocalDate,
    val dayLabel: String,
    val minutes: Int,
    val isToday: Boolean
)

data class PeakFocusWindow(
    val startHour: Int,
    val endHour: Int,
    val label: String,
    val totalMinutes: Int,
    val sharePercent: Int
)

/**
 * Pure JVM-testable analytics over [FocusSession] history.
 */
object FocusStatsCalculator {

    fun todayFocusSummary(
        sessions: List<FocusSession>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): TodayFocusSummary {
        val todaySessions = sessions
            .filter { session ->
                sessionDate(session, zoneId) == today
            }
            .sortedBy { it.startTimeMillis }

        return TodayFocusSummary(
            totalMinutes = todaySessions.sumOf { it.durationMinutes.coerceAtLeast(0) },
            sessionCount = todaySessions.size,
            todaySessionsSorted = todaySessions
        )
    }

    /**
     * Rolling 7-day focus minutes ending on [today].
     */
    fun weeklyFocusTrend(
        sessions: List<FocusSession>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): List<DailyFocusBar> {
        val startDay = today.minusDays(6)
        val minutesByDate = HashMap<LocalDate, Int>(7)
        for (session in sessions) {
            val date = sessionDate(session, zoneId)
            if (!date.isBefore(startDay) && !date.isAfter(today)) {
                val mins = session.durationMinutes.coerceAtLeast(0)
                minutesByDate[date] = (minutesByDate[date] ?: 0) + mins
            }
        }

        return (0L..6L).map { offset ->
            val date = startDay.plusDays(offset)
            DailyFocusBar(
                date = date,
                dayLabel = shortDayLabel(date.dayOfWeek),
                minutes = minutesByDate[date] ?: 0,
                isToday = date == today
            )
        }
    }

    /**
     * Finds the highest-volume 2-hour sliding window across all recorded sessions.
     * Ties prefer the bucket whose starting hour holds more focus minutes, then earlier hour.
     */
    fun mostFocusedWindow(
        sessions: List<FocusSession>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): PeakFocusWindow? {
        if (sessions.isEmpty()) return null

        val hourlyMinutes = IntArray(24)
        var totalAllMinutes = 0
        for (session in sessions) {
            val mins = session.durationMinutes.coerceAtLeast(0)
            if (mins <= 0) continue
            val hour = Instant.ofEpochMilli(session.startTimeMillis)
                .atZone(zoneId)
                .hour
                .coerceIn(0, 23)
            hourlyMinutes[hour] += mins
            totalAllMinutes += mins
        }

        if (totalAllMinutes <= 0) return null

        var bestStartHour = 0
        var bestWindowMinutes = -1
        var bestAnchorHourMinutes = -1

        for (startHour in 0..22) {
            val windowMinutes = hourlyMinutes[startHour] + hourlyMinutes[startHour + 1]
            val anchorMinutes = hourlyMinutes[startHour]
            val isBetter = when {
                windowMinutes > bestWindowMinutes -> true
                windowMinutes == bestWindowMinutes && anchorMinutes > bestAnchorHourMinutes -> true
                else -> false
            }
            if (isBetter) {
                bestStartHour = startHour
                bestWindowMinutes = windowMinutes
                bestAnchorHourMinutes = anchorMinutes
            }
        }

        if (bestWindowMinutes <= 0) return null

        val sharePercent = ((bestWindowMinutes.toDouble() / totalAllMinutes.toDouble()) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)

        return PeakFocusWindow(
            startHour = bestStartHour,
            endHour = bestStartHour + 2,
            label = formatTwoHourWindow(bestStartHour, bestStartHour + 2),
            totalMinutes = bestWindowMinutes,
            sharePercent = sharePercent
        )
    }

    fun formatDurationSummary(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60
        val mins = safe % 60
        return when {
            hours == 0 -> "${mins}m"
            mins == 0 -> "${hours}h"
            else -> "${hours}h ${mins}m"
        }
    }

    private fun sessionDate(session: FocusSession, zoneId: ZoneId): LocalDate {
        return Instant.ofEpochMilli(session.startTimeMillis)
            .atZone(zoneId)
            .toLocalDate()
    }

    private fun shortDayLabel(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "Mon"
        DayOfWeek.TUESDAY -> "Tue"
        DayOfWeek.WEDNESDAY -> "Wed"
        DayOfWeek.THURSDAY -> "Thu"
        DayOfWeek.FRIDAY -> "Fri"
        DayOfWeek.SATURDAY -> "Sat"
        DayOfWeek.SUNDAY -> "Sun"
    }

    private fun formatTwoHourWindow(startHour: Int, endHour: Int): String {
        val startPeriod = if (startHour % 24 >= 12) "PM" else "AM"
        val endPeriod = if (endHour % 24 >= 12) "PM" else "AM"
        val startClock = formatHour12NoPeriod(startHour)
        val endClock = formatHour12NoPeriod(endHour)
        return if (startPeriod == endPeriod) {
            "$startClock – $endClock $endPeriod"
        } else {
            "$startClock $startPeriod – $endClock $endPeriod"
        }
    }

    private fun formatHour12NoPeriod(hour24: Int): String {
        val normalized = hour24 % 24
        val h12 = when {
            normalized == 0 -> 12
            normalized > 12 -> normalized - 12
            else -> normalized
        }
        return "%02d:00".format(h12)
    }
}
