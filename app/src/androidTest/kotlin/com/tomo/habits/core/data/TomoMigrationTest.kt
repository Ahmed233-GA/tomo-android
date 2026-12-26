package com.tomo.habits.core.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TomoMigrationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        TomoDatabase::class.java
    )

    @Test
    fun migrate1To2_preservesExistingHabitsAndAddsQuestionDefaultEmpty() {
        val dbV1 = helper.createDatabase(TEST_DB, 1)
        dbV1.execSQL(
            """
            INSERT INTO habits (
                id, name, iconKey, logType, targetValue, unit, scheduleType,
                daysOfWeekMask, timesPerWeek, intervalDays, personalCue,
                smartGapDelayEnabled, syncToHabitsCalendar, calendarEventId,
                createdDateEpochDay, sortOrder, isArchived
            ) VALUES (
                1, 'Deep Reading', 'book', 'MANUAL_NOTE', 15.0, 'pages', 'DAILY',
                127, 3, 2, 'After morning coffee',
                1, 0, NULL,
                20000, 0, 0
            )
            """.trimIndent()
        )
        dbV1.execSQL(
            """
            INSERT INTO habit_entries (habitId, epochDay, status, value, note, updatedAtMillis)
            VALUES (1, 20000, 'DONE', 15.0, 'Chapter 1', 1700000000000)
            """.trimIndent()
        )
        dbV1.close()

        val dbV2 = helper.runMigrationsAndValidate(
            TEST_DB,
            2,
            true,
            TomoDatabase.MIGRATION_1_2
        )

        dbV2.query("SELECT name, question, personalCue, targetValue FROM habits WHERE id = 1").use { cursor ->
            assertTrue("Migrated habit row must exist", cursor.moveToFirst())
            assertEquals("Deep Reading", cursor.getString(0))
            assertEquals("", cursor.getString(1))
            assertEquals("After morning coffee", cursor.getString(2))
            assertEquals(15.0, cursor.getDouble(3), 0.001)
        }

        dbV2.query("SELECT status, note FROM habit_entries WHERE habitId = 1 AND epochDay = 20000").use { cursor ->
            assertTrue("Migrated habit entry must be preserved", cursor.moveToFirst())
            assertEquals("DONE", cursor.getString(0))
            assertEquals("Chapter 1", cursor.getString(1))
        }
        dbV2.close()
    }

    companion object {
        private const val TEST_DB = "tomo_migration_test.db"
    }
}
