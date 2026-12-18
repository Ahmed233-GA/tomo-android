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
import java.net.URL

/**
 * Supabase REST config for Tomo free Email Sign-In & Cloud Backup Sync (Option B).
 * Uses Cadence's verified publishable Supabase instance by default; users can override
 * URL & Anon Key in Settings -> Cloud Sync.
 */
object CloudSyncConfig {
    const val DEFAULT_SUPABASE_URL = "https://uhnqtcfxinvgdgdhiioo.supabase.co"
    const val DEFAULT_SUPABASE_ANON_KEY = "sb_publishable_mQK1Ji3zNyb1Xzw_ja81qw_31ogf4j4"
    const val BACKUPS_TABLE = "tomo_backups"
}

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
    val isServerConfigured: Boolean get() = serverUrl.isNotBlank() && anonKey.isNotBlank()
}

data class AuthResult(
    val session: CloudAccountSession,
    val requiresEmailConfirmation: Boolean = false
)

/**
 * 100% Free Email Sign-In & Cloud Backup Sync using standard Supabase REST (GoTrue + PostgREST).
 * Zero Firebase, zero Google Play Services — pure Kotlin HttpURLConnection on Dispatchers.IO.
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
            require(anonKey.isNotBlank()) { "Supabase Anon Key is required" }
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
            require(anonKey.isNotBlank()) { "Supabase Anon Key is required" }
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

    suspend fun refreshSession(session: CloudAccountSession): Result<CloudAccountSession> = withContext(Dispatchers.IO) {
        runCatching {
            require(session.refreshToken.isNotBlank()) { "No refresh token available" }
            val cleanUrl = validateServerUrl(session.serverUrl)
            val body = buildJsonObject {
                put("refresh_token", session.refreshToken)
            }.toString()

            val response = httpRequest(
                method = "POST",
                url = "$cleanUrl/auth/v1/token?grant_type=refresh_token",
                headers = mapOf(
                    "apikey" to session.anonKey,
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
        backupJson: String
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            require(session.isSignedIn) { "Sign in with email first" }
            val cleanUrl = validateServerUrl(session.serverUrl)
            val now = System.currentTimeMillis()
            val body = buildJsonObject {
                put("user_id", session.userId)
                put("payload", backupJson)
                put("updated_at_ms", now)
            }.toString()

            httpRequest(
                method = "POST",
                url = "$cleanUrl/rest/v1/${CloudSyncConfig.BACKUPS_TABLE}?on_conflict=user_id",
                headers = mapOf(
                    "apikey" to session.anonKey,
                    "Authorization" to "Bearer ${session.accessToken}",
                    "Content-Type" to "application/json",
                    "Prefer" to "resolution=merge-duplicates,return=minimal"
                ),
                body = body
            )
            now
        }
    }

    suspend fun downloadBackup(session: CloudAccountSession): Result<String> =
        downloadBackupWithTimestamp(session).map { it.first }

    /** Downloads latest cloud backup along with its server updated_at_ms (used for 2-way MCP Auto-Sync). */
    suspend fun downloadBackupWithTimestamp(
        session: CloudAccountSession
    ): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
        runCatching {
            require(session.isSignedIn) { "Sign in with email first" }
            val cleanUrl = validateServerUrl(session.serverUrl)
            val response = httpRequest(
                method = "GET",
                url = "$cleanUrl/rest/v1/${CloudSyncConfig.BACKUPS_TABLE}?user_id=eq.${session.userId}&select=payload,updated_at_ms",
                headers = mapOf(
                    "apikey" to session.anonKey,
                    "Authorization" to "Bearer ${session.accessToken}"
                ),
                body = null
            )
            val arr: JsonArray = json.parseToJsonElement(response).jsonArray
            require(arr.isNotEmpty()) { "No cloud backup found yet for ${session.email}" }
            val row: JsonObject = arr.first().jsonObject
            val payload = row["payload"]?.jsonPrimitive?.content
                ?: error("Cloud backup payload is empty")
            val updatedAt = row["updated_at_ms"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
            payload to updatedAt
        }
    }

    private fun validateServerUrl(raw: String): String {
        val trimmed = raw.trim()
            .removeSuffix("/rest/v1/")
            .removeSuffix("/rest/v1")
            .trimEnd('/')
        require(trimmed.startsWith("https://")) {
            "Cloud sync server is not configured"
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
                error(msg)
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
