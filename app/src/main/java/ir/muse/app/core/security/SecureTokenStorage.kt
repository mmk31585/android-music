package ir.muse.app.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import android.security.keystore.KeyPermanentlyInvalidatedException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.secureAuthStore: DataStore<Preferences> by preferencesDataStore(
    name = "muse_secure_auth",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Stores access/refresh tokens encrypted with an AndroidKeyStore AES-256-GCM key.
 * Tokens are never stored in plain text or written to logs.
 */
class SecureTokenStorage(private val context: Context) {

    private val accessKey = stringPreferencesKey("enc_access_token")
    private val refreshKey = stringPreferencesKey("enc_refresh_token")
    private val deviceIdKey = stringPreferencesKey("device_id")
    private val cachedUserKey = stringPreferencesKey("enc_cached_user")

    private val keyAlias = "muse_auth_aes_key"
    private val keyLock = Any()
    private val mutex = Mutex()

    @Volatile private var memAccessToken: String? = null
    @Volatile private var memRefreshToken: String? = null
    @Volatile private var memDeviceId: String? = null
    @Volatile private var memUserJson: String? = null
    @Volatile private var cacheLoaded: Boolean = false

    private fun getOrCreateKey(): SecretKey = synchronized(keyLock) {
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
        generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        try {
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        } catch (_: KeyPermanentlyInvalidatedException) {
            synchronized(keyLock) {
                runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(keyAlias) } }
            }
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        }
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

    private suspend fun ensureLoadedLocked() {
        if (cacheLoaded) return
        val prefs = context.secureAuthStore.data.first()
        memAccessToken = decrypt(prefs[accessKey])
        memRefreshToken = decrypt(prefs[refreshKey])
        memDeviceId = prefs[deviceIdKey]
        memUserJson = decrypt(prefs[cachedUserKey])
        cacheLoaded = true
    }

    suspend fun saveTokens(accessToken: String, refreshToken: String) = mutex.withLock {
        ensureLoadedLocked()
        val encAccess = encrypt(accessToken)
        val encRefresh = encrypt(refreshToken)
        context.secureAuthStore.edit { prefs ->
            prefs[accessKey] = encAccess
            prefs[refreshKey] = encRefresh
        }
        memAccessToken = accessToken
        memRefreshToken = refreshToken
    }

    suspend fun getAccessToken(): String? = mutex.withLock {
        ensureLoadedLocked()
        memAccessToken
    }

    suspend fun getRefreshToken(): String? = mutex.withLock {
        ensureLoadedLocked()
        memRefreshToken
    }

    fun getAccessTokenBlocking(): String? = if (cacheLoaded) memAccessToken else runBlocking { getAccessToken() }

    fun getRefreshTokenBlocking(): String? = if (cacheLoaded) memRefreshToken else runBlocking { getRefreshToken() }

    suspend fun saveUserJson(userJson: String) = mutex.withLock {
        ensureLoadedLocked()
        val encUser = encrypt(userJson)
        context.secureAuthStore.edit { prefs ->
            prefs[cachedUserKey] = encUser
        }
        memUserJson = userJson
    }

    suspend fun getUserJson(): String? = mutex.withLock {
        ensureLoadedLocked()
        memUserJson
    }

    suspend fun getOrCreateDeviceId(): String = mutex.withLock {
        ensureLoadedLocked()
        val existing = memDeviceId
        if (!existing.isNullOrBlank()) return existing
        val created = "android_${UUID.randomUUID()}"
        context.secureAuthStore.edit { it[deviceIdKey] = created }
        memDeviceId = created
        created
    }

    fun getDeviceIdBlocking(): String = memDeviceId ?: runBlocking { getOrCreateDeviceId() }

    suspend fun clearTokens() = mutex.withLock {
        context.secureAuthStore.edit { prefs ->
            prefs.remove(accessKey)
            prefs.remove(refreshKey)
            prefs.remove(cachedUserKey)
        }
        memAccessToken = null
        memRefreshToken = null
        memUserJson = null
        cacheLoaded = true
    }
}
