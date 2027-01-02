package com.lumenvid.app.ui.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lumenvid.domain.model.YouTubeVideo
import com.lumenvid.domain.playback.AbLoopState
import com.lumenvid.domain.playback.PlaybackSpeed
import com.lumenvid.domain.repository.ProfileContentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Phase 5: state/logic for the official YouTube IFrame WebView player.
 * The JS bridge calls [onPlayerReady]/[onStateChanged]/[onCurrentTime] from a
 * background thread — every touched holder is thread-safe (StateFlow), and DB
 * writes happen in viewModelScope coroutines.
 *
 * Watch position persistence is throttled (every 5 s) and scoped to profileId
 * (PROFILE-05). A-B loop and playback speed are shared pure-Kotlin logic.
 */
@HiltViewModel
class YouTubePlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val contentRepository: ProfileContentRepository
) : ViewModel() {

    val profileId: String = savedStateHandle.get<String>(PROFILE_ID_KEY).orEmpty()
    val videoId: String = savedStateHandle.get<String>(VIDEO_ID_KEY).orEmpty()

    private val _abLoop = MutableStateFlow(AbLoopState())
    val abLoop: StateFlow<AbLoopState> = _abLoop.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(PlaybackSpeed.DEFAULT)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    /** Non-null = the UI must run JS seekTo(seconds) and then [clearSeekRequest]. */
    private val _seekRequest = MutableStateFlow<Long?>(null)
    val seekRequest: StateFlow<Long?> = _seekRequest.asStateFlow()

    private val _isFavorite = MutableStateFlow(false)
    val isFavorite: StateFlow<Boolean> = _isFavorite.asStateFlow()

    private val _videoTitle = MutableStateFlow("")
    val videoTitle: StateFlow<String> = _videoTitle.asStateFlow()

    private val _durationSeconds = MutableStateFlow(0L)
    val durationSeconds: StateFlow<Long> = _durationSeconds.asStateFlow()

    /** Last currentTime reported by the bridge (thread-safe holder). */
    private val lastKnownTime = MutableStateFlow(0L)
    private var lastSavedPositionSeconds = -1L

    init {
        loadState()
    }

    private fun loadState() {
        viewModelScope.launch {
            try {
                // recordWatch() already ran when the user tapped the video, so
                // the metadata is (almost always) present in this profile's
                // watch history.
                val meta = contentRepository.getWatchHistory(profileId)
                    .firstOrNull { it.videoId == videoId }
                _videoTitle.value = meta?.title.orEmpty()
                _isFavorite.value = contentRepository.isFavorite(profileId, videoId)
                meta?.let {
                    contentRepository.recordWatch(
                        profileId,
                        YouTubeVideo(
                            videoId = videoId,
                            channelId = null,
                            title = it.title,
                            channelTitle = it.channelTitle,
                            thumbnailUrl = it.thumbnailUrl,
                            durationSeconds = it.durationSeconds
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Non-fatal: playback still works without metadata.
            }
        }
    }

    // ---- JS bridge callbacks ----

    fun onPlayerReady() {
        val speed = _playbackSpeed.value
        if (speed != PlaybackSpeed.DEFAULT) {
            // Re-assert persisted speed; UI observes playbackSpeed too.
            _playbackSpeed.value = speed
        }
    }

    fun onStateChanged(ytState: Int) {
        if (ytState == YT_STATE_ENDED) {
            savePosition(_durationSeconds.value)
        }
    }

    fun onCurrentTime(currentSeconds: Long, durationSeconds: Long) {
        lastKnownTime.value = currentSeconds
        if (durationSeconds > 0) _durationSeconds.value = durationSeconds

        val ab = _abLoop.value
        if (ab.shouldLoop(currentSeconds)) {
            ab.aSeconds?.let { a -> _seekRequest.value = a }
        }

        if (abs(currentSeconds - lastSavedPositionSeconds) >= SAVE_INTERVAL_SECONDS) {
            lastSavedPositionSeconds = currentSeconds
            savePosition(currentSeconds)
        }
    }

    // ---- commands (UI -> JS via state observation) ----

    fun requestSeekTo(seconds: Long) {
        _seekRequest.value = seconds.coerceAtLeast(0L)
    }

    fun clearSeekRequest() {
        _seekRequest.value = null
    }

    fun cycleSpeed() {
        _playbackSpeed.value = PlaybackSpeed.next(_playbackSpeed.value)
    }

    fun setLoopA() {
        _abLoop.value = _abLoop.value.withA(lastKnownTime.value)
    }

    fun setLoopB() {
        _abLoop.value = _abLoop.value.withB(lastKnownTime.value)
    }

    fun clearLoop() {
        _abLoop.value = AbLoopState()
    }

    fun toggleFavorite() {
        viewModelScope.launch {
            try {
                if (contentRepository.isFavorite(profileId, videoId)) {
                    contentRepository.removeFavorite(profileId, videoId)
                    _isFavorite.value = false
                } else {
                    val meta = _videoMeta()
                    contentRepository.addFavorite(profileId, meta)
                    _isFavorite.value = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // non-fatal
            }
        }
    }

    private fun _videoMeta(): YouTubeVideo {
        val title = _videoTitle.value
        val duration = _durationSeconds.value
        return YouTubeVideo(
            videoId = videoId,
            channelId = null,
            title = title.ifBlank { videoId },
            channelTitle = "",
            thumbnailUrl = "https://i.ytimg.com/vi/$videoId/mqdefault.jpg",
            durationSeconds = duration
        )
    }

    private fun savePosition(positionSeconds: Long) {
        if (positionSeconds <= 0) return
        viewModelScope.launch {
            try {
                contentRepository.recordWatch(
                    profileId,
                    _videoMeta(),
                    positionSeconds * 1000L
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // non-fatal: watch position persistence is best-effort
            }
        }
    }

    private companion object {
        const val TAG = "YouTubePlayerVM"
        const val PROFILE_ID_KEY = "profileId"
        const val VIDEO_ID_KEY = "videoId"
        const val SAVE_INTERVAL_SECONDS = 5L
        const val YT_STATE_ENDED = 0
    }
}
