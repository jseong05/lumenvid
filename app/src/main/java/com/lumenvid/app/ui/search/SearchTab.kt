package com.lumenvid.app.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lumenvid.app.R
import com.lumenvid.app.ui.UiMessage
import com.lumenvid.domain.model.YouTubeError
import com.lumenvid.domain.model.YouTubeVideo
import com.lumenvid.domain.util.YouTubeUrlParser

/**
 * Phase 4 (UI-02): Search tab — search bar, results with thumbnail/title/
 * channel/duration, favorite heart, save-to-playlist, subscribe, and clean
 * Loading / Empty / MissingApiKey / Error states.
 */
@Composable
fun SearchTab(
    viewModel: SearchViewModel,
    onOpenPlayer: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val query by viewModel.query.collectAsState()
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val subscribedIds by viewModel.subscribedIds.collectAsState()
    val shortsFilter by viewModel.shortsFilterEnabled.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val saveToPlaylistVideo by viewModel.saveToPlaylistVideo.collectAsState()
    val actionMessage by viewModel.actionMessage.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChanged,
                label = { Text(stringResource(R.string.search_hint)) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = viewModel::search) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search))
            }
        }

        // Honest labeling: this is a heuristic filter, not a guarantee.
        AssistChip(
            onClick = { viewModel.toggleShortsFilter(!shortsFilter) },
            label = {
                Text(
                    stringResource(
                        if (shortsFilter) R.string.shorts_filter_on else R.string.shorts_filter_off
                    )
                )
            },
            modifier = Modifier.padding(top = 8.dp)
        )

        // Always visible (also in MissingApiKey): paste any YouTube URL or bare
        // video id and open the embedded player directly — NO API key needed,
        // so the player + PIP can be tested before any quota is spent.
        var manualInput by remember { mutableStateOf("") }
        var manualInvalid by remember { mutableStateOf(false) }
        ManualOpenCard(
            value = manualInput,
            isError = manualInvalid,
            onValueChange = {
                manualInput = it
                manualInvalid = false
            },
            onOpen = {
                val videoId = YouTubeUrlParser.extractVideoId(manualInput)
                if (videoId == null) {
                    manualInvalid = true
                } else {
                    manualInvalid = false
                    onOpenPlayer(videoId)
                }
            }
        )

        when (val s = state) {
            SearchUiState.Idle -> SearchPrompt()

            SearchUiState.Loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }

            SearchUiState.Empty -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(stringResource(R.string.search_no_results), style = MaterialTheme.typography.bodyLarge)
            }

            SearchUiState.MissingApiKey -> MissingApiKeyState()

            is SearchUiState.Error -> SearchErrorState(s.error, onRetry = viewModel::search)

            is SearchUiState.Results -> {
                actionMessage?.let { message ->
                    val formatted = message.formatArg?.let { arg ->
                        stringResource(message.res, arg)
                    } ?: stringResource(message.res)
                    Text(
                        text = formatted,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 8.dp)
                ) {
                    items(s.videos, key = { it.videoId }) { video ->
                        SearchResultCard(
                            video = video,
                            isFavorite = video.videoId in favoriteIds,
                            isSubscribed = video.channelId != null &&
                                video.channelId in subscribedIds,
                            onOpen = {
                                viewModel.recordWatch(video)
                                onOpenPlayer(video.videoId)
                            },
                            onToggleFavorite = { viewModel.toggleFavorite(video) },
                            onSubscribe = { viewModel.toggleSubscribe(video) },
                            onSaveToPlaylist = { viewModel.openSaveToPlaylist(video) }
                        )
                    }
                    if (s.canLoadMore) {
                        item {
                            OutlinedButton(
                                onClick = viewModel::loadMore,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp)
                            ) { Text(stringResource(R.string.load_more)) }
                        }
                    }
                }
            }
        }
    }

    saveToPlaylistVideo?.let { video ->
        SaveToPlaylistDialog(
            playlists = playlists,
            onDismiss = viewModel::dismissSaveToPlaylist,
            onSave = { playlist ->
                viewModel.saveToPlaylist(playlist)
                // no-op state clear happens in the VM
                viewModel.dismissSaveToPlaylist()
            },
            onCreatePlaylist = { name ->
                // Create first, then the dialog stays open; the new playlist
                // appears via refresh and can be tapped. Keep simple: create +
                // refresh list inside VM via playlists flow (loadAll happens on open).
                viewModel.createPlaylistAndSave(video, name)
            }
        )
    }
}

