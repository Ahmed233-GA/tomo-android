package com.tomo.habits.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabBackStackTest {

    private enum class MockTab { TODAY, CALENDAR, SETTINGS }
    private enum class MockSettingsCategory { REMINDERS, CALENDAR, APPEARANCE, CLOUD_AI, DATA_WIDGETS, ABOUT }

    @Test
    fun popTab_walksBackThroughVisitedTabsThenStopsAtHome() {
        var stack = listOf(MockTab.TODAY)
        stack = TabBackStack.selectTab(stack, MockTab.CALENDAR, MockTab.TODAY)
        stack = TabBackStack.selectTab(stack, MockTab.SETTINGS, MockTab.TODAY)
        assertEquals(listOf(MockTab.TODAY, MockTab.CALENDAR, MockTab.SETTINGS), stack)

        val afterFirstBack = TabBackStack.popTab(stack, MockTab.TODAY)
        assertEquals(listOf(MockTab.TODAY, MockTab.CALENDAR), afterFirstBack)

        val afterSecondBack = TabBackStack.popTab(afterFirstBack!!, MockTab.TODAY)
        assertEquals(listOf(MockTab.TODAY), afterSecondBack)

        // Pressing Back on Home returns null -> signals natural Android exit (zero double-back trap)
        val afterThirdBack = TabBackStack.popTab(afterSecondBack!!, MockTab.TODAY)
        assertNull(afterThirdBack)
    }

    @Test
    fun selectTab_deduplicatesRevisitedTabsAndResetsOnHome() {
        var stack = listOf(MockTab.TODAY)
        stack = TabBackStack.selectTab(stack, MockTab.CALENDAR, MockTab.TODAY)
        stack = TabBackStack.selectTab(stack, MockTab.SETTINGS, MockTab.TODAY)
        stack = TabBackStack.selectTab(stack, MockTab.CALENDAR, MockTab.TODAY)
        assertEquals(listOf(MockTab.TODAY, MockTab.SETTINGS, MockTab.CALENDAR), stack)

        // Tapping Home resets stack cleanly to [TODAY]
        stack = TabBackStack.selectTab(stack, MockTab.TODAY, MockTab.TODAY)
        assertEquals(listOf(MockTab.TODAY), stack)
    }

    @Test
    fun normalize_recoversCleanlyFromEmptyOrMissingHome() {
        assertEquals(listOf(MockTab.TODAY), TabBackStack.normalize(emptyList(), MockTab.TODAY))
        assertEquals(
            listOf(MockTab.TODAY, MockTab.SETTINGS),
            TabBackStack.normalize(listOf(MockTab.SETTINGS), MockTab.TODAY)
        )
        assertEquals(
            listOf(MockTab.TODAY),
            TabBackStack.popTab(listOf(MockTab.SETTINGS), MockTab.TODAY)
        )
    }

    @Test
    fun shellBack_popsSettingsCategoryThenSettingsHubThenPreviousTabThenExitsAtToday() {
        val stack = listOf(MockTab.TODAY, MockTab.CALENDAR, MockTab.SETTINGS)

        // 1. Inside Settings -> REMINDERS category: Back returns to Settings Hub
        val step1 = TomoNavBackStack.handleShellBack(
            tabStack = stack,
            activeSettingsCategory = MockSettingsCategory.REMINDERS,
            settingsTab = MockTab.SETTINGS,
            homeTab = MockTab.TODAY
        )
        assertTrue(step1.consumed)
        assertNull(step1.nextSettingsCategory)
        assertEquals(stack, step1.nextTabStack)

        // 2. On Settings Hub: Back returns to Calendar
        val step2 = TomoNavBackStack.handleShellBack(
            tabStack = step1.nextTabStack,
            activeSettingsCategory = step1.nextSettingsCategory,
            settingsTab = MockTab.SETTINGS,
            homeTab = MockTab.TODAY
        )
        assertTrue(step2.consumed)
        assertEquals(listOf(MockTab.TODAY, MockTab.CALENDAR), step2.nextTabStack)

        // 3. On Calendar: Back returns to Today
        val step3 = TomoNavBackStack.handleShellBack(
            tabStack = step2.nextTabStack,
            activeSettingsCategory = null,
            settingsTab = MockTab.SETTINGS,
            homeTab = MockTab.TODAY
        )
        assertTrue(step3.consumed)
        assertEquals(listOf(MockTab.TODAY), step3.nextTabStack)

        // 4. On root Today: Back is NOT consumed (lets Android exit cleanly)
        val step4 = TomoNavBackStack.handleShellBack(
            tabStack = step3.nextTabStack,
            activeSettingsCategory = null,
            settingsTab = MockTab.SETTINGS,
            homeTab = MockTab.TODAY
        )
        assertFalse(step4.consumed)
        assertEquals(listOf(MockTab.TODAY), step4.nextTabStack)
    }

    @Test
    fun focusDeepLinkClearsDetailHabitAndWelcomeBackPreservesOnboardingPage() {
        val transition = TomoNavBackStack.consumeFocusDeepLink(targetHabitId = 42L)
        assertNull(transition.detailHabitId)
        assertEquals(42L, transition.focusHabitId)
        assertTrue(transition.showFocusWorkspace)

        val nav = TomoNavBackStack.OnboardingNavState(tourPage = 0, onWelcome = false)
            .advanceToWelcome(currentPage = 2)
        assertTrue(nav.onWelcome)
        assertEquals(2, nav.tourPage)

        val backed = nav.backFromWelcome()
        assertFalse(backed.onWelcome)
        assertEquals(2, backed.tourPage)
    }
}
