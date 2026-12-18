package com.tomo.habits.feature.focus

import android.app.ForegroundServiceStartNotAllowedException
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.tomo.habits.MainActivity
import com.tomo.habits.R
import com.tomo.habits.TomoApplication
import com.tomo.habits.core.data.HabitRepository
import com.tomo.habits.core.data.SettingsRepository
import com.tomo.habits.core.data.TomoDatabase
import com.tomo.habits.core.domain.ActiveFocusState
import com.tomo.habits.core.domain.FocusMode
import com.tomo.habits.core.domain.FocusPhase
import com.tomo.habits.core.domain.FocusSession
import com.tomo.habits.feature.reminders.NotificationChannels
import com.tomo.habits.feature.reminders.NotificationHealthChecker
import com.tomo.habits.widget.refreshTomoWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class FocusTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val stateMutex = Mutex()
    private var completionJob: Job? = null

    private val settingsRepository: SettingsRepository by lazy {
        (applicationContext as? TomoApplication)?.container?.settingsRepository
            ?: SettingsRepository(applicationContext)
    }

    private val habitRepository: HabitRepository by lazy {
        (applicationContext as? TomoApplication)?.container?.habitRepository
            ?: HabitRepository(TomoDatabase.getInstance(applicationContext))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val startedAsForeground = intent?.getBooleanExtra(EXTRA_STARTED_FOREGROUND, false) == true || intent == null
        if (startedAsForeground) {
            promoteForegroundSync(placeholderStateFromIntent(intent))
        }

        serviceScope.launch {
            stateMutex.withLock {
                when (intent?.action) {
                    null -> handleStickyRestartLocked()
                    ACTION_START_WORK -> handleStartWorkLocked(intent)
                    ACTION_START_BREAK -> handleStartBreakLocked(intent)
                    ACTION_PAUSE -> handlePauseLocked()
                    ACTION_RESUME -> handleResumeLocked()
                    ACTION_FINISH_EARLY -> handleFinishEarlyLocked(intent)
                    ACTION_DISCARD -> handleDiscardLocked()
                    ACTION_SKIP_BREAK -> handleSkipBreakLocked()
                    ACTION_ADD_BREAK_MINUTES -> handleAddBreakMinutesLocked(intent)
                    else -> {
                        val current = withContext(Dispatchers.IO) { settingsRepository.getActiveFocusStateOnce() }
                        if (!current.isActive) {
                            stopForegroundAndSelf()
                        }
                    }
                }
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        completionJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun handleStickyRestartLocked() {
        val current = withContext(Dispatchers.IO) { settingsRepository.getActiveFocusStateOnce() }
        if (!current.isActive) {
            stopForegroundAndSelf()
            return
        }
        if (current.isRunning) {
            val isCountdown = current.mode == FocusMode.POMODORO || current.phase != FocusPhase.WORK
            if (isCountdown && current.currentRemainingSeconds(SystemClock.elapsedRealtime()) <= 0) {
                handleBlockCompletedLocked(current)
            } else {
                promoteForegroundSync(current)
                startCompletionWatcher(current)
            }
        } else {
            promoteForegroundSync(current)
        }
    }

    private suspend fun handleStartWorkLocked(intent: Intent) {
        completionJob?.cancel()
        cancelCompletionNotification()

        val rawHabitId = intent.getLongExtra(EXTRA_HABIT_ID, -1L)
        val habitId = rawHabitId.takeIf { it > 0L }
        val habitName = intent.getStringExtra(EXTRA_HABIT_NAME)?.takeIf { it.isNotBlank() } ?: "Deep Focus"
        val mode = intent.getStringExtra(EXTRA_MODE)
            ?.let { runCatching { FocusMode.valueOf(it) }.getOrNull() }
            ?: FocusMode.POMODORO
        val minutes = intent.getIntExtra(EXTRA_MINUTES, 25).coerceIn(1, 180)

        val previous = withContext(Dispatchers.IO) { settingsRepository.getActiveFocusStateOnce() }
        val preservedRounds = if (previous.habitId == habitId && previous.completedRounds in 1..3) {
            previous.completedRounds
        } else {
            0
        }

        val next = ActiveFocusState(
            isActive = true,
            isRunning = true,
            phase = FocusPhase.WORK,
            mode = mode,
            habitId = habitId,
            habitName = habitName,
            targetDurationSeconds = minutes * 60,
            segmentStartElapsedMs = SystemClock.elapsedRealtime(),
            accumulatedSeconds = 0,
            completedRounds = preservedRounds,
            sessionStartedWallMs = System.currentTimeMillis()
        )

        withContext(Dispatchers.IO) {
            settingsRepository.saveActiveFocusState(next)
            runCatching { refreshTomoWidgets(applicationContext) }
        }

        promoteForegroundSync(next)
        startCompletionWatcher(next)
    }

    private suspend fun handleStartBreakLocked(intent: Intent) {
        completionJob?.cancel()
        cancelCompletionNotification()

        val current = withContext(Dispatchers.IO) { settingsRepository.getActiveFocusStateOnce() }
        val isLong = intent.getBooleanExtra(EXTRA_IS_LONG_BREAK, current.phase == FocusPhase.LONG_BREAK)
        val minutes = intent.getIntExtra(
            EXTRA_MINUTES,
            if (isLong) 15 else 5
        ).coerceIn(1, 60)

        val next = current.copy(
            isActive = true,
            isRunning = true,
            phase = if (isLong) FocusPhase.LONG_BREAK else FocusPhase.SHORT_BREAK,
            targetDurationSeconds = minutes * 60,
            segmentStartElapsedMs = SystemClock.elapsedRealtime(),
            accumulatedSeconds = 0
        )

        withContext(Dispatchers.IO) {
            settingsRepository.saveActiveFocusState(next)
            runCatching { refreshTomoWidgets(applicationContext) }
        }

        promoteForegroundSync(next)
        startCompletionWatcher(next)
    }

    private suspend fun handlePauseLocked() {
        completionJob?.cancel()
        val current = withContext(Dispatchers.IO) { settingsRepository.getActiveFocusStateOnce() }
        if (!current.isActive) {
            stopForegroundAndSelf()
            return
        }
        val elapsedSec = current.currentElapsedSeconds(SystemClock.elapsedRealtime())
        val paused = current.copy(
            isRunning = false,
            accumulatedSeconds = elapsedSec,
            segmentStartElapsedMs = 0L
        )
        withContext(Dispatchers.IO) {
            settingsRepository.saveActiveFocusState(paused)
            runCatching { refreshTomoWidgets(applicationContext) }
        }
        promoteForegroundSync(paused)
    }

    private suspend fun handleResumeLocked() {
        val current = withContext(Dispatchers.IO) { settingsRepository.getActiveFocusStateOnce() }
        if (!current.isActive) {
            stopForegroundAndSelf()
            return
        }
        if (current.isRunning) {
            promoteForegroundSync(current)
            startCompletionWatcher(current)
            return
        }

        val resumed = current.copy(
            isRunning = true,
            segmentStartElapsedMs = SystemClock.elapsedRealtime(),
            sessionStartedWallMs = if (current.sessionStartedWallMs > 0L) {
                current.sessionStartedWallMs
            } else {
                System.currentTimeMillis()
            }
        )
        withContext(Dispatchers.IO) {
            settingsRepository.saveActiveFocusState(resumed)
            runCatching { refreshTomoWidgets(applicationContext) }
        }
        promoteForegroundSync(resumed)
        startCompletionWatcher(resumed)
    }

    private suspend fun handleFinishEarlyLocked(intent: Intent) {
        completionJob?.cancel()
        val saveSession = intent.getBooleanExtra(EXTRA_SAVE_SESSION, true)
        val note = intent.getStringExtra(EXTRA_NOTE).orEmpty().trim()
        val current = withContext(Dispatchers.IO) { settingsRepository.getActiveFocusStateOnce() }
        val elapsedSec = current.currentElapsedSeconds(SystemClock.elapsedRealtime())

        withContext(Dispatchers.IO) {
            if (saveSession && current.isActive && current.phase == FocusPhase.WORK && elapsedSec >= 60) {
                val durationMin = (elapsedSec / 60.0).roundToInt().coerceAtLeast(1)
                val endWall = System.currentTimeMillis()
                val startWall = if (current.sessionStartedWallMs > 0L) {
                    current.sessionStartedWallMs
                } else {
                    endWall - elapsedSec * 1000L
                }
                habitRepository.recordFocusSession(
                    FocusSession(
                        habitId = current.habitId,
                        habitName = current.habitName,
                        mode = current.mode,
                        startTimeMillis = startWall,
                        endTimeMillis = endWall,
                        durationMinutes = durationMin,
                        autoLoggedHabit = current.habitId != null,
                        note = note.ifBlank { "Focus session (${durationMin}m)" }
                    )
                )
            }
            settingsRepository.clearActiveFocusState()
            runCatching { refreshTomoWidgets(applicationContext) }
        }
        cancelCompletionNotification()
        stopForegroundAndSelf()
    }

    private suspend fun handleDiscardLocked() {
        completionJob?.cancel()
        withContext(Dispatchers.IO) {
            settingsRepository.clearActiveFocusState()
            runCatching { refreshTomoWidgets(applicationContext) }
        }
        cancelCompletionNotification()
        stopForegroundAndSelf()
    }

    private suspend fun handleSkipBreakLocked() {
        completionJob?.cancel()
        val current = withContext(Dispatchers.IO) { settingsRepository.getActiveFocusStateOnce() }
        val nextRounds = if (current.completedRounds >= 4) 0 else current.completedRounds
        val cleared = ActiveFocusState(
            isActive = false,
            isRunning = false,
            phase = FocusPhase.WORK,
            mode = current.mode,
            habitId = current.habitId,
            habitName = current.habitName,
            targetDurationSeconds = 25 * 60,
            segmentStartElapsedMs = 0L,
            accumulatedSeconds = 0,
            completedRounds = nextRounds,
            sessionStartedWallMs = 0L
        )
        withContext(Dispatchers.IO) {
            settingsRepository.saveActiveFocusState(cleared)
            runCatching { refreshTomoWidgets(applicationContext) }
        }
        cancelCompletionNotification()
        stopForegroundAndSelf()
    }

    private suspend fun handleAddBreakMinutesLocked(intent: Intent) {
        val addMinutes = intent.getIntExtra(EXTRA_MINUTES, 5).coerceIn(1, 30)
        val current = withContext(Dispatchers.IO) { settingsRepository.getActiveFocusStateOnce() }
        if (!current.isActive || current.phase == FocusPhase.WORK) {
            if (!current.isActive) stopForegroundAndSelf()
            return
        }
        val updated = current.copy(
            targetDurationSeconds = (current.targetDurationSeconds + addMinutes * 60).coerceAtMost(90 * 60)
        )
        withContext(Dispatchers.IO) {
            settingsRepository.saveActiveFocusState(updated)
            runCatching { refreshTomoWidgets(applicationContext) }
        }
        promoteForegroundSync(updated)
        if (updated.isRunning) {
            startCompletionWatcher(updated)
        }
    }

    private fun startCompletionWatcher(state: ActiveFocusState) {
        completionJob?.cancel()
        val isCountdown = state.mode == FocusMode.POMODORO || state.phase != FocusPhase.WORK
        if (!state.isActive || !state.isRunning || !isCountdown) return

        completionJob = serviceScope.launch {
            while (isActive) {
                val nowElapsed = SystemClock.elapsedRealtime()
                val liveDeltaMs = if (state.segmentStartElapsedMs > 0L) {
                    (nowElapsed - state.segmentStartElapsedMs).coerceAtLeast(0L)
                } else {
                    0L
                }
                val elapsedMs = state.accumulatedSeconds * 1000L + liveDeltaMs
                val remainingMs = (state.targetDurationSeconds * 1000L) - elapsedMs
                if (remainingMs <= 0L) {
                    stateMutex.withLock {
                        val latest = withContext(Dispatchers.IO) { settingsRepository.getActiveFocusStateOnce() }
                        val latestCountdown = latest.mode == FocusMode.POMODORO || latest.phase != FocusPhase.WORK
                        if (latest.isActive && latest.isRunning && latestCountdown &&
                            latest.currentRemainingSeconds(SystemClock.elapsedRealtime()) <= 0
                        ) {
                            handleBlockCompletedLocked(latest)
                        }
                    }
                    break
                }
                delay(remainingMs.coerceIn(250L, 5_000L))
            }
        }
    }

    private suspend fun handleBlockCompletedLocked(state: ActiveFocusState) {
        val settings = withContext(Dispatchers.IO) { settingsRepository.getSettingsOnce() }

        if (state.phase == FocusPhase.WORK) {
            val durationMin = (state.targetDurationSeconds / 60.0).roundToInt().coerceAtLeast(1)
            val endWall = System.currentTimeMillis()
            val startWall = if (state.sessionStartedWallMs > 0L) {
                state.sessionStartedWallMs
            } else {
                endWall - state.targetDurationSeconds * 1000L
            }

            withContext(Dispatchers.IO) {
                habitRepository.recordFocusSession(
                    FocusSession(
                        habitId = state.habitId,
                        habitName = state.habitName,
                        mode = state.mode,
                        startTimeMillis = startWall,
                        endTimeMillis = endWall,
                        durationMinutes = durationMin,
                        autoLoggedHabit = state.habitId != null,
                        note = "Focus session (${durationMin}m)"
                    )
                )
            }

            val nextCompletedRounds = state.completedRounds + 1
            val isLongBreak = nextCompletedRounds % 4 == 0
            val nextBreakPhase = if (isLongBreak) FocusPhase.LONG_BREAK else FocusPhase.SHORT_BREAK
            val breakMinutes = if (isLongBreak) settings.focusLongBreakMinutes else settings.focusShortBreakMinutes

            val nextState = ActiveFocusState(
                isActive = true,
                isRunning = false,
                phase = nextBreakPhase,
                mode = state.mode,
                habitId = state.habitId,
                habitName = state.habitName,
                targetDurationSeconds = breakMinutes * 60,
                segmentStartElapsedMs = 0L,
                accumulatedSeconds = 0,
                completedRounds = nextCompletedRounds,
                sessionStartedWallMs = 0L
            )

            withContext(Dispatchers.IO) {
                settingsRepository.saveActiveFocusState(nextState)
                runCatching { refreshTomoWidgets(applicationContext) }
            }

            stopForegroundAndSelf()
            postWorkCompleteNotification(
                state = nextState,
                completedMinutes = durationMin,
                breakMinutes = breakMinutes,
                isLongBreak = isLongBreak,
                soundId = settings.notificationSoundId,
                hapticsEnabled = settings.hapticsEnabled
            )
        } else {
            val nextRounds = if (state.completedRounds >= 4) 0 else state.completedRounds
            val nextState = ActiveFocusState(
                isActive = false,
                isRunning = false,
                phase = FocusPhase.WORK,
                mode = state.mode,
                habitId = state.habitId,
                habitName = state.habitName,
                targetDurationSeconds = 25 * 60,
                segmentStartElapsedMs = 0L,
                accumulatedSeconds = 0,
                completedRounds = nextRounds,
                sessionStartedWallMs = 0L
            )

            withContext(Dispatchers.IO) {
                settingsRepository.saveActiveFocusState(nextState)
                runCatching { refreshTomoWidgets(applicationContext) }
            }

            stopForegroundAndSelf()
            postBreakCompleteNotification(
                habitId = state.habitId,
                habitName = state.habitName,
                soundId = settings.notificationSoundId,
                hapticsEnabled = settings.hapticsEnabled
            )
        }
    }

    private fun promoteForegroundSync(state: ActiveFocusState) {
        val notification = buildOngoingNotification(state)
        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, ONGOING_NOTIFICATION_ID, notification, fgsType)
        } catch (t: Throwable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && t is ForegroundServiceStartNotAllowedException) {
                Log.w(TAG, "ForegroundServiceStartNotAllowedException; persisting state cleanly: ${t.message}")
            } else {
                Log.w(TAG, "startForeground fallback (${t.javaClass.simpleName}): ${t.message}")
            }
            if (NotificationHealthChecker.isPostNotificationsGranted(this)) {
                runCatching {
                    NotificationManagerCompat.from(this).notify(ONGOING_NOTIFICATION_ID, notification)
                }
            }
        }
    }

    private fun stopForegroundAndSelf() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        runCatching {
            NotificationManagerCompat.from(this).cancel(ONGOING_NOTIFICATION_ID)
        }
        stopSelf()
    }

    private fun buildOngoingNotification(state: ActiveFocusState): android.app.Notification {
        val channelId = NotificationChannels.ensureFocusOngoingChannel(this)
        val nowElapsed = SystemClock.elapsedRealtime()
        val isCountdown = state.mode == FocusMode.POMODORO || state.phase != FocusPhase.WORK
        val liveDeltaMs = if (state.isRunning && state.segmentStartElapsedMs > 0L) {
            (nowElapsed - state.segmentStartElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val elapsedMs = state.accumulatedSeconds * 1000L + liveDeltaMs
        val remainingMs = ((state.targetDurationSeconds * 1000L) - elapsedMs).coerceAtLeast(0L)

        val title = when (state.phase) {
            FocusPhase.WORK -> if (state.mode == FocusMode.POMODORO) {
                "${state.habitName} · Round ${(state.completedRounds % 4) + 1}/4"
            } else {
                "${state.habitName} · Stopwatch"
            }
            FocusPhase.SHORT_BREAK -> "Short Break · ${state.habitName}"
            FocusPhase.LONG_BREAK -> "Long Break · ${state.habitName}"
        }

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_tomo)
            .setContentTitle(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openWorkspacePendingIntent(state.habitId))

        if (state.isRunning) {
            val whenMillis = if (isCountdown) {
                System.currentTimeMillis() + remainingMs
            } else {
                System.currentTimeMillis() - elapsedMs
            }
            val runningText = when (state.phase) {
                FocusPhase.WORK -> if (state.habitId != null) "Focus running · Auto-logs on completion" else "Focus running"
                FocusPhase.SHORT_BREAK, FocusPhase.LONG_BREAK -> "Rest & reset"
            }
            builder
                .setContentText(runningText)
                .setShowWhen(true)
                .setWhen(whenMillis)
                .setUsesChronometer(true)
                .setChronometerCountDown(isCountdown)
                .addAction(
                    0,
                    "Pause",
                    serviceActionPendingIntent(
                        reqCode = REQ_PAUSE,
                        intent = Intent(this, FocusTimerService::class.java).apply {
                            action = ACTION_PAUSE
                            putExtra(EXTRA_STARTED_FOREGROUND, true)
                        }
                    )
                )
        } else {
            val displaySeconds = if (isCountdown) {
                state.currentRemainingSeconds(nowElapsed)
            } else {
                state.currentElapsedSeconds(nowElapsed)
            }
            builder
                .setContentText("Paused · ${formatMmSs(displaySeconds)}")
                .setShowWhen(false)
                .setUsesChronometer(false)
                .addAction(
                    0,
                    "Resume",
                    serviceActionPendingIntent(
                        reqCode = REQ_RESUME,
                        intent = Intent(this, FocusTimerService::class.java).apply {
                            action = ACTION_RESUME
                            putExtra(EXTRA_STARTED_FOREGROUND, true)
                        }
                    )
                )
        }

        val endActionLabel = if (state.phase == FocusPhase.WORK) "Finish" else "Skip Break"
        val endActionIntent = Intent(this, FocusTimerService::class.java).apply {
            action = if (state.phase == FocusPhase.WORK) ACTION_FINISH_EARLY else ACTION_SKIP_BREAK
            putExtra(EXTRA_SAVE_SESSION, true)
            putExtra(EXTRA_STARTED_FOREGROUND, true)
        }
        builder.addAction(
            0,
            endActionLabel,
            serviceActionPendingIntent(reqCode = REQ_FINISH, intent = endActionIntent)
        )

        return builder.build()
    }

    private fun postWorkCompleteNotification(
        state: ActiveFocusState,
        completedMinutes: Int,
        breakMinutes: Int,
        isLongBreak: Boolean,
        soundId: String,
        hapticsEnabled: Boolean
    ) {
        if (!NotificationHealthChecker.isPostNotificationsGranted(this)) return
        val channelId = NotificationChannels.ensureFocusCompleteChannel(this, soundId, hapticsEnabled)
        val roundNum = ((state.completedRounds - 1).coerceAtLeast(0) % 4) + 1
        val breakLabel = if (isLongBreak) "Long Break" else "Short Break"
        val body = buildString {
            append(state.habitName)
            append(" · Round ")
            append(roundNum)
            append("/4")
            if (state.habitId != null) append(" · Logged")
        }

        val startBreakIntent = Intent(this, FocusTimerService::class.java).apply {
            action = ACTION_START_BREAK
            putExtra(EXTRA_IS_LONG_BREAK, isLongBreak)
            putExtra(EXTRA_MINUTES, breakMinutes)
            putExtra(EXTRA_STARTED_FOREGROUND, true)
        }
        val skipBreakIntent = Intent(this, FocusTimerService::class.java).apply {
            action = ACTION_SKIP_BREAK
            putExtra(EXTRA_STARTED_FOREGROUND, true)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_tomo)
            .setContentTitle("Focus complete · ${completedMinutes}m")
            .setContentText(body)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openWorkspacePendingIntent(state.habitId))
            .addAction(
                0,
                "Start ${breakMinutes}m $breakLabel",
                serviceActionPendingIntent(REQ_START_BREAK, startBreakIntent)
            )
            .addAction(
                0,
                "Skip",
                serviceActionPendingIntent(REQ_SKIP_BREAK, skipBreakIntent)
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(this).notify(COMPLETE_NOTIFICATION_ID, notification)
        }
    }

    private fun postBreakCompleteNotification(
        habitId: Long?,
        habitName: String,
        soundId: String,
        hapticsEnabled: Boolean
    ) {
        if (!NotificationHealthChecker.isPostNotificationsGranted(this)) return
        val channelId = NotificationChannels.ensureFocusCompleteChannel(this, soundId, hapticsEnabled)
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_tomo)
            .setContentTitle("Break complete")
            .setContentText("Ready for your next focus block · $habitName")
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openWorkspacePendingIntent(habitId))
            .build()

        runCatching {
            NotificationManagerCompat.from(this).notify(COMPLETE_NOTIFICATION_ID, notification)
        }
    }

    private fun cancelCompletionNotification() {
        runCatching {
            NotificationManagerCompat.from(this).cancel(COMPLETE_NOTIFICATION_ID)
        }
    }

    private fun openWorkspacePendingIntent(habitId: Long?): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_FOCUS_WORKSPACE, true)
            if (habitId != null && habitId > 0L) {
                putExtra(EXTRA_HABIT_ID, habitId)
            }
        }
        return PendingIntent.getActivity(
            this,
            REQ_OPEN_WORKSPACE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun serviceActionPendingIntent(reqCode: Int, intent: Intent): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getForegroundService(this, reqCode, intent, flags)
    }

    private fun placeholderStateFromIntent(intent: Intent?): ActiveFocusState {
        if (intent == null) return ActiveFocusState(isActive = true, isRunning = false)
        val rawHabitId = intent.getLongExtra(EXTRA_HABIT_ID, -1L).takeIf { it > 0L }
        val habitName = intent.getStringExtra(EXTRA_HABIT_NAME)?.takeIf { it.isNotBlank() } ?: "Deep Focus"
        val mode = intent.getStringExtra(EXTRA_MODE)
            ?.let { runCatching { FocusMode.valueOf(it) }.getOrNull() }
            ?: FocusMode.POMODORO
        val phase = when (intent.action) {
            ACTION_START_BREAK -> if (intent.getBooleanExtra(EXTRA_IS_LONG_BREAK, false)) {
                FocusPhase.LONG_BREAK
            } else {
                FocusPhase.SHORT_BREAK
            }
            else -> FocusPhase.WORK
        }
        val mins = intent.getIntExtra(EXTRA_MINUTES, 25).coerceIn(1, 180)
        return ActiveFocusState(
            isActive = true,
            isRunning = intent.action == ACTION_START_WORK || intent.action == ACTION_START_BREAK || intent.action == ACTION_RESUME,
            phase = phase,
            mode = mode,
            habitId = rawHabitId,
            habitName = habitName,
            targetDurationSeconds = mins * 60,
            segmentStartElapsedMs = SystemClock.elapsedRealtime()
        )
    }

    companion object {
        private const val TAG = "FocusTimerService"

        const val ONGOING_NOTIFICATION_ID = 4201
        const val COMPLETE_NOTIFICATION_ID = 4202
        const val EXTRA_OPEN_FOCUS_WORKSPACE = "extra_open_quick_focus"

        private const val ACTION_START_WORK = "com.tomo.habits.focus.ACTION_START_WORK"
        private const val ACTION_START_BREAK = "com.tomo.habits.focus.ACTION_START_BREAK"
        private const val ACTION_PAUSE = "com.tomo.habits.focus.ACTION_PAUSE"
        private const val ACTION_RESUME = "com.tomo.habits.focus.ACTION_RESUME"
        private const val ACTION_FINISH_EARLY = "com.tomo.habits.focus.ACTION_FINISH_EARLY"
        private const val ACTION_DISCARD = "com.tomo.habits.focus.ACTION_DISCARD"
        private const val ACTION_SKIP_BREAK = "com.tomo.habits.focus.ACTION_SKIP_BREAK"
        private const val ACTION_ADD_BREAK_MINUTES = "com.tomo.habits.focus.ACTION_ADD_BREAK_MINUTES"

        private const val EXTRA_HABIT_ID = "extra_focus_habit_id"
        private const val EXTRA_HABIT_NAME = "extra_focus_habit_name"
        private const val EXTRA_MODE = "extra_focus_mode"
        private const val EXTRA_MINUTES = "extra_focus_minutes"
        private const val EXTRA_IS_LONG_BREAK = "extra_focus_is_long_break"
        private const val EXTRA_SAVE_SESSION = "extra_focus_save_session"
        private const val EXTRA_NOTE = "extra_focus_note"
        private const val EXTRA_STARTED_FOREGROUND = "extra_focus_started_foreground"

        private const val REQ_OPEN_WORKSPACE = 4210
        private const val REQ_PAUSE = 4211
        private const val REQ_RESUME = 4212
        private const val REQ_FINISH = 4213
        private const val REQ_START_BREAK = 4214
        private const val REQ_SKIP_BREAK = 4215

        private val fallbackScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun startWork(
            context: Context,
            habitId: Long?,
            habitName: String,
            mode: FocusMode,
            minutes: Int
        ) {
            val safeMinutes = minutes.coerceIn(1, 180)
            val safeName = habitName.ifBlank { "Deep Focus" }
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START_WORK
                putExtra(EXTRA_HABIT_ID, habitId ?: -1L)
                putExtra(EXTRA_HABIT_NAME, safeName)
                putExtra(EXTRA_MODE, mode.name)
                putExtra(EXTRA_MINUTES, safeMinutes)
                putExtra(EXTRA_STARTED_FOREGROUND, true)
            }
            dispatchServiceIntent(context, intent, requiresForeground = true) {
                val repo = settingsRepo(context)
                val prev = repo.getActiveFocusStateOnce()
                val rounds = if (prev.habitId == habitId && prev.completedRounds in 1..3) prev.completedRounds else 0
                repo.saveActiveFocusState(
                    ActiveFocusState(
                        isActive = true,
                        isRunning = true,
                        phase = FocusPhase.WORK,
                        mode = mode,
                        habitId = habitId,
                        habitName = safeName,
                        targetDurationSeconds = safeMinutes * 60,
                        segmentStartElapsedMs = SystemClock.elapsedRealtime(),
                        accumulatedSeconds = 0,
                        completedRounds = rounds,
                        sessionStartedWallMs = System.currentTimeMillis()
                    )
                )
            }
        }

        fun startBreak(context: Context, isLong: Boolean, minutes: Int) {
            val safeMinutes = minutes.coerceIn(1, 60)
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START_BREAK
                putExtra(EXTRA_IS_LONG_BREAK, isLong)
                putExtra(EXTRA_MINUTES, safeMinutes)
                putExtra(EXTRA_STARTED_FOREGROUND, true)
            }
            dispatchServiceIntent(context, intent, requiresForeground = true) {
                val repo = settingsRepo(context)
                val current = repo.getActiveFocusStateOnce()
                repo.saveActiveFocusState(
                    current.copy(
                        isActive = true,
                        isRunning = true,
                        phase = if (isLong) FocusPhase.LONG_BREAK else FocusPhase.SHORT_BREAK,
                        targetDurationSeconds = safeMinutes * 60,
                        segmentStartElapsedMs = SystemClock.elapsedRealtime(),
                        accumulatedSeconds = 0
                    )
                )
            }
        }

        fun pause(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_PAUSE
            }
            dispatchServiceIntent(context, intent, requiresForeground = false) {
                val repo = settingsRepo(context)
                val current = repo.getActiveFocusStateOnce()
                if (current.isActive) {
                    val elapsed = current.currentElapsedSeconds(SystemClock.elapsedRealtime())
                    repo.saveActiveFocusState(
                        current.copy(
                            isRunning = false,
                            accumulatedSeconds = elapsed,
                            segmentStartElapsedMs = 0L
                        )
                    )
                }
            }
        }

        fun resume(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_RESUME
                putExtra(EXTRA_STARTED_FOREGROUND, true)
            }
            dispatchServiceIntent(context, intent, requiresForeground = true) {
                val repo = settingsRepo(context)
                val current = repo.getActiveFocusStateOnce()
                if (current.isActive && !current.isRunning) {
                    repo.saveActiveFocusState(
                        current.copy(
                            isRunning = true,
                            segmentStartElapsedMs = SystemClock.elapsedRealtime()
                        )
                    )
                }
            }
        }

        fun finishEarly(context: Context, saveSession: Boolean, note: String = "") {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_FINISH_EARLY
                putExtra(EXTRA_SAVE_SESSION, saveSession)
                putExtra(EXTRA_NOTE, note)
            }
            dispatchServiceIntent(context, intent, requiresForeground = false) {
                val repo = settingsRepo(context)
                val current = repo.getActiveFocusStateOnce()
                val elapsed = current.currentElapsedSeconds(SystemClock.elapsedRealtime())
                if (saveSession && current.isActive && current.phase == FocusPhase.WORK && elapsed >= 60) {
                    val durationMin = (elapsed / 60.0).roundToInt().coerceAtLeast(1)
                    val endWall = System.currentTimeMillis()
                    val startWall = if (current.sessionStartedWallMs > 0L) {
                        current.sessionStartedWallMs
                    } else {
                        endWall - elapsed * 1000L
                    }
                    habitRepo(context).recordFocusSession(
                        FocusSession(
                            habitId = current.habitId,
                            habitName = current.habitName,
                            mode = current.mode,
                            startTimeMillis = startWall,
                            endTimeMillis = endWall,
                            durationMinutes = durationMin,
                            autoLoggedHabit = current.habitId != null,
                            note = note.trim().ifBlank { "Focus session (${durationMin}m)" }
                        )
                    )
                }
                repo.clearActiveFocusState()
            }
        }

        fun discard(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_DISCARD
            }
            dispatchServiceIntent(context, intent, requiresForeground = false) {
                settingsRepo(context).clearActiveFocusState()
            }
        }

        fun skipBreak(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_SKIP_BREAK
            }
            dispatchServiceIntent(context, intent, requiresForeground = false) {
                val repo = settingsRepo(context)
                val current = repo.getActiveFocusStateOnce()
                val nextRounds = if (current.completedRounds >= 4) 0 else current.completedRounds
                repo.saveActiveFocusState(
                    ActiveFocusState(
                        isActive = false,
                        phase = FocusPhase.WORK,
                        mode = current.mode,
                        habitId = current.habitId,
                        habitName = current.habitName,
                        completedRounds = nextRounds
                    )
                )
            }
        }

        fun addBreakMinutes(context: Context, minutes: Int) {
            val safeMinutes = minutes.coerceIn(1, 30)
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_ADD_BREAK_MINUTES
                putExtra(EXTRA_MINUTES, safeMinutes)
            }
            dispatchServiceIntent(context, intent, requiresForeground = false) {
                val repo = settingsRepo(context)
                val current = repo.getActiveFocusStateOnce()
                if (current.isActive && current.phase != FocusPhase.WORK) {
                    repo.saveActiveFocusState(
                        current.copy(
                            targetDurationSeconds = (current.targetDurationSeconds + safeMinutes * 60).coerceAtMost(90 * 60)
                        )
                    )
                }
            }
        }

        private fun dispatchServiceIntent(
            context: Context,
            intent: Intent,
            requiresForeground: Boolean,
            fallbackPersist: suspend () -> Unit
        ) {
            val appContext = context.applicationContext
            try {
                if (requiresForeground) {
                    ContextCompat.startForegroundService(appContext, intent)
                } else {
                    appContext.startService(intent)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Service dispatch fallback (${intent.action}): ${t.message}")
                fallbackScope.launch {
                    runCatching {
                        fallbackPersist()
                        refreshTomoWidgets(appContext)
                    }
                }
            }
        }

        private fun settingsRepo(context: Context): SettingsRepository =
            (context.applicationContext as? TomoApplication)?.container?.settingsRepository
                ?: SettingsRepository(context.applicationContext)

        private fun habitRepo(context: Context): HabitRepository =
            (context.applicationContext as? TomoApplication)?.container?.habitRepository
                ?: HabitRepository(TomoDatabase.getInstance(context.applicationContext))

        internal fun formatMmSs(totalSeconds: Int): String {
            val safe = totalSeconds.coerceAtLeast(0)
            val mins = safe / 60
            val secs = safe % 60
            return "%02d:%02d".format(mins, secs)
        }
    }
}
