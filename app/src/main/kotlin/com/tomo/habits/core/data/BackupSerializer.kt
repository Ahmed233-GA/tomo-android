package com.tomo.habits.core.data

import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitEntry
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.HabitReminder
import com.tomo.habits.core.domain.ScheduleType
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class TomoBackupSnapshot(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val habits: List<BackupHabit> = emptyList(),
    val entries: List<BackupEntry> = emptyList(),
    val reminders: List<BackupReminder> = emptyList()
)

@Serializable
data class BackupHabit(
    val id: Long,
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
    val createdDateEpochDay: Long,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false
)

@Serializable
data class BackupEntry(
    val habitId: Long,
    val epochDay: Long,
    val status: String,
    val value: Double = 0.0,
    val note: String = "",
    val updatedAtMillis: Long = 0L
)

@Serializable
data class BackupReminder(
    val id: Long,
    val habitId: Long,
    val hour: Int,
    val minute: Int,
    val daysOfWeekMask: Int = 127,
    val isEnabled: Boolean = true
)

object BackupSerializer {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun exportJson(
        habits: List<Habit>,
        entries: List<HabitEntry>,
        reminders: List<HabitReminder>
    ): String {
        val snapshot = TomoBackupSnapshot(
            habits = habits.map {
                BackupHabit(
                    id = it.id,
                    name = it.name,
                    iconKey = it.iconKey,
                    logType = it.logType.name,
                    targetValue = it.targetValue,
                    unit = it.unit,
                    scheduleType = it.scheduleType.name,
                    daysOfWeekMask = it.daysOfWeekMask,
                    timesPerWeek = it.timesPerWeek,
                    intervalDays = it.intervalDays,
                    question = it.question,
                    personalCue = it.personalCue,
                    smartGapDelayEnabled = it.smartGapDelayEnabled,
                    syncToHabitsCalendar = it.syncToHabitsCalendar,
                    createdDateEpochDay = it.createdDateEpochDay,
                    sortOrder = it.sortOrder,
                    isArchived = it.isArchived
                )
            },
            entries = entries.map {
                BackupEntry(
                    habitId = it.habitId,
                    epochDay = it.epochDay,
                    status = it.status.name,
                    value = it.value,
                    note = it.note,
                    updatedAtMillis = it.updatedAtMillis
                )
            },
            reminders = reminders.map {
                BackupReminder(
                    id = it.id,
                    habitId = it.habitId,
                    hour = it.hour,
                    minute = it.minute,
                    daysOfWeekMask = it.daysOfWeekMask,
                    isEnabled = it.isEnabled
                )
            }
        )
        return json.encodeToString(snapshot)
    }

    fun importJson(rawJson: String): Triple<List<Habit>, List<HabitEntry>, List<HabitReminder>> {
        val snapshot = json.decodeFromString<TomoBackupSnapshot>(rawJson)
        val habits = snapshot.habits.map {
            Habit(
                id = it.id,
                name = it.name,
                iconKey = it.iconKey,
                logType = runCatching { HabitLogType.valueOf(it.logType) }.getOrDefault(HabitLogType.CHECK),
                targetValue = it.targetValue,
                unit = it.unit,
                scheduleType = runCatching { ScheduleType.valueOf(it.scheduleType) }.getOrDefault(ScheduleType.DAILY),
                daysOfWeekMask = it.daysOfWeekMask,
                timesPerWeek = it.timesPerWeek,
                intervalDays = it.intervalDays,
                question = it.question,
                personalCue = it.personalCue,
                smartGapDelayEnabled = it.smartGapDelayEnabled,
                syncToHabitsCalendar = it.syncToHabitsCalendar,
                createdDateEpochDay = it.createdDateEpochDay,
                sortOrder = it.sortOrder,
                isArchived = it.isArchived
            )
        }
        val entries = snapshot.entries.map {
            HabitEntry(
                habitId = it.habitId,
                epochDay = it.epochDay,
                status = runCatching { EntryStatus.valueOf(it.status) }.getOrDefault(EntryStatus.MISSED),
                value = it.value,
                note = it.note,
                updatedAtMillis = it.updatedAtMillis
            )
        }
        val reminders = snapshot.reminders.map {
            HabitReminder(
                id = it.id,
                habitId = it.habitId,
                hour = it.hour,
                minute = it.minute,
                daysOfWeekMask = it.daysOfWeekMask,
                isEnabled = it.isEnabled
            )
        }
        return Triple(habits, entries, reminders)
    }

    fun exportCsv(habits: List<Habit>, entries: List<HabitEntry>): String {
        val byId = habits.associateBy { it.id }
        val sb = StringBuilder()
        sb.appendLine("habit_id,habit_name,log_type,epoch_day,status,value,unit,note")
        for (entry in entries.sortedWith(compareBy<HabitEntry> { it.epochDay }.thenBy { it.habitId })) {
            val h = byId[entry.habitId]
            val name = csvEscape(h?.name.orEmpty())
            val unit = csvEscape(h?.unit.orEmpty())
            val note = csvEscape(entry.note)
            sb.appendLine(
                "${entry.habitId},$name,${h?.logType?.name ?: ""},${entry.epochDay},${entry.status.name},${entry.value},$unit,$note"
            )
        }
        return sb.toString()
    }

    private fun csvEscape(raw: String): String {
        val clean = raw.replace("\r", " ").replace("\n", " ")
        return if (clean.contains(',') || clean.contains('"')) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }
}
