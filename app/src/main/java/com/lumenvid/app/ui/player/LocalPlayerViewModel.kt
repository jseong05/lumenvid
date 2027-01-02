package com.lumenvid.app.ui.player

import android.content.ComponentName
import android.content.Context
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
import com.lumenvid.domain.playback.AbLoopState
import com.lumenvid.domain.playback.PlaybackSpeed
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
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
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

/**
 * Phase 5: local media playback through a Media3 MediaController bound to
 * LocalMediaService. Background audio works by construction (the service keeps
 * playing); this ViewModel just drives the session.
 */
@HiltViewModel
class LocalPlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context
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

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    init {
        connect()
        // Tick: position updates + A-B loop enforcement.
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
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
        _uiState.value = _uiState.value.copy(
            hasMedia = true,
            isVideo = isVideo,
            fileName = name,
            durationMs = 0L
        )
        _abLoop.value = AbLoopState()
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
        _uiState.value = _uiState.value.copy(hasMedia = false, fileName = "", durationMs = 0L)
        _abLoop.value = AbLoopState()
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
    }
}
