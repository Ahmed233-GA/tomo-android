package com.tomo.habits.core.data

import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.NotificationMode
import com.tomo.habits.core.domain.TomoNotificationSound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TomoV11ContractsTest {

    @Test
    fun fiveSignatureNotificationSoundsHaveUniqueIdsAndGracefulFallback() {
        val sounds = TomoNotificationSound.entries
        assertEquals(5, sounds.size)
        assertEquals(
            setOf("braun_chime", "warm_marimba", "glass_tap", "bamboo_knock", "deep_gong"),
            sounds.map { it.id }.toSet()
        )
        assertEquals(5, sounds.map { it.rawResName }.toSet().size)
        // Legacy trimmed sound IDs and unknown IDs fall back cleanly to BRAUN_CHIME
        assertEquals(TomoNotificationSound.BRAUN_CHIME, TomoNotificationSound.fromId("unknown_id"))
        assertEquals(TomoNotificationSound.BRAUN_CHIME, TomoNotificationSound.fromId("soft_kalimba"))
        assertEquals(TomoNotificationSound.DEEP_GONG, TomoNotificationSound.fromId("deep_gong"))
    }

    @Test
    fun notificationModeRemovesMode3AndMapsLegacyFullScreenToQuickSheet() {
        assertEquals(2, NotificationMode.entries.size)
        assertEquals(
            NotificationMode.BOTTOM_QUICK_LOG_SHEET,
            NotificationMode.fromNameOrDefault("FULL_SCREEN_FOCUS_CARD")
        )
        assertEquals(
            NotificationMode.TOP_SHADE_INLINE,
            NotificationMode.fromNameOrDefault("TOP_SHADE_INLINE")
        )
        assertEquals(
            NotificationMode.BOTTOM_QUICK_LOG_SHEET,
            NotificationMode.fromNameOrDefault(null)
        )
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
}
