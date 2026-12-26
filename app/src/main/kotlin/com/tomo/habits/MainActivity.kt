package com.tomo.habits

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.tomo.habits.core.cloud.CloudAccountSession
import com.tomo.habits.core.cloud.SyncResult
import com.tomo.habits.core.cloud.SyncUiState
import com.tomo.habits.core.data.BackupSerializer
import com.tomo.habits.core.domain.ActiveFocusState
import com.tomo.habits.core.domain.AppSettings
import com.tomo.habits.core.domain.CalendarEventBlock
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.FreeGapScanner
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.HabitReminder
import com.tomo.habits.core.domain.ScheduleType
import com.tomo.habits.core.domain.TabBackStack
import com.tomo.habits.core.domain.TomoNavBackStack
import com.tomo.habits.core.ui.components.TomoIcon4Emblem
import com.tomo.habits.core.ui.components.TomoPrimaryPillButton
import com.tomo.habits.core.ui.components.TomoUiIcons
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoTheme
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import com.tomo.habits.feature.calendar.CalendarScreen
import com.tomo.habits.feature.calendar.DeviceCalendar
import com.tomo.habits.feature.calendar.ManageCalendarsSheet
import com.tomo.habits.feature.detail.HabitDetailScreen
import com.tomo.habits.feature.focus.ActiveFocusMiniBar
import com.tomo.habits.feature.focus.FocusStatsCalculator
import com.tomo.habits.feature.focus.FocusTimerService
import com.tomo.habits.feature.focus.FocusWorkspaceScreen
import com.tomo.habits.feature.onboarding.OnboardingTourScreen
import com.tomo.habits.feature.onboarding.WelcomeSignInScreen
import com.tomo.habits.feature.reminders.NotificationChannels
import com.tomo.habits.feature.reminders.NotificationHealthChecker
import com.tomo.habits.feature.reminders.ReminderAlarmReceiver
import com.tomo.habits.feature.reminders.ReminderOverlayActivity
import com.tomo.habits.feature.settings.AppUpdateInfo
import com.tomo.habits.feature.settings.FlavorUpdateBridge
import com.tomo.habits.feature.settings.SettingsCategory
import com.tomo.habits.feature.settings.SettingsScreen
import com.tomo.habits.feature.today.CreateEditHabitSheet
import com.tomo.habits.feature.today.TodayScreen
import com.tomo.habits.widget.EXTRA_OPEN_QUICK_FOCUS
import com.tomo.habits.widget.refreshTomoWidgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

enum class TomoTab(val labelRes: Int) {
    TODAY(R.string.nav_today),
    CALENDAR(R.string.nav_calendar),
    SETTINGS(R.string.nav_settings)
}

private data class InitialAppBootstrap(
    val settings: AppSettings,
    val cloudSession: CloudAccountSession,
    val habits: List<Habit>
)

class MainActivity : AppCompatActivity() {

    @Volatile
    private var isInitialStateLoaded: Boolean = false
    private var initialBootstrap by mutableStateOf<InitialAppBootstrap?>(null)
    private var deepLinkFocusHabitId by mutableStateOf<Long?>(null)
    private var deepLinkFocusMinutes by mutableIntStateOf(25)
    private var deepLinkOpenQuickFocus by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { !isInitialStateLoaded }

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeFocusDeepLink(intent)

        val container = (application as TomoApplication).container

        lifecycleScope.launch {
            val loadedSettings = container.settingsRepository.settingsFlow.first()
            val loadedSession = container.settingsRepository.cloudSessionFlow.first()
            val loadedHabits = if (loadedSettings.hasCompletedOnboarding) {
                container.habitRepository.observeAllHabits().first()
            } else {
                emptyList()
            }
            initialBootstrap = InitialAppBootstrap(
                settings = loadedSettings,
                cloudSession = loadedSession,
                habits = loadedHabits
            )
            isInitialStateLoaded = true
        }

