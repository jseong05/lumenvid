package com.lumenvid.app.ui.player

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.lumenvid.app.R
import com.lumenvid.app.player.LocalMediaService
import com.lumenvid.domain.model.LocalQueueSnapshot
import com.lumenvid.domain.model.LocalQueueTrack
import com.lumenvid.domain.model.MediaKeys
import com.lumenvid.domain.model.StudyMemo
import com.lumenvid.domain.playback.AbLoopState
import com.lumenvid.domain.playback.LocalQueue
import com.lumenvid.domain.playback.LocalQueueState
import com.lumenvid.domain.playback.PlaybackSpeed
import com.lumenvid.domain.repository.ProfileContentRepository
import com.lumenvid.domain.study.DailyWatchLimit
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Collections
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** One entry in the local queue UI (uri string is the stable mediaId). */
data class QueueTrack(
    val uri: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val isVideo: Boolean
)

/** Phase 8: one browsable device track from MediaStore. */
data class MediaStoreEntry(
    val uri: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val isVideo: Boolean,
    val albumArtUri: String?
)

data class LocalPlayerUiState(
    val connected: Boolean = false,
    val hasMedia: Boolean = false,
    val isVideo: Boolean = false,
    val fileName: String = "",
    /** Extracted metadata for the ACTIVE track (Phase 5.1). */
    val trackTitle: String = "",
    val artist: String = "",
    val albumArt: Bitmap? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    /** Phase 7: non-null = last open/playback failure message for inline display. */
    @androidx.annotation.StringRes val playbackErrorRes: Int? = null
)

