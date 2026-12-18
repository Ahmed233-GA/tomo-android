package com.tomo.habits.feature.focus

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.WindowManager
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomo.habits.TomoApplication
import com.tomo.habits.core.data.SettingsRepository
import com.tomo.habits.core.domain.ActiveFocusState
import com.tomo.habits.core.domain.AppSettings
import com.tomo.habits.core.domain.ClockFormat
import com.tomo.habits.core.domain.FocusMode
import com.tomo.habits.core.domain.FocusPhase
import com.tomo.habits.core.domain.FocusSession
import com.tomo.habits.core.domain.FreeGapWindow
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.ui.components.HabitIconView
import com.tomo.habits.core.ui.components.TomoCard
import com.tomo.habits.core.ui.components.TomoPrimaryPillButton
import com.tomo.habits.core.ui.components.TomoSectionHeader
import com.tomo.habits.core.ui.components.formatMillisTime
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Persistent 3B floating mini-bar designed to sit cleanly above the 3-tab bottom navigation bar.
 */
@Composable
fun ActiveFocusMiniBar(
    state: ActiveFocusState,
    onOpen: () -> Unit,
    onTogglePause: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!state.isActive) return

    val c = TomoThemeTokens.colors
    var nowElapsedMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    LaunchedEffect(
        state.isActive,
        state.isRunning,
        state.segmentStartElapsedMs,
        state.accumulatedSeconds,
        state.phase,
        state.mode
    ) {
        nowElapsedMs = SystemClock.elapsedRealtime()
        while (state.isRunning) {
            delay(250L)
            nowElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    val isCountdown = state.mode == FocusMode.POMODORO || state.phase != FocusPhase.WORK
    val displaySeconds = if (isCountdown) {
        state.currentRemainingSeconds(nowElapsedMs)
    } else {
        state.currentElapsedSeconds(nowElapsedMs)
    }
    val timeText = formatMmSs(displaySeconds)

    val isWork = state.phase == FocusPhase.WORK
    val subtitle = when (state.phase) {
        FocusPhase.WORK -> if (state.mode == FocusMode.POMODORO) {
            "Round ${(state.completedRounds % 4) + 1}/4"
        } else {
            "Stopwatch"
        }
        FocusPhase.SHORT_BREAK -> "Short Break"
        FocusPhase.LONG_BREAK -> "Long Break"
    }

    Surface(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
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
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isWork && state.isRunning -> c.accent
                            isWork -> c.accent.copy(alpha = 0.35f)
                            state.isRunning -> c.inkPrimary
                            else -> c.inkMuted.copy(alpha = 0.45f)
                        }
                    )
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = "${state.habitName} · $subtitle",
                    color = c.inkPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (state.isRunning) {
                        if (isWork) "Focusing" else "Resting"
                    } else {
                        "Paused"
                    },
                    color = c.inkMuted,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            Text(
                text = timeText,
                color = c.inkPrimary,
                style = TextStyle(
                    fontFamily = TomoMonoFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                )
            )

            Surface(
                onClick = onTogglePause,
                shape = CircleShape,
                color = if (isWork) c.accent else c.recessed,
                border = if (isWork) null else BorderStroke(1.dp, c.hairline),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier.height(38.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (state.isRunning) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (state.isRunning) "Pause focus" else "Resume focus",
                        tint = if (isWork) c.onAccent else c.inkPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (state.isRunning) "Pause" else "Resume",
                        color = if (isWork) c.onAccent else c.inkPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusWorkspaceScreen(
    activeState: ActiveFocusState,
    habits: List<Habit>,
    allSessions: List<FocusSession>,
    freeGap: FreeGapWindow?,
    settings: AppSettings,
    initialHabitId: Long?,
    initialMinutes: Int,
    onBack: () -> Unit,
    onToggleKeepScreenAwake: (Boolean) -> Unit,
    onSessionSaved: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val activeHabits = remember(habits) { habits.filter { !it.isArchived } }

    var selectedHabitId by rememberSaveable(initialHabitId) {
        mutableStateOf(
            activeState.habitId
                ?: initialHabitId?.takeIf { id -> activeHabits.any { it.id == id } }
        )
    }
    var selectedMode by rememberSaveable { mutableStateOf(FocusMode.POMODORO) }
    var selectedMinutes by rememberSaveable(initialMinutes) {
        mutableIntStateOf(initialMinutes.coerceIn(1, 180))
    }

    var showHabitPicker by remember { mutableStateOf(false) }
    var showStatsSheet by remember { mutableStateOf(false) }
    var showEndEarlySheet by remember { mutableStateOf(false) }
    var endEarlyNote by rememberSaveable { mutableStateOf("") }

    // Keep screen awake cleanly via WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
    DisposableEffect(context, settings.keepScreenAwakeFocus, activeState.isRunning) {
        val activity = context.findActivity()
        val window = activity?.window
        val shouldKeepOn = settings.keepScreenAwakeFocus && activeState.isRunning
        if (shouldKeepOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var nowElapsedMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(
        activeState.isActive,
        activeState.isRunning,
        activeState.segmentStartElapsedMs,
        activeState.accumulatedSeconds,
        activeState.phase,
        activeState.mode
    ) {
        nowElapsedMs = SystemClock.elapsedRealtime()
        while (activeState.isRunning) {
            delay(250L)
            nowElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    val effectivePhase = if (activeState.isActive) activeState.phase else FocusPhase.WORK
    val effectiveMode = if (activeState.isActive) activeState.mode else selectedMode
    val selectedHabit = remember(activeHabits, selectedHabitId) {
        selectedHabitId?.let { id -> activeHabits.firstOrNull { it.id == id } }
    }
    val effectiveHabitId = if (activeState.isActive) activeState.habitId else selectedHabit?.id
    val effectiveHabitName = if (activeState.isActive) {
        activeState.habitName
    } else {
        selectedHabit?.name ?: "Free Focus"
    }

    val targetSeconds = if (activeState.isActive) {
        activeState.targetDurationSeconds
    } else {
        selectedMinutes * 60
    }
    val elapsedSeconds = if (activeState.isActive) {
        activeState.currentElapsedSeconds(nowElapsedMs)
    } else {
        0
    }
    val remainingSeconds = if (activeState.isActive) {
        activeState.currentRemainingSeconds(nowElapsedMs)
    } else {
        targetSeconds
    }

    val isCountdown = effectiveMode == FocusMode.POMODORO || effectivePhase != FocusPhase.WORK
    val displaySeconds = if (isCountdown) remainingSeconds else elapsedSeconds
    val timeText = formatMmSs(displaySeconds)

    val progressFraction = when {
        effectivePhase != FocusPhase.WORK -> {
            if (targetSeconds <= 0) 0f
            else (elapsedSeconds.toFloat() / targetSeconds.toFloat()).coerceIn(0f, 1f)
        }
        effectiveMode == FocusMode.POMODORO -> {
            if (targetSeconds <= 0) 0f
            else (elapsedSeconds.toFloat() / targetSeconds.toFloat()).coerceIn(0f, 1f)
        }
        else -> ((elapsedSeconds % 3600) / 3600f).coerceIn(0f, 1f)
    }

    val isInterruptedBannerVisible =
        activeState.isActive && !activeState.isRunning && activeState.accumulatedSeconds > 0

    Scaffold(
        containerColor = c.canvas,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            FocusThumbZoneBar(
                activeState = activeState,
                effectiveMode = effectiveMode,
                effectivePhase = effectivePhase,
                selectedMinutes = selectedMinutes,
                onStartWork = {
                    FocusTimerService.startWork(
                        context = context,
                        habitId = effectiveHabitId,
                        habitName = effectiveHabitName,
                        mode = selectedMode,
                        minutes = selectedMinutes
                    )
                },
                onPause = { FocusTimerService.pause(context) },
                onResume = { FocusTimerService.resume(context) },
                onStartBreak = {
                    val isLong = activeState.phase == FocusPhase.LONG_BREAK
                    val mins = (activeState.targetDurationSeconds / 60).coerceAtLeast(1)
                    FocusTimerService.startBreak(context, isLong = isLong, minutes = mins)
                },
                onSkipBreak = { FocusTimerService.skipBreak(context) },
                onEndEarlyClick = {
                    val currentElapsed = activeState.currentElapsedSeconds(SystemClock.elapsedRealtime())
                    if (currentElapsed >= 60) {
                        endEarlyNote = ""
                        showEndEarlySheet = true
                    } else {
                        FocusTimerService.discard(context)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header: Back | Habit Switcher Pill | Free Gap Pill | Stats Icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = c.inkPrimary
                        )
                    }

                    Surface(
                        onClick = {
                            if (!activeState.isActive) {
                                showHabitPicker = true
                            } else {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        message = "End or discard the active block to switch habits",
                                        duration = SnackbarDuration.Short
                                    )
                                }
                            }
                        },
                        shape = CircleShape,
                        color = c.surface,
                        border = BorderStroke(1.dp, c.hairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (selectedHabit != null && !activeState.isActive) {
                                HabitIconView(
                                    iconKey = selectedHabit.iconKey,
                                    contentDescription = null,
                                    tint = c.inkPrimary,
                                    size = 16.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = null,
                                    tint = c.inkPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = effectiveHabitName,
                                color = c.inkPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (!activeState.isActive) {
                                Icon(
                                    imageVector = Icons.Outlined.KeyboardArrowDown,
                                    contentDescription = "Switch habit",
                                    tint = c.inkMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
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
                                style = TextStyle(
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = { showStatsSheet = true },
                        shape = CircleShape,
                        color = c.surface,
                        border = BorderStroke(1.dp, c.hairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Assessment,
                                contentDescription = "Focus stats and timeline",
                                tint = c.inkPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Interrupted-Session Recovery Banner
            if (isInterruptedBannerVisible) {
                TomoCard(
                    recessed = true,
                    cornerRadius = 12.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "INTERRUPTED SESSION",
                                color = c.inkMuted,
                                style = TextStyle(
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp
                                )
                            )
                            Text(
                                text = "${formatMmSs(activeState.accumulatedSeconds)} elapsed · ${activeState.habitName}",
                                color = c.inkPrimary,
                                style = TextStyle(
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { FocusTimerService.discard(context) }) {
                                Text("Discard", color = c.inkMuted, fontSize = 12.sp)
                            }
                            Surface(
                                onClick = { FocusTimerService.resume(context) },
                                shape = CircleShape,
                                color = c.accent,
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp
                            ) {
                                Text(
                                    text = "Resume",
                                    color = c.onAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Pomodoro | Stopwatch segmented switch
            if (effectivePhase == FocusPhase.WORK) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.recessed)
                        .border(1.dp, c.hairline, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        FocusMode.POMODORO to "Pomodoro",
                        FocusMode.STOPWATCH to "Stopwatch"
                    ).forEach { (modeOption, label) ->
                        val selected = effectiveMode == modeOption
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
                                .clickable(enabled = !activeState.isActive) {
                                    selectedMode = modeOption
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = when {
                                    selected -> c.inkPrimary
                                    activeState.isActive -> c.inkMuted.copy(alpha = 0.55f)
                                    else -> c.inkMuted
                                },
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Braun 2dp Dial + 3dp Vermilion active arc (or monochrome dashed muted arc on break)
            BraunFocusDial(
                phase = effectivePhase,
                mode = effectiveMode,
                timeText = timeText,
                progressFraction = progressFraction,
                habitId = effectiveHabitId,
                habitName = effectiveHabitName
            )

            // 4 Round Progress Dots
            RoundProgressDotsRow(
                completedRounds = activeState.completedRounds,
                phase = effectivePhase
            )

            // Break Actions (+5m / Skip Break) or Work Presets (15m / 25m / 45m / 60m)
            if (activeState.isActive && effectivePhase != FocusPhase.WORK) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { FocusTimerService.addBreakMinutes(context, 5) },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, c.hairline),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = c.inkPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "5m Break",
                            color = c.inkPrimary,
                            style = TextStyle(
                                fontFamily = TomoMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                    OutlinedButton(
                        onClick = { FocusTimerService.skipBreak(context) },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, c.hairline),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text(
                            text = "Skip Break →",
                            color = c.inkMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else if (!activeState.isActive && selectedMode == FocusMode.POMODORO) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15, 25, 45, 60).forEach { mins ->
                        val selected = selectedMinutes == mins
                        Surface(
                            onClick = { selectedMinutes = mins },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) c.inkPrimary else c.surface,
                            border = BorderStroke(1.dp, if (selected) c.inkPrimary else c.hairline),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${mins}m",
                                    color = if (selected) c.surface else c.inkPrimary,
                                    style = TextStyle(
                                        fontFamily = TomoMonoFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Zero-permission Keep Screen Awake switch
            TomoCard(
                cornerRadius = 12.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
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
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Keep Screen Awake",
                            color = c.inkPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Keeps display on while a timer is running",
                            color = c.inkMuted,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = settings.keepScreenAwakeFocus,
                        onCheckedChange = onToggleKeepScreenAwake,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = c.onAccent,
                            checkedTrackColor = c.accent,
                            uncheckedThumbColor = c.inkMuted,
                            uncheckedTrackColor = c.recessed,
                            uncheckedBorderColor = c.hairline
                        )
                    )
                }
            }
        }
    }

    // Habit Switcher Modal Picker
    if (showHabitPicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHabitPicker = false },
            sheetState = sheetState,
            containerColor = c.surface,
            contentColor = c.inkPrimary,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Link Focus Session",
                    color = c.inkPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Linked habits auto-log when a Pomodoro block completes.",
                    color = c.inkMuted,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(4.dp))

                HabitPickerOptionRow(
                    title = "Free Focus",
                    subtitle = "Track deep work without linking a habit",
                    iconKey = null,
                    selected = selectedHabitId == null,
                    onClick = {
                        selectedHabitId = null
                        showHabitPicker = false
                    }
                )

                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items = activeHabits, key = { it.id }) { habit ->
                        HabitPickerOptionRow(
                            title = habit.name,
                            subtitle = habit.personalCue.ifBlank { "Auto-logs on completion" },
                            iconKey = habit.iconKey,
                            selected = selectedHabitId == habit.id,
                            onClick = {
                                selectedHabitId = habit.id
                                showHabitPicker = false
                            }
                        )
                    }
                }
            }
        }
    }

    // End Early Confirmation Sheet (>= 1m elapsed)
    if (showEndEarlySheet) {
        val elapsedSec = activeState.currentElapsedSeconds(SystemClock.elapsedRealtime())
        val saveMinutes = (elapsedSec / 60.0).roundToInt().coerceAtLeast(1)
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = { showEndEarlySheet = false },
            sheetState = sheetState,
            containerColor = c.surface,
            contentColor = c.inkPrimary,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "End Focus Early?",
                    color = c.inkPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${saveMinutes}m elapsed · " + if (activeState.habitId != null) {
                        "Auto-logs ${activeState.habitName}"
                    } else {
                        "Saved to Focus timeline"
                    },
                    color = c.inkMuted,
                    style = TextStyle(
                        fontFamily = TomoMonoFamily,
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum"
                    )
                )

                OutlinedTextField(
                    value = endEarlyNote,
                    onValueChange = { endEarlyNote = it.take(140) },
                    label = { Text("Note (optional)") },
                    placeholder = { Text("What did you finish?") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.hairline,
                        focusedLabelColor = c.accent,
                        unfocusedLabelColor = c.inkMuted,
                        cursorColor = c.accent,
                        focusedTextColor = c.inkPrimary,
                        unfocusedTextColor = c.inkPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                TomoPrimaryPillButton(
                    text = "Save ${saveMinutes}m",
                    onClick = {
                        showEndEarlySheet = false
                        FocusTimerService.finishEarly(
                            context = context,
                            saveSession = true,
                            note = endEarlyNote.trim()
                        )
                        onSessionSaved()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val snapshot = activeState.copy(
                                isRunning = false,
                                accumulatedSeconds = elapsedSec,
                                segmentStartElapsedMs = 0L
                            )
                            showEndEarlySheet = false
                            FocusTimerService.discard(context)
                            scope.launch {
                                val res = snackbarHostState.showSnackbar(
                                    message = "Discarded ${saveMinutes}m session",
                                    actionLabel = "Undo",
                                    duration = SnackbarDuration.Short
                                )
                                if (res == SnackbarResult.ActionPerformed) {
                                    val repo = (context.applicationContext as? TomoApplication)
                                        ?.container?.settingsRepository
                                        ?: SettingsRepository(context.applicationContext)
                                    repo.saveActiveFocusState(snapshot)
                                }
                            }
                        },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, c.hairline),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("Discard", color = c.inkMuted, fontWeight = FontWeight.Medium)
                    }

                    OutlinedButton(
                        onClick = { showEndEarlySheet = false },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, c.hairline),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("Keep Going", color = c.inkPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    // Focus Timeline & Stats Modal Sheet
    if (showStatsSheet) {
        FocusTimelineStatsSheet(
            allSessions = allSessions,
            clockFormat = settings.clockFormat,
            onDismiss = { showStatsSheet = false },
            onStart25mFocus = {
                showStatsSheet = false
                if (!activeState.isActive) {
                    FocusTimerService.startWork(
                        context = context,
                        habitId = effectiveHabitId,
                        habitName = effectiveHabitName,
                        mode = FocusMode.POMODORO,
                        minutes = 25
                    )
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusTimelineStatsSheet(
    allSessions: List<FocusSession>,
    clockFormat: ClockFormat,
    onDismiss: () -> Unit,
    onStart25mFocus: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val zoneId = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zoneId) }

    val todaySummary = remember(allSessions, zoneId, today) {
        FocusStatsCalculator.todayFocusSummary(allSessions, zoneId, today)
    }
    val weeklyTrend = remember(allSessions, zoneId, today) {
        FocusStatsCalculator.weeklyFocusTrend(allSessions, zoneId, today)
    }
    val peakWindow = remember(allSessions, zoneId) {
        FocusStatsCalculator.mostFocusedWindow(allSessions, zoneId)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.inkPrimary,
        tonalElevation = 0.dp
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Focus Timeline & Stats",
                        color = c.inkPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = onDismiss) {
                        Text("Done", color = c.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Single Mono Summary Strip
            item(key = "summary_strip") {
                val peakLabel = peakWindow?.label ?: "—"
                TomoCard(
                    recessed = true,
                    cornerRadius = 10.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Today: ${todaySummary.totalMinutes}m · ${todaySummary.sessionCount} sessions · Peak $peakLabel",
                        color = c.inkPrimary,
                        style = TextStyle(
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (allSessions.isEmpty()) {
                item(key = "empty_state") {
                    TomoCard(
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Timer,
                                contentDescription = null,
                                tint = c.inkMuted,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "No focus sessions recorded yet",
                                color = c.inkPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Complete a focus block to unlock your daily timeline, weekly rhythm, and peak focus window.",
                                color = c.inkMuted,
                                fontSize = 13.sp
                            )
                            TomoPrimaryPillButton(
                                text = "Start 25m Focus",
                                onClick = onStart25mFocus,
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }
            } else {
                // Weekly Focus Trend Monochrome Bar Chart
                item(key = "weekly_trend") {
                    TomoCard(
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TomoSectionHeader(title = "Weekly Focus Trend (7d)")
                            WeeklyFocusBarChart(bars = weeklyTrend)
                        }
                    }
                }

                // Most Focused Window Readout
                if (peakWindow != null) {
                    item(key = "peak_window") {
                        TomoCard(
                            cornerRadius = 12.dp,
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                TomoSectionHeader(title = "Most Focused Window")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Text(
                                        text = peakWindow.label,
                                        color = c.inkPrimary,
                                        style = TextStyle(
                                            fontFamily = TomoMonoFamily,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                    Text(
                                        text = "${peakWindow.sharePercent}% · ${peakWindow.totalMinutes}m",
                                        color = c.accent,
                                        style = TextStyle(
                                            fontFamily = TomoMonoFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // 1dp Vertical Chronological Focus Timeline (Today)
                item(key = "timeline_header") {
                    TomoSectionHeader(title = "Today's Focus Timeline")
                }

                if (todaySummary.todaySessionsSorted.isEmpty()) {
                    item(key = "no_today_sessions") {
                        TomoCard(
                            recessed = true,
                            cornerRadius = 10.dp,
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "No sessions today yet",
                                    color = c.inkMuted,
                                    fontSize = 13.sp
                                )
                                TextButton(onClick = onStart25mFocus) {
                                    Text("Start 25m Focus", color = c.accent, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                } else {
                    items(
                        items = todaySummary.todaySessionsSorted,
                        key = { "timeline_${it.id}_${it.startTimeMillis}" }
                    ) { session ->
                        FocusTimelineRow(
                            session = session,
                            clockFormat = clockFormat
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BraunFocusDial(
    phase: FocusPhase,
    mode: FocusMode,
    timeText: String,
    progressFraction: Float,
    habitId: Long?,
    habitName: String
) {
    val c = TomoThemeTokens.colors
    val isWork = phase == FocusPhase.WORK
    val dialLabel = when (phase) {
        FocusPhase.WORK -> if (mode == FocusMode.POMODORO) "FOCUS" else "STOPWATCH"
        FocusPhase.SHORT_BREAK -> "SHORT BREAK"
        FocusPhase.LONG_BREAK -> "LONG BREAK"
    }
    val contextLabel = when (phase) {
        FocusPhase.WORK -> if (habitId != null) "Auto-logs $habitName" else "Free focus"
        FocusPhase.SHORT_BREAK, FocusPhase.LONG_BREAK -> "Rest & reset"
    }

    Box(
        modifier = Modifier.size(260.dp),
        contentAlignment = Alignment.Center
    ) {
        val tickMuted = c.hairline
        val tickActive = c.inkMuted
        val ringTrack = c.recessed
        val dialBorder = c.inkMuted.copy(alpha = 0.45f)
        val activeArcColor = if (isWork) c.accent else c.inkMuted
        val surfaceBg = c.surface

        Canvas(modifier = Modifier.fillMaxSize()) {
            val diameter = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = diameter / 2f - 8.dp.toPx()

            // Calm inner dial plate with 2dp Braun ring
            drawCircle(
                color = surfaceBg,
                radius = outerRadius - 14.dp.toPx(),
                center = center
            )
            drawCircle(
                color = dialBorder,
                radius = outerRadius - 14.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )

            // 60 precision ticks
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

            // 3dp progress ring (solid Vermilion for Work, monochrome dashed muted for Break)
            val arcRadius = outerRadius - 24.dp.toPx()
            val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
            val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
            val arcStrokePx = 3.dp.toPx()

            drawArc(
                color = ringTrack,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = arcStrokePx, cap = StrokeCap.Butt)
            )

            if (progressFraction > 0f) {
                val activeStroke = if (isWork) {
                    Stroke(width = arcStrokePx, cap = StrokeCap.Round)
                } else {
                    Stroke(
                        width = arcStrokePx,
                        cap = StrokeCap.Butt,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                    )
                }
                drawArc(
                    color = activeArcColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progressFraction,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = activeStroke
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 28.dp)
        ) {
            Text(
                text = dialLabel,
                color = c.inkMuted,
                style = TextStyle(
                    fontFamily = TomoMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp
                )
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = timeText,
                color = c.inkPrimary,
                style = TextStyle(
                    fontFamily = TomoMonoFamily,
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                )
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = contextLabel,
                color = c.inkMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RoundProgressDotsRow(
    completedRounds: Int,
    phase: FocusPhase
) {
    val c = TomoThemeTokens.colors
    val isCycleCompleteOnBreak =
        phase != FocusPhase.WORK && completedRounds > 0 && completedRounds % 4 == 0
    val filledCount = if (isCycleCompleteOnBreak) 4 else completedRounds % 4
    val activeIndex = if (phase == FocusPhase.WORK) filledCount else -1
    val label = if (isCycleCompleteOnBreak) {
        "Round 4/4 · Long Break"
    } else if (phase != FocusPhase.WORK) {
        "Round $filledCount/4 · Break"
    } else {
        "Round ${filledCount + 1}/4"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (i in 0 until 4) {
            val isFilled = i < filledCount
            val isCurrent = i == activeIndex
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (isFilled) c.accent else c.recessed)
                    .border(
                        width = if (isCurrent) 1.5.dp else 1.dp,
                        color = when {
                            isFilled -> c.accent
                            isCurrent -> c.accent
                            else -> c.hairline
                        },
                        shape = CircleShape
                    )
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            color = c.inkMuted,
            style = TextStyle(
                fontFamily = TomoMonoFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum"
            )
        )
    }
}

@Composable
private fun FocusThumbZoneBar(
    activeState: ActiveFocusState,
    effectiveMode: FocusMode,
    effectivePhase: FocusPhase,
    selectedMinutes: Int,
    onStartWork: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStartBreak: () -> Unit,
    onSkipBreak: () -> Unit,
    onEndEarlyClick: () -> Unit
) {
    val c = TomoThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.canvas)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 1.dp, color = c.hairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!activeState.isActive) {
                val startText = if (effectiveMode == FocusMode.POMODORO) {
                    "Start ${selectedMinutes}m Focus"
                } else {
                    "Start Stopwatch"
                }
                TomoPrimaryPillButton(
                    text = startText,
                    onClick = onStartWork,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                )
            } else {
                val isWork = effectivePhase == FocusPhase.WORK
                OutlinedButton(
                    onClick = if (isWork) onEndEarlyClick else onSkipBreak,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, c.hairline),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(52.dp)
                ) {
                    Text(
                        text = if (isWork) "End Early" else "Skip Break",
                        color = c.inkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }

                val isBreakAtStart = !isWork && !activeState.isRunning && activeState.accumulatedSeconds == 0
                val primaryLabel = when {
                    activeState.isRunning -> "Pause"
                    isBreakAtStart -> "Start Break"
                    else -> "Resume"
                }
                Button(
                    onClick = {
                        when {
                            activeState.isRunning -> onPause()
                            isBreakAtStart -> onStartBreak()
                            else -> onResume()
                        }
                    },
                    shape = CircleShape,
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isWork) c.accent else c.inkPrimary,
                        contentColor = if (isWork) c.onAccent else c.surface
                    ),
                    modifier = Modifier
                        .weight(1.1f)
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = if (activeState.isRunning) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = primaryLabel,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun HabitPickerOptionRow(
    title: String,
    subtitle: String,
    iconKey: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = TomoThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) c.recessed else c.surface,
        border = BorderStroke(1.dp, if (selected) c.accent else c.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.canvas)
                    .border(1.dp, c.hairline, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (iconKey != null) {
                    HabitIconView(
                        iconKey = iconKey,
                        contentDescription = null,
                        tint = c.inkPrimary,
                        size = 18.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Timer,
                        contentDescription = null,
                        tint = c.inkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    color = c.inkPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = c.inkMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Selected",
                    tint = c.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun WeeklyFocusBarChart(bars: List<DailyFocusBar>) {
    val c = TomoThemeTokens.colors
    val maxMinutes = (bars.maxOfOrNull { it.minutes } ?: 0).coerceAtLeast(30)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            bars.forEach { bar ->
                val ratio = (bar.minutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = if (bar.minutes > 0) "${bar.minutes}m" else "—",
                        color = if (bar.isToday && bar.minutes > 0) c.accent else c.inkMuted,
                        style = TextStyle(
                            fontFamily = TomoMonoFamily,
                            fontSize = 9.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        val barColor = when {
                            bar.minutes <= 0 -> c.recessed
                            bar.isToday -> c.accent
                            else -> c.inkPrimary.copy(alpha = 0.72f)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .fillMaxHeight(if (bar.minutes <= 0) 0.06f else ratio.coerceAtLeast(0.12f))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(barColor)
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = c.hairline)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            bars.forEach { bar ->
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = bar.dayLabel,
                        color = if (bar.isToday) c.accent else c.inkMuted,
                        style = TextStyle(
                            fontFamily = TomoMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = if (bar.isToday) FontWeight.Bold else FontWeight.Medium
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusTimelineRow(
    session: FocusSession,
    clockFormat: ClockFormat
) {
    val c = TomoThemeTokens.colors
    val startStr = remember(session.startTimeMillis, clockFormat) {
        formatMillisTime(session.startTimeMillis, clockFormat)
    }
    val endStr = remember(session.endTimeMillis, clockFormat) {
        formatMillisTime(session.endTimeMillis, clockFormat)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        // 1dp vertical chronological rail + node
        Column(
            modifier = Modifier.width(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (session.autoLoggedHabit) c.accent else c.inkPrimary)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(44.dp)
                    .background(c.hairline)
            )
        }

        TomoCard(
            cornerRadius = 10.dp,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 4.dp)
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
                        text = session.habitName,
                        color = c.inkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$startStr – $endStr · ${session.mode.name.lowercase().replaceFirstChar { it.uppercase() }}",
                        color = c.inkMuted,
                        style = TextStyle(
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    if (session.note.isNotBlank() && !session.note.startsWith("Focus session (")) {
                        Text(
                            text = session.note,
                            color = c.inkMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = "${session.durationMinutes}m",
                    color = if (session.autoLoggedHabit) c.accent else c.inkPrimary,
                    style = TextStyle(
                        fontFamily = TomoMonoFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
    }
}

private fun formatMmSs(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
