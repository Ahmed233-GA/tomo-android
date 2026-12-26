package com.tomo.habits.core.cloud

import com.tomo.habits.core.data.BackupSerializer
import com.tomo.habits.core.data.HabitRepository
import com.tomo.habits.core.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface CloudSyncPort {
    suspend fun refreshSession(session: CloudAccountSession): Result<CloudAccountSession>
    suspend fun fetchRemoteBackupOrNull(session: CloudAccountSession): Result<RemoteBackupSnapshot?>
    suspend fun uploadBackup(session: CloudAccountSession, backupJson: String, updatedAtMs: Long): Result<Long>
    suspend fun deleteCloudAccount(session: CloudAccountSession): Result<Unit>
}

interface LocalSyncPort {
    suspend fun getCloudSession(): CloudAccountSession
    suspend fun saveCloudSession(session: CloudAccountSession)
    suspend fun clearCloudSession()
    suspend fun exportLocalSnapshotJson(): String
    suspend fun applyRemoteSnapshot(payloadJson: String)
}

enum class SyncUiState {
    IDLE,
    SYNCING,
    OFFLINE_OR_ERROR,
    CONFLICT_REMOTE_NEWER
}

sealed class SyncResult {
    data object SkippedNotSignedIn : SyncResult()
    data object UpToDate : SyncResult()
    data class PulledRemote(val remoteUpdatedAtMs: Long) : SyncResult()
    data class PushedLocal(val updatedAtMs: Long) : SyncResult()
    data class ConflictRemoteNewer(val remoteUpdatedAtMs: Long) : SyncResult()
    data class Error(val message: String, val unauthorized: Boolean = false) : SyncResult()
}

/**
 * Off-UI cloud sync coordinator for Tomo.
 * - Gates debounced auto-push strictly on [lastPullSucceeded] == true (never pushes after a failed launch pull).
 * - Automatically retries once on HTTP 401 after refreshing the Supabase session token.
 * - Guards uploads with `updated_at_ms` optimistic concurrency so a stale device never overwrites a newer remote snapshot.
 * - Exposes [onAppResume] for lifecycle ON_RESUME sync refreshes.
 */
