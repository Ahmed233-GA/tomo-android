package com.tomo.habits.feature.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomo.habits.R
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.FocusSession
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitEntry
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.HabitStrengthCalculator
import com.tomo.habits.core.domain.ScheduleEvaluator
import com.tomo.habits.core.domain.StreakCalculator
import com.tomo.habits.core.ui.components.HabitIconView
import com.tomo.habits.core.ui.components.TomoCard
import com.tomo.habits.core.ui.components.TomoSectionHeader
import com.tomo.habits.core.ui.components.TomoUiIcons
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import com.tomo.habits.feature.focus.FocusTimerService
import com.tomo.habits.feature.today.ManualLogDialog
import com.tomo.habits.feature.today.localizedScheduleSummary
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HabitDetailScreen(
    habit: Habit,
    entries: List<HabitEntry>,
    focusSessions: List<FocusSession>,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStartFocus: () -> Unit,
    onQuickLog: () -> Unit,
    onArchiveHabit: () -> Unit = {},
    onToggleBackfillDay: (epochDay: Long) -> Unit = {},
    onSetBackfillStatus: (epochDay: Long, status: EntryStatus) -> Unit = { _, _ -> },
    onLogManualEntry: ((value: Double?, note: String, epochDay: Long) -> Unit)? = null,
    isVacationMode: Boolean = false,
    vacationStartEpochDay: Long? = null
) {
    val c = TomoThemeTokens.colors
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val locale = Locale.getDefault()
    val today = remember { LocalDate.now() }
    val todayEpoch = today.toEpochDay()
    val entriesByDay = remember(entries) { entries.associateBy { it.epochDay } }
    val metrics = remember(habit, entriesByDay, today, isVacationMode, vacationStartEpochDay) {
        StreakCalculator.computeMetrics(
            habit = habit,
            entriesByDay = entriesByDay,
            today = today,
            isPaused = isVacationMode,
            pausedSinceEpochDay = vacationStartEpochDay
        )
    }
    val todayEntry = entriesByDay[todayEpoch]
    val isDoneToday = remember(habit, todayEntry, today) {
        ScheduleEvaluator.isDaySatisfied(habit, todayEntry, today)
    }

    val habitFocusSessions = remember(focusSessions, habit.id) {
        focusSessions.filter { it.habitId == habit.id }.sortedByDescending { it.endTimeMillis }
    }
    val recentEntries = remember(entries) {
        entries.sortedByDescending { it.epochDay }.take(20)
    }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showBackfillSheet by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var trendWindowDays by rememberSaveable { mutableIntStateOf(30) }

    val strengthHistory = remember(habit, entriesByDay, today, trendWindowDays, isVacationMode, vacationStartEpochDay) {
        HabitStrengthCalculator.computeStrengthHistory(
            habit = habit,
            entriesByDay = entriesByDay,
            asOfDate = today,
            windowDays = trendWindowDays,
            isPaused = isVacationMode,
            pausedSinceEpochDay = vacationStartEpochDay
        )
    }
    val weekdayStats = remember(habit, entriesByDay, today, locale) {
        computeWeekdayRhythmStats(habit, entriesByDay, today, locale)
    }

    val counterAlreadyDoneMsg = stringResource(
        R.string.detail_counter_already_done,
        (todayEntry?.value ?: 0.0).roundToInt(),
        habit.targetValue.coerceAtLeast(1.0).roundToInt()
    )

    Scaffold(
        containerColor = c.canvas,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar: Back | Icon + Title | Edit | Archive | Delete (all >= 48dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = c.inkPrimary
                        )
                    }
                    HabitIconView(
                        iconKey = habit.iconKey,
                        contentDescription = null,
                        tint = c.inkPrimary,
                        size = 20.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = habit.name,
                            color = c.inkPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = habit.effectivePrompt.ifBlank { localizedScheduleSummary(habit) },
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.common_edit),
                            tint = c.inkPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onArchiveHabit,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = TomoUiIcons.Archive),
                            contentDescription = stringResource(R.string.detail_archive),
                            tint = c.inkMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.common_delete),
                            tint = c.inkMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (habit.effectivePrompt.isNotBlank()) {
                    item(key = "prompt", contentType = "prompt") {
                        TomoCard(
                            recessed = true,
                            cornerRadius = 10.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = habit.effectivePrompt,
                                color = c.inkMuted,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                // Prominent Start Focus CTA + Log Now / Done Today
                item(key = "actions", contentType = "actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onStartFocus,
                            shape = CircleShape,
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.accent,
                                contentColor = c.onAccent
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
                            modifier = Modifier
                                .weight(1.35f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.detail_start_focus),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Surface(
                            onClick = {
                                when {
                                    // Wire Manual/Note habits directly to ManualLogDialog
                                    habit.logType == HabitLogType.MANUAL_NOTE && onLogManualEntry != null -> {
                                        showManualDialog = true
                                    }
                                    // Guard Counter habits from silently incrementing past target
                                    habit.logType == HabitLogType.COUNTER && isDoneToday -> {
                                        scope.launch {
                                            val res = snackbarHostState.showSnackbar(
                                                message = counterAlreadyDoneMsg,
                                                actionLabel = "+1",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                onQuickLog()
                                            }
                                        }
                                    }
                                    else -> onQuickLog()
                                }
                            },
                            shape = CircleShape,
                            color = if (isDoneToday) c.recessed else c.surface,
                            border = BorderStroke(1.dp, if (isDoneToday) c.accent else c.hairline),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                            modifier = Modifier
                                .weight(0.95f)
                                .heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isDoneToday) {
                                        stringResource(R.string.detail_done_today)
                                    } else {
                                        stringResource(R.string.detail_log_now)
                                    },
                                    color = if (isDoneToday) c.accent else c.inkPrimary,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                if (isDoneToday) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = c.accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Habit Strength + Trend Line Card
                item(key = "strength", contentType = "strength_card") {
                    val trendDesc = stringResource(R.string.detail_trend_desc)
                    TomoCard(
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.detail_strength_label).uppercase(),
                                        color = c.inkMuted,
                                        fontFamily = TomoMonoFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                        modifier = Modifier.semantics { heading() }
                                    )
                                    Text(
                                        text = "${metrics.strengthPercent}%",
                                        color = c.inkPrimary,
                                        fontFamily = TomoMonoFamily,
                                        fontSize = 32.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "${stringResource(R.string.detail_consistency_30d)}: ${metrics.consistency30dPercent}%",
                                    color = c.accent,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            // Monochrome segmented toggle: 1M | 3M | 1Y (>= 48dp height)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.detail_trend_title).uppercase(),
                                    color = c.inkMuted,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(c.recessed)
                                        .border(1.dp, c.hairline, RoundedCornerShape(8.dp))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    listOf(
                                        30 to stringResource(R.string.detail_trend_1m),
                                        90 to stringResource(R.string.detail_trend_3m),
                                        365 to stringResource(R.string.detail_trend_1y)
                                    ).forEach { (days, label) ->
                                        val selected = trendWindowDays == days
                                        Box(
                                            modifier = Modifier
                                                .heightIn(min = 36.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (selected) c.inkPrimary else Color.Transparent)
                                                .clickable { trendWindowDays = days }
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (selected) c.surface else c.inkMuted,
                                                fontFamily = TomoMonoFamily,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            EwmaStrengthTrendChart(
                                history = strengthHistory,
                                contentDesc = "$trendDesc (${metrics.strengthPercent}%)"
                            )

                            HorizontalDivider(thickness = 1.dp, color = c.hairline)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                MetricColumn(
                                    label = stringResource(R.string.detail_current_rhythm),
                                    value = stringResource(R.string.detail_days_unit, metrics.currentRhythmDays)
                                )
                                MetricColumn(
                                    label = stringResource(R.string.detail_best_rhythm),
                                    value = stringResource(R.string.detail_days_unit, metrics.bestRhythmDays)
                                )
                                MetricColumn(
                                    label = stringResource(R.string.detail_total_done),
                                    value = "${metrics.totalCompleted}"
                                )
                                MetricColumn(
                                    label = stringResource(R.string.detail_rest_days),
                                    value = "${metrics.restDaysCount}"
                                )
                            }
                        }
                    }
                }

                // Quick Backfill Strip (5 Recent Days, >= 48dp touch height)
                item(key = "quick_backfill", contentType = "quick_backfill") {
                    QuickBackfillStripCard(
                        habit = habit,
                        entriesByDay = entriesByDay,
                        today = today,
                        onToggleBackfillDay = onToggleBackfillDay
                    )
                }

                // 16-week (7 x 16) Monochrome + Vermilion Heatmap
                item(key = "heatmap", contentType = "heatmap") {
                    val heatmapDesc = stringResource(R.string.detail_heatmap_desc, metrics.strengthPercent)
                    TomoCard(
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.detail_heatmap_title).uppercase(),
                                    color = c.inkMuted,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp,
                                    modifier = Modifier.semantics { heading() }
                                )
                                // >= 48dp touch target + mirrored arrow icon
                                Surface(
                                    onClick = { showBackfillSheet = true },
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
                                            text = stringResource(R.string.detail_edit_older_days),
                                            color = c.inkPrimary,
                                            fontFamily = TomoMonoFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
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

                            Habit16WeekHeatmap(
                                habit = habit,
                                entriesByDay = entriesByDay,
                                today = today,
                                contentDesc = heatmapDesc
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${habitFocusSessions.size} ${stringResource(R.string.focus_title)}",
                                    color = c.inkMuted,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 10.sp
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    HeatmapLegendDot(color = c.recessed, label = stringResource(R.string.detail_legend_none), bordered = true)
                                    Spacer(Modifier.width(8.dp))
                                    HeatmapLegendDot(color = c.inkMuted.copy(alpha = 0.35f), label = stringResource(R.string.detail_legend_rest), bordered = false)
                                    Spacer(Modifier.width(8.dp))
                                    HeatmapLegendDot(color = c.accent.copy(alpha = 0.42f), label = stringResource(R.string.detail_legend_partial), bordered = false)
                                    Spacer(Modifier.width(8.dp))
                                    HeatmapLegendDot(color = c.accent, label = stringResource(R.string.detail_legend_done), bordered = false)
                                }
                            }
                        }
                    }
                }

                // Day-of-Week Rhythm Card
                item(key = "weekday_rhythm", contentType = "weekday_rhythm") {
                    DayOfWeekRhythmCard(stats = weekdayStats)
                }

                // Recent Logs
                item(key = "recent_header", contentType = "section_header") {
                    TomoSectionHeader(
                        title = stringResource(R.string.detail_recent_logs),
                        modifier = Modifier.semantics { heading() }
                    )
                }

                if (recentEntries.isEmpty() && habitFocusSessions.isEmpty()) {
                    item(key = "no_logs", contentType = "empty") {
                        TomoCard(
                            recessed = true,
                            cornerRadius = 10.dp,
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.detail_no_logs),
                                color = c.inkMuted,
                                fontSize = 13.sp
                            )
                        }
                    }
                } else {
                    items(
                        items = recentEntries,
                        key = { "entry_${it.epochDay}" },
                        contentType = { "entry_row" }
                    ) { entry ->
                        RecentEntryRow(habit = habit, entry = entry)
                    }

                    if (habitFocusSessions.isNotEmpty()) {
                        item(key = "focus_header", contentType = "section_header") {
                            Spacer(Modifier.height(4.dp))
                            TomoSectionHeader(
                                title = stringResource(R.string.detail_focus_history),
                                modifier = Modifier.semantics { heading() }
                            )
                        }
                        items(
                            items = habitFocusSessions.take(10),
                            key = { "focus_${it.id}_${it.startTimeMillis}" },
                            contentType = { "focus_row" }
                        ) { session ->
                            RecentFocusSessionRow(session = session)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = c.surface,
            titleContentColor = c.inkPrimary,
            textContentColor = c.inkMuted,
            title = {
                Text(
                    text = stringResource(R.string.detail_delete_title),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.detail_delete_body, habit.name),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.common_delete), color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.common_cancel), color = c.inkMuted)
                }
            }
        )
    }

    if (showBackfillSheet) {
        ZoomedBackfillBottomSheet(
            habit = habit,
            entriesByDay = entriesByDay,
            today = today,
            onSetStatus = onSetBackfillStatus,
            onDismiss = { showBackfillSheet = false }
        )
    }

    if (showManualDialog && onLogManualEntry != null) {
        ManualLogDialog(
            habit = habit,
            existingEntry = todayEntry,
            onDismiss = { showManualDialog = false },
            onSave = { value, note ->
                onLogManualEntry(value, note, todayEpoch)
                showManualDialog = false
            }
        )
    }
}

