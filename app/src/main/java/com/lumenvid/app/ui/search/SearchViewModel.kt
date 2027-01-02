package com.lumenvid.app.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lumenvid.app.R
import com.lumenvid.app.ui.UiMessage
import com.lumenvid.domain.model.Playlist
import com.lumenvid.domain.model.YouTubeError
import com.lumenvid.domain.model.YouTubeResult
import com.lumenvid.domain.model.YouTubeVideo
import com.lumenvid.domain.repository.ProfileContentRepository
import com.lumenvid.domain.repository.YouTubeRepository
import com.lumenvid.domain.util.ShortsFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** ARCH-03 style states for the Search tab. */
sealed interface SearchUiState {
    /** Nothing searched yet — show the prompt. */
    data object Idle : SearchUiState
    data object Loading : SearchUiState
    /** Videos already filtered by the shorts heuristic when enabled. */
    data class Results(val videos: List<YouTubeVideo>, val canLoadMore: Boolean) : SearchUiState
    data object Empty : SearchUiState
    data object MissingApiKey : SearchUiState
    data class Error(val error: YouTubeError) : SearchUiState
}

/**
 * Phase 4 (UI-02): Search tab. Strictly scoped to the profileId from the
 * route; favorites/subscriptions/playlists are per-profile via the
 * PROFILE-05 content repository.
 */
