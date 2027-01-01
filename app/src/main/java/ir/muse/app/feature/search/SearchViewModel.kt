package ir.muse.app.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ir.muse.app.core.datastore.UserPreferencesStore
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.Artist
import ir.muse.app.domain.model.SearchResults
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Normalizer

enum class SearchTab(val label: String) {
    ALL("همه"),
    TRACKS("آهنگ‌ها"),
    ARTISTS("هنرمندان"),
    ALBUMS("آلبوم‌ها"),
    PLAYLISTS("پلی‌لیست‌ها"),
}

sealed interface TopMatch {
    data class ArtistMatch(val artist: Artist, val score: Int) : TopMatch
    data class TrackMatch(val track: Track, val score: Int) : TopMatch
}

data class SearchUiState(
    val query: String = "",
    val results: SearchResults = SearchResults(),
    val topMatch: TopMatch? = null,
    val searching: Boolean = false,
    val error: String? = null,
    val activeTab: SearchTab = SearchTab.ALL,
    val suggestedTracks: List<Track> = emptyList(),
    val selectedGenreTitle: String? = null,
    val selectedGenreSlug: String? = null,
    val genreTracks: List<Track> = emptyList(),
    val loadingGenre: Boolean = false,
    val offlineFallbackActive: Boolean = false,
    val loadingTopArtistId: String? = null,
) {
    val totalCount: Int
        get() = results.tracks.size + results.artists.size + results.albums.size + results.playlists.size
}

private val ARABIC_DIACRITICS = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
private val MULTI_WHITESPACE = Regex("\\s+")

internal fun normalizePersianQuery(raw: String): String {
    if (raw.isBlank()) return ""
    val nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC)
    val sb = StringBuilder(nfkc.length)
    for (ch in nfkc) {
        when (ch) {
            'ي', 'ى', 'ئ' -> sb.append('ی')
            'ك' -> sb.append('ک')
            'أ', 'إ', 'آ' -> sb.append('ا')
            'ة' -> sb.append('ه')
            'ؤ' -> sb.append('و')
            '\u200C', '\u200B', '\uFEFF' -> sb.append(' ')
            in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
            in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
            else -> sb.append(ch)
        }
    }
    return sb.toString()
        .replace(ARABIC_DIACRITICS, "")
        .lowercase()
        .replace(MULTI_WHITESPACE, " ")
        .trim()
}

private fun matchScore(candidateRaw: String, normalizedQuery: String): Int {
    if (normalizedQuery.isEmpty() || candidateRaw.isBlank()) return 0
    val candidate = normalizePersianQuery(candidateRaw)
    if (candidate.isEmpty()) return 0
    return when {
        candidate == normalizedQuery -> 100
        candidate.startsWith(normalizedQuery) -> 82
        candidate.split(' ').any { it.startsWith(normalizedQuery) } -> 68
        candidate.contains(normalizedQuery) -> 48
        else -> 0
    }
}

internal fun computeTopMatch(query: String, results: SearchResults): TopMatch? {
    val norm = normalizePersianQuery(query)
    if (norm.length < 2) return null

    val bestArtist = results.artists
        .mapNotNull { artist ->
            val base = matchScore(artist.name, norm)
            if (base == 0) null else TopMatch.ArtistMatch(artist, base + if (base == 100) 4 else 2)
        }
        .maxByOrNull { it.score }

    val bestTrack = results.tracks
        .mapNotNull { track ->
            val titleScore = matchScore(track.title, norm)
            val artistScore = if (matchScore(track.artistName, norm) >= 82) 30 else 0
            val total = maxOf(titleScore, artistScore)
            if (total == 0) null else TopMatch.TrackMatch(track, total)
        }
        .maxByOrNull { it.score }

    val topArtistScore = bestArtist?.score ?: 0
    val topTrackScore = bestTrack?.score ?: 0
    return when {
        topArtistScore == 0 && topTrackScore == 0 -> null
        topArtistScore >= topTrackScore && topArtistScore >= 48 -> bestArtist
        topTrackScore >= 48 -> bestTrack
        else -> null
    }
}