/**
 * Phase 5/7: local media playback through a Media3 MediaController bound to
 * LocalMediaService. Background audio works by construction (the service keeps
 * playing); this ViewModel just drives the session.
 *
 * Phase 7 adds a multi-file QUEUE: SAF multi-pick appends MediaItems to the
 * ExoPlayer playlist (auto-advance for free), with pure-Kotlin index
 * bookkeeping in [LocalQueue] (prev/next bounds, remove clamping), a UI queue
 * list, previous/next buttons and per-track metadata extraction. A-B loop,
 * speed, PIP and true background audio are untouched.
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

    /** Phase 7: queue UI list + index bookkeeping (mirrors the player playlist). */
    private val _queueState = MutableStateFlow(LocalQueueState())
    val queueState: StateFlow<LocalQueueState> = _queueState.asStateFlow()

    private val _queueTracks = MutableStateFlow<List<QueueTrack>>(emptyList())
    val queueTracks: StateFlow<List<QueueTrack>> = _queueTracks.asStateFlow()

    /** Phase 6: timestamped memos for the ACTIVE media, oldest first. */
    private val _memos = MutableStateFlow<List<StudyMemo>>(emptyList())
    val memos: StateFlow<List<StudyMemo>> = _memos.asStateFlow()

    /** Phase 6: gentle banner state for the per-profile daily watch limit. */
    private val _dailyLimitReached = MutableStateFlow(false)
    val dailyLimitReached: StateFlow<Boolean> = _dailyLimitReached.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    /** SAF picks that arrived before the controller connected (thread-safe). */
    private val pendingUris = Collections.synchronizedList(mutableListOf<Uri>())
    private var playingTicks = 0

    /** Phase 8: true once the persisted queue snapshot has been loaded. */
    private var queueRestored = false

    /** Phase 8: MediaStore device library (audio + video), loaded on demand. */
    private val _mediaStoreEntries = MutableStateFlow<List<MediaStoreEntry>>(emptyList())
    val mediaStoreEntries: StateFlow<List<MediaStoreEntry>> = _mediaStoreEntries.asStateFlow()

    private var mediaStoreLoaded = false

    init {
        restorePersistedQueue()
        connect()
        refreshDailyLimit()
        // Tick: position updates + A-B loop enforcement + usage tracking.
        viewModelScope.launch {
            while (isActive) {
                delay(250)
                val player = controller ?: continue
                val position = player.currentPosition.coerceAtLeast(0L)
                _uiState.value = _uiState.value.copy(positionMs = position)
                syncActiveIndex(player.currentMediaItemIndex)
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
                                    durationMs = controller.duration.coerceAtLeast(0L),
                                    playbackErrorRes = null
                                )
                            }
                        }

                        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                            _uiState.value = _uiState.value.copy(hasMedia = mediaItem != null)
                            // Auto-advance / manual switch: refresh the active card
                            // and persist the new active index.
                            onActiveTrackChanged()
                            persistQueue()
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            _uiState.value = _uiState.value.copy(
                                playbackErrorRes = R.string.local_playback_error
                            )
                        }
                    })
                    _uiState.value = _uiState.value.copy(
                        connected = true,
                        hasMedia = controller.currentMediaItem != null
                    )
                    // SAF picks that landed while connecting start now.
                    val queued = synchronized(pendingUris) {
                        val copy = pendingUris.toList()
                        pendingUris.clear()
                        copy
                    }
                    if (queued.isNotEmpty()) onUrisPicked(queued)
                    // Phase 8: rehydrate the persisted queue into the player.
                    rebuildPlaylistFromPersisted()
                } catch (e: Exception) {
                    Log.w(TAG, "MediaController connection failed", e)
                }
            }, androidx.core.content.ContextCompat.getMainExecutor(context))
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start MediaController", e)
        }
    }

    /**
     * SAF result (single or multi pick): append to the queue. First file when
     * idle starts playback immediately; appending while playing never
     * interrupts the current track. [knownMeta] carries MediaStore metadata
     * (title/artist/duration) so no re-query is needed.
     */
    fun onUrisPicked(uris: List<Uri>, knownMeta: QueueTrack? = null) {
        if (uris.isEmpty()) return
        // Race fix: the controller may still be connecting — queue and replay.
        val player = controller
        if (player == null) {
            synchronized(pendingUris) { pendingUris.addAll(uris) }
            return
        }
        val startingEmpty = _queueState.value.uris.isEmpty()
        uris.forEachIndexed { position, uri ->
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Persistable grant not always offered; session grant is enough.
            }
            val item = MediaItem.Builder()
                .setUri(uri)
                .setMediaId(uri.toString())
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(queryDisplayName(uri))
                        .build()
                )
                .build()
            if (startingEmpty && position == 0) {
                player.setMediaItem(item)
                player.prepare()
                player.play()
            } else {
                player.addMediaItem(item)
            }
        }
        _queueState.value = LocalQueue.append(_queueState.value, uris.map { it.toString() })
        _queueTracks.value = _queueTracks.value + uris.map { uri ->
            if (knownMeta != null && uri.toString() == knownMeta.uri) {
                knownMeta
            } else {
                QueueTrack(
                    uri = uri.toString(),
                    title = queryDisplayName(uri),
                    artist = "",
                    durationMs = 0L,
                    isVideo = isVideoUri(uri)
                )
            }
        }
        _uiState.value = _uiState.value.copy(
            hasMedia = true,
            playbackErrorRes = null
        )
        persistQueue()
        uris.forEach { uri ->
            if (knownMeta == null || uri.toString() != knownMeta.uri) {
                extractMediaMetadata(uri)
            }
        }
        onActiveTrackChanged()
    }

    /** Convenience single-file entry point (same append semantics). */
    fun onMediaPicked(uri: Uri) = onUrisPicked(listOf(uri))

    // ---- Phase 8: MediaStore device library ----

    /**
     * Queries MediaStore (audio + video) on Dispatchers.IO and exposes a
     * browsable list (title/artist/duration/album-art URI). Requires the
     * READ_MEDIA_* runtime permission; a SecurityException yields an empty
     * list, never a crash.
     */
    fun loadMediaStore() {
        if (mediaStoreLoaded) return
        mediaStoreLoaded = true
        viewModelScope.launch(Dispatchers.IO) {
            val entries = mutableListOf<MediaStoreEntry>()
            val cr = context.contentResolver
            try {
                val audioCols = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.ALBUM_ID
                )
                cr.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    audioCols, null, null,
                    MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC"
                )?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        entries += MediaStoreEntry(
                            uri = ContentUris.withAppendedId(
                                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id
                            ).toString(),
                            title = c.getString(1).orEmpty().ifBlank { "Untitled" },
                            artist = c.getString(2).orEmpty(),
                            durationMs = c.getLong(3),
                            isVideo = false,
                            albumArtUri = c.getLong(4).takeIf { it > 0 }?.let { albumId ->
                                Uri.withAppendedPath(
                                    Uri.parse("content://media/external/audio/albumart"),
                                    albumId.toString()
                                ).toString()
                            }
                        )
                    }
                }
                val videoCols = arrayOf(
                    MediaStore.Video.Media._ID,
                    MediaStore.Video.Media.TITLE,
                    MediaStore.Video.Media.DURATION
                )
                cr.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    videoCols, null, null,
                    MediaStore.Video.Media.TITLE + " COLLATE NOCASE ASC"
                )?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        entries += MediaStoreEntry(
                            uri = ContentUris.withAppendedId(
                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id
                            ).toString(),
                            title = c.getString(1).orEmpty().ifBlank { "Untitled" },
                            artist = "",
                            durationMs = c.getLong(2),
                            isVideo = true,
                            albumArtUri = null
                        )
                    }
                }
            } catch (_: SecurityException) {
                entries.clear() // permission revoked mid-session -> empty, no crash
            } catch (_: Exception) {
                entries.clear()
            }
            _mediaStoreEntries.value = entries
        }
    }

    /** Tap a device track: append to the queue and start it right away. */
    fun playMediaStoreEntry(entry: MediaStoreEntry) {
        val wasEmpty = _queueState.value.uris.isEmpty()
        onUrisPicked(listOf(Uri.parse(entry.uri)), knownMeta = entry.toQueueTrack())
        if (!wasEmpty) {
            playQueueIndex(_queueState.value.uris.lastIndex)
        }
    }

    /** "+" on a device track: append to the queue without interrupting playback. */
    fun appendMediaStoreEntry(entry: MediaStoreEntry) {
        onUrisPicked(listOf(Uri.parse(entry.uri)), knownMeta = entry.toQueueTrack())
    }

    private fun MediaStoreEntry.toQueueTrack() = QueueTrack(
        uri = uri, title = title, artist = artist,
        durationMs = durationMs, isVideo = isVideo
    )

    // ---- queue operations (Phase 7) ----

    fun playQueueIndex(index: Int) {
        val player = controller ?: return
        val target = LocalQueue.setActive(_queueState.value, index).activeIndex
        if (target < 0) return
        player.seekToDefaultPosition(target)
        player.play()
    }

    fun previousTrack() {
        val player = controller ?: return
        val target = LocalQueue.previous(_queueState.value) ?: return
        player.seekToDefaultPosition(target)
        player.play()
    }

    fun nextTrack() {
        val player = controller ?: return
        val target = LocalQueue.next(_queueState.value) ?: return
        player.seekToDefaultPosition(target)
        player.play()
    }

    fun removeQueueItem(index: Int) {
        val player = controller ?: return
        if (index < 0 || index >= _queueState.value.uris.size) return
        player.removeMediaItem(index)
        _queueState.value = LocalQueue.remove(_queueState.value, index)
        val tracks = _queueTracks.value.toMutableList()
        if (index < tracks.size) tracks.removeAt(index)
        _queueTracks.value = tracks
        persistQueue()
    }

    // ---- Phase 8: queue persistence (per-profile DataStore, JSON) ----

    /** Loads the persisted snapshot into the UI lists; the player playlist is
     *  rebuilt once the MediaController connects. */
    private fun restorePersistedQueue() {
        viewModelScope.launch {
            try {
                val snapshot = contentRepository.getLocalQueueState(profileId)
                if (snapshot.tracks.isNotEmpty()) {
                    _queueTracks.value = snapshot.tracks.map {
                        QueueTrack(it.uri, it.title, it.artist, it.durationMs, it.isVideo)
                    }
                    _queueState.value = LocalQueueState(
                        uris = snapshot.tracks.map { it.uri },
                        activeIndex = snapshot.activeIndex
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to restore persisted queue", e)
            } finally {
                queueRestored = true
            }
        }
    }

    /**
     * Rehydrates the persisted queue into the freshly connected player.
     * Revoked/unavailable SAF URIs are skipped gracefully (never crash); the
     * restored queue starts PAUSED — the user resumes with play.
     */
    private fun rebuildPlaylistFromPersisted() {
        val player = controller ?: return
        if (_queueTracks.value.isEmpty()) return
        if (player.mediaItemCount > 0) {
            // The service session is still live (navigated away and back):
            // adopt the player's playlist as the source of truth.
            syncQueueFromPlayer(player)
            return
        }
        val survivingItems = mutableListOf<MediaItem>()
        val survivingTracks = mutableListOf<QueueTrack>()
        _queueTracks.value.forEach { track ->
            val uri = Uri.parse(track.uri)
            val available = try {
                context.contentResolver.getType(uri) != null
            } catch (_: SecurityException) {
                false
            }
            if (available) {
                survivingItems += MediaItem.Builder()
                    .setUri(uri)
                    .setMediaId(track.uri)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.title)
                            .setArtist(track.artist.ifBlank { null })
                            .build()
                    )
                    .build()
                survivingTracks += track
            } else {
                Log.w(TAG, "Skipping revoked queue URI: ${track.uri}")
            }
        }
        if (survivingItems.isEmpty()) {
            _queueTracks.value = emptyList()
            _queueState.value = LocalQueueState()
            persistQueue()
            return
        }
        val active = _queueState.value.activeIndex
            .coerceIn(0, survivingItems.lastIndex)
        player.setMediaItems(survivingItems, active, 0L)
        player.prepare() // paused on purpose; user resumes with play
        _queueTracks.value = survivingTracks
        _queueState.value = LocalQueueState(
            uris = survivingTracks.map { it.uri },
            activeIndex = active
        )
        persistQueue()
        onActiveTrackChanged()
    }

    /** Adopts a still-live session playlist into the UI queue lists. */
    private fun syncQueueFromPlayer(player: MediaController) {
        val items = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
        _queueTracks.value = items.map { item ->
            val known = _queueTracks.value.firstOrNull { it.uri == item.mediaId }
            QueueTrack(
                uri = item.mediaId,
                title = item.mediaMetadata.title?.toString()
                    ?: known?.title.orEmpty(),
                artist = item.mediaMetadata.artist?.toString()
                    ?: known?.artist.orEmpty(),
                durationMs = known?.durationMs ?: 0L,
                isVideo = known?.isVideo ?: false
            )
        }
        _queueState.value = LocalQueueState(
            uris = items.map { it.mediaId },
            activeIndex = player.currentMediaItemIndex
        )
        persistQueue()
    }

    /** Best-effort persistence of the current queue snapshot (capped at 50). */
    private fun persistQueue() {
        if (!queueRestored) return
        val snapshot = LocalQueueSnapshot(
            tracks = _queueTracks.value.map {
                LocalQueueTrack(it.uri, it.title, it.artist, it.durationMs, it.isVideo)
            },
            activeIndex = _queueState.value.activeIndex
        )
        viewModelScope.launch {
            try {
                contentRepository.saveLocalQueueState(profileId, snapshot)
            } catch (_: Exception) {
                // persistence is best-effort; playback must never depend on it
            }
        }
    }

    private fun syncActiveIndex(playerIndex: Int) {
        if (playerIndex != _queueState.value.activeIndex &&
            playerIndex in _queueState.value.uris.indices
        ) {
            _queueState.value = LocalQueue.setActive(_queueState.value, playerIndex)
        }
    }

    /** Refreshes the now-playing card (art/title/artist) for the active track. */
    private fun onActiveTrackChanged() {
        val active = _queueState.value.activeIndex
        val track = _queueTracks.value.getOrNull(active)
        _uiState.value = _uiState.value.copy(
            isVideo = track?.isVideo ?: _uiState.value.isVideo,
            trackTitle = track?.title.orEmpty(),
            artist = "",
            albumArt = null
        )
        val uri = track?.uri ?: return
        loadMemos(MediaKeys.forLocalUri(uri))
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, Uri.parse(uri))
                    val title = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_TITLE
                    ).orEmpty()
                    val artist = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_ARTIST
                    ) ?: retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST
                    ).orEmpty()
                    val art: Bitmap? = if (android.os.Build.VERSION.SDK_INT >= 27) {
                        retriever.embeddedPicture?.let { bytes ->
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
                    } else {
                        null // API 26: no embeddedPicture — placeholder icon instead
                    }
                    updateQueueTrack(
                        uri,
                        title,
                        artist.trim(),
                        art
                    )
                } finally {
                    runCatching { retriever.release() }
                }
            } catch (_: Exception) {
                // Metadata is best-effort; the SAF display name stays as title.
            }
        }
    }

    private fun updateQueueTrack(uri: String, title: String, artist: String, art: Bitmap?) {
        val index = _queueTracks.value.indexOfFirst { it.uri == uri }
        if (index >= 0) {
            val tracks = _queueTracks.value.toMutableList()
            tracks[index] = tracks[index].copy(title = title, artist = artist)
            _queueTracks.value = tracks
        }
        if (index == _queueState.value.activeIndex) {
            _uiState.value = _uiState.value.copy(
                trackTitle = title,
                artist = artist,
                albumArt = art
            )
        }
    }

    /** Platform MediaMetadataRetriever on IO — duration only (card metadata is
     *  handled by [onActiveTrackChanged]; this fills the queue row). */
    private fun extractMediaMetadata(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    val durationMs = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_DURATION
                    )?.toLongOrNull() ?: 0L
                    val index = _queueTracks.value.indexOfFirst { it.uri == uri.toString() }
                    if (index >= 0 && durationMs > 0) {
                        val tracks = _queueTracks.value.toMutableList()
                        tracks[index] = tracks[index].copy(durationMs = durationMs)
                        _queueTracks.value = tracks
                    }
                } finally {
                    runCatching { retriever.release() }
                }
            } catch (_: Exception) {
                // non-fatal: duration shows as unknown
            }
        }
    }

    private fun isVideoUri(uri: Uri): Boolean = try {
        context.contentResolver.getType(uri)?.startsWith("video") == true
    } catch (_: Exception) {
        false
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

    /** Stops playback and clears the whole queue (service stays available). */
    fun stopPlayback() {
        val player = controller ?: return
        player.stop()
        player.clearMediaItems()
        _queueState.value = LocalQueueState()
        _queueTracks.value = emptyList()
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
        persistQueue() // Phase 8: cleared queue is persisted too
    }

    // ---- Phase 6: study memos ----

    private fun activeMediaKey(): String? =
        _queueTracks.value.getOrNull(_queueState.value.activeIndex)?.uri
            ?.let { MediaKeys.forLocalUri(it) }

    fun loadMemos() {
        val key = activeMediaKey() ?: return
        loadMemos(key)
    }

    private fun loadMemos(key: String) {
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
        val key = activeMediaKey() ?: return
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
                val key = activeMediaKey()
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
