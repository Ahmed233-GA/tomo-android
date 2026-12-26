package com.tomo.habits

import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tomo.habits.core.cloud.CloudAccountSession
import com.tomo.habits.core.domain.ActiveFocusState
import com.tomo.habits.core.domain.AppSettings
import com.tomo.habits.core.domain.ClockFormat
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.FocusMode
import com.tomo.habits.core.domain.FocusPhase
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitEntry
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.NotificationMode
import com.tomo.habits.core.domain.ScheduleType
import com.tomo.habits.core.domain.ThemeMode
import com.tomo.habits.core.ui.theme.TomoTheme
import com.tomo.habits.feature.focus.ActiveFocusMiniBar
import com.tomo.habits.feature.settings.SettingsCategory
import com.tomo.habits.feature.settings.SettingsScreen
import com.tomo.habits.feature.today.TodayScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TomoReleaseSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun sampleHabits(todayEpoch: Long = LocalDate.now().toEpochDay()): List<Habit> = listOf(
        Habit(
            id = 1L,
            name = "Morning Walk",
            iconKey = "directions_walk",
            logType = HabitLogType.CHECK,
            targetValue = 1.0,
            scheduleType = ScheduleType.DAILY,
            createdDateEpochDay = todayEpoch,
            sortOrder = 0
        ),
        Habit(
            id = 2L,
            name = "Drink Water",
            iconKey = "water_drop",
            logType = HabitLogType.COUNTER,
            targetValue = 3.0,
            unit = "cups",
            scheduleType = ScheduleType.DAILY,
            createdDateEpochDay = todayEpoch,
            sortOrder = 1
        ),
        Habit(
            id = 3L,
            name = "Deep Reading",
            iconKey = "book",
            logType = HabitLogType.MANUAL_NOTE,
            targetValue = 20.0,
            unit = "pages",
            scheduleType = ScheduleType.DAILY,
            createdDateEpochDay = todayEpoch,
            sortOrder = 2
        )
    )

    @Test
    fun coreTenSecondLoop_checkCounterManualBlankGuardSkipUndo() {
        val today = LocalDate.now()
        val epoch = today.toEpochDay()
        val habits = sampleHabits(epoch)

        var toggledHabitId = -1L
        val deltas = mutableListOf<Double>()
        var manualLogCalled = false
        var skippedHabitId = -1L
        var undoneHabitId = -1L

        composeRule.setContent {
            var entries by remember { mutableStateOf<Map<Long, Map<Long, HabitEntry>>>(emptyMap()) }
            TomoTheme(themeMode = ThemeMode.LIGHT) {
                TodayScreen(
                    habits = habits,
                    entriesByHabit = entries,
                    calendarEvents = emptyList(),
                    nextFreeGap = null,
                    activeNotificationMode = NotificationMode.BOTTOM_QUICK_LOG_SHEET,
                    clockFormat = ClockFormat.H12,
                    currentDate = today,
                    onToggleCheck = { habitId, day ->
                        toggledHabitId = habitId
                        val current = entries[habitId]?.get(day)
                        val next = if (current?.status == EntryStatus.DONE) {
                            emptyMap()
                        } else {
                            mapOf(day to HabitEntry(habitId = habitId, epochDay = day, status = EntryStatus.DONE, value = 1.0))
                        }
                        entries = entries + (habitId to next)
                    },
                    onAdjustCounter = { habitId, delta, day ->
                        deltas += delta
                        val current = entries[habitId]?.get(day)?.value ?: 0.0
                        val nextVal = (current + delta).coerceAtLeast(0.0)
                        entries = entries + (
                            habitId to mapOf(
                                day to HabitEntry(
                                    habitId = habitId,
                                    epochDay = day,
                                    status = if (nextVal >= 3.0) EntryStatus.DONE else EntryStatus.PARTIAL,
                                    value = nextVal
                                )
                            )
                            )
                    },
                    onOpenManualLog = { _, _, _, _ -> manualLogCalled = true },
                    onSkipHabit = { habitId, day ->
                        skippedHabitId = habitId
                        entries = entries + (
                            habitId to mapOf(
                                day to HabitEntry(
                                    habitId = habitId,
                                    epochDay = day,
                                    status = EntryStatus.SKIPPED,
                                    value = 0.0
                                )
                            )
                            )
                    },
                    onUndoEntry = { habitId, _ ->
                        undoneHabitId = habitId
                        entries = entries - habitId
                    },
                    onOpenDetail = {},
                    onOpenCreateHabit = {}
                )
            }
        }

        // 1-tap Check
        composeRule.onNodeWithContentDescription("Morning Walk").performClick()
        assertEquals(1L, toggledHabitId)

        // Counter +1 then -1
        val incDesc = context.getString(R.string.today_counter_increase)
        val decDesc = context.getString(R.string.today_counter_decrease)
        composeRule.onNodeWithContentDescription("$incDesc Drink Water").performClick()
        composeRule.onNodeWithContentDescription("$decDesc Drink Water").performClick()
        assertEquals(listOf(1.0, -1.0), deltas)

        // Manual Note blank submit shows validation error and does NOT log full target
        composeRule.onNodeWithText(context.getString(R.string.today_status_tap_log)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.common_save)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.today_manual_log_error_blank)).assertIsDisplayed()
        assertFalse("Blank manual submit must not log full target", manualLogCalled)
        composeRule.onNodeWithText(context.getString(R.string.common_cancel)).performClick()

        // Forgiving Skip + Undo
        composeRule.onAllNodesWithText(context.getString(R.string.common_skip)).onFirst().performClick()
        assertTrue("Expected a habit to be skipped", skippedHabitId > 0L)
        composeRule.onAllNodesWithText(context.getString(R.string.common_undo)).onFirst().performClick()
        assertEquals(skippedHabitId, undoneHabitId)
    }

    @Test
    fun categorizedSettingsHub_opensAppearance_rendersArabicRtlAndNavigatesBack() {
        var selectedLanguage = "system"
        var activeCategory: SettingsCategory? = null

        composeRule.setContent {
            var category by remember { mutableStateOf<SettingsCategory?>(null) }
            activeCategory = category
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                TomoTheme(themeMode = ThemeMode.LIGHT) {
                    SettingsScreen(
                        settings = AppSettings(appLanguage = selectedLanguage),
                        cloudSession = CloudAccountSession(),
                        hasCalendarPermission = false,
                        canExactAlarm = true,
                        activeCategory = category,
                        onSelectCategory = { category = it },
                        onSelectNotificationMode = {},
                        onToggleSmartGapDelay = {},
                        onTestNotification = {},
                        onConnectCalendar = {},
                        onSelectTheme = {},
                        onSelectClockFormat = {},
                        onSelectAppLanguage = { selectedLanguage = it },
                        onExportJson = {},
                        onExportCsv = {},
                        onImportJson = {},
                        onCloudUpload = {},
                        onCloudDownload = {},
                        onOpenSignIn = {},
                        onSignOutCloud = {},
                        onCheckUpdates = {},
                        statusMessage = null
                    )
                }
            }
        }

        // Verify all 6 calm category rows exist in the Hub
        val catTitles = listOf(
            R.string.settings_cat_reminders_title,
            R.string.settings_cat_calendar_title,
            R.string.settings_cat_appearance_title,
            R.string.settings_cat_cloud_title,
            R.string.settings_cat_data_title,
            R.string.settings_cat_about_title
        )
        catTitles.forEach { resId ->
            composeRule.onNodeWithText(context.getString(resId)).performScrollTo().assertIsDisplayed()
        }

        // Open Appearance & Language category and assert Arabic option is visible
        composeRule.onNodeWithText(context.getString(R.string.settings_cat_appearance_title))
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(SettingsCategory.APPEARANCE, activeCategory)
        }
        composeRule.onNodeWithText(context.getString(R.string.settings_language_ar))
            .performScrollTo()
            .assertIsDisplayed()

        // Navigate back to Hub
        composeRule.onNodeWithContentDescription(context.getString(R.string.common_back)).performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(null, activeCategory)
        }
        composeRule.onNodeWithText(context.getString(R.string.settings_cat_reminders_title))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun destructiveGuards_archivedDeleteAndRestoreRequireConfirmationDialogs() {
        val archived = Habit(
            id = 99L,
            name = "Evening Stretch",
            iconKey = "self_improvement",
            logType = HabitLogType.CHECK,
            scheduleType = ScheduleType.DAILY,
            isArchived = true,
            createdDateEpochDay = LocalDate.now().minusDays(10).toEpochDay()
        )
        var deleteCalled = false
        var importCalled = false
        var cloudRestoreCalled = false

        composeRule.setContent {
            var category by remember { mutableStateOf<SettingsCategory?>(SettingsCategory.DATA_WIDGETS) }
            TomoTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    settings = AppSettings(),
                    cloudSession = CloudAccountSession(
                        serverUrl = "https://example.supabase.co",
                        anonKey = "anon-key",
                        email = "user@example.com",
                        userId = "user-123",
                        accessToken = "token"
                    ),
                    hasCalendarPermission = false,
                    canExactAlarm = true,
                    activeCategory = category,
                    onSelectCategory = { category = it },
                    onSelectNotificationMode = {},
                    onToggleSmartGapDelay = {},
                    onTestNotification = {},
                    onConnectCalendar = {},
                    onSelectTheme = {},
                    onSelectClockFormat = {},
                    onExportJson = {},
                    onExportCsv = {},
                    onImportJson = { importCalled = true },
                    onCloudUpload = {},
                    onCloudDownload = { cloudRestoreCalled = true },
                    onOpenSignIn = {},
                    onSignOutCloud = {},
                    onCheckUpdates = {},
                    statusMessage = null,
                    archivedHabits = listOf(archived),
                    onDeleteArchivedHabit = { deleteCalled = true }
                )
            }
        }

        // Local JSON Restore must open confirmation dialog (never wipe in 1 tap)
        composeRule.onNodeWithText(context.getString(R.string.settings_restore_json)).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_restore_json_confirm_title)).assertIsDisplayed()
        assertFalse("Local JSON restore must wait for dialog confirm", importCalled)
        composeRule.onNodeWithText(context.getString(R.string.common_cancel)).performClick()

        // Archived Habit Delete must open confirmation dialog (never delete in 1 tap)
        val archivedTitle = context.getString(R.string.settings_archived_title, 1)
        composeRule.onNodeWithText(archivedTitle).performScrollTo().performClick()
        composeRule.onNodeWithText("Evening Stretch").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.common_delete)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_archived_delete_title)).assertIsDisplayed()
        assertFalse("Archived delete must wait for dialog confirm", deleteCalled)
        composeRule.onNodeWithText(context.getString(R.string.common_cancel)).performClick()
        composeRule.onNodeWithContentDescription(context.getString(R.string.common_close)).performClick()

        // Cloud Restore must open confirmation dialog (never wipe in 1 tap)
        composeRule.onNodeWithContentDescription(context.getString(R.string.common_back)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_cat_cloud_title)).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_cloud_restore)).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_cloud_restore_confirm_title)).assertIsDisplayed()
        assertFalse("Cloud restore must wait for dialog confirm", cloudRestoreCalled)
        composeRule.onNodeWithText(context.getString(R.string.common_cancel)).performClick()
    }

    @Test
    fun focusAndTalkBackSemantics_checkboxStateAndMinimumTouchTargets() {
        val today = LocalDate.now()
        val habits = sampleHabits(today.toEpochDay())
        val activeFocus = ActiveFocusState(
            isActive = true,
            isRunning = true,
            phase = FocusPhase.WORK,
            mode = FocusMode.POMODORO,
            habitId = 1L,
            habitName = "Morning Walk",
            targetDurationSeconds = 25 * 60,
            segmentStartElapsedMs = SystemClock.elapsedRealtime()
        )
        var pausedTapped = false

        composeRule.setContent {
            TomoTheme(themeMode = ThemeMode.DARK) {
                Column {
                    ActiveFocusMiniBar(
                        state = activeFocus,
                        onOpen = {},
                        onTogglePause = { pausedTapped = true }
                    )
                    TodayScreen(
                        habits = habits,
                        entriesByHabit = emptyMap(),
                        calendarEvents = emptyList(),
                        nextFreeGap = null,
                        activeNotificationMode = NotificationMode.TOP_SHADE_INLINE,
                        clockFormat = ClockFormat.H24,
                        currentDate = today,
                        onToggleCheck = { _, _ -> },
                        onAdjustCounter = { _, _, _ -> },
                        onOpenManualLog = { _, _, _, _ -> },
                        onSkipHabit = { _, _ -> },
                        onUndoEntry = { _, _ -> },
                        onOpenDetail = {},
                        onOpenCreateHabit = {}
                    )
                }
            }
        }

        val pendingState = context.getString(R.string.today_a11y_habit_pending)
        val incDesc = context.getString(R.string.today_counter_increase)
        val decDesc = context.getString(R.string.today_counter_decrease)

        // Check control exposes Role.Checkbox + stateDescription + >= 48dp bounds
        composeRule.onNodeWithContentDescription("Morning Walk")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, pendingState))
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        // Counter - / +1 touch targets >= 48dp
        composeRule.onNodeWithContentDescription("$decDesc Drink Water")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithContentDescription("$incDesc Drink Water")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        // ActiveFocusMiniBar Pause control >= 48dp height and clickable
        composeRule.onNodeWithText(context.getString(R.string.focus_pause))
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(pausedTapped)
    }
}
