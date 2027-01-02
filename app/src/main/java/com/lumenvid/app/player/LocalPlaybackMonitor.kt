package com.lumenvid.app.player

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Phase 8: app-scoped observer of the LocalMediaService session, so the Mini
 * Now-Playing bar can show and control local playback from ANY screen (the
 * per-route LocalPlayerViewModel dies with its nav entry, but the session —
 * and this monitor's own MediaController — keep working).
 *
 * Multiple MediaControllers bound to the same MediaSession are fully
 * supported by Media3; this one exists purely for the mini bar.
 */
@Singleton
class LocalPlaybackMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    data class Snapshot(
        val title: String,
        val artist: String,
        val isPlaying: Boolean
    )

    private val _state = MutableStateFlow<Snapshot?>(null)
    val state: StateFlow<Snapshot?> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null

    /** Idempotent — safe to call from every ViewModel that shows the mini bar. */
    fun connect() {
        if (controller != null || controllerFuture != null) return
        try {
            val token =
                SessionToken(context, ComponentName(context, LocalMediaService::class.java))
            controllerFuture = MediaController.Builder(context, token).buildAsync()
            controllerFuture?.addListener({
                try {
                    val c = controllerFuture?.get() ?: return@addListener
                    controller = c
                    c.addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            push(c)
                        }

                        override fun onMediaItemTransition(
                            mediaItem: MediaItem?,
                            reason: Int
                        ) {
                            push(c)
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            push(c)
                        }
                    })
                    push(c)
                } catch (e: Exception) {
                    Log.w(TAG, "Monitor MediaController connection failed", e)
                }
            }, androidx.core.content.ContextCompat.getMainExecutor(context))
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start playback monitor", e)
        }
    }

    private fun push(c: MediaController) {
        val item = c.currentMediaItem
        _state.value = if (item == null) {
            null
        } else {
            Snapshot(
                title = item.mediaMetadata.title?.toString().orEmpty(),
                artist = item.mediaMetadata.artist?.toString().orEmpty(),
                isPlaying = c.isPlaying
            )
        }
    }

    fun playPause() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    private companion object {
        const val TAG = "LocalPlaybackMonitor"
    }
}
