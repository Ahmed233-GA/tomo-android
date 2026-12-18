package com.tomo.habits

import android.app.Application
import com.tomo.habits.core.cloud.EmailCloudSyncManager
import com.tomo.habits.core.data.HabitRepository
import com.tomo.habits.core.data.SettingsRepository
import com.tomo.habits.core.data.TomoDatabase
import com.tomo.habits.feature.calendar.CalendarSyncManager
import com.tomo.habits.feature.reminders.NotificationChannels
import com.tomo.habits.feature.reminders.ReminderScheduler
import com.tomo.habits.feature.settings.UpdateCheckWorker
import com.tomo.habits.widget.scheduleNextMidnight

class TomoAppContainer(application: Application) {
    val database: TomoDatabase = TomoDatabase.getInstance(application)
    val habitRepository: HabitRepository = HabitRepository(database)
    val settingsRepository: SettingsRepository = SettingsRepository(application)
    val cloudSyncManager: EmailCloudSyncManager = EmailCloudSyncManager()
    val calendarSyncManager: CalendarSyncManager = CalendarSyncManager(application)
    val reminderScheduler: ReminderScheduler = ReminderScheduler(application)
}

class TomoApplication : Application() {
    lateinit var container: TomoAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = TomoAppContainer(this)
        NotificationChannels.ensureCreated(this)
        scheduleNextMidnight(this)
        UpdateCheckWorker.schedulePeriodicUpdateCheck(this)
    }
}