@Composable
private fun EwmaStrengthTrendChart(
    history: List<Float>,
    contentDesc: String
) {
    val c = TomoThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(108.dp)
            .semantics { contentDescription = contentDesc },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            listOf("100%", "50%", "0%").forEach { label ->
                Text(
                    text = label,
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 9.sp
                )
            }
        }

        // Cached Canvas Path via drawWithCache for smooth 60/120Hz scrolling
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 6.dp)
                .drawWithCache {
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f)
                    val hairlineStroke = 1.dp.toPx()
                    val strokeWidth = 2.dp.toPx()
                    val dotRadius = 3.5.dp.toPx()
                    val strokeStyle = Stroke(
                        width = strokeWidth,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    val cachedPath = Path()
                    var lastY = size.height
                    if (history.size > 1) {
                        val stepX = size.width / (history.size - 1).toFloat()
                        history.forEachIndexed { index, raw ->
                            val x = index * stepX
                            val y = size.height * (1f - raw.coerceIn(0f, 1f))
                            if (index == 0) cachedPath.moveTo(x, y) else cachedPath.lineTo(x, y)
                            lastY = y
                        }
                    } else if (history.size == 1) {
                        lastY = size.height * (1f - history[0].coerceIn(0f, 1f))
                    }

                    onDrawBehind {
                        val yLevels = listOf(0f, size.height / 2f, size.height)
                        yLevels.forEach { y ->
                            drawLine(
                                color = c.hairline,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = hairlineStroke,
                                pathEffect = dashEffect
                            )
                        }
                        if (history.size == 1) {
                            drawLine(
                                color = c.accent,
                                start = Offset(0f, lastY),
                                end = Offset(size.width, lastY),
                                strokeWidth = strokeWidth,
                                cap = StrokeCap.Round
                            )
                            drawCircle(
                                color = c.accent,
                                radius = dotRadius,
                                center = Offset(size.width, lastY)
                            )
                        } else if (history.size > 1) {
                            drawPath(
                                path = cachedPath,
                                color = c.accent,
                                style = strokeStyle
                            )
                            drawCircle(
                                color = c.accent,
                                radius = dotRadius,
                                center = Offset(size.width, lastY)
                            )
                        }
                    }
                }
        )
    }
}

