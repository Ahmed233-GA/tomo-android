package com.tomo.habits.core.data

import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.TomoNotificationSound
import com.tomo.habits.feature.settings.AppUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TomoV11ContractsTest {

    @Test
    fun allTenCustomNotificationSoundsHaveUniqueIdsAndRawResNames() {
        val sounds = TomoNotificationSound.entries
        assertEquals(10, sounds.size)
        assertEquals(10, sounds.map { it.id }.toSet().size)
        assertEquals(10, sounds.map { it.rawResName }.toSet().size)
        assertEquals(TomoNotificationSound.BRAUN_CHIME, TomoNotificationSound.fromId("unknown_id"))
        assertEquals(TomoNotificationSound.DEEP_GONG, TomoNotificationSound.fromId("deep_gong"))
    }

    @Test
    fun backupSerializerPreservesHabitQuestionRoundTrip() {
        val habit = Habit(
            id = 1L,
            name = "Deep Reading",
            logType = HabitLogType.MANUAL_NOTE,
            targetValue = 15.0,
            unit = "pages",
            question = "Did you read 15 pages today?",
            personalCue = "After coffee",
            createdDateEpochDay = 20_000L
        )
        val json = BackupSerializer.exportJson(listOf(habit), emptyList(), emptyList())
        val (restoredHabits, _, _) = BackupSerializer.importJson(json)
        assertEquals(1, restoredHabits.size)
        assertEquals("Did you read 15 pages today?", restoredHabits.first().question)
        assertTrue(json.contains("Did you read 15 pages today?"))
    }

    @Test
    fun roomMigration1To2HasExpectedVersions() {
        assertEquals(1, TomoDatabase.MIGRATION_1_2.startVersion)
        assertEquals(2, TomoDatabase.MIGRATION_1_2.endVersion)
    }

    @Test
    fun appUpdateManagerComparesSemanticVersionsAccurately() {
        assertTrue(AppUpdateManager.isVersionNewer("1.1.1", "1.1.0"))
        assertTrue(AppUpdateManager.isVersionNewer("v1.2.0", "1.1.0"))
        assertTrue(AppUpdateManager.isVersionNewer("2.0.0", "1.9.9"))
        assertFalse(AppUpdateManager.isVersionNewer("1.1.0", "1.1.0"))
        assertFalse(AppUpdateManager.isVersionNewer("1.0.9", "1.1.0"))
    }
}
