package com.tomo.habits

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.ScheduleType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TomoColdLaunchSmokeTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun zeroFlashColdLaunch_afterOnboarding_landsDirectlyOnToday() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = context.applicationContext as TomoApplication
        val todayEpoch = LocalDate.now().toEpochDay()

        runBlocking {
            app.container.settingsRepository.completeOnboarding(offline = true)
            val existing = app.container.habitRepository.getActiveHabitsOnce()
            if (existing.none { it.name == "Smoke Morning Walk" }) {
                app.container.habitRepository.upsertHabit(
                    Habit(
                        name = "Smoke Morning Walk",
                        iconKey = "directions_walk",
                        logType = HabitLogType.CHECK,
                        targetValue = 1.0,
                        scheduleType = ScheduleType.DAILY,
                        createdDateEpochDay = todayEpoch
                    )
                )
            }
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            val todayTitle = context.getString(R.string.today_title)
            val getStarted = context.getString(R.string.onb_get_started)
            val tourHeadline = context.getString(R.string.onb_page1_title)

            val deadline = System.currentTimeMillis() + 25_000L
            var foundToday = false
            while (System.currentTimeMillis() < deadline) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                val found = runCatching {
                    composeRule.onAllNodesWithText(todayTitle, useUnmergedTree = true)
                        .fetchSemanticsNodes().isNotEmpty()
                }.getOrDefault(false)
                if (found) {
                    foundToday = true
                    break
                }
                Thread.sleep(250L)
            }

            assertTrue("Expected Today heading after cold launch with onboarding completed", foundToday)
            composeRule.onAllNodesWithText(todayTitle).onFirst().assertIsDisplayed()
            composeRule.onNodeWithText("Smoke Morning Walk").assertIsDisplayed()

            assertTrue(
                "Onboarding CTA must never flash after onboarding completed",
                composeRule.onAllNodesWithText(getStarted).fetchSemanticsNodes().isEmpty()
            )
            assertTrue(
                "Onboarding headline must never flash after onboarding completed",
                composeRule.onAllNodesWithText(tourHeadline).fetchSemanticsNodes().isEmpty()
            )
        }
    }
}
