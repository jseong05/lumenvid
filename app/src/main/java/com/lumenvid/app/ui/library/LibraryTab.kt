package com.lumenvid.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.lumenvid.app.ui.search.formatDuration
import com.lumenvid.domain.model.Playlist

/**
 * Phase 4 (UI-02): Library tab — Favorites / Playlists / Subscriptions /
 * Watch History, all strictly scoped to the active profile (PROFILE-05).
 */
@Composable
fun LibraryTab(
    viewModel: LibraryViewModel,
    onOpenPlayer: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val actionMessage by viewModel.actionMessage.collectAsState()

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var renamingPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var deletingPlaylist by remember { mutableStateOf<Playlist?>(null) }

    LaunchedEffect(actionMessage) {
        if (actionMessage != null) {
            kotlinx.coroutines.delay(4000)
            viewModel.clearActionMessage()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            FilterChip(
                selected = state.section == LibrarySection.FAVORITES,
                onClick = { viewModel.selectSection(LibrarySection.FAVORITES) },
                label = { Text(stringResource(R.string.section_favorites)) }
            )
            FilterChip(
                selected = state.section == LibrarySection.PLAYLISTS,
                onClick = { viewModel.selectSection(LibrarySection.PLAYLISTS) },
                label = { Text(stringResource(R.string.section_playlists)) }
            )
            FilterChip(
                selected = state.section == LibrarySection.SUBSCRIPTIONS,
                onClick = { viewModel.selectSection(LibrarySection.SUBSCRIPTIONS) },
                label = { Text(stringResource(R.string.section_subscriptions)) }
            )
            FilterChip(
                selected = state.section == LibrarySection.HISTORY,
                onClick = { viewModel.selectSection(LibrarySection.HISTORY) },
                label = { Text(stringResource(R.string.section_history)) }
            )
            FilterChip(
                selected = state.section == LibrarySection.MEMOS,
                onClick = { viewModel.selectSection(LibrarySection.MEMOS) },
                label = { Text(stringResource(R.string.section_memos)) }
            )
        }

        actionMessage?.let { message ->
            Text(
                text = stringResource(message.res, *listOfNotNull(message.formatArg).toTypedArray()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (state.loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (state.errorRes != null) {
            // capture locally: smart cast is impossible on the delegated `state`
            val err = state.errorRes ?: R.string.error_generic
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(err), style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = viewModel::loadAll, modifier = Modifier.padding(top = 12.dp)) {
                        Text(stringResource(R.string.retry))
                    }
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp)
            ) {
                val open = state.openPlaylist
                fun openVideo(video: com.lumenvid.domain.model.YouTubeVideo) {
                    viewModel.recordWatch(video)
                    onOpenPlayer(video.videoId)
                }
                when {
                    open != null -> playlistItemsItems(
                        viewModel = viewModel,
                        playlist = open,
                        items = state.playlistItems,
                        onOpenVideo = ::openVideo
                    )
                    state.section == LibrarySection.FAVORITES -> favoritesItems(
                        favorites = state.favorites,
                        onRemove = viewModel::removeFavorite,
                        onOpenVideo = ::openVideo
                    )
                    state.section == LibrarySection.PLAYLISTS -> playlistsItems(
                        playlists = state.playlists,
                        onOpen = viewModel::openPlaylist,
                        onRename = { renamingPlaylist = it },
                        onDelete = { deletingPlaylist = it },
                        onCreate = { showCreatePlaylistDialog = true }
                    )
                    state.section == LibrarySection.SUBSCRIPTIONS -> subscriptionsItems(
                        subscriptions = state.subscriptions,
                        onUnsubscribe = viewModel::unsubscribeChannel
                    )
                    state.section == LibrarySection.MEMOS -> memosItems(
                        memos = state.memos,
                        onDelete = viewModel::deleteMemo
                    )
                    else -> historyItems(
                        history = state.history,
                        onOpenVideo = ::openVideo,
                        onClear = viewModel::clearHistory
                    )
                }
                item {
                    androidx.compose.foundation.layout.Spacer(
                        modifier = Modifier.height(72.dp)
                    )
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        NameInputDialog(
            title = stringResource(R.string.create_playlist),
            initialValue = "",
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = {
                viewModel.createPlaylist(it)
                showCreatePlaylistDialog = false
            }
        )
    }

    renamingPlaylist?.let { playlist ->
        NameInputDialog(
            title = stringResource(R.string.rename_playlist),
            initialValue = playlist.name,
            onDismiss = { renamingPlaylist = null },
            onConfirm = {
                viewModel.renamePlaylist(playlist, it)
                renamingPlaylist = null
            }
        )
    }

    deletingPlaylist?.let { playlist ->
        AlertDialog(
            onDismissRequest = { deletingPlaylist = null },
            title = { Text(stringResource(R.string.delete_playlist_title)) },
            text = { Text(stringResource(R.string.delete_playlist_message, playlist.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deletePlaylist(playlist)
                    deletingPlaylist = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingPlaylist = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

// ---- section builders ----

private fun androidx.compose.foundation.lazy.LazyListScope.favoritesItems(
    favorites: List<com.lumenvid.domain.model.FavoriteVideo>,
    onRemove: (String) -> Unit,
    onOpenVideo: (com.lumenvid.domain.model.YouTubeVideo) -> Unit
) {
    if (favorites.isEmpty()) {
        item { EmptySectionText(stringRes = R.string.empty_favorites) }
    }
    items(favorites, key = { it.videoId }) { favorite ->
        LibraryVideoCard(
            title = favorite.title,
            subtitle = favorite.channelTitle,
            thumbnailUrl = favorite.thumbnailUrl,
            durationSeconds = favorite.durationSeconds,
            trailing = {
                IconButton(onClick = { onRemove(favorite.videoId) }) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.remove))
                }
            },
            onClick = {
                onOpenVideo(
                    com.lumenvid.domain.model.YouTubeVideo(
                        videoId = favorite.videoId,
                        channelId = favorite.channelId,
                        title = favorite.title,
                        channelTitle = favorite.channelTitle,
                        thumbnailUrl = favorite.thumbnailUrl,
                        durationSeconds = favorite.durationSeconds
                    )
                )
            }
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.playlistsItems(
    playlists: List<Playlist>,
    onOpen: (Playlist) -> Unit,
    onRename: (Playlist) -> Unit,
    onDelete: (Playlist) -> Unit,
    onCreate: () -> Unit
) {
    item {
        androidx.compose.material3.FilledTonalButton(onClick = onCreate) {
            androidx.compose.material3.Icon(
                Icons.Filled.Add,
                contentDescription = null
            )
            Text(
                stringResource(R.string.create_playlist),
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
    if (playlists.isEmpty()) {
        item { EmptySectionText(stringRes = R.string.empty_playlists) }
    }
    items(playlists, key = { it.id }) { playlist ->
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = { onOpen(playlist) })
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(playlist.name, style = MaterialTheme.typography.titleSmall)
                }
                IconButton(onClick = { onRename(playlist) }) {
                    Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.rename))
                }
                IconButton(onClick = { onDelete(playlist) }) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.playlistItemsItems(
    viewModel: LibraryViewModel,
    playlist: Playlist,
    items: List<com.lumenvid.domain.model.PlaylistItemVideo>,
    onOpenVideo: (com.lumenvid.domain.model.YouTubeVideo) -> Unit
) {
    item {
        TextButton(onClick = viewModel::closePlaylist) {
            Text(stringResource(R.string.back))
        }
    }
    if (items.isEmpty()) {
        item { EmptySectionText(stringRes = R.string.empty_playlist_items) }
    }
    items(items, key = { it.itemId }) { item ->
        LibraryVideoCard(
            title = item.title,
            subtitle = item.channelTitle,
            thumbnailUrl = item.thumbnailUrl,
            durationSeconds = item.durationSeconds,
            trailing = {
                IconButton(
                    onClick = { viewModel.removePlaylistItem(playlist, item) }
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.remove)
                    )
                }
            },
            onClick = {
                onOpenVideo(
                    com.lumenvid.domain.model.YouTubeVideo(
                        videoId = item.videoId,
                        title = item.title,
                        channelTitle = item.channelTitle,
                        thumbnailUrl = item.thumbnailUrl,
                        durationSeconds = item.durationSeconds
                    )
                )
            }
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.subscriptionsItems(
    subscriptions: List<com.lumenvid.domain.model.SubscribedChannel>,
    onUnsubscribe: (String) -> Unit
) {
    if (subscriptions.isEmpty()) {
        item { EmptySectionText(stringRes = R.string.empty_subscriptions) }
    }
    items(subscriptions, key = { it.channelId }) { channel ->
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(channel.title, style = MaterialTheme.typography.titleSmall)
                }
                androidx.compose.material3.OutlinedButton(onClick = { onUnsubscribe(channel.channelId) }) {
                    Text(stringResource(R.string.subscribed))
                }
            }
        }
    }
}

/** Phase 6: timestamped study memos across all media (PROFILE-05 scoped). */
private fun androidx.compose.foundation.lazy.LazyListScope.memosItems(
    memos: List<com.lumenvid.domain.model.StudyMemo>,
    onDelete: (Long) -> Unit
) {
    if (memos.isEmpty()) {
        item { EmptySectionText(stringRes = R.string.empty_memos) }
    }
    items(memos, key = { it.id }) { memo ->
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    AssistChip(
                        onClick = {},
                        label = { Text(formatDuration(memo.timestampMs / 1000L)) }
                    )
                    Text(
                        text = memo.mediaKey,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Text(
                        text = memo.content,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                IconButton(onClick = { onDelete(memo.id) }) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.historyItems(
    history: List<com.lumenvid.domain.model.WatchHistoryItem>,
    onOpenVideo: (com.lumenvid.domain.model.YouTubeVideo) -> Unit,
    onClear: () -> Unit
) {
    if (history.isEmpty()) {
        item { EmptySectionText(stringRes = R.string.empty_history) }
    } else {
        item {
            TextButton(onClick = onClear) {
                Text(stringResource(R.string.clear_history))
            }
        }
    }
    items(history, key = { it.videoId }) { item ->
        LibraryVideoCard(
            title = item.title,
            subtitle = item.channelTitle,
            thumbnailUrl = item.thumbnailUrl,
            durationSeconds = null,
            trailing = null,
            onClick = {
                onOpenVideo(
                    com.lumenvid.domain.model.YouTubeVideo(
                        videoId = item.videoId,
                        title = item.title,
                        channelTitle = item.channelTitle,
                        thumbnailUrl = item.thumbnailUrl
                    )
                )
            }
        )
    }
}

/** Phase 8 polish: empty states get an icon + centered, gentle copy. */
@Composable
private fun EmptySectionText(@androidx.annotation.StringRes stringRes: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(36.dp)
        )
        Text(
            text = stringResource(stringRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
private fun LibraryVideoCard(
    title: String,
    subtitle: String,
    thumbnailUrl: String,
    durationSeconds: Long?,
    trailing: (@Composable () -> Unit)?,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(120.dp)
                    .height(68.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                durationSeconds?.let { seconds ->
                    Text(
                        text = formatDuration(seconds),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            trailing?.invoke()
        }
    }
}

@Composable
private fun NameInputDialog(
    title: String,
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(enabled = value.isNotBlank(), onClick = { onConfirm(value.trim()) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
