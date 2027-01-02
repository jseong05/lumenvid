package com.lumenvid.app.ui.player

import com.lumenvid.domain.playback.LocalQueue

import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.lumenvid.app.LocalIsInPipMode
import com.lumenvid.app.R
import com.lumenvid.app.buildPipParams
import com.lumenvid.app.ui.search.formatDuration
import com.lumenvid.domain.playback.AbLoopState
import com.lumenvid.domain.playback.LocalQueueState

/**
 * Phase 5/7: local media player. Video files render in a Media3 PlayerView,
 * audio files in a card with album art; both keep playing in the background via
 * LocalMediaService. Controls: play/pause, prev/next, seek slider, speed, A-B
 * loop, stop, plus the multi-file queue list.
 * Phase 7: on wide screens (>= 600dp) the layout becomes two-pane — player +
 * controls on the left, queue + memos on the right.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LocalPlayerScreen(
    viewModel: LocalPlayerViewModel,
    onBack: () -> Unit
) {
    val pipMode = LocalIsInPipMode.current
    val uiState by viewModel.uiState.collectAsState()
    val abLoop by viewModel.abLoop.collectAsState()
    val speed by viewModel.playbackSpeed.collectAsState()
    val controller by viewModel.controllerFlow.collectAsState()
    val memos by viewModel.memos.collectAsState()
    val dailyLimitReached by viewModel.dailyLimitReached.collectAsState()
    val queueState by viewModel.queueState.collectAsState()
    val queueTracks by viewModel.queueTracks.collectAsState()
    val context = LocalContext.current

    // SAF multi-pick — appends every selected file to the queue (single pick
    // works too: one file = one-track append). Zero storage permissions.
    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> viewModel.onUrisPicked(uris) }

    // Android 13+ notification permission (media notification visibility only).
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* denial only hides the notification; playback continues */ }

    // Auto-PIP on Android 12+ while on this screen only.
    DisposableEffect(Unit) {
        val activity = context as? ComponentActivity
        activity?.setPictureInPictureParams(buildPipParams(autoEnterEnabled = true))
        onDispose {
            activity?.setPictureInPictureParams(buildPipParams(autoEnterEnabled = false))
        }
    }

    if (pipMode) {
        PipOnlyPlayer(controller = controller)
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.local_player_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        (context as? ComponentActivity)
                            ?.enterPictureInPictureMode(buildPipParams(autoEnterEnabled = false))
                    }) {
                        Icon(
                            Icons.Filled.PictureInPictureAlt,
                            contentDescription = stringResource(R.string.enter_pip)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        val isWide = LocalConfiguration.current.screenWidthDp >= 600
        val playerPane: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
            if (uiState.isVideo && uiState.hasMedia) {
                LocalVideoSurface(controller = controller)
            } else {
                LocalAudioCard(uiState = uiState)
            }

            // Inline open/playback error (SAF/provider/player failures).
            uiState.playbackErrorRes?.let { errorRes ->
                Text(
                    text = stringResource(errorRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Position slider (only when something is loaded).
            if (uiState.hasMedia && uiState.durationMs > 0) {
                Column {
                    Slider(
                        value = uiState.positionMs.toFloat()
                            .coerceIn(0f, uiState.durationMs.toFloat()),
                        onValueChange = { fraction -> viewModel.seekToMs(fraction.toLong()) },
                        valueRange = 0f..uiState.durationMs.toFloat().coerceAtLeast(1f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatDuration(uiState.positionMs / 1000L))
                        Text(formatDuration(uiState.durationMs / 1000L))
                    }
                }
            }

            // Controls: prev / play-pause / next / speed / stop.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = viewModel::previousTrack,
                    enabled = LocalQueue.previous(queueState) != null
                ) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = stringResource(R.string.prev_track)
                    )
                }
                Button(onClick = viewModel::playPause, enabled = uiState.hasMedia) {
                    Icon(
                        imageVector = if (uiState.isPlaying) {
                            Icons.Filled.Pause
                        } else {
                            Icons.Filled.PlayArrow
                        },
                        contentDescription = stringResource(R.string.play_pause)
                    )
                    Text(
                        stringResource(if (uiState.isPlaying) R.string.pause else R.string.play),
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
                IconButton(
                    onClick = viewModel::nextTrack,
                    enabled = LocalQueue.next(queueState) != null
                ) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = stringResource(R.string.next_track)
                    )
                }
                FilledTonalButton(
                    onClick = viewModel::cycleSpeed,
                    enabled = uiState.hasMedia
                ) { Text(stringResource(R.string.speed_label, speed)) }
                IconButton(onClick = viewModel::stopPlayback, enabled = uiState.hasMedia) {
                    Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.stop))
                }
            }

            AbLoopControls(abLoop = abLoop, viewModel = viewModel, enabled = uiState.hasMedia)

            // Gentle daily-limit note (never force-stops playback).
            if (dailyLimitReached) {
                Text(
                    text = stringResource(R.string.limit_reached),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            // Pick file + background behavior note.
            Button(
                onClick = {
                    // Ask for the media notification permission on 13+ first;
                    // the SAF picker opens either way.
                    if (android.os.Build.VERSION.SDK_INT >= 33) {
                        notificationPermission.launch(
                            android.Manifest.permission.POST_NOTIFICATIONS
                        )
                    }
                    mediaPicker.launch(arrayOf("audio/*", "video/*"))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null)
                Text(
                    stringResource(
                        if (uiState.hasMedia) R.string.pick_more_media else R.string.pick_local_media
                    ),
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            Text(
                text = stringResource(R.string.local_background_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val queuePane: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
            QueueList(
                queueState = queueState,
                tracks = queueTracks,
                onPlay = viewModel::playQueueIndex,
                onRemove = viewModel::removeQueueItem
            )
            if (uiState.hasMedia) {
                MemoSection(
                    memos = memos,
                    onAdd = viewModel::addMemoAtCurrentTime,
                    onDelete = viewModel::deleteMemo,
                    onSeek = viewModel::seekToMs
                )
            }
        }
        if (isWide) {
            // Phase 7: two-pane tablet layout — player left, queue right.
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = playerPane
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = queuePane
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                playerPane()
                queuePane()
            }
        }
    }
}

@Composable
private fun LocalVideoSurface(controller: androidx.media3.session.MediaController?) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply { useController = false }
        },
        update = { view -> view.player = controller },
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(Color.Black)
    )
}

