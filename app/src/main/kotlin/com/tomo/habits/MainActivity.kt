package com.tomo.habits

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomo.habits.core.cloud.CloudAccountSession
import com.tomo.habits.core.data.BackupSerializer
import com.tomo.habits.core.domain.ActiveFocusState
import com.tomo.habits.core.domain.AppSettings
import com.tomo.habits.core.domain.CalendarEventBlock
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.FreeGapScanner
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.HabitReminder
import com.tomo.habits.core.domain.NotificationMode
import com.tomo.habits.core.domain.ScheduleType
import com.tomo.habits.core.ui.components.TomoIcon4Emblem
import com.tomo.habits.core.ui.components.TomoPrimaryPillButton
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoTheme
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import com.tomo.habits.feature.calendar.CalendarScreen
import com.tomo.habits.feature.calendar.DeviceCalendar
import com.tomo.habits.feature.detail.HabitDetailScreen
import com.tomo.habits.feature.focus.ActiveFocusMiniBar
import com.tomo.habits.feature.focus.FocusStatsCalculator
import com.tomo.habits.feature.focus.FocusTimerService
import com.tomo.habits.feature.focus.FocusWorkspaceScreen
import com.tomo.habits.feature.onboarding.OnboardingTourScreen
import com.tomo.habits.feature.onboarding.WelcomeSignInScreen
import com.tomo.habits.feature.reminders.NotificationHealthChecker
import com.tomo.habits.feature.reminders.ReminderAlarmReceiver
import com.tomo.habits.feature.reminders.ReminderOverlayActivity
import com.tomo.habits.feature.settings.AppUpdateInfo
import com.tomo.habits.feature.settings.AppUpdateManager
import com.tomo.habits.feature.settings.SettingsScreen
import com.tomo.habits.feature.today.CreateEditHabitSheet
import com.tomo.habits.feature.today.TodayScreen
import com.tomo.habits.widget.EXTRA_OPEN_QUICK_FOCUS
import com.tomo.habits.widget.refreshTomoWidgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

