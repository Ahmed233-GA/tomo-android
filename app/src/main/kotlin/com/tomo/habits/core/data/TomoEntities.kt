package com.tomo.habits.core.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.FocusMode
import com.tomo.habits.core.domain.FocusSession
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitEntry
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.HabitReminder
import com.tomo.habits.core.domain.ScheduleType

@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val iconKey: String = "check_circle",
    val logType: String = HabitLogType.CHECK.name,
    val targetValue: Double = 1.0,
    val unit: String = "",
    val scheduleType: String = ScheduleType.DAILY.name,
    val daysOfWeekMask: Int = 127,
    val timesPerWeek: Int = 3,
    val intervalDays: Int = 2,
    val question: String = "",
    val personalCue: String = "",
    val smartGapDelayEnabled: Boolean = true,
    val syncToHabitsCalendar: Boolean = false,
    val calendarEventId: Long? = null,
    val createdDateEpochDay: Long,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "habit_entries",
    primaryKeys = ["habitId", "epochDay"],
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("habitId"), Index("epochDay")]
)
data class HabitEntryEntity(
    val habitId: Long,
    val epochDay: Long,
    val status: String,
    val value: Double = 0.0,
    val note: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "habit_reminders",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("habitId")]
)
data class HabitReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val habitId: Long,
    val hour: Int,
    val minute: Int,
    val daysOfWeekMask: Int = 127,
    val isEnabled: Boolean = true
)

@Entity(
    tableName = "focus_sessions",
    indices = [Index("startTimeMillis"), Index("habitId")]
)
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val habitId: Long? = null,
    val habitName: String = "Deep Focus",
    val mode: String = FocusMode.POMODORO.name,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val durationMinutes: Int,
    val autoLoggedHabit: Boolean = false,
    val note: String = ""
)

fun HabitEntity.toDomain(): Habit = Habit(
    id = id,
    name = name,
    iconKey = iconKey,
    logType = runCatching { HabitLogType.valueOf(logType) }.getOrDefault(HabitLogType.CHECK),
    targetValue = targetValue,
    unit = unit,
    scheduleType = runCatching { ScheduleType.valueOf(scheduleType) }.getOrDefault(ScheduleType.DAILY),
    daysOfWeekMask = daysOfWeekMask,
    timesPerWeek = timesPerWeek,
    intervalDays = intervalDays,
    question = question,
    personalCue = personalCue,
    smartGapDelayEnabled = smartGapDelayEnabled,
    syncToHabitsCalendar = syncToHabitsCalendar,
    calendarEventId = calendarEventId,
    createdDateEpochDay = createdDateEpochDay,
    sortOrder = sortOrder,
    isArchived = isArchived
)

fun Habit.toEntity(): HabitEntity = HabitEntity(
    id = id,
    name = name,
    iconKey = iconKey,
    logType = logType.name,
    targetValue = targetValue,
    unit = unit,
    scheduleType = scheduleType.name,
    daysOfWeekMask = daysOfWeekMask,
    timesPerWeek = timesPerWeek,
    intervalDays = intervalDays,
    question = question,
    personalCue = personalCue,
    smartGapDelayEnabled = smartGapDelayEnabled,
    syncToHabitsCalendar = syncToHabitsCalendar,
    calendarEventId = calendarEventId,
    createdDateEpochDay = createdDateEpochDay,
    sortOrder = sortOrder,
    isArchived = isArchived
)

fun HabitEntryEntity.toDomain(): HabitEntry = HabitEntry(
    habitId = habitId,
    epochDay = epochDay,
    status = runCatching { EntryStatus.valueOf(status) }.getOrDefault(EntryStatus.MISSED),
    value = value,
    note = note,
    updatedAtMillis = updatedAtMillis
)

fun HabitEntry.toEntity(): HabitEntryEntity = HabitEntryEntity(
    habitId = habitId,
    epochDay = epochDay,
    status = status.name,
    value = value,
    note = note,
    updatedAtMillis = updatedAtMillis
)

fun HabitReminderEntity.toDomain(): HabitReminder = HabitReminder(
    id = id,
    habitId = habitId,
    hour = hour,
    minute = minute,
    daysOfWeekMask = daysOfWeekMask,
    isEnabled = isEnabled
)

fun HabitReminder.toEntity(): HabitReminderEntity = HabitReminderEntity(
    id = id,
    habitId = habitId,
    hour = hour,
    minute = minute,
    daysOfWeekMask = daysOfWeekMask,
    isEnabled = isEnabled
)

fun FocusSessionEntity.toDomain(): FocusSession = FocusSession(
    id = id,
    habitId = habitId,
    habitName = habitName,
    mode = runCatching { FocusMode.valueOf(mode) }.getOrDefault(FocusMode.POMODORO),
    startTimeMillis = startTimeMillis,
    endTimeMillis = endTimeMillis,
    durationMinutes = durationMinutes,
    autoLoggedHabit = autoLoggedHabit,
    note = note
)

fun FocusSession.toEntity(): FocusSessionEntity = FocusSessionEntity(
    id = id,
    habitId = habitId,
    habitName = habitName,
    mode = mode.name,
    startTimeMillis = startTimeMillis,
    endTimeMillis = endTimeMillis,
    durationMinutes = durationMinutes,
    autoLoggedHabit = autoLoggedHabit,
    note = note
)
