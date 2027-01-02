package com.lumenvid.app.ui.library

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lumenvid.app.R
import com.lumenvid.app.ui.UiMessage
import com.lumenvid.domain.model.FavoriteVideo
import com.lumenvid.domain.model.Playlist
import com.lumenvid.domain.model.PlaylistItemVideo
import com.lumenvid.domain.model.StudyMemo
import com.lumenvid.domain.model.SubscribedChannel
import com.lumenvid.domain.model.WatchHistoryItem
import com.lumenvid.domain.repository.ProfileContentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class LibrarySection { FAVORITES, PLAYLISTS, SUBSCRIPTIONS, HISTORY, MEMOS }

/**
 * Phase 4 (UI-02): Library tab state. Everything here is strictly scoped to
 * the active profileId (PROFILE-05) — the repository enforces it, this VM
 * never queries without it.
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val contentRepository: ProfileContentRepository
) : ViewModel() {

    val profileId: String = savedStateHandle.get<String>(PROFILE_ID_KEY).orEmpty()

    data class LibraryUiState(
        val section: LibrarySection = LibrarySection.FAVORITES,
        val favorites: List<FavoriteVideo> = emptyList(),
        val playlists: List<Playlist> = emptyList(),
        val subscriptions: List<SubscribedChannel> = emptyList(),
        val history: List<WatchHistoryItem> = emptyList(),
        /** Phase 6: timestamped study memos across all media. */
        val memos: List<StudyMemo> = emptyList(),
        /** Non-null = viewing a playlist's items. */
        val openPlaylist: Playlist? = null,
        val playlistItems: List<PlaylistItemVideo> = emptyList(),
        val loading: Boolean = false,
        @StringRes val errorRes: Int? = null
    )

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private val _actionMessage = MutableStateFlow<UiMessage?>(null)
    val actionMessage: StateFlow<UiMessage?> = _actionMessage.asStateFlow()

    init {
        loadAll()
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun selectSection(section: LibrarySection) {
        _uiState.setSection(section, openPlaylist = null)
    }

    fun loadAll() {
        viewModelScope.launch {
            _uiState.setLoading()
            try {
                val favorites = contentRepository.getFavorites(profileId)
                val playlists = contentRepository.getPlaylists(profileId)
                val subscriptions = contentRepository.getSubscriptions(profileId)
                val history = contentRepository.getWatchHistory(profileId)
                val memos = contentRepository.getMemos(profileId)
                _uiState.setLoaded(favorites, playlists, subscriptions, history, memos)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.setError(R.string.error_generic)
            }
        }
    }

    /** Phase 6: removes one memo (PROFILE-05 scoped) and refreshes the list. */
    fun deleteMemo(memoId: Long) {
        viewModelScope.launch {
            try {
                contentRepository.deleteMemo(profileId, memoId)
                _uiState.setMemos(contentRepository.getMemos(profileId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    fun openPlaylist(playlist: Playlist) {
        viewModelScope.launch {
            try {
                val items = contentRepository.getPlaylistItems(profileId, playlist.id)
                _uiState.setOpenPlaylist(playlist, items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    fun closePlaylist() {
        _uiState.setOpenPlaylist(null, emptyList())
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            try {
                contentRepository.createPlaylist(profileId, trimmed)
                _uiState.setPlaylists(contentRepository.getPlaylists(profileId))
                _actionMessage.value = UiMessage(R.string.playlist_created)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    fun renamePlaylist(playlist: Playlist, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            try {
                contentRepository.renamePlaylist(profileId, playlist.id, trimmed)
                _uiState.setPlaylists(contentRepository.getPlaylists(profileId))
                if (_uiState.value.openPlaylist?.id == playlist.id) {
                    _uiState.setOpenPlaylist(
                        playlist.copy(name = trimmed),
                        _uiState.value.playlistItems
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    fun deletePlaylist(playlist: Playlist) {
        viewModelScope.launch {
            try {
                contentRepository.deletePlaylist(profileId, playlist.id)
                _uiState.setPlaylists(contentRepository.getPlaylists(profileId))
                if (_uiState.value.openPlaylist?.id == playlist.id) {
                    _uiState.setOpenPlaylist(null, emptyList())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    fun removePlaylistItem(playlist: Playlist, item: PlaylistItemVideo) {
        viewModelScope.launch {
            try {
                contentRepository.removePlaylistItem(profileId, playlist.id, item.itemId)
                _uiState.setOpenPlaylist(
                    playlist,
                    contentRepository.getPlaylistItems(profileId, playlist.id)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    /** Watch history entry (PROFILE-05): called when the user opens a video. */
    fun recordWatch(video: com.lumenvid.domain.model.YouTubeVideo) {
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

    fun removeFavorite(videoId: String) {
        viewModelScope.launch {
            try {
                contentRepository.removeFavorite(profileId, videoId)
                _uiState.setFavorites(contentRepository.getFavorites(profileId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    fun unsubscribeChannel(channelId: String) {
        viewModelScope.launch {
            try {
                contentRepository.unsubscribeChannel(profileId, channelId)
                _uiState.setSubscriptions(contentRepository.getSubscriptions(profileId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            try {
                contentRepository.clearWatchHistory(profileId)
                _uiState.setHistory(emptyList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    // ---- state helpers (single mutation point, keeps nullability local) ----

    private fun MutableStateFlow<LibraryUiState>.setLoading() {
        value = value.copy(loading = true, errorRes = null)
    }

    private fun MutableStateFlow<LibraryUiState>.setError(@StringRes res: Int) {
        value = value.copy(loading = false, errorRes = res)
    }

    private fun MutableStateFlow<LibraryUiState>.setLoaded(
        favorites: List<FavoriteVideo>,
        playlists: List<Playlist>,
        subscriptions: List<SubscribedChannel>,
        history: List<WatchHistoryItem>,
        memos: List<StudyMemo>
    ) {
        value = value.copy(
            loading = false,
            errorRes = null,
            favorites = favorites,
            playlists = playlists,
            subscriptions = subscriptions,
            history = history,
            memos = memos
        )
    }

    private fun MutableStateFlow<LibraryUiState>.setMemos(memos: List<StudyMemo>) {
        value = value.copy(memos = memos)
    }

    private fun MutableStateFlow<LibraryUiState>.setSection(
        section: LibrarySection,
        openPlaylist: Playlist? = null
    ) {
        value = value.copy(section = section, openPlaylist = openPlaylist)
    }

    private fun MutableStateFlow<LibraryUiState>.setOpenPlaylist(
        playlist: Playlist?,
        items: List<PlaylistItemVideo>
    ) {
        value = value.copy(openPlaylist = playlist, playlistItems = items)
    }

    private fun MutableStateFlow<LibraryUiState>.setPlaylists(playlists: List<Playlist>) {
        value = value.copy(playlists = playlists)
    }

    private fun MutableStateFlow<LibraryUiState>.setFavorites(favorites: List<FavoriteVideo>) {
        value = value.copy(favorites = favorites)
    }

    private fun MutableStateFlow<LibraryUiState>.setSubscriptions(
        subscriptions: List<SubscribedChannel>
    ) {
        value = value.copy(subscriptions = subscriptions)
    }

    private fun MutableStateFlow<LibraryUiState>.setHistory(history: List<WatchHistoryItem>) {
        value = value.copy(history = history)
    }

    private companion object {
        const val PROFILE_ID_KEY = "profileId"
    }
}