enum class TomoTab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Outlined.CheckCircle),
    CALENDAR("Calendar", Icons.Outlined.CalendarMonth),
    SETTINGS("Settings", Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {

    private var deepLinkFocusHabitId by mutableStateOf<Long?>(null)
    private var deepLinkFocusMinutes by mutableIntStateOf(25)
    private var deepLinkOpenQuickFocus by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeFocusDeepLink(intent)

        val container = (application as TomoApplication).container

        setContent {
            val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
            val cloudSession by container.settingsRepository.cloudSessionFlow.collectAsState(initial = CloudAccountSession())

            TomoTheme(themeMode = settings.themeMode) {
                TomoRootScreen(
                    container = container,
                    settings = settings,
                    cloudSession = cloudSession,
                    focusDeepLinkHabitId = deepLinkFocusHabitId,
                    focusDeepLinkMinutes = deepLinkFocusMinutes,
                    openQuickFocusDeepLink = deepLinkOpenQuickFocus,
                    onConsumeFocusDeepLink = {
                        deepLinkFocusHabitId = null
                        deepLinkOpenQuickFocus = false
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeFocusDeepLink(intent)
    }

    private fun consumeFocusDeepLink(intent: Intent?) {
        val habitId = intent?.getLongExtra(ReminderOverlayActivity.EXTRA_OPEN_FOCUS_HABIT_ID, -1L) ?: -1L
        if (habitId > 0L) {
            deepLinkFocusHabitId = habitId
            deepLinkFocusMinutes = intent?.getIntExtra(ReminderOverlayActivity.EXTRA_FOCUS_MINUTES, 15) ?: 15
            deepLinkOpenQuickFocus = true
        } else if (intent?.getBooleanExtra(EXTRA_OPEN_QUICK_FOCUS, false) == true) {
            deepLinkOpenQuickFocus = true
        }
    }
}

@Composable
private fun TomoRootScreen(
    container: TomoAppContainer,
    settings: AppSettings,
    cloudSession: CloudAccountSession,
    focusDeepLinkHabitId: Long?,
    focusDeepLinkMinutes: Int,
    openQuickFocusDeepLink: Boolean,
    onConsumeFocusDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = TomoThemeTokens.colors

    var welcomeStage by rememberSaveable { mutableStateOf(false) }
    var showStandaloneSignIn by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(settings.hasCompletedOnboarding) {
        if (!settings.hasCompletedOnboarding) {
            welcomeStage = false
        }
    }

    if (!settings.hasCompletedOnboarding) {
        if (!welcomeStage) {
            OnboardingTourScreen(onFinished = { welcomeStage = true })
        } else {
            WelcomeSignInScreen(
                cloudSyncManager = container.cloudSyncManager,
                settingsRepository = container.settingsRepository,
                habitRepository = container.habitRepository,
                onEnteredApp = {
                    scope.launch { refreshTomoWidgets(context) }
                }
            )
        }
        return
    }

    if (showStandaloneSignIn) {
        WelcomeSignInScreen(
            cloudSyncManager = container.cloudSyncManager,
            settingsRepository = container.settingsRepository,
            habitRepository = container.habitRepository,
            onEnteredApp = {
                showStandaloneSignIn = false
                scope.launch { refreshTomoWidgets(context) }
            }
        )
        return
    }

    // Main app data streams
    val habits by container.habitRepository.observeAllHabits().collectAsState(initial = emptyList())
    val archivedHabits by container.habitRepository.observeArchivedHabits().collectAsState(initial = emptyList())
    val allEntries by container.habitRepository.observeAllEntries().collectAsState(initial = emptyList())
    val allReminders by container.habitRepository.observeAllEnabledReminders().collectAsState(initial = emptyList())
    val focusSessions by container.habitRepository.observeFocusSessions().collectAsState(initial = emptyList())
    val activeFocusState by container.settingsRepository.activeFocusStateFlow.collectAsState(initial = ActiveFocusState())

    val todayFocusMinutes = remember(focusSessions) {
        FocusStatsCalculator.todayFocusSummary(focusSessions).totalMinutes
    }

    val entriesByHabit = remember(allEntries) {
        allEntries.groupBy { it.habitId }.mapValues { (_, list) -> list.associateBy { it.epochDay } }
    }
    val remindersByHabit = remember(allReminders) {
        allReminders.groupBy { it.habitId }
    }

    var selectedTab by rememberSaveable { mutableStateOf(TomoTab.TODAY) }
    var detailHabitId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showFocusWorkspace by rememberSaveable { mutableStateOf(false) }
    var focusHabitId by rememberSaveable { mutableStateOf<Long?>(null) }
    var focusInitialMinutes by rememberSaveable { mutableIntStateOf(25) }

    var showHabitSheet by rememberSaveable { mutableStateOf(false) }
    var editingHabitId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingHabitReminders by remember { mutableStateOf<List<HabitReminder>>(emptyList()) }

    // Calendar & notification permissions/state
    var hasReadCal by remember { mutableStateOf(container.calendarSyncManager.hasReadPermission()) }
    var hasWriteCal by remember { mutableStateOf(container.calendarSyncManager.hasWritePermission()) }
    var canPostNotifications by remember { mutableStateOf(NotificationHealthChecker.isPostNotificationsGranted(context)) }
    var canExactAlarm by remember { mutableStateOf(NotificationHealthChecker.canScheduleExactAlarms(context)) }

    var deviceCalendars by remember { mutableStateOf<List<DeviceCalendar>>(emptyList()) }
    var calendarEvents by remember { mutableStateOf<List<CalendarEventBlock>>(emptyList()) }
    var calendarRefreshTick by remember { mutableIntStateOf(0) }

    var settingsStatusMessage by remember { mutableStateOf<String?>(null) }
    var pendingUpdateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var initialCloudPullDone by remember(cloudSession.userId) { mutableStateOf(!cloudSession.isSignedIn) }
    var suppressNextAutoPush by remember { mutableStateOf(false) }

    // 2-Way MCP & Cloud Auto-Pull on launch when signed in
    LaunchedEffect(cloudSession.isSignedIn, cloudSession.userId) {
        if (!cloudSession.isSignedIn) {
            initialCloudPullDone = true
            return@LaunchedEffect
        }
        val activeSession = container.cloudSyncManager.refreshSession(cloudSession)
            .onSuccess { refreshed -> container.settingsRepository.saveCloudSession(refreshed) }
            .getOrDefault(cloudSession)

        container.cloudSyncManager.downloadBackupWithTimestamp(activeSession)
            .onSuccess { (payload, remoteUpdatedAtMs) ->
                if (remoteUpdatedAtMs > activeSession.lastSyncedEpochMs) {
                    suppressNextAutoPush = true
                    withContext(Dispatchers.IO) {
                        val restored = BackupSerializer.importSnapshotFull(payload)
                        container.habitRepository.replaceAllFromBackup(
                            habits = restored.habits,
                            entries = restored.entries,
                            reminders = restored.reminders,
                            focusSessions = restored.focusSessions
                        )
                        container.reminderScheduler.rescheduleAllEnabled(container.habitRepository)
                        refreshTomoWidgets(context)
                    }
                    container.settingsRepository.saveCloudSession(
                        activeSession.copy(lastSyncedEpochMs = remoteUpdatedAtMs)
                    )
                }
            }
        initialCloudPullDone = true
    }

    // 2-Way MCP & Cloud Debounced Auto-Push whenever local habits/entries/focus change
    LaunchedEffect(
        cloudSession.isSignedIn,
        initialCloudPullDone,
        habits,
        allEntries,
        allReminders,
        focusSessions
    ) {
        if (!cloudSession.isSignedIn || !initialCloudPullDone) return@LaunchedEffect
        if (suppressNextAutoPush) {
            suppressNextAutoPush = false
            return@LaunchedEffect
        }
        delay(2_500L)
        val raw = withContext(Dispatchers.IO) {
            BackupSerializer.exportJson(
                habits = container.habitRepository.getAllHabitsOnce(),
                entries = container.habitRepository.getAllEntriesOnce(),
                reminders = container.habitRepository.getAllRemindersOnce(),
                focusSessions = container.habitRepository.getAllFocusSessionsOnce()
            )
        }
        container.cloudSyncManager.uploadBackup(cloudSession, raw)
            .onSuccess { ts ->
                container.settingsRepository.saveCloudSession(
                    cloudSession.copy(lastSyncedEpochMs = ts)
                )
            }
    }

    fun refreshCalendarData() {
        hasReadCal = container.calendarSyncManager.hasReadPermission()
        hasWriteCal = container.calendarSyncManager.hasWritePermission()
        calendarRefreshTick++
    }

    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        val lastCheck = container.settingsRepository.getLastUpdateCheckMs()
        if (now - lastCheck >= 12L * 60L * 60L * 1000L) {
            val installed = AppUpdateManager.getInstalledVersionName(context)
            AppUpdateManager.checkForUpdate(installed).onSuccess { info ->
                container.settingsRepository.setLastUpdateCheckMs(now)
                if (info.isUpdateAvailable) {
                    val lastNotified = container.settingsRepository.getLastNotifiedUpdateVersion()
                    if (info.latestVersion != lastNotified) {
                        AppUpdateManager.postUpdateNotification(context, info)
                        container.settingsRepository.setLastNotifiedUpdateVersion(info.latestVersion)
                    }
                    val dismissed = container.settingsRepository.getDismissedUpdateVersion()
                    if (info.latestVersion != dismissed) {
                        pendingUpdateInfo = info
                    }
                }
            }
        }
    }

    LaunchedEffect(focusDeepLinkHabitId, openQuickFocusDeepLink) {
        if (focusDeepLinkHabitId != null || openQuickFocusDeepLink) {
            focusHabitId = focusDeepLinkHabitId
            focusInitialMinutes = focusDeepLinkMinutes
            showFocusWorkspace = true
            onConsumeFocusDeepLink()
        }
    }

    LaunchedEffect(hasReadCal, settings.visibleCalendarIds, settings.habitsCalendarId, calendarRefreshTick) {
        if (!hasReadCal) {
            deviceCalendars = emptyList()
            calendarEvents = emptyList()
            return@LaunchedEffect
        }
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val rangeStart = today.minusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
        val rangeEnd = today.plusDays(35).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        deviceCalendars = container.calendarSyncManager.listCalendars()
        calendarEvents = container.calendarSyncManager.queryEventsInRange(
            startMillis = rangeStart,
            endMillis = rangeEnd,
            visibleCalendarIds = settings.visibleCalendarIds,
            habitsCalendarId = settings.habitsCalendarId
        )
    }

    val nextFreeGap = remember(calendarEvents) {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val dayEnd = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        FreeGapScanner.findCurrentOrNextFreeGap(
            events = calendarEvents,
            nowMillis = now,
            dayEndMillis = dayEnd
        )
    }

    // Permission & SAF launchers
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        canPostNotifications = granted || NotificationHealthChecker.isPostNotificationsGranted(context)
        canExactAlarm = NotificationHealthChecker.canScheduleExactAlarms(context)
    }

    val readCalLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasReadCal = granted || container.calendarSyncManager.hasReadPermission()
        calendarRefreshTick++
    }

    val mirrorCalLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasReadCal = container.calendarSyncManager.hasReadPermission()
        hasWriteCal = container.calendarSyncManager.hasWritePermission()
        if (hasReadCal && hasWriteCal) {
            scope.launch {
                container.calendarSyncManager.ensureHabitsCalendar()
                    .onSuccess { cal ->
                        container.settingsRepository.setMirrorToHabitsCalendar(true, cal.id)
                        settingsStatusMessage = "Mirroring enabled -> \"${cal.displayName}\" calendar."
                        calendarRefreshTick++
                    }
                    .onFailure { err ->
                        settingsStatusMessage = err.message ?: "Could not create Habits calendar."
                    }
            }
        } else {
            settingsStatusMessage = "Read & write calendar permissions are required to mirror habits."
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val msg = withContext(Dispatchers.IO) {
                    runCatching {
                        val payload = BackupSerializer.exportJson(
                            habits = container.habitRepository.getAllHabitsOnce(),
                            entries = container.habitRepository.getAllEntriesOnce(),
                            reminders = container.habitRepository.getAllRemindersOnce(),
                            focusSessions = container.habitRepository.getAllFocusSessionsOnce()
                        )
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(payload.toByteArray(Charsets.UTF_8))
                        } ?: error("Cannot open destination file")
                        "Exported JSON backup cleanly."
                    }.getOrElse { "Export failed: ${it.message}" }
                }
                settingsStatusMessage = msg
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val msg = withContext(Dispatchers.IO) {
                    runCatching {
                        val csv = BackupSerializer.exportCsv(
                            habits = container.habitRepository.getAllHabitsOnce(),
                            entries = container.habitRepository.getAllEntriesOnce()
                        )
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(csv.toByteArray(Charsets.UTF_8))
                        } ?: error("Cannot open destination file")
                        "Exported CSV log cleanly."
                    }.getOrElse { "CSV export failed: ${it.message}" }
                }
                settingsStatusMessage = msg
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val msg = withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                            ?: error("Cannot read selected file")
                        val restored = BackupSerializer.importSnapshotFull(raw)
                        container.habitRepository.replaceAllFromBackup(
                            habits = restored.habits,
                            entries = restored.entries,
                            reminders = restored.reminders,
                            focusSessions = restored.focusSessions
                        )
                        container.reminderScheduler.rescheduleAllEnabled(container.habitRepository)
                        refreshTomoWidgets(context)
                        "Restored ${restored.habits.size} habits and ${restored.entries.size} entries."
                    }.getOrElse { "Restore failed: ${it.message}" }
                }
                settingsStatusMessage = msg
            }
        }
    }

    fun requestNotifPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationHealthChecker.isPostNotificationsGranted(context)) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun saveHabitAndReminders(habit: Habit, reminders: List<HabitReminder>) {
        scope.launch {
            val savedId = container.habitRepository.upsertHabit(habit)
            val persistedReminders = container.habitRepository.saveRemindersForHabit(savedId, reminders)
            editingHabitReminders.forEach { old -> container.reminderScheduler.cancelReminder(old.id) }
            persistedReminders.forEach { rem -> container.reminderScheduler.scheduleReminder(rem) }

            val firstEnabled = persistedReminders.firstOrNull { it.isEnabled }
            if (settings.mirrorToHabitsCalendar && settings.habitsCalendarId != null && firstEnabled != null && hasWriteCal) {
                container.calendarSyncManager.mirrorHabitToCalendar(
                    habit = habit.copy(id = savedId),
                    reminder = firstEnabled,
                    habitsCalendarId = settings.habitsCalendarId
                ).onSuccess { eventId ->
                    container.habitRepository.upsertHabit(habit.copy(id = savedId, calendarEventId = eventId))
                }
                calendarRefreshTick++
            }
            if (persistedReminders.any { it.isEnabled }) {
                requestNotifPermissionIfNeeded()
            }
            refreshTomoWidgets(context)
            showHabitSheet = false
            editingHabitId = null
        }
    }

    // TickTick-Grade Focus Workspace Screen (standalone or habit-linked)
    if (showFocusWorkspace) {
        FocusWorkspaceScreen(
            activeState = activeFocusState,
            habits = habits.filter { !it.isArchived },
            allSessions = focusSessions,
            freeGap = nextFreeGap,
            settings = settings,
            initialHabitId = focusHabitId,
            initialMinutes = focusInitialMinutes,
            onBack = {
                showFocusWorkspace = false
                focusHabitId = null
            },
            onToggleKeepScreenAwake = { enabled ->
                scope.launch { container.settingsRepository.setKeepScreenAwakeFocus(enabled) }
            },
            onSessionSaved = {
                scope.launch { refreshTomoWidgets(context) }
            }
        )
        return
    }

    // Active Habit Detail Screen
    val activeDetailHabit = detailHabitId?.let { id -> habits.firstOrNull { it.id == id } }
    if (activeDetailHabit != null) {
        val habitEntries = allEntries.filter { it.habitId == activeDetailHabit.id }
        val habitSessions = focusSessions.filter { it.habitId == activeDetailHabit.id }
        HabitDetailScreen(
            habit = activeDetailHabit,
            entries = habitEntries,
            focusSessions = habitSessions,
            onBack = { detailHabitId = null },
            onEdit = {
                scope.launch {
                    editingHabitReminders = container.habitRepository.getAllRemindersOnce()
                        .filter { it.habitId == activeDetailHabit.id }
                    editingHabitId = activeDetailHabit.id
                    showHabitSheet = true
                }
            },
            onDelete = {
                scope.launch {
                    remindersByHabit[activeDetailHabit.id]?.forEach { rem ->
                        container.reminderScheduler.cancelReminder(rem.id)
                    }
                    activeDetailHabit.calendarEventId?.let { eid ->
                        container.calendarSyncManager.removeMirroredEvent(eid)
                    }
                    container.habitRepository.deleteHabit(activeDetailHabit.id)
                    refreshTomoWidgets(context)
                    detailHabitId = null
                    calendarRefreshTick++
                }
            },
            onStartFocus = {
                focusInitialMinutes = 25
                focusHabitId = activeDetailHabit.id
                showFocusWorkspace = true
            },
            onQuickLog = {
                scope.launch {
                    val todayEpoch = LocalDate.now().toEpochDay()
                    when (activeDetailHabit.logType) {
                        HabitLogType.CHECK -> container.habitRepository.toggleCheck(activeDetailHabit.id, todayEpoch)
                        HabitLogType.COUNTER -> container.habitRepository.adjustCounter(activeDetailHabit.id, 1.0, todayEpoch)
                        HabitLogType.MANUAL_NOTE -> container.habitRepository.logManualEntry(
                            habitId = activeDetailHabit.id,
                            value = activeDetailHabit.targetValue.takeIf { it > 0.0 } ?: 1.0,
                            markDone = true,
                            epochDay = todayEpoch
                        )
                    }
                    refreshTomoWidgets(context)
                }
            },
            onArchiveHabit = {
                scope.launch {
                    remindersByHabit[activeDetailHabit.id]?.forEach { rem ->
                        container.reminderScheduler.cancelReminder(rem.id)
                    }
                    container.habitRepository.setHabitArchived(activeDetailHabit.id, true)
                    refreshTomoWidgets(context)
                    detailHabitId = null
                }
            },
            onToggleBackfillDay = { epochDay ->
                scope.launch {
                    val existing = container.habitRepository.getEntry(activeDetailHabit.id, epochDay)
                    if (existing?.status == EntryStatus.DONE) {
                        container.habitRepository.clearEntry(activeDetailHabit.id, epochDay)
                    } else {
                        container.habitRepository.logManualEntry(
                            habitId = activeDetailHabit.id,
                            value = activeDetailHabit.targetValue.coerceAtLeast(1.0),
                            markDone = true,
                            epochDay = epochDay
                        )
                    }
                    refreshTomoWidgets(context)
                }
            },
            onSetBackfillStatus = { epochDay, status ->
                scope.launch {
                    when (status) {
                        EntryStatus.DONE -> container.habitRepository.logManualEntry(
                            habitId = activeDetailHabit.id,
                            value = activeDetailHabit.targetValue.coerceAtLeast(1.0),
                            markDone = true,
                            epochDay = epochDay
                        )
                        EntryStatus.SKIPPED -> container.habitRepository.markSkipped(activeDetailHabit.id, epochDay)
                        EntryStatus.MISSED, EntryStatus.PARTIAL -> container.habitRepository.clearEntry(activeDetailHabit.id, epochDay)
                    }
                    refreshTomoWidgets(context)
                }
            }
        )

        if (showHabitSheet) {
            val editingHabit = editingHabitId?.let { id -> habits.firstOrNull { it.id == id } }
            CreateEditHabitSheet(
                initialHabit = editingHabit,
                initialReminders = editingHabitReminders,
                clockFormat = settings.clockFormat,
                onDismiss = {
                    showHabitSheet = false
                    editingHabitId = null
                },
                onSave = ::saveHabitAndReminders
            )
        }
        return
    }

    // Strict 3-Tab Main Shell (Today | Calendar | Settings)
    Scaffold(
        containerColor = c.canvas,
        bottomBar = {
            Column(modifier = Modifier.background(c.surface)) {
                if (activeFocusState.isActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.canvas)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        ActiveFocusMiniBar(
                            state = activeFocusState,
                            onOpen = {
                                focusHabitId = activeFocusState.habitId
                                showFocusWorkspace = true
                            },
                            onTogglePause = {
                                if (activeFocusState.isRunning) {
                                    FocusTimerService.pause(context)
                                } else {
                                    FocusTimerService.resume(context)
                                }
                            }
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = c.hairline)
                NavigationBar(
                    modifier = Modifier.navigationBarsPadding(),
                    containerColor = c.surface,
                    tonalElevation = 0.dp
                ) {
                    TomoTab.entries.forEach { tab ->
                        val active = tab == selectedTab
                        NavigationBarItem(
                            selected = active,
                            onClick = { selectedTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = {
                                Text(
                                    text = tab.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = c.accent,
                                selectedTextColor = c.accent,
                                unselectedIconColor = c.inkMuted,
                                unselectedTextColor = c.inkMuted,
                                indicatorColor = Color.Transparent
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                TomoTab.TODAY -> {
                    TodayScreen(
                        habits = habits,
                        entriesByHabit = entriesByHabit,
                        calendarEvents = calendarEvents,
                        nextFreeGap = nextFreeGap,
                        activeNotificationMode = settings.notificationMode,
                        clockFormat = settings.clockFormat,
                        remindersByHabit = remindersByHabit,
                        onToggleCheck = { habitId, epochDay ->
                            scope.launch {
                                container.habitRepository.toggleCheck(habitId, epochDay)
                                refreshTomoWidgets(context)
                            }
                        },
                        onAdjustCounter = { habitId, delta, epochDay ->
                            scope.launch {
                                container.habitRepository.adjustCounter(habitId, delta, epochDay)
                                refreshTomoWidgets(context)
                            }
                        },
                        onOpenManualLog = { habitId, value, note, epochDay ->
                            scope.launch {
                                container.habitRepository.logManualEntry(
                                    habitId = habitId,
                                    value = value,
                                    note = note,
                                    markDone = true,
                                    epochDay = epochDay
                                )
                                refreshTomoWidgets(context)
                            }
                        },
                        onSkipHabit = { habitId, epochDay ->
                            scope.launch {
                                container.habitRepository.markSkipped(habitId, epochDay)
                                refreshTomoWidgets(context)
                            }
                        },
                        onUndoEntry = { habitId, epochDay ->
                            scope.launch {
                                container.habitRepository.clearEntry(habitId, epochDay)
                                refreshTomoWidgets(context)
                            }
                        },
                        onOpenDetail = { habitId -> detailHabitId = habitId },
                        onOpenCreateHabit = {
                            editingHabitId = null
                            editingHabitReminders = emptyList()
                            showHabitSheet = true
                        },
                        onOpenFocus = {
                            focusHabitId = null
                            focusInitialMinutes = 25
                            showFocusWorkspace = true
                        },
                        todayFocusMinutes = todayFocusMinutes
                    )
                }

                TomoTab.CALENDAR -> {
                    CalendarScreen(
                        habits = habits,
                        entriesByHabit = entriesByHabit,
                        remindersByHabit = remindersByHabit,
                        events = calendarEvents,
                        calendars = deviceCalendars,
                        visibleCalendarIds = settings.visibleCalendarIds,
                        hasCalendarPermission = hasReadCal,
                        clockFormat = settings.clockFormat,
                        onRequestCalendarPermission = {
                            readCalLauncher.launch(Manifest.permission.READ_CALENDAR)
                        },
                        onToggleCalendarVisibility = { calId ->
                            scope.launch {
                                val next = if (settings.visibleCalendarIds.isEmpty()) {
                                    deviceCalendars.map { it.id }.toSet() - calId
                                } else if (calId in settings.visibleCalendarIds) {
                                    settings.visibleCalendarIds - calId
                                } else {
                                    settings.visibleCalendarIds + calId
                                }
                                container.settingsRepository.setVisibleCalendarIds(next)
                            }
                        },
                        onRefreshCalendar = ::refreshCalendarData,
                        onOpenHabitDetail = { habitId -> detailHabitId = habitId }
                    )
                }

                TomoTab.SETTINGS -> {
                    SettingsScreen(
                        settings = settings,
                        cloudSession = cloudSession,
                        hasCalendarPermission = hasReadCal,
                        canExactAlarm = canExactAlarm,
                        onSelectNotificationMode = { mode ->
                            scope.launch {
                                container.settingsRepository.setNotificationMode(mode)
                                settingsStatusMessage = "Active notification mode: ${mode.name.lowercase().replace('_', ' ')}"
                            }
                        },
                        onToggleSmartGapDelay = { enabled ->
                            scope.launch { container.settingsRepository.setSmartGapDelayEnabled(enabled) }
                        },
                        onTestNotification = { mode ->
                            requestNotifPermissionIfNeeded()
                            val sampleHabit = habits.firstOrNull { !it.isArchived } ?: Habit(
                                id = 0L,
                                name = "Deep Reading",
                                iconKey = "book",
                                logType = HabitLogType.MANUAL_NOTE,
                                targetValue = 15.0,
                                unit = "pages",
                                scheduleType = ScheduleType.DAILY,
                                personalCue = "10 pages before checking phone"
                            )
                            ReminderAlarmReceiver.previewNotification(
                                context = context,
                                habit = sampleHabit,
                                mode = mode,
                                soundId = settings.notificationSoundId,
                                hapticsEnabled = settings.hapticsEnabled
                            )
                            settingsStatusMessage = "Sent live ${mode.name.lowercase().replace('_', ' ')} preview."
                        },
                        onSelectNotificationSound = { soundId ->
                            scope.launch {
                                container.settingsRepository.setNotificationSoundId(soundId)
                                settingsStatusMessage = "Notification sound updated."
                            }
                        },
                        onToggleHaptics = { enabled ->
                            scope.launch {
                                container.settingsRepository.setHapticsEnabled(enabled)
                            }
                        },
                        archivedHabits = archivedHabits,
                        onUnarchiveHabit = { habitId ->
                            scope.launch {
                                container.habitRepository.setHabitArchived(habitId, false)
                                refreshTomoWidgets(context)
                                settingsStatusMessage = "Habit restored to Today."
                            }
                        },
                        onDeleteArchivedHabit = { habitId ->
                            scope.launch {
                                container.habitRepository.deleteHabit(habitId)
                                refreshTomoWidgets(context)
                                settingsStatusMessage = "Archived habit deleted."
                            }
                        },
                        onPreviewMode = { mode, soundId, haptics ->
                            requestNotifPermissionIfNeeded()
                            val sampleHabit = habits.firstOrNull { !it.isArchived } ?: Habit(
                                id = 0L,
                                name = "Deep Reading",
                                iconKey = "book",
                                logType = HabitLogType.MANUAL_NOTE,
                                targetValue = 15.0,
                                unit = "pages",
                                scheduleType = ScheduleType.DAILY,
                                question = "Did you read 15 pages today?",
                                personalCue = "10 pages before checking phone"
                            )
                            ReminderAlarmReceiver.previewNotification(
                                context = context,
                                habit = sampleHabit,
                                mode = mode,
                                soundId = soundId,
                                hapticsEnabled = haptics
                            )
                            settingsStatusMessage = "Sent live ${mode.name.lowercase().replace('_', ' ')} preview."
                        },
                        onConnectCalendar = {
                            readCalLauncher.launch(Manifest.permission.READ_CALENDAR)
                        },
                        onToggleMirrorHabits = { enabled ->
                            if (!enabled) {
                                scope.launch {
                                    container.settingsRepository.setMirrorToHabitsCalendar(false)
                                    settingsStatusMessage = "Habits calendar mirroring paused."
                                }
                            } else if (hasReadCal && hasWriteCal) {
                                scope.launch {
                                    container.calendarSyncManager.ensureHabitsCalendar()
                                        .onSuccess { cal ->
                                            container.settingsRepository.setMirrorToHabitsCalendar(true, cal.id)
                                            settingsStatusMessage = "Mirroring enabled -> \"${cal.displayName}\" calendar."
                                            calendarRefreshTick++
                                        }
                                        .onFailure { err ->
                                            settingsStatusMessage = err.message ?: "Failed to enable mirroring."
                                        }
                                }
                            } else {
                                mirrorCalLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.READ_CALENDAR,
                                        Manifest.permission.WRITE_CALENDAR
                                    )
                                )
                            }
                        },
                        onSelectTheme = { mode ->
                            scope.launch { container.settingsRepository.setThemeMode(mode) }
                        },
                        onSelectClockFormat = { fmt ->
                            scope.launch { container.settingsRepository.setClockFormat(fmt) }
                        },
                        onExportJson = {
                            exportJsonLauncher.launch("tomo-backup-${LocalDate.now()}.json")
                        },
                        onExportCsv = {
                            exportCsvLauncher.launch("tomo-habits-${LocalDate.now()}.csv")
                        },
                        onImportJson = {
                            importJsonLauncher.launch(arrayOf("application/json", "*/*"))
                        },
                        onCloudUpload = {
                            scope.launch {
                                val raw = withContext(Dispatchers.IO) {
                                    BackupSerializer.exportJson(
                                        habits = container.habitRepository.getAllHabitsOnce(),
                                        entries = container.habitRepository.getAllEntriesOnce(),
                                        reminders = container.habitRepository.getAllRemindersOnce(),
                                        focusSessions = container.habitRepository.getAllFocusSessionsOnce()
                                    )
                                }
                                container.cloudSyncManager.uploadBackup(cloudSession, raw)
                                    .onSuccess { ts ->
                                        container.settingsRepository.saveCloudSession(
                                            cloudSession.copy(lastSyncedEpochMs = ts)
                                        )
                                        settingsStatusMessage = "Cloud backup synced cleanly."
                                    }
                                    .onFailure { err ->
                                        settingsStatusMessage = "Cloud upload failed: ${err.message}"
                                    }
                            }
                        },
                        onCloudDownload = {
                            scope.launch {
                                container.cloudSyncManager.downloadBackupWithTimestamp(cloudSession)
                                    .onSuccess { (payload, remoteTs) ->
                                        suppressNextAutoPush = true
                                        withContext(Dispatchers.IO) {
                                            val restored = BackupSerializer.importSnapshotFull(payload)
                                            container.habitRepository.replaceAllFromBackup(
                                                habits = restored.habits,
                                                entries = restored.entries,
                                                reminders = restored.reminders,
                                                focusSessions = restored.focusSessions
                                            )
                                            container.reminderScheduler.rescheduleAllEnabled(container.habitRepository)
                                            refreshTomoWidgets(context)
                                        }
                                        container.settingsRepository.saveCloudSession(
                                            cloudSession.copy(lastSyncedEpochMs = remoteTs.coerceAtLeast(System.currentTimeMillis()))
                                        )
                                        settingsStatusMessage = "Cloud backup synced to device."
                                    }
                                    .onFailure { err ->
                                        settingsStatusMessage = "Cloud restore failed: ${err.message}"
                                    }
                            }
                        },
                        onOpenSignIn = { showStandaloneSignIn = true },
                        onSignOutCloud = {
                            scope.launch {
                                container.settingsRepository.signOutCloud()
                                settingsStatusMessage = "Signed out — switched to local profile."
                            }
                        },
                        onCheckUpdates = {
                            scope.launch {
                                settingsStatusMessage = "Checking GitHub releases…"
                                val ver = AppUpdateManager.getInstalledVersionName(context)
                                AppUpdateManager.checkForUpdate(ver)
                                    .onSuccess { info ->
                                        if (info.isUpdateAvailable) {
                                            pendingUpdateInfo = info
                                            settingsStatusMessage = "Update available: v${info.latestVersion}"
                                        } else {
                                            settingsStatusMessage = "You are on the latest release (v${info.currentVersion})."
                                        }
                                    }
                                    .onFailure { err ->
                                        settingsStatusMessage = "Update check failed: ${err.message}"
                                    }
                            }
                        },
                        statusMessage = settingsStatusMessage
                    )
                }
            }
        }
    }

    if (showHabitSheet) {
        val editingHabit = editingHabitId?.let { id -> habits.firstOrNull { it.id == id } }
        CreateEditHabitSheet(
            initialHabit = editingHabit,
            initialReminders = editingHabitReminders,
            clockFormat = settings.clockFormat,
            onDismiss = {
                showHabitSheet = false
                editingHabitId = null
            },
            onSave = ::saveHabitAndReminders
        )
    }

    pendingUpdateInfo?.let { info ->
        AlertDialog(
            onDismissRequest = {
                scope.launch { container.settingsRepository.setDismissedUpdateVersion(info.latestVersion) }
                pendingUpdateInfo = null
            },
            containerColor = c.surface,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TomoIcon4Emblem(size = 32.dp)
                    Column {
                        Text(
                            text = "Update Available",
                            color = c.inkPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "v${info.currentVersion} -> v${info.latestVersion}",
                            color = c.accent,
                            fontFamily = TomoMonoFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Your habits, focus history, and settings stay safely preserved when you update.",
                        color = c.inkMuted,
                        fontSize = 12.sp
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.recessed,
                        border = BorderStroke(1.dp, c.hairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = info.releaseNotes,
                            color = c.inkPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TomoPrimaryPillButton(
                    text = "Update Now",
                    onClick = {
                        AppUpdateManager.openUpdateOnGitHub(context, info)
                        pendingUpdateInfo = null
                    }
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        scope.launch { container.settingsRepository.setDismissedUpdateVersion(info.latestVersion) }
                        pendingUpdateInfo = null
                    }
                ) {
                    Text("Later", color = c.inkMuted)
                }
            }
        )
    }
}
