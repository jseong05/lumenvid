package com.lumenvid.app.ui.player

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.lumenvid.app.player.LocalMediaService
import com.lumenvid.domain.model.MediaKeys
import com.lumenvid.domain.model.StudyMemo
import com.lumenvid.domain.playback.AbLoopState
import com.lumenvid.domain.playback.PlaybackSpeed
import com.lumenvid.domain.repository.ProfileContentRepository
import com.lumenvid.domain.study.DailyWatchLimit
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LocalPlayerUiState(
    val connected: Boolean = false,
    val hasMedia: Boolean = false,
    val isVideo: Boolean = false,
    val fileName: String = "",
    /** Extracted metadata (Phase 5.1): title/artist/duration/art. */
    val trackTitle: String = "",
    val artist: String = "",
    val albumArt: Bitmap? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

/**
 * Phase 5: local media playback through a Media3 MediaController bound to
 * LocalMediaService. Background audio works by construction (the service keeps
 * playing); this ViewModel just drives the session.
 *
 * Phase 5.1 fixes: a SAF pick that lands BEFORE the MediaController connects is
 * queued in [pendingUri] and auto-started on connect (no dropped setMediaItem);
 * metadata (title/artist/duration/album art) is extracted with the platform
 * MediaMetadataRetriever on Dispatchers.IO — no new dependency.
 * Phase 6 adds timestamped study memos (mediaKey = local:<uriHash>) and gentle
 * daily watch-limit usage tracking.
 */
@HiltViewModel
class LocalPlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val contentRepository: ProfileContentRepository
) : ViewModel() {

    val profileId: String = savedStateHandle.get<String>(PROFILE_ID_KEY).orEmpty()

    private val _uiState = MutableStateFlow(LocalPlayerUiState())
    val uiState: StateFlow<LocalPlayerUiState> = _uiState.asStateFlow()

    private val _abLoop = MutableStateFlow(AbLoopState())
    val abLoop: StateFlow<AbLoopState> = _abLoop.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(PlaybackSpeed.DEFAULT)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    /** Exposed for androidx.media3.ui.PlayerView binding. */
    private val _controllerFlow = MutableStateFlow<MediaController?>(null)
    val controllerFlow: StateFlow<MediaController?> = _controllerFlow.asStateFlow()

    /** Phase 6: timestamped memos for the current media, oldest first. */
    private val _memos = MutableStateFlow<List<StudyMemo>>(emptyList())
    val memos: StateFlow<List<StudyMemo>> = _memos.asStateFlow()

    /** Phase 6: gentle banner state for the per-profile daily watch limit. */
    private val _dailyLimitReached = MutableStateFlow(false)
    val dailyLimitReached: StateFlow<Boolean> = _dailyLimitReached.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    /** SAF pick that arrived before the controller connected. */
    private var pendingUri: Uri? = null
    private var currentMediaUri: Uri? = null
    private var playingTicks = 0

    init {
        connect()
        refreshDailyLimit()
        // Tick: position updates + A-B loop enforcement + usage tracking.
        viewModelScope.launch {
            while (isActive) {
                delay(250)
                val player = controller ?: continue
                val position = player.currentPosition.coerceAtLeast(0L)
                _uiState.value = _uiState.value.copy(positionMs = position)
                val ab = _abLoop.value
                if (ab.shouldLoop(position / 1000L)) {
                    ab.aSeconds?.let { player.seekTo(it * 1000L) }
                }
                if (player.isPlaying) {
                    playingTicks++
                    // Flush ~10 s of real playback at a time (40 x 250 ms).
                    if (playingTicks >= USAGE_FLUSH_TICKS) {
                        playingTicks = 0
                        addWatchUsage(USAGE_FLUSH_SECONDS)
                    }
                }
            }
        }
    }

    private fun connect() {
        try {
            val token = SessionToken(context, ComponentName(context, LocalMediaService::class.java))
            val future = MediaController.Builder(context, token).buildAsync()
            controllerFuture = future
            future.addListener({
                try {
                    val controller = future.get()
                    this.controller = controller
                    _controllerFlow.value = controller
                    controller.addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            _uiState.value = _uiState.value.copy(isPlaying = isPlaying)
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY) {
                                _uiState.value = _uiState.value.copy(
                                    durationMs = controller.duration.coerceAtLeast(0L)
                                )
                            }
                        }

                        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                            _uiState.value = _uiState.value.copy(hasMedia = mediaItem != null)
                        }
                    })
                    _uiState.value = _uiState.value.copy(
                        connected = true,
                        hasMedia = controller.currentMediaItem != null
                    )
                    // A pick that landed while connecting starts now.
                    pendingUri?.let { queued ->
                        pendingUri = null
                        onMediaPicked(queued)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "MediaController connection failed", e)
                }
            }, androidx.core.content.ContextCompat.getMainExecutor(context))
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start MediaController", e)
        }
    }

    /** SAF result: type the content, build a MediaItem, start playback. */
    fun onMediaPicked(uri: Uri) {
        // Race fix: the controller may still be connecting — queue and replay.
        if (controller == null) {
            pendingUri = uri
            return
        }
        val player = controller ?: return
        val mime = try {
            context.contentResolver.getType(uri) ?: ""
        } catch (e: Exception) {
            ""
        }
        val isVideo = mime.startsWith("video")
        val name = queryDisplayName(uri)
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (e: SecurityException) {
            // Persistable grant not always offered; the current session grant
            // is still valid for playback.
        }
        currentMediaUri = uri
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
        _uiState.value = _uiState.value.copy(
            hasMedia = true,
            isVideo = isVideo,
            fileName = name,
            trackTitle = "",
            artist = "",
            albumArt = null,
            durationMs = 0L
        )
        _abLoop.value = AbLoopState()
        extractMediaMetadata(uri, fallbackName = name)
        loadMemos()
    }

    /** Platform MediaMetadataRetriever on IO — title/artist/duration/album art. */
    private fun extractMediaMetadata(uri: Uri, fallbackName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val title = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_TITLE
                ).orEmpty()
                val artist = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_ARTIST
                ) ?: retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST
                ).orEmpty()
                val durationMs = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION
                )?.toLongOrNull() ?: 0L
                val art: Bitmap? = if (android.os.Build.VERSION.SDK_INT >= 27) {
                    retriever.embeddedPicture?.let { bytes ->
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }
                } else {
                    null // API 26: no embeddedPicture — placeholder icon instead
                }
                _uiState.value = _uiState.value.copy(
                    trackTitle = title.ifBlank { fallbackName },
                    artist = artist.trim(),
                    durationMs = if (durationMs > 0) durationMs else _uiState.value.durationMs,
                    albumArt = art
                )
            } catch (_: Exception) {
                // Metadata is best-effort; the SAF display name stays as title.
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    fun playPause() {
        val player = controller ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekToMs(ms: Long) {
        controller?.seekTo(ms.coerceAtLeast(0L))
    }

    fun cycleSpeed() {
        val next = PlaybackSpeed.next(_playbackSpeed.value)
        _playbackSpeed.value = next
        val player = controller ?: return
        // Player.getPlaybackParameters() is documented non-null.
        player.playbackParameters = player.playbackParameters.withSpeed(next)
    }

    fun setLoopA() {
        val seconds = (controller?.currentPosition ?: 0L) / 1000L
        _abLoop.value = _abLoop.value.withA(seconds)
    }

    fun setLoopB() {
        val seconds = (controller?.currentPosition ?: 0L) / 1000L
        _abLoop.value = _abLoop.value.withB(seconds)
    }

    fun clearLoop() {
        _abLoop.value = AbLoopState()
    }

    /** Stops playback and resets the session queue (service stays available). */
    fun stopPlayback() {
        val player = controller ?: return
        player.stop()
        player.clearMediaItems()
        currentMediaUri = null
        _uiState.value = _uiState.value.copy(
            hasMedia = false,
            fileName = "",
            trackTitle = "",
            artist = "",
            albumArt = null,
            durationMs = 0L
        )
        _abLoop.value = AbLoopState()
        _memos.value = emptyList()
    }

    // ---- Phase 6: study memos ----

    private fun mediaKey(): String? =
        currentMediaUri?.let { MediaKeys.forLocalUri(it.toString()) }

    fun loadMemos() {
        val key = mediaKey() ?: return
        viewModelScope.launch {
            try {
                _memos.value = contentRepository.getMemosForMedia(profileId, key)
            } catch (_: Exception) {
                // non-fatal
            }
        }
    }

    fun addMemoAtCurrentTime(content: String) {
        val trimmed = content.trim()
        val key = mediaKey() ?: return
        if (trimmed.isEmpty()) return
        val positionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
        viewModelScope.launch {
            try {
                contentRepository.addMemo(
                    profileId = profileId,
                    mediaKey = key,
                    timestampMs = positionMs,
                    content = trimmed,
                    folder = ""
                )
                _memos.value = contentRepository.getMemosForMedia(profileId, key)
            } catch (_: Exception) {
                // non-fatal
            }
        }
    }

    fun deleteMemo(memoId: Long) {
        viewModelScope.launch {
            try {
                contentRepository.deleteMemo(profileId, memoId)
                val key = mediaKey()
                _memos.value = if (key != null) {
                    contentRepository.getMemosForMedia(profileId, key)
                } else {
                    emptyList()
                }
            } catch (_: Exception) {
                // non-fatal
            }
        }
    }

    // ---- Phase 6: gentle daily limit ----

    private fun refreshDailyLimit() {
        viewModelScope.launch {
            try {
                val limit = contentRepository.getDailyWatchLimitMinutes(profileId)
                val todaySeconds = contentRepository.getWatchSecondsToday(
                    profileId,
                    DailyWatchLimit.dayKey(System.currentTimeMillis())
                )
                _dailyLimitReached.value =
                    DailyWatchLimit.status(todaySeconds, limit).limitReached
            } catch (_: Exception) {
                // non-fatal
            }
        }
    }

    private fun addWatchUsage(seconds: Int) {
        viewModelScope.launch {
            try {
                contentRepository.addWatchSecondsToday(
                    profileId,
                    DailyWatchLimit.dayKey(System.currentTimeMillis()),
                    seconds
                )
                refreshDailyLimit()
            } catch (_: Exception) {
                // best-effort
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String = try {
        context.contentResolver.query(
            uri, null, null, null, null
        )?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && index >= 0) cursor.getString(index) else null
        } ?: uri.lastPathSegment.orEmpty()
    } catch (e: Exception) {
        uri.lastPathSegment.orEmpty()
    }

    override fun onCleared() {
        controller?.release()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onCleared()
    }

    private companion object {
        const val TAG = "LocalPlayerVM"
        const val PROFILE_ID_KEY = "profileId"
        const val USAGE_FLUSH_TICKS = 40 // 40 x 250 ms = 10 s of real playback
        const val USAGE_FLUSH_SECONDS = 10
    }
}
