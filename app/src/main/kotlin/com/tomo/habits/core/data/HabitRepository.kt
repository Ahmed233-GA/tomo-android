package com.tomo.habits.core.data

import androidx.room.withTransaction
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.FocusSession
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitEntry
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.HabitReminder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class HabitRepository(private val database: TomoDatabase) {

    private val habitDao = database.habitDao()
    private val entryDao = database.habitEntryDao()
    private val reminderDao = database.habitReminderDao()
    private val focusDao = database.focusSessionDao()

    fun observeActiveHabits(): Flow<List<Habit>> =
        habitDao.observeActiveHabits().map { list -> list.map { it.toDomain() } }

    fun observeArchivedHabits(): Flow<List<Habit>> =
        habitDao.observeArchivedHabits().map { list -> list.map { it.toDomain() } }

    fun observeAllHabits(): Flow<List<Habit>> =
        habitDao.observeAllHabits().map { list -> list.map { it.toDomain() } }

    fun observeHabitById(habitId: Long): Flow<Habit?> =
        habitDao.observeHabitById(habitId).map { it?.toDomain() }

    fun observeAllEntries(): Flow<List<HabitEntry>> =
        entryDao.observeAllEntries().map { list -> list.map { it.toDomain() } }

    fun observeEntriesInRange(startEpochDay: Long, endEpochDay: Long): Flow<List<HabitEntry>> =
        entryDao.observeEntriesInRange(startEpochDay, endEpochDay).map { list -> list.map { it.toDomain() } }

    fun observeEntriesForHabit(habitId: Long): Flow<List<HabitEntry>> =
        entryDao.observeEntriesForHabit(habitId).map { list -> list.map { it.toDomain() } }

    fun observeRemindersForHabit(habitId: Long): Flow<List<HabitReminder>> =
        reminderDao.observeRemindersForHabit(habitId).map { list -> list.map { it.toDomain() } }

    fun observeAllEnabledReminders(): Flow<List<HabitReminder>> =
        reminderDao.observeAllEnabledReminders().map { list -> list.map { it.toDomain() } }

    fun observeFocusSessions(): Flow<List<FocusSession>> =
        focusDao.observeAllSessions().map { list -> list.map { it.toDomain() } }

    fun observeFocusSessionsSince(sinceMillis: Long): Flow<List<FocusSession>> =
        focusDao.observeSessionsSince(sinceMillis).map { list -> list.map { it.toDomain() } }

    suspend fun getTotalFocusMinutesSince(sinceMillis: Long): Int =
        focusDao.getTotalFocusMinutesSince(sinceMillis)

    suspend fun setHabitArchived(habitId: Long, archived: Boolean) =
        habitDao.setArchived(habitId, archived)

    suspend fun getActiveHabitsOnce(): List<Habit> =
        habitDao.getActiveHabitsOnce().map { it.toDomain() }

    suspend fun getAllHabitsOnce(): List<Habit> =
        habitDao.getAllHabitsOnce().map { it.toDomain() }

    suspend fun getHabitById(habitId: Long): Habit? =
        habitDao.getHabitById(habitId)?.toDomain()

    suspend fun getEntry(habitId: Long, epochDay: Long): HabitEntry? =
        entryDao.getEntry(habitId, epochDay)?.toDomain()

    suspend fun getEntriesForDay(epochDay: Long): List<HabitEntry> =
        entryDao.getEntriesForDay(epochDay).map { it.toDomain() }

    suspend fun getAllEntriesOnce(): List<HabitEntry> =
        entryDao.getAllEntriesOnce().map { it.toDomain() }

    suspend fun getEnabledRemindersOnce(): List<HabitReminder> =
        reminderDao.getEnabledRemindersOnce().map { it.toDomain() }

    suspend fun getAllRemindersOnce(): List<HabitReminder> =
        reminderDao.getAllRemindersOnce().map { it.toDomain() }

    suspend fun getAllFocusSessionsOnce(): List<FocusSession> =
        focusDao.getAllSessionsOnce().map { it.toDomain() }

    suspend fun getReminderById(reminderId: Long): HabitReminder? =
        reminderDao.getReminderById(reminderId)?.toDomain()

    suspend fun upsertHabit(habit: Habit): Long {
        return if (habit.id == 0L) {
            habitDao.insert(habit.toEntity())
        } else {
            habitDao.update(habit.toEntity())
            habit.id
        }
    }

    suspend fun deleteHabit(habitId: Long) = habitDao.deleteById(habitId)

    suspend fun saveRemindersForHabit(habitId: Long, reminders: List<HabitReminder>): List<HabitReminder> {
        return database.withTransaction {
            reminderDao.deleteForHabit(habitId)
            reminders.map { rem ->
                val id = reminderDao.insert(rem.copy(id = 0L, habitId = habitId).toEntity())
                rem.copy(id = id, habitId = habitId)
            }
        }
    }

    /** Ensures backfilling a day earlier than createdDateEpochDay extends the habit start date cleanly. */
    private suspend fun extendCreatedDateIfBackfilled(habit: Habit, epochDay: Long) {
        if (epochDay < habit.createdDateEpochDay) {
            habitDao.update(habit.copy(createdDateEpochDay = epochDay).toEntity())
        }
    }

    /** 1-tap toggle for CHECK habits. */
    suspend fun toggleCheck(habitId: Long, epochDay: Long = LocalDate.now().toEpochDay()) {
        val habit = habitDao.getHabitById(habitId)?.toDomain() ?: return
        val current = entryDao.getEntry(habitId, epochDay)?.toDomain()
        if (current?.status == EntryStatus.DONE) {
            entryDao.deleteEntry(habitId, epochDay)
        } else {
            extendCreatedDateIfBackfilled(habit, epochDay)
            entryDao.upsert(
                HabitEntry(
                    habitId = habitId,
                    epochDay = epochDay,
                    status = EntryStatus.DONE,
                    value = 1.0,
                    note = current?.note.orEmpty()
                ).toEntity()
            )
        }
    }

    /**
     * Stepper +1 / -1 for COUNTER habits (auto-completes when target is reached).
     * Guards against accidental over-target increments when [allowOverTarget] is false, and caps
     * runaway increments cleanly at a safe upper bound.
     */
    suspend fun adjustCounter(
        habitId: Long,
        delta: Double,
        epochDay: Long = LocalDate.now().toEpochDay(),
        allowOverTarget: Boolean = true
    ): HabitEntry? {
        val habit = habitDao.getHabitById(habitId)?.toDomain() ?: return null
        val current = entryDao.getEntry(habitId, epochDay)?.toDomain()
        val currentVal = current?.value ?: 0.0
        val target = habit.targetValue.coerceAtLeast(1.0)
        val maxBound = if (allowOverTarget) (target * 10.0).coerceAtLeast(100.0) else target

        if (!allowOverTarget && delta > 0.0 && currentVal >= target) {
            return current
        }

        val nextVal = (currentVal + delta).coerceIn(0.0, maxBound)
        if (nextVal <= 0.0) {
            entryDao.deleteEntry(habitId, epochDay)
            return null
        }
        extendCreatedDateIfBackfilled(habit, epochDay)
        val status = if (nextVal >= target) EntryStatus.DONE else EntryStatus.PARTIAL
        val updated = HabitEntry(
            habitId = habitId,
            epochDay = epochDay,
            status = status,
            value = nextVal,
            note = current?.note.orEmpty()
        )
        entryDao.upsert(updated.toEntity())
        return updated
    }

    /**
     * Logs a MANUAL_NOTE or numeric value entry (also used by Mode 1 RemoteInput & Mode 2 Sheet).
     * Passing a non-null blank [note] (`""`) explicitly clears any previously saved note;
     * passing `note = null` preserves an existing note when quick-logging without editing text.
     */
    suspend fun logManualEntry(
        habitId: Long,
        value: Double? = null,
        note: String? = null,
        markDone: Boolean = true,
        epochDay: Long = LocalDate.now().toEpochDay()
    ): HabitEntry? {
        val habit = habitDao.getHabitById(habitId)?.toDomain() ?: return null
        val current = entryDao.getEntry(habitId, epochDay)?.toDomain()
        val target = habit.targetValue.coerceAtLeast(1.0)
        val resolvedValue = (value ?: current?.value ?: if (markDone) target else 0.0).coerceAtLeast(0.0)
        val resolvedNote = if (note == null) {
            current?.note.orEmpty()
        } else {
            note.trim()
        }
        val status = when {
            markDone -> EntryStatus.DONE
            habit.logType == HabitLogType.COUNTER && resolvedValue >= target -> EntryStatus.DONE
            resolvedValue > 0.0 || resolvedNote.isNotBlank() -> EntryStatus.PARTIAL
            else -> EntryStatus.MISSED
        }
        extendCreatedDateIfBackfilled(habit, epochDay)
        val entry = HabitEntry(
            habitId = habitId,
            epochDay = epochDay,
            status = status,
            value = resolvedValue,
            note = resolvedNote
        )
        entryDao.upsert(entry.toEntity())
        return entry
    }

    /** Forgiving Skip (Rest Day): preserves EWMA strength & rhythm. */
    suspend fun markSkipped(habitId: Long, epochDay: Long = LocalDate.now().toEpochDay()) {
        val habit = habitDao.getHabitById(habitId)?.toDomain() ?: return
        val current = entryDao.getEntry(habitId, epochDay)?.toDomain()
        extendCreatedDateIfBackfilled(habit, epochDay)
        entryDao.upsert(
            HabitEntry(
                habitId = habitId,
                epochDay = epochDay,
                status = EntryStatus.SKIPPED,
                value = current?.value ?: 0.0,
                note = current?.note.orEmpty()
            ).toEntity()
        )
    }

    /** Undo an entry (e.g., undo Skip or check-in). */
    suspend fun clearEntry(habitId: Long, epochDay: Long = LocalDate.now().toEpochDay()) {
        entryDao.deleteEntry(habitId, epochDay)
    }

    /** Saves a completed Focus Session and optionally auto-logs the linked habit. */
    suspend fun recordFocusSession(session: FocusSession): Long {
        return database.withTransaction {
            val id = focusDao.insert(session.toEntity())
            if (session.autoLoggedHabit && session.habitId != null) {
                logManualEntry(
                    habitId = session.habitId,
                    value = null,
                    note = session.note.ifBlank { "Focus session (${session.durationMinutes}m)" },
                    markDone = true,
                    epochDay = LocalDate.now().toEpochDay()
                )
            }
            id
        }
    }

    /** Replaces local database contents from a restored JSON / Cloud / MCP snapshot. */
    suspend fun replaceAllFromBackup(
        habits: List<Habit>,
        entries: List<HabitEntry>,
        reminders: List<HabitReminder>,
        focusSessions: List<FocusSession> = emptyList()
    ) {
        database.withTransaction {
            reminderDao.deleteAll()
            entryDao.deleteAll()
            habitDao.deleteAll()
            focusDao.deleteAll()
            for (h in habits) {
                habitDao.insert(h.toEntity())
            }
            entryDao.upsertAll(entries.map { it.toEntity() })
            reminderDao.insertAll(reminders.map { it.toEntity() })
            for (s in focusSessions) {
                focusDao.insert(s.toEntity())
            }
        }
    }
}
