package com.tomo.habits.core.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * Supabase REST config for Tomo opt-in BYO-Supabase Email Sign-In & Cloud Backup Sync (Option A).
 * Defaults come from flavor-specific [FlavorCloudDefaults] (empty in Play Store builds).
 */
object CloudSyncConfig {
    val DEFAULT_SUPABASE_URL: String get() = FlavorCloudDefaults.defaultSupabaseUrl
    val DEFAULT_SUPABASE_ANON_KEY: String get() = FlavorCloudDefaults.defaultSupabaseAnonKey
    const val BACKUPS_TABLE = "tomo_backups"

    fun normalizeServerUrl(raw: String): String {
        return raw.trim()
            .removeSuffix("/rest/v1/")
            .removeSuffix("/rest/v1")
            .trimEnd('/')
    }

    fun isValidHttpsServerUrl(raw: String): Boolean {
        val cleaned = normalizeServerUrl(raw)
        if (!cleaned.startsWith("https://")) return false
        return runCatching {
            val uri = URI(cleaned)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }
}

class CloudHttpException(
    val statusCode: Int,
    message: String
) : IllegalStateException(message) {
    val isUnauthorized: Boolean get() = statusCode == 401
    val isConflict: Boolean get() = statusCode == 409 || statusCode == 412
}

data class RemoteBackupSnapshot(
    val payload: String,
    val updatedAtMs: Long
)

data class CloudAccountSession(
    val email: String = "",
    val userId: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val serverUrl: String = CloudSyncConfig.DEFAULT_SUPABASE_URL,
    val anonKey: String = CloudSyncConfig.DEFAULT_SUPABASE_ANON_KEY,
    val lastSyncedEpochMs: Long = 0L
) {
    val isSignedIn: Boolean get() = email.isNotBlank() && accessToken.isNotBlank() && userId.isNotBlank()
    val isServerConfigured: Boolean get() = CloudSyncConfig.isValidHttpsServerUrl(serverUrl) && anonKey.isNotBlank()
    val customSupabaseUrl: String get() = serverUrl
    val customSupabaseAnonKey: String get() = anonKey
}

data class AuthResult(
    val session: CloudAccountSession,
    val requiresEmailConfirmation: Boolean = false
)

/**
 * Pure-Kotlin Supabase REST client (GoTrue + PostgREST + Edge Functions) for BYO-Supabase sync.
 * Zero Firebase, zero Google Play Services — runs strictly on [Dispatchers.IO] over HTTPS.
 */
class EmailCloudSyncManager {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun signUpWithEmail(
        serverUrl: String = CloudSyncConfig.DEFAULT_SUPABASE_URL,
        anonKey: String = CloudSyncConfig.DEFAULT_SUPABASE_ANON_KEY,
        email: String,
        password: String
    ): Result<AuthResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = validateServerUrl(serverUrl)
            require(anonKey.isNotBlank()) { "Supabase publishable key is required" }
            require(email.contains("@")) { "Please enter a valid email address" }
            require(password.length >= 6) { "Password must be at least 6 characters" }

            val body = buildJsonObject {
                put("email", email.trim())
                put("password", password)
            }.toString()

            val response = httpRequest(
                method = "POST",
                url = "$cleanUrl/auth/v1/signup",
                headers = mapOf(
                    "apikey" to anonKey.trim(),
                    "Content-Type" to "application/json"
                ),
                body = body
            )

            val root = json.parseToJsonElement(response).jsonObject
            val accessToken = root["access_token"]?.jsonPrimitive?.content.orEmpty()
            val refreshToken = root["refresh_token"]?.jsonPrimitive?.content.orEmpty()
            val userObj = root["user"]?.jsonObject ?: root
            val userId = userObj["id"]?.jsonPrimitive?.content.orEmpty()
            val resolvedEmail = userObj["email"]?.jsonPrimitive?.content ?: email.trim()