/** Compact "paste URL or id + Open" card. Works with no YouTube Data API key. */
@Composable
private fun ManualOpenCard(
    value: String,
    isError: Boolean,
    onValueChange: (String) -> Unit,
    onOpen: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.manual_open_title),
                style = MaterialTheme.typography.titleSmall
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 8.dp)
            ) {
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    label = { Text(stringResource(R.string.manual_open_hint)) },
                    singleLine = true,
                    isError = isError,
                    supportingText = {
                        if (isError) {
                            Text(stringResource(R.string.manual_open_invalid))
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = onOpen, enabled = value.isNotBlank()) {
                    Text(stringResource(R.string.manual_open_open))
                }
            }
        }
    }
}

@Composable
private fun SearchPrompt() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            stringResource(R.string.search_prompt),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun MissingApiKeyState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp)
        )
        Text(
            stringResource(R.string.missing_api_key_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 12.dp)
        )
        Text(
            stringResource(R.string.missing_api_key_body),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp)
        )
        Text(
            stringResource(R.string.missing_api_key_howto),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
private fun SearchErrorState(error: YouTubeError, onRetry: () -> Unit) {
    val message = when (error) {
        is YouTubeError.QuotaExceeded -> stringResource(R.string.error_quota)
        is YouTubeError.NetworkError -> stringResource(R.string.error_network)
        is YouTubeError.ApiError -> error.message ?: stringResource(R.string.error_generic)
        YouTubeError.MissingApiKey -> stringResource(R.string.missing_api_key_title)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Button(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) {
            Text(stringResource(R.string.retry))
        }
    }
}

@Composable
private fun SearchResultCard(
    video: YouTubeVideo,
    isFavorite: Boolean,
    isSubscribed: Boolean,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSubscribe: () -> Unit,
    onSaveToPlaylist: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Column {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            )
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = video.channelTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
                video.durationSeconds?.let { seconds ->
                    Text(
                        text = formatDuration(seconds),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) {
                                Icons.Filled.Favorite
                            } else {
                                Icons.Filled.FavoriteBorder
                            },
                            contentDescription = stringResource(R.string.toggle_favorite),
                            tint = if (isFavorite) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(onClick = onSaveToPlaylist) {
                        Icon(
                            Icons.Filled.LibraryAdd,
                            contentDescription = stringResource(R.string.save_to_playlist)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (video.channelId != null) {
                        FilledTonalButton(
                            onClick = onSubscribe,
                            enabled = true
                        ) {
                            Text(
                                stringResource(
                                    if (isSubscribed) R.string.subscribed else R.string.subscribe
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveToPlaylistDialog(
    playlists: List<com.lumenvid.domain.model.Playlist>,
    onDismiss: () -> Unit,
    onSave: (com.lumenvid.domain.model.Playlist) -> Unit,
    onCreatePlaylist: (String) -> Unit
) {
    var newName by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf("")
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_to_playlist)) },
        text = {
            Column {
                if (playlists.isEmpty()) {
                    Text(stringResource(R.string.no_playlists_yet))
                }
                playlists.forEach { playlist ->
                    androidx.compose.material3.TextButton(onClick = { onSave(playlist) }) {
                        Text(playlist.name)
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.new_playlist_name)) },
                    singleLine = true,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                enabled = newName.isNotBlank(),
                onClick = { onCreatePlaylist(newName.trim()) }
            ) { Text(stringResource(R.string.create)) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/** Opens the video on YouTube externally until Phase 5 adds the embedded player. */
internal fun openYouTube(context: android.content.Context, video: YouTubeVideo) {
    try {
        val intent = android.content.Intent(
            android.content.Intent.ACTION_VIEW,
            android.net.Uri.parse("https://www.youtube.com/watch?v=${video.videoId}")
        )
        context.startActivity(intent)
    } catch (e: Exception) {
        // No browser/YouTube app installed — swallow silently, this is a stub path.
    }
}

/** 1:23:45 / 12:34 / 0:45 */
internal fun formatDuration(totalSeconds: Long): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
