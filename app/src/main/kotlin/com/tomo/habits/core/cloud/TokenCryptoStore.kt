package com.tomo.habits.core.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class StoredCloudTokens(
    val accessToken: String = "",
    val refreshToken: String = ""
)

interface CloudTokenStore {
    fun readTokens(): StoredCloudTokens
    fun saveTokens(accessToken: String, refreshToken: String)
    fun clearTokens()
}

/**
 * Encrypts cloud access and refresh tokens at rest using Android Keystore (AES-256-GCM)
 * with a fresh random IV per write, persisted in a dedicated backup-excluded SharedPreferences file.
 * Any Keystore invalidation or corrupted ciphertext clears tokens safely and forces a clean re-login.
 */
class TokenCryptoStore(context: Context) : CloudTokenStore {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    override fun readTokens(): StoredCloudTokens {
        val encAccess = prefs.getString(KEY_ACCESS_ENC, null)
        val encRefresh = prefs.getString(KEY_REFRESH_ENC, null)
        if (encAccess.isNullOrBlank() && encRefresh.isNullOrBlank()) {
            return StoredCloudTokens()
        }
        return try {
            val access = if (encAccess.isNullOrBlank()) "" else decrypt(encAccess)
            val refresh = if (encRefresh.isNullOrBlank()) "" else decrypt(encRefresh)
            StoredCloudTokens(accessToken = access, refreshToken = refresh)
        } catch (e: KeyPermanentlyInvalidatedException) {
            Log.w(TAG, "Keystore key permanently invalidated; clearing tokens for clean re-login.", e)
            resetKeyAndClear()
            StoredCloudTokens()
        } catch (e: Exception) {
            Log.w(TAG, "Corrupted or unreadable encrypted cloud tokens; clearing safely.", e)
            clearTokens()
            StoredCloudTokens()
        }
    }

    @Synchronized
    override fun saveTokens(accessToken: String, refreshToken: String) {
        if (accessToken.isBlank() && refreshToken.isBlank()) {
            clearTokens()
            return
        }
        try {
            val encAccess = if (accessToken.isBlank()) "" else encrypt(accessToken)
            val encRefresh = if (refreshToken.isBlank()) "" else encrypt(refreshToken)
            prefs.edit()
                .putString(KEY_ACCESS_ENC, encAccess)
                .putString(KEY_REFRESH_ENC, encRefresh)
                .apply()
        } catch (e: KeyPermanentlyInvalidatedException) {
            Log.w(TAG, "Keystore key permanently invalidated during save; regenerating key.", e)
            resetKeyAndClear()
            runCatching {
                val encAccess = if (accessToken.isBlank()) "" else encrypt(accessToken)
                val encRefresh = if (refreshToken.isBlank()) "" else encrypt(refreshToken)
                prefs.edit()
                    .putString(KEY_ACCESS_ENC, encAccess)
                    .putString(KEY_REFRESH_ENC, encRefresh)
                    .apply()
            }.onFailure { retryErr ->
                Log.e(TAG, "Retry encrypting cloud tokens failed; leaving tokens cleared.", retryErr)
                clearTokens()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to encrypt cloud tokens; clearing to avoid stale plaintext.", e)
            clearTokens()
        }
    }

    @Synchronized
    override fun clearTokens() {
        prefs.edit().clear().apply()
    }

    private fun resetKeyAndClear() {
        clearTokens()
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv ?: error("AES-GCM cipher did not generate an IV")
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$FORMAT_PREFIX:$ivB64:$ctB64"
    }

    private fun decrypt(encoded: String): String {
        val parts = encoded.split(':')
        require(parts.size == 3 && parts[0] == FORMAT_PREFIX) { "Unsupported ciphertext format" }
        val iv = Base64.decode(parts[1], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[2], Base64.NO_WRAP)
        require(iv.size == GCM_IV_LENGTH_BYTES && ciphertext.size > GCM_TAG_LENGTH_BYTES) {
            "Malformed AES-GCM payload"
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
        val plainBytes = cipher.doFinal(ciphertext)
        return String(plainBytes, Charsets.UTF_8)
    }

    companion object {
        const val PREFS_NAME = "tomo_secure_auth"
        private const val TAG = "TomoTokenCryptoStore"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "tomo_cloud_auth_aes_gcm_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FORMAT_PREFIX = "v1"
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val GCM_TAG_LENGTH_BYTES = 16
        private const val KEY_ACCESS_ENC = "access_token_enc"
        private const val KEY_REFRESH_ENC = "refresh_token_enc"
    }
}
