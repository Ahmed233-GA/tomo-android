package com.tomo.habits.feature.reminders

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.tomo.habits.MainActivity
import com.tomo.habits.R
import com.tomo.habits.TomoApplication
import com.tomo.habits.core.domain.AppSettings
import com.tomo.habits.core.domain.CalendarEventBlock
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.FreeGapScanner
import com.tomo.habits.core.domain.FreeGapWindow
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitEntry
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.NotificationMode
import com.tomo.habits.core.domain.ReminderMath
import com.tomo.habits.core.ui.components.HabitIconView
import com.tomo.habits.core.ui.components.TomoOutlinePillButton
import com.tomo.habits.core.ui.components.TomoPrimaryPillButton
import com.tomo.habits.core.ui.components.TomoUiIcons
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoTheme
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import com.tomo.habits.feature.focus.FocusTimerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

class ReminderOverlayActivity : ComponentActivity() {

    private val pendingQueue = mutableStateListOf<OverlayLaunchArgs>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        enqueueIntent(intent)

        val container = (application as TomoApplication).container
        val scheduler = ReminderScheduler(applicationContext)

        setContent {
            val args = pendingQueue.firstOrNull() ?: run {
                finish()
                return@setContent
            }
            val queueTotal = pendingQueue.size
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
            var todayEvents by remember(args.habitId, settings.visibleCalendarIds) {
                mutableStateOf<List<CalendarEventBlock>>(emptyList())
            }
            var freeGap by remember(args.habitId, settings.visibleCalendarIds) {
                mutableStateOf<FreeGapWindow?>(null)
            }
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
                todayEvents = events
                freeGap = FreeGapScanner.findCurrentOrNextFreeGap(
                    events = events,
                    nowMillis = System.currentTimeMillis(),
                    dayEndMillis = dayEnd
                )
            }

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
                LaunchedEffect(args) { advanceOrFinish() }
                return@setContent
            }

            TomoTheme(themeMode = settings.themeMode) {
                if (resolvedHabit != null) {
                    val scope = rememberCoroutineScope()
                    val zoneId = ZoneId.systemDefault()
                    val today = LocalDate.now(zoneId)
                    val todayEpoch = today.toEpochDay()
                    val entriesByDay = remember(entries) { entries.associateBy { it.epochDay } }
                    val todayEntry = entriesByDay[todayEpoch]
                    val notificationId = ReminderAlarmReceiver.notificationIdForHabit(resolvedHabit.id)

                    val onComplete: (Double?, String) -> Unit = { value, note ->
                        scope.launch {
                            if (settings.hapticsEnabled) {
                                TomoNotificationSounds.triggerTomoHaptic(applicationContext)
                            }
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
                            ReminderAlarmReceiver.updateGroupSummaryIfNeeded(applicationContext)
                            advanceOrFinish()
                        }
                    }

                    val onAdjustCounter: (Double) -> Unit = { delta ->
                        if (settings.hapticsEnabled) {
                            TomoNotificationSounds.triggerTomoHaptic(applicationContext)
                        }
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
                                    ReminderAlarmReceiver.updateGroupSummaryIfNeeded(applicationContext)
                                    advanceOrFinish()
                                }
                            }
                        }
                    }

                    val onSnoozeOption: (Int) -> Unit = { snoozeOptionMinutes ->
                        NotificationManagerCompat.from(applicationContext).cancel(notificationId)
                        ReminderAlarmReceiver.updateGroupSummaryIfNeeded(applicationContext)
                        if (resolvedHabit.id > 0L) {
                            val now = System.currentTimeMillis()
                            val dayEnd = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
                            val triggerAt = if (snoozeOptionMinutes == NotificationActionReceiver.SNOOZE_NEXT_FREE_GAP) {
                                ReminderMath.computeNextFreeGapSnoozeMillis(
                                    events = todayEvents,
                                    nowMillis = now,
                                    dayEndMillis = dayEnd
                                )
                            } else {
                                ReminderMath.computeMeetingAwareSnoozeMillis(
                                    events = todayEvents,
                                    nowMillis = now,
                                    snoozeMinutes = snoozeOptionMinutes,
                                    dayEndMillis = dayEnd
                                )
                            }
                            scheduler.scheduleSnoozeAtMillis(
                                habitId = resolvedHabit.id,
                                reminderId = args.reminderId,
                                triggerAtMillis = triggerAt
                            )
                        }
                        advanceOrFinish()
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
                            ReminderAlarmReceiver.updateGroupSummaryIfNeeded(applicationContext)
                            advanceOrFinish()
                        }
                    }

                    val onStartFocus: () -> Unit = {
                        NotificationManagerCompat.from(applicationContext).cancel(notificationId)
                        ReminderAlarmReceiver.updateGroupSummaryIfNeeded(applicationContext)
                        val suggestedMins = freeGap?.durationMinutes?.coerceIn(15, 45) ?: 25
                        val focusIntent = Intent(this@ReminderOverlayActivity, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(EXTRA_OPEN_FOCUS_HABIT_ID, resolvedHabit.id)
                            putExtra(EXTRA_FOCUS_MINUTES, suggestedMins)
                        }
                        startActivity(focusIntent)
                        pendingQueue.clear()
                        finish()
                    }

                    BottomQuickLogSheetOverlay(
                        habit = resolvedHabit,
                        todayEntry = todayEntry,
                        freeGap = freeGap,
                        nowMillis = nowMillis,
                        isPreview = args.isPreview,
                        queueIndex = 1,
                        queueTotal = queueTotal,
                        onDismiss = { advanceOrFinish() },
                        onComplete = onComplete,
                        onAdjustCounter = onAdjustCounter,
                        onSnoozeOption = onSnoozeOption,
                        onSkip = onSkip,
                        onStartFocus = onStartFocus
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        enqueueIntent(intent)
    }

    private fun enqueueIntent(intent: Intent?) {
        val parsed = parseIntent(intent)
        val existingIdx = pendingQueue.indexOfFirst { it.habitId == parsed.habitId && parsed.habitId > 0L }
        if (existingIdx >= 0) {
            pendingQueue[existingIdx] = parsed
        } else {
            pendingQueue.add(parsed)
        }
    }

    private fun advanceOrFinish() {
        if (pendingQueue.isNotEmpty()) {
            pendingQueue.removeAt(0)
        }
        if (pendingQueue.isEmpty()) {
            finish()
        }
    }

    private fun parseIntent(intent: Intent?): OverlayLaunchArgs {
        val habitId = intent?.getLongExtra(EXTRA_HABIT_ID, -1L) ?: -1L
        val reminderId = intent?.getLongExtra(EXTRA_REMINDER_ID, 0L) ?: 0L
        val mode = NotificationMode.fromNameOrDefault(intent?.getStringExtra(EXTRA_MODE))
        val isPreview = intent?.getBooleanExtra(EXTRA_IS_PREVIEW, false) ?: false

        val previewName = intent?.getStringExtra(EXTRA_PREVIEW_NAME)?.takeIf { it.isNotBlank() }
            ?: getString(R.string.today_starter_read)
        val previewIcon = intent?.getStringExtra(EXTRA_PREVIEW_ICON_KEY)?.takeIf { it.isNotBlank() }
            ?: "book"
        val previewLogType = intent?.getStringExtra(EXTRA_PREVIEW_LOG_TYPE)
            ?.let { runCatching { HabitLogType.valueOf(it) }.getOrNull() }
            ?: HabitLogType.MANUAL_NOTE
        val previewTarget = intent?.getDoubleExtra(EXTRA_PREVIEW_TARGET, 15.0) ?: 15.0
        val previewUnit = intent?.getStringExtra(EXTRA_PREVIEW_UNIT) ?: getString(R.string.today_starter_unit_pages)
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
                question = previewCue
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
    queueIndex: Int,
    queueTotal: Int,
    onDismiss: () -> Unit,
    onComplete: (Double?, String) -> Unit,
    onAdjustCounter: (Double) -> Unit,
    onSnoozeOption: (Int) -> Unit,
    onSkip: () -> Unit,
    onStartFocus: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    var noteInput by rememberSaveable(habit.id) {
        mutableStateOf(todayEntry?.note.orEmpty())
    }
    var selectedPreset by rememberSaveable(habit.id) { mutableStateOf<Int?>(null) }
    var previewCounter by rememberSaveable(habit.id) {
        mutableIntStateOf((todayEntry?.value ?: 0.0).toInt())
    }
    var showSnoozeOptions by rememberSaveable(habit.id) { mutableStateOf(false) }
    var horizontalSwipeAccum by remember(habit.id) { mutableFloatStateOf(0f) }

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
                )
                .pointerInput(habit.id, layoutDirection) {
                    detectHorizontalDragGestures(
                        onDragCancel = { horizontalSwipeAccum = 0f },
                        onDragEnd = {
                            if (horizontalSwipeAccum > 180f) {
                                onDismiss()
                            }
                            horizontalSwipeAccum = 0f
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            // Invert drag delta in RTL so swipe direction matches reading direction
                            val directionalDelta = if (layoutDirection == LayoutDirection.Rtl) -dragAmount else dragAmount
                            horizontalSwipeAccum = (horizontalSwipeAccum + directionalDelta).coerceAtLeast(0f)
                        }
                    )
                },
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
                    // Handle bar + optional "1 of N" collision queue badge
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(c.hairline)
                        )
                        if (queueTotal > 1) {
                            Surface(
                                shape = CircleShape,
                                color = c.recessed,
                                border = BorderStroke(1.dp, c.hairline),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                modifier = Modifier.align(Alignment.CenterStart)
                            ) {
                                Text(
                                    text = stringResource(R.string.rem_queue_counter, queueIndex, queueTotal),
                                    color = c.inkPrimary,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.common_close),
                                tint = c.inkMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Habit header row + inline Start Focus pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.recessed)
                                .border(1.dp, c.hairline, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            HabitIconView(
                                iconKey = habit.iconKey,
                                contentDescription = null,
                                tint = c.inkPrimary,
                                size = 20.dp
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
                                val remMins = ((it.endMillis - nowMillis) / 60_000L).toInt().coerceAtLeast(0)
                                if (remMins > 0) {
                                    " · ${FocusTimerService.formatDurationLocalized(context, remMins)} ${stringResource(R.string.cal_free_gap)}"
                                } else {
                                    ""
                                }
                            }.orEmpty()

                            val trimmedUnit = habit.unit.trim()
                            val metaLabel = when (habit.logType) {
                                HabitLogType.CHECK -> "${stringResource(R.string.common_check)}$gapTag"
                                HabitLogType.COUNTER -> {
                                    val unitStr = trimmedUnit.ifBlank { stringResource(R.string.rem_times_unit) }
                                    "${stringResource(R.string.today_status_counter_unit, currentCounterValue, targetInt, unitStr)}$gapTag"
                                }
                                HabitLogType.MANUAL_NOTE -> {
                                    if (habit.targetValue > 1.0) {
                                        val targetSpec = if (trimmedUnit.isNotEmpty()) "$targetInt $trimmedUnit" else "$targetInt"
                                        "${stringResource(R.string.rem_target_prefix, targetSpec)}$gapTag"
                                    } else {
                                        "${stringResource(R.string.habit_log_type_manual)}$gapTag"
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

                        // Inline Start Focus pill
                        Surface(
                            onClick = onStartFocus,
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
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    painter = painterResource(id = TomoUiIcons.Timer),
                                    contentDescription = null,
                                    tint = c.inkPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.rem_start_focus),
                                    color = c.inkPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Merged single user-written prompt (ZERO canned quotes)
                    val promptText = habit.effectivePrompt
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
                                placeholder = stringResource(R.string.rem_optional_note_hint)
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
                            val presets = remember(habit.targetValue) {
                                ReminderMath.quickLogPresetsForTarget(habit.targetValue)
                            }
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
                                    stringResource(
                                        R.string.rem_enter_value_hint,
                                        habit.unit.trim().ifBlank { stringResource(R.string.today_manual_log_value_plain) }
                                    )
                                } else {
                                    stringResource(R.string.today_manual_log_note_placeholder)
                                }
                            )
                        }
                    }

                    // Expandable Flexible Snooze Picker (15m / 1h / Next Free Gap)
                    if (showSnoozeOptions) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TomoSnoozeOptionChip(
                                label = stringResource(R.string.rem_snooze_15m),
                                onClick = { onSnoozeOption(15) },
                                modifier = Modifier.weight(1f)
                            )
                            TomoSnoozeOptionChip(
                                label = stringResource(R.string.rem_snooze_1h),
                                onClick = { onSnoozeOption(60) },
                                modifier = Modifier.weight(1f)
                            )
                            TomoSnoozeOptionChip(
                                label = stringResource(R.string.rem_snooze_next_gap),
                                onClick = { onSnoozeOption(NotificationActionReceiver.SNOOZE_NEXT_FREE_GAP) },
                                modifier = Modifier.weight(1.3f)
                            )
                        }
                    }

                    // Bottom thumb-reachable action bar (>= 48dp targets)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TomoOutlinePillButton(
                            text = stringResource(R.string.common_snooze),
                            onClick = { showSnoozeOptions = !showSnoozeOptions },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        TomoOutlinePillButton(
                            text = stringResource(R.string.common_skip),
                            onClick = onSkip,
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        TomoPrimaryPillButton(
                            text = stringResource(R.string.common_done),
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

@Composable
private fun TomoSnoozeOptionChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = TomoThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = c.recessed,
        border = BorderStroke(1.dp, c.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = c.inkPrimary,
                fontFamily = TomoMonoFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
    val unitLabel = unit.trim().ifBlank { stringResource(R.string.rem_times_unit) }
    val decDesc = stringResource(R.string.today_counter_decrease)
    val incDesc = stringResource(R.string.today_counter_increase)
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
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = decDesc }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(id = TomoUiIcons.Minus),
                    contentDescription = null,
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
                .semantics { contentDescription = incDesc }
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
        modifier = Modifier.heightIn(min = 48.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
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
