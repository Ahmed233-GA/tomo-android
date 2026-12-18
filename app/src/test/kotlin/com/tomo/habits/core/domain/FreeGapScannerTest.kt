package com.tomo.habits.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FreeGapScannerTest {

    private fun event(
        id: Long,
        title: String,
        startMin: Int,
        endMin: Int,
        allDay: Boolean = false,
        mirror: Boolean = false
    ) = CalendarEventBlock(
        eventId = id,
        calendarId = 1L,
        title = title,
        startMillis = startMin * 60_000L,
        endMillis = endMin * 60_000L,
        allDay = allDay,
        calendarName = "Primary",
        isTomoMirror = mirror
    )

    @Test
    fun mergesOverlappingEventsAndIgnoresAllDayAndMirrorBlocks() {
        val events = listOf(
            event(1, "Holiday", 0, 1440, allDay = true),
            event(2, "Tomo Habit", 540, 570, mirror = true),
            event(3, "Lecture", 540, 630),
            event(4, "Lab", 600, 690),
            event(5, "Sync", 780, 840)
        )
        val merged = FreeGapScanner.mergeBusyBlocks(events)
        assertEquals(2, merged.size)
        assertEquals(540 * 60_000L, merged[0].startMillis)
        assertEquals(690 * 60_000L, merged[0].endMillis)
        assertEquals(780 * 60_000L, merged[1].startMillis)
    }

    @Test
    fun smartDelayDefersUntilAfterMergedBusyBlockPlusBuffer() {
        val events = listOf(
            event(1, "Lecture", 540, 630),
            event(2, "Q&A", 630, 660)
        )
        val trigger = FreeGapScanner.computeSmartDelayTriggerMillis(
            events = events,
            nowMillis = 550 * 60_000L,
            bufferMillis = 5 * 60_000L
        )
        assertEquals(665 * 60_000L, trigger)
    }

    @Test
    fun returnsNullSmartDelayWhenCurrentlyFree() {
        val events = listOf(event(1, "Code Review", 915, 975))
        val trigger = FreeGapScanner.computeSmartDelayTriggerMillis(
            events = events,
            nowMillis = 870 * 60_000L
        )
        assertNull(trigger)
    }

    @Test
    fun findsCurrentFreeGapUntilNextEvent() {
        val events = listOf(
            event(1, "Team Sync", 780, 855),
            event(2, "Code Review", 915, 975)
        )
        val gap = FreeGapScanner.findCurrentOrNextFreeGap(
            events = events,
            nowMillis = 870 * 60_000L,
            dayEndMillis = 1320 * 60_000L
        )
        assertNotNull(gap)
        assertEquals(45, gap!!.durationMinutes)
        assertEquals("Code Review", gap.nextEventTitle)
    }

    @Test
    fun findsNextFreeGapWhenCurrentlyInsideMeeting() {
        val events = listOf(
            event(1, "Team Sync", 780, 855),
            event(2, "Code Review", 915, 975)
        )
        val gap = FreeGapScanner.findCurrentOrNextFreeGap(
            events = events,
            nowMillis = 800 * 60_000L,
            dayEndMillis = 1320 * 60_000L
        )
        assertNotNull(gap)
        assertEquals(60, gap!!.durationMinutes)
        assertEquals(855 * 60_000L, gap.startMillis)
        assertEquals("Code Review", gap.nextEventTitle)
    }
}
