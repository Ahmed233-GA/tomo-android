package com.tomo.habits.feature.focus

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.WindowManager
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
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.PlayArrow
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomo.habits.R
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
import com.tomo.habits.core.ui.components.TomoUiIcons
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
 * Persistent 3B floating mini-bar sitting cleanly above the 3-tab bottom navigation bar.
 * Pause/Resume control enforces >= 48dp touch height.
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
            stringResource(R.string.focus_round_label, (state.completedRounds % 4) + 1)
        } else {
            stringResource(R.string.focus_mode_stopwatch)
        }
        FocusPhase.SHORT_BREAK -> stringResource(R.string.focus_phase_short_break)
        FocusPhase.LONG_BREAK -> stringResource(R.string.focus_phase_long_break)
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
                .padding(horizontal = 12.dp, vertical = 8.dp),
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
                        stringResource(R.string.focus_minibar_running)
                    } else {
                        stringResource(R.string.focus_minibar_paused)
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

            // Raised to >= 48dp touch height
            Surface(
                onClick = onTogglePause,
                shape = CircleShape,
                color = if (isWork) c.accent else c.recessed,
                border = if (isWork) null else BorderStroke(1.dp, c.hairline),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (state.isRunning) {
                        Icon(
                            painter = painterResource(id = TomoUiIcons.Pause),
                            contentDescription = stringResource(R.string.focus_pause),
                            tint = if (isWork) c.onAccent else c.inkPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = stringResource(R.string.focus_resume),
                            tint = if (isWork) c.onAccent else c.inkPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = if (state.isRunning) {
                            stringResource(R.string.focus_pause)
                        } else {
                            stringResource(R.string.focus_resume)
                        },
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
    onSessionSaved: () -> Unit,
    onUpdateBreakDurations: ((shortMinutes: Int, longMinutes: Int) -> Unit)? = null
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
    var showPrefsSheet by remember { mutableStateOf(false) }
    var showEndEarlySheet by remember { mutableStateOf(false) }
    var endEarlyNote by rememberSaveable { mutableStateOf("") }

    val switchBlockedMsg = stringResource(R.string.focus_switch_blocked)
    val undoLabel = stringResource(R.string.common_undo)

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
        selectedHabit?.name ?: stringResource(R.string.focus_standalone)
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
            // Top Header: Back | Habit Switcher Pill | Prefs | Stats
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

                    Surface(
                        onClick = {
                            if (!activeState.isActive) {
                                showHabitPicker = true
                            } else {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        message = switchBlockedMsg,
                                        duration = SnackbarDuration.Short
                                    )
                                }
                            }
                        },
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
                                    painter = painterResource(id = TomoUiIcons.Timer),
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
                                    contentDescription = stringResource(R.string.focus_linked_habit),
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
                    Surface(
                        onClick = { showPrefsSheet = true },
                        shape = CircleShape,
                        color = c.surface,
                        border = BorderStroke(1.dp, c.hairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = TomoUiIcons.Tune),
                                contentDescription = stringResource(R.string.focus_prefs_title),
                                tint = c.inkPrimary,
                                modifier = Modifier.size(18.dp)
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
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_habit_chart),
                                contentDescription = stringResource(R.string.focus_stats_title),
                                tint = c.inkPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Free Gap chip (formatted >= 60m cleanly)
            if (freeGap != null && freeGap.durationMinutes >= 10) {
                Surface(
                    shape = CircleShape,
                    color = c.recessed,
                    border = BorderStroke(1.dp, c.hairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp
                ) {
                    val gapDur = FocusTimerService.formatDurationLocalized(context, freeGap.durationMinutes)
                    Text(
                        text = "${stringResource(R.string.cal_free_gap)} · $gapDur",
                        color = c.accent,
                        style = TextStyle(
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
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
                                text = stringResource(R.string.focus_interrupted_title).uppercase(),
                                color = c.inkMuted,
                                style = TextStyle(
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp
                                )
                            )
                            Text(
                                text = "${formatMmSs(activeState.accumulatedSeconds)} · ${activeState.habitName}",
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
                            TextButton(
                                onClick = { FocusTimerService.discard(context) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.focus_discard), color = c.inkMuted, fontSize = 12.sp)
                            }
                            Surface(
                                onClick = { FocusTimerService.resume(context) },
                                shape = CircleShape,
                                color = c.accent,
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.focus_resume),
                                        color = c.onAccent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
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
                        FocusMode.POMODORO to stringResource(R.string.focus_mode_pomodoro),
                        FocusMode.STOPWATCH to stringResource(R.string.focus_mode_stopwatch)
                    ).forEach { (modeOption, label) ->
                        val selected = effectiveMode == modeOption
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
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
                                    activeState.isActive -> c.inkMuted
                                    else -> c.inkMuted
                                },
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Braun 2dp Dial with drawWithCache & TalkBack semantics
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
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.focus_add_5m),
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
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.focus_skip_break),
                            color = c.inkMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            tint = c.inkMuted,
                            modifier = Modifier.size(14.dp)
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
                                .heightIn(min = 48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = FocusTimerService.formatDurationLocalized(context, mins),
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

            // Compact Focus Preferences Summary Card (opens FocusPreferencesSheet with Keep Awake + Short/Long Break)
            TomoCard(
                onClick = { showPrefsSheet = true },
                cornerRadius = 12.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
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
                            text = stringResource(R.string.focus_prefs_title),
                            color = c.inkPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        val shortLabel = stringResource(R.string.focus_prefs_minutes, settings.focusShortBreakMinutes)
                        val longLabel = stringResource(R.string.focus_prefs_minutes, settings.focusLongBreakMinutes)
                        Text(
                            text = "${stringResource(R.string.focus_prefs_short_break)} $shortLabel · ${stringResource(R.string.focus_prefs_long_break)} $longLabel",
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp
                        )
                    }
                    Icon(
                        painter = painterResource(id = TomoUiIcons.Tune),
                        contentDescription = null,
                        tint = c.inkMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    // Focus Preferences Sheet (Keep Screen Awake + Short Break + Long Break)
    if (showPrefsSheet) {
        FocusPreferencesSheet(
            keepScreenAwake = settings.keepScreenAwakeFocus,
            shortBreakMinutes = settings.focusShortBreakMinutes,
            longBreakMinutes = settings.focusLongBreakMinutes,
            onToggleKeepScreenAwake = onToggleKeepScreenAwake,
            onUpdateBreakDurations = { shortMin, longMin ->
                if (onUpdateBreakDurations != null) {
                    onUpdateBreakDurations(shortMin, longMin)
                } else {
                    scope.launch {
                        val repo = (context.applicationContext as? TomoApplication)
                            ?.container?.settingsRepository
                            ?: SettingsRepository(context.applicationContext)
                        repo.setFocusBreaks(shortMin, longMin)
                    }
                }
            },
            onDismiss = { showPrefsSheet = false }
        )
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
                    text = stringResource(R.string.focus_linked_habit),
                    color = c.inkPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(4.dp))

                HabitPickerOptionRow(
                    title = stringResource(R.string.focus_standalone),
                    subtitle = stringResource(R.string.focus_deep_default),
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
                    items(
                        items = activeHabits,
                        key = { it.id },
                        contentType = { "habit_option" }
                    ) { habit ->
                        HabitPickerOptionRow(
                            title = habit.name,
                            subtitle = habit.effectivePrompt.ifBlank {
                                stringResource(R.string.focus_auto_logs_habit, habit.name)
                            },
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
        val saveDurLabel = FocusTimerService.formatDurationLocalized(context, saveMinutes)
        val discardedMsg = stringResource(R.string.focus_discarded_snackbar, saveDurLabel)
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
                    text = stringResource(R.string.focus_end_early_title),
                    color = c.inkPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = if (activeState.habitId != null) {
                        "$saveDurLabel · ${stringResource(R.string.focus_auto_logs_habit, activeState.habitName)}"
                    } else {
                        saveDurLabel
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
                    label = { Text(stringResource(R.string.today_manual_log_note_label)) },
                    placeholder = { Text(stringResource(R.string.today_manual_log_note_placeholder)) },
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
                    text = stringResource(R.string.focus_save_duration, saveDurLabel),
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
                                    message = discardedMsg,
                                    actionLabel = undoLabel,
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
                            .heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.focus_discard), color = c.inkMuted, fontWeight = FontWeight.Medium)
                    }

                    OutlinedButton(
                        onClick = { showEndEarlySheet = false },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, c.hairline),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.focus_end_early_keep_going), color = c.inkPrimary, fontWeight = FontWeight.SemiBold)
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
private fun FocusPreferencesSheet(
    keepScreenAwake: Boolean,
    shortBreakMinutes: Int,
    longBreakMinutes: Int,
    onToggleKeepScreenAwake: (Boolean) -> Unit,
    onUpdateBreakDurations: (shortMinutes: Int, longMinutes: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var localShort by remember(shortBreakMinutes) { mutableIntStateOf(shortBreakMinutes.coerceIn(1, 30)) }
    var localLong by remember(longBreakMinutes) { mutableIntStateOf(longBreakMinutes.coerceIn(5, 60)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.focus_prefs_title),
                    color = c.inkPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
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

            TomoCard(
                recessed = true,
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
                            text = stringResource(R.string.focus_prefs_keep_awake),
                            color = c.inkPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(R.string.focus_prefs_keep_awake_desc),
                            color = c.inkMuted,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = keepScreenAwake,
                        onCheckedChange = onToggleKeepScreenAwake,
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

            BreakDurationStepperRow(
                label = stringResource(R.string.focus_prefs_short_break),
                minutes = localShort,
                onDecrement = {
                    if (localShort > 1) {
                        localShort -= 1
                        onUpdateBreakDurations(localShort, localLong)
                    }
                },
                onIncrement = {
                    if (localShort < 30) {
                        localShort += 1
                        onUpdateBreakDurations(localShort, localLong)
                    }
                }
            )

            BreakDurationStepperRow(
                label = stringResource(R.string.focus_prefs_long_break),
                minutes = localLong,
                onDecrement = {
                    if (localLong > 5) {
                        localLong = (localLong - 5).coerceAtLeast(5)
                        onUpdateBreakDurations(localShort, localLong)
                    }
                },
                onIncrement = {
                    if (localLong < 60) {
                        localLong = (localLong + 5).coerceAtMost(60)
                        onUpdateBreakDurations(localShort, localLong)
                    }
                }
            )
        }
    }
}

@Composable
private fun BreakDurationStepperRow(
    label: String,
    minutes: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val decDesc = stringResource(R.string.today_counter_decrease)
    val incDesc = stringResource(R.string.today_counter_increase)
    TomoCard(
        recessed = true,
        cornerRadius = 12.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                color = c.inkPrimary,
                fontSize = 14.sp,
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
                            contentDescription = "$decDesc $label",
                            tint = c.inkPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.focus_prefs_minutes, minutes),
                    color = c.inkPrimary,
                    fontFamily = TomoMonoFamily,
                    fontSize = 13.sp,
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
                            contentDescription = "$incDesc $label",
                            tint = c.inkPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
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
    val context = LocalContext.current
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
            item(key = "header", contentType = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.focus_stats_title),
                        color = c.inkPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.common_done), color = c.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Single Mono Summary Strip with formatted >= 60m duration
            item(key = "summary_strip", contentType = "summary") {
                val peakLabel = peakWindow?.label ?: "—"
                val todayDur = FocusTimerService.formatDurationLocalized(context, todaySummary.totalMinutes)
                TomoCard(
                    recessed = true,
                    cornerRadius = 10.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            R.string.focus_stats_summary_strip,
                            todayDur,
                            todaySummary.sessionCount,
                            peakLabel
                        ),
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
                item(key = "empty_state", contentType = "empty") {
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
                                painter = painterResource(id = TomoUiIcons.Timer),
                                contentDescription = null,
                                tint = c.inkMuted,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = stringResource(R.string.detail_no_focus_sessions),
                                color = c.inkPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.focus_stats_no_sessions),
                                color = c.inkMuted,
                                fontSize = 13.sp
                            )
                            TomoPrimaryPillButton(
                                text = stringResource(R.string.focus_stats_start_25m),
                                onClick = onStart25mFocus,
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            } else {
                // Weekly Focus Trend Monochrome Bar Chart
                item(key = "weekly_trend", contentType = "weekly_chart") {
                    TomoCard(
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TomoSectionHeader(
                                title = stringResource(R.string.focus_stats_weekly),
                                modifier = Modifier.semantics { heading() }
                            )
                            WeeklyFocusBarChart(bars = weeklyTrend)
                        }
                    }
                }

                // Most Focused Window Readout
                if (peakWindow != null) {
                    item(key = "peak_window", contentType = "peak_card") {
                        val peakDur = FocusTimerService.formatDurationLocalized(context, peakWindow.totalMinutes)
                        TomoCard(
                            cornerRadius = 12.dp,
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                TomoSectionHeader(
                                    title = stringResource(R.string.focus_stats_peak),
                                    modifier = Modifier.semantics { heading() }
                                )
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
                                        text = "${peakWindow.sharePercent}% · $peakDur",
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
                item(key = "timeline_header", contentType = "section_header") {
                    TomoSectionHeader(
                        title = stringResource(R.string.focus_stats_today),
                        modifier = Modifier.semantics { heading() }
                    )
                }

                if (todaySummary.todaySessionsSorted.isEmpty()) {
                    item(key = "no_today_sessions", contentType = "empty") {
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
                                    text = stringResource(R.string.detail_no_focus_sessions),
                                    color = c.inkMuted,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = onStart25mFocus,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        stringResource(R.string.focus_stats_start_25m),
                                        color = c.accent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(
                        items = todaySummary.todaySessionsSorted,
                        key = { "timeline_${it.id}_${it.startTimeMillis}" },
                        contentType = { "timeline_row" }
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
        FocusPhase.WORK -> if (mode == FocusMode.POMODORO) {
            stringResource(R.string.focus_phase_work).uppercase()
        } else {
            stringResource(R.string.focus_mode_stopwatch).uppercase()
        }
        FocusPhase.SHORT_BREAK -> stringResource(R.string.focus_phase_short_break).uppercase()
        FocusPhase.LONG_BREAK -> stringResource(R.string.focus_phase_long_break).uppercase()
    }
    val contextLabel = when (phase) {
        FocusPhase.WORK -> if (habitId != null) {
            stringResource(R.string.focus_auto_logs_habit, habitName)
        } else {
            stringResource(R.string.focus_standalone)
        }
        FocusPhase.SHORT_BREAK, FocusPhase.LONG_BREAK -> stringResource(R.string.focus_rest_reset)
    }
    val dialA11y = stringResource(R.string.focus_dial_a11y, timeText)

    val tickMuted = c.hairline
    val tickActive = c.inkMuted
    val ringTrack = c.recessed
    val dialBorder = c.inkMuted.copy(alpha = 0.45f)
    val activeArcColor = if (isWork) c.accent else c.inkMuted
    val surfaceBg = c.surface

    Box(
        modifier = Modifier
            .size(260.dp)
            .semantics { contentDescription = "$dialLabel, $dialA11y, $contextLabel" },
        contentAlignment = Alignment.Center
    ) {
        // Cached 60-tick geometry via drawWithCache
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val diameter = size.minDimension
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerRadius = diameter / 2f - 8.dp.toPx()
                    val innerPlateRadius = outerRadius - 14.dp.toPx()
                    val plateStroke = Stroke(width = 2.dp.toPx())
                    val cardinalWidth = 1.75.dp.toPx()
                    val minorWidth = 1.dp.toPx()
                    val cardinalLen = 11.dp.toPx()
                    val minorLen = 6.dp.toPx()

                    val ticks = Array(60) { i ->
                        val angleRad = ((i * 6.0) - 90.0) * PI / 180.0
                        val isCardinal = i % 5 == 0
                        val tickInner = outerRadius - if (isCardinal) cardinalLen else minorLen
                        val cosA = cos(angleRad).toFloat()
                        val sinA = sin(angleRad).toFloat()
                        Triple(
                            Offset(center.x + tickInner * cosA, center.y + tickInner * sinA),
                            Offset(center.x + outerRadius * cosA, center.y + outerRadius * sinA),
                            isCardinal
                        )
                    }

                    val arcRadius = outerRadius - 24.dp.toPx()
                    val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                    val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
                    val arcStrokePx = 3.dp.toPx()
                    val trackStroke = Stroke(width = arcStrokePx, cap = StrokeCap.Butt)
                    val workArcStroke = Stroke(width = arcStrokePx, cap = StrokeCap.Round)
                    val breakArcStroke = Stroke(
                        width = arcStrokePx,
                        cap = StrokeCap.Butt,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                    )

                    onDrawBehind {
                        drawCircle(color = surfaceBg, radius = innerPlateRadius, center = center)
                        drawCircle(color = dialBorder, radius = innerPlateRadius, center = center, style = plateStroke)

                        for (tick in ticks) {
                            drawLine(
                                color = if (tick.third) tickActive else tickMuted,
                                start = tick.first,
                                end = tick.second,
                                strokeWidth = if (tick.third) cardinalWidth else minorWidth,
                                cap = StrokeCap.Butt
                            )
                        }

                        drawArc(
                            color = ringTrack,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = trackStroke
                        )

                        if (progressFraction > 0f) {
                            drawArc(
                                color = activeArcColor,
                                startAngle = -90f,
                                sweepAngle = 360f * progressFraction,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = if (isWork) workArcStroke else breakArcStroke
                            )
                        }
                    }
                }
        )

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
        "${stringResource(R.string.focus_round_label, 4)} · ${stringResource(R.string.focus_phase_long_break)}"
    } else if (phase != FocusPhase.WORK) {
        "${stringResource(R.string.focus_round_label, filledCount.coerceAtLeast(1))} · ${stringResource(R.string.focus_phase_short_break)}"
    } else {
        stringResource(R.string.focus_round_label, filledCount + 1)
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
    val context = LocalContext.current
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
                    val dur = FocusTimerService.formatDurationLocalized(context, selectedMinutes)
                    stringResource(R.string.focus_start_duration, dur)
                } else {
                    stringResource(R.string.focus_start_stopwatch)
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
                        text = if (isWork) {
                            stringResource(R.string.focus_end_early)
                        } else {
                            stringResource(R.string.focus_skip_break)
                        },
                        color = c.inkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }

                val isBreakAtStart = !isWork && !activeState.isRunning && activeState.accumulatedSeconds == 0
                val primaryLabel = when {
                    activeState.isRunning -> stringResource(R.string.focus_pause)
                    isBreakAtStart -> stringResource(R.string.focus_start)
                    else -> stringResource(R.string.focus_resume)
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
                    if (activeState.isRunning) {
                        Icon(
                            painter = painterResource(id = TomoUiIcons.Pause),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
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
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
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
                        painter = painterResource(id = TomoUiIcons.Timer),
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
                    contentDescription = null,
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
    val context = LocalContext.current
    val maxMinutes = (bars.maxOfOrNull { it.minutes } ?: 0).coerceAtLeast(30)

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.semantics(mergeDescendants = true) {}
    ) {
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
                        text = if (bar.minutes > 0) {
                            FocusTimerService.formatDurationLocalized(context, bar.minutes)
                        } else {
                            "—"
                        },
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
    val context = LocalContext.current
    val startStr = remember(session.startTimeMillis, clockFormat) {
        formatMillisTime(session.startTimeMillis, clockFormat)
    }
    val endStr = remember(session.endTimeMillis, clockFormat) {
        formatMillisTime(session.endTimeMillis, clockFormat)
    }
    val modeLabel = if (session.mode == FocusMode.POMODORO) {
        stringResource(R.string.focus_mode_pomodoro)
    } else {
        stringResource(R.string.focus_mode_stopwatch)
    }
    val durLabel = FocusTimerService.formatDurationLocalized(context, session.durationMinutes)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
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
                        text = "\u2066$startStr – $endStr\u2069 · $modeLabel",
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
                    text = durLabel,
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
