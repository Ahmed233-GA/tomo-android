package com.tomo.habits.feature.today

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.tomo.habits.core.domain.CalendarEventBlock
import com.tomo.habits.core.domain.ClockFormat
import com.tomo.habits.core.domain.DayOfWeekMask
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.FreeGapWindow
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitEntry
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.HabitReminder
import com.tomo.habits.core.domain.NotificationMode
import com.tomo.habits.core.domain.ScheduleEvaluator
import com.tomo.habits.core.domain.ScheduleType
import com.tomo.habits.core.ui.components.DigitalTimePickerDialog
import com.tomo.habits.core.ui.components.HabitIconCatalog
import com.tomo.habits.core.ui.components.HabitIconPickerSheet
import com.tomo.habits.core.ui.components.HabitIconView
import com.tomo.habits.core.ui.components.TomoCard
import com.tomo.habits.core.ui.components.TomoPrimaryPillButton
import com.tomo.habits.core.ui.components.TomoSectionHeader
import com.tomo.habits.core.ui.components.formatMillisTime
import com.tomo.habits.core.ui.components.formatTime
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

private sealed interface TodayTimelineItem {
    val sortMinute: Int
    val stableKey: String

    data class CalendarItem(
        val event: CalendarEventBlock,
        override val sortMinute: Int
    ) : TodayTimelineItem {
        override val stableKey: String = "cal_${event.eventId}_${event.startMillis}"
    }

    data class HabitItem(
        val habit: Habit,
        val entry: HabitEntry?,
        val reminder: HabitReminder?,
        override val sortMinute: Int
    ) : TodayTimelineItem {
        override val stableKey: String = "habit_${habit.id}"
    }
}

