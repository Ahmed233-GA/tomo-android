package com.tomo.habits.core.domain

import java.time.DayOfWeek
import java.time.LocalDate

enum class HabitLogType {
    /** 1-tap complete (e.g., Morning Walk). */
    CHECK,
    /** Stepper +1 toward target (e.g., 3 cups water -> auto-completes at target, zero typing). */
    COUNTER,
    /** Quick text/value log (e.g., 15 pages or short reflection note). */
    MANUAL_NOTE
}

enum class ScheduleType {
    DAILY,
    SPECIFIC_DAYS,
    TIMES_PER_WEEK,
    EVERY_N_DAYS
}

enum class EntryStatus {
    DONE,
    PARTIAL,
    SKIPPED,
    MISSED
}

enum class FocusMode {
    POMODORO,
    STOPWATCH
}

enum class FocusPhase {
    WORK,
    SHORT_BREAK,
    LONG_BREAK
}

enum class TomoNotificationSound(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val rawResName: String
) {
    BRAUN_CHIME("braun_chime", "Braun Chime", "Crisp Swiss desk-clock harmonic", "tomo_sound_01_braun_chime"),
    WARM_MARIMBA("warm_marimba", "Warm Marimba", "Soft wooden double-tap", "tomo_sound_02_warm_marimba"),
    GLASS_TAP("glass_tap", "Glass Tap", "Minimal crystal ping", "tomo_sound_03_glass_tap"),
    SOFT_KALIMBA("soft_kalimba", "Soft Kalimba", "Gentle two-note pluck", "tomo_sound_04_soft_kalimba"),
    BAMBOO_KNOCK("bamboo_knock", "Bamboo Knock", "Dry tactile woodblock", "tomo_sound_05_bamboo_knock"),
    MORNING_BELL("morning_bell", "Morning Bell", "Light ascending chime", "tomo_sound_06_morning_bell"),
    QUIET_RHODES("quiet_rhodes", "Quiet Rhodes", "Warm electric-piano chord", "tomo_sound_07_quiet_rhodes"),
    PAPER_CLICK("paper_click", "Paper Click", "Subtle mechanical detent", "tomo_sound_08_paper_click"),
    DEEP_GONG("deep_gong", "Deep Gong", "Calm resonant singing bowl", "tomo_sound_09_deep_gong"),
    DOUBLE_PULSE("double_pulse", "Double Pulse", "Crisp two-beat utility alert", "tomo_sound_10_double_pulse");

    companion object {
        fun fromId(id: String?): TomoNotificationSound =
            entries.firstOrNull { it.id == id } ?: BRAUN_CHIME
    }
}

/** Timestamp-anchored persistent Focus session state surviving screen lock & process death. */
data class ActiveFocusState(
    val isActive: Boolean = false,
    val isRunning: Boolean = false,
    val phase: FocusPhase = FocusPhase.WORK,
    val mode: FocusMode = FocusMode.POMODORO,
    val habitId: Long? = null,
    val habitName: String = "Deep Focus",
    val targetDurationSeconds: Int = 25 * 60,
    val segmentStartElapsedMs: Long = 0L,
    val accumulatedSeconds: Int = 0,
    val completedRounds: Int = 0,
    val sessionStartedWallMs: Long = 0L
) {
    fun currentElapsedSeconds(nowElapsedMs: Long): Int {
        if (!isActive) return 0
        val liveDelta = if (isRunning && segmentStartElapsedMs > 0L) {
            ((nowElapsedMs - segmentStartElapsedMs).coerceAtLeast(0L) / 1000L).toInt()
        } else {
            0
        }
        return (accumulatedSeconds + liveDelta).coerceAtLeast(0)
    }

    fun currentRemainingSeconds(nowElapsedMs: Long): Int {
        val elapsed = currentElapsedSeconds(nowElapsedMs)
        return (targetDurationSeconds - elapsed).coerceAtLeast(0)
    }
}