        setContent {
            val boot = initialBootstrap
            if (boot != null) {
                val settings by container.settingsRepository.settingsFlow
                    .collectAsStateWithLifecycle(initialValue = boot.settings)
                val cloudSession by container.settingsRepository.cloudSessionFlow
                    .collectAsStateWithLifecycle(initialValue = boot.cloudSession)
                val habits by container.habitRepository.observeAllHabits()
                    .collectAsStateWithLifecycle(initialValue = boot.habits)

                TomoTheme(themeMode = settings.themeMode) {
                    TomoRootScreen(
                        container = container,
                        settings = settings,
                        cloudSession = cloudSession,
                        habits = habits,
                        isHabitsLoaded = true,
                        focusDeepLinkHabitId = deepLinkFocusHabitId,
                        focusDeepLinkMinutes = deepLinkFocusMinutes,
                        openQuickFocusDeepLink = deepLinkOpenQuickFocus,
                        onConsumeFocusDeepLink = {
                            deepLinkFocusHabitId = null
                            deepLinkOpenQuickFocus = false
                        }
                    )
                }
            } else {
                // Keep a matching flat monochrome background behind the splash screen exit frame
                TomoTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(TomoThemeTokens.colors.canvas)
                    )
                }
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
    habits: List<Habit>,
    isHabitsLoaded: Boolean,
    focusDeepLinkHabitId: Long?,
    focusDeepLinkMinutes: Int,
    openQuickFocusDeepLink: Boolean,
    onConsumeFocusDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = TomoThemeTokens.colors

    // Onboarding & Welcome state (preserves tour page when backing from Welcome)
    var onboardingPage by rememberSaveable { mutableIntStateOf(0) }
    var welcomeStage by rememberSaveable { mutableStateOf(false) }
    var showStandaloneSignIn by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(settings.hasCompletedOnboarding) {
        if (!settings.hasCompletedOnboarding) {
            welcomeStage = false
        }
    }

    if (!settings.hasCompletedOnboarding) {
        val navState = TomoNavBackStack.OnboardingNavState(
            tourPage = onboardingPage,
            onWelcome = welcomeStage
        )
        if (!navState.onWelcome) {
            OnboardingTourScreen(
                initialPage = navState.tourPage,
                onPageChanged = { page -> onboardingPage = page.coerceIn(0, 2) },
                onSkipToOffline = {
                    scope.launch {
                        container.settingsRepository.completeOnboarding(offline = true)
                        refreshTomoWidgets(context)
                    }
                },
                onFinished = {
                    val next = navState.advanceToWelcome(onboardingPage)
                    onboardingPage = next.tourPage
                    welcomeStage = next.onWelcome
                }
            )
        } else {
            BackHandler(enabled = true) {
                val prev = navState.backFromWelcome()
                onboardingPage = prev.tourPage
                welcomeStage = prev.onWelcome
            }
            WelcomeSignInScreen(
                cloudSyncManager = container.cloudSyncManager,
                settingsRepository = container.settingsRepository,
                habitRepository = container.habitRepository,
                onRestoreCloudSnapshot = { payload ->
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
                },
                onEnteredApp = {
                    scope.launch { refreshTomoWidgets(context) }
                }
            )
        }
        return
    }

    if (showStandaloneSignIn) {
        BackHandler(enabled = true) {
            showStandaloneSignIn = false
        }
        WelcomeSignInScreen(
            cloudSyncManager = container.cloudSyncManager,
            settingsRepository = container.settingsRepository,
            habitRepository = container.habitRepository,
            onRestoreCloudSnapshot = { payload ->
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
            },
            onEnteredApp = {
                showStandaloneSignIn = false
                scope.launch { refreshTomoWidgets(context) }
            }
        )
        return
    }

    // Lifecycle-aware main app streams
    val archivedHabits by container.habitRepository.observeArchivedHabits()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allEntries by container.habitRepository.observeAllEntries()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allReminders by container.habitRepository.observeAllEnabledReminders()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val focusSessions by container.habitRepository.observeFocusSessions()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val activeFocusState by container.settingsRepository.activeFocusStateFlow
        .collectAsStateWithLifecycle(initialValue = ActiveFocusState())
    val syncUiState by container.syncCoordinator.syncState
        .collectAsStateWithLifecycle(initialValue = SyncUiState.IDLE)

    val isSyncBusy = syncUiState == SyncUiState.SYNCING

    var todayEpochDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    val todayDate = remember(todayEpochDay) { LocalDate.ofEpochDay(todayEpochDay) }

    val todayFocusMinutes = remember(focusSessions, todayDate) {
        FocusStatsCalculator.todayFocusSummary(focusSessions, today = todayDate).totalMinutes
    }

    val entriesByHabit = remember(allEntries) {
        allEntries.groupBy { it.habitId }.mapValues { (_, list) -> list.associateBy { it.epochDay } }
    }
    val remindersByHabit = remember(allReminders) {
        allReminders.groupBy { it.habitId }
    }