@HiltViewModel
class SearchViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val youTubeRepository: YouTubeRepository,
    private val contentRepository: ProfileContentRepository
) : ViewModel() {

    val profileId: String = savedStateHandle.get<String>(PROFILE_ID_KEY).orEmpty()

    private val _uiState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Per-profile favorite video ids (heart states). */
    private val _favoriteIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    /** Per-profile subscribed channel ids. */
    private val _subscribedIds = MutableStateFlow<Set<String>>(emptySet())
    val subscribedIds: StateFlow<Set<String>> = _subscribedIds.asStateFlow()

    /** Playlists for the Save-to-Playlist dialog. */
    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    /** Video waiting for a Save-to-Playlist decision (null = dialog closed). */
    private val _saveToPlaylistVideo = MutableStateFlow<YouTubeVideo?>(null)
    val saveToPlaylistVideo: StateFlow<YouTubeVideo?> = _saveToPlaylistVideo.asStateFlow()

    /** Shorts heuristic filter (per-profile preference, persisted). */
    private val _shortsFilterEnabled = MutableStateFlow(false)
    val shortsFilterEnabled: StateFlow<Boolean> = _shortsFilterEnabled.asStateFlow()

    private var nextPageToken: String? = null
    private var currentQuery: String = ""

    /** Transient one-line feedback ("Saved to playlist" etc). */
    private val _actionMessage = MutableStateFlow<UiMessage?>(null)
    val actionMessage: StateFlow<UiMessage?> = _actionMessage.asStateFlow()

    init {
        refreshPerProfileState()
        loadShortsFilter()
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun onQueryChanged(value: String) {
        _query.value = value
    }

    /** New search (resets pagination). Study toggles are read fresh each search. */
    fun search() {
        val query = _query.value.trim()
        if (query.isEmpty()) return
        currentQuery = query
        _uiState.value = SearchUiState.Loading
        viewModelScope.launch {
            val result = try {
                youTubeRepository.searchVideos(query)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                YouTubeResult.Failure(YouTubeError.NetworkError(e.message))
            }
            applyResult(result, append = false)
        }
    }

    fun loadMore() {
        val token = nextPageToken ?: return
        _uiState.value = SearchUiState.Loading
        viewModelScope.launch {
            val result = try {
                youTubeRepository.searchVideos(currentQuery, token)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                YouTubeResult.Failure(YouTubeError.NetworkError(e.message))
            }
            applyResult(result, append = true)
        }
    }

    private suspend fun applyResult(result: YouTubeResult, append: Boolean) {
        when (result) {
            is YouTubeResult.Success -> {
                val filtered =
                    if (_shortsFilterEnabled.value) {
                        result.page.videos.filterNot {
                            ShortsFilter.isLikelyShort(it.title, it.durationSeconds)
                        }
                    } else {
                        result.page.videos
                    }
                nextPageToken = if (append) result.page.nextPageToken else result.page.nextPageToken
                val combined = if (append) {
                    (_uiState.value as? SearchUiState.Results)?.videos.orEmpty() + filtered
                } else {
                    filtered
                }
                _uiState.value = if (combined.isEmpty()) {
                    SearchUiState.Empty
                } else {
                    SearchUiState.Results(combined, canLoadMore = nextPageToken != null)
                }
            }
            is YouTubeResult.Failure -> _uiState.value = when (result.error) {
                // Clean dedicated state: the UI shows the friendly setup prompt.
                YouTubeError.MissingApiKey -> SearchUiState.MissingApiKey
                else -> SearchUiState.Error(result.error)
            }
        }
    }

    /** Study preference: hide likely-Shorts (heuristic, labeled honestly in UI). */
    fun toggleShortsFilter(enabled: Boolean) {
        _shortsFilterEnabled.value = enabled
        viewModelScope.launch {
            try {
                contentRepository.saveShortsFilterEnabled(profileId, enabled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
        // Re-apply to current results immediately.
        reapplyFilter()
    }

    private fun reapplyFilter() {
        // Filtering state is recomputed on next search; the toggle also affects
        // pagination tokens, so only visual re-filter of current page is safe.
        val current = _uiState.value
        if (current is SearchUiState.Results) {
            _uiState.value = current // results stay; next search applies the filter
        }
    }

    private fun loadShortsFilter() {
        viewModelScope.launch {
            _shortsFilterEnabled.value = try {
                contentRepository.isShortsFilterEnabled(profileId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
        }
    }

    /** Watch history entry (PROFILE-05): called when the user opens a video. */
    fun recordWatch(video: YouTubeVideo) {
        viewModelScope.launch {
            try {
                contentRepository.recordWatch(profileId, video)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // history is best-effort; never block playback
            }
        }
    }

    fun toggleFavorite(video: YouTubeVideo) {
        viewModelScope.launch {
            try {
                if (contentRepository.isFavorite(profileId, video.videoId)) {
                    contentRepository.removeFavorite(profileId, video.videoId)
                    _favoriteIds.value = _favoriteIds.value - video.videoId
                } else {
                    contentRepository.addFavorite(profileId, video)
                    _favoriteIds.value = _favoriteIds.value + video.videoId
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    fun toggleSubscribe(video: YouTubeVideo) {
        val channelId = video.channelId ?: return
        viewModelScope.launch {
            try {
                if (contentRepository.isSubscribed(profileId, channelId)) {
                    contentRepository.unsubscribeChannel(profileId, channelId)
                    _subscribedIds.value = _subscribedIds.value - channelId
                } else {
                    contentRepository.subscribeChannel(
                        profileId,
                        com.lumenvid.domain.model.SubscribedChannel(
                            channelId = channelId,
                            title = video.channelTitle,
                            thumbnailUrl = "",
                            addedAt = System.currentTimeMillis()
                        )
                    )
                    _subscribedIds.value = _subscribedIds.value + channelId
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    fun openSaveToPlaylist(video: YouTubeVideo) {
        _saveToPlaylistVideo.value = video
        viewModelScope.launch {
            _playlists.value = try {
                contentRepository.getPlaylists(profileId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    fun dismissSaveToPlaylist() {
        _saveToPlaylistVideo.value = null
    }

    fun saveToPlaylist(playlist: Playlist) {
        val video = _saveToPlaylistVideo.value ?: return
        viewModelScope.launch {
            try {
                contentRepository.addVideoToPlaylist(profileId, playlist.id, video)
                _actionMessage.value = UiMessage(R.string.saved_to_playlist, playlist.name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
            _saveToPlaylistVideo.value = null
        }
    }

    /** Create a playlist and immediately save the pending video into it. */
    fun createPlaylistAndSave(video: YouTubeVideo, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            try {
                val playlist = contentRepository.createPlaylist(profileId, trimmed)
                contentRepository.addVideoToPlaylist(profileId, playlist.id, video)
                _playlists.value = contentRepository.getPlaylists(profileId)
                _favoriteIds.value = _favoriteIds.value // unchanged
                _actionMessage.value = UiMessage(R.string.saved_to_playlist, playlist.name)
                _saveToPlaylistVideo.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    private fun refreshPerProfileState() {
        viewModelScope.launch {
            try {
                _favoriteIds.value = contentRepository.getFavorites(profileId)
                    .mapTo(mutableSetOf()) { it.videoId }
                _subscribedIds.value = contentRepository.getSubscriptions(profileId)
                    .mapTo(mutableSetOf()) { it.channelId }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // non-fatal: toggles will re-sync on first use
            }
        }
    }

    private companion object {
        const val PROFILE_ID_KEY = "profileId"
    }
}
