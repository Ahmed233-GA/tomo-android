package com.tomo.habits.feature.calendar

import android.content.Context
import android.provider.CalendarContract
import android.util.Log
import com.tomo.habits.core.domain.CalendarEventBlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeviceCalendar(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val accountType: String,
    val color: Int,
    val isPrimary: Boolean,
    val canWrite: Boolean,
    val isHabitsCalendar: Boolean = false
)

/**
 * ANR-safe, strictly READ-ONLY on-device Android CalendarContract manager.
 * Zero OAuth login wall and zero WRITE_CALENDAR access: powers Free Gaps & Smart Delay cleanly.
 */
class CalendarSyncManager(private val context: Context) {

    fun hasReadPermission(): Boolean = CalendarEventQuery.hasReadPermission(context)

    suspend fun listCalendars(): List<DeviceCalendar> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) return@withContext emptyList()
        queryCalendarsInternal()
    }

    suspend fun queryEventsInRange(
        startMillis: Long,
        endMillis: Long,
        visibleCalendarIds: Set<Long>
    ): List<CalendarEventBlock> = withContext(Dispatchers.IO) {
        CalendarEventQuery.queryEventsInRange(
            context = context,
            startMillis = startMillis,
            endMillis = endMillis,
            visibleCalendarIds = visibleCalendarIds
        )
    }

    private fun queryCalendarsInternal(): List<DeviceCalendar> {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
        )
        val result = mutableListOf<DeviceCalendar>()
        try {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                "${CalendarContract.Calendars.VISIBLE} = 1",
                null,
                "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val displayName = cursor.getString(1).orEmpty().ifBlank { "Calendar $id" }
                    val accountName = cursor.getString(2).orEmpty()
                    val accountType = cursor.getString(3).orEmpty()
                    val color = cursor.getInt(4)
                    val isPrimary = cursor.getInt(5) == 1
                    val access = cursor.getInt(6)
                    val canWrite = access >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR

                    result.add(
                        DeviceCalendar(
                            id = id,
                            displayName = displayName,
                            accountName = accountName,
                            accountType = accountType,
                            color = if (color != 0) color else DEFAULT_CALENDAR_COLOR,
                            isPrimary = isPrimary,
                            canWrite = canWrite,
                            isHabitsCalendar = false
                        )
                    )
                }
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Calendar read permission revoked while listing calendars", se)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to list calendars", t)
        }
        return result
    }

    companion object {
        private const val TAG = "TomoCalSync"
        private const val DEFAULT_CALENDAR_COLOR = 0xFFC93B1D.toInt()
    }
}
