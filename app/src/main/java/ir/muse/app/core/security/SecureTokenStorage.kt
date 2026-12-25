package ir.muse.app.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.secureAuthStore: DataStore<Preferences> by preferencesDataStore(name = "muse_secure_auth")

/**
 * Stores access/refresh tokens encrypted with an AndroidKeyStore AES-256-GCM key.
 * Tokens are never stored in plain text or written to logs.
 */
class SecureTokenStorage(private val context: Context) {

    private val accessKey = stringPreferencesKey("enc_access_token")
    private val refreshKey = stringPreferencesKey("enc_refresh_token")
    private val deviceIdKey = stringPreferencesKey("device_id")

    private val keyAlias = "muse_auth_aes_key"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$ivB64:$dataB64"
    }

    private fun decrypt(payload: String?): String? {
        if (payload.isNullOrBlank()) return null
        return runCatching {
            val parts = payload.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.getOrNull()
    }

    suspend fun saveTokens(accessToken: String, refreshToken: String) {
        context.secureAuthStore.edit { prefs ->
            prefs[accessKey] = encrypt(accessToken)
            prefs[refreshKey] = encrypt(refreshToken)
        }
    }

    suspend fun getAccessToken(): String? {
        val prefs = context.secureAuthStore.data.first()
        return decrypt(prefs[accessKey])
    }

    suspend fun getRefreshToken(): String? {
        val prefs = context.secureAuthStore.data.first()
        return decrypt(prefs[refreshKey])
    }

    fun getAccessTokenBlocking(): String? = runBlocking { getAccessToken() }

    fun getRefreshTokenBlocking(): String? = runBlocking { getRefreshToken() }

    suspend fun getOrCreateDeviceId(): String {
        val prefs = context.secureAuthStore.data.first()
        val existing = prefs[deviceIdKey]
        if (!existing.isNullOrBlank()) return existing
        val created = "android_${UUID.randomUUID()}"
        context.secureAuthStore.edit { it[deviceIdKey] = created }
        return created
    }

    fun getDeviceIdBlocking(): String = runBlocking { getOrCreateDeviceId() }

    suspend fun clearTokens() {
        context.secureAuthStore.edit { prefs ->
            prefs.remove(accessKey)
            prefs.remove(refreshKey)
        }
    }
}
