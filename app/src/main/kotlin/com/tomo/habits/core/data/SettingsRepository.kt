package com.tomo.habits.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tomo.habits.core.cloud.CloudAccountSession
import com.tomo.habits.core.cloud.CloudSyncConfig
import com.tomo.habits.core.domain.ActiveFocusState
import com.tomo.habits.core.domain.AppSettings
import com.tomo.habits.core.domain.ClockFormat
import com.tomo.habits.core.domain.FocusMode
import com.tomo.habits.core.domain.FocusPhase
import com.tomo.habits.core.domain.NotificationMode
import com.tomo.habits.core.domain.ThemeMode
import com.tomo.habits.core.domain.TomoNotificationSound
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.tomoDataStore by preferencesDataStore(name = "tomo_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val NOTIFICATION_MODE = stringPreferencesKey("notification_mode")
        val NOTIFICATION_SOUND_ID = stringPreferencesKey("notification_sound_id")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val KEEP_SCREEN_AWAKE_FOCUS = booleanPreferencesKey("keep_screen_awake_focus")
        val FOCUS_SHORT_BREAK_MIN = intPreferencesKey("focus_short_break_min")
        val FOCUS_LONG_BREAK_MIN = intPreferencesKey("focus_long_break_min")
        val SMART_GAP_DELAY = booleanPreferencesKey("smart_gap_delay")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_START_MIN = intPreferencesKey("quiet_start_min")
        val QUIET_END_MIN = intPreferencesKey("quiet_end_min")
        val MIRROR_HABITS_CAL = booleanPreferencesKey("mirror_habits_cal")
        val HABITS_CAL_ID = longPreferencesKey("habits_cal_id")
        val VISIBLE_CAL_IDS = stringSetPreferencesKey("visible_cal_ids")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CLOCK_FORMAT = stringPreferencesKey("clock_format")
        val HAS_ONBOARDED = booleanPreferencesKey("has_onboarded")
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val PROFILE_EMAIL = stringPreferencesKey("profile_email")
        val IS_OFFLINE_PROFILE = booleanPreferencesKey("is_offline_profile")

        // Supabase Email Cloud Sync session keys (Option B)
        val CLOUD_EMAIL = stringPreferencesKey("cloud_email")
        val CLOUD_USER_ID = stringPreferencesKey("cloud_user_id")
        val CLOUD_ACCESS_TOKEN = stringPreferencesKey("cloud_access_token")
        val CLOUD_REFRESH_TOKEN = stringPreferencesKey("cloud_refresh_token")
        val CLOUD_SERVER_URL = stringPreferencesKey("cloud_server_url")
        val CLOUD_ANON_KEY = stringPreferencesKey("cloud_anon_key")
        val CLOUD_LAST_SYNCED_MS = longPreferencesKey("cloud_last_synced_ms")

        // Timestamp-anchored active Focus session persistence (survives lock & process death)
        val FOCUS_IS_ACTIVE = booleanPreferencesKey("focus_is_active")
        val FOCUS_IS_RUNNING = booleanPreferencesKey("focus_is_running")
        val FOCUS_PHASE = stringPreferencesKey("focus_phase")
        val FOCUS_MODE = stringPreferencesKey("focus_mode")
        val FOCUS_HABIT_ID = longPreferencesKey("focus_habit_id")
        val FOCUS_HABIT_NAME = stringPreferencesKey("focus_habit_name")
        val FOCUS_TARGET_SEC = intPreferencesKey("focus_target_sec")
        val FOCUS_SEG_START_ELAPSED = longPreferencesKey("focus_seg_start_elapsed")
        val FOCUS_ACCUMULATED_SEC = intPreferencesKey("focus_accumulated_sec")
        val FOCUS_COMPLETED_ROUNDS = intPreferencesKey("focus_completed_rounds")
        val FOCUS_STARTED_WALL_MS = longPreferencesKey("focus_started_wall_ms")

        // Automatic GitHub Releases update tracking
        val LAST_NOTIFIED_UPDATE_VER = stringPreferencesKey("last_notified_update_ver")
        val DISMISSED_UPDATE_VER = stringPreferencesKey("dismissed_update_ver")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
    }

    val settingsFlow: Flow<AppSettings> = context.tomoDataStore.data.map { prefs ->
        AppSettings(
            notificationMode = prefs[Keys.NOTIFICATION_MODE]
                ?.let { runCatching { NotificationMode.valueOf(it) }.getOrNull() }
                ?: NotificationMode.BOTTOM_QUICK_LOG_SHEET,
            notificationSoundId = TomoNotificationSound.fromId(prefs[Keys.NOTIFICATION_SOUND_ID]).id,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            keepScreenAwakeFocus = prefs[Keys.KEEP_SCREEN_AWAKE_FOCUS] ?: false,
            focusShortBreakMinutes = (prefs[Keys.FOCUS_SHORT_BREAK_MIN] ?: 5).coerceIn(1, 30),
            focusLongBreakMinutes = (prefs[Keys.FOCUS_LONG_BREAK_MIN] ?: 15).coerceIn(5, 60),
            smartGapDelayEnabled = prefs[Keys.SMART_GAP_DELAY] ?: true,
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: false,
            quietStartMinutes = prefs[Keys.QUIET_START_MIN] ?: (22 * 60 + 30),
            quietEndMinutes = prefs[Keys.QUIET_END_MIN] ?: (7 * 60),
            mirrorToHabitsCalendar = prefs[Keys.MIRROR_HABITS_CAL] ?: false,
            habitsCalendarId = prefs[Keys.HABITS_CAL_ID],
            visibleCalendarIds = prefs[Keys.VISIBLE_CAL_IDS]
                ?.mapNotNull { it.toLongOrNull() }
                ?.toSet()
                ?: emptySet(),
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            clockFormat = prefs[Keys.CLOCK_FORMAT]
                ?.let { runCatching { ClockFormat.valueOf(it) }.getOrNull() }
                ?: ClockFormat.H12,
            hasCompletedOnboarding = prefs[Keys.HAS_ONBOARDED] ?: false,
            profileName = prefs[Keys.PROFILE_NAME].orEmpty(),
            profileEmail = prefs[Keys.PROFILE_EMAIL].orEmpty(),
            isOfflineProfile = prefs[Keys.IS_OFFLINE_PROFILE] ?: false
        )
    }

    val cloudSessionFlow: Flow<CloudAccountSession> = context.tomoDataStore.data.map { prefs ->
        CloudAccountSession(
            email = prefs[Keys.CLOUD_EMAIL].orEmpty(),
            userId = prefs[Keys.CLOUD_USER_ID].orEmpty(),
            accessToken = prefs[Keys.CLOUD_ACCESS_TOKEN].orEmpty(),
            refreshToken = prefs[Keys.CLOUD_REFRESH_TOKEN].orEmpty(),
            serverUrl = prefs[Keys.CLOUD_SERVER_URL]?.takeIf { it.isNotBlank() }
                ?: CloudSyncConfig.DEFAULT_SUPABASE_URL,
            anonKey = prefs[Keys.CLOUD_ANON_KEY]?.takeIf { it.isNotBlank() }
                ?: CloudSyncConfig.DEFAULT_SUPABASE_ANON_KEY,
            lastSyncedEpochMs = prefs[Keys.CLOUD_LAST_SYNCED_MS] ?: 0L
        )
    }

    val activeFocusStateFlow: Flow<ActiveFocusState> = context.tomoDataStore.data.map { prefs ->
        val rawHabitId = prefs[Keys.FOCUS_HABIT_ID] ?: -1L
        ActiveFocusState(
            isActive = prefs[Keys.FOCUS_IS_ACTIVE] ?: false,
            isRunning = prefs[Keys.FOCUS_IS_RUNNING] ?: false,
            phase = prefs[Keys.FOCUS_PHASE]?.let { runCatching { FocusPhase.valueOf(it) }.getOrNull() }
                ?: FocusPhase.WORK,
            mode = prefs[Keys.FOCUS_MODE]?.let { runCatching { FocusMode.valueOf(it) }.getOrNull() }
                ?: FocusMode.POMODORO,
            habitId = rawHabitId.takeIf { it > 0L },
            habitName = prefs[Keys.FOCUS_HABIT_NAME]?.takeIf { it.isNotBlank() } ?: "Deep Focus",
            targetDurationSeconds = (prefs[Keys.FOCUS_TARGET_SEC] ?: (25 * 60)).coerceAtLeast(60),
            segmentStartElapsedMs = prefs[Keys.FOCUS_SEG_START_ELAPSED] ?: 0L,
            accumulatedSeconds = (prefs[Keys.FOCUS_ACCUMULATED_SEC] ?: 0).coerceAtLeast(0),
            completedRounds = (prefs[Keys.FOCUS_COMPLETED_ROUNDS] ?: 0).coerceAtLeast(0),
            sessionStartedWallMs = prefs[Keys.FOCUS_STARTED_WALL_MS] ?: 0L
        )
    }

    suspend fun getSettingsOnce(): AppSettings = settingsFlow.first()

    suspend fun getActiveFocusStateOnce(): ActiveFocusState = activeFocusStateFlow.first()

    suspend fun saveActiveFocusState(state: ActiveFocusState) {
        context.tomoDataStore.edit {
            it[Keys.FOCUS_IS_ACTIVE] = state.isActive
            it[Keys.FOCUS_IS_RUNNING] = state.isRunning
            it[Keys.FOCUS_PHASE] = state.phase.name
            it[Keys.FOCUS_MODE] = state.mode.name
            it[Keys.FOCUS_HABIT_ID] = state.habitId ?: -1L
            it[Keys.FOCUS_HABIT_NAME] = state.habitName
            it[Keys.FOCUS_TARGET_SEC] = state.targetDurationSeconds
            it[Keys.FOCUS_SEG_START_ELAPSED] = state.segmentStartElapsedMs
            it[Keys.FOCUS_ACCUMULATED_SEC] = state.accumulatedSeconds
            it[Keys.FOCUS_COMPLETED_ROUNDS] = state.completedRounds
            it[Keys.FOCUS_STARTED_WALL_MS] = state.sessionStartedWallMs
        }
    }

    suspend fun clearActiveFocusState() {
        saveActiveFocusState(ActiveFocusState())
    }

    suspend fun setNotificationSoundId(soundId: String) {
        val valid = TomoNotificationSound.fromId(soundId).id
        context.tomoDataStore.edit { it[Keys.NOTIFICATION_SOUND_ID] = valid }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.tomoDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setKeepScreenAwakeFocus(enabled: Boolean) {
        context.tomoDataStore.edit { it[Keys.KEEP_SCREEN_AWAKE_FOCUS] = enabled }
    }

    suspend fun setFocusBreaks(shortMinutes: Int, longMinutes: Int) {
        context.tomoDataStore.edit {
            it[Keys.FOCUS_SHORT_BREAK_MIN] = shortMinutes.coerceIn(1, 30)
            it[Keys.FOCUS_LONG_BREAK_MIN] = longMinutes.coerceIn(5, 60)
        }
    }

    suspend fun getLastNotifiedUpdateVersion(): String =
        context.tomoDataStore.data.first()[Keys.LAST_NOTIFIED_UPDATE_VER].orEmpty()

    suspend fun setLastNotifiedUpdateVersion(version: String) {
        context.tomoDataStore.edit { it[Keys.LAST_NOTIFIED_UPDATE_VER] = version }
    }

    suspend fun getDismissedUpdateVersion(): String =
        context.tomoDataStore.data.first()[Keys.DISMISSED_UPDATE_VER].orEmpty()

    suspend fun setDismissedUpdateVersion(version: String) {
        context.tomoDataStore.edit { it[Keys.DISMISSED_UPDATE_VER] = version }
    }

    suspend fun getLastUpdateCheckMs(): Long =
        context.tomoDataStore.data.first()[Keys.LAST_UPDATE_CHECK_MS] ?: 0L

    suspend fun setLastUpdateCheckMs(ms: Long) {
        context.tomoDataStore.edit { it[Keys.LAST_UPDATE_CHECK_MS] = ms }
    }

    suspend fun getCloudSessionOnce(): CloudAccountSession = cloudSessionFlow.first()

    suspend fun setNotificationMode(mode: NotificationMode) {
        context.tomoDataStore.edit { it[Keys.NOTIFICATION_MODE] = mode.name }
    }

    suspend fun setSmartGapDelayEnabled(enabled: Boolean) {
        context.tomoDataStore.edit { it[Keys.SMART_GAP_DELAY] = enabled }
    }

    suspend fun setQuietHours(enabled: Boolean, startMinutes: Int, endMinutes: Int) {
        context.tomoDataStore.edit {
            it[Keys.QUIET_HOURS_ENABLED] = enabled
            it[Keys.QUIET_START_MIN] = startMinutes.coerceIn(0, 1439)
            it[Keys.QUIET_END_MIN] = endMinutes.coerceIn(0, 1439)
        }
    }

    suspend fun setMirrorToHabitsCalendar(enabled: Boolean, calendarId: Long? = null) {
        context.tomoDataStore.edit {
            it[Keys.MIRROR_HABITS_CAL] = enabled
            if (calendarId != null) it[Keys.HABITS_CAL_ID] = calendarId
        }
    }

    suspend fun setVisibleCalendarIds(ids: Set<Long>) {
        context.tomoDataStore.edit { prefs ->
            prefs[Keys.VISIBLE_CAL_IDS] = ids.map { it.toString() }.toSet()
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.tomoDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setClockFormat(format: ClockFormat) {
        context.tomoDataStore.edit { it[Keys.CLOCK_FORMAT] = format.name }
    }

    suspend fun completeOnboarding(profileName: String = "", profileEmail: String = "", offline: Boolean = true) {
        context.tomoDataStore.edit {
            it[Keys.HAS_ONBOARDED] = true
            if (profileName.isNotBlank()) it[Keys.PROFILE_NAME] = profileName.trim()
            if (profileEmail.isNotBlank()) it[Keys.PROFILE_EMAIL] = profileEmail.trim()
            it[Keys.IS_OFFLINE_PROFILE] = offline
        }
    }

    suspend fun saveCloudSession(session: CloudAccountSession) {
        context.tomoDataStore.edit {
            it[Keys.CLOUD_EMAIL] = session.email
            it[Keys.CLOUD_USER_ID] = session.userId
            it[Keys.CLOUD_ACCESS_TOKEN] = session.accessToken
            it[Keys.CLOUD_REFRESH_TOKEN] = session.refreshToken
            it[Keys.CLOUD_SERVER_URL] = session.serverUrl
            it[Keys.CLOUD_ANON_KEY] = session.anonKey
            it[Keys.CLOUD_LAST_SYNCED_MS] = session.lastSyncedEpochMs
            if (session.email.isNotBlank()) {
                it[Keys.PROFILE_EMAIL] = session.email
                it[Keys.IS_OFFLINE_PROFILE] = false
            }
        }
    }

    suspend fun signOutCloud() {
        context.tomoDataStore.edit {
            it.remove(Keys.CLOUD_EMAIL)
            it.remove(Keys.CLOUD_USER_ID)
            it.remove(Keys.CLOUD_ACCESS_TOKEN)
            it.remove(Keys.CLOUD_REFRESH_TOKEN)
            it.remove(Keys.CLOUD_LAST_SYNCED_MS)
            it[Keys.IS_OFFLINE_PROFILE] = true
        }
    }
}