class SearchViewModel(
    private val musicRepository: MusicRepository,
    private val userPreferences: UserPreferencesStore?,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var genreJob: Job? = null
    private var suggestionsLoaded = false

    fun loadInitialSuggestions(isOnline: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                musicRepository.refreshOfflineTracks()
            }
            if (!isOnline) {
                _uiState.update { it.copy(offlineFallbackActive = true) }
                return@launch
            }
            if (suggestionsLoaded && _uiState.value.suggestedTracks.isNotEmpty()) return@launch
            musicRepository.getHomeFeed()
                .onSuccess { feed ->
                    suggestionsLoaded = true
                    val combined = buildList {
                        addAll(feed.forYou)
                        addAll(feed.becauseYouListened)
                        addAll(feed.discoverWeekly)
                        addAll(feed.popular)
                        addAll(feed.featured)
                        addAll(feed.newReleases)
                    }.distinctBy { it.id }.take(10)
                    _uiState.update {
                        it.copy(
                            suggestedTracks = combined,
                            offlineFallbackActive = feed.fromCacheOrOffline,
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(offlineFallbackActive = true) }
                }
        }
    }

    fun onQueryChange(newQuery: String, isOnline: Boolean) {
        _uiState.update { it.copy(query = newQuery) }
        val trimmed = newQuery.trim()
        searchJob?.cancel()
        if (trimmed.length < 2) {
            _uiState.update {
                it.copy(
                    results = SearchResults(),
                    topMatch = null,
                    searching = false,
                    error = null,
                    activeTab = SearchTab.ALL,
                    offlineFallbackActive = !isOnline,
                )
            }
            return
        }
        searchJob = viewModelScope.launch {
            delay(300L)
            executeSearch(trimmed, isOnline)
        }
    }

    fun retrySearch(isOnline: Boolean) {
        val trimmed = _uiState.value.query.trim()
        if (trimmed.length < 2) {
            loadInitialSuggestions(isOnline)
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            executeSearch(trimmed, isOnline)
        }
    }

    private suspend fun executeSearch(trimmed: String, isOnline: Boolean) {
        if (!isOnline) {
            val offlineMatches = filterOfflineTracks(trimmed)
            val offlineResults = SearchResults(tracks = offlineMatches)
            _uiState.update {
                it.copy(
                    results = offlineResults,
                    topMatch = computeTopMatch(trimmed, offlineResults),
                    searching = false,
                    error = if (offlineMatches.isEmpty()) "اتصال اینترنت برقرار نیست." else null,
                    offlineFallbackActive = true,
                )
            }
            return
        }

        _uiState.update { it.copy(searching = true, error = null) }
        musicRepository.search(trimmed)
            .onSuccess { raw ->
                val offlineMatches = filterOfflineTracks(trimmed)
                val mergedTracks = (raw.tracks + offlineMatches).distinctBy { it.id }
                val res = SearchResults(
                    tracks = mergedTracks,
                    artists = raw.artists.distinctBy { it.id },
                    albums = raw.albums.distinctBy { it.id },
                    playlists = raw.playlists.distinctBy { it.id },
                )
                val top = computeTopMatch(trimmed, res)
                _uiState.update {
                    it.copy(
                        results = res,
                        topMatch = top,
                        searching = false,
                        error = null,
                        offlineFallbackActive = false,
                    )
                }
                userPreferences?.addRecentSearch(trimmed)
            }
            .onFailure { err ->
                val offlineMatches = filterOfflineTracks(trimmed)
                if (offlineMatches.isNotEmpty()) {
                    val fallbackResults = SearchResults(tracks = offlineMatches)
                    _uiState.update {
                        it.copy(
                            results = fallbackResults,
                            topMatch = computeTopMatch(trimmed, fallbackResults),
                            searching = false,
                            error = null,
                            offlineFallbackActive = true,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            searching = false,
                            error = err.message ?: "خطا در جستجو. لطفاً دوباره تلاش کنید.",
                            offlineFallbackActive = true,
                        )
                    }
                }
            }
    }

    private suspend fun filterOfflineTracks(query: String): List<Track> {
        val norm = normalizePersianQuery(query)
        val cached = withContext(Dispatchers.IO) { musicRepository.getOfflineTracks() }
        if (norm.isEmpty()) return cached
        return cached.filter { track ->
            normalizePersianQuery(track.title).contains(norm) ||
                normalizePersianQuery(track.artistName).contains(norm)
        }
    }

    fun selectTab(tab: SearchTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectGenre(title: String, slug: String, fallbackQuery: String, isOnline: Boolean) {
        genreJob?.cancel()
        _uiState.update {
            it.copy(
                selectedGenreTitle = title,
                selectedGenreSlug = slug,
                loadingGenre = true,
            )
        }
        genreJob = viewModelScope.launch {
            val res = musicRepository.getTracksByGenre(slug)
            val tracks = res.getOrDefault(emptyList())
            if (tracks.isNotEmpty()) {
                _uiState.update { it.copy(genreTracks = tracks, loadingGenre = false) }
            } else {
                _uiState.update {
                    it.copy(
                        selectedGenreSlug = null,
                        selectedGenreTitle = null,
                        genreTracks = emptyList(),
                        loadingGenre = false,
                    )
                }
                onQueryChange(fallbackQuery, isOnline)
            }
        }
    }

    fun clearGenre() {
        genreJob?.cancel()
        _uiState.update {
            it.copy(
                selectedGenreSlug = null,
                selectedGenreTitle = null,
                genreTracks = emptyList(),
                loadingGenre = false,
            )
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch {
            userPreferences?.clearRecentSearches()
        }
    }

    fun playArtistTopTracks(
        artistId: String,
        onPlayTrack: (Track, List<Track>) -> Unit,
        onFallbackOpenArtist: (String) -> Unit,
    ) {
        if (_uiState.value.loadingTopArtistId != null) return
        _uiState.update { it.copy(loadingTopArtistId = artistId) }
        viewModelScope.launch {
            val result = musicRepository.getArtistDetail(artistId).getOrNull()?.second.orEmpty()
            _uiState.update { it.copy(loadingTopArtistId = null) }
            val first = result.firstOrNull()
            if (first != null) {
                onPlayTrack(first, result)
            } else {
                onFallbackOpenArtist(artistId)
            }
        }
    }

    class Factory(
        private val musicRepository: MusicRepository,
        private val userPreferences: UserPreferencesStore?,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(SearchViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return SearchViewModel(musicRepository, userPreferences) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
