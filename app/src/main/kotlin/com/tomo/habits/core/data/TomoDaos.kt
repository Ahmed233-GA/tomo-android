package com.tomo.habits.core.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits WHERE isArchived = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeActiveHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE isArchived = 1 ORDER BY sortOrder ASC, id ASC")
    fun observeArchivedHabits(): Flow<List<HabitEntity>>

    @Query("UPDATE habits SET isArchived = :archived WHERE id = :habitId")
    suspend fun setArchived(habitId: Long, archived: Boolean)

    @Query("SELECT * FROM habits ORDER BY isArchived ASC, sortOrder ASC, id ASC")
    fun observeAllHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE isArchived = 0 ORDER BY sortOrder ASC, id ASC")
    suspend fun getActiveHabitsOnce(): List<HabitEntity>

    @Query("SELECT * FROM habits ORDER BY id ASC")
    suspend fun getAllHabitsOnce(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE id = :habitId")
    fun observeHabitById(habitId: Long): Flow<HabitEntity?>

    @Query("SELECT * FROM habits WHERE id = :habitId")
    suspend fun getHabitById(habitId: Long): HabitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(habit: HabitEntity): Long

    @Update
    suspend fun update(habit: HabitEntity)

    @Delete
    suspend fun delete(habit: HabitEntity)

    @Query("DELETE FROM habits WHERE id = :habitId")
    suspend fun deleteById(habitId: Long)

    @Query("DELETE FROM habits")
    suspend fun deleteAll()
}

@Dao
interface HabitEntryDao {
    @Query("SELECT * FROM habit_entries")
    fun observeAllEntries(): Flow<List<HabitEntryEntity>>

    @Query("SELECT * FROM habit_entries WHERE habitId = :habitId ORDER BY epochDay DESC")
    fun observeEntriesForHabit(habitId: Long): Flow<List<HabitEntryEntity>>

    @Query("SELECT * FROM habit_entries WHERE epochDay BETWEEN :startEpochDay AND :endEpochDay")
    fun observeEntriesInRange(startEpochDay: Long, endEpochDay: Long): Flow<List<HabitEntryEntity>>

    @Query("SELECT * FROM habit_entries WHERE habitId = :habitId AND epochDay = :epochDay")
    suspend fun getEntry(habitId: Long, epochDay: Long): HabitEntryEntity?

    @Query("SELECT * FROM habit_entries WHERE epochDay = :epochDay")
    suspend fun getEntriesForDay(epochDay: Long): List<HabitEntryEntity>

    @Query("SELECT * FROM habit_entries")
    suspend fun getAllEntriesOnce(): List<HabitEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: HabitEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<HabitEntryEntity>)

    @Query("DELETE FROM habit_entries WHERE habitId = :habitId AND epochDay = :epochDay")
    suspend fun deleteEntry(habitId: Long, epochDay: Long)

    @Query("DELETE FROM habit_entries")
    suspend fun deleteAll()
}

@Dao
interface HabitReminderDao {
    @Query("SELECT * FROM habit_reminders WHERE habitId = :habitId ORDER BY hour ASC, minute ASC")
    fun observeRemindersForHabit(habitId: Long): Flow<List<HabitReminderEntity>>

    @Query("SELECT * FROM habit_reminders WHERE isEnabled = 1 ORDER BY hour ASC, minute ASC")
    fun observeAllEnabledReminders(): Flow<List<HabitReminderEntity>>

    @Query("SELECT * FROM habit_reminders WHERE isEnabled = 1 ORDER BY hour ASC, minute ASC")
    suspend fun getEnabledRemindersOnce(): List<HabitReminderEntity>

    @Query("SELECT * FROM habit_reminders ORDER BY id ASC")
    suspend fun getAllRemindersOnce(): List<HabitReminderEntity>

    @Query("SELECT * FROM habit_reminders WHERE id = :reminderId")
    suspend fun getReminderById(reminderId: Long): HabitReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: HabitReminderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(reminders: List<HabitReminderEntity>)

    @Query("DELETE FROM habit_reminders WHERE habitId = :habitId")
    suspend fun deleteForHabit(habitId: Long)

    @Query("DELETE FROM habit_reminders WHERE id = :reminderId")
    suspend fun deleteById(reminderId: Long)

    @Query("DELETE FROM habit_reminders")
    suspend fun deleteAll()
}

@Dao
interface FocusSessionDao {
    @Query("SELECT * FROM focus_sessions ORDER BY startTimeMillis DESC")
    fun observeAllSessions(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions ORDER BY startTimeMillis DESC")
    suspend fun getAllSessionsOnce(): List<FocusSessionEntity>

    @Query("SELECT * FROM focus_sessions WHERE habitId = :habitId ORDER BY startTimeMillis DESC")
    fun observeSessionsForHabit(habitId: Long): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions WHERE startTimeMillis >= :sinceMillis ORDER BY startTimeMillis DESC")
    fun observeSessionsSince(sinceMillis: Long): Flow<List<FocusSessionEntity>>

    @Query("SELECT COALESCE(SUM(durationMinutes), 0) FROM focus_sessions WHERE startTimeMillis >= :sinceMillis")
    suspend fun getTotalFocusMinutesSince(sinceMillis: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: FocusSessionEntity): Long

    @Query("DELETE FROM focus_sessions WHERE id = :sessionId")
    suspend fun deleteById(sessionId: Long)

    @Query("DELETE FROM focus_sessions")
    suspend fun deleteAll()
}