enum class NotificationMode {
    /** Mode 1: Native Android notification shade + RemoteInput inline reply + Done/Snooze. */
    TOP_SHADE_INLINE,
    /** Mode 2 (Default): Lightweight translucent Bottom Quick-Log Sheet over current app. */
    BOTTOM_QUICK_LOG_SHEET,
    /** Mode 3: Interactive Full-Screen Focus Card with free-gap bar, 7-day strip & slide-to-done. */
    FULL_SCREEN_FOCUS_CARD
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class ClockFormat {
    H12,
    H24
}

data class Habit(
    val id: Long = 0L,
    val name: String,
    val iconKey: String = "check_circle",
    val logType: HabitLogType = HabitLogType.CHECK,
    val targetValue: Double = 1.0,
    val unit: String = "",
    val scheduleType: ScheduleType = ScheduleType.DAILY,
    val daysOfWeekMask: Int = DayOfWeekMask.ALL_DAYS,
    val timesPerWeek: Int = 3,
    val intervalDays: Int = 2,
    val question: String = "",
    val personalCue: String = "",
    val smartGapDelayEnabled: Boolean = true,
    val syncToHabitsCalendar: Boolean = false,
    val calendarEventId: Long? = null,
    val createdDateEpochDay: Long = LocalDate.now().toEpochDay(),
    val sortOrder: Int = 0,
    val isArchived: Boolean = false
)

data class HabitEntry(
    val habitId: Long,
    val epochDay: Long,
    val status: EntryStatus,
    val value: Double = 0.0,
    val note: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class HabitReminder(
    val id: Long = 0L,
    val habitId: Long,
    val hour: Int,
    val minute: Int,
    val daysOfWeekMask: Int = DayOfWeekMask.ALL_DAYS,
    val isEnabled: Boolean = true
)

data class FocusSession(
    val id: Long = 0L,
    val habitId: Long? = null,
    val habitName: String = "Deep Focus",
    val mode: FocusMode = FocusMode.POMODORO,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val durationMinutes: Int,
    val autoLoggedHabit: Boolean = false,
    val note: String = ""
)

data class HabitMetrics(
    val strengthPercent: Int,
    val currentRhythmDays: Int,
    val bestRhythmDays: Int,
    val consistency30dPercent: Int,
    val totalCompleted: Int,
    val restDaysCount: Int
)

data class CalendarEventBlock(
    val eventId: Long,
    val calendarId: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean,
    val calendarName: String,
    val isTomoMirror: Boolean = false
)

data class FreeGapWindow(
    val startMillis: Long,
    val endMillis: Long,
    val nextEventTitle: String? = null
) {
    val durationMinutes: Int
        get() = ((endMillis - startMillis).coerceAtLeast(0L) / 60_000L).toInt()
}

data class AppSettings(
    val notificationMode: NotificationMode = NotificationMode.BOTTOM_QUICK_LOG_SHEET,
    val notificationSoundId: String = TomoNotificationSound.BRAUN_CHIME.id,
    val hapticsEnabled: Boolean = true,
    val keepScreenAwakeFocus: Boolean = false,
    val focusShortBreakMinutes: Int = 5,
    val focusLongBreakMinutes: Int = 15,
    val smartGapDelayEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietStartMinutes: Int = 22 * 60 + 30,
    val quietEndMinutes: Int = 7 * 60,
    val mirrorToHabitsCalendar: Boolean = false,
    val habitsCalendarId: Long? = null,
    val visibleCalendarIds: Set<Long> = emptySet(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val clockFormat: ClockFormat = ClockFormat.H12,
    val hasCompletedOnboarding: Boolean = false,
    val profileName: String = "",
    val profileEmail: String = "",
    val isOfflineProfile: Boolean = false
)

object DayOfWeekMask {
    const val MONDAY = 1 shl 0
    const val TUESDAY = 1 shl 1
    const val WEDNESDAY = 1 shl 2
    const val THURSDAY = 1 shl 3
    const val FRIDAY = 1 shl 4
    const val SATURDAY = 1 shl 5
    const val SUNDAY = 1 shl 6
    const val ALL_DAYS = MONDAY or TUESDAY or WEDNESDAY or THURSDAY or FRIDAY or SATURDAY or SUNDAY

    fun bitFor(day: DayOfWeek): Int = when (day) {
        DayOfWeek.MONDAY -> MONDAY
        DayOfWeek.TUESDAY -> TUESDAY
        DayOfWeek.WEDNESDAY -> WEDNESDAY
        DayOfWeek.THURSDAY -> THURSDAY
        DayOfWeek.FRIDAY -> FRIDAY
        DayOfWeek.SATURDAY -> SATURDAY
        DayOfWeek.SUNDAY -> SUNDAY
    }

    fun contains(mask: Int, day: DayOfWeek): Boolean = (mask and bitFor(day)) != 0

    fun toggle(mask: Int, day: DayOfWeek): Int = mask xor bitFor(day)

    fun count(mask: Int): Int = DayOfWeek.entries.count { contains(mask, it) }

    fun shortLabels(mask: Int): String {
        val pairs = listOf(
            MONDAY to "Mon",
            TUESDAY to "Tue",
            WEDNESDAY to "Wed",
            THURSDAY to "Thu",
            FRIDAY to "Fri",
            SATURDAY to "Sat",
            SUNDAY to "Sun"
        )
        val active = pairs.filter { (bit, _) -> (mask and bit) != 0 }.map { it.second }
        return if (active.size == 7) "Daily" else active.joinToString(", ")
    }
}
