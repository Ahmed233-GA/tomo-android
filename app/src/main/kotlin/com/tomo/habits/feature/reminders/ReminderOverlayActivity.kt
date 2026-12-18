package com.tomo.habits.feature.reminders

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.tomo.habits.MainActivity
import com.tomo.habits.TomoApplication
import com.tomo.habits.core.domain.AppSettings
import com.tomo.habits.core.domain.ClockFormat
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.FreeGapScanner
import com.tomo.habits.core.domain.FreeGapWindow
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitEntry
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.NotificationMode
import com.tomo.habits.core.domain.ScheduleEvaluator
import com.tomo.habits.core.ui.components.TomoCard
import com.tomo.habits.core.ui.components.TomoOutlinePillButton
import com.tomo.habits.core.ui.components.TomoPrimaryPillButton
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoTheme
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

class ReminderOverlayActivity : ComponentActivity() {

    private var launchState by mutableStateOf<OverlayLaunchArgs?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        launchState = parseIntent(intent)

        val container = (application as TomoApplication).container
        val scheduler = ReminderScheduler(applicationContext)

        setContent {
            val args = launchState ?: run {
                finish()
                return@setContent
            }
            val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
            val entriesFlow = remember(args.habitId) {
                if (args.habitId > 0L) {
                    container.habitRepository.observeEntriesForHabit(args.habitId)
                } else {
                    flowOf(emptyList())
                }
            }
            val entries by entriesFlow.collectAsState(initial = emptyList())
            var loadedHabit by remember(args.habitId) { mutableStateOf<Habit?>(null) }
            var habitResolved by remember(args.habitId) { mutableStateOf(args.habitId <= 0L) }
            var freeGap by remember(args.habitId, settings.visibleCalendarIds) { mutableStateOf<FreeGapWindow?>(null) }
            var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

            LaunchedEffect(args.habitId) {
                if (args.habitId > 0L) {
                    loadedHabit = withContext(Dispatchers.IO) {
                        container.habitRepository.getHabitById(args.habitId)
                    }
                    habitResolved = true
                }
            }

            LaunchedEffect(args.habitId, settings.visibleCalendarIds) {
                val zoneId = ZoneId.systemDefault()
                val today = LocalDate.now(zoneId)
                val dayEnd = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
                val events = withContext(Dispatchers.IO) {
                    ReminderAlarmReceiver.queryTodayBusyCalendarEvents(applicationContext, settings, today, zoneId)
                }
                freeGap = FreeGapScanner.findCurrentOrNextFreeGap(
                    events = events,
                    nowMillis = System.currentTimeMillis(),
                    dayEndMillis = dayEnd
                )
            }

            // Refresh remaining free-window bar every 15 seconds while Mode 2 or Mode 3 is visible
            LaunchedEffect(Unit) {
                while (true) {
                    delay(15_000L)
                    nowMillis = System.currentTimeMillis()
                }
            }

            val resolvedHabit = loadedHabit ?: if (args.isPreview || args.habitId <= 0L) {
                args.fallbackPreviewHabit
            } else {
                null
            }

            if (habitResolved && resolvedHabit == null) {
                LaunchedEffect(Unit) { finishAndDismiss() }
                return@setContent
            }

            TomoTheme(themeMode = settings.themeMode) {
                if (resolvedHabit != null) {
                    val scope = rememberCoroutineScope()
                    val todayEpoch = LocalDate.now().toEpochDay()
                    val entriesByDay = remember(entries) { entries.associateBy { it.epochDay } }
                    val todayEntry = entriesByDay[todayEpoch]
                    val notificationId = ReminderAlarmReceiver.notificationIdForHabit(resolvedHabit.id)

                    val onComplete: (Double?, String) -> Unit = { value, note ->
                        scope.launch {
                            if (resolvedHabit.id > 0L) {
                                withContext(Dispatchers.IO) {
                                    container.habitRepository.logManualEntry(
                                        habitId = resolvedHabit.id,
                                        value = value,
                                        note = note,
                                        markDone = true,
                                        epochDay = todayEpoch
                                    )
                                    NotificationActionReceiver.notifyWidgetsUpdated(applicationContext)
                                }
                            }
                            NotificationManagerCompat.from(applicationContext).cancel(notificationId)
                            finishAndDismiss()
                        }
                    }

                    val onAdjustCounter: (Double) -> Unit = { delta ->
                        if (resolvedHabit.id > 0L) {
                            scope.launch {
                                val updated = withContext(Dispatchers.IO) {
                                    val entry = container.habitRepository.adjustCounter(
                                        habitId = resolvedHabit.id,
                                        delta = delta,
                                        epochDay = todayEpoch
                                    )
                                    NotificationActionReceiver.notifyWidgetsUpdated(applicationContext)
                                    entry
                                }
                                if (updated?.status == EntryStatus.DONE) {
                                    NotificationManagerCompat.from(applicationContext).cancel(notificationId)
                                    finishAndDismiss()
                                }
                            }
                        }
                    }

                    val onSnooze: () -> Unit = {
                        NotificationManagerCompat.from(applicationContext).cancel(notificationId)
                        if (resolvedHabit.id > 0L) {
                            scheduler.scheduleSnooze(
                                habitId = resolvedHabit.id,
                                reminderId = args.reminderId,
                                snoozeMinutes = ReminderScheduler.DEFAULT_SNOOZE_MINUTES
                            )
                        }
                        finishAndDismiss()
                    }

                    val onSkip: () -> Unit = {
                        scope.launch {
                            if (resolvedHabit.id > 0L) {
                                withContext(Dispatchers.IO) {
                                    container.habitRepository.markSkipped(resolvedHabit.id, todayEpoch)
                                    NotificationActionReceiver.notifyWidgetsUpdated(applicationContext)
                                }
                            }
                            NotificationManagerCompat.from(applicationContext).cancel(notificationId)
                            finishAndDismiss()
                        }
                    }

                    val onStartFocus: () -> Unit = {
                        NotificationManagerCompat.from(applicationContext).cancel(notificationId)
                        val focusIntent = Intent(this@ReminderOverlayActivity, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(EXTRA_OPEN_FOCUS_HABIT_ID, resolvedHabit.id)
                            putExtra(EXTRA_FOCUS_MINUTES, 15)
                        }
                        startActivity(focusIntent)
                        finishAndDismiss()
                    }

                    when (args.mode) {
                        NotificationMode.BOTTOM_QUICK_LOG_SHEET -> {
                            BottomQuickLogSheetOverlay(
                                habit = resolvedHabit,
                                todayEntry = todayEntry,
                                freeGap = freeGap,
                                nowMillis = nowMillis,
                                isPreview = args.isPreview,
                                onDismiss = { finishAndDismiss() },
                                onComplete = onComplete,
                                onAdjustCounter = onAdjustCounter,
                                onSnooze = onSnooze,
                                onSkip = onSkip
                            )
                        }
                        NotificationMode.FULL_SCREEN_FOCUS_CARD,
                        NotificationMode.TOP_SHADE_INLINE -> {
                            FullScreenFocusCardOverlay(
                                habit = resolvedHabit,
                                entriesByDay = entriesByDay,
                                todayEntry = todayEntry,
                                freeGap = freeGap,
                                nowMillis = nowMillis,
                                clockFormat = settings.clockFormat,
                                isPreview = args.isPreview,
                                onDismiss = { finishAndDismiss() },
                                onComplete = onComplete,
                                onAdjustCounter = onAdjustCounter,
                                onStartFocus = onStartFocus,
                                onSnooze = onSnooze,
                                onSkip = onSkip
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launchState = parseIntent(intent)
    }

    private fun finishAndDismiss() {
        finish()
    }

    private fun parseIntent(intent: Intent?): OverlayLaunchArgs {
        val habitId = intent?.getLongExtra(EXTRA_HABIT_ID, -1L) ?: -1L
        val reminderId = intent?.getLongExtra(EXTRA_REMINDER_ID, 0L) ?: 0L
        val modeName = intent?.getStringExtra(EXTRA_MODE)
        val mode = modeName?.let { runCatching { NotificationMode.valueOf(it) }.getOrNull() }
            ?: NotificationMode.BOTTOM_QUICK_LOG_SHEET
        val isPreview = intent?.getBooleanExtra(EXTRA_IS_PREVIEW, false) ?: false

        val previewName = intent?.getStringExtra(EXTRA_PREVIEW_NAME)?.takeIf { it.isNotBlank() }
            ?: "Read Deep Work"
        val previewIcon = intent?.getStringExtra(EXTRA_PREVIEW_ICON_KEY)?.takeIf { it.isNotBlank() }
            ?: "book"
        val previewLogType = intent?.getStringExtra(EXTRA_PREVIEW_LOG_TYPE)
            ?.let { runCatching { HabitLogType.valueOf(it) }.getOrNull() }
            ?: HabitLogType.MANUAL_NOTE
        val previewTarget = intent?.getDoubleExtra(EXTRA_PREVIEW_TARGET, 20.0) ?: 20.0
        val previewUnit = intent?.getStringExtra(EXTRA_PREVIEW_UNIT) ?: "pages"
        val previewCue = intent?.getStringExtra(EXTRA_PREVIEW_CUE).orEmpty()

        return OverlayLaunchArgs(
            habitId = habitId,
            reminderId = reminderId,
            mode = mode,
            isPreview = isPreview,
            fallbackPreviewHabit = Habit(
                id = habitId.coerceAtLeast(0L),
                name = previewName,
                iconKey = previewIcon,
                logType = previewLogType,
                targetValue = previewTarget,
                unit = previewUnit,
                personalCue = previewCue
            )
        )
    }

    private data class OverlayLaunchArgs(
        val habitId: Long,
        val reminderId: Long,
        val mode: NotificationMode,
        val isPreview: Boolean,
        val fallbackPreviewHabit: Habit
    )

    companion object {
        const val EXTRA_HABIT_ID = "extra_habit_id"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_MODE = "extra_notification_mode"
        const val EXTRA_IS_PREVIEW = "extra_is_preview"
        const val EXTRA_PREVIEW_NAME = "extra_preview_name"
        const val EXTRA_PREVIEW_ICON_KEY = "extra_preview_icon_key"
        const val EXTRA_PREVIEW_LOG_TYPE = "extra_preview_log_type"
        const val EXTRA_PREVIEW_TARGET = "extra_preview_target"
        const val EXTRA_PREVIEW_UNIT = "extra_preview_unit"
        const val EXTRA_PREVIEW_CUE = "extra_preview_cue"

        const val EXTRA_OPEN_FOCUS_HABIT_ID = "extra_open_focus_habit_id"
        const val EXTRA_FOCUS_MINUTES = "extra_focus_minutes"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BottomQuickLogSheetOverlay(
    habit: Habit,
    todayEntry: HabitEntry?,
    freeGap: FreeGapWindow?,
    nowMillis: Long,
    isPreview: Boolean,
    onDismiss: () -> Unit,
    onComplete: (Double?, String) -> Unit,
    onAdjustCounter: (Double) -> Unit,
    onSnooze: () -> Unit,
    onSkip: () -> Unit
) {
    val c = TomoThemeTokens.colors
    var noteInput by rememberSaveable(habit.id) {
        mutableStateOf(todayEntry?.note.orEmpty())
    }
    var selectedPreset by rememberSaveable(habit.id) { mutableStateOf<Int?>(null) }
    var previewCounter by rememberSaveable(habit.id) {
        mutableIntStateOf((todayEntry?.value ?: 0.0).toInt())
    }

    val currentCounterValue = if (isPreview && habit.id <= 0L) {
        previewCounter
    } else {
        (todayEntry?.value ?: 0.0).toInt()
    }
    val targetInt = habit.targetValue.toInt().coerceAtLeast(1)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = c.surface,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
            ) {
                HorizontalDivider(thickness = 1.dp, color = c.hairline)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Subtle handle bar
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(c.hairline)
                    )

                    // Habit header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.recessed)
                                .border(1.dp, c.hairline, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = iconForHabitKey(habit.iconKey),
                                contentDescription = habit.name,
                                tint = c.inkPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = habit.name,
                                color = c.inkPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val gapTag = freeGap?.let {
                                val rem = ((it.endMillis - nowMillis) / 60_000L).coerceAtLeast(0L)
                                if (rem > 0L) " · ${rem}m free gap" else ""
                            }.orEmpty()
                            val metaLabel = when (habit.logType) {
                                HabitLogType.CHECK -> "Quick check-in$gapTag"
                                HabitLogType.COUNTER -> "$currentCounterValue / $targetInt ${habit.unit.ifBlank { "times" }}$gapTag"
                                HabitLogType.MANUAL_NOTE -> {
                                    if (habit.targetValue > 1.0) {
                                        "Target $targetInt ${habit.unit}$gapTag".trim()
                                    } else {
                                        "Quick note$gapTag"
                                    }
                                }
                            }
                            Text(
                                text = metaLabel,
                                color = if (gapTag.isNotEmpty()) c.accent else c.inkMuted,
                                fontFamily = TomoMonoFamily,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Optional user-written question or 1-line personal cue (ZERO canned quotes)
                    val promptText = habit.question.ifBlank { habit.personalCue }.trim()
                    if (promptText.isNotBlank()) {
                        Text(
                            text = promptText,
                            color = c.inkMuted,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Log control tailored to HabitLogType
                    when (habit.logType) {
                        HabitLogType.CHECK -> {
                            TomoCompactTextField(
                                value = noteInput,
                                onValueChange = { noteInput = it },
                                placeholder = "Optional note…"
                            )
                        }
                        HabitLogType.COUNTER -> {
                            TomoCounterStepperBar(
                                current = currentCounterValue,
                                target = targetInt,
                                unit = habit.unit,
                                onDecrement = {
                                    if (isPreview && habit.id <= 0L) {
                                        previewCounter = (previewCounter - 1).coerceAtLeast(0)
                                    } else {
                                        onAdjustCounter(-1.0)
                                    }
                                },
                                onIncrement = {
                                    if (isPreview && habit.id <= 0L) {
                                        previewCounter += 1
                                    } else {
                                        onAdjustCounter(1.0)
                                    }
                                }
                            )
                        }
                        HabitLogType.MANUAL_NOTE -> {
                            val presets = listOf(10, 15, 20)
                            val unitSuffix = shortUnitSuffix(habit.unit)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                presets.forEach { preset ->
                                    val selected = selectedPreset == preset
                                    TomoPresetChip(
                                        label = "$preset$unitSuffix",
                                        selected = selected,
                                        onClick = {
                                            selectedPreset = preset
                                            noteInput = if (habit.unit.isNotBlank()) {
                                                "$preset ${habit.unit.trim()}"
                                            } else {
                                                preset.toString()
                                            }
                                        }
                                    )
                                }
                            }
                            TomoCompactTextField(
                                value = noteInput,
                                onValueChange = {
                                    noteInput = it
                                    selectedPreset = null
                                },
                                placeholder = if (habit.targetValue > 1.0) {
                                    "Enter ${habit.unit.ifBlank { "value" }} or note…"
                                } else {
                                    "Log a quick note…"
                                }
                            )
                        }
                    }

                    // Bottom thumb-reachable action bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TomoOutlinePillButton(
                            text = "Snooze 20m",
                            onClick = onSnooze,
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        TomoOutlinePillButton(
                            text = "Skip",
                            onClick = onSkip,
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        TomoPrimaryPillButton(
                            text = "Done ✓",
                            onClick = {
                                val parsed = NotificationActionReceiver.parseLeadingNumber(noteInput)
                                val resolvedVal = selectedPreset?.toDouble()
                                    ?: parsed.value
                                    ?: if (habit.logType == HabitLogType.COUNTER) {
                                        currentCounterValue.coerceAtLeast(targetInt).toDouble()
                                    } else {
                                        null
                                    }
                                val resolvedNote = if (parsed.value != null) parsed.note else noteInput.trim()
                                onComplete(resolvedVal, resolvedNote)
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FullScreenFocusCardOverlay(
    habit: Habit,
    entriesByDay: Map<Long, HabitEntry>,
    todayEntry: HabitEntry?,
    freeGap: FreeGapWindow?,
    nowMillis: Long,
    clockFormat: ClockFormat,
    isPreview: Boolean,
    onDismiss: () -> Unit,
    onComplete: (Double?, String) -> Unit,
    onAdjustCounter: (Double) -> Unit,
    onStartFocus: () -> Unit,
    onSnooze: () -> Unit,
    onSkip: () -> Unit
) {
    val c = TomoThemeTokens.colors
    var noteInput by rememberSaveable(habit.id) {
        mutableStateOf(todayEntry?.note.orEmpty())
    }
    var selectedPreset by rememberSaveable(habit.id) { mutableStateOf<Int?>(null) }
    var customModeActive by rememberSaveable(habit.id) { mutableStateOf(false) }
    var previewCounter by rememberSaveable(habit.id) {
        mutableIntStateOf((todayEntry?.value ?: 0.0).toInt())
    }

    val currentCounterValue = if (isPreview && habit.id <= 0L) {
        previewCounter
    } else {
        (todayEntry?.value ?: 0.0).toInt()
    }
    val targetInt = habit.targetValue.toInt().coerceAtLeast(1)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isPreview) "TOMO · FOCUS PROMPT (PREVIEW)" else "TOMO · FOCUS PROMPT",
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Dismiss",
                        tint = c.inkPrimary
                    )
                }
            }

            // Live Free-Window Progress Bar
            LiveFreeWindowProgressCard(
                freeGap = freeGap,
                nowMillis = nowMillis,
                clockFormat = clockFormat
            )

            // Main Focal Habit Card
            TomoCard(
                cornerRadius = 12.dp,
                contentPadding = PaddingValues(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.recessed)
                                .border(1.dp, c.hairline, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = iconForHabitKey(habit.iconKey),
                                contentDescription = habit.name,
                                tint = c.inkPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = habit.name,
                                color = c.inkPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp
                            )
                            Text(
                                text = ScheduleEvaluator.scheduleSummary(habit),
                                color = c.inkMuted,
                                fontFamily = TomoMonoFamily,
                                fontSize = 12.sp
                            )
                        }
                    }

                    // Optional user-written question or 1-line personal cue (NEVER canned quotes)
                    val promptText = habit.question.ifBlank { habit.personalCue }.trim()
                    if (promptText.isNotBlank()) {
                        Surface(
                            color = c.recessed,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, c.hairline),
                            shadowElevation = 0.dp
                        ) {
                            Text(
                                text = promptText,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                color = c.inkPrimary,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // 7-Day Rhythm Strip (M T W T F S S)
                    SevenDayRhythmStrip(
                        habit = habit,
                        entriesByDay = entriesByDay
                    )

                    // Interactive Logging Section
                    when (habit.logType) {
                        HabitLogType.MANUAL_NOTE -> {
                            val presets = listOf(10, 15, 20)
                            val unitSuffix = shortUnitSuffix(habit.unit)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                presets.forEach { preset ->
                                    TomoPresetChip(
                                        label = "$preset$unitSuffix",
                                        selected = !customModeActive && selectedPreset == preset,
                                        onClick = {
                                            customModeActive = false
                                            selectedPreset = preset
                                            noteInput = if (habit.unit.isNotBlank()) {
                                                "$preset ${habit.unit.trim()}"
                                            } else {
                                                preset.toString()
                                            }
                                        }
                                    )
                                }
                                TomoPresetChip(
                                    label = "Custom",
                                    selected = customModeActive,
                                    onClick = {
                                        customModeActive = true
                                        selectedPreset = null
                                    }
                                )
                            }
                            TomoCompactTextField(
                                value = noteInput,
                                onValueChange = {
                                    noteInput = it
                                    selectedPreset = null
                                },
                                placeholder = if (habit.targetValue > 1.0) {
                                    "Enter ${habit.unit.ifBlank { "value" }} or quick note…"
                                } else {
                                    "Write a short log note…"
                                }
                            )
                        }
                        HabitLogType.COUNTER -> {
                            TomoCounterStepperBar(
                                current = currentCounterValue,
                                target = targetInt,
                                unit = habit.unit,
                                onDecrement = {
                                    if (isPreview && habit.id <= 0L) {
                                        previewCounter = (previewCounter - 1).coerceAtLeast(0)
                                    } else {
                                        onAdjustCounter(-1.0)
                                    }
                                },
                                onIncrement = {
                                    if (isPreview && habit.id <= 0L) {
                                        previewCounter += 1
                                    } else {
                                        onAdjustCounter(1.0)
                                    }
                                }
                            )
                        }
                        HabitLogType.CHECK -> {
                            TomoCompactTextField(
                                value = noteInput,
                                onValueChange = { noteInput = it },
                                placeholder = "Optional check-in note…"
                            )
                        }
                    }

                    // Tactile Vermilion Slide or Tap Commit Bar
                    SlideOrTapCommitBar(
                        label = "Slide or tap to complete ✓",
                        onCommitted = {
                            val parsed = NotificationActionReceiver.parseLeadingNumber(noteInput)
                            val resolvedVal = selectedPreset?.toDouble()
                                ?: parsed.value
                                ?: if (habit.logType == HabitLogType.COUNTER) {
                                    currentCounterValue.coerceAtLeast(targetInt).toDouble()
                                } else {
                                    null
                                }
                            val resolvedNote = if (parsed.note.isNotBlank()) parsed.note else noteInput.trim()
                            onComplete(resolvedVal, resolvedNote)
                        }
                    )
                }
            }

            // Secondary quiet actions row: Focus 15m / Snooze 20m / Skip Today
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TomoOutlinePillButton(
                    text = "Focus 15m",
                    onClick = onStartFocus,
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                TomoOutlinePillButton(
                    text = "Snooze 20m",
                    onClick = onSnooze,
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                TomoOutlinePillButton(
                    text = "Skip Today",
                    onClick = onSkip,
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun LiveFreeWindowProgressCard(
    freeGap: FreeGapWindow?,
    nowMillis: Long,
    clockFormat: ClockFormat
) {
    val c = TomoThemeTokens.colors
    TomoCard(
        recessed = true,
        cornerRadius = 10.dp,
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (freeGap == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "OPEN WINDOW",
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = "No calendar conflicts",
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp
                )
            }
        } else {
            val totalMs = (freeGap.endMillis - freeGap.startMillis).coerceAtLeast(1L)
            val remainingMs = (freeGap.endMillis - nowMillis).coerceIn(0L, totalMs)
            val remainingMin = (remainingMs / 60_000L).toInt()
            val remainingFraction = (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0.05f, 1f)
            val windowText = "${formatClockTime(freeGap.startMillis, clockFormat)}–${formatClockTime(freeGap.endMillis, clockFormat)}"
            val nextPrefix = freeGap.nextEventTitle?.takeIf { it.isNotBlank() }?.let { "Before $it · " }.orEmpty()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${nextPrefix}${remainingMin}m FREE LEFT",
                        color = c.accent,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = windowText,
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(c.hairline)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(remainingFraction)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(c.accent)
                    )
                }
            }
        }
    }
}

@Composable
private fun SevenDayRhythmStrip(
    habit: Habit,
    entriesByDay: Map<Long, HabitEntry>
) {
    val c = TomoThemeTokens.colors
    val today = LocalDate.now()
    val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val dayLetters = listOf("M", "T", "W", "T", "F", "S", "S")

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "7-DAY RHYTHM",
            color = c.inkMuted,
            fontFamily = TomoMonoFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            dayLetters.forEachIndexed { index, letter ->
                val date = weekStart.plusDays(index.toLong())
                val entry = entriesByDay[date.toEpochDay()]
                val satisfied = ScheduleEvaluator.isDaySatisfied(habit, entry, date)
                val skipped = entry?.status == EntryStatus.SKIPPED
                val isToday = date == today

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = letter,
                        color = if (isToday) c.accent else c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when {
                                    satisfied -> c.accent
                                    skipped -> c.recessed
                                    isToday -> c.surface
                                    else -> c.recessed
                                }
                            )
                            .border(
                                width = if (isToday && !satisfied) 1.5.dp else 1.dp,
                                color = when {
                                    satisfied -> c.accent
                                    isToday -> c.accent
                                    else -> c.hairline
                                },
                                shape = RoundedCornerShape(8.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            satisfied -> Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "Done",
                                tint = c.onAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            skipped -> Text(
                                text = "—",
                                color = c.inkMuted,
                                fontFamily = TomoMonoFamily,
                                fontSize = 12.sp
                            )
                            else -> Text(
                                text = date.dayOfMonth.toString(),
                                color = if (isToday) c.accent else c.inkMuted,
                                fontFamily = TomoMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TomoCounterStepperBar(
    current: Int,
    target: Int,
    unit: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val unitLabel = unit.trim().ifBlank { "times" }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.recessed)
            .border(1.dp, c.hairline, RoundedCornerShape(10.dp))
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            onClick = onDecrement,
            shape = RoundedCornerShape(8.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.hairline),
            shadowElevation = 0.dp,
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Remove,
                    contentDescription = "Decrease",
                    tint = c.inkPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$current / $target",
                color = c.inkPrimary,
                fontFamily = TomoMonoFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = unitLabel,
                color = c.inkMuted,
                fontFamily = TomoMonoFamily,
                fontSize = 11.sp
            )
        }

        Surface(
            onClick = onIncrement,
            shape = RoundedCornerShape(8.dp),
            color = c.accent,
            shadowElevation = 0.dp,
            modifier = Modifier
                .height(48.dp)
                .width(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        tint = c.onAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "1",
                        color = c.onAccent,
                        fontFamily = TomoMonoFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun TomoPresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = TomoThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) c.accent else c.recessed,
        border = BorderStroke(1.dp, if (selected) c.accent else c.hairline),
        shadowElevation = 0.dp,
        modifier = Modifier.heightIn(min = 40.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) c.onAccent else c.inkPrimary,
                fontFamily = TomoMonoFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun TomoCompactTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String
) {
    val c = TomoThemeTokens.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        placeholder = {
            Text(
                text = placeholder,
                color = c.inkMuted,
                fontSize = 14.sp
            )
        },
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = c.inkPrimary,
            unfocusedTextColor = c.inkPrimary,
            focusedContainerColor = c.surface,
            unfocusedContainerColor = c.surface,
            focusedBorderColor = c.accent,
            unfocusedBorderColor = c.hairline,
            cursorColor = c.accent
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SlideOrTapCommitBar(
    label: String,
    onCommitted: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val density = LocalDensity.current
    val thumbSizeDp = 48.dp
    val trackPaddingDp = 4.dp
    var trackWidthPx by remember { mutableIntStateOf(0) }
    var rawDragOffsetPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var committed by remember { mutableStateOf(false) }

    val thumbPx = with(density) { (thumbSizeDp + trackPaddingDp * 2).toPx() }
    val maxOffsetPx = (trackWidthPx - thumbPx).coerceAtLeast(1f)
    val animatedOffsetPx by animateFloatAsState(
        targetValue = if (committed) maxOffsetPx else if (isDragging) rawDragOffsetPx else 0f,
        animationSpec = tween(durationMillis = if (isDragging) 0 else 180),
        label = "commitBarSlide"
    )
    val progress = (animatedOffsetPx / maxOffsetPx).coerceIn(0f, 1f)

    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(shape)
            .background(c.accent.copy(alpha = 0.12f))
            .border(1.dp, c.accent, shape)
            .onSizeChanged { trackWidthPx = it.width }
            .clickable(enabled = !committed) {
                committed = true
                onCommitted()
            }
            .pointerInput(maxOffsetPx, committed) {
                if (committed) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragCancel = {
                        isDragging = false
                        rawDragOffsetPx = 0f
                    },
                    onDragEnd = {
                        isDragging = false
                        if (rawDragOffsetPx >= maxOffsetPx * 0.68f) {
                            committed = true
                            onCommitted()
                        } else {
                            rawDragOffsetPx = 0f
                        }
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        rawDragOffsetPx = (rawDragOffsetPx + dragAmount).coerceIn(0f, maxOffsetPx)
                    }
                )
            }
    ) {
        // Fill behind thumb
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth((progress + 0.12f).coerceIn(0f, 1f))
                .background(c.accent.copy(alpha = 0.22f))
        )

        // Centered prompt label
        Text(
            text = label,
            color = if (progress > 0.55f) c.onAccent else c.accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.Center)
        )

        // Draggable Vermilion thumb
        Box(
            modifier = Modifier
                .padding(trackPaddingDp)
                .offset { IntOffset(animatedOffsetPx.roundToInt(), 0) }
                .size(thumbSizeDp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (committed) Icons.Outlined.Check else Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = "Complete",
                tint = c.onAccent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun shortUnitSuffix(unit: String): String {
    val clean = unit.trim().lowercase()
    return when {
        clean.startsWith("page") || clean == "p" -> "p"
        clean.startsWith("min") || clean == "m" -> "m"
        clean.startsWith("cup") -> "c"
        clean.isBlank() -> ""
        else -> ""
    }
}

private fun formatClockTime(millis: Long, clockFormat: ClockFormat): String {
    val time = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
    val pattern = when (clockFormat) {
        ClockFormat.H12 -> "h:mm a"
        ClockFormat.H24 -> "HH:mm"
    }
    return time.format(DateTimeFormatter.ofPattern(pattern))
}

private fun iconForHabitKey(key: String): ImageVector {
    return when (key.trim().lowercase()) {
        "book", "menu_book" -> Icons.AutoMirrored.Outlined.MenuBook
        "water_drop", "water" -> Icons.Outlined.WaterDrop
        "directions_walk", "walk" -> Icons.AutoMirrored.Outlined.DirectionsWalk
        "code" -> Icons.Outlined.Code
        "fitness_center", "workout" -> Icons.Outlined.FitnessCenter
        "bedtime", "sleep" -> Icons.Outlined.Bedtime
        "self_improvement", "meditate" -> Icons.Outlined.SelfImprovement
        "edit", "note" -> Icons.Outlined.Edit
        else -> Icons.Outlined.CheckCircle
    }
}
