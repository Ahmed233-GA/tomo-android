package com.tomo.habits.core.domain

/**
 * Pure, deterministic back-stack helper for Tomo's 3-tab navigation shell and Settings categories.
 *
 * Guarantees:
 * - The tab stack is always rooted at [home] (Today / Habits screen).
 * - Navigating between non-home tabs records visited tabs without duplicates.
 * - Pressing Back inside a Settings category pops back to the Settings Hub first.
 * - Pressing Back on non-home tabs pops visited tabs one-by-one until reaching [home].
 * - Pressing Back on root [home] returns null so Android exits cleanly with zero double-back trap.
 */
object TabBackStack {

    fun <T> selectTab(currentStack: List<T>, target: T, home: T): List<T> {
        if (target == home) return listOf(home)
        val normalized = normalize(currentStack, home)
        if (normalized.last() == target) return normalized
        val withoutTarget = normalized.filterNot { it == target }
        return if (withoutTarget.firstOrNull() == home) {
            withoutTarget + target
        } else {
            listOf(home) + withoutTarget + target
        }
    }

    fun <T> popTab(currentStack: List<T>, home: T): List<T>? {
        val normalized = normalize(currentStack, home)
        if (normalized.size > 1) {
            return normalized.dropLast(1)
        }
        return if (normalized.single() != home) listOf(home) else null
    }

    fun <T> normalize(stack: List<T>, home: T): List<T> {
        if (stack.isEmpty()) return listOf(home)
        val deduped = LinkedHashSet<T>()
        deduped.add(home)
        stack.forEach { tab ->
            if (tab != home) deduped.add(tab)
        }
        return if (stack.last() == home) listOf(home) else deduped.toList()
    }
}

/**
 * Navigation state helper coordinating TabBackStack, SettingsCategory detail pop,
 * Focus deep link cleanup, and onboarding Welcome back-preservation.
 */
object TomoNavBackStack {

    data class ShellBackResult<T, C>(
        val nextTabStack: List<T>,
        val nextSettingsCategory: C?,
        val consumed: Boolean
    )

    data class FocusDeepLinkTransition(
        val detailHabitId: Long?,
        val focusHabitId: Long?,
        val showFocusWorkspace: Boolean
    )

    data class OnboardingNavState(
        val tourPage: Int = 0,
        val onWelcome: Boolean = false
    ) {
        fun advanceToWelcome(currentPage: Int): OnboardingNavState =
            OnboardingNavState(tourPage = currentPage.coerceIn(0, 2), onWelcome = true)

        fun backFromWelcome(): OnboardingNavState =
            OnboardingNavState(tourPage = tourPage.coerceIn(0, 2), onWelcome = false)
    }

    /**
     * Handles Back within the 3-tab shell:
     * 1. If on [settingsTab] with an open [activeSettingsCategory], returns to Settings Hub (category = null).
     * 2. Otherwise pops [tabStack] toward [homeTab].
     * 3. If already at root [homeTab], returns [ShellBackResult.consumed] = false so the system exits cleanly.
     */
    fun <T, C> handleShellBack(
        tabStack: List<T>,
        activeSettingsCategory: C?,
        settingsTab: T,
        homeTab: T
    ): ShellBackResult<T, C> {
        val normalized = TabBackStack.normalize(tabStack, homeTab)
        if (normalized.last() == settingsTab && activeSettingsCategory != null) {
            return ShellBackResult(
                nextTabStack = normalized,
                nextSettingsCategory = null,
                consumed = true
            )
        }
        val popped = TabBackStack.popTab(normalized, homeTab)
        return if (popped != null) {
            ShellBackResult(
                nextTabStack = popped,
                nextSettingsCategory = null,
                consumed = true
            )
        } else {
            ShellBackResult(
                nextTabStack = normalized,
                nextSettingsCategory = null,
                consumed = false
            )
        }
    }

    /**
     * Selects a tab and automatically clears [activeSettingsCategory] when leaving Settings
     * or tapping Settings again to return to Settings Hub.
     */
    fun <T, C> selectShellTab(
        tabStack: List<T>,
        targetTab: T,
        homeTab: T,
        settingsTab: T,
        activeSettingsCategory: C?
    ): Pair<List<T>, C?> {
        val nextStack = TabBackStack.selectTab(tabStack, targetTab, homeTab)
        val nextCategory = if (targetTab == settingsTab && tabStack.lastOrNull() == settingsTab) {
            null
        } else if (targetTab != settingsTab) {
            null
        } else {
            activeSettingsCategory
        }
        return nextStack to nextCategory
    }

    /**
     * Consumes a Focus deep link by always clearing [detailHabitId] to null so pressing Back
     * from Focus never lands on a stale HabitDetail screen.
     */
    fun consumeFocusDeepLink(targetHabitId: Long?): FocusDeepLinkTransition {
        return FocusDeepLinkTransition(
            detailHabitId = null,
            focusHabitId = targetHabitId?.takeIf { it > 0L },
            showFocusWorkspace = true
        )
    }
}
