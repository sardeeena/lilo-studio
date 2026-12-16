package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.local.db.FavoriteWithMedia
import com.example.data.local.db.PlaylistSummary
import com.example.data.local.db.PlaylistThumbnailRow
import com.example.data.repository.PlaylistMutationResult
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.LiloStudioTopHeader
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.SelectionActionToolbar
import com.example.ui.components.SelectionIndicatorIcon
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.formatDuration

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun FavoritesScreen(
  favorites: List<FavoriteWithMedia>,
  playlists: List<PlaylistSummary>,
  thumbnailsByPlaylist: Map<Long, List<PlaylistThumbnailRow>>,
  onLoadThumbnail: suspend (String) -> ImageBitmap?,
  onToggleFavorite: (Long) -> Unit,
  onAppendMediaToPlaylist: (Long, List<Long>) -> Unit,
  onCreatePlaylistAndAdd: suspend (String, List<Long>) -> PlaylistMutationResult,
  onAddToQueue: (List<Long>) -> Unit,
  onPlayMediaNow: (Long) -> Unit,
  onPlayNext: (List<Long>) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedMediaIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
  var addToPlaylistMediaIds by remember { mutableStateOf<List<Long>?>(null) }

  LaunchedEffect(favorites) {
    val valid = favorites.mapTo(HashSet()) { it.media.id }
    val pruned = selectedMediaIds.intersect(valid)
    if (pruned != selectedMediaIds) {
      selectedMediaIds = pruned
    }
  }

  BackHandler(enabled = selectedMediaIds.isNotEmpty()) {
    selectedMediaIds = emptySet()
  }

  val isSelectionMode = selectedMediaIds.isNotEmpty()

  Column(modifier = modifier.fillMaxSize().testTag("screen_favorites")) {
    LiloStudioTopHeader(
      title = "Favorites",
      subtitle = "Quick-access starred local audio & video",
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      if (favorites.isNotEmpty() && !isSelectionMode) {
        item {
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilledTonalButton(
                onClick = { addToPlaylistMediaIds = favorites.map { it.media.id } },
                modifier = Modifier.testTag("favorites_add_all_playlist_btn"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add All (${favorites.size}) to Playlist")
              }
              OutlinedButton(
                onClick = { onAddToQueue(favorites.map { it.media.id }) },
                modifier = Modifier.testTag("favorites_add_all_queue_btn"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Queue,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Queue All")
              }
            }
          }
        }
      }

      if (isSelectionMode) {
        item {
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            val selectedOrdered =
              favorites.filter { it.media.id in selectedMediaIds }.map { it.media.id }
            SelectionActionToolbar(
              selectedCount = selectedMediaIds.size,
              totalCount = favorites.size,
              onSelectAll = {
                selectedMediaIds = favorites.mapTo(HashSet()) { it.media.id }
              },
              onClearSelection = { selectedMediaIds = emptySet() },
              onPlayNext = {
                onPlayNext(selectedOrdered)
                selectedMediaIds = emptySet()
              },
              onAddToQueue = {
                onAddToQueue(selectedOrdered)
                selectedMediaIds = emptySet()
              },
              onAddToPlaylist = {
                addToPlaylistMediaIds = selectedOrdered
              },
            )
          }
        }
      }

      if (favorites.isEmpty()) {
        item {
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            StudioEmptyState(
              icon = Icons.Filled.Favorite,
              title = "No Favorites Marked Yet",
              description =
                "Mark any audio or video item as a favorite from your library to add favorites directly to playlists or your queue.",
            )
          }
        }
      } else {
        items(favorites, key = { it.media.id }) { fav ->
          val mediaId = fav.media.id
          val isSelected = mediaId in selectedMediaIds
          var menuExpanded by remember { mutableStateOf(false) }
          val title = fav.media.trackTitle?.takeIf { it.isNotBlank() } ?: fav.media.displayName

          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .testTag("favorite_row_$mediaId")
                  .combinedClickable(
                    onClick = {
                      if (isSelectionMode) {
                        selectedMediaIds =
                          if (isSelected) selectedMediaIds - mediaId else selectedMediaIds + mediaId
                      } else {
                        onPlayMediaNow(mediaId)
                      }
                    },
                    onLongClick = {
                      selectedMediaIds =
                        if (isSelected) selectedMediaIds - mediaId else selectedMediaIds + mediaId
                    },
                  ),
              shape = MaterialTheme.shapes.medium,
              color =
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.surfaceContainer,
              border =
                BorderStroke(
                  width = if (isSelected) 2.dp else 1.dp,
                  color =
                    if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                if (isSelectionMode) {
                  SelectionIndicatorIcon(selected = isSelected)
                }
                MediaThumbnailBox(
                  thumbnailPath = fav.media.thumbnailPath,
                  mediaType = fav.media.mediaType,
                  loadThumbnail = onLoadThumbnail,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${fav.media.mediaType.label} · ${formatDuration(fav.media.duration)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Box {
                  IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Favorite options")
                  }
                  DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                  ) {
                    DropdownMenuItem(
                      text = { Text("Add to Playlist") },
                      onClick = {
                        menuExpanded = false
                        addToPlaylistMediaIds = listOf(mediaId)
                      },
                    )
                    DropdownMenuItem(
                      text = { Text("Add to Queue") },
                      onClick = {
                        menuExpanded = false
                        onAddToQueue(listOf(mediaId))
                      },
                    )
                    DropdownMenuItem(
                      text = { Text("Play Next in Queue") },
                      onClick = {
                        menuExpanded = false
                        onPlayNext(listOf(mediaId))
                      },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                      text = { Text("Remove from Favorites", color = MaterialTheme.colorScheme.error) },
                      onClick = {
                        menuExpanded = false
                        onToggleFavorite(mediaId)
                      },
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  addToPlaylistMediaIds?.let { mediaIds ->
    AddToPlaylistSheet(
      mediaIds = mediaIds,
      playlists = playlists,
      thumbnailsByPlaylist = thumbnailsByPlaylist,
      loadThumbnail = onLoadThumbnail,
      onDismiss = { addToPlaylistMediaIds = null },
      onSelectExistingPlaylist = { playlistId ->
        onAppendMediaToPlaylist(playlistId, mediaIds)
        selectedMediaIds = emptySet()
      },
      onCreatePlaylistAndAdd = { name, ids ->
        val res = onCreatePlaylistAndAdd(name, ids)
        if (res is PlaylistMutationResult.Success) {
          selectedMediaIds = emptySet()
        }
        res
      },
    )
  }
}
