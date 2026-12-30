package ir.muse.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userPrefsStore: DataStore<Preferences> by preferencesDataStore(
    name = "muse_user_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class UserPreferencesStore(private val context: Context) {

    companion object {
        const val DEFAULT_OFFLINE_CACHE_LIMIT_MB = 1024 // 1 GB default (0 = unlimited)
        val OFFLINE_CACHE_LIMIT_PRESETS_MB = listOf(500, 1024, 2048, 5120, 0)
    }

    private val rtlKey = booleanPreferencesKey("is_rtl")
    private val recentSearchesKey = stringPreferencesKey("recent_searches")
    private val audioQualityKey = stringPreferencesKey("audio_quality")
    private val accentColorKey = stringPreferencesKey("accent_color")
    private val hasSeenTourKey = booleanPreferencesKey("has_seen_tour")
    private val offlineCacheLimitMbKey = intPreferencesKey("offline_cache_limit_mb")

    val isRtl: Flow<Boolean> = context.userPrefsStore.data.map { it[rtlKey] ?: true }
    val audioQuality: Flow<String> = context.userPrefsStore.data.map { it[audioQualityKey] ?: "auto" }
    val accentColor: Flow<String> = context.userPrefsStore.data.map { it[accentColorKey] ?: "turquoise" }
    val hasSeenTour: Flow<Boolean> = context.userPrefsStore.data.map { it[hasSeenTourKey] ?: false }
    val offlineCacheLimitMb: Flow<Int> = context.userPrefsStore.data.map {
        it[offlineCacheLimitMbKey] ?: DEFAULT_OFFLINE_CACHE_LIMIT_MB
    }
    val recentSearches: Flow<List<String>> = context.userPrefsStore.data.map { prefs ->
        prefs[recentSearchesKey]
            ?.split("\u001F")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }

    suspend fun setRtl(rtl: Boolean) {
        context.userPrefsStore.edit { it[rtlKey] = rtl }
    }

    suspend fun setAudioQuality(quality: String) {
        context.userPrefsStore.edit { it[audioQualityKey] = quality }
    }

    suspend fun setAccentColor(accent: String) {
        context.userPrefsStore.edit { it[accentColorKey] = accent }
    }

    suspend fun setHasSeenTour(seen: Boolean) {
        context.userPrefsStore.edit { it[hasSeenTourKey] = seen }
    }

    suspend fun setOfflineCacheLimitMb(limitMb: Int) {
        val safe = if (limitMb <= 0) 0 else limitMb.coerceAtLeast(250)
        context.userPrefsStore.edit { it[offlineCacheLimitMbKey] = safe }
    }

    suspend fun addRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        context.userPrefsStore.edit { prefs ->
            val current = prefs[recentSearchesKey]
                ?.split("\u001F")
                ?.filter { it.isNotBlank() && it != trimmed }
                ?: emptyList()
            prefs[recentSearchesKey] = (listOf(trimmed) + current).take(10).joinToString("\u001F")
        }
    }

    suspend fun clearRecentSearches() {
        context.userPrefsStore.edit { it.remove(recentSearchesKey) }
    }
}