@Composable
private fun LocalAudioCard(uiState: LocalPlayerUiState) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp)
        ) {
            // Album art (extracted embeddedPicture) or a clean music placeholder.
            val art = uiState.albumArt
            if (art != null) {
                Image(
                    bitmap = art.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(start = 12.dp)) {
                val title = uiState.trackTitle.ifBlank {
                    uiState.fileName.ifBlank { stringResource(R.string.no_media_selected) }
                }
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                val artist = uiState.artist.ifBlank {
                    stringResource(R.string.artist_unknown)
                }
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Text(
                    text = stringResource(R.string.local_audio_playing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

/** Phase 7: the local queue — active highlight, tap-to-play, per-row remove. */
@Composable
private fun QueueList(
    queueState: LocalQueueState,
    tracks: List<QueueTrack>,
    onPlay: (Int) -> Unit,
    onRemove: (Int) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.queue_section_title),
                style = MaterialTheme.typography.titleSmall
            )
            if (tracks.isEmpty()) {
                Text(
                    text = stringResource(R.string.queue_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            } else {
                tracks.forEachIndexed { index, track ->
                    val active = index == queueState.activeIndex
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onPlay(index) }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                    ) {
                        Icon(
                            Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = if (active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp)
                        ) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = buildString {
                                append(track.artist.ifBlank {
                                    ""
                                })
                                if (track.durationMs > 0) {
                                    if (isNotEmpty()) append(" · ")
                                    append(formatDuration(track.durationMs / 1000L))
                                }
                            }
                            if (subtitle.isNotBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (active) {
                            Text(
                                text = stringResource(R.string.now_playing),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        }
                        IconButton(onClick = { onRemove(index) }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.remove_from_queue),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AbLoopControls(
    abLoop: AbLoopState,
    viewModel: LocalPlayerViewModel,
    enabled: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.ab_section_title),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = if (abLoop.isActive) {
                    stringResource(
                        R.string.ab_active,
                        formatDuration(abLoop.aSeconds ?: 0L),
                        formatDuration(abLoop.bSeconds ?: 0L)
                    )
                } else {
                    stringResource(R.string.ab_hint)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Button(onClick = viewModel::setLoopA, enabled = enabled) {
                    Text(stringResource(R.string.ab_set_a))
                }
                Button(onClick = viewModel::setLoopB, enabled = enabled) {
                    Text(stringResource(R.string.ab_set_b))
                }
                if (abLoop.isActive) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = viewModel::clearLoop
                    ) { Text(stringResource(R.string.ab_clear)) }
                }
            }
        }
    }
}

@Composable
private fun PipOnlyPlayer(controller: androidx.media3.session.MediaController?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx -> PlayerView(ctx).apply { useController = false } },
            update = { view -> view.player = controller },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        )
    }
}