    var tabBackStackNames by rememberSaveable { mutableStateOf(listOf(TomoTab.TODAY.name)) }
    var activeSettingsCategoryName by rememberSaveable { mutableStateOf<String?>(null) }

    val tabBackStack = remember(tabBackStackNames) {
        val parsed = tabBackStackNames.mapNotNull { name ->
            TomoTab.entries.firstOrNull { it.name == name }
        }
        TabBackStack.normalize(parsed, TomoTab.TODAY)
    }
    val activeSettingsCategory = remember(activeSettingsCategoryName) {
        activeSettingsCategoryName?.let { name ->
            SettingsCategory.entries.firstOrNull { it.name == name }
        }
    }
    val selectedTab = tabBackStack.last()

    fun navigateToTab(tab: TomoTab) {
        val (nextStack, nextCategory) = TomoNavBackStack.selectShellTab(
            tabStack = tabBackStack,
            targetTab = tab,
            homeTab = TomoTab.TODAY,
            settingsTab = TomoTab.SETTINGS,
            activeSettingsCategory = activeSettingsCategory
        )
        tabBackStackNames = nextStack.map { it.name }
        activeSettingsCategoryName = nextCategory?.name
    }

    var detailHabitId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showFocusWorkspace by rememberSaveable { mutableStateOf(false) }
    var focusHabitId by rememberSaveable { mutableStateOf<Long?>(null) }
    var focusInitialMinutes by rememberSaveable { mutableIntStateOf(25) }

    var showHabitSheet by rememberSaveable { mutableStateOf(false) }
    var editingHabitId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingHabitReminders by remember { mutableStateOf<List<HabitReminder>>(emptyList()) }
    var showSettingsManageCalendars by rememberSaveable { mutableStateOf(false) }

    // Calendar & notification permissions/state
    var hasReadCal by remember { mutableStateOf(container.calendarSyncManager.hasReadPermission()) }
    var canExactAlarm by remember { mutableStateOf(NotificationHealthChecker.canScheduleExactAlarms(context)) }

    var deviceCalendars by remember { mutableStateOf<List<DeviceCalendar>>(emptyList()) }
    var calendarEvents by remember { mutableStateOf<List<CalendarEventBlock>>(emptyList()) }
    var calendarRefreshTick by remember { mutableIntStateOf(0) }