            AuthResult(
                session = CloudAccountSession(
                    email = resolvedEmail,
                    userId = userId,
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    serverUrl = cleanUrl,
                    anonKey = anonKey.trim()
                ),
                requiresEmailConfirmation = accessToken.isBlank()
            )
        }
    }

    suspend fun signInWithEmail(
        serverUrl: String = CloudSyncConfig.DEFAULT_SUPABASE_URL,
        anonKey: String = CloudSyncConfig.DEFAULT_SUPABASE_ANON_KEY,
        email: String,
        password: String
    ): Result<CloudAccountSession> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = validateServerUrl(serverUrl)
            require(anonKey.isNotBlank()) { "Supabase publishable key is required" }
            require(email.contains("@")) { "Please enter a valid email address" }
            require(password.isNotEmpty()) { "Please enter your password" }

            val body = buildJsonObject {
                put("email", email.trim())
                put("password", password)
            }.toString()

            val response = httpRequest(
                method = "POST",
                url = "$cleanUrl/auth/v1/token?grant_type=password",
                headers = mapOf(
                    "apikey" to anonKey.trim(),
                    "Content-Type" to "application/json"
                ),
                body = body
            )

            val root = json.parseToJsonElement(response).jsonObject
            val accessToken = root["access_token"]?.jsonPrimitive?.content.orEmpty()
            val refreshToken = root["refresh_token"]?.jsonPrimitive?.content.orEmpty()
            val userObj = root["user"]?.jsonObject
            val userId = userObj?.get("id")?.jsonPrimitive?.content.orEmpty()
            val resolvedEmail = userObj?.get("email")?.jsonPrimitive?.content ?: email.trim()
            require(accessToken.isNotBlank() && userId.isNotBlank()) {
                "Sign in failed: missing session token"
            }

            CloudAccountSession(
                email = resolvedEmail,
                userId = userId,
                accessToken = accessToken,
                refreshToken = refreshToken,
                serverUrl = cleanUrl,
                anonKey = anonKey.trim()
            )
        }
    }

    suspend fun sendPasswordReset(
        serverUrl: String = CloudSyncConfig.DEFAULT_SUPABASE_URL,
        anonKey: String = CloudSyncConfig.DEFAULT_SUPABASE_ANON_KEY,
        email: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = validateServerUrl(serverUrl)
            require(anonKey.isNotBlank()) { "Supabase publishable key is required" }
            require(email.contains("@")) { "Please enter a valid email address" }

            val body = buildJsonObject {
                put("email", email.trim())
            }.toString()

            httpRequest(
                method = "POST",
                url = "$cleanUrl/auth/v1/recover",
                headers = mapOf(
                    "apikey" to anonKey.trim(),
                    "Content-Type" to "application/json"
                ),
                body = body
            )
            Unit
        }
    }

    /**
     * Permanently deletes the signed-in cloud account and its backup row via the
     * user's BYO-Supabase `delete-account` Edge Function (`POST /functions/v1/delete-account`).
     */
    suspend fun deleteCloudAccount(session: CloudAccountSession): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(session.isSignedIn) { "Sign in with email first" }
            val cleanUrl = validateServerUrl(session.serverUrl)
            require(session.anonKey.isNotBlank()) { "Supabase publishable key is required" }

            httpRequest(
                method = "POST",
                url = "$cleanUrl/functions/v1/delete-account",
                headers = mapOf(
                    "apikey" to session.anonKey.trim(),
                    "Authorization" to "Bearer ${session.accessToken}",
                    "Content-Type" to "application/json"
                ),
                body = "{}"
            )
            Unit
        }
    }

    suspend fun refreshSession(session: CloudAccountSession): Result<CloudAccountSession> = withContext(Dispatchers.IO) {
        runCatching {
            require(session.refreshToken.isNotBlank()) { "No refresh token available" }
            val cleanUrl = validateServerUrl(session.serverUrl)
            require(session.anonKey.isNotBlank()) { "Supabase publishable key is required" }
            val body = buildJsonObject {
                put("refresh_token", session.refreshToken)
            }.toString()

            val response = httpRequest(
                method = "POST",
                url = "$cleanUrl/auth/v1/token?grant_type=refresh_token",
                headers = mapOf(
                    "apikey" to session.anonKey.trim(),
                    "Content-Type" to "application/json"
                ),
                body = body
            )

            val root = json.parseToJsonElement(response).jsonObject
            val newAccess = root["access_token"]?.jsonPrimitive?.content.orEmpty()
            val newRefresh = root["refresh_token"]?.jsonPrimitive?.content.orEmpty()
            require(newAccess.isNotBlank()) { "Session refresh returned empty token" }

            session.copy(
                accessToken = newAccess,
                refreshToken = newRefresh.ifBlank { session.refreshToken }
            )
        }
    }

    suspend fun uploadBackup(
        session: CloudAccountSession,
        backupJson: String,
        updatedAtMs: Long = System.currentTimeMillis()
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            require(session.isSignedIn) { "Sign in with email first" }
            val cleanUrl = validateServerUrl(session.serverUrl)
            require(session.anonKey.isNotBlank()) { "Supabase publishable key is required" }
            val body = buildJsonObject {
                put("user_id", session.userId)
                put("payload", backupJson)
                put("updated_at_ms", updatedAtMs)
            }.toString()

            httpRequest(
                method = "POST",
                url = "$cleanUrl/rest/v1/${CloudSyncConfig.BACKUPS_TABLE}?on_conflict=user_id",
                headers = mapOf(
                    "apikey" to session.anonKey.trim(),
                    "Authorization" to "Bearer ${session.accessToken}",
                    "Content-Type" to "application/json",
                    "Prefer" to "resolution=merge-duplicates,return=minimal"
                ),
                body = body
            )
            updatedAtMs
        }
    }

    suspend fun downloadBackup(session: CloudAccountSession): Result<String> =
        downloadBackupWithTimestamp(session).map { it.first }

    /**
     * Fetches the remote backup row if present, returning `Result.success(null)` when
     * the account is authenticated and reachable but has no cloud backup row yet.
     */
    suspend fun fetchRemoteBackupOrNull(
        session: CloudAccountSession
    ): Result<RemoteBackupSnapshot?> = withContext(Dispatchers.IO) {
        runCatching {
            require(session.isSignedIn) { "Sign in with email first" }
            val cleanUrl = validateServerUrl(session.serverUrl)
            require(session.anonKey.isNotBlank()) { "Supabase publishable key is required" }
            val response = httpRequest(
                method = "GET",
                url = "$cleanUrl/rest/v1/${CloudSyncConfig.BACKUPS_TABLE}?user_id=eq.${session.userId}&select=payload,updated_at_ms&limit=1",
                headers = mapOf(
                    "apikey" to session.anonKey.trim(),
                    "Authorization" to "Bearer ${session.accessToken}"
                ),
                body = null
            )
            val arr: JsonArray = json.parseToJsonElement(response).jsonArray
            if (arr.isEmpty()) return@runCatching null
            val row: JsonObject = arr.first().jsonObject
            val payload = row["payload"]?.jsonPrimitive?.content
                ?: error("Cloud backup payload is empty")
            val updatedAt = row["updated_at_ms"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
            RemoteBackupSnapshot(payload = payload, updatedAtMs = updatedAt)
        }
    }

    /** Downloads latest cloud backup along with its server updated_at_ms (used for 2-way MCP Auto-Sync). */
    suspend fun downloadBackupWithTimestamp(
        session: CloudAccountSession
    ): Result<Pair<String, Long>> {
        return fetchRemoteBackupOrNull(session).mapCatching { snapshot ->
            val found = snapshot ?: error("No cloud backup found yet for ${session.email}")
            found.payload to found.updatedAtMs
        }
    }

    private fun validateServerUrl(raw: String): String {
        val trimmed = CloudSyncConfig.normalizeServerUrl(raw)
        require(CloudSyncConfig.isValidHttpsServerUrl(trimmed)) {
            "Cloud sync server URL must be a valid https:// address"
        }
        return trimmed
    }

    private fun httpRequest(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?
    ): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 15_000
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (body != null) doOutput = true
        }
        try {
            if (body != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { s ->
                BufferedReader(InputStreamReader(s, Charsets.UTF_8)).readText()
            }.orEmpty()

            if (code !in 200..299) {
                val msg = extractErrorMessage(text).ifBlank { "HTTP $code" }
                throw CloudHttpException(code, msg)
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun extractErrorMessage(raw: String): String {
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            obj["error_description"]?.jsonPrimitive?.content
                ?: obj["msg"]?.jsonPrimitive?.content
                ?: obj["message"]?.jsonPrimitive?.content
                ?: raw.take(140)
        }.getOrDefault(raw.take(140))
    }
}
