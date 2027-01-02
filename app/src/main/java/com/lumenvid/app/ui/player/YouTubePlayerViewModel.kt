package com.lumenvid.app.ui.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lumenvid.domain.model.MediaKeys
import com.lumenvid.domain.model.StudyMemo
import com.lumenvid.domain.model.YouTubeVideo
import com.lumenvid.domain.playback.AbLoopState
import com.lumenvid.domain.playback.PlaybackSpeed
import com.lumenvid.domain.repository.ProfileContentRepository
import com.lumenvid.domain.study.DailyWatchLimit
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
 * The JS bridge calls [onPlayerReady]/[onStateChanged]/[onCurrentTime]/[onError]
 * from a background thread — every touched holder is thread-safe (StateFlow),
 * and DB writes happen in viewModelScope coroutines.
 *
 * Watch position persistence is throttled (every 5 s) and scoped to profileId
 * (PROFILE-05). A-B loop and playback speed are shared pure-Kotlin logic.
 * Phase 6 adds timestamped study memos (mediaKey = yt:<videoId>) and gentle
 * daily watch-limit usage tracking.
 */
@HiltViewModel
class YouTubePlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val contentRepository: ProfileContentRepository
) : ViewModel() {

    val profileId: String = savedStateHandle.get<String>(PROFILE_ID_KEY).orEmpty()
    val videoId: String = savedStateHandle.get<String>(VIDEO_ID_KEY).orEmpty()

    val mediaKey: String = MediaKeys.forYouTube(videoId)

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

    /** Non-null = the IFrame player reported an embed error (101/150/152, ...). */
    private val _embedError = MutableStateFlow<Int?>(null)
    val embedError: StateFlow<Int?> = _embedError.asStateFlow()

    /** Phase 6: timestamped memos for this media, oldest first. */
    private val _memos = MutableStateFlow<List<StudyMemo>>(emptyList())
    val memos: StateFlow<List<StudyMemo>> = _memos.asStateFlow()

    /** Phase 6: gentle banner state for the per-profile daily watch limit. */
    private val _dailyLimitReached = MutableStateFlow(false)
    val dailyLimitReached: StateFlow<Boolean> = _dailyLimitReached.asStateFlow()

    /**
     * Phase 7: resume position (seconds) read from watch history; consumed
     * once in [onPlayerReady] via the normal seek-request path. Declared
     * BEFORE init — every flow this class touches must be.
     */
    private val _resumeSeconds = MutableStateFlow(0L)

    /** Last currentTime reported by the bridge (thread-safe holder). */
    private val lastKnownTime = MutableStateFlow(0L)
    private var lastSavedPositionSeconds = -1L
    private var dailyLimitMinutes = 0

    init {
        loadState()
        loadMemos()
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
                // Phase 7: resume where the user left off. The seek is issued
                // from onPlayerReady (once the player can accept seekTo).
                meta?.lastPositionMs?.let { ms ->
                    if (ms > 5_000L) _resumeSeconds.value = ms / 1000L
                }
                // NOTE: no re-recordWatch() here — the row already exists and the
                // REPLACE upsert with lastPositionMs=0 would wipe the resume
                // position. Position is saved by savePosition() below.
                refreshDailyLimit()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Non-fatal: playback still works without metadata.
            }
        }
    }

    // ---- JS bridge callbacks ----

    fun onPlayerReady() {
        // Phase 7: resume playback from the saved watch position, once, before
        // anything else. Skip when the video was finished last time.
        val resume = _resumeSeconds.value
        if (resume > 5) {
            val duration = _durationSeconds.value
            if (duration == 0L || resume < duration - 10) {
                _seekRequest.value = resume
            }
            _resumeSeconds.value = 0
        }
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
        // Phase 7: flush the position immediately when the user pauses.
        if (ytState == YT_STATE_PAUSED) {
            savePosition(lastKnownTime.value)
        }
    }

    fun onError(code: Int) {
        _embedError.value = code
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
            addWatchUsage()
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

    // ---- Phase 6: study memos ----

    fun loadMemos() {
        viewModelScope.launch {
            try {
                _memos.value = contentRepository.getMemosForMedia(profileId, mediaKey)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // non-fatal: the memo list is best-effort
            }
        }
    }

    fun addMemoAtCurrentTime(content: String) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            try {
                contentRepository.addMemo(
                    profileId = profileId,
                    mediaKey = mediaKey,
                    timestampMs = lastKnownTime.value * 1000L,
                    content = trimmed,
                    folder = ""
                )
                _memos.value = contentRepository.getMemosForMedia(profileId, mediaKey)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // non-fatal
            }
        }
    }

    fun deleteMemo(memoId: Long) {
        viewModelScope.launch {
            try {
                contentRepository.deleteMemo(profileId, memoId)
                _memos.value = contentRepository.getMemosForMedia(profileId, mediaKey)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // non-fatal
            }
        }
    }

    // ---- Phase 6: gentle daily limit ----

    private suspend fun refreshDailyLimit() {
        dailyLimitMinutes = try {
            contentRepository.getDailyWatchLimitMinutes(profileId)
        } catch (_: Exception) {
            0
        }
        val todaySeconds = contentRepository.getWatchSecondsToday(
            profileId,
            DailyWatchLimit.dayKey(System.currentTimeMillis())
        )
        _dailyLimitReached.value =
            DailyWatchLimit.status(todaySeconds, dailyLimitMinutes).limitReached
    }

    private fun addWatchUsage() {
        viewModelScope.launch {
            try {
                contentRepository.addWatchSecondsToday(
                    profileId,
                    DailyWatchLimit.dayKey(System.currentTimeMillis()),
                    SAVE_INTERVAL_SECONDS.toInt()
                )
                refreshDailyLimit()
            } catch (_: Exception) {
                // usage tracking is best-effort
            }
        }
    }

    /**
     * Phase 7: persist the authoritative current position NOW (PIP enter,
     * pause, back navigation, background). Uses the last bridge tick, which
     * fires every 500 ms.
     */
    fun flushPosition() {
        savePosition(lastKnownTime.value)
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
        const val PROFILE_ID_KEY = "profileId"
        const val VIDEO_ID_KEY = "videoId"
        const val SAVE_INTERVAL_SECONDS = 5L
        const val YT_STATE_ENDED = 0
        const val YT_STATE_PAUSED = 2
    }
}
