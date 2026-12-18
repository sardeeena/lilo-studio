package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.db.PlaylistSummary
import com.example.data.local.db.PlaylistThumbnailRow
import com.example.data.local.db.RepeatMode
import com.example.data.repository.PlaylistMutationResult
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.LiloStudioTopHeader
import com.example.ui.components.PlaylistArtworkCollage
import com.example.ui.components.PlaylistNameDialog
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.formatDuration
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaylistsScreen(
  playlists: List<PlaylistSummary>,
  thumbnailsByPlaylist: Map<Long, List<PlaylistThumbnailRow>>,
  queueCount: Int,
  onLoadThumbnail: suspend (String) -> ImageBitmap?,
  onOpenPlaylist: (Long) -> Unit,
  onOpenQueue: () -> Unit,
  onCreatePlaylist: suspend (String) -> PlaylistMutationResult,
  onRenamePlaylist: suspend (Long, String) -> PlaylistMutationResult,
  onDuplicatePlaylist: (Long) -> Unit,
  onClearPlaylist: (Long) -> Unit,
  onDeletePlaylist: (Long) -> Unit,
  onAddPlaylistToQueue: (Long) -> Unit,
  onPlayPlaylistNext: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showCreateDialog by remember { mutableStateOf(false) }
  var renameTarget by remember { mutableStateOf<PlaylistSummary?>(null) }
  var clearTarget by remember { mutableStateOf<PlaylistSummary?>(null) }
  var deleteTarget by remember { mutableStateOf<PlaylistSummary?>(null) }

  Column(modifier = modifier.fillMaxSize().testTag("screen_playlists")) {
    LiloStudioTopHeader(
      title = "Playlists",
      subtitle = "AIMP3-inspired mixed audio & video playlist studio",
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val isWide = maxWidth >= 660.dp

      if (isWide) {
        LazyVerticalGrid(
          columns = GridCells.Fixed(2),
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          item(span = { GridItemSpan(2) }) {
            PlaylistOverviewActionRow(
              playlistCount = playlists.size,
              queueCount = queueCount,
              onCreateClick = { showCreateDialog = true },
              onOpenQueue = onOpenQueue,
            )
          }
          if (playlists.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
              StudioEmptyState(
                icon = Icons.AutoMirrored.Filled.QueueMusic,
                title = "No Playlists Created Yet",
                description =
                  "Create a mixed audio and video playlist with drag-and-drop ordering, duplicate entry support, and separate queue controls.",
                actionLabel = "Create Playlist",
                actionTestTag = "playlists_empty_create_btn",
                onAction = { showCreateDialog = true },
              )
            }
          } else {
            items(playlists, key = { it.playlist.id }) { summary ->
              PlaylistSummaryCard(
                summary = summary,
                thumbnails = thumbnailsByPlaylist[summary.playlist.id].orEmpty(),
                loadThumbnail = onLoadThumbnail,
                onOpen = { onOpenPlaylist(summary.playlist.id) },
                onAddToQueue = { onAddPlaylistToQueue(summary.playlist.id) },
                onPlayNext = { onPlayPlaylistNext(summary.playlist.id) },
                onRename = { renameTarget = summary },
                onDuplicate = { onDuplicatePlaylist(summary.playlist.id) },
                onClear = { clearTarget = summary },
                onDelete = { deleteTarget = summary },
              )
            }
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          item {
            Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
              PlaylistOverviewActionRow(
                playlistCount = playlists.size,
                queueCount = queueCount,
                onCreateClick = { showCreateDialog = true },
                onOpenQueue = onOpenQueue,
              )
            }
          }

          if (playlists.isEmpty()) {
            item {
              Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
                StudioEmptyState(
                  icon = Icons.AutoMirrored.Filled.QueueMusic,
                  title = "No Playlists Created Yet",
                  description =
                    "Create a mixed audio and video playlist with drag-and-drop ordering, duplicate entry support, and separate queue controls.",
                  actionLabel = "Create Playlist",
                  actionTestTag = "playlists_empty_create_btn",
                  onAction = { showCreateDialog = true },
                )
              }
            }
          } else {
            items(playlists, key = { it.playlist.id }) { summary ->
              Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
                PlaylistSummaryCard(
                  summary = summary,
                  thumbnails = thumbnailsByPlaylist[summary.playlist.id].orEmpty(),
                  loadThumbnail = onLoadThumbnail,
                  onOpen = { onOpenPlaylist(summary.playlist.id) },
                  onAddToQueue = { onAddPlaylistToQueue(summary.playlist.id) },
                  onPlayNext = { onPlayPlaylistNext(summary.playlist.id) },
                  onRename = { renameTarget = summary },
                  onDuplicate = { onDuplicatePlaylist(summary.playlist.id) },
                  onClear = { clearTarget = summary },
                  onDelete = { deleteTarget = summary },
                )
              }
            }
          }
        }
      }
    }
  }

  if (showCreateDialog) {
    PlaylistNameDialog(
      title = "Create Playlist",
      confirmLabel = "Create",
      onDismiss = { showCreateDialog = false },
      onConfirm = { name ->
        val result = onCreatePlaylist(name)
        if (result is PlaylistMutationResult.Success) {
          onOpenPlaylist(result.playlistId)
        }
        result
      },
    )
  }

  renameTarget?.let { target ->
    PlaylistNameDialog(
      title = "Rename Playlist",
      confirmLabel = "Save",
      initialName = target.playlist.name,
      onDismiss = { renameTarget = null },
      onConfirm = { newName -> onRenamePlaylist(target.playlist.id, newName) },
    )
  }

  clearTarget?.let { target ->
    ConfirmActionDialog(
      title = "Clear Playlist Entries",
      message =
        "Remove all ${target.entryCount} entries from \"${target.playlist.name}\"? Original media files in your library will not be touched.",
      confirmLabel = "Clear All",
      onDismiss = { clearTarget = null },
      onConfirm = { onClearPlaylist(target.playlist.id) },
    )
  }

  deleteTarget?.let { target ->
    ConfirmActionDialog(
      title = "Delete Playlist",
      message =
        "Permanently delete \"${target.playlist.name}\"? Your local audio and video files in Library remain safe.",
      confirmLabel = "Delete",
      onDismiss = { deleteTarget = null },
      onConfirm = { onDeletePlaylist(target.playlist.id) },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaylistOverviewActionRow(
  playlistCount: Int,
  queueCount: Int,
  onCreateClick: () -> Unit,
  onOpenQueue: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = "$playlistCount playlist${if (playlistCount == 1) "" else "s"}",
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilledTonalButton(
        onClick = onOpenQueue,
        modifier = Modifier.testTag("playlists_open_queue_btn"),
      ) {
        Icon(
          imageVector = Icons.Filled.Queue,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Queue ($queueCount)")
      }
      Button(
        onClick = onCreateClick,
        modifier = Modifier.testTag("playlists_create_btn"),
      ) {
        Icon(
          imageVector = Icons.Filled.Add,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("New Playlist")
      }
    }
  }
}

@Composable
private fun PlaylistSummaryCard(
  summary: PlaylistSummary,
  thumbnails: List<PlaylistThumbnailRow>,
  loadThumbnail: suspend (String) -> ImageBitmap?,
  onOpen: () -> Unit,
  onAddToQueue: () -> Unit,
  onPlayNext: () -> Unit,
  onRename: () -> Unit,
  onDuplicate: () -> Unit,
  onClear: () -> Unit,
  onDelete: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val updatedText =
    remember(summary.playlist.updatedAt) {
      DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(summary.playlist.updatedAt))
    }

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .testTag("playlist_card_${summary.playlist.id}")
        .clickable(onClick = onOpen),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      PlaylistArtworkCollage(
        thumbnails = thumbnails,
        loadThumbnail = loadThumbnail,
        size = 58.dp,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = summary.playlist.name,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text =
            "${summary.entryCount} entries · ${summary.audioCount} audio · ${summary.videoCount} video",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "${formatDuration(summary.totalDuration)} · Updated $updatedText",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (summary.playlist.shufflePreference) {
            Icon(
              imageVector = Icons.Filled.Shuffle,
              contentDescription = "Shuffle preferred",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(14.dp),
            )
          }
          if (summary.playlist.repeatMode != RepeatMode.OFF) {
            Icon(
              imageVector = Icons.Filled.Repeat,
              contentDescription = summary.playlist.repeatMode.label,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(14.dp),
            )
          }
        }
      }

      Box {
        IconButton(
          onClick = { menuExpanded = true },
          modifier = Modifier.testTag("playlist_menu_btn_${summary.playlist.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.MoreVert,
            contentDescription = "Playlist actions for ${summary.playlist.name}",
          )
        }
        DropdownMenu(
          expanded = menuExpanded,
          onDismissRequest = { menuExpanded = false },
        ) {
          DropdownMenuItem(
            text = { Text("Open Details") },
            onClick = {
              menuExpanded = false
              onOpen()
            },
          )
          DropdownMenuItem(
            text = { Text("Add Playlist to Queue") },
            enabled = summary.entryCount > 0,
            onClick = {
              menuExpanded = false
              onAddToQueue()
            },
          )
          DropdownMenuItem(
            text = { Text("Play Next in Queue") },
            enabled = summary.entryCount > 0,
            onClick = {
              menuExpanded = false
              onPlayNext()
            },
          )
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text("Rename") },
            onClick = {
              menuExpanded = false
              onRename()
            },
          )
          DropdownMenuItem(
            text = { Text("Duplicate") },
            onClick = {
              menuExpanded = false
              onDuplicate()
            },
          )
          DropdownMenuItem(
            text = { Text("Clear Entries") },
            enabled = summary.entryCount > 0,
            onClick = {
              menuExpanded = false
              onClear()
            },
          )
          DropdownMenuItem(
            text = { Text("Delete Playlist", color = MaterialTheme.colorScheme.error) },
            onClick = {
              menuExpanded = false
              onDelete()
            },
          )
        }
      }
    }
  }
}
