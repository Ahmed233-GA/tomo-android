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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.tomo.habits.R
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
import com.tomo.habits.core.ui.components.TomoUiIcons
import com.tomo.habits.core.ui.components.formatMillisTime
import com.tomo.habits.core.ui.components.formatTime
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import com.tomo.habits.feature.focus.FocusTimerService
import com.tomo.habits.feature.reminders.TomoNotificationSounds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

private enum class DayTimeBucket {
    MORNING,
    AFTERNOON,
    EVENING,
    ANYTIME
}

private data class TodayHabitRow(
    val habit: Habit,
    val entry: HabitEntry?,
    val reminder: HabitReminder?,
    val isSatisfied: Boolean,
    val isSkipped: Boolean,
    val bucket: DayTimeBucket,
    val sortMinute: Int
)

@OptIn(ExperimentalLayoutApi::class)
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
    todayFocusMinutes: Int = 0,
    hapticsEnabled: Boolean = true,
    isVacationMode: Boolean = false,
    onToggleVacationMode: (Boolean) -> Unit = {},
    isHabitsLoaded: Boolean = true,
    onCreateStarterHabit: ((Habit, List<HabitReminder>) -> Unit)? = null,
    currentDate: LocalDate = LocalDate.now()
) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current
    val locale = Locale.getDefault()

    // Live midnight-aware date tracking so TodayScreen refreshes cleanly across day rollover
    var liveTodayEpoch by remember(currentDate) { mutableLongStateOf(currentDate.toEpochDay()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            val nowEpoch = LocalDate.now().toEpochDay()
            if (nowEpoch != liveTodayEpoch) {
                liveTodayEpoch = nowEpoch
            }
        }
    }
    val today = remember(liveTodayEpoch) { LocalDate.ofEpochDay(liveTodayEpoch) }
    var selectedEpochDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    val selectedDate = remember(selectedEpochDay) { LocalDate.ofEpochDay(selectedEpochDay) }
    val isFutureDay = selectedDate.isAfter(today)

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var manualLogTarget by remember { mutableStateOf<Habit?>(null) }
    var completedExpanded by rememberSaveable { mutableStateOf(false) }

    val futureBlockedMsg = stringResource(R.string.today_future_day_blocked)
    val undoLabel = stringResource(R.string.common_undo)

    val activeHabits = remember(habits) {
        habits.filter { !it.isArchived }.sortedBy { it.sortOrder }
    }

    val dueOrLoggedHabits = remember(activeHabits, entriesByHabit, selectedDate) {
        activeHabits.filter { habit ->
            val entry = entriesByHabit[habit.id]?.get(selectedDate.toEpochDay())
            ScheduleEvaluator.isDueOn(habit, selectedDate) || entry != null
        }
    }

    val habitRows = remember(dueOrLoggedHabits, entriesByHabit, remindersByHabit, selectedDate) {
        dueOrLoggedHabits.map { habit ->
            val entry = entriesByHabit[habit.id]?.get(selectedDate.toEpochDay())
            val rem = remindersByHabit[habit.id]?.firstOrNull {
                it.isEnabled && DayOfWeekMask.contains(it.daysOfWeekMask, selectedDate.dayOfWeek)
            }
            val isSatisfied = ScheduleEvaluator.isDaySatisfied(habit, entry, selectedDate)
            val isSkipped = entry?.status == EntryStatus.SKIPPED
            val sortMin = rem?.let { it.hour * 60 + it.minute } ?: Int.MAX_VALUE
            val bucket = when {
                rem == null -> DayTimeBucket.ANYTIME
                rem.hour < 12 -> DayTimeBucket.MORNING
                rem.hour < 18 -> DayTimeBucket.AFTERNOON
                else -> DayTimeBucket.EVENING
            }
            TodayHabitRow(
                habit = habit,
                entry = entry,
                reminder = rem,
                isSatisfied = isSatisfied,
                isSkipped = isSkipped,
                bucket = bucket,
                sortMinute = sortMin
            )
        }.sortedWith(compareBy<TodayHabitRow> { it.sortMinute }.thenBy { it.habit.sortOrder })
    }

    val pendingRows = remember(habitRows) { habitRows.filter { !it.isSatisfied } }
    val completedRows = remember(habitRows) { habitRows.filter { it.isSatisfied } }
    val groupedPending = remember(pendingRows) {
        DayTimeBucket.entries.mapNotNull { bucket ->
            val rows = pendingRows.filter { it.bucket == bucket }
            if (rows.isEmpty()) null else bucket to rows
        }
    }

    val completedCount = completedRows.size

    val zoneId = remember { ZoneId.systemDefault() }
    val dayEvents = remember(calendarEvents, selectedDate, zoneId) {
        val dayStart = selectedDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dayEnd = selectedDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        calendarEvents
            .filter { !it.isTomoMirror && it.endMillis > dayStart && it.startMillis < dayEnd }
            .sortedBy { it.startMillis }
    }

    val modeLabel = when (activeNotificationMode) {
        NotificationMode.TOP_SHADE_INLINE -> stringResource(R.string.today_mode_shade)
        NotificationMode.BOTTOM_QUICK_LOG_SHEET -> stringResource(R.string.today_mode_sheet)
    }

    val localizedDateFormatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    val formattedSelectedDate = remember(selectedDate, localizedDateFormatter) {
        selectedDate.format(localizedDateFormatter)
    }

    fun guardFuture(action: () -> Unit) {
        if (isFutureDay) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    message = futureBlockedMsg,
                    duration = SnackbarDuration.Short
                )
            }
        } else {
            action()
        }
    }

    fun pulseHaptic() {
        if (hapticsEnabled) {
            TomoNotificationSounds.triggerTomoHaptic(context)
        }
    }

    Scaffold(
        containerColor = c.canvas,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top bar: Row 1 = Title + Mode pill (start), Focus + Add pills (end);
            // Row 2 = full-width Date + Progress (start), circular 48dp Off Mode toggle (end)
            item(key = "header", contentType = "header") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (selectedDate == today) stringResource(R.string.today_title) else formattedSelectedDate,
                                color = c.inkPrimary,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() }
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

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                onClick = onOpenFocus,
                                shape = CircleShape,
                                color = c.surface,
                                border = BorderStroke(1.dp, c.hairline),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(id = TomoUiIcons.Timer),
                                        contentDescription = null,
                                        tint = c.inkPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.today_focus_chip),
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
                                tonalElevation = 0.dp,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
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
                                        text = stringResource(R.string.common_add),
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val progressText = stringResource(
                            R.string.today_progress_summary,
                            completedCount,
                            dueOrLoggedHabits.size
                        )
                        val focusSuffix = if (todayFocusMinutes > 0) {
                            " · ${FocusTimerService.formatDurationLocalized(context, todayFocusMinutes)}"
                        } else {
                            ""
                        }
                        Text(
                            text = "$formattedSelectedDate · $progressText$focusSuffix",
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )

                        Surface(
                            onClick = { onToggleVacationMode(!isVacationMode) },
                            shape = CircleShape,
                            color = if (isVacationMode) c.inkPrimary else c.surface,
                            border = BorderStroke(1.dp, if (isVacationMode) c.inkPrimary else c.hairline),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(id = TomoUiIcons.Pause),
                                    contentDescription = stringResource(R.string.today_vacation_toggle),
                                    tint = if (isVacationMode) c.surface else c.inkPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Vacation / Off Mode calm banner
            if (isVacationMode) {
                item(key = "vacation_banner", contentType = "banner") {
                    TomoCard(
                        recessed = true,
                        cornerRadius = 10.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.today_vacation_banner_title),
                                    color = c.inkPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.today_vacation_banner_subtitle),
                                    color = c.inkMuted,
                                    fontSize = 12.sp
                                )
                            }
                            Surface(
                                onClick = { onToggleVacationMode(false) },
                                shape = CircleShape,
                                color = c.inkPrimary,
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.today_vacation_resume),
                                        color = c.surface,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Compact 7-day Week Strip (locale-aware narrow weekday letters, heightIn min 52dp)
            item(key = "week_strip", contentType = "week_strip") {
                CompactWeekStrip(
                    anchorDate = today,
                    selectedDate = selectedDate,
                    habits = activeHabits,
                    entriesByHabit = entriesByHabit,
                    onSelectDate = { selectedEpochDay = it.toEpochDay() }
                )
            }

            // Next Free Gap Context Banner (for today, WCAG AA >= 4.5:1)
            if (selectedDate == today && nextFreeGap != null && nextFreeGap.durationMinutes >= 10) {
                item(key = "free_gap", contentType = "banner") {
                    val tintBg = if (c.isDark) c.recessed else Color(0xFFFBEAE6)
                    val tintFg = if (c.isDark) c.accent else Color(0xFF7D210E)
                    val startLabel = formatMillisTime(nextFreeGap.startMillis, clockFormat)
                    val endLabel = formatMillisTime(nextFreeGap.endMillis, clockFormat)
                    val durLabel = FocusTimerService.formatDurationLocalized(context, nextFreeGap.durationMinutes)
                    // Isolate the entire time range in LTR (\u2066...\u2069) so Arabic RTL never reverses start/end AM/PM
                    val bannerText = stringResource(
                        R.string.today_free_gap_banner,
                        "\u2066$startLabel",
                        "$endLabel\u2069",
                        durLabel
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tintBg,
                        border = BorderStroke(1.dp, c.accent.copy(alpha = 0.35f)),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = bannerText,
                                color = tintFg,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (!nextFreeGap.nextEventTitle.isNullOrBlank()) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = nextFreeGap.nextEventTitle,
                                    color = c.inkPrimary,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (isHabitsLoaded && activeHabits.isEmpty()) {
                item(key = "empty_state", contentType = "empty_state") {
                    val walkName = stringResource(R.string.today_starter_walk)
                    val waterName = stringResource(R.string.today_starter_water)
                    val readName = stringResource(R.string.today_starter_read)
                    val breatheName = stringResource(R.string.today_starter_meditate)
                    val cupsUnit = stringResource(R.string.today_starter_unit_cups)
                    val pagesUnit = stringResource(R.string.today_starter_unit_pages)

                    val starters = listOf(
                        Triple(walkName, "directions_walk", Habit(name = walkName, iconKey = "directions_walk", logType = HabitLogType.CHECK) to listOf(HabitReminder(habitId = 0L, hour = 8, minute = 0))),
                        Triple(waterName, "water_drop", Habit(name = waterName, iconKey = "water_drop", logType = HabitLogType.COUNTER, targetValue = 6.0, unit = cupsUnit) to listOf(HabitReminder(habitId = 0L, hour = 11, minute = 0))),
                        Triple(readName, "book", Habit(name = readName, iconKey = "book", logType = HabitLogType.MANUAL_NOTE, targetValue = 15.0, unit = pagesUnit) to listOf(HabitReminder(habitId = 0L, hour = 21, minute = 0))),
                        Triple(breatheName, "self_improvement", Habit(name = breatheName, iconKey = "self_improvement", logType = HabitLogType.CHECK) to emptyList())
                    )

                    TomoCard(
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = stringResource(R.string.today_empty_title),
                                color = c.inkPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.today_empty_subtitle),
                                color = c.inkMuted,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                starters.forEach { (label, iconKey, payload) ->
                                    Surface(
                                        onClick = {
                                            if (onCreateStarterHabit != null) {
                                                pulseHaptic()
                                                onCreateStarterHabit(payload.first, payload.second)
                                            } else {
                                                onOpenCreateHabit()
                                            }
                                        },
                                        shape = CircleShape,
                                        color = c.recessed,
                                        border = BorderStroke(1.dp, c.hairline),
                                        shadowElevation = 0.dp,
                                        tonalElevation = 0.dp,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            HabitIconView(
                                                iconKey = iconKey,
                                                contentDescription = null,
                                                tint = c.inkPrimary,
                                                size = 16.dp
                                            )
                                            Text(
                                                text = label,
                                                color = c.inkPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }

                            TomoPrimaryPillButton(
                                text = stringResource(R.string.today_add_habit),
                                onClick = onOpenCreateHabit,
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            } else if (activeHabits.isNotEmpty()) {
                // Recessed Calendar Events section for selected date
                if (dayEvents.isNotEmpty()) {
                    item(key = "schedule_header", contentType = "section_header") {
                        TomoSectionHeader(
                            title = stringResource(R.string.cal_events_section),
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                    items(
                        items = dayEvents,
                        key = { "cal_${it.eventId}_${it.startMillis}" },
                        contentType = { "calendar_event" }
                    ) { ev ->
                        CalendarContextBlock(
                            event = ev,
                            clockFormat = clockFormat
                        )
                    }
                }

                // Calm monochrome Morning / Afternoon / Evening / Anytime groups
                groupedPending.forEach { (bucket, rows) ->
                    item(key = "group_hdr_${bucket.name}", contentType = "section_header") {
                        val groupTitle = when (bucket) {
                            DayTimeBucket.MORNING -> stringResource(R.string.today_group_morning)
                            DayTimeBucket.AFTERNOON -> stringResource(R.string.today_group_afternoon)
                            DayTimeBucket.EVENING -> stringResource(R.string.today_group_evening)
                            DayTimeBucket.ANYTIME -> stringResource(R.string.today_group_anytime)
                        }
                        TomoSectionHeader(
                            title = groupTitle,
                            modifier = Modifier.semantics { heading() }
                        )
                    }

                    items(
                        items = rows,
                        key = { "habit_${it.habit.id}" },
                        contentType = { "habit_card" }
                    ) { row ->
                        val habit = row.habit
                        val epochDay = selectedDate.toEpochDay()
                        val restMsg = stringResource(R.string.today_rest_day_snackbar, habit.name)
                        HabitTodayCard(
                            habit = habit,
                            entry = row.entry,
                            reminder = row.reminder,
                            isSatisfied = row.isSatisfied,
                            isSkipped = row.isSkipped,
                            isFutureDay = isFutureDay,
                            clockFormat = clockFormat,
                            onToggleCheck = {
                                guardFuture {
                                    pulseHaptic()
                                    onToggleCheck(habit.id, epochDay)
                                }
                            },
                            onAdjustCounter = { delta ->
                                guardFuture {
                                    pulseHaptic()
                                    onAdjustCounter(habit.id, delta, epochDay)
                                }
                            },
                            onOpenManualDialog = {
                                guardFuture { manualLogTarget = habit }
                            },
                            onSkip = {
                                guardFuture {
                                    onSkipHabit(habit.id, epochDay)
                                    scope.launch {
                                        val res = snackbarHostState.showSnackbar(
                                            message = restMsg,
                                            actionLabel = undoLabel,
                                            duration = SnackbarDuration.Short
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            onUndoEntry(habit.id, epochDay)
                                        }
                                    }
                                }
                            },
                            onUndoSkip = { guardFuture { onUndoEntry(habit.id, epochDay) } },
                            onOpenDetail = { onOpenDetail(habit.id) }
                        )
                    }
                }

                // Collapsible / dimmed Completed section
                if (completedRows.isNotEmpty()) {
                    item(key = "completed_header", contentType = "completed_toggle") {
                        Surface(
                            onClick = { completedExpanded = !completedExpanded },
                            shape = RoundedCornerShape(10.dp),
                            color = c.recessed,
                            border = BorderStroke(1.dp, c.hairline),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .semantics { heading() }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.today_group_completed, completedRows.size),
                                    color = c.inkPrimary,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    imageVector = if (completedExpanded) {
                                        Icons.Outlined.KeyboardArrowUp
                                    } else {
                                        Icons.Outlined.KeyboardArrowDown
                                    },
                                    contentDescription = null,
                                    tint = c.inkMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (completedExpanded) {
                        items(
                            items = completedRows,
                            key = { "done_habit_${it.habit.id}" },
                            contentType = { "habit_card_done" }
                        ) { row ->
                            val habit = row.habit
                            val epochDay = selectedDate.toEpochDay()
                            Box(modifier = Modifier.alpha(0.76f)) {
                                HabitTodayCard(
                                    habit = habit,
                                    entry = row.entry,
                                    reminder = row.reminder,
                                    isSatisfied = row.isSatisfied,
                                    isSkipped = row.isSkipped,
                                    isFutureDay = isFutureDay,
                                    clockFormat = clockFormat,
                                    onToggleCheck = {
                                        guardFuture {
                                            pulseHaptic()
                                            onToggleCheck(habit.id, epochDay)
                                        }
                                    },
                                    onAdjustCounter = { delta ->
                                        guardFuture {
                                            pulseHaptic()
                                            onAdjustCounter(habit.id, delta, epochDay)
                                        }
                                    },
                                    onOpenManualDialog = {
                                        guardFuture { manualLogTarget = habit }
                                    },
                                    onSkip = {},
                                    onUndoSkip = { guardFuture { onUndoEntry(habit.id, epochDay) } },
                                    onOpenDetail = { onOpenDetail(habit.id) }
                                )
                            }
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
                pulseHaptic()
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
    val locale = Locale.getDefault()
    val monday = remember(anchorDate) {
        anchorDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val dateFmt = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (i in 0..6) {
            val date = monday.plusDays(i.toLong())
            val isSelected = date == selectedDate
            val isToday = date == anchorDate
            val isFuture = date.isAfter(anchorDate)
            val epochDay = date.toEpochDay()
            val anyDone = !isFuture && habits.any { h ->
                val e = entriesByHabit[h.id]?.get(epochDay)
                ScheduleEvaluator.isDaySatisfied(h, e, date)
            }
            val dayLetter = remember(date, locale) {
                date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
            }
            val a11yLabel = if (isSelected) {
                stringResource(R.string.today_a11y_selected_day, date.format(dateFmt))
            } else {
                date.format(dateFmt)
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) c.accent else c.surface)
                    .border(
                        width = 1.dp,
                        color = when {
                            isSelected -> c.accent
                            isToday -> c.inkPrimary
                            else -> c.hairline
                        },
                        shape = RoundedCornerShape(10.dp)
                    )
                    .semantics {
                        contentDescription = a11yLabel
                        selected = isSelected
                    }
                    .clickable { onSelectDate(date) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Full-contrast text (WCAG AA >= 4.5:1 — no washed-out alpha)
                Text(
                    text = dayLetter,
                    fontFamily = TomoMonoFamily,
                    fontSize = 10.sp,
                    color = if (isSelected) c.onAccent else c.inkMuted
                )
                Text(
                    text = date.dayOfMonth.toString(),
                    fontFamily = TomoMonoFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        isSelected -> c.onAccent
                        isFuture -> c.inkMuted
                        else -> c.inkPrimary
                    }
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
        stringResource(R.string.cal_all_day)
    } else {
        "\u2066${formatMillisTime(event.startMillis, clockFormat)}–${formatMillisTime(event.endMillis, clockFormat)}\u2069"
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
                    text = event.title.ifBlank { stringResource(R.string.cal_busy) },
                    color = c.inkPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // Full inkMuted contrast (WCAG AA >= 4.5:1 — removed 0.78f alpha)
                Text(
                    text = event.calendarName.ifBlank { stringResource(R.string.today_calendar_quiet_label) },
                    color = c.inkMuted,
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
    isFutureDay: Boolean,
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

    val currentCount = (entry?.value ?: 0.0).roundToInt()
    val targetCount = habit.targetValue.coerceAtLeast(1.0).roundToInt()

    val a11yStateDesc = when {
        isSatisfied -> stringResource(R.string.today_a11y_habit_done)
        isSkipped -> stringResource(R.string.today_a11y_habit_skipped)
        habit.logType == HabitLogType.COUNTER && currentCount > 0 ->
            stringResource(R.string.today_a11y_habit_partial, currentCount, targetCount)
        else -> stringResource(R.string.today_a11y_habit_pending)
    }

    val decDesc = stringResource(R.string.today_counter_decrease)
    val incDesc = stringResource(R.string.today_counter_increase)

    Surface(
        onClick = onOpenDetail,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .heightIn(min = 68.dp),
        shape = RoundedCornerShape(12.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Left >= 48dp tactile control by LogType with TalkBack semantics
            when (habit.logType) {
                HabitLogType.CHECK -> {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .semantics {
                                role = Role.Checkbox
                                stateDescription = a11yStateDesc
                                contentDescription = habit.name
                            }
                            .clickable(enabled = !isFutureDay) { onToggleCheck() },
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
                                    contentDescription = null,
                                    tint = c.onAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                HabitLogType.COUNTER -> {
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSatisfied) c.accent else c.recessed)
                            .border(
                                width = 1.dp,
                                color = if (isSatisfied) c.accent else c.hairline,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .semantics {
                                stateDescription = a11yStateDesc
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // >= 48dp touch target for decrement
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .semantics { contentDescription = "$decDesc ${habit.name}" }
                                .clickable(enabled = !isFutureDay) { onAdjustCounter(-1.0) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(id = TomoUiIcons.Minus),
                                contentDescription = null,
                                tint = if (isSatisfied) c.onAccent else c.inkPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.today_status_counter, currentCount, targetCount),
                            fontFamily = TomoMonoFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSatisfied) c.onAccent else c.inkPrimary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        // >= 48dp touch target for increment (WCAG AA contrast >= 4.5:1)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .semantics { contentDescription = "$incDesc ${habit.name}" }
                                .clickable(enabled = !isFutureDay) { onAdjustCounter(1.0) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+1",
                                fontFamily = TomoMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSatisfied) c.onAccent else c.inkPrimary
                            )
                        }
                    }
                }

                HabitLogType.MANUAL_NOTE -> {
                    Surface(
                        onClick = onOpenManualDialog,
                        enabled = !isFutureDay,
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSatisfied) c.accent else c.recessed,
                        border = BorderStroke(1.dp, if (isSatisfied) c.accent else c.hairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics {
                                stateDescription = a11yStateDesc
                            }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isSatisfied) {
                                    stringResource(R.string.today_status_logged)
                                } else {
                                    stringResource(R.string.today_status_tap_log)
                                },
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

                val prompt = habit.effectivePrompt
                if (prompt.isNotBlank()) {
                    Text(
                        text = prompt,
                        color = c.inkMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val schedSummary = localizedScheduleSummary(habit)
                val restDayLabel = stringResource(R.string.today_status_rest_day)
                val metaParts = buildList {
                    if (reminder != null) add(formatTime(reminder.hour, reminder.minute, clockFormat))
                    add(schedSummary)
                    if (habit.unit.isNotBlank() && habit.logType == HabitLogType.COUNTER) {
                        add(habit.unit)
                    }
                    if (isSkipped) {
                        add(restDayLabel)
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

            // Forgiving Skip / Undo chip (>= 48dp height)
            if (!isFutureDay) {
                if (isSkipped) {
                    TextButton(
                        onClick = onUndoSkip,
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.common_undo),
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp,
                            color = c.accent
                        )
                    }
                } else if (!isSatisfied) {
                    TextButton(
                        onClick = onSkip,
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.common_skip),
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp,
                            color = c.inkMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ManualLogDialog(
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

    val errInvalidNumber = stringResource(R.string.today_manual_log_error_number)
    val errBlank = stringResource(R.string.today_manual_log_error_blank)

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
                        text = stringResource(R.string.today_manual_log_title, habit.name),
                        color = c.inkPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (habit.effectivePrompt.isNotBlank()) {
                    Text(
                        text = habit.effectivePrompt,
                        color = c.inkMuted,
                        fontSize = 12.sp
                    )
                }

                if (needsNumeric) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (habit.unit.isNotBlank()) {
                                stringResource(R.string.today_manual_log_value_label, habit.unit)
                            } else {
                                stringResource(R.string.today_manual_log_value_plain)
                            },
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp
                        )
                        val targetPlaceholder = buildString {
                            append(habit.targetValue.roundToInt())
                            if (habit.unit.isNotBlank()) {
                                append(" ")
                                append(habit.unit.trim())
                            }
                        }
                        OutlinedTextField(
                            value = valueInput,
                            onValueChange = {
                                valueInput = it
                                validationError = null
                            },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.rem_target_prefix, targetPlaceholder),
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
                        text = stringResource(R.string.today_manual_log_note_label),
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
                        placeholder = {
                            Text(stringResource(R.string.today_manual_log_note_placeholder), color = c.inkMuted)
                        },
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
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.common_cancel), color = c.inkMuted)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val trimmedVal = valueInput.trim()
                            val parsed = trimmedVal.toDoubleOrNull()
                            if (needsNumeric && trimmedVal.isNotEmpty() && parsed == null) {
                                validationError = errInvalidNumber
                                return@Button
                            }
                            // Never silently fabricate targetValue on blank submit!
                            if (parsed == null && noteInput.trim().isEmpty()) {
                                validationError = errBlank
                                return@Button
                            }
                            onSave(parsed, noteInput.trim())
                        },
                        shape = CircleShape,
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.accent,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.common_save), fontWeight = FontWeight.SemiBold)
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
    val locale = Locale.getDefault()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by rememberSaveable { mutableStateOf(initialHabit?.name.orEmpty()) }
    // Merged single prompt field (backward-compatible with legacy question / personalCue)
    var prompt by rememberSaveable { mutableStateOf(initialHabit?.effectivePrompt.orEmpty()) }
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
    var smartGapDelay by rememberSaveable { mutableStateOf(initialHabit?.smartGapDelayEnabled ?: true) }

    val firstReminder = remember(initialReminders) { initialReminders.firstOrNull() }
    var reminderEnabled by rememberSaveable { mutableStateOf(firstReminder?.isEnabled ?: false) }
    var reminderHour by rememberSaveable { mutableIntStateOf(firstReminder?.hour ?: 8) }
    var reminderMinute by rememberSaveable { mutableIntStateOf(firstReminder?.minute ?: 30) }

    var showIconPicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf<String?>(null) }

    val nameRequiredMsg = stringResource(R.string.habit_name_error)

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
                        text = if (initialHabit == null) {
                            stringResource(R.string.habit_create_title)
                        } else {
                            stringResource(R.string.habit_edit_title)
                        },
                        color = c.inkPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.common_close),
                            tint = c.inkPrimary
                        )
                    }
                }

                // Name + Inline Validation
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.habit_name_label),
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
                        placeholder = { Text(stringResource(R.string.habit_name_placeholder), color = c.inkMuted) },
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

                // Merged Single Prompt / Cue field
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.habit_prompt_label),
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        placeholder = { Text(stringResource(R.string.habit_prompt_placeholder), color = c.inkMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = sheetTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Quick 8 Static Monochrome Icons + More icons
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.habit_icon_label),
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
                            tonalElevation = 0.dp,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.habit_icon_more),
                                    color = c.inkPrimary,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = c.inkPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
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
                                    contentDescription = null,
                                    tint = c.onAccent,
                                    size = 20.dp
                                )
                            }
                            Text(
                                text = iconKey.replace('_', ' '),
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
                                                painter = painterResource(id = opt.iconRes),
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

                // 3-way Log Type
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.habit_log_type_label),
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val types = listOf(
                            HabitLogType.CHECK to stringResource(R.string.habit_log_type_check),
                            HabitLogType.COUNTER to stringResource(R.string.habit_log_type_counter),
                            HabitLogType.MANUAL_NOTE to stringResource(R.string.habit_log_type_manual)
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
                                    .heightIn(min = 48.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) c.surface else c.inkPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
                                label = { Text(stringResource(R.string.habit_target_label), fontSize = 12.sp) },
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
                                label = { Text(stringResource(R.string.habit_unit_label), fontSize = 12.sp) },
                                placeholder = { Text(stringResource(R.string.habit_unit_placeholder), color = c.inkMuted) },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                colors = sheetTextFieldColors(),
                                modifier = Modifier.weight(1.4f)
                            )
                        }
                    }
                }

                // Flexible Schedule
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.habit_schedule_label),
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                    val scheduleOptions = listOf(
                        ScheduleType.DAILY to stringResource(R.string.habit_schedule_daily),
                        ScheduleType.SPECIFIC_DAYS to stringResource(R.string.habit_schedule_specific),
                        ScheduleType.TIMES_PER_WEEK to stringResource(R.string.habit_schedule_times_week),
                        ScheduleType.EVERY_N_DAYS to stringResource(R.string.habit_schedule_every_n)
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
                                            .heightIn(min = 48.dp)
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
                                DayOfWeek.entries.forEach { dow ->
                                    val active = DayOfWeekMask.contains(daysMask, dow)
                                    val letter = remember(dow, locale) {
                                        dow.getDisplayName(TextStyle.NARROW, locale)
                                    }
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
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = letter,
                                                fontFamily = TomoMonoFamily,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (active) c.onAccent else c.inkPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ScheduleType.TIMES_PER_WEEK -> {
                            ScheduleStepperRow(
                                label = stringResource(R.string.habit_schedule_target_freq),
                                valueLabel = stringResource(R.string.habit_schedule_times_week_summary, timesPerWeek),
                                onDecrement = { if (timesPerWeek > 1) timesPerWeek-- },
                                onIncrement = { if (timesPerWeek < 7) timesPerWeek++ }
                            )
                        }

                        ScheduleType.EVERY_N_DAYS -> {
                            ScheduleStepperRow(
                                label = stringResource(R.string.habit_schedule_repeat_interval),
                                valueLabel = stringResource(R.string.habit_schedule_every_n_summary, intervalDays),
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
                                    text = stringResource(R.string.habit_reminder_label),
                                    color = c.inkPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (reminderEnabled) {
                                        stringResource(
                                            R.string.habit_reminder_scheduled,
                                            formatTime(reminderHour, reminderMinute, clockFormat)
                                        )
                                    } else {
                                        stringResource(R.string.common_disabled)
                                    },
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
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
                                            painter = painterResource(id = TomoUiIcons.Schedule),
                                            contentDescription = null,
                                            tint = c.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.habit_reminder_time_label),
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
                                    text = stringResource(R.string.habit_smart_delay_label),
                                    color = c.inkPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.habit_smart_delay_desc),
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

                Spacer(Modifier.height(8.dp))
            }

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Button(
                    onClick = {
                        val trimmedName = name.trim()
                        if (trimmedName.isBlank()) {
                            nameError = nameRequiredMsg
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
                        val trimmedPrompt = prompt.trim()
                        val habit = (initialHabit ?: Habit(name = trimmedName)).copy(
                            name = trimmedName,
                            question = trimmedPrompt,
                            personalCue = "",
                            iconKey = iconKey,
                            logType = logType,
                            targetValue = parsedTarget,
                            unit = if (logType == HabitLogType.CHECK) "" else unitText.trim(),
                            scheduleType = scheduleType,
                            daysOfWeekMask = resolvedMask,
                            timesPerWeek = timesPerWeek,
                            intervalDays = intervalDays,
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
                        text = stringResource(R.string.habit_save_cta),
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
internal fun localizedScheduleSummary(habit: Habit): String = when (habit.scheduleType) {
    ScheduleType.DAILY -> stringResource(R.string.habit_schedule_daily)
    ScheduleType.SPECIFIC_DAYS -> {
        val locale = Locale.getDefault()
        val active = DayOfWeek.entries
            .filter { DayOfWeekMask.contains(habit.daysOfWeekMask, it) }
            .map { it.getDisplayName(TextStyle.SHORT, locale) }
        if (active.size == 7) stringResource(R.string.habit_schedule_daily) else active.joinToString(", ")
    }
    ScheduleType.TIMES_PER_WEEK ->
        stringResource(R.string.habit_schedule_times_week_summary, habit.timesPerWeek.coerceIn(1, 7))
    ScheduleType.EVERY_N_DAYS ->
        stringResource(R.string.habit_schedule_every_n_summary, habit.intervalDays.coerceAtLeast(2))
}

@Composable
private fun ScheduleStepperRow(
    label: String,
    valueLabel: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val decDesc = stringResource(R.string.today_counter_decrease)
    val incDesc = stringResource(R.string.today_counter_increase)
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
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onDecrement,
                    shape = CircleShape,
                    color = c.surface,
                    border = BorderStroke(1.dp, c.hairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(id = TomoUiIcons.Minus),
                            contentDescription = decDesc,
                            tint = c.inkPrimary,
                            modifier = Modifier.size(16.dp)
                        )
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
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = incDesc,
                            tint = c.inkPrimary,
                            modifier = Modifier.size(16.dp)
                        )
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