class AppSyncCoordinator(
    private val cloudPort: CloudSyncPort,
    private val localPort: LocalSyncPort,
    private val scope: CoroutineScope,
    private val debounceMs: Long = 2_500L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {

    private val syncMutex = Mutex()
    private val _syncState = MutableStateFlow(SyncUiState.IDLE)
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    @Volatile
    var lastPullSucceeded: Boolean = false
        private set

    @Volatile
    private var suppressNextAutoPush: Boolean = false

    private var debounceJob: Job? = null

    /** Called on app launch or right after sign-in. Must succeed before auto-push is armed. */
    suspend fun onAppLaunchOrSignIn(): SyncResult = syncMutex.withLock {
        pullIfRemoteNewer(isInitialOrResume = true)
    }

    /** Called on Activity ON_RESUME to pick up changes made on another device or via MCP. */
    suspend fun onAppResume(): SyncResult = syncMutex.withLock {
        pullIfRemoteNewer(isInitialOrResume = true)
    }

    /**
     * Schedules a debounced background push when local data changes.
     * Strictly gated on [lastPullSucceeded] == true so an offline/failed launch never overwrites cloud data.
     */
    fun scheduleLocalChangePush() {
        if (!lastPullSucceeded) return
        if (suppressNextAutoPush) {
            suppressNextAutoPush = false
            return
        }
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(debounceMs)
            syncMutex.withLock {
                if (!lastPullSucceeded) return@withLock
                pushLocalSnapshotInternal(forceOverwrite = false)
            }
        }
    }

    /** Explicit manual upload from Settings -> Cloud Sync. */
    suspend fun manualUpload(forceOverwrite: Boolean = false): SyncResult = syncMutex.withLock {
        debounceJob?.cancel()
        pushLocalSnapshotInternal(forceOverwrite = forceOverwrite)
    }

    /** Explicit manual restore from Settings -> Cloud Sync (always pulls remote snapshot). */
    suspend fun manualRestore(): SyncResult = syncMutex.withLock {
        debounceJob?.cancel()
        val session = localPort.getCloudSession()
        if (!session.isSignedIn || !session.isServerConfigured) {
            _syncState.value = SyncUiState.IDLE
            return@withLock SyncResult.SkippedNotSignedIn
        }
        _syncState.value = SyncUiState.SYNCING
        val (activeSession, fetchResult) = withAutoRefresh(session) { active ->
            cloudPort.fetchRemoteBackupOrNull(active)
        }
        fetchResult.fold(
            onSuccess = { remote ->
                if (remote == null) {
                    lastPullSucceeded = true
                    _syncState.value = SyncUiState.OFFLINE_OR_ERROR
                    SyncResult.Error("No cloud backup found yet for ${activeSession.email}")
                } else {
                    runCatching {
                        suppressNextAutoPush = true
                        localPort.applyRemoteSnapshot(remote.payload)
                        val syncedAt = maxOf(remote.updatedAtMs, activeSession.lastSyncedEpochMs)
                        localPort.saveCloudSession(activeSession.copy(lastSyncedEpochMs = syncedAt))
                        lastPullSucceeded = true
                        _syncState.value = SyncUiState.IDLE
                        SyncResult.PulledRemote(remote.updatedAtMs)
                    }.getOrElse { err ->
                        suppressNextAutoPush = false
                        _syncState.value = SyncUiState.OFFLINE_OR_ERROR
                        SyncResult.Error(err.message ?: "Could not apply cloud backup")
                    }
                }
            },
            onFailure = { err ->
                _syncState.value = SyncUiState.OFFLINE_OR_ERROR
                SyncResult.Error(
                    message = err.message ?: "Cloud restore failed",
                    unauthorized = (err as? CloudHttpException)?.isUnauthorized == true
                )
            }
        )
    }

    /** Deletes the remote cloud account (with 401 refresh-retry) and clears local tokens cleanly. */
    suspend fun deleteCloudAccount(): Result<Unit> = syncMutex.withLock {
        debounceJob?.cancel()
        val session = localPort.getCloudSession()
        if (!session.isSignedIn) {
            localPort.clearCloudSession()
            resetStateLocked()
            return@withLock Result.success(Unit)
        }
        _syncState.value = SyncUiState.SYNCING
        val (_, deleteResult) = withAutoRefresh(session) { active ->
            cloudPort.deleteCloudAccount(active)
        }
        deleteResult.onSuccess {
            localPort.clearCloudSession()
            resetStateLocked()
        }.onFailure {
            _syncState.value = SyncUiState.OFFLINE_OR_ERROR
        }
        deleteResult
    }

    fun resetForSignOut() {
        debounceJob?.cancel()
        debounceJob = null
        lastPullSucceeded = false
        suppressNextAutoPush = false
        _syncState.value = SyncUiState.IDLE
    }

    private fun resetStateLocked() {
        debounceJob?.cancel()
        debounceJob = null
        lastPullSucceeded = false
        suppressNextAutoPush = false
        _syncState.value = SyncUiState.IDLE
    }

    private suspend fun pullIfRemoteNewer(isInitialOrResume: Boolean): SyncResult {
        val session = localPort.getCloudSession()
        if (!session.isSignedIn || !session.isServerConfigured) {
            lastPullSucceeded = false
            _syncState.value = SyncUiState.IDLE
            return SyncResult.SkippedNotSignedIn
        }

        _syncState.value = SyncUiState.SYNCING
        val (activeSession, fetchResult) = withAutoRefresh(session) { active ->
            cloudPort.fetchRemoteBackupOrNull(active)
        }

        return fetchResult.fold(
            onSuccess = { remote ->
                if (remote != null && remote.updatedAtMs > activeSession.lastSyncedEpochMs) {
                    runCatching {
                        suppressNextAutoPush = true
                        localPort.applyRemoteSnapshot(remote.payload)
                        localPort.saveCloudSession(activeSession.copy(lastSyncedEpochMs = remote.updatedAtMs))
                        lastPullSucceeded = true
                        _syncState.value = SyncUiState.IDLE
                        SyncResult.PulledRemote(remote.updatedAtMs)
                    }.getOrElse { err ->
                        suppressNextAutoPush = false
                        if (isInitialOrResume) lastPullSucceeded = false
                        _syncState.value = SyncUiState.OFFLINE_OR_ERROR
                        SyncResult.Error(err.message ?: "Failed to restore newer remote backup")
                    }
                } else {
                    lastPullSucceeded = true
                    _syncState.value = SyncUiState.IDLE
                    SyncResult.UpToDate
                }
            },
            onFailure = { err ->
                if (isInitialOrResume) {
                    lastPullSucceeded = false
                }
                _syncState.value = SyncUiState.OFFLINE_OR_ERROR
                SyncResult.Error(
                    message = err.message ?: "Cloud pull failed",
                    unauthorized = (err as? CloudHttpException)?.isUnauthorized == true
                )
            }
        )
    }

    private suspend fun pushLocalSnapshotInternal(forceOverwrite: Boolean): SyncResult {
        val session = localPort.getCloudSession()
        if (!session.isSignedIn || !session.isServerConfigured) {
            _syncState.value = SyncUiState.IDLE
            return SyncResult.SkippedNotSignedIn
        }

        _syncState.value = SyncUiState.SYNCING
        var activeSession = session

        // Optimistic concurrency check: verify remote updated_at_ms is not newer before uploading.
        if (!forceOverwrite) {
            val (checkedSession, remoteCheck) = withAutoRefresh(activeSession) { active ->
                cloudPort.fetchRemoteBackupOrNull(active)
            }
            activeSession = checkedSession
            val remote = remoteCheck.getOrElse { err ->
                _syncState.value = SyncUiState.OFFLINE_OR_ERROR
                return SyncResult.Error(
                    message = err.message ?: "Could not verify remote sync state before upload",
                    unauthorized = (err as? CloudHttpException)?.isUnauthorized == true
                )
            }
            if (remote != null && remote.updatedAtMs > activeSession.lastSyncedEpochMs) {
                _syncState.value = SyncUiState.CONFLICT_REMOTE_NEWER
                return SyncResult.ConflictRemoteNewer(remote.updatedAtMs)
            }
        }

        val snapshotJson = runCatching { localPort.exportLocalSnapshotJson() }.getOrElse { err ->
            _syncState.value = SyncUiState.OFFLINE_OR_ERROR
            return SyncResult.Error(err.message ?: "Could not export local snapshot")
        }

        val candidateTs = maxOf(clockMs(), activeSession.lastSyncedEpochMs + 1L)
        val (uploadedSession, uploadResult) = withAutoRefresh(activeSession) { active ->
            cloudPort.uploadBackup(active, snapshotJson, candidateTs)
        }

        return uploadResult.fold(
            onSuccess = { persistedTs ->
                localPort.saveCloudSession(uploadedSession.copy(lastSyncedEpochMs = persistedTs))
                lastPullSucceeded = true
                _syncState.value = SyncUiState.IDLE
                SyncResult.PushedLocal(persistedTs)
            },
            onFailure = { err ->
                _syncState.value = SyncUiState.OFFLINE_OR_ERROR
                SyncResult.Error(
                    message = err.message ?: "Cloud upload failed",
                    unauthorized = (err as? CloudHttpException)?.isUnauthorized == true
                )
            }
        )
    }

    /**
     * Runs [block] with [initialSession]. If it fails with HTTP 401 and a refresh token is
     * present, refreshes the session once, persists the new tokens, and retries [block] once.
     */
    private suspend fun <T> withAutoRefresh(
        initialSession: CloudAccountSession,
        block: suspend (CloudAccountSession) -> Result<T>
    ): Pair<CloudAccountSession, Result<T>> {
        val first = block(initialSession)
        if (first.isSuccess) return initialSession to first

        val err = first.exceptionOrNull()
        val isUnauthorized = (err as? CloudHttpException)?.isUnauthorized == true
        if (!isUnauthorized || initialSession.refreshToken.isBlank()) {
            return initialSession to first
        }

        val refreshResult = cloudPort.refreshSession(initialSession)
        val refreshed = refreshResult.getOrElse { refreshErr ->
            return initialSession to Result.failure(refreshErr)
        }
        localPort.saveCloudSession(refreshed)
        val retried = block(refreshed)
        return refreshed to retried
    }
}