    var settingsStatusMessage by remember { mutableStateOf<String?>(null) }
    var pendingUpdateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }

    // Refresh permissions, today's date, calendar data, and cloud sync whenever returning to foreground
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasReadCal = container.calendarSyncManager.hasReadPermission()
        canExactAlarm = NotificationHealthChecker.canScheduleExactAlarms(context)
        val nowEpoch = LocalDate.now().toEpochDay()
        if (nowEpoch != todayEpochDay) {
            todayEpochDay = nowEpoch
        }
        calendarRefreshTick++
        if (cloudSession.isSignedIn && cloudSession.isServerConfigured) {
            scope.launch {
                val res = container.syncCoordinator.onAppResume()
                if (res is SyncResult.PulledRemote) {
                    settingsStatusMessage = context.getString(R.string.settings_cloud_last_synced, context.getString(R.string.common_done))
                }
            }
        }
    }

    // Off-UI Cloud Auto-Pull on launch / sign-in (gates debounced auto-push inside AppSyncCoordinator)
    LaunchedEffect(cloudSession.isSignedIn, cloudSession.userId, cloudSession.serverUrl) {
        if (!cloudSession.isSignedIn || !cloudSession.isServerConfigured) {
            container.syncCoordinator.resetForSignOut()
            return@LaunchedEffect
        }
        container.syncCoordinator.onAppLaunchOrSignIn()
    }

    // Debounced auto-push strictly gated on lastPullSucceeded == true inside AppSyncCoordinator
    LaunchedEffect(
        cloudSession.isSignedIn,
        cloudSession.serverUrl,
        habits,
        allEntries,
        allReminders,
        focusSessions
    ) {
        if (!cloudSession.isSignedIn || !cloudSession.isServerConfigured) return@LaunchedEffect
        container.syncCoordinator.scheduleLocalChangePush()
    }

    fun refreshCalendarData() {
        hasReadCal = container.calendarSyncManager.hasReadPermission()
        calendarRefreshTick++
    }

    // Flavor-gated update check (complete no-op in Play flavor)
    LaunchedEffect(Unit) {
        if (!FlavorUpdateBridge.supportsSelfUpdate) return@LaunchedEffect
        val now = System.currentTimeMillis()
        val lastCheck = container.settingsRepository.getLastUpdateCheckMs()
        if (now - lastCheck >= 12L * 60L * 60L * 1000L) {
            FlavorUpdateBridge.checkNow(context).onSuccess { info ->
                container.settingsRepository.setLastUpdateCheckMs(now)
                if (info != null && info.isUpdateAvailable) {
                    val lastNotified = container.settingsRepository.getLastNotifiedUpdateVersion()
                    if (info.latestVersion != lastNotified) {
                        FlavorUpdateBridge.postUpdateNotification(context, info)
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

    // Focus deep link always clears stale detailHabitId so Back exits Focus cleanly
    LaunchedEffect(focusDeepLinkHabitId, openQuickFocusDeepLink) {
        if (focusDeepLinkHabitId != null || openQuickFocusDeepLink) {
            val transition = TomoNavBackStack.consumeFocusDeepLink(focusDeepLinkHabitId)
            detailHabitId = transition.detailHabitId
            focusHabitId = transition.focusHabitId
            focusInitialMinutes = focusDeepLinkMinutes
            showFocusWorkspace = transition.showFocusWorkspace
            onConsumeFocusDeepLink()
        }
    }

    LaunchedEffect(hasReadCal, settings.visibleCalendarIds, calendarRefreshTick, todayEpochDay) {
        if (!hasReadCal) {
            deviceCalendars = emptyList()
            calendarEvents = emptyList()
            return@LaunchedEffect
        }
        val zone = ZoneId.systemDefault()
        val rangeStart = todayDate.minusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
        val rangeEnd = todayDate.plusDays(35).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        deviceCalendars = container.calendarSyncManager.listCalendars()
        calendarEvents = container.calendarSyncManager.queryEventsInRange(
            startMillis = rangeStart,
            endMillis = rangeEnd,
            visibleCalendarIds = settings.visibleCalendarIds
        )
    }

    val nextFreeGap = remember(calendarEvents, todayEpochDay) {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val dayEnd = todayDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        FreeGapScanner.findCurrentOrNextFreeGap(
            events = calendarEvents,
            nowMillis = now,
            dayEndMillis = dayEnd
        )
    }

    // Permission & SAF launchers
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        canExactAlarm = NotificationHealthChecker.canScheduleExactAlarms(context)
    }

    val readCalLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasReadCal = granted || container.calendarSyncManager.hasReadPermission()
        calendarRefreshTick++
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

            if (persistedReminders.any { it.isEnabled }) {
                requestNotifPermissionIfNeeded()
            }
            refreshTomoWidgets(context)
            showHabitSheet = false
            editingHabitId = null
        }
    }

    // Focus Workspace Screen (standalone or habit-linked)
    if (showFocusWorkspace) {
        BackHandler(enabled = true) {
            showFocusWorkspace = false
            focusHabitId = null
        }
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
            },
            onUpdateBreakDurations = { shortMin, longMin ->
                scope.launch { container.settingsRepository.setFocusBreaks(shortMin, longMin) }
            }
        )
        return
    }

    // Active Habit Detail Screen
    val activeDetailHabit = detailHabitId?.let { id -> habits.firstOrNull { it.id == id } }
    if (activeDetailHabit != null) {
        BackHandler(enabled = true) {
            detailHabitId = null
        }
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
                    container.habitRepository.deleteHabit(activeDetailHabit.id)
                    refreshTomoWidgets(context)
                    detailHabitId = null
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
            },
            onLogManualEntry = { value, note, epochDay ->
                scope.launch {
                    container.habitRepository.logManualEntry(
                        habitId = activeDetailHabit.id,
                        value = value,
                        note = note,
                        markDone = true,
                        epochDay = epochDay
                    )
                    refreshTomoWidgets(context)
                }
            },
            isVacationMode = settings.globalVacationMode,
            vacationStartEpochDay = settings.vacationStartEpochDay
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

    // Native Predictive Back: only intercept Back when there is an internal target
    // (Settings sub-screen or non-home tab). Root Today lets Android 14–16 exit cleanly.
    val hasInternalShellBack = (selectedTab == TomoTab.SETTINGS && activeSettingsCategory != null) ||
        tabBackStack.size > 1
    BackHandler(enabled = hasInternalShellBack) {
        val result = TomoNavBackStack.handleShellBack(
            tabStack = tabBackStack,
            activeSettingsCategory = activeSettingsCategory,
            settingsTab = TomoTab.SETTINGS,
            homeTab = TomoTab.TODAY
        )
        tabBackStackNames = result.nextTabStack.map { it.name }
        activeSettingsCategoryName = result.nextSettingsCategory?.name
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
                        val label = stringResource(tab.labelRes)
                        NavigationBarItem(
                            selected = active,
                            onClick = { navigateToTab(tab) },
                            icon = {
                                when (tab) {
                                    TomoTab.TODAY -> Icon(Icons.Outlined.CheckCircle, contentDescription = label)
                                    TomoTab.CALENDAR -> Icon(
                                        painter = painterResource(TomoUiIcons.Calendar),
                                        contentDescription = label
                                    )
                                    TomoTab.SETTINGS -> Icon(Icons.Outlined.Settings, contentDescription = label)
                                }
                            },
                            label = {
                                Text(
                                    text = label,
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
                        onOpenDetail = { habitId ->
                            detailHabitId = habitId
                        },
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
                        todayFocusMinutes = todayFocusMinutes,
                        hapticsEnabled = settings.hapticsEnabled,
                        isVacationMode = settings.globalVacationMode,
                        onToggleVacationMode = { enabled ->
                            scope.launch { container.settingsRepository.setGlobalVacationMode(enabled) }
                        },
                        isHabitsLoaded = isHabitsLoaded,
                        onCreateStarterHabit = ::saveHabitAndReminders,
                        currentDate = todayDate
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
                        onOpenHabitDetail = { habitId ->
                            detailHabitId = habitId
                        }
                    )
                }

                TomoTab.SETTINGS -> {
                    SettingsScreen(
                        settings = settings,
                        cloudSession = cloudSession,
                        hasCalendarPermission = hasReadCal,
                        canExactAlarm = canExactAlarm,
                        activeCategory = activeSettingsCategory,
                        onSelectCategory = { cat -> activeSettingsCategoryName = cat?.name },
                        onSelectNotificationMode = { mode ->
                            scope.launch {
                                container.settingsRepository.setNotificationMode(mode)
                            }
                        },
                        onToggleSmartGapDelay = { enabled ->
                            scope.launch { container.settingsRepository.setSmartGapDelayEnabled(enabled) }
                        },
                        onUpdateQuietHours = { enabled, startMin, endMin ->
                            scope.launch {
                                container.settingsRepository.setQuietHours(enabled, startMin, endMin)
                            }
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
                        },
                        onConnectCalendar = {
                            readCalLauncher.launch(Manifest.permission.READ_CALENDAR)
                        },
                        onManageCalendars = {
                            if (hasReadCal) {
                                showSettingsManageCalendars = true
                            } else {
                                readCalLauncher.launch(Manifest.permission.READ_CALENDAR)
                            }
                        },
                        onSelectTheme = { mode ->
                            scope.launch { container.settingsRepository.setThemeMode(mode) }
                        },
                        onSelectClockFormat = { fmt ->
                            scope.launch { container.settingsRepository.setClockFormat(fmt) }
                        },
                        onSelectAppLanguage = { tag ->
                            scope.launch { container.settingsRepository.setAppLanguage(tag) }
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
                        onSaveSupabaseConfig = { url, key ->
                            scope.launch {
                                container.settingsRepository.setCustomSupabaseConfig(url, key)
                                    .onSuccess {
                                        settingsStatusMessage = context.getString(R.string.settings_cloud_server_saved)
                                    }
                                    .onFailure { err ->
                                        settingsStatusMessage = err.message
                                    }
                            }
                        },
                        onClearSupabaseConfig = {
                            scope.launch {
                                container.settingsRepository.clearCustomSupabaseConfig()
                                container.syncCoordinator.resetForSignOut()
                                settingsStatusMessage = "Supabase server cleared."
                            }
                        },
                        onCloudUpload = {
                            scope.launch {
                                when (val res = container.syncCoordinator.manualUpload(forceOverwrite = false)) {
                                    is SyncResult.PushedLocal -> settingsStatusMessage = "Cloud backup synced cleanly."
                                    is SyncResult.ConflictRemoteNewer -> settingsStatusMessage = "A newer cloud backup exists. Restore first before uploading."
                                    is SyncResult.Error -> settingsStatusMessage = "Cloud upload failed: ${res.message}"
                                    else -> Unit
                                }
                            }
                        },
                        onCloudDownload = {
                            scope.launch {
                                when (val res = container.syncCoordinator.manualRestore()) {
                                    is SyncResult.PulledRemote -> settingsStatusMessage = "Cloud backup restored to device."
                                    is SyncResult.Error -> settingsStatusMessage = "Cloud restore failed: ${res.message}"
                                    else -> Unit
                                }
                            }
                        },
                        onOpenSignIn = { showStandaloneSignIn = true },
                        onSignOutCloud = {
                            scope.launch {
                                container.settingsRepository.signOutCloud()
                                container.syncCoordinator.resetForSignOut()
                                settingsStatusMessage = "Signed out — switched to local profile."
                            }
                        },
                        onSendPasswordReset = { email ->
                            scope.launch {
                                container.cloudSyncManager.sendPasswordReset(
                                    serverUrl = cloudSession.serverUrl,
                                    anonKey = cloudSession.anonKey,
                                    email = email
                                ).onSuccess {
                                    settingsStatusMessage = context.getString(R.string.welcome_forgot_sent, email)
                                }.onFailure { err ->
                                    settingsStatusMessage = err.message ?: context.getString(R.string.common_error_generic)
                                }
                            }
                        },
                        onDeleteCloudAccount = {
                            scope.launch {
                                container.syncCoordinator.deleteCloudAccount()
                                    .onSuccess {
                                        settingsStatusMessage = "Cloud account deleted. Local data preserved."
                                    }
                                    .onFailure { err ->
                                        settingsStatusMessage = "Account deletion failed: ${err.message}"
                                    }
                            }
                        },
                        isSyncBusy = isSyncBusy,
                        onCheckUpdates = {
                            if (!FlavorUpdateBridge.supportsSelfUpdate) return@SettingsScreen
                            scope.launch {
                                settingsStatusMessage = "Checking GitHub releases…"
                                FlavorUpdateBridge.checkNow(context)
                                    .onSuccess { info ->
                                        if (info != null && info.isUpdateAvailable) {
                                            pendingUpdateInfo = info
                                            settingsStatusMessage = "Update available: v${info.latestVersion}"
                                        } else {
                                            val ver = FlavorUpdateBridge.getInstalledVersionName(context)
                                            settingsStatusMessage = "You are on the latest release (v$ver)."
                                        }
                                    }
                                    .onFailure { err ->
                                        settingsStatusMessage = "Update check failed: ${err.message}"
                                    }
                            }
                        },
                        statusMessage = settingsStatusMessage,
                        onConsumeStatusMessage = { settingsStatusMessage = null },
                        onSelectNotificationSound = { soundId ->
                            scope.launch {
                                container.settingsRepository.setNotificationSoundId(soundId)
                                NotificationChannels.ensureCreated(context, soundId, settings.hapticsEnabled)
                            }
                        },
                        onToggleHaptics = { enabled ->
                            scope.launch {
                                container.settingsRepository.setHapticsEnabled(enabled)
                                NotificationChannels.ensureCreated(context, settings.notificationSoundId, enabled)
                            }
                        },
                        archivedHabits = archivedHabits,
                        onUnarchiveHabit = { habitId ->
                            scope.launch {
                                container.habitRepository.setHabitArchived(habitId, false)
                                refreshTomoWidgets(context)
                            }
                        },
                        onDeleteArchivedHabit = { habitId ->
                            scope.launch {
                                container.habitRepository.deleteHabit(habitId)
                                refreshTomoWidgets(context)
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
                        }
                    )
                }
            }
        }
    }

    if (showSettingsManageCalendars) {
        ManageCalendarsSheet(
            calendars = deviceCalendars,
            visibleCalendarIds = settings.visibleCalendarIds,
            hasCalendarPermission = hasReadCal,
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
            onDismiss = { showSettingsManageCalendars = false }
        )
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
                            text = stringResource(R.string.update_dialog_title),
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
                        text = stringResource(R.string.update_dialog_body),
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
                    text = stringResource(R.string.update_dialog_cta),
                    onClick = {
                        FlavorUpdateBridge.openUpdate(context, info)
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
                    Text(stringResource(R.string.common_later), color = c.inkMuted)
                }
            }
        )
    }
}