@Composable
private fun QuickBackfillStripCard(
    habit: Habit,
    entriesByDay: Map<Long, HabitEntry>,
    today: LocalDate,
    onToggleBackfillDay: (Long) -> Unit
) {
    val c = TomoThemeTokens.colors
    val locale = Locale.getDefault()
    TomoCard(
        cornerRadius = 12.dp,
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.detail_quick_log_5d).uppercase(),
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = stringResource(R.string.detail_tap_to_toggle),
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 10.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (offset in 4 downTo 0) {
                    val date = today.minusDays(offset.toLong())
                    val epochDay = date.toEpochDay()
                    val entry = entriesByDay[epochDay]
                    val satisfied = ScheduleEvaluator.isDaySatisfied(habit, entry, date)
                    val skipped = entry?.status == EntryStatus.SKIPPED
                    val partial = !satisfied && !skipped &&
                        (entry?.status == EntryStatus.PARTIAL || (entry != null && entry.value > 0.0))
                    val isToday = date == today

                    val bg = when {
                        satisfied -> c.accent
                        skipped -> c.recessed
                        partial -> c.accent.copy(alpha = 0.14f)
                        else -> c.surface
                    }
                    val borderColor = when {
                        satisfied -> c.accent
                        partial -> c.accent.copy(alpha = 0.5f)
                        isToday -> c.inkPrimary
                        else -> c.hairline
                    }
                    val fg = when {
                        satisfied -> c.onAccent
                        skipped -> c.inkMuted
                        partial -> c.accent
                        else -> c.inkPrimary
                    }

                    val shortDay = remember(date, locale) {
                        date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                    }

                    Surface(
                        onClick = { onToggleBackfillDay(epochDay) },
                        shape = RoundedCornerShape(10.dp),
                        color = bg,
                        border = BorderStroke(if (isToday && !satisfied) 1.5.dp else 1.dp, borderColor),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 58.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = shortDay,
                                color = if (satisfied) c.onAccent else c.inkMuted,
                                fontFamily = TomoMonoFamily,
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                            Text(
                                text = date.dayOfMonth.toString(),
                                color = fg,
                                fontFamily = TomoMonoFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            when {
                                satisfied -> Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = stringResource(R.string.detail_status_done),
                                    tint = c.onAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                skipped -> Text(
                                    text = stringResource(R.string.detail_legend_rest),
                                    color = c.inkMuted,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 9.sp,
                                    maxLines = 1
                                )
                                partial -> Text(
                                    text = stringResource(R.string.detail_legend_partial),
                                    color = c.accent,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 9.sp,
                                    maxLines = 1
                                )
                                else -> Text(
                                    text = "—",
                                    color = c.inkMuted,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class WeekdayRhythmStat(
    val dayOfWeek: DayOfWeek,
    val letter: String,
    val shortName: String,
    val done: Int,
    val total: Int,
    val percent: Int
)

private fun computeWeekdayRhythmStats(
    habit: Habit,
    entriesByDay: Map<Long, HabitEntry>,
    today: LocalDate,
    locale: Locale
): List<WeekdayRhythmStat> {
    val endEpoch = today.toEpochDay()
    val effectiveCreated = ScheduleEvaluator.effectiveCreatedEpochDay(habit, entriesByDay)
    val startEpoch = maxOf(
        effectiveCreated,
        today.minusDays(364).toEpochDay()
    )
    val doneCounts = IntArray(7)
    val totalCounts = IntArray(7)

    if (startEpoch <= endEpoch) {
        var day = startEpoch
        while (day <= endEpoch) {
            val date = LocalDate.ofEpochDay(day)
            val entry = entriesByDay[day]
            if (entry?.status != EntryStatus.SKIPPED) {
                if (ScheduleEvaluator.isDueOn(habit, date, effectiveCreated) || entry != null) {
                    val idx = date.dayOfWeek.value - 1
                    totalCounts[idx]++
                    if (ScheduleEvaluator.isDaySatisfied(habit, entry, date)) {
                        doneCounts[idx]++
                    }
                }
            }
            day++
        }
    }

    return DayOfWeek.entries.mapIndexed { idx, dow ->
        val total = totalCounts[idx]
        val done = doneCounts[idx]
        val pct = if (total > 0) ((done * 100.0) / total.toDouble()).roundToInt().coerceIn(0, 100) else 0
        WeekdayRhythmStat(
            dayOfWeek = dow,
            letter = dow.getDisplayName(TextStyle.NARROW, locale),
            shortName = dow.getDisplayName(TextStyle.SHORT, locale),
            done = done,
            total = total,
            percent = pct
        )
    }
}

@Composable
private fun DayOfWeekRhythmCard(stats: List<WeekdayRhythmStat>) {
    val c = TomoThemeTokens.colors
    val activeStats = stats.filter { it.total > 0 }
    val best = activeStats.maxByOrNull { it.percent }
    val weakest = activeStats.minByOrNull { it.percent }
    val subtitle = if (best != null && weakest != null) {
        stringResource(R.string.detail_weekday_summary, best.shortName, best.percent, weakest.shortName, weakest.percent)
    } else {
        "—"
    }

    TomoCard(
        cornerRadius = 12.dp,
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.detail_weekday_title).uppercase(),
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = subtitle,
                    color = c.inkPrimary,
                    fontFamily = TomoMonoFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                stats.forEach { stat ->
                    val isBest = best != null && stat.dayOfWeek == best.dayOfWeek && stat.percent > 0
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${stat.percent}%",
                            color = if (isBest) c.inkPrimary else c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 9.sp,
                            fontWeight = if (isBest) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .height(68.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(c.recessed)
                                .border(1.dp, c.hairline, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (stat.percent > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight((stat.percent / 100f).coerceIn(0.06f, 1f))
                                        .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                                        .background(
                                            if (isBest) c.inkPrimary else c.inkPrimary.copy(alpha = 0.58f)
                                        )
                                )
                            }
                        }
                        Text(
                            text = stat.letter,
                            color = if (isBest) c.inkPrimary else c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZoomedBackfillBottomSheet(
    habit: Habit,
    entriesByDay: Map<Long, HabitEntry>,
    today: LocalDate,
    onSetStatus: (epochDay: Long, status: EntryStatus) -> Unit,
    onDismiss: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val locale = Locale.getDefault()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateFmt = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val days = remember(today) {
        (0L until 28L).map { today.minusDays(it) }
    }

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
        ) {
            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.detail_backfill_title),
                        color = c.inkPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = stringResource(R.string.detail_backfill_subtitle),
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.common_close),
                        tint = c.inkPrimary
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = days,
                    key = { it.toEpochDay() },
                    contentType = { "backfill_day" }
                ) { date ->
                    val epochDay = date.toEpochDay()
                    val entry = entriesByDay[epochDay]
                    val isDone = ScheduleEvaluator.isDaySatisfied(habit, entry, date)
                    val isSkipped = entry?.status == EntryStatus.SKIPPED
                    val isCleared = !isDone && !isSkipped && entry == null

                    TomoCard(
                        recessed = true,
                        cornerRadius = 10.dp,
                        contentPadding = PaddingValues(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (date == today) {
                                        "${stringResource(R.string.today_title)} · ${date.format(dateFmt)}"
                                    } else {
                                        date.format(dateFmt)
                                    },
                                    color = c.inkPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when {
                                        isDone -> stringResource(R.string.detail_status_done)
                                        isSkipped -> stringResource(R.string.detail_status_rest)
                                        entry != null && entry.status == EntryStatus.PARTIAL -> stringResource(R.string.detail_legend_partial)
                                        else -> "—"
                                    },
                                    color = if (isDone) c.accent else c.inkMuted,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BackfillActionButton(
                                    label = stringResource(R.string.detail_status_done),
                                    selected = isDone,
                                    selectedBg = c.accent,
                                    selectedFg = c.onAccent,
                                    onClick = { onSetStatus(epochDay, EntryStatus.DONE) },
                                    modifier = Modifier.weight(1f)
                                )
                                BackfillActionButton(
                                    label = stringResource(R.string.detail_status_rest),
                                    selected = isSkipped,
                                    selectedBg = c.inkPrimary,
                                    selectedFg = c.surface,
                                    onClick = { onSetStatus(epochDay, EntryStatus.SKIPPED) },
                                    modifier = Modifier.weight(1f)
                                )
                                BackfillActionButton(
                                    label = stringResource(R.string.detail_status_clear),
                                    selected = isCleared,
                                    selectedBg = c.surface,
                                    selectedFg = c.inkMuted,
                                    onClick = { onSetStatus(epochDay, EntryStatus.MISSED) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackfillActionButton(
    label: String,
    selected: Boolean,
    selectedBg: Color,
    selectedFg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = TomoThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) selectedBg else c.surface,
        border = BorderStroke(1.dp, if (selected) selectedBg else c.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (selected) selectedFg else c.inkPrimary,
                fontFamily = TomoMonoFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MetricColumn(label: String, value: String) {
    val c = TomoThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            color = c.inkPrimary,
            fontFamily = TomoMonoFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            color = c.inkMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun Habit16WeekHeatmap(
    habit: Habit,
    entriesByDay: Map<Long, HabitEntry>,
    today: LocalDate,
    contentDesc: String
) {
    val c = TomoThemeTokens.colors
    val locale = Locale.getDefault()
    val currentWeekMonday = remember(today) {
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val startMonday = remember(currentWeekMonday) {
        currentWeekMonday.minusWeeks(15)
    }
    val dayLabels = remember(locale) {
        DayOfWeek.entries.map { it.getDisplayName(TextStyle.NARROW, locale) }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = contentDesc },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(14.dp)
        ) {
            dayLabels.forEach { d ->
                Box(
                    modifier = Modifier.height(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = d,
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 9.sp
                    )
                }
            }
        }

        for (week in 0 until 16) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (dow in 0 until 7) {
                    val cellDate = startMonday.plusWeeks(week.toLong()).plusDays(dow.toLong())
                    val isFuture = cellDate.isAfter(today)
                    val entry = entriesByDay[cellDate.toEpochDay()]
                    val satisfied = !isFuture && ScheduleEvaluator.isDaySatisfied(habit, entry, cellDate)
                    val cellColor = when {
                        isFuture -> Color.Transparent
                        satisfied -> c.accent
                        entry?.status == EntryStatus.SKIPPED -> c.inkMuted.copy(alpha = 0.35f)
                        entry?.status == EntryStatus.PARTIAL || (entry != null && entry.value > 0.0) -> c.accent.copy(alpha = 0.42f)
                        else -> c.recessed
                    }
                    val borderColor = when {
                        isFuture -> c.hairline.copy(alpha = 0.4f)
                        cellDate == today -> c.inkPrimary
                        satisfied -> c.accent
                        else -> c.hairline
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(3.dp))
                            .background(cellColor)
                            .border(
                                width = if (cellDate == today) 1.dp else 0.5.dp,
                                color = borderColor,
                                shape = RoundedCornerShape(3.dp)
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun HeatmapLegendDot(
    color: Color,
    label: String,
    bordered: Boolean
) {
    val c = TomoThemeTokens.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
                .then(
                    if (bordered) Modifier.border(0.5.dp, c.hairline, RoundedCornerShape(2.dp))
                    else Modifier
                )
        )
        Text(
            text = label,
            color = c.inkMuted,
            fontFamily = TomoMonoFamily,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun RecentEntryRow(habit: Habit, entry: HabitEntry) {
    val c = TomoThemeTokens.colors
    val locale = Locale.getDefault()
    val date = remember(entry.epochDay) { LocalDate.ofEpochDay(entry.epochDay) }
    val fmt = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val statusText = when (entry.status) {
        EntryStatus.DONE -> stringResource(R.string.detail_status_done)
        EntryStatus.PARTIAL -> stringResource(R.string.detail_legend_partial)
        EntryStatus.SKIPPED -> stringResource(R.string.detail_status_rest)
        EntryStatus.MISSED -> stringResource(R.string.detail_legend_none)
    }
    val valueText = if (entry.value > 0.0 && habit.targetValue > 1.0) {
        val v = if (entry.value % 1.0 == 0.0) entry.value.roundToInt().toString() else entry.value.toString()
        val unitSuffix = if (habit.unit.isNotBlank()) " ${habit.unit}" else ""
        "$v$unitSuffix"
    } else {
        ""
    }

    TomoCard(
        cornerRadius = 10.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = date.format(fmt),
                    color = c.inkPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                if (entry.note.isNotBlank() || valueText.isNotBlank()) {
                    Text(
                        text = listOf(valueText, entry.note).filter { it.isNotBlank() }.joinToString(" · "),
                        color = c.inkMuted,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = if (entry.status == EntryStatus.DONE) c.accent.copy(alpha = 0.14f) else c.recessed,
                border = BorderStroke(
                    1.dp,
                    if (entry.status == EntryStatus.DONE) c.accent.copy(alpha = 0.4f) else c.hairline
                ),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp
            ) {
                Text(
                    text = statusText,
                    color = if (entry.status == EntryStatus.DONE) c.accent else c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun RecentFocusSessionRow(session: FocusSession) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val dateFmt = remember(locale) { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale) }
    val timeLabel = remember(session.endTimeMillis, dateFmt) {
        Instant.ofEpochMilli(session.endTimeMillis)
            .atZone(ZoneId.systemDefault())
            .format(dateFmt)
    }
    val modeLabel = if (session.mode.name == "POMODORO") {
        stringResource(R.string.focus_mode_pomodoro)
    } else {
        stringResource(R.string.focus_mode_stopwatch)
    }
    val durLabel = FocusTimerService.formatDurationLocalized(context, session.durationMinutes)

    TomoCard(
        recessed = true,
        cornerRadius = 10.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "$modeLabel · $durLabel",
                    color = c.inkPrimary,
                    fontFamily = TomoMonoFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = timeLabel,
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp
                )
            }
            if (session.autoLoggedHabit) {
                Text(
                    text = stringResource(R.string.detail_auto_logged),
                    color = c.accent,
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
