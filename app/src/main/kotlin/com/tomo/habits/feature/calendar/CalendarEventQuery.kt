package com.tomo.habits.feature.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.tomo.habits.core.domain.CalendarEventBlock
import java.time.LocalDate
import java.time.ZoneId

/**
 * Unified, read-only CalendarContract.Instances query shared by CalendarSyncManager,
 * ReminderAlarmReceiver, ReminderOverlayActivity, and TomoGlanceWidget.
 *
 * Filters out canceled events, declined invitations, free-availability markers,
 * and hidden calendars (VISIBLE = 1).
 */
object CalendarEventQuery {

    private const val TAG = "TomoCalQuery"
    private const val DEFAULT_EVENT_DURATION_MS = 30 * 60_000L

    fun hasReadPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED

    fun queryTodayBusyEvents(
        context: Context,
        visibleCalendarIds: Set<Long> = emptySet(),
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<CalendarEventBlock> {
        val dayStart = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dayEnd = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        return queryEventsInRange(
            context = context,
            startMillis = dayStart,
            endMillis = dayEnd,
            visibleCalendarIds = visibleCalendarIds
        )
    }

    fun queryEventsInRange(
        context: Context,
        startMillis: Long,
        endMillis: Long,
        visibleCalendarIds: Set<Long> = emptySet(),
        fallbackNoTitle: String = "(No title)",
        fallbackCalendarName: String = "Calendar"
    ): List<CalendarEventBlock> {
        if (!hasReadPermission(context) || endMillis <= startMillis) return emptyList()

        val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uriBuilder, startMillis)
        ContentUris.appendId(uriBuilder, endMillis)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.STATUS,
            CalendarContract.Instances.SELF_ATTENDEE_STATUS,
            CalendarContract.Instances.AVAILABILITY
        )

        val results = mutableListOf<CalendarEventBlock>()
        try {
            context.contentResolver.query(
                uriBuilder.build(),
                projection,
                "${CalendarContract.Instances.VISIBLE} = 1",
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val idxEventId = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val idxCalId = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_ID)
                val idxTitle = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val idxBegin = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val idxEnd = cursor.getColumnIndex(CalendarContract.Instances.END)
                val idxAllDay = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                val idxCalName = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)
                val idxStatus = cursor.getColumnIndex(CalendarContract.Instances.STATUS)
                val idxAttendee = cursor.getColumnIndex(CalendarContract.Instances.SELF_ATTENDEE_STATUS)
                val idxAvailability = cursor.getColumnIndex(CalendarContract.Instances.AVAILABILITY)

                while (cursor.moveToNext()) {
                    val status = if (idxStatus >= 0) cursor.getInt(idxStatus) else CalendarContract.Events.STATUS_CONFIRMED
                    val attendeeStatus = if (idxAttendee >= 0) cursor.getInt(idxAttendee) else CalendarContract.Attendees.ATTENDEE_STATUS_ACCEPTED
                    val availability = if (idxAvailability >= 0) cursor.getInt(idxAvailability) else CalendarContract.Events.AVAILABILITY_BUSY

                    if (status == CalendarContract.Events.STATUS_CANCELED) continue
                    if (attendeeStatus == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue
                    if (availability == CalendarContract.Events.AVAILABILITY_FREE) continue

                    val calId = if (idxCalId >= 0) cursor.getLong(idxCalId) else 0L
                    if (visibleCalendarIds.isNotEmpty() && calId !in visibleCalendarIds) continue

                    val startMs = if (idxBegin >= 0) cursor.getLong(idxBegin) else 0L
                    val rawEndMs = if (idxEnd >= 0) cursor.getLong(idxEnd) else 0L
                    val endMs = if (rawEndMs > startMs) rawEndMs else startMs + DEFAULT_EVENT_DURATION_MS
                    if (endMs <= startMs) continue

                    val allDay = idxAllDay >= 0 && cursor.getInt(idxAllDay) == 1
                    val title = if (idxTitle >= 0) {
                        cursor.getString(idxTitle).orEmpty().ifBlank { fallbackNoTitle }
                    } else {
                        fallbackNoTitle
                    }
                    val calName = if (idxCalName >= 0) {
                        cursor.getString(idxCalName).orEmpty().ifBlank { fallbackCalendarName }
                    } else {
                        fallbackCalendarName
                    }

                    results.add(
                        CalendarEventBlock(
                            eventId = if (idxEventId >= 0) cursor.getLong(idxEventId) else 0L,
                            calendarId = calId,
                            title = title,
                            startMillis = startMs,
                            endMillis = endMs,
                            allDay = allDay,
                            calendarName = calName,
                            isTomoMirror = false
                        )
                    )
                }
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "READ_CALENDAR permission missing during unified query", se)
        } catch (t: Throwable) {
            Log.w(TAG, "Unified CalendarContract query failed", t)
        }

        return results
    }
}
