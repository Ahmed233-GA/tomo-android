package com.tomo.habits.core.domain

/**
 * Pure Kotlin Calendar-Aware Free-Gap Scanner.
 * Scans non-all-day Google Calendar busy blocks to:
 *  1) Detect whether [nowMillis] is currently inside a busy event.
 *  2) Compute the exact smart-delay trigger time (eventEnd + buffer) if busy.
 *  3) Find the current or next open free gap window for Today, Mode 2, Mode 3, Focus, and Glance Widget.
 */
object FreeGapScanner {

    private const val DEFAULT_POST_EVENT_BUFFER_MS = 5 * 60_000L
    private const val MIN_MEANINGFUL_GAP_MS = 10 * 60_000L

    /**
     * Merges overlapping or contiguous timed (non-all-day, non-Tomo-mirror) calendar blocks.
     */
    fun mergeBusyBlocks(events: List<CalendarEventBlock>): List<CalendarEventBlock> {
        val timed = events
            .filter { !it.allDay && !it.isTomoMirror && it.endMillis > it.startMillis }
            .sortedBy { it.startMillis }
        if (timed.isEmpty()) return emptyList()

        val merged = mutableListOf(timed.first())
        for (i in 1 until timed.size) {
            val prev = merged.last()
            val cur = timed[i]
            if (cur.startMillis <= prev.endMillis) {
                if (cur.endMillis > prev.endMillis) {
                    merged[merged.lastIndex] = prev.copy(
                        endMillis = cur.endMillis,
                        title = "${prev.title} / ${cur.title}"
                    )
                }
            } else {
                merged.add(cur)
            }
        }
        return merged
    }

    /**
     * Returns the busy event currently covering [nowMillis], or null if the user is in a free gap.
     */
    fun activeBusyEvent(
        events: List<CalendarEventBlock>,
        nowMillis: Long
    ): CalendarEventBlock? {
        return mergeBusyBlocks(events).firstOrNull { nowMillis in it.startMillis until it.endMillis }
    }

    /**
     * If [nowMillis] is inside a busy Google Calendar event, returns a smart-delay timestamp
     * shortly after the merged busy block ends; returns null if user is currently free.
     */
    fun computeSmartDelayTriggerMillis(
        events: List<CalendarEventBlock>,
        nowMillis: Long,
        bufferMillis: Long = DEFAULT_POST_EVENT_BUFFER_MS
    ): Long? {
        val busy = activeBusyEvent(events, nowMillis) ?: return null
        return busy.endMillis + bufferMillis.coerceAtLeast(0L)
    }

    /**
     * Finds the current open free gap (if free right now) or the next open free gap of at least
     * [minGapMillis] before [dayEndMillis].
     */
    fun findCurrentOrNextFreeGap(
        events: List<CalendarEventBlock>,
        nowMillis: Long,
        dayEndMillis: Long,
        minGapMillis: Long = MIN_MEANINGFUL_GAP_MS
    ): FreeGapWindow? {
        if (dayEndMillis <= nowMillis) return null
        val merged = mergeBusyBlocks(events).filter { it.endMillis > nowMillis && it.startMillis < dayEndMillis }

        var cursor = nowMillis
        for (block in merged) {
            if (block.startMillis > cursor) {
                val gapEnd = minOf(block.startMillis, dayEndMillis)
                if (gapEnd - cursor >= minGapMillis) {
                    return FreeGapWindow(
                        startMillis = cursor,
                        endMillis = gapEnd,
                        nextEventTitle = block.title
                    )
                }
            }
            if (block.endMillis > cursor) {
                cursor = block.endMillis
            }
        }

        if (dayEndMillis - cursor >= minGapMillis) {
            return FreeGapWindow(
                startMillis = cursor,
                endMillis = dayEndMillis,
                nextEventTitle = null
            )
        }
        return null
    }
}