@Composable
fun TodayScreen(
    habits: List<Habit>,
    entriesByHabit: Map<Long, Map<Long, HabitEntry>>,
    calendarEvents: List<CalendarEventBlock>,
    nextFreeGap: FreeGapWindow?,
    activeNotificationMode: NotificationMode,
    clockFormat: ClockFormat,
    onToggleCheck: (habitId: Long, epochDay: Long) -> Unit,
    onAdjustCounter: (habitId: Long, delta: Double, epochDay: Long) -> Unit,
    onOpenManualLog: (habitId: Long, value: Double?, note: String, epochDay: Long) -> Unit,
    onSkipHabit: (habitId: Long, epochDay: Long) -> Unit,
    onUndoEntry: (habitId: Long, epochDay: Long) -> Unit,
    onOpenDetail: (habitId: Long) -> Unit,
    onOpenCreateHabit: () -> Unit,
    remindersByHabit: Map<Long, List<HabitReminder>> = emptyMap(),
    onOpenFocus: () -> Unit = {},
    todayFocusMinutes: Int = 0
) {
    val c = TomoThemeTokens.colors
    val today = remember { LocalDate.now() }
    var selectedEpochDay by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    val selectedDate = remember(selectedEpochDay) { LocalDate.ofEpochDay(selectedEpochDay) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var manualLogTarget by remember { mutableStateOf<Habit?>(null) }

    val activeHabits = remember(habits) {
        habits.filter { !it.isArchived }.sortedBy { it.sortOrder }
    }

    val dueOrLoggedHabits = remember(activeHabits, entriesByHabit, selectedDate) {
        activeHabits.filter { habit ->
            val entry = entriesByHabit[habit.id]?.get(selectedDate.toEpochDay())
            ScheduleEvaluator.isDueOn(habit, selectedDate) || entry != null
        }
    }

    val completedCount = remember(dueOrLoggedHabits, entriesByHabit, selectedDate) {
        dueOrLoggedHabits.count { habit ->
            val entry = entriesByHabit[habit.id]?.get(selectedDate.toEpochDay())
            ScheduleEvaluator.isDaySatisfied(habit, entry, selectedDate)
        }
    }

    val zoneId = remember { ZoneId.systemDefault() }
    val dayEvents = remember(calendarEvents, selectedDate, zoneId) {
        val dayStart = selectedDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dayEnd = selectedDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        calendarEvents
            .filter { !it.isTomoMirror && it.endMillis > dayStart && it.startMillis < dayEnd }
            .sortedBy { it.startMillis }
    }

    val timelineItems = remember(dueOrLoggedHabits, entriesByHabit, dayEvents, remindersByHabit, selectedDate, zoneId) {
        val list = mutableListOf<TodayTimelineItem>()
        dayEvents.forEach { ev ->
            val sortMin = if (ev.allDay) {
                -1
            } else {
                val startZdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(ev.startMillis), zoneId)
                if (startZdt.toLocalDate().isBefore(selectedDate)) 0 else startZdt.hour * 60 + startZdt.minute
            }
            list.add(TodayTimelineItem.CalendarItem(ev, sortMin))
        }
        dueOrLoggedHabits.forEach { habit ->
            val entry = entriesByHabit[habit.id]?.get(selectedDate.toEpochDay())
            val rem = remindersByHabit[habit.id]?.firstOrNull {
                it.isEnabled && DayOfWeekMask.contains(it.daysOfWeekMask, selectedDate.dayOfWeek)
            }
            val sortMin = rem?.let { it.hour * 60 + it.minute } ?: Int.MAX_VALUE
            list.add(TodayTimelineItem.HabitItem(habit, entry, rem, sortMin))
        }
        list.sortedWith(
            compareBy<TodayTimelineItem> { it.sortMinute }
                .thenBy { if (it is TodayTimelineItem.CalendarItem) 0 else 1 }
        )
    }

    val modeLabel = when (activeNotificationMode) {
        NotificationMode.TOP_SHADE_INLINE -> "Shade"
        NotificationMode.BOTTOM_QUICK_LOG_SHEET -> "Sheet"
        NotificationMode.FULL_SCREEN_FOCUS_CARD -> "Focus"
    }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d") }

    Scaffold(
        containerColor = c.canvas,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top bar: Title + Mode badge + Focus pill + Add pill
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (selectedDate == today) "Today" else selectedDate.format(dateFormatter),
                                color = c.inkPrimary,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.5).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = CircleShape,
                                color = c.recessed,
                                border = BorderStroke(1.dp, c.hairline),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp
                            ) {
                                Text(
                                    text = modeLabel,
                                    color = c.inkMuted,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        val focusSuffix = if (todayFocusMinutes > 0) " · ${todayFocusMinutes}m" else ""
                        Text(
                            text = "${selectedDate.format(dateFormatter)} · $completedCount/${dueOrLoggedHabits.size} done$focusSuffix",
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = onOpenFocus,
                            shape = CircleShape,
                            color = c.surface,
                            border = BorderStroke(1.dp, c.hairline),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = "Focus timer",
                                    tint = c.inkPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Focus",
                                    color = c.inkPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        Surface(
                            onClick = onOpenCreateHabit,
                            shape = CircleShape,
                            color = c.accent,
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    tint = c.onAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Add",
                                    color = c.onAccent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Compact 7-day Week Strip (M T W T F S S)
            item(key = "week_strip") {
                CompactWeekStrip(
                    anchorDate = today,
                    selectedDate = selectedDate,
                    habits = activeHabits,
                    entriesByHabit = entriesByHabit,
                    onSelectDate = { selectedEpochDay = it.toEpochDay() }
                )
            }

            // Next Free Gap Context Banner (for today)
            if (selectedDate == today && nextFreeGap != null && nextFreeGap.durationMinutes >= 10) {
                item(key = "free_gap") {
                    val tintBg = if (c.isDark) c.accent.copy(alpha = 0.14f) else Color(0xFFFBEAE6)
                    val tintFg = if (c.isDark) c.accent else Color(0xFF7D210E)
                    val rangeText = "${formatMillisTime(nextFreeGap.startMillis, clockFormat)}–${formatMillisTime(nextFreeGap.endMillis, clockFormat)}"
                    val nextContext = nextFreeGap.nextEventTitle?.let { " · before $it" } ?: ""
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tintBg,
                        border = BorderStroke(1.dp, c.accent.copy(alpha = 0.28f)),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Free gap · ${nextFreeGap.durationMinutes}m$nextContext",
                                color = tintFg,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = rangeText,
                                color = tintFg,
                                fontFamily = TomoMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (activeHabits.isEmpty()) {
                item(key = "empty_state") {
                    TomoCard(
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = "No habits yet",
                                color = c.inkPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Add a 1-tap check, counter, or note habit. Tomo schedules nudges around your Google Calendar.",
                                color = c.inkMuted,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                            TomoPrimaryPillButton(
                                text = "+ Create First Habit",
                                onClick = onOpenCreateHabit
                            )
                        }
                    }
                }
            } else {
                if (dayEvents.isNotEmpty() || timelineItems.any { it is TodayTimelineItem.HabitItem }) {
                    item(key = "timeline_label") {
                        TomoSectionHeader(
                            title = if (dayEvents.isNotEmpty()) "Schedule & Habits" else "Habits"
                        )
                    }
                }

                items(
                    items = timelineItems,
                    key = { it.stableKey }
                ) { item ->
                    when (item) {
                        is TodayTimelineItem.CalendarItem -> {
                            CalendarContextBlock(
                                event = item.event,
                                clockFormat = clockFormat
                            )
                        }

                        is TodayTimelineItem.HabitItem -> {
                            val habit = item.habit
                            val entry = item.entry
                            val epochDay = selectedDate.toEpochDay()
                            val isSatisfied = ScheduleEvaluator.isDaySatisfied(habit, entry, selectedDate)
                            val isSkipped = entry?.status == EntryStatus.SKIPPED

                            HabitTodayCard(
                                habit = habit,
                                entry = entry,
                                reminder = item.reminder,
                                isSatisfied = isSatisfied,
                                isSkipped = isSkipped,
                                clockFormat = clockFormat,
                                onToggleCheck = { onToggleCheck(habit.id, epochDay) },
                                onAdjustCounter = { delta -> onAdjustCounter(habit.id, delta, epochDay) },
                                onOpenManualDialog = { manualLogTarget = habit },
                                onSkip = {
                                    onSkipHabit(habit.id, epochDay)
                                    scope.launch {
                                        val res = snackbarHostState.showSnackbar(
                                            message = "Rest day logged for ${habit.name}",
                                            actionLabel = "Undo",
                                            duration = SnackbarDuration.Short
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            onUndoEntry(habit.id, epochDay)
                                        }
                                    }
                                },
                                onUndoSkip = { onUndoEntry(habit.id, epochDay) },
                                onOpenDetail = { onOpenDetail(habit.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    manualLogTarget?.let { targetHabit ->
        val existingEntry = entriesByHabit[targetHabit.id]?.get(selectedEpochDay)
        ManualLogDialog(
            habit = targetHabit,
            existingEntry = existingEntry,
            onDismiss = { manualLogTarget = null },
            onSave = { value, note ->
                onOpenManualLog(targetHabit.id, value, note, selectedEpochDay)
                manualLogTarget = null
            }
        )
    }
}

@Composable
private fun CompactWeekStrip(
    anchorDate: LocalDate,
    selectedDate: LocalDate,
    habits: List<Habit>,
    entriesByHabit: Map<Long, Map<Long, HabitEntry>>,
    onSelectDate: (LocalDate) -> Unit
) {
    val c = TomoThemeTokens.colors
    val monday = remember(anchorDate) {
        anchorDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val dayLetters = remember { listOf("M", "T", "W", "T", "F", "S", "S") }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (i in 0..6) {
            val date = monday.plusDays(i.toLong())
            val isSelected = date == selectedDate
            val isToday = date == anchorDate
            val epochDay = date.toEpochDay()
            val anyDone = habits.any { h ->
                val e = entriesByHabit[h.id]?.get(epochDay)
                ScheduleEvaluator.isDaySatisfied(h, e, date)
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) c.accent else c.surface)
                    .border(
                        width = 1.dp,
                        color = when {
                            isSelected -> c.accent
                            isToday -> c.inkPrimary.copy(alpha = 0.4f)
                            else -> c.hairline
                        },
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelectDate(date) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = dayLetters[i],
                    fontFamily = TomoMonoFamily,
                    fontSize = 10.sp,
                    color = if (isSelected) c.onAccent.copy(alpha = 0.85f) else c.inkMuted
                )
                Text(
                    text = date.dayOfMonth.toString(),
                    fontFamily = TomoMonoFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) c.onAccent else c.inkPrimary
                )
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isSelected && anyDone -> c.onAccent
                                anyDone -> c.accent
                                else -> Color.Transparent
                            }
                        )
                )
            }
        }
    }
}

@Composable
private fun CalendarContextBlock(
    event: CalendarEventBlock,
    clockFormat: ClockFormat
) {
    val c = TomoThemeTokens.colors
    val timeLabel = if (event.allDay) {
        "All day"
    } else {
        "${formatMillisTime(event.startMillis, clockFormat)}–${formatMillisTime(event.endMillis, clockFormat)}"
    }

    TomoCard(
        recessed = true,
        cornerRadius = 10.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = timeLabel,
                fontFamily = TomoMonoFamily,
                fontSize = 11.sp,
                color = c.inkMuted,
                modifier = Modifier.width(if (clockFormat == ClockFormat.H12 && !event.allDay) 118.dp else 86.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = event.title.ifBlank { "Busy event" },
                    color = c.inkMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${event.calendarName.ifBlank { "Google Calendar" }} · Quiet mode",
                    color = c.inkMuted.copy(alpha = 0.78f),
                    fontFamily = TomoMonoFamily,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HabitTodayCard(
    habit: Habit,
    entry: HabitEntry?,
    reminder: HabitReminder?,
    isSatisfied: Boolean,
    isSkipped: Boolean,
    clockFormat: ClockFormat,
    onToggleCheck: () -> Unit,
    onAdjustCounter: (Double) -> Unit,
    onOpenManualDialog: () -> Unit,
    onSkip: () -> Unit,
    onUndoSkip: () -> Unit,
    onOpenDetail: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "habit_press_scale"
    )

    Surface(
        onClick = onOpenDetail,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .heightIn(min = 66.dp),
        shape = RoundedCornerShape(12.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left >= 48dp tactile control by LogType
            when (habit.logType) {
                HabitLogType.CHECK -> {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleCheck() },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSatisfied) c.accent else Color.Transparent)
                                .border(
                                    width = 1.5.dp,
                                    color = if (isSatisfied) c.accent else c.inkMuted,
                                    shape = RoundedCornerShape(8.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSatisfied) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = "Completed",
                                    tint = c.onAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                HabitLogType.COUNTER -> {
                    val currentCount = (entry?.value ?: 0.0).roundToInt()
                    val targetCount = habit.targetValue.coerceAtLeast(1.0).roundToInt()
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSatisfied) c.accent else c.recessed)
                            .border(
                                width = 1.dp,
                                color = if (isSatisfied) c.accent else c.hairline,
                                shape = RoundedCornerShape(10.dp)
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 30.dp, height = 48.dp)
                                .clickable { onAdjustCounter(-1.0) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Remove,
                                contentDescription = "Decrement",
                                tint = if (isSatisfied) c.onAccent else c.inkMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { onAdjustCounter(1.0) }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$currentCount/$targetCount",
                                fontFamily = TomoMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSatisfied) c.onAccent else c.inkPrimary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(width = 32.dp, height = 48.dp)
                                .clickable { onAdjustCounter(1.0) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+1",
                                fontFamily = TomoMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSatisfied) c.onAccent else c.accent
                            )
                        }
                    }
                }

                HabitLogType.MANUAL_NOTE -> {
                    Surface(
                        onClick = onOpenManualDialog,
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSatisfied) c.accent else c.recessed,
                        border = BorderStroke(1.dp, if (isSatisfied) c.accent else c.hairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isSatisfied) "Logged ✓" else "Log",
                                fontFamily = TomoMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSatisfied) c.onAccent else c.inkPrimary
                            )
                        }
                    }
                }
            }

            // Habit Icon + Title + Subtitle
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HabitIconView(
                        iconKey = habit.iconKey,
                        contentDescription = null,
                        tint = if (isSkipped) c.inkMuted else c.inkPrimary,
                        size = 16.dp
                    )
                    Text(
                        text = habit.name,
                        color = if (isSkipped) c.inkMuted else c.inkPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (habit.question.isNotBlank()) {
                    Text(
                        text = habit.question,
                        color = c.inkMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val metaParts = buildList {
                    if (reminder != null) add(formatTime(reminder.hour, reminder.minute, clockFormat))
                    add(ScheduleEvaluator.scheduleSummary(habit))
                    if (habit.unit.isNotBlank() && habit.logType == HabitLogType.COUNTER) {
                        add(habit.unit)
                    }
                    if (isSkipped) {
                        add("Rest day")
                    } else {
                        entry?.note?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }

                Text(
                    text = metaParts.joinToString(" · "),
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Forgiving Skip / Undo chip
            if (isSkipped) {
                TextButton(
                    onClick = onUndoSkip,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Undo",
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp,
                        color = c.accent
                    )
                }
            } else if (!isSatisfied) {
                TextButton(
                    onClick = onSkip,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Skip",
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp,
                        color = c.inkMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun ManualLogDialog(
    habit: Habit,
    existingEntry: HabitEntry?,
    onDismiss: () -> Unit,
    onSave: (value: Double?, note: String) -> Unit
) {
    val c = TomoThemeTokens.colors
    val needsNumeric = habit.targetValue > 1.0 || habit.unit.isNotBlank()
    var valueInput by remember {
        mutableStateOf(
            existingEntry?.value?.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
            } ?: ""
        )
    }
    var noteInput by remember { mutableStateOf(existingEntry?.note.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.hairline),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HabitIconView(iconKey = habit.iconKey, contentDescription = null, size = 20.dp)
                    Text(
                        text = habit.name,
                        color = c.inkPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (habit.personalCue.isNotBlank()) {
                    Text(
                        text = habit.personalCue,
                        color = c.inkMuted,
                        fontSize = 12.sp
                    )
                }

                if (needsNumeric) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (habit.unit.isNotBlank()) "Value (${habit.unit})" else "Value",
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp
                        )
                        OutlinedTextField(
                            value = valueInput,
                            onValueChange = {
                                valueInput = it
                                validationError = null
                            },
                            placeholder = {
                                Text(
                                    text = "Target: ${habit.targetValue.roundToInt()} ${habit.unit}".trim(),
                                    color = c.inkMuted
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(10.dp),
                            colors = sheetTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Quick note",
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = {
                            noteInput = it
                            validationError = null
                        },
                        placeholder = { Text("What did you complete?", color = c.inkMuted) },
                        maxLines = 3,
                        shape = RoundedCornerShape(10.dp),
                        colors = sheetTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        color = c.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = c.inkMuted)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val parsed = valueInput.trim().toDoubleOrNull()
                            if (needsNumeric && valueInput.isNotBlank() && parsed == null) {
                                validationError = "Enter a valid number"
                                return@Button
                            }
                            if (parsed == null && noteInput.isBlank() && existingEntry == null) {
                                onSave(habit.targetValue.coerceAtLeast(1.0), "")
                            } else {
                                onSave(parsed, noteInput.trim())
                            }
                        },
                        shape = CircleShape,
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.accent,
                            contentColor = c.onAccent
                        )
                    ) {
                        Text("Save Log", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateEditHabitSheet(
    initialHabit: Habit?,
    initialReminders: List<HabitReminder>,
    clockFormat: ClockFormat,
    onDismiss: () -> Unit,
    onSave: (Habit, List<HabitReminder>) -> Unit
) {
    val c = TomoThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by rememberSaveable { mutableStateOf(initialHabit?.name.orEmpty()) }
    var question by rememberSaveable { mutableStateOf(initialHabit?.question.orEmpty()) }
    var iconKey by rememberSaveable { mutableStateOf(initialHabit?.iconKey ?: "book") }
    var logType by rememberSaveable { mutableStateOf(initialHabit?.logType ?: HabitLogType.CHECK) }
    var targetValueText by rememberSaveable {
        mutableStateOf(
            initialHabit?.targetValue?.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
            } ?: "3"
        )
    }
    var unitText by rememberSaveable { mutableStateOf(initialHabit?.unit.orEmpty()) }
    var scheduleType by rememberSaveable { mutableStateOf(initialHabit?.scheduleType ?: ScheduleType.DAILY) }
    var daysMask by rememberSaveable { mutableIntStateOf(initialHabit?.daysOfWeekMask ?: DayOfWeekMask.ALL_DAYS) }
    var timesPerWeek by rememberSaveable { mutableIntStateOf((initialHabit?.timesPerWeek ?: 3).coerceIn(1, 7)) }
    var intervalDays by rememberSaveable { mutableIntStateOf((initialHabit?.intervalDays ?: 2).coerceIn(2, 30)) }
    var personalCue by rememberSaveable { mutableStateOf(initialHabit?.personalCue.orEmpty()) }
    var smartGapDelay by rememberSaveable { mutableStateOf(initialHabit?.smartGapDelayEnabled ?: true) }

    val firstReminder = remember(initialReminders) { initialReminders.firstOrNull() }
    var reminderEnabled by rememberSaveable { mutableStateOf(firstReminder?.isEnabled ?: false) }
    var reminderHour by rememberSaveable { mutableIntStateOf(firstReminder?.hour ?: 8) }
    var reminderMinute by rememberSaveable { mutableIntStateOf(firstReminder?.minute ?: 30) }

    var showIconPicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.inkPrimary,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initialHabit == null) "New Habit" else "Edit Habit",
                        color = c.inkPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.inkPrimary)
                    }
                }

                // Name + Inline Validation
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Habit Name",
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            if (nameError != null) nameError = null
                        },
                        placeholder = { Text("e.g. Morning Walk, Read 15 Pages", color = c.inkMuted) },
                        singleLine = true,
                        isError = nameError != null,
                        shape = RoundedCornerShape(10.dp),
                        colors = sheetTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (nameError != null) {
                        Text(
                            text = nameError!!,
                            color = c.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Habit Question
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Habit Question",
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = question,
                        onValueChange = { question = it },
                        placeholder = { Text("e.g. Did you read 15 pages today?", color = c.inkMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = sheetTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Shown on reminders & quick-log cards",
                        color = c.inkMuted,
                        fontSize = 11.sp
                    )
                }

                // Quick 8 Monochrome Icons + More (1,763+) ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Monochrome Icon",
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp
                        )
                        Surface(
                            onClick = { showIconPicker = true },
                            shape = CircleShape,
                            color = c.recessed,
                            border = BorderStroke(1.dp, c.hairline),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp
                        ) {
                            Text(
                                text = "More (1,763+) →",
                                color = c.inkPrimary,
                                fontFamily = TomoMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    val quickKeys = remember { HabitIconCatalog.quickEight.map { it.key } }
                    val customExtraSelected = iconKey !in quickKeys
                    if (customExtraSelected) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.accent),
                                contentAlignment = Alignment.Center
                            ) {
                                HabitIconView(
                                    iconKey = iconKey,
                                    contentDescription = "Selected icon",
                                    tint = c.onAccent,
                                    size = 20.dp
                                )
                            }
                            Text(
                                text = "Custom catalog icon selected",
                                color = c.inkMuted,
                                fontFamily = TomoMonoFamily,
                                fontSize = 11.sp
                            )
                        }
                    }

                    val rows = remember { HabitIconCatalog.quickEight.chunked(4) }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { rowIcons ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowIcons.forEach { opt ->
                                    val selected = iconKey == opt.key
                                    Surface(
                                        onClick = { iconKey = opt.key },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) c.accent else c.recessed,
                                        border = BorderStroke(1.dp, if (selected) c.accent else c.hairline),
                                        shadowElevation = 0.dp,
                                        tonalElevation = 0.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = opt.icon,
                                                contentDescription = opt.label,
                                                tint = if (selected) c.onAccent else c.inkPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3-way Log Type: Check | Counter | Manual Note
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Log Type",
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val types = listOf(
                            HabitLogType.CHECK to "Check",
                            HabitLogType.COUNTER to "Counter",
                            HabitLogType.MANUAL_NOTE to "Manual Note"
                        )
                        types.forEach { (type, label) ->
                            val selected = logType == type
                            Surface(
                                onClick = { logType = type },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) c.inkPrimary else c.recessed,
                                border = BorderStroke(1.dp, if (selected) c.inkPrimary else c.hairline),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        color = if (selected) c.surface else c.inkPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (logType == HabitLogType.COUNTER || logType == HabitLogType.MANUAL_NOTE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = targetValueText,
                                onValueChange = { targetValueText = it },
                                label = { Text("Target", fontSize = 12.sp) },
                                placeholder = { Text("3", color = c.inkMuted) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(10.dp),
                                colors = sheetTextFieldColors(),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = unitText,
                                onValueChange = { unitText = it },
                                label = { Text("Unit (optional)", fontSize = 12.sp) },
                                placeholder = { Text("cups / pages", color = c.inkMuted) },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                colors = sheetTextFieldColors(),
                                modifier = Modifier.weight(1.4f)
                            )
                        }
                    }
                }

                // Flexible Schedule: Daily | Specific Days | X / week | Every N days
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Schedule",
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                    val scheduleOptions = listOf(
                        ScheduleType.DAILY to "Daily",
                        ScheduleType.SPECIFIC_DAYS to "Specific Days",
                        ScheduleType.TIMES_PER_WEEK to "X / week",
                        ScheduleType.EVERY_N_DAYS to "Every N days"
                    )
                    val schedRows = scheduleOptions.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        schedRows.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { (type, label) ->
                                    val selected = scheduleType == type
                                    Surface(
                                        onClick = { scheduleType = type },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) c.inkPrimary else c.recessed,
                                        border = BorderStroke(1.dp, if (selected) c.inkPrimary else c.hairline),
                                        shadowElevation = 0.dp,
                                        tonalElevation = 0.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = label,
                                                color = if (selected) c.surface else c.inkPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    when (scheduleType) {
                        ScheduleType.SPECIFIC_DAYS -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val days = listOf(
                                    DayOfWeek.MONDAY to "M",
                                    DayOfWeek.TUESDAY to "T",
                                    DayOfWeek.WEDNESDAY to "W",
                                    DayOfWeek.THURSDAY to "T",
                                    DayOfWeek.FRIDAY to "F",
                                    DayOfWeek.SATURDAY to "S",
                                    DayOfWeek.SUNDAY to "S"
                                )
                                days.forEach { (dow, letter) ->
                                    val active = DayOfWeekMask.contains(daysMask, dow)
                                    Surface(
                                        onClick = {
                                            val toggled = DayOfWeekMask.toggle(daysMask, dow)
                                            if (toggled != 0) daysMask = toggled
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (active) c.accent else c.recessed,
                                        border = BorderStroke(1.dp, if (active) c.accent else c.hairline),
                                        shadowElevation = 0.dp,
                                        tonalElevation = 0.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = letter,
                                                fontFamily = TomoMonoFamily,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (active) c.onAccent else c.inkMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ScheduleType.TIMES_PER_WEEK -> {
                            ScheduleStepperRow(
                                label = "Target frequency",
                                valueLabel = "$timesPerWeek / week",
                                onDecrement = { if (timesPerWeek > 1) timesPerWeek-- },
                                onIncrement = { if (timesPerWeek < 7) timesPerWeek++ }
                            )
                        }

                        ScheduleType.EVERY_N_DAYS -> {
                            ScheduleStepperRow(
                                label = "Repeat interval",
                                valueLabel = "Every $intervalDays days",
                                onDecrement = { if (intervalDays > 2) intervalDays-- },
                                onIncrement = { if (intervalDays < 30) intervalDays++ }
                            )
                        }

                        ScheduleType.DAILY -> Unit
                    }
                }

                // Reminder Time + Smart Free-Gap Nudge
                TomoCard(
                    recessed = true,
                    cornerRadius = 12.dp,
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Reminder",
                                    color = c.inkPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (reminderEnabled) "Scheduled at ${formatTime(reminderHour, reminderMinute, clockFormat)}" else "Off",
                                    color = c.inkMuted,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = reminderEnabled,
                                onCheckedChange = { reminderEnabled = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = c.onAccent,
                                    checkedTrackColor = c.accent,
                                    uncheckedThumbColor = c.inkMuted,
                                    uncheckedTrackColor = c.surface,
                                    uncheckedBorderColor = c.hairline
                                )
                            )
                        }

                        if (reminderEnabled) {
                            Surface(
                                onClick = { showTimePicker = true },
                                shape = RoundedCornerShape(10.dp),
                                color = c.surface,
                                border = BorderStroke(1.dp, c.hairline),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = null,
                                            tint = c.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Reminder Time",
                                            color = c.inkPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Text(
                                        text = formatTime(reminderHour, reminderMinute, clockFormat),
                                        color = c.accent,
                                        fontFamily = TomoMonoFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        HorizontalDivider(thickness = 1.dp, color = c.hairline)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = "Smart Free-Gap Nudge",
                                    color = c.inkPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Delay nudges during calendar events until the next free gap",
                                    color = c.inkMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            }
                            Switch(
                                checked = smartGapDelay,
                                onCheckedChange = { smartGapDelay = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = c.onAccent,
                                    checkedTrackColor = c.accent,
                                    uncheckedThumbColor = c.inkMuted,
                                    uncheckedTrackColor = c.surface,
                                    uncheckedBorderColor = c.hairline
                                )
                            )
                        }
                    }
                }

                // Optional 1-line Personal cue
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Personal Cue (optional, 1 line)",
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = personalCue,
                        onValueChange = { personalCue = it },
                        placeholder = { Text("e.g. Right after morning coffee", color = c.inkMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = sheetTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(8.dp))
            }

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // Always-enabled Vermilion Save Habit button
                Button(
                    onClick = {
                        val trimmedName = name.trim()
                        if (trimmedName.isBlank()) {
                            nameError = "Please enter a habit name"
                            return@Button
                        }
                        val parsedTarget = when (logType) {
                            HabitLogType.CHECK -> 1.0
                            HabitLogType.COUNTER -> (targetValueText.toDoubleOrNull() ?: 1.0).coerceAtLeast(1.0)
                            HabitLogType.MANUAL_NOTE -> (targetValueText.toDoubleOrNull() ?: 1.0).coerceAtLeast(1.0)
                        }
                        val resolvedMask = when (scheduleType) {
                            ScheduleType.SPECIFIC_DAYS -> daysMask.takeIf { it != 0 } ?: DayOfWeekMask.ALL_DAYS
                            else -> DayOfWeekMask.ALL_DAYS
                        }
                        val habit = (initialHabit ?: Habit(name = trimmedName)).copy(
                            name = trimmedName,
                            question = question.trim(),
                            iconKey = iconKey,
                            logType = logType,
                            targetValue = parsedTarget,
                            unit = if (logType == HabitLogType.CHECK) "" else unitText.trim(),
                            scheduleType = scheduleType,
                            daysOfWeekMask = resolvedMask,
                            timesPerWeek = timesPerWeek,
                            intervalDays = intervalDays,
                            personalCue = personalCue.trim(),
                            smartGapDelayEnabled = smartGapDelay
                        )
                        val reminders = if (reminderEnabled) {
                            listOf(
                                HabitReminder(
                                    id = firstReminder?.id ?: 0L,
                                    habitId = habit.id,
                                    hour = reminderHour,
                                    minute = reminderMinute,
                                    daysOfWeekMask = resolvedMask,
                                    isEnabled = true
                                )
                            )
                        } else {
                            emptyList()
                        }
                        onSave(habit, reminders)
                    },
                    shape = CircleShape,
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = "Save Habit",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showIconPicker) {
        HabitIconPickerSheet(
            selectedIconKey = iconKey,
            onSelectIcon = { iconKey = it },
            onDismiss = { showIconPicker = false }
        )
    }

    if (showTimePicker) {
        DigitalTimePickerDialog(
            initialHour24 = reminderHour,
            initialMinute = reminderMinute,
            initialClockFormat = clockFormat,
            onDismiss = { showTimePicker = false },
            onConfirm = { h, m ->
                reminderHour = h
                reminderMinute = m
                showTimePicker = false
            }
        )
    }
}

@Composable
private fun ScheduleStepperRow(
    label: String,
    valueLabel: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    val c = TomoThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = c.recessed,
        border = BorderStroke(1.dp, c.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = c.inkPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onDecrement,
                    shape = CircleShape,
                    color = c.surface,
                    border = BorderStroke(1.dp, c.hairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Remove, contentDescription = "Decrease", tint = c.inkPrimary, modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    text = valueLabel,
                    color = c.inkPrimary,
                    fontFamily = TomoMonoFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    onClick = onIncrement,
                    shape = CircleShape,
                    color = c.surface,
                    border = BorderStroke(1.dp, c.hairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Add, contentDescription = "Increase", tint = c.inkPrimary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun sheetTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = TomoThemeTokens.colors.inkPrimary,
    unfocusedBorderColor = TomoThemeTokens.colors.hairline,
    focusedContainerColor = TomoThemeTokens.colors.canvas,
    unfocusedContainerColor = TomoThemeTokens.colors.canvas,
    focusedTextColor = TomoThemeTokens.colors.inkPrimary,
    unfocusedTextColor = TomoThemeTokens.colors.inkPrimary,
    cursorColor = TomoThemeTokens.colors.accent
)
