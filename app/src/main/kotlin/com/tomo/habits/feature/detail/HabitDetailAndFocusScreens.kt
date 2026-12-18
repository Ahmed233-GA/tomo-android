package com.tomo.habits.feature.detail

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.FocusMode
import com.tomo.habits.core.domain.FocusSession
import com.tomo.habits.core.domain.FreeGapWindow
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitEntry
import com.tomo.habits.core.domain.HabitStrengthCalculator
import com.tomo.habits.core.domain.ScheduleEvaluator
import com.tomo.habits.core.domain.StreakCalculator
import com.tomo.habits.core.ui.components.HabitIconView
import com.tomo.habits.core.ui.components.TomoCard
import com.tomo.habits.core.ui.components.TomoSectionHeader
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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
    onSetBackfillStatus: (epochDay: Long, status: EntryStatus) -> Unit = { _, _ -> }
) {
    val c = TomoThemeTokens.colors
    val today = remember { LocalDate.now() }
    val entriesByDay = remember(entries) { entries.associateBy { it.epochDay } }
    val metrics = remember(habit, entriesByDay, today) {
        StreakCalculator.computeMetrics(habit, entriesByDay, today)
    }
    val todayEntry = entriesByDay[today.toEpochDay()]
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
    var trendWindowDays by rememberSaveable { mutableIntStateOf(30) }

    val strengthHistory = remember(habit, entriesByDay, today, trendWindowDays) {
        HabitStrengthCalculator.computeStrengthHistory(
            habit = habit,
            entriesByDay = entriesByDay,
            asOfDate = today,
            windowDays = trendWindowDays
        )
    }
    val weekdayStats = remember(habit, entriesByDay, today) {
        computeWeekdayRhythmStats(habit, entriesByDay, today)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top bar: Back | Icon + Title | Edit | Archive | Delete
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
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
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
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = habit.question.ifBlank { ScheduleEvaluator.scheduleSummary(habit) },
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit habit",
                        tint = c.inkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onArchiveHabit) {
                    Icon(
                        imageVector = Icons.Outlined.Archive,
                        contentDescription = "Archive habit",
                        tint = c.inkMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete habit",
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
            if (habit.personalCue.isNotBlank()) {
                item(key = "cue") {
                    TomoCard(
                        recessed = true,
                        cornerRadius = 10.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Cue · ${habit.personalCue}",
                            color = c.inkMuted,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            // Prominent Start Focus Session -> CTA + Log Now ✓
            item(key = "actions") {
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
                            .height(48.dp)
                    ) {
                        Text(
                            text = "Start Focus Session →",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Surface(
                        onClick = onQuickLog,
                        shape = CircleShape,
                        color = if (isDoneToday) c.recessed else c.surface,
                        border = BorderStroke(1.dp, if (isDoneToday) c.accent else c.hairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .weight(0.95f)
                            .height(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (isDoneToday) "Done Today ✓" else "Log Now ✓",
                                color = if (isDoneToday) c.accent else c.inkPrimary,
                                fontFamily = TomoMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // EWMA Habit Strength + Trend Line Card
            item(key = "strength") {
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
                                    text = "HABIT STRENGTH (EWMA)",
                                    color = c.inkMuted,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp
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
                                text = "30d: ${metrics.consistency30dPercent}%",
                                color = c.accent,
                                fontFamily = TomoMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Monochrome segmented toggle: 1M (30d) | 3M (90d) | 1Y (365d)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "STRENGTH TREND",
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
                                    30 to "1M",
                                    90 to "3M",
                                    365 to "1Y"
                                ).forEach { (days, label) ->
                                    val selected = trendWindowDays == days
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (selected) c.inkPrimary else Color.Transparent)
                                            .clickable { trendWindowDays = days }
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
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

                        EwmaStrengthTrendChart(history = strengthHistory)

                        HorizontalDivider(thickness = 1.dp, color = c.hairline)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricColumn(
                                label = "Current Rhythm",
                                value = "${metrics.currentRhythmDays}d"
                            )
                            MetricColumn(
                                label = "Best Rhythm",
                                value = "${metrics.bestRhythmDays}d"
                            )
                            MetricColumn(
                                label = "Completed",
                                value = "${metrics.totalCompleted}"
                            )
                            MetricColumn(
                                label = "Rest Days",
                                value = "${metrics.restDaysCount}"
                            )
                        }
                    }
                }
            }

            // Quick Backfill Strip (5 Recent Days, >= 48dp touch height)
            item(key = "quick_backfill") {
                QuickBackfillStripCard(
                    habit = habit,
                    entriesByDay = entriesByDay,
                    today = today,
                    onToggleBackfillDay = onToggleBackfillDay
                )
            }

            // 16-week (7 x 16) Monochrome + Vermilion Heatmap
            item(key = "heatmap") {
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
                                text = "16-WEEK CONSISTENCY",
                                color = c.inkMuted,
                                fontFamily = TomoMonoFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.8.sp
                            )
                            Surface(
                                onClick = { showBackfillSheet = true },
                                shape = CircleShape,
                                color = c.recessed,
                                border = BorderStroke(1.dp, c.hairline),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp
                            ) {
                                Text(
                                    text = "Edit older days →",
                                    color = c.inkPrimary,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Habit16WeekHeatmap(
                            habit = habit,
                            entriesByDay = entriesByDay,
                            today = today
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${habitFocusSessions.size} focus",
                                color = c.inkMuted,
                                fontFamily = TomoMonoFamily,
                                fontSize = 10.sp
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HeatmapLegendDot(color = c.recessed, label = "None", bordered = true)
                                Spacer(Modifier.width(8.dp))
                                HeatmapLegendDot(color = c.inkMuted.copy(alpha = 0.35f), label = "Rest", bordered = false)
                                Spacer(Modifier.width(8.dp))
                                HeatmapLegendDot(color = c.accent.copy(alpha = 0.42f), label = "Partial", bordered = false)
                                Spacer(Modifier.width(8.dp))
                                HeatmapLegendDot(color = c.accent, label = "Done", bordered = false)
                            }
                        }
                    }
                }
            }

            // Day-of-Week Rhythm Card
            item(key = "weekday_rhythm") {
                DayOfWeekRhythmCard(stats = weekdayStats)
            }

            // Recent Logs
            item(key = "recent_header") {
                TomoSectionHeader(title = "Recent Logs")
            }

            if (recentEntries.isEmpty() && habitFocusSessions.isEmpty()) {
                item(key = "no_logs") {
                    TomoCard(
                        recessed = true,
                        cornerRadius = 10.dp,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No logs recorded yet. Tap Log Now or Start Focus Session above.",
                            color = c.inkMuted,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                items(
                    items = recentEntries,
                    key = { "entry_${it.epochDay}" }
                ) { entry ->
                    RecentEntryRow(habit = habit, entry = entry)
                }

                if (habitFocusSessions.isNotEmpty()) {
                    item(key = "focus_header") {
                        Spacer(Modifier.height(4.dp))
                        TomoSectionHeader(title = "Focus Sessions")
                    }
                    items(
                        items = habitFocusSessions.take(10),
                        key = { "focus_${it.id}_${it.startTimeMillis}" }
                    ) { session ->
                        RecentFocusSessionRow(session = session)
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
                    text = "Delete \"${habit.name}\"?",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = "This removes the habit, its reminders, and check-in history from this device.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    }
                ) {
                    Text("Delete", color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = c.inkMuted)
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
}

@Composable
private fun EwmaStrengthTrendChart(history: List<Float>) {
    val c = TomoThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(108.dp),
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

        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 6.dp)
        ) {
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f)
            val hairlineStroke = 1.dp.toPx()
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

            if (history.isNotEmpty()) {
                val strokeWidth = 2.dp.toPx()
                if (history.size == 1) {
                    val y = size.height * (1f - history[0].coerceIn(0f, 1f))
                    drawLine(
                        color = c.accent,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = c.accent,
                        radius = 3.5.dp.toPx(),
                        center = Offset(size.width, y)
                    )
                } else {
                    val path = Path()
                    val stepX = size.width / (history.size - 1).toFloat()
                    var lastY = size.height
                    history.forEachIndexed { index, raw ->
                        val x = index * stepX
                        val y = size.height * (1f - raw.coerceIn(0f, 1f))
                        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        lastY = y
                    }
                    drawPath(
                        path = path,
                        color = c.accent,
                        style = Stroke(
                            width = strokeWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    drawCircle(
                        color = c.accent,
                        radius = 3.5.dp.toPx(),
                        center = Offset(size.width, lastY)
                    )
                }
            }
        }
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
                    text = "QUICK LOG · LAST 5 DAYS",
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = "Tap to toggle",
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
                                text = shortDayName(date.dayOfWeek),
                                color = if (satisfied) c.onAccent.copy(alpha = 0.85f) else c.inkMuted,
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
                                    contentDescription = "Done",
                                    tint = c.onAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                skipped -> Text(
                                    text = "REST",
                                    color = c.inkMuted,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 9.sp,
                                    maxLines = 1
                                )
                                partial -> Text(
                                    text = "PART",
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
    today: LocalDate
): List<WeekdayRhythmStat> {
    val endEpoch = today.toEpochDay()
    val startEpoch = maxOf(
        habit.createdDateEpochDay,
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
                if (ScheduleEvaluator.isDueOn(habit, date) || entry != null) {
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

    val letters = listOf("M", "T", "W", "T", "F", "S", "S")
    return DayOfWeek.entries.mapIndexed { idx, dow ->
        val total = totalCounts[idx]
        val done = doneCounts[idx]
        val pct = if (total > 0) ((done * 100.0) / total.toDouble()).roundToInt().coerceIn(0, 100) else 0
        WeekdayRhythmStat(
            dayOfWeek = dow,
            letter = letters[idx],
            shortName = shortDayName(dow),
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
        "Best ${best.shortName} ${best.percent}% · Weakest ${weakest.shortName} ${weakest.percent}%"
    } else {
        "Best — 0% · Weakest — 0%"
    }

    TomoCard(
        cornerRadius = 12.dp,
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "DAY-OF-WEEK RHYTHM",
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d") }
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
                        text = "Edit Last 28 Days",
                        color = c.inkPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = habit.name,
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close",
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
                    key = { it.toEpochDay() }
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
                                    text = if (date == today) "Today · ${date.format(dateFmt)}" else date.format(dateFmt),
                                    color = c.inkPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when {
                                        isDone -> "Done"
                                        isSkipped -> "Rest Day"
                                        entry != null && entry.status == EntryStatus.PARTIAL -> "Partial"
                                        else -> "Unlogged"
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
                                    label = "Done",
                                    selected = isDone,
                                    selectedBg = c.accent,
                                    selectedFg = c.onAccent,
                                    onClick = { onSetStatus(epochDay, EntryStatus.DONE) },
                                    modifier = Modifier.weight(1f)
                                )
                                BackfillActionButton(
                                    label = "Skip",
                                    selected = isSkipped,
                                    selectedBg = c.inkPrimary,
                                    selectedFg = c.surface,
                                    onClick = { onSetStatus(epochDay, EntryStatus.SKIPPED) },
                                    modifier = Modifier.weight(1f)
                                )
                                BackfillActionButton(
                                    label = "Clear",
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

private fun shortDayName(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
    DayOfWeek.MONDAY -> "Mon"
    DayOfWeek.TUESDAY -> "Tue"
    DayOfWeek.WEDNESDAY -> "Wed"
    DayOfWeek.THURSDAY -> "Thu"
    DayOfWeek.FRIDAY -> "Fri"
    DayOfWeek.SATURDAY -> "Sat"
    DayOfWeek.SUNDAY -> "Sun"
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
    today: LocalDate
) {
    val c = TomoThemeTokens.colors
    val currentWeekMonday = remember(today) {
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val startMonday = remember(currentWeekMonday) {
        currentWeekMonday.minusWeeks(15)
    }
    val dayLabels = remember { listOf("M", "T", "W", "T", "F", "S", "S") }

    Row(
        modifier = Modifier.fillMaxWidth(),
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
    val date = remember(entry.epochDay) { LocalDate.ofEpochDay(entry.epochDay) }
    val fmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d") }
    val statusText = when (entry.status) {
        EntryStatus.DONE -> "Done"
        EntryStatus.PARTIAL -> "Partial"
        EntryStatus.SKIPPED -> "Rest Day"
        EntryStatus.MISSED -> "Missed"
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
    val dateFmt = remember { DateTimeFormatter.ofPattern("MMM d · HH:mm") }
    val timeLabel = remember(session.endTimeMillis) {
        Instant.ofEpochMilli(session.endTimeMillis)
            .atZone(ZoneId.systemDefault())
            .format(dateFmt)
    }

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
                    text = "${session.mode.name.lowercase().replaceFirstChar { it.uppercase() }} · ${session.durationMinutes}m",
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
                    text = "Auto-logged ✓",
                    color = c.accent,
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun FocusSessionScreen(
    habit: Habit,
    freeGap: FreeGapWindow?,
    onBack: () -> Unit,
    onCompleteSession: (FocusSession) -> Unit,
    initialMinutes: Int = 25
) {
    val c = TomoThemeTokens.colors
    var mode by rememberSaveable { mutableStateOf(FocusMode.POMODORO) }
    var targetMinutes by rememberSaveable { mutableIntStateOf(initialMinutes.coerceIn(1, 180)) }
    var elapsedSeconds by rememberSaveable { mutableIntStateOf(0) }
    var isRunning by rememberSaveable { mutableStateOf(false) }
    var sessionStartMillis by rememberSaveable { mutableLongStateOf(0L) }
    var completedDispatched by rememberSaveable { mutableStateOf(false) }

    val targetSeconds = targetMinutes * 60

    fun finishAndLog() {
        if (completedDispatched) return
        completedDispatched = true
        isRunning = false
        val endMillis = System.currentTimeMillis()
        val startMillis = if (sessionStartMillis > 0L) sessionStartMillis else endMillis - (elapsedSeconds * 1000L)
        val loggedMinutes = when (mode) {
            FocusMode.POMODORO -> {
                val mins = (elapsedSeconds / 60.0).roundToInt()
                if (elapsedSeconds >= targetSeconds) targetMinutes else mins.coerceAtLeast(1)
            }
            FocusMode.STOPWATCH -> (elapsedSeconds / 60.0).roundToInt().coerceAtLeast(1)
        }
        onCompleteSession(
            FocusSession(
                habitId = habit.id,
                habitName = habit.name,
                mode = mode,
                startTimeMillis = startMillis,
                endTimeMillis = endMillis,
                durationMinutes = loggedMinutes,
                autoLoggedHabit = true,
                note = "Focus session (${loggedMinutes}m)"
            )
        )
    }

    LaunchedEffect(isRunning, mode, targetSeconds) {
        while (isRunning) {
            delay(1000L)
            elapsedSeconds++
            if (mode == FocusMode.POMODORO && elapsedSeconds >= targetSeconds) {
                finishAndLog()
            }
        }
    }

    val remainingSeconds = (targetSeconds - elapsedSeconds).coerceAtLeast(0)
    val displaySeconds = if (mode == FocusMode.POMODORO) remainingSeconds else elapsedSeconds
    val displayMinutes = displaySeconds / 60
    val displaySecRemainder = displaySeconds % 60
    val timeText = "%02d:%02d".format(displayMinutes, displaySecRemainder)

    val progressFraction = when (mode) {
        FocusMode.POMODORO -> {
            if (targetSeconds <= 0) 0f
            else (elapsedSeconds.toFloat() / targetSeconds.toFloat()).coerceIn(0f, 1f)
        }
        FocusMode.STOPWATCH -> ((elapsedSeconds % 3600) / 3600f).coerceIn(0f, 1f)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Top header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = c.inkPrimary
                    )
                }
                HabitIconView(
                    iconKey = habit.iconKey,
                    contentDescription = null,
                    tint = c.inkPrimary,
                    size = 18.dp
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = habit.name,
                    color = c.inkPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (freeGap != null && freeGap.durationMinutes >= 10) {
                Surface(
                    shape = CircleShape,
                    color = c.recessed,
                    border = BorderStroke(1.dp, c.hairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp
                ) {
                    Text(
                        text = "${freeGap.durationMinutes}m gap",
                        color = c.accent,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Pomodoro | Stopwatch segmented switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(c.recessed)
                .border(1.dp, c.hairline, RoundedCornerShape(10.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(FocusMode.POMODORO to "Pomodoro", FocusMode.STOPWATCH to "Stopwatch").forEach { (m, label) ->
                val selected = mode == m
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) c.surface else Color.Transparent)
                        .border(
                            width = if (selected) 1.dp else 0.dp,
                            color = if (selected) c.hairline else Color.Transparent,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            if (mode != m) {
                                mode = m
                                isRunning = false
                                elapsedSeconds = 0
                                sessionStartMillis = 0L
                                completedDispatched = false
                            }
                        }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) c.inkPrimary else c.inkMuted,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        // Braun-inspired Circular Timer Dial (60 ticks + Vermilion arc + JetBrains Mono countdown)
        Box(
            modifier = Modifier.size(264.dp),
            contentAlignment = Alignment.Center
        ) {
            val tickMuted = c.hairline
            val tickActive = c.inkMuted
            val ringTrack = c.recessed
            val accentColor = c.accent
            val surfaceBg = c.surface

            Canvas(modifier = Modifier.fillMaxSize()) {
                val diameter = size.minDimension
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = diameter / 2f - 8.dp.toPx()

                // Inner calm dial plate
                drawCircle(
                    color = surfaceBg,
                    radius = outerRadius - 14.dp.toPx(),
                    center = center
                )
                drawCircle(
                    color = tickMuted,
                    radius = outerRadius - 14.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )

                // 60 industrial dial ticks
                for (i in 0 until 60) {
                    val angleRad = ((i * 6.0) - 90.0) * PI / 180.0
                    val isCardinal = i % 5 == 0
                    val tickInner = outerRadius - (if (isCardinal) 11.dp.toPx() else 6.dp.toPx())
                    val tickOuter = outerRadius
                    val start = Offset(
                        x = center.x + (tickInner * cos(angleRad)).toFloat(),
                        y = center.y + (tickInner * sin(angleRad)).toFloat()
                    )
                    val end = Offset(
                        x = center.x + (tickOuter * cos(angleRad)).toFloat(),
                        y = center.y + (tickOuter * sin(angleRad)).toFloat()
                    )
                    drawLine(
                        color = if (isCardinal) tickActive else tickMuted,
                        start = start,
                        end = end,
                        strokeWidth = if (isCardinal) 1.75.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Butt
                    )
                }

                // Arc track
                val arcRadius = outerRadius - 22.dp.toPx()
                val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
                val strokeWidth = 5.dp.toPx()

                drawArc(
                    color = ringTrack,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )

                if (progressFraction > 0f) {
                    drawArc(
                        color = accentColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progressFraction,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (mode == FocusMode.POMODORO) "POMODORO" else "STOPWATCH",
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.2.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = timeText,
                    color = c.inkPrimary,
                    fontFamily = TomoMonoFamily,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Auto-logs ${habit.name}",
                    color = c.inkMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 15m / 25m / 45m / 60m Presets
        if (mode == FocusMode.POMODORO) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(15, 25, 45, 60).forEach { mins ->
                    val selected = targetMinutes == mins
                    Surface(
                        onClick = {
                            targetMinutes = mins
                            isRunning = false
                            elapsedSeconds = 0
                            sessionStartMillis = 0L
                            completedDispatched = false
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) c.inkPrimary else c.surface,
                        border = BorderStroke(1.dp, if (selected) c.inkPrimary else c.hairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${mins}m",
                                color = if (selected) c.surface else c.inkPrimary,
                                fontFamily = TomoMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Controls: Reset | Start/Pause | Finish & Log ✓
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = {
                    isRunning = false
                    elapsedSeconds = 0
                    sessionStartMillis = 0L
                    completedDispatched = false
                },
                shape = CircleShape,
                color = c.surface,
                border = BorderStroke(1.dp, c.hairline),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier.size(50.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Reset",
                        tint = c.inkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Button(
                onClick = {
                    if (!isRunning && sessionStartMillis == 0L) {
                        sessionStartMillis = System.currentTimeMillis()
                    }
                    isRunning = !isRunning
                },
                shape = CircleShape,
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.accent,
                    contentColor = c.onAccent
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isRunning) "Pause" else if (elapsedSeconds > 0) "Resume" else "Start",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Surface(
                onClick = { finishAndLog() },
                shape = CircleShape,
                color = c.surface,
                border = BorderStroke(1.dp, c.accent),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Finish & Log",
                        color = c.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
