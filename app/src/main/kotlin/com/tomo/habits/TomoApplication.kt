package com.tomo.habits

import android.app.Application
import com.tomo.habits.core.cloud.AppSyncCoordinator
import com.tomo.habits.core.cloud.DefaultLocalSyncPort
import com.tomo.habits.core.cloud.EmailCloudSyncManager
import com.tomo.habits.core.cloud.EmailCloudSyncPortAdapter
import com.tomo.habits.core.data.HabitRepository
import com.tomo.habits.core.data.SettingsRepository
import com.tomo.habits.core.data.TomoDatabase
import com.tomo.habits.feature.calendar.CalendarSyncManager
import com.tomo.habits.feature.reminders.NotificationChannels
import com.tomo.habits.feature.reminders.ReminderScheduler
import com.tomo.habits.feature.settings.FlavorUpdateBridge
import com.tomo.habits.widget.refreshTomoWidgets
import com.tomo.habits.widget.scheduleNextMidnight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TomoAppContainer(application: Application) {
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database: TomoDatabase = TomoDatabase.getInstance(application)
    val habitRepository: HabitRepository = HabitRepository(database)
    val settingsRepository: SettingsRepository = SettingsRepository(application)
    val cloudSyncManager: EmailCloudSyncManager = EmailCloudSyncManager()
    val calendarSyncManager: CalendarSyncManager = CalendarSyncManager(application)
    val reminderScheduler: ReminderScheduler = ReminderScheduler(application)
    val syncCoordinator: AppSyncCoordinator = AppSyncCoordinator(
        cloudPort = EmailCloudSyncPortAdapter(cloudSyncManager),
        localPort = DefaultLocalSyncPort(
            settingsRepository = settingsRepository,
            habitRepository = habitRepository,
            onAfterRemoteRestore = {
                reminderScheduler.rescheduleAllEnabled(habitRepository)
                refreshTomoWidgets(application)
            }
        ),
        scope = appScope
    )
}

class TomoApplication : Application() {
    lateinit var container: TomoAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = TomoAppContainer(this)
        NotificationChannels.ensureCreated(this)
        scheduleNextMidnight(this)
        FlavorUpdateBridge.schedulePeriodicIfEnabled(this)

        container.appScope.launch {
            container.settingsRepository.migrateLegacyPlaintextTokensIfNeeded()
            val settings = container.settingsRepository.getSettingsOnce()
            NotificationChannels.ensureCreated(
                context = this@TomoApplication,
                activeSoundId = settings.notificationSoundId,
                hapticsEnabled = settings.hapticsEnabled
            )
        }
    }
}
