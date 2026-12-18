package com.tomo.habits.feature.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.tomo.habits.core.domain.CalendarEventBlock
import com.tomo.habits.core.domain.DayOfWeekMask
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitReminder
import com.tomo.habits.core.domain.ScheduleType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone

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
 * ANR-safe on-device Android CalendarContract manager.
 * Zero OAuth login wall: primary calendar reads work with READ_CALENDAR alone;
 * WRITE_CALENDAR is required only when mirroring habits into the local "Habits" calendar.
 */
class CalendarSyncManager(private val context: Context) {

    fun hasReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED

    fun hasWritePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED

    suspend fun listCalendars(): List<DeviceCalendar> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) return@withContext emptyList()
        queryCalendarsInternal()
    }

    suspend fun queryEventsInRange(
        startMillis: Long,
        endMillis: Long,
        visibleCalendarIds: Set<Long>,
        habitsCalendarId: Long?
    ): List<CalendarEventBlock> = withContext(Dispatchers.IO) {
        if (!hasReadPermission() || endMillis <= startMillis) return@withContext emptyList()

        val calendarsById = queryCalendarsInternal().associateBy { it.id }
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, startMillis)
        ContentUris.appendId(builder, endMillis)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY
        )

        val events = mutableListOf<CalendarEventBlock>()
        try {
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val eventId = cursor.getLong(0)
                    val calId = cursor.getLong(1)
                    if (visibleCalendarIds.isNotEmpty() && calId !in visibleCalendarIds) continue

                    val title = cursor.getString(2).orEmpty().ifBlank { "(No title)" }
                    val begin = cursor.getLong(3)
                    val rawEnd = cursor.getLong(4)
                    val end = if (rawEnd > begin) rawEnd else begin + DEFAULT_EVENT_DURATION_MS
                    val allDay = cursor.getInt(5) == 1
                    val calInfo = calendarsById[calId]
                    val isMirror = (habitsCalendarId != null && calId == habitsCalendarId) ||
                        (calInfo?.isHabitsCalendar == true)

                    events.add(
                        CalendarEventBlock(
                            eventId = eventId,
                            calendarId = calId,
                            title = title,
                            startMillis = begin,
                            endMillis = end,
                            allDay = allDay,
                            calendarName = calInfo?.displayName ?: "Calendar",
                            isTomoMirror = isMirror
                        )
                    )
                }
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Calendar read permission revoked during queryEventsInRange", se)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to query calendar events", t)
        }

        events
    }

    suspend fun ensureHabitsCalendar(): Result<DeviceCalendar> = withContext(Dispatchers.IO) {
        runCatching {
            require(hasReadPermission() && hasWritePermission()) {
                "Read and write calendar permissions are required to mirror habits"
            }

            val existing = queryCalendarsInternal().firstOrNull { it.isHabitsCalendar }
            if (existing != null) {
                return@runCatching existing
            }

            val syncUri: Uri = CalendarContract.Calendars.CONTENT_URI.buildUpon()
                .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
                .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, TOMO_ACCOUNT_NAME)
                .appendQueryParameter(
                    CalendarContract.Calendars.ACCOUNT_TYPE,
                    CalendarContract.ACCOUNT_TYPE_LOCAL
                )
                .build()

            val values = ContentValues().apply {
                put(CalendarContract.Calendars.ACCOUNT_NAME, TOMO_ACCOUNT_NAME)
                put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
                put(CalendarContract.Calendars.NAME, HABITS_CALENDAR_NAME)
                put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, HABITS_CALENDAR_NAME)
                put(CalendarContract.Calendars.CALENDAR_COLOR, HABITS_CALENDAR_COLOR)
                put(
                    CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
                    CalendarContract.Calendars.CAL_ACCESS_OWNER
                )
                put(CalendarContract.Calendars.OWNER_ACCOUNT, TOMO_ACCOUNT_NAME)
                put(CalendarContract.Calendars.CALENDAR_TIME_ZONE, TimeZone.getDefault().id)
                put(CalendarContract.Calendars.VISIBLE, 1)
                put(CalendarContract.Calendars.SYNC_EVENTS, 1)
                // Enforce Tomo-only notifications: Google Calendar displays habit blocks visually ONLY
                // and never attaches default alerts, sounds, or haptics.
                put(CalendarContract.Calendars.MAX_REMINDERS, 0)
                put(CalendarContract.Calendars.ALLOWED_REMINDERS, "")
            }

            val insertedUri = context.contentResolver.insert(syncUri, values)
                ?: error("Android Calendar Provider rejected local Habits calendar creation")
            val newId = ContentUris.parseId(insertedUri)
            Log.i(TAG, "Created local Habits calendar id=$newId")

            DeviceCalendar(
                id = newId,
                displayName = HABITS_CALENDAR_NAME,
                accountName = TOMO_ACCOUNT_NAME,
                accountType = CalendarContract.ACCOUNT_TYPE_LOCAL,
                color = HABITS_CALENDAR_COLOR,
                isPrimary = false,
                canWrite = true,
                isHabitsCalendar = true
            )
        }
    }

    suspend fun mirrorHabitToCalendar(
        habit: Habit,
        reminder: HabitReminder,
        habitsCalendarId: Long
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            require(hasWritePermission()) {
                "WRITE_CALENDAR permission is required to mirror habits"
            }

            val startTime = LocalTime.of(
                reminder.hour.coerceIn(0, 23),
                reminder.minute.coerceIn(0, 59)
            )
            val anchorDate = LocalDate.ofEpochDay(
                habit.createdDateEpochDay.coerceAtLeast(LocalDate.now().toEpochDay() - 3650L)
            )
            val zone = ZoneId.systemDefault()
            val startMillis = ZonedDateTime.of(anchorDate, startTime, zone).toInstant().toEpochMilli()
            val rrule = buildRrule(habit, reminder)

            val description = buildString {
                append("Tomo Habit (Alerts managed exclusively by Tomo)")
                val prompt = habit.question.trim().ifBlank { habit.personalCue.trim() }
                if (prompt.isNotBlank()) {
                    append(" — ")
                    append(prompt)
                }
            }

            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, habitsCalendarId)
                put(CalendarContract.Events.TITLE, habit.name.trim())
                put(CalendarContract.Events.DESCRIPTION, description)
                put(CalendarContract.Events.DTSTART, startMillis)
                put(CalendarContract.Events.DURATION, "PT30M")
                put(CalendarContract.Events.RRULE, rrule)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                // Strictly suppress Google Calendar alarms/notifications/haptics for mirrored habits
                put(CalendarContract.Events.HAS_ALARM, 0)
            }

            val existingId = habit.calendarEventId
            if (existingId != null && existingId > 0L) {
                val updateUri = ContentUris.withAppendedId(
                    CalendarContract.Events.CONTENT_URI,
                    existingId
                )
                val updatedRows = context.contentResolver.update(updateUri, values, null, null)
                if (updatedRows > 0) {
                    purgeCalendarRemindersForEvent(existingId)
                    Log.i(TAG, "Updated silent mirrored event id=$existingId for habit=${habit.name}")
                    return@runCatching existingId
                }
            }

            val insertedUri = context.contentResolver.insert(
                CalendarContract.Events.CONTENT_URI,
                values
            ) ?: error("Could not insert mirrored habit event")
            val newId = ContentUris.parseId(insertedUri)
            purgeCalendarRemindersForEvent(newId)
            Log.i(TAG, "Mirrored silent habit=${habit.name} into calendar=$habitsCalendarId eventId=$newId")
            newId
        }
    }

    /** Deletes any CalendarContract.Reminders rows so Google Calendar never pings or vibrates for Tomo habits. */
    private fun purgeCalendarRemindersForEvent(eventId: Long) {
        if (eventId <= 0L) return
        runCatching {
            context.contentResolver.delete(
                CalendarContract.Reminders.CONTENT_URI,
                "${CalendarContract.Reminders.EVENT_ID} = ?",
                arrayOf(eventId.toString())
            )
        }
    }

    suspend fun removeMirroredEvent(eventId: Long) {
        withContext(Dispatchers.IO) {
            if (eventId <= 0L || !hasWritePermission()) return@withContext
            try {
                val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
                context.contentResolver.delete(uri, null, null)
            } catch (se: SecurityException) {
                Log.w(TAG, "Calendar write permission revoked while removing event $eventId", se)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to remove mirrored event $eventId", t)
            }
        }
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
                    val isHabitsCalendar = accountName == TOMO_ACCOUNT_NAME &&
                        accountType == CalendarContract.ACCOUNT_TYPE_LOCAL &&
                        displayName.equals(HABITS_CALENDAR_NAME, ignoreCase = true)

                    result.add(
                        DeviceCalendar(
                            id = id,
                            displayName = displayName,
                            accountName = accountName,
                            accountType = accountType,
                            color = if (color != 0) color else HABITS_CALENDAR_COLOR,
                            isPrimary = isPrimary,
                            canWrite = canWrite,
                            isHabitsCalendar = isHabitsCalendar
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

    private fun buildRrule(habit: Habit, reminder: HabitReminder): String {
        return when (habit.scheduleType) {
            ScheduleType.DAILY, ScheduleType.TIMES_PER_WEEK -> {
                val reminderMask = reminder.daysOfWeekMask and DayOfWeekMask.ALL_DAYS
                if (reminderMask != 0 && reminderMask != DayOfWeekMask.ALL_DAYS) {
                    "FREQ=WEEKLY;BYDAY=${byDayClause(reminderMask)}"
                } else {
                    "FREQ=DAILY"
                }
            }
            ScheduleType.EVERY_N_DAYS -> {
                "FREQ=DAILY;INTERVAL=${habit.intervalDays.coerceAtLeast(2)}"
            }
            ScheduleType.SPECIFIC_DAYS -> {
                val byDay = byDayClause(habit.daysOfWeekMask)
                if (byDay.isBlank()) "FREQ=DAILY" else "FREQ=WEEKLY;BYDAY=$byDay"
            }
        }
    }

    private fun byDayClause(mask: Int): String {
        val pairs = listOf(
            DayOfWeek.MONDAY to "MO",
            DayOfWeek.TUESDAY to "TU",
            DayOfWeek.WEDNESDAY to "WE",
            DayOfWeek.THURSDAY to "TH",
            DayOfWeek.FRIDAY to "FR",
            DayOfWeek.SATURDAY to "SA",
            DayOfWeek.SUNDAY to "SU"
        )
        return pairs
            .filter { (day, _) -> DayOfWeekMask.contains(mask, day) }
            .joinToString(",") { it.second }
    }

    companion object {
        private const val TAG = "TomoCalSync"
        const val TOMO_ACCOUNT_NAME = "Tomo"
        const val HABITS_CALENDAR_NAME = "Habits"
        const val HABITS_CALENDAR_COLOR = 0xFFC93B1D.toInt()
        private const val DEFAULT_EVENT_DURATION_MS = 30 * 60_000L
    }
}
