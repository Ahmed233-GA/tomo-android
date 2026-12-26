package com.tomo.habits.core.cloud

import com.tomo.habits.core.data.BackupSerializer
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitLogType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AppSyncCoordinatorTest {

    private class FakeCloudPort : CloudSyncPort {
        var fetchHandler: suspend (CloudAccountSession) -> Result<RemoteBackupSnapshot?> = { Result.success(null) }
        var uploadHandler: suspend (CloudAccountSession, String, Long) -> Result<Long> = { _, _, ts -> Result.success(ts) }
        var refreshHandler: suspend (CloudAccountSession) -> Result<CloudAccountSession> = { s ->
            Result.success(s.copy(accessToken = "refreshed_access", refreshToken = "refreshed_refresh"))
        }
        var deleteHandler: suspend (CloudAccountSession) -> Result<Unit> = { Result.success(Unit) }

        var fetchCalls = 0
        var uploadCalls = 0
        var refreshCalls = 0
        val seenAccessTokensOnUpload = mutableListOf<String>()
        val seenAccessTokensOnFetch = mutableListOf<String>()

        override suspend fun refreshSession(session: CloudAccountSession): Result<CloudAccountSession> {
            refreshCalls++
            return refreshHandler(session)
        }

        override suspend fun fetchRemoteBackupOrNull(session: CloudAccountSession): Result<RemoteBackupSnapshot?> {
            fetchCalls++
            seenAccessTokensOnFetch += session.accessToken
            return fetchHandler(session)
        }

        override suspend fun uploadBackup(
            session: CloudAccountSession,
            backupJson: String,
            updatedAtMs: Long
        ): Result<Long> {
            uploadCalls++
            seenAccessTokensOnUpload += session.accessToken
            return uploadHandler(session, backupJson, updatedAtMs)
        }

        override suspend fun deleteCloudAccount(session: CloudAccountSession): Result<Unit> {
            return deleteHandler(session)
        }
    }

    private class FakeLocalPort(
        var session: CloudAccountSession
    ) : LocalSyncPort {
        var snapshotJson: String = BackupSerializer.exportJson(
            habits = listOf(
                Habit(
                    id = 1L,
                    name = "Morning Walk",
                    logType = HabitLogType.CHECK,
                    createdDateEpochDay = 20_000L
                )
            ),
            entries = emptyList(),
            reminders = emptyList()
        )
        val appliedPayloads = mutableListOf<String>()
        var clearedCount = 0

        override suspend fun getCloudSession(): CloudAccountSession = session
        override suspend fun saveCloudSession(session: CloudAccountSession) {
            this.session = session
        }

        override suspend fun clearCloudSession() {
            clearedCount++
            session = CloudAccountSession()
        }

        override suspend fun exportLocalSnapshotJson(): String = snapshotJson
        override suspend fun applyRemoteSnapshot(payloadJson: String) {
            appliedPayloads += payloadJson
        }
    }

    private fun signedInSession(lastSyncedMs: Long = 1_000L) = CloudAccountSession(
        email = "user@example.com",
        userId = "uid-1",
        accessToken = "initial_access",
        refreshToken = "initial_refresh",
        serverUrl = "https://project.supabase.co",
        anonKey = "sb_publishable_test",
        lastSyncedEpochMs = lastSyncedMs
    )

    @Test
    fun failedLaunchPull_blocksDebouncedAutoPushUntilPullSucceeds() = runTest {
        val cloud = FakeCloudPort()
        val local = FakeLocalPort(signedInSession(lastSyncedMs = 1_000L))
        cloud.fetchHandler = { Result.failure(IOException("Offline")) }

        val coordinator = AppSyncCoordinator(
            cloudPort = cloud,
            localPort = local,
            scope = backgroundScope,
            debounceMs = 2_500L,
            clockMs = { 10_000L }
        )

        val launchResult = coordinator.onAppLaunchOrSignIn()
        assertTrue(launchResult is SyncResult.Error)
        assertFalse(coordinator.lastPullSucceeded)
        assertEquals(SyncUiState.OFFLINE_OR_ERROR, coordinator.syncState.value)

        // Local change must NOT schedule an auto-push when initial pull failed
        coordinator.scheduleLocalChangePush()
        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(0, cloud.uploadCalls)

        // Once network recovers on resume, pull succeeds and arms auto-push
        cloud.fetchHandler = { Result.success(RemoteBackupSnapshot(local.snapshotJson, updatedAtMs = 1_000L)) }
        val resumeResult = coordinator.onAppResume()
        assertEquals(SyncResult.UpToDate, resumeResult)
        assertTrue(coordinator.lastPullSucceeded)

        coordinator.scheduleLocalChangePush()
        advanceTimeBy(2_600L)
        runCurrent()
        assertEquals(1, cloud.uploadCalls)
        assertEquals(10_000L, local.session.lastSyncedEpochMs)
    }

    @Test
    fun http401OnDownload_refreshesTokenOnceAndAppliesRemoteSnapshot() = runTest {
        val cloud = FakeCloudPort()
        val local = FakeLocalPort(signedInSession(lastSyncedMs = 1_000L))
        val remotePayload = local.snapshotJson

        cloud.fetchHandler = { session ->
            if (session.accessToken == "initial_access") {
                Result.failure(CloudHttpException(401, "JWT expired"))
            } else {
                Result.success(RemoteBackupSnapshot(remotePayload, updatedAtMs = 5_000L))
            }
        }

        val coordinator = AppSyncCoordinator(
            cloudPort = cloud,
            localPort = local,
            scope = backgroundScope,
            debounceMs = 2_500L
        )

        val result = coordinator.onAppLaunchOrSignIn()
        assertEquals(SyncResult.PulledRemote(5_000L), result)
        assertEquals(1, cloud.refreshCalls)
        assertEquals(listOf("initial_access", "refreshed_access"), cloud.seenAccessTokensOnFetch)
        assertEquals("refreshed_access", local.session.accessToken)
        assertEquals("refreshed_refresh", local.session.refreshToken)
        assertEquals(5_000L, local.session.lastSyncedEpochMs)
        assertEquals(1, local.appliedPayloads.size)
        assertTrue(coordinator.lastPullSucceeded)
    }

    @Test
    fun http401OnUpload_refreshesTokenOnceAndRetriesUpload() = runTest {
        val cloud = FakeCloudPort()
        val local = FakeLocalPort(signedInSession(lastSyncedMs = 2_000L))
        cloud.fetchHandler = { Result.success(RemoteBackupSnapshot(local.snapshotJson, updatedAtMs = 2_000L)) }
        cloud.uploadHandler = { session, _, ts ->
            if (session.accessToken == "initial_access") {
                Result.failure(CloudHttpException(401, "JWT expired"))
            } else {
                Result.success(ts)
            }
        }

        val coordinator = AppSyncCoordinator(
            cloudPort = cloud,
            localPort = local,
            scope = backgroundScope,
            debounceMs = 2_500L,
            clockMs = { 9_000L }
        )

        val result = coordinator.manualUpload(forceOverwrite = false)
        assertEquals(SyncResult.PushedLocal(9_000L), result)
        assertEquals(1, cloud.refreshCalls)
        assertEquals(listOf("initial_access", "refreshed_access"), cloud.seenAccessTokensOnUpload)
        assertEquals("refreshed_access", local.session.accessToken)
        assertEquals(9_000L, local.session.lastSyncedEpochMs)
    }

    @Test
    fun staleUpload_isRejectedWhenRemoteUpdatedAtMsIsNewer() = runTest {
        val cloud = FakeCloudPort()
        val local = FakeLocalPort(signedInSession(lastSyncedMs = 1_000L))

        // Initial launch pull is up-to-date
        cloud.fetchHandler = { Result.success(RemoteBackupSnapshot(local.snapshotJson, updatedAtMs = 1_000L)) }
        val coordinator = AppSyncCoordinator(
            cloudPort = cloud,
            localPort = local,
            scope = backgroundScope,
            debounceMs = 2_500L,
            clockMs = { 10_000L }
        )
        assertEquals(SyncResult.UpToDate, coordinator.onAppLaunchOrSignIn())

        // Another device / MCP writes a newer remote snapshot before local device pushes
        cloud.fetchHandler = { Result.success(RemoteBackupSnapshot(local.snapshotJson, updatedAtMs = 7_500L)) }

        val uploadResult = coordinator.manualUpload(forceOverwrite = false)
        assertEquals(SyncResult.ConflictRemoteNewer(7_500L), uploadResult)
        assertEquals(SyncUiState.CONFLICT_REMOTE_NEWER, coordinator.syncState.value)
        assertEquals(0, cloud.uploadCalls)
    }

    @Test
    fun onAppResume_pullsNewerRemoteChangesAndSuppressesEchoAutoPush() = runTest {
        val cloud = FakeCloudPort()
        val local = FakeLocalPort(signedInSession(lastSyncedMs = 2_000L))
        val remotePayload = local.snapshotJson

        cloud.fetchHandler = { Result.success(RemoteBackupSnapshot(remotePayload, updatedAtMs = 6_000L)) }

        val coordinator = AppSyncCoordinator(
            cloudPort = cloud,
            localPort = local,
            scope = backgroundScope,
            debounceMs = 2_500L,
            clockMs = { 12_000L }
        )

        val resumeResult = coordinator.onAppResume()
        assertEquals(SyncResult.PulledRemote(6_000L), resumeResult)
        assertEquals(1, local.appliedPayloads.size)
        assertEquals(6_000L, local.session.lastSyncedEpochMs)

        // Immediate Room flow emission caused by remote restore must NOT echo back to cloud
        coordinator.scheduleLocalChangePush()
        advanceTimeBy(3_000L)
        runCurrent()
        assertEquals(0, cloud.uploadCalls)

        // Subsequent real user edit DOES push cleanly
        coordinator.scheduleLocalChangePush()
        advanceTimeBy(2_600L)
        runCurrent()
        assertEquals(1, cloud.uploadCalls)
    }

    @Test
    fun backupSerializer_rejectsEmptyAndMalformedJsonBeforeRestore() {
        val invalidPayloads = listOf(
            "",
            "{}",
            """{"habits":[]}""",
            """{"schemaVersion":99,"habits":[],"entries":[]}""",
            """{"schemaVersion":2,"habits":{},"entries":[]}""",
            """{"schemaVersion":2,"habits":[]}"""
        )
        for (raw in invalidPayloads) {
            val result = BackupSerializer.validateAndInspect(raw)
            assertTrue("Expected failure for payload: $raw", result.isFailure)
        }

        val validJson = BackupSerializer.exportJson(
            habits = listOf(Habit(id = 1L, name = "Read", createdDateEpochDay = 20_000L)),
            entries = emptyList(),
            reminders = emptyList()
        )
        val restored = BackupSerializer.importSnapshotFull(validJson)
        assertEquals(1, restored.summary.habitCount)
        assertEquals(BackupSerializer.CURRENT_SCHEMA_VERSION, restored.summary.schemaVersion)
    }
}
