package com.tomo.habits.feature.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomo.habits.core.domain.CalendarEventBlock
import com.tomo.habits.core.domain.ClockFormat
import com.tomo.habits.core.domain.DayOfWeekMask
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.FreeGapScanner
import com.tomo.habits.core.domain.FreeGapWindow
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitEntry
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.HabitReminder
import com.tomo.habits.core.domain.ScheduleEvaluator
import com.tomo.habits.core.ui.components.TomoCard
import com.tomo.habits.core.ui.components.TomoPrimaryPillButton
import com.tomo.habits.core.ui.components.TomoSectionHeader
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoSansFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

private enum class CalendarViewMode(val label: String) {
    DAY("Day"),
    WEEK("Week"),
    MONTH("Month")
}

private data class ScheduledHabitItem(
    val habit: Habit,
    val reminder: HabitReminder?,
    val entry: HabitEntry?,
    val isSatisfied: Boolean
)

@Composable
fun CalendarScreen(
    habits: List<Habit>,
    entriesByHabit: Map<Long, Map<Long, HabitEntry>>,
    remindersByHabit: Map<Long, List<HabitReminder>>,
    events: List<CalendarEventBlock>,
    calendars: List<DeviceCalendar>,
    visibleCalendarIds: Set<Long>,
    hasCalendarPermission: Boolean,
    clockFormat: ClockFormat,
    onRequestCalendarPermission: () -> Unit,
    onToggleCalendarVisibility: (Long) -> Unit,
    onRefreshCalendar: () -> Unit,
    onOpenHabitDetail: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = TomoThemeTokens.colors
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now() }

    var viewMode by rememberSaveable { mutableStateOf(CalendarViewMode.DAY) }
    var selectedEpochDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var focusedMonthEpochDay by rememberSaveable { mutableLongStateOf(today.withDayOfMonth(1).toEpochDay()) }
    var showManageSheet by rememberSaveable { mutableStateOf(false) }

    val selectedDate = LocalDate.ofEpochDay(selectedEpochDay)
    val focusedMonth = YearMonth.from(LocalDate.ofEpochDay(focusedMonthEpochDay))

    val activeHabits = remember(habits) {
        habits.filter { !it.isArchived }.sortedBy { it.sortOrder }
    }

    val visibleEvents = remember(events, visibleCalendarIds) {
        if (visibleCalendarIds.isEmpty()) events
        else events.filter { it.calendarId in visibleCalendarIds }
    }

    val eventsByDate = remember(visibleEvents, zone) {
        visibleEvents.groupBy { ev ->
            if (ev.allDay) {
                Instant.ofEpochMilli(ev.startMillis).atZone(ZoneOffset.UTC).toLocalDate()
            } else {
                Instant.ofEpochMilli(ev.startMillis).atZone(zone).toLocalDate()
            }
        }
    }

    val visibleCalendarCount = remember(calendars, visibleCalendarIds) {
        if (visibleCalendarIds.isEmpty()) calendars.size
        else calendars.count { it.id in visibleCalendarIds }
    }

    val headerDate = if (viewMode == CalendarViewMode.MONTH) focusedMonth.atDay(1) else selectedDate
    val monthYearTitle = remember(headerDate) {
        headerDate.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
    }
    val subtitleText = if (hasCalendarPermission) {
        "Synced on-device · $visibleCalendarCount ${if (visibleCalendarCount == 1) "calendar" else "calendars"}"
    } else {
        "Connect Google Calendar"
    }

    val selectDate: (LocalDate) -> Unit = { newDate ->
        selectedEpochDay = newDate.toEpochDay()
        focusedMonthEpochDay = newDate.withDayOfMonth(1).toEpochDay()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.canvas)
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = monthYearTitle,
                    fontFamily = TomoSansFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.5).sp,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitleText,
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp,
                    color = c.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectedDate != today) {
                    Surface(
                        onClick = { selectDate(today) },
                        shape = CircleShape,
                        color = c.recessed,
                        border = BorderStroke(1.dp, c.hairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp
                    ) {
                        Text(
                            text = "Today",
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = c.inkPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }

                Surface(
                    onClick = { showManageSheet = true },
                    shape = CircleShape,
                    color = c.surface,
                    border = BorderStroke(1.dp, c.hairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Manage Calendars",
                            tint = c.inkPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Manage Cal",
                            fontFamily = TomoSansFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.inkPrimary
                        )
                    }
                }
            }
        }

        // Segmented Switcher (Day | Week | Month)
        CalendarModeSegmentedControl(
            selected = viewMode,
            onSelect = { mode ->
                viewMode = mode
                if (mode == CalendarViewMode.MONTH) {
                    focusedMonthEpochDay = selectedDate.withDayOfMonth(1).toEpochDay()
                }
            },
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Horizontal 7-Day Strip (shown on Day view; Week & Month have their own 7-col grids)
        if (viewMode == CalendarViewMode.DAY) {
            SevenDayStrip(
                selectedDate = selectedDate,
                today = today,
                activeHabits = activeHabits,
                entriesByHabit = entriesByHabit,
                onSelectDate = selectDate,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Permission Connect Card when READ_CALENDAR is not granted yet
        if (!hasCalendarPermission) {
            CalendarPermissionCard(
                onConnect = onRequestCalendarPermission,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        when (viewMode) {
            CalendarViewMode.DAY -> {
                DayTimelineView(
                    date = selectedDate,
                    today = today,
                    dayEvents = eventsByDate[selectedDate].orEmpty(),
                    activeHabits = activeHabits,
                    entriesByHabit = entriesByHabit,
                    remindersByHabit = remindersByHabit,
                    hasCalendarPermission = hasCalendarPermission,
                    clockFormat = clockFormat,
                    zone = zone,
                    onOpenHabitDetail = onOpenHabitDetail
                )
            }

            CalendarViewMode.WEEK -> {
                WeekOverviewView(
                    selectedDate = selectedDate,
                    today = today,
                    eventsByDate = eventsByDate,
                    activeHabits = activeHabits,
                    entriesByHabit = entriesByHabit,
                    remindersByHabit = remindersByHabit,
                    clockFormat = clockFormat,
                    zone = zone,
                    onSelectDate = selectDate,
                    onOpenHabitDetail = onOpenHabitDetail
                )
            }

            CalendarViewMode.MONTH -> {
                MonthGridView(
                    focusedMonth = focusedMonth,
                    selectedDate = selectedDate,
                    today = today,
                    eventsByDate = eventsByDate,
                    activeHabits = activeHabits,
                    entriesByHabit = entriesByHabit,
                    remindersByHabit = remindersByHabit,
                    clockFormat = clockFormat,
                    zone = zone,
                    onShiftMonth = { delta ->
                        val nextMonth = focusedMonth.plusMonths(delta)
                        focusedMonthEpochDay = nextMonth.atDay(1).toEpochDay()
                        val clampedDay = selectedDate.dayOfMonth.coerceAtMost(nextMonth.lengthOfMonth())
                        selectedEpochDay = nextMonth.atDay(clampedDay).toEpochDay()
                    },
                    onSelectDate = selectDate,
                    onOpenHabitDetail = onOpenHabitDetail
                )
            }
        }
    }

    if (showManageSheet) {
        ManageCalendarsSheet(
            calendars = calendars,
            visibleCalendarIds = visibleCalendarIds,
            onToggleCalendarVisibility = onToggleCalendarVisibility,
            onRefreshCalendar = onRefreshCalendar,
            onDismiss = { showManageSheet = false },
            hasCalendarPermission = hasCalendarPermission,
            onRequestCalendarPermission = onRequestCalendarPermission
        )
    }
}

@Composable
private fun CalendarModeSegmentedControl(
    selected: CalendarViewMode,
    onSelect: (CalendarViewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = TomoThemeTokens.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = c.recessed,
        border = BorderStroke(1.dp, c.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CalendarViewMode.entries.forEach { mode ->
                val active = mode == selected
                Surface(
                    onClick = { onSelect(mode) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) c.surface else Color.Transparent,
                    border = if (active) BorderStroke(1.dp, c.hairline) else null,
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp
                ) {
                    Text(
                        text = mode.label,
                        fontFamily = TomoSansFamily,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) c.inkPrimary else c.inkMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SevenDayStrip(
    selectedDate: LocalDate,
    today: LocalDate,
    activeHabits: List<Habit>,
    entriesByHabit: Map<Long, Map<Long, HabitEntry>>,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = TomoThemeTokens.colors
    val weekStart = remember(selectedDate) {
        selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val weekDays = remember(weekStart) {
        (0L..6L).map { weekStart.plusDays(it) }
    }

    TomoCard(
        modifier = modifier.fillMaxWidth(),
        recessed = false,
        cornerRadius = 12.dp,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onSelectDate(selectedDate.minusWeeks(1)) },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = "Previous week",
                    tint = c.inkMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                weekDays.forEach { day ->
                    val isSelected = day == selectedDate
                    val isToday = day == today
                    val dueHabits = activeHabits.filter { ScheduleEvaluator.isDueOn(it, day) }
                    val completedCount = dueHabits.count { h ->
                        ScheduleEvaluator.isDaySatisfied(h, entriesByHabit[h.id]?.get(day.toEpochDay()), day)
                    }
                    val hasAnyCompletion = completedCount > 0
                    val allDone = dueHabits.isNotEmpty() && completedCount == dueHabits.size

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) c.accent else Color.Transparent)
                            .then(
                                if (!isSelected && isToday) {
                                    Modifier.border(1.dp, c.accent, RoundedCornerShape(8.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onSelectDate(day) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = day.dayOfWeek.name.take(1),
                            fontFamily = TomoMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isSelected) c.onAccent.copy(alpha = 0.85f) else c.inkMuted
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = day.dayOfMonth.toString(),
                            fontFamily = TomoMonoFamily,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                isSelected -> c.onAccent
                                isToday -> c.accent
                                else -> c.inkPrimary
                            }
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        hasAnyCompletion && isSelected -> c.onAccent
                                        allDone -> c.accent
                                        hasAnyCompletion -> c.accent.copy(alpha = 0.55f)
                                        else -> Color.Transparent
                                    }
                                )
                        )
                    }
                }
            }

            IconButton(
                onClick = { onSelectDate(selectedDate.plusWeeks(1)) },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = "Next week",
                    tint = c.inkMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CalendarPermissionCard(
    onConnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = TomoThemeTokens.colors
    TomoCard(
        modifier = modifier.fillMaxWidth(),
        recessed = false,
        cornerRadius = 12.dp,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.recessed)
                        .border(1.dp, c.hairline, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Event,
                        contentDescription = null,
                        tint = c.inkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Connect Google Calendar (On-Device)",
                        fontFamily = TomoSansFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.inkPrimary
                    )
                    Text(
                        text = "Read-only CalendarContract · Zero login required",
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp,
                        color = c.inkMuted
                    )
                }
            }

            Text(
                text = "Display your meetings and classes beside habits so Tomo can highlight free gaps and pause reminders while you are busy.",
                fontFamily = TomoSansFamily,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = c.inkMuted
            )

            TomoPrimaryPillButton(
                text = "Connect Calendar",
                onClick = onConnect,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun DayTimelineView(
    date: LocalDate,
    today: LocalDate,
    dayEvents: List<CalendarEventBlock>,
    activeHabits: List<Habit>,
    entriesByHabit: Map<Long, Map<Long, HabitEntry>>,
    remindersByHabit: Map<Long, List<HabitReminder>>,
    hasCalendarPermission: Boolean,
    clockFormat: ClockFormat,
    zone: ZoneId,
    onOpenHabitDetail: (Long) -> Unit
) {
    val c = TomoThemeTokens.colors
    val isToday = date == today
    val nowTime = LocalTime.now(zone)
    val nowMillis = System.currentTimeMillis()

    val allDayEvents = remember(dayEvents) { dayEvents.filter { it.allDay } }
    val timedEvents = remember(dayEvents) { dayEvents.filter { !it.allDay && !it.isTomoMirror } }

    val dayStartMillis = remember(date, zone) {
        ZonedDateTime.of(date, LocalTime.of(6, 0), zone).toInstant().toEpochMilli()
    }
    val dayEndMillis = remember(date, zone) {
        ZonedDateTime.of(date, LocalTime.of(23, 59), zone).toInstant().toEpochMilli()
    }

    val freeGaps = remember(timedEvents, dayStartMillis, dayEndMillis, hasCalendarPermission) {
        if (!hasCalendarPermission) emptyList()
        else computeDayFreeGaps(timedEvents, dayStartMillis, dayEndMillis)
    }

    val nextActiveGap = remember(timedEvents, isToday, nowMillis, dayEndMillis, hasCalendarPermission) {
        if (!isToday || !hasCalendarPermission || timedEvents.none { !it.allDay && !it.isTomoMirror }) {
            null
        } else {
            FreeGapScanner.findCurrentOrNextFreeGap(
                events = timedEvents,
                nowMillis = nowMillis,
                dayEndMillis = dayEndMillis,
                minGapMillis = 15 * 60_000L
            )
        }
    }

    val dueHabits = remember(activeHabits, date) {
        activeHabits.filter { ScheduleEvaluator.isDueOn(it, date) }
    }

    val scheduledByHour = remember(dueHabits, remindersByHabit, entriesByHabit, date) {
        val byHour = mutableMapOf<Int, MutableList<ScheduledHabitItem>>()
        val unscheduled = mutableListOf<ScheduledHabitItem>()

        dueHabits.forEach { habit ->
            val entry = entriesByHabit[habit.id]?.get(date.toEpochDay())
            val satisfied = ScheduleEvaluator.isDaySatisfied(habit, entry, date)
            val matchingReminders = remindersByHabit[habit.id].orEmpty()
                .filter { it.isEnabled && DayOfWeekMask.contains(it.daysOfWeekMask, date.dayOfWeek) }
                .sortedBy { it.hour * 60 + it.minute }

            if (matchingReminders.isEmpty()) {
                unscheduled.add(ScheduledHabitItem(habit, null, entry, satisfied))
            } else {
                matchingReminders.forEach { rem ->
                    val slotHour = rem.hour.coerceIn(6, 23)
                    byHour.getOrPut(slotHour) { mutableListOf() }
                        .add(ScheduledHabitItem(habit, rem, entry, satisfied))
                }
            }
        }
        byHour to unscheduled
    }
    val habitsByHour = scheduledByHour.first
    val anytimeHabits = scheduledByHour.second

    val eventsByHour = remember(timedEvents, zone) {
        timedEvents.groupBy { ev ->
            Instant.ofEpochMilli(ev.startMillis).atZone(zone).hour.coerceIn(6, 23)
        }
    }
    val gapsByHour = remember(freeGaps, zone) {
        freeGaps.groupBy { gap ->
            Instant.ofEpochMilli(gap.startMillis).atZone(zone).hour.coerceIn(6, 23)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (nextActiveGap != null) {
            item(key = "next_gap_banner", contentType = "banner") {
                val rangeLabel = formatTimeRange(nextActiveGap.startMillis, nextActiveGap.endMillis, clockFormat, zone)
                val bgTint = if (c.isDark) c.accent.copy(alpha = 0.14f) else Color(0xFFFBEAE6)
                val fgTint = if (c.isDark) c.accent else Color(0xFF7D210E)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = bgTint,
                    border = BorderStroke(1.dp, c.accent.copy(alpha = 0.35f)),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACTIVE / NEXT FREE GAP · ${nextActiveGap.durationMinutes}M",
                                fontFamily = TomoMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = fgTint
                            )
                            Text(
                                text = buildString {
                                    append(rangeLabel)
                                    if (!nextActiveGap.nextEventTitle.isNullOrBlank()) {
                                        append(" · before ")
                                        append(nextActiveGap.nextEventTitle)
                                    }
                                },
                                fontFamily = TomoSansFamily,
                                fontSize = 12.sp,
                                color = c.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (allDayEvents.isNotEmpty() || anytimeHabits.isNotEmpty()) {
            item(key = "all_day_and_anytime", contentType = "summary") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (allDayEvents.isNotEmpty()) {
                        TomoSectionHeader(title = "All-Day Events")
                        allDayEvents.forEach { ev ->
                            RecessedCalendarEventCard(event = ev, clockFormat = clockFormat, zone = zone)
                        }
                    }
                    if (anytimeHabits.isNotEmpty()) {
                        TomoSectionHeader(title = "Anytime Habits")
                        anytimeHabits.forEach { item ->
                            ElevatedHabitScheduleCard(
                                item = item,
                                clockFormat = clockFormat,
                                onClick = { onOpenHabitDetail(item.habit.id) }
                            )
                        }
                    }
                }
            }
        }

        item(key = "timeline_header", contentType = "section") {
            TomoSectionHeader(title = "Daily Timeline · ${date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))}")
        }

        items(
            items = (6..23).toList(),
            key = { hour -> "timeline_hour_$hour" },
            contentType = { "timeline_slot" }
        ) { hour ->
            val slotEvents = eventsByHour[hour].orEmpty()
            val slotGaps = gapsByHour[hour].orEmpty()
            val slotHabits = habitsByHour[hour].orEmpty()
            val isCurrentHour = isToday && nowTime.hour == hour

            TimelineHourRow(
                hour = hour,
                isCurrentHour = isCurrentHour,
                currentMinute = nowTime.minute,
                clockFormat = clockFormat,
                events = slotEvents,
                freeGaps = slotGaps,
                scheduledHabits = slotHabits,
                zone = zone,
                onOpenHabitDetail = onOpenHabitDetail
            )
        }
    }
}

@Composable
private fun TimelineHourRow(
    hour: Int,
    isCurrentHour: Boolean,
    currentMinute: Int,
    clockFormat: ClockFormat,
    events: List<CalendarEventBlock>,
    freeGaps: List<FreeGapWindow>,
    scheduledHabits: List<ScheduledHabitItem>,
    zone: ZoneId,
    onOpenHabitDetail: (Long) -> Unit
) {
    val c = TomoThemeTokens.colors
    val tickLabel = remember(hour, clockFormat) { formatHourTick(hour, clockFormat) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier
                .width(56.dp)
                .padding(top = 2.dp, end = 8.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = tickLabel,
                fontFamily = TomoMonoFamily,
                fontSize = 11.sp,
                fontWeight = if (isCurrentHour) FontWeight.Bold else FontWeight.Medium,
                color = if (isCurrentHour) c.accent else c.inkMuted
            )
            if (isCurrentHour) {
                Text(
                    text = formatLocalTime(LocalTime.of(hour, currentMinute), clockFormat),
                    fontFamily = TomoMonoFamily,
                    fontSize = 10.sp,
                    color = c.accent
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isCurrentHour) {
                CurrentTimeVermilionLine(accentColor = c.accent)
            } else {
                HorizontalDivider(thickness = 1.dp, color = c.hairline)
            }

            if (events.isEmpty() && freeGaps.isEmpty() && scheduledHabits.isEmpty()) {
                Spacer(modifier = Modifier.height(22.dp))
            } else {
                events.forEach { ev ->
                    RecessedCalendarEventCard(event = ev, clockFormat = clockFormat, zone = zone)
                }
                freeGaps.forEach { gap ->
                    FreeGapDashedCard(gap = gap, clockFormat = clockFormat, zone = zone)
                }
                scheduledHabits.forEach { item ->
                    ElevatedHabitScheduleCard(
                        item = item,
                        clockFormat = clockFormat,
                        onClick = { onOpenHabitDetail(item.habit.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrentTimeVermilionLine(accentColor: Color) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
    ) {
        val cy = size.height / 2f
        val dotRadius = 4.dp.toPx()
        drawCircle(
            color = accentColor,
            radius = dotRadius,
            center = Offset(dotRadius, cy)
        )
        drawLine(
            color = accentColor,
            start = Offset(dotRadius * 2f, cy),
            end = Offset(size.width, cy),
            strokeWidth = 1.5.dp.toPx()
        )
    }
}

@Composable
private fun FreeGapDashedCard(
    gap: FreeGapWindow,
    clockFormat: ClockFormat,
    zone: ZoneId
) {
    val c = TomoThemeTokens.colors
    val freeGapBg = if (c.isDark) c.accent.copy(alpha = 0.12f) else Color(0xFFFBEAE6)
    val freeGapInk = if (c.isDark) c.accent else Color(0xFF7D210E)
    val dashColor = c.accent.copy(alpha = 0.55f)
    val timeLabel = formatTimeRange(gap.startMillis, gap.endMillis, clockFormat, zone)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(freeGapBg)
            .drawBehind {
                val strokeWidth = 1.dp.toPx()
                val radius = 10.dp.toPx()
                drawRoundRect(
                    color = dashColor,
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(
                        width = strokeWidth,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                )
            }
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "FREE GAP · ${gap.durationMinutes}M",
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = freeGapInk
                )
                Text(
                    text = buildString {
                        append(timeLabel)
                        if (!gap.nextEventTitle.isNullOrBlank()) {
                            append(" · before ")
                            append(gap.nextEventTitle)
                        }
                    },
                    fontFamily = TomoSansFamily,
                    fontSize = 12.sp,
                    color = c.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RecessedCalendarEventCard(
    event: CalendarEventBlock,
    clockFormat: ClockFormat,
    zone: ZoneId
) {
    val c = TomoThemeTokens.colors
    val timeText = if (event.allDay) {
        "All day"
    } else {
        formatTimeRange(event.startMillis, event.endMillis, clockFormat, zone)
    }

    TomoCard(
        modifier = Modifier.fillMaxWidth(),
        recessed = true,
        cornerRadius = 10.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(28.dp)
                    .clip(CircleShape)
                    .background(c.inkMuted.copy(alpha = 0.45f))
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = event.title,
                    fontFamily = TomoSansFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$timeText · ${event.calendarName} · Read-only",
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp,
                    color = c.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ElevatedHabitScheduleCard(
    item: ScheduledHabitItem,
    clockFormat: ClockFormat,
    onClick: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val habit = item.habit
    val isSkipped = item.entry?.status == EntryStatus.SKIPPED
    val timeTag = item.reminder?.let { rem ->
        formatLocalTime(LocalTime.of(rem.hour.coerceIn(0, 23), rem.minute.coerceIn(0, 59)), clockFormat)
    } ?: "Anytime"

    val progressTag = when (habit.logType) {
        HabitLogType.COUNTER -> {
            val cur = item.entry?.value?.roundToInt() ?: 0
            val tgt = habit.targetValue.coerceAtLeast(1.0).roundToInt()
            "$cur/$tgt"
        }
        HabitLogType.MANUAL_NOTE -> {
            if (item.entry != null && item.entry.value > 0.0) {
                val unitLabel = habit.unit.ifBlank { "logged" }
                "${item.entry.value.roundToInt()} $unitLabel"
            } else {
                "Note"
            }
        }
        HabitLogType.CHECK -> if (item.isSatisfied) "Done" else ScheduleEvaluator.scheduleSummary(habit)
    }

    TomoCard(
        modifier = Modifier.fillMaxWidth(),
        recessed = false,
        cornerRadius = 12.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.recessed)
                    .border(1.dp, c.hairline, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = habitIconVector(habit.iconKey),
                    contentDescription = null,
                    tint = c.inkPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = habit.name,
                    fontFamily = TomoSansFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$timeTag · $progressTag",
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp,
                    color = c.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when {
                    item.isSatisfied -> c.accent
                    isSkipped -> c.recessed
                    else -> Color.Transparent
                },
                border = if (item.isSatisfied) null else BorderStroke(1.dp, c.hairline),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (item.isSatisfied) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Done",
                            tint = c.onAccent,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = when {
                            item.isSatisfied -> "Done"
                            isSkipped -> "Skipped"
                            else -> "Due"
                        },
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            item.isSatisfied -> c.onAccent
                            isSkipped -> c.inkMuted
                            else -> c.inkPrimary
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekOverviewView(
    selectedDate: LocalDate,
    today: LocalDate,
    eventsByDate: Map<LocalDate, List<CalendarEventBlock>>,
    activeHabits: List<Habit>,
    entriesByHabit: Map<Long, Map<Long, HabitEntry>>,
    remindersByHabit: Map<Long, List<HabitReminder>>,
    clockFormat: ClockFormat,
    zone: ZoneId,
    onSelectDate: (LocalDate) -> Unit,
    onOpenHabitDetail: (Long) -> Unit
) {
    val c = TomoThemeTokens.colors
    val weekStart = remember(selectedDate) {
        selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val weekDays = remember(weekStart) { (0L..6L).map { weekStart.plusDays(it) } }
    val weekEnd = weekDays.last()
    val rangeTitle = remember(weekStart, weekEnd) {
        "${weekStart.format(DateTimeFormatter.ofPattern("MMM d"))} – ${weekEnd.format(DateTimeFormatter.ofPattern("MMM d"))}"
    }

    val selectedDayEvents = eventsByDate[selectedDate].orEmpty()
    val selectedDayHabits = remember(activeHabits, selectedDate, entriesByHabit, remindersByHabit) {
        buildScheduledHabitsForDay(selectedDate, activeHabits, entriesByHabit, remindersByHabit)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "week_card", contentType = "week_grid") {
            TomoCard(
                modifier = Modifier.fillMaxWidth(),
                recessed = false,
                cornerRadius = 12.dp,
                contentPadding = PaddingValues(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = rangeTitle,
                            fontFamily = TomoMonoFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.inkPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { onSelectDate(selectedDate.minusWeeks(1)) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                    contentDescription = "Previous week",
                                    tint = c.inkPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onSelectDate(selectedDate.plusWeeks(1)) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = "Next week",
                                    tint = c.inkPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        weekDays.forEach { day ->
                            val isSelected = day == selectedDate
                            val isToday = day == today
                            val dayEvs = eventsByDate[day].orEmpty().filter { !it.isTomoMirror }
                            val dueHabits = activeHabits.filter { ScheduleEvaluator.isDueOn(it, day) }
                            val habitStates = dueHabits.map { h ->
                                ScheduleEvaluator.isDaySatisfied(
                                    h,
                                    entriesByHabit[h.id]?.get(day.toEpochDay()),
                                    day
                                )
                            }
                            val density = remember(dayEvs, zone) { computeDayBusyDensity(dayEvs, zone) }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) c.recessed else Color.Transparent)
                                    .border(
                                        width = 1.dp,
                                        color = when {
                                            isSelected -> c.inkPrimary
                                            isToday -> c.accent
                                            else -> c.hairline
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSelectDate(day) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = day.dayOfWeek.name.take(1),
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 10.sp,
                                    color = c.inkMuted
                                )
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) c.accent else Color.Transparent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = day.dayOfMonth.toString(),
                                        fontFamily = TomoMonoFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            isSelected -> c.onAccent
                                            isToday -> c.accent
                                            else -> c.inkPrimary
                                        }
                                    )
                                }

                                // Calendar busy density bars (Morning / Afternoon / Evening)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    density.forEach { bucketFraction ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(
                                                    when {
                                                        bucketFraction >= 0.5f -> c.inkPrimary.copy(alpha = 0.72f)
                                                        bucketFraction > 0f -> c.inkMuted.copy(alpha = 0.42f)
                                                        else -> c.recessed
                                                    }
                                                )
                                        )
                                    }
                                }

                                Text(
                                    text = "${dayEvs.size}e",
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 10.sp,
                                    color = c.inkMuted
                                )

                                // Habit check dots
                                if (habitStates.isEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                } else {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        habitStates.take(4).forEach { done ->
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .then(
                                                        if (done) {
                                                            Modifier.background(c.accent)
                                                        } else {
                                                            Modifier.border(1.dp, c.hairline, CircleShape)
                                                        }
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Bars: AM/PM/EVE busy density",
                            fontFamily = TomoMonoFamily,
                            fontSize = 10.sp,
                            color = c.inkMuted
                        )
                        Text(
                            text = "Dots: Habit checks",
                            fontFamily = TomoMonoFamily,
                            fontSize = 10.sp,
                            color = c.inkMuted
                        )
                    }
                }
            }
        }

        selectedDayBreakdownItems(
            selectedDate = selectedDate,
            selectedDayEvents = selectedDayEvents,
            selectedDayHabits = selectedDayHabits,
            clockFormat = clockFormat,
            zone = zone,
            onOpenHabitDetail = onOpenHabitDetail
        )
    }
}

@Composable
private fun MonthGridView(
    focusedMonth: YearMonth,
    selectedDate: LocalDate,
    today: LocalDate,
    eventsByDate: Map<LocalDate, List<CalendarEventBlock>>,
    activeHabits: List<Habit>,
    entriesByHabit: Map<Long, Map<Long, HabitEntry>>,
    remindersByHabit: Map<Long, List<HabitReminder>>,
    clockFormat: ClockFormat,
    zone: ZoneId,
    onShiftMonth: (Long) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onOpenHabitDetail: (Long) -> Unit
) {
    val c = TomoThemeTokens.colors
    val firstOfMonth = focusedMonth.atDay(1)
    val startOffset = firstOfMonth.dayOfWeek.value - 1
    val daysInMonth = focusedMonth.lengthOfMonth()
    val totalCells = ((startOffset + daysInMonth + 6) / 7) * 7
    val rowCount = totalCells / 7

    val selectedDayEvents = eventsByDate[selectedDate].orEmpty()
    val selectedDayHabits = remember(activeHabits, selectedDate, entriesByHabit, remindersByHabit) {
        buildScheduledHabitsForDay(selectedDate, activeHabits, entriesByHabit, remindersByHabit)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "month_grid_card", contentType = "month_grid") {
            TomoCard(
                modifier = Modifier.fillMaxWidth(),
                recessed = false,
                cornerRadius = 12.dp,
                contentPadding = PaddingValues(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = focusedMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                            fontFamily = TomoMonoFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.inkPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { onShiftMonth(-1) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                    contentDescription = "Previous month",
                                    tint = c.inkPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onShiftMonth(1) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = "Next month",
                                    tint = c.inkPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach { dayLetter ->
                            Text(
                                text = dayLetter,
                                fontFamily = TomoMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = c.inkMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    for (row in 0 until rowCount) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            for (col in 0 until 7) {
                                val cellIndex = row * 7 + col
                                val dayNum = cellIndex - startOffset + 1
                                if (dayNum !in 1..daysInMonth) {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    )
                                } else {
                                    val cellDate = focusedMonth.atDay(dayNum)
                                    val isSelected = cellDate == selectedDate
                                    val isToday = cellDate == today
                                    val cellEvents = eventsByDate[cellDate].orEmpty()
                                    val dueHabits = activeHabits.filter { ScheduleEvaluator.isDueOn(it, cellDate) }
                                    val doneCount = dueHabits.count { h ->
                                        ScheduleEvaluator.isDaySatisfied(
                                            h,
                                            entriesByHabit[h.id]?.get(cellDate.toEpochDay()),
                                            cellDate
                                        )
                                    }
                                    val ratio = if (dueHabits.isEmpty()) 0f else doneCount.toFloat() / dueHabits.size.toFloat()

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) c.accent else Color.Transparent)
                                            .then(
                                                if (!isSelected && isToday) {
                                                    Modifier.border(1.dp, c.accent, RoundedCornerShape(8.dp))
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .clickable { onSelectDate(cellDate) },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = dayNum.toString(),
                                            fontFamily = TomoMonoFamily,
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                            color = when {
                                                isSelected -> c.onAccent
                                                isToday -> c.accent
                                                else -> c.inkPrimary
                                            }
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (dueHabits.isNotEmpty()) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            when {
                                                                isSelected && ratio > 0f -> c.onAccent
                                                                isSelected -> c.onAccent.copy(alpha = 0.45f)
                                                                ratio >= 1f -> c.accent
                                                                ratio > 0f -> c.accent.copy(alpha = 0.5f)
                                                                else -> c.hairline
                                                            }
                                                        )
                                                )
                                            }
                                            if (cellEvents.isNotEmpty()) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(8.dp)
                                                        .height(3.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isSelected) c.onAccent.copy(alpha = 0.75f)
                                                            else c.inkMuted.copy(alpha = 0.55f)
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        selectedDayBreakdownItems(
            selectedDate = selectedDate,
            selectedDayEvents = selectedDayEvents,
            selectedDayHabits = selectedDayHabits,
            clockFormat = clockFormat,
            zone = zone,
            onOpenHabitDetail = onOpenHabitDetail
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.selectedDayBreakdownItems(
    selectedDate: LocalDate,
    selectedDayEvents: List<CalendarEventBlock>,
    selectedDayHabits: List<ScheduledHabitItem>,
    clockFormat: ClockFormat,
    zone: ZoneId,
    onOpenHabitDetail: (Long) -> Unit
) {
    item(key = "selected_day_hdr_${selectedDate.toEpochDay()}", contentType = "section") {
        val header = selectedDate.format(DateTimeFormatter.ofPattern("EEEE, MMM d"))
        TomoSectionHeader(title = header)
    }

    if (selectedDayEvents.isEmpty() && selectedDayHabits.isEmpty()) {
        item(key = "selected_day_empty", contentType = "empty") {
            val c = TomoThemeTokens.colors
            TomoCard(
                modifier = Modifier.fillMaxWidth(),
                recessed = true,
                cornerRadius = 10.dp,
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = "No events or habits scheduled for this day.",
                    fontFamily = TomoSansFamily,
                    fontSize = 13.sp,
                    color = c.inkMuted
                )
            }
        }
    }

    items(
        items = selectedDayEvents,
        key = { "sel_ev_${it.eventId}_${it.startMillis}" },
        contentType = { "cal_event" }
    ) { ev ->
        RecessedCalendarEventCard(event = ev, clockFormat = clockFormat, zone = zone)
    }

    items(
        items = selectedDayHabits,
        key = { "sel_hab_${it.habit.id}_${it.reminder?.id ?: 0L}" },
        contentType = { "cal_habit" }
    ) { item ->
        ElevatedHabitScheduleCard(
            item = item,
            clockFormat = clockFormat,
            onClick = { onOpenHabitDetail(item.habit.id) }
        )
    }
}

private fun buildScheduledHabitsForDay(
    date: LocalDate,
    activeHabits: List<Habit>,
    entriesByHabit: Map<Long, Map<Long, HabitEntry>>,
    remindersByHabit: Map<Long, List<HabitReminder>>
): List<ScheduledHabitItem> {
    val due = activeHabits.filter { ScheduleEvaluator.isDueOn(it, date) }
    return due.map { habit ->
        val entry = entriesByHabit[habit.id]?.get(date.toEpochDay())
        val satisfied = ScheduleEvaluator.isDaySatisfied(habit, entry, date)
        val firstMatchingReminder = remindersByHabit[habit.id].orEmpty()
            .filter { it.isEnabled && DayOfWeekMask.contains(it.daysOfWeekMask, date.dayOfWeek) }
            .minByOrNull { it.hour * 60 + it.minute }
        ScheduledHabitItem(
            habit = habit,
            reminder = firstMatchingReminder,
            entry = entry,
            isSatisfied = satisfied
        )
    }.sortedWith(
        compareBy<ScheduledHabitItem>(
            { it.reminder?.let { r -> r.hour * 60 + r.minute } ?: Int.MAX_VALUE },
            { it.habit.sortOrder }
        )
    )
}

private fun computeDayFreeGaps(
    dayEvents: List<CalendarEventBlock>,
    windowStartMillis: Long,
    windowEndMillis: Long
): List<FreeGapWindow> {
    val mergedBusy = FreeGapScanner.mergeBusyBlocks(dayEvents)
    if (mergedBusy.isEmpty()) return emptyList()

    val gaps = mutableListOf<FreeGapWindow>()
    var cursor = windowStartMillis
    while (cursor < windowEndMillis) {
        val gap = FreeGapScanner.findCurrentOrNextFreeGap(
            events = mergedBusy,
            nowMillis = cursor,
            dayEndMillis = windowEndMillis,
            minGapMillis = 20 * 60_000L
        ) ?: break
        gaps.add(gap)
        val nextBusy = mergedBusy.firstOrNull { it.startMillis >= gap.endMillis }
        cursor = nextBusy?.endMillis ?: break
    }
    return gaps
}

private fun computeDayBusyDensity(
    events: List<CalendarEventBlock>,
    zone: ZoneId
): List<Float> {
    val timed = events.filter { !it.allDay && !it.isTomoMirror }
    if (timed.isEmpty()) return listOf(0f, 0f, 0f)

    var morningMins = 0L
    var afternoonMins = 0L
    var eveningMins = 0L
    timed.forEach { ev ->
        val startHour = Instant.ofEpochMilli(ev.startMillis).atZone(zone).hour
        val durMins = ((ev.endMillis - ev.startMillis).coerceAtLeast(0L) / 60_000L).coerceAtMost(360L)
        when {
            startHour < 12 -> morningMins += durMins
            startHour < 18 -> afternoonMins += durMins
            else -> eveningMins += durMins
        }
    }
    return listOf(
        (morningMins / 180f).coerceIn(0f, 1f),
        (afternoonMins / 180f).coerceIn(0f, 1f),
        (eveningMins / 180f).coerceIn(0f, 1f)
    )
}

private fun formatHourTick(hour: Int, clockFormat: ClockFormat): String {
    return when (clockFormat) {
        ClockFormat.H24 -> "%02d:00".format(hour)
        ClockFormat.H12 -> when {
            hour == 0 -> "12 AM"
            hour < 12 -> "$hour AM"
            hour == 12 -> "12 PM"
            else -> "${hour - 12} PM"
        }
    }
}

private fun formatLocalTime(time: LocalTime, clockFormat: ClockFormat): String {
    val pattern = if (clockFormat == ClockFormat.H24) "HH:mm" else "h:mm a"
    return time.format(DateTimeFormatter.ofPattern(pattern))
}

private fun formatTimeRange(
    startMillis: Long,
    endMillis: Long,
    clockFormat: ClockFormat,
    zone: ZoneId
): String {
    val startTime = Instant.ofEpochMilli(startMillis).atZone(zone).toLocalTime()
    val endTime = Instant.ofEpochMilli(endMillis).atZone(zone).toLocalTime()
    return "${formatLocalTime(startTime, clockFormat)}–${formatLocalTime(endTime, clockFormat)}"
}

private fun habitIconVector(iconKey: String): ImageVector = when (iconKey) {
    "book", "menu_book" -> Icons.AutoMirrored.Outlined.MenuBook
    "water_drop" -> Icons.Outlined.WaterDrop
    "directions_walk" -> Icons.AutoMirrored.Outlined.DirectionsWalk
    "code" -> Icons.Outlined.Code
    "fitness_center" -> Icons.Outlined.FitnessCenter
    "bedtime" -> Icons.Outlined.Bedtime
    "self_improvement" -> Icons.Outlined.SelfImprovement
    "edit" -> Icons.Outlined.Edit
    else -> Icons.Outlined.CheckCircle
}