class EmailCloudSyncPortAdapter(
    private val manager: EmailCloudSyncManager
) : CloudSyncPort {
    override suspend fun refreshSession(session: CloudAccountSession): Result<CloudAccountSession> =
        manager.refreshSession(session)

    override suspend fun fetchRemoteBackupOrNull(session: CloudAccountSession): Result<RemoteBackupSnapshot?> =
        manager.fetchRemoteBackupOrNull(session)

    override suspend fun uploadBackup(
        session: CloudAccountSession,
        backupJson: String,
        updatedAtMs: Long
    ): Result<Long> = manager.uploadBackup(session, backupJson, updatedAtMs)

    override suspend fun deleteCloudAccount(session: CloudAccountSession): Result<Unit> =
        manager.deleteCloudAccount(session)
}

class DefaultLocalSyncPort(
    private val settingsRepository: SettingsRepository,
    private val habitRepository: HabitRepository,
    private val onAfterRemoteRestore: suspend () -> Unit = {}
) : LocalSyncPort {
    override suspend fun getCloudSession(): CloudAccountSession =
        settingsRepository.getCloudSessionOnce()

    override suspend fun saveCloudSession(session: CloudAccountSession) {
        settingsRepository.saveCloudSession(session)
    }

    override suspend fun clearCloudSession() {
        settingsRepository.signOutCloud()
    }

    override suspend fun exportLocalSnapshotJson(): String {
        return BackupSerializer.exportJson(
            habits = habitRepository.getAllHabitsOnce(),
            entries = habitRepository.getAllEntriesOnce(),
            reminders = habitRepository.getAllRemindersOnce(),
            focusSessions = habitRepository.getAllFocusSessionsOnce()
        )
    }

    override suspend fun applyRemoteSnapshot(payloadJson: String) {
        val restored = BackupSerializer.importSnapshotFull(payloadJson)
        habitRepository.replaceAllFromBackup(
            habits = restored.habits,
            entries = restored.entries,
            reminders = restored.reminders,
            focusSessions = restored.focusSessions
        )
        onAfterRemoteRestore()
    }
}
