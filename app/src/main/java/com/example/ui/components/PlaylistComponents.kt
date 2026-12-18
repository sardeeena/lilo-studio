package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.data.local.db.PlaylistSummary
import com.example.data.local.db.PlaylistThumbnailRow
import com.example.data.repository.PlaylistMutationResult
import com.example.data.repository.PlaylistNamePolicy
import kotlinx.coroutines.launch

@Composable
fun PlaylistArtworkCollage(
  thumbnails: List<PlaylistThumbnailRow>,
  loadThumbnail: suspend (String) -> ImageBitmap?,
  modifier: Modifier = Modifier,
  size: Dp = 56.dp,
) {
  val distinctSlots = remember(thumbnails) { thumbnails.take(4) }
  Surface(
    modifier = modifier.size(size),
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHighest,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    if (distinctSlots.isEmpty()) {
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.linearGradient(
                colors =
                  listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                    MaterialTheme.colorScheme.surfaceContainerHighest,
                  )
              )
            ),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.QueueMusic,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(size * 0.45f),
        )
      }
    } else if (distinctSlots.size == 1) {
      CollageTile(
        row = distinctSlots.first(),
        loadThumbnail = loadThumbnail,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      val padded =
        remember(distinctSlots) {
          List(4) { idx -> distinctSlots[idx % distinctSlots.size] }
        }
      Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
          CollageTile(
            row = padded[0],
            loadThumbnail = loadThumbnail,
            modifier = Modifier.weight(1f).fillMaxSize(),
          )
          CollageTile(
            row = padded[1],
            loadThumbnail = loadThumbnail,
            modifier = Modifier.weight(1f).fillMaxSize(),
          )
        }
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
          CollageTile(
            row = padded[2],
            loadThumbnail = loadThumbnail,
            modifier = Modifier.weight(1f).fillMaxSize(),
          )
          CollageTile(
            row = padded[3],
            loadThumbnail = loadThumbnail,
            modifier = Modifier.weight(1f).fillMaxSize(),
          )
        }
      }
    }
  }
}

@Composable
private fun CollageTile(
  row: PlaylistThumbnailRow,
  loadThumbnail: suspend (String) -> ImageBitmap?,
  modifier: Modifier = Modifier,
) {
  val path = row.thumbnailPath
  val bitmap by
    produceState<ImageBitmap?>(initialValue = null, key1 = path) {
      value = if (!path.isNullOrBlank()) loadThumbnail(path) else null
    }
  val bmp = bitmap
  if (bmp != null) {
    Image(
      bitmap = bmp,
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = modifier,
    )
  } else {
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        modifier.background(
          if (row.mediaType == MediaType.AUDIO) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
          } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
          }
        ),
    ) {
      Icon(
        imageVector =
          if (row.mediaType == MediaType.AUDIO) Icons.Filled.AudioFile else Icons.Outlined.Movie,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
        modifier = Modifier.size(14.dp),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectionActionToolbar(
  selectedCount: Int,
  totalCount: Int,
  onSelectAll: () -> Unit,
  onClearSelection: () -> Unit,
  onAddToPlaylist: (() -> Unit)? = null,
  onAddToQueue: (() -> Unit)? = null,
  onPlayNext: (() -> Unit)? = null,
  onDuplicateSelected: (() -> Unit)? = null,
  onRemoveSelected: (() -> Unit)? = null,
  removeLabel: String = "Remove",
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth().testTag("selection_action_toolbar"),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.primaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
    tonalElevation = 4.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(
            onClick = onClearSelection,
            modifier = Modifier.testTag("selection_clear_btn"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Clear selection",
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
          Text(
            text = "$selectedCount selected",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.testTag("selection_count_text"),
          )
        }
        TextButton(
          onClick = onSelectAll,
          enabled = selectedCount < totalCount,
          modifier = Modifier.testTag("selection_select_all_btn"),
        ) {
          Icon(
            imageVector = Icons.Filled.SelectAll,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("Select All ($totalCount)")
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (onPlayNext != null) {
          FilledTonalButton(
            onClick = onPlayNext,
            modifier = Modifier.testTag("selection_play_next_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Play Next")
          }
        }
        if (onAddToQueue != null) {
          FilledTonalButton(
            onClick = onAddToQueue,
            modifier = Modifier.testTag("selection_add_to_queue_btn"),
          ) {
            Icon(
              imageVector = Icons.Filled.Queue,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add to Queue")
          }
        }
        if (onAddToPlaylist != null) {
          Button(
            onClick = onAddToPlaylist,
            modifier = Modifier.testTag("selection_add_to_playlist_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add to Playlist")
          }
        }
        if (onDuplicateSelected != null) {
          OutlinedButton(
            onClick = onDuplicateSelected,
            modifier = Modifier.testTag("selection_duplicate_btn"),
          ) {
            Text("Duplicate")
          }
        }
        if (onRemoveSelected != null) {
          OutlinedButton(
            onClick = onRemoveSelected,
            colors =
              ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error,
              ),
            modifier = Modifier.testTag("selection_remove_btn"),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteOutline,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(removeLabel)
          }
        }
      }
    }
  }
}

@Composable
fun PlaylistNameDialog(
  title: String,
  confirmLabel: String,
  initialName: String = "",
  onDismiss: () -> Unit,
  onConfirm: suspend (String) -> PlaylistMutationResult,
) {
  var text by remember(initialName) { mutableStateOf(initialName) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var isSubmitting by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()

  AlertDialog(
    onDismissRequest = { if (!isSubmitting) onDismiss() },
    title = { Text(text = title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = text,
          onValueChange = { next ->
            text = next
            errorText = null
          },
          label = { Text("Playlist name") },
          singleLine = true,
          isError = errorText != null,
          supportingText = {
            if (errorText != null) {
              Text(
                text = errorText!!,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("playlist_name_error"),
              )
            } else {
              Text("${PlaylistNamePolicy.normalize(text).length}/${PlaylistNamePolicy.MAX_NAME_LENGTH}")
            }
          },
          modifier = Modifier.fillMaxWidth().testTag("playlist_name_input"),
        )
      }
    },
    confirmButton = {
      Button(
        enabled = !isSubmitting,
        modifier = Modifier.testTag("playlist_name_confirm_btn"),
        onClick = {
          scope.launch {
            isSubmitting = true
            when (val result = onConfirm(text)) {
              is PlaylistMutationResult.Success -> onDismiss()
              is PlaylistMutationResult.ValidationError -> {
                errorText = result.error.message
                isSubmitting = false
              }
            }
          }
        },
      ) {
        Text(confirmLabel)
      }
    },
    dismissButton = {
      TextButton(
        enabled = !isSubmitting,
        onClick = onDismiss,
        modifier = Modifier.testTag("playlist_name_cancel_btn"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun ConfirmActionDialog(
  title: String,
  message: String,
  confirmLabel: String,
  isDestructive: Boolean = true,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(message) },
    confirmButton = {
      Button(
        onClick = {
          onConfirm()
          onDismiss()
        },
        colors =
          if (isDestructive) {
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            )
          } else {
            ButtonDefaults.buttonColors()
          },
        modifier = Modifier.testTag("confirm_dialog_confirm_btn"),
      ) {
        Text(confirmLabel)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("confirm_dialog_cancel_btn"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
  mediaIds: List<Long>,
  playlists: List<PlaylistSummary>,
  thumbnailsByPlaylist: Map<Long, List<PlaylistThumbnailRow>>,
  loadThumbnail: suspend (String) -> ImageBitmap?,
  onDismiss: () -> Unit,
  onSelectExistingPlaylist: (playlistId: Long) -> Unit,
  onCreatePlaylistAndAdd: suspend (name: String, mediaIds: List<Long>) -> PlaylistMutationResult,
  excludePlaylistId: Long? = null,
) {
  var showInlineCreate by remember { mutableStateOf(false) }
  var newName by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }
  val scope = rememberCoroutineScope()

  val availablePlaylists =
    remember(playlists, excludePlaylistId) {
      if (excludePlaylistId == null) playlists
      else playlists.filterNot { it.playlist.id == excludePlaylistId }
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp)
          .testTag("add_to_playlist_sheet"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Add to Playlist",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${mediaIds.size} item${if (mediaIds.size == 1) "" else "s"} selected",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        FilledTonalButton(
          onClick = { showInlineCreate = !showInlineCreate },
          modifier = Modifier.testTag("sheet_new_playlist_toggle_btn"),
        ) {
          Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("New Playlist")
        }
      }

      if (showInlineCreate || availablePlaylists.isEmpty()) {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = newName,
              onValueChange = {
                newName = it
                errorText = null
              },
              label = { Text("Create new playlist") },
              placeholder = { Text("e.g., Late Night Mix") },
              singleLine = true,
              isError = errorText != null,
              supportingText = errorText?.let { err -> { Text(err) } },
              modifier = Modifier.fillMaxWidth().testTag("sheet_new_playlist_input"),
            )
            Button(
              onClick = {
                scope.launch {
                  when (val result = onCreatePlaylistAndAdd(newName, mediaIds)) {
                    is PlaylistMutationResult.Success -> onDismiss()
                    is PlaylistMutationResult.ValidationError -> errorText = result.error.message
                  }
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("sheet_create_and_add_btn"),
            ) {
              Text("Create & Add ${mediaIds.size} Item${if (mediaIds.size == 1) "" else "s"}")
            }
          }
        }
      }

      if (availablePlaylists.isNotEmpty()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(availablePlaylists, key = { it.playlist.id }) { summary ->
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .testTag("sheet_playlist_option_${summary.playlist.id}")
                  .clickable {
                    onSelectExistingPlaylist(summary.playlist.id)
                    onDismiss()
                  },
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                PlaylistArtworkCollage(
                  thumbnails = thumbnailsByPlaylist[summary.playlist.id].orEmpty(),
                  loadThumbnail = loadThumbnail,
                  size = 44.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = summary.playlist.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text =
                      "${summary.entryCount} entries · ${summary.audioCount} audio · ${summary.videoCount} video",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                  contentDescription = "Add to ${summary.playlist.name}",
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }
    }
  }
}

enum class PickerMediaSourceFilter(val label: String) {
  ALL("All"),
  AUDIO("Audio"),
  VIDEO("Video"),
  FAVORITES("Favorites"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PickMediaForPlaylistSheet(
  allMedia: List<MediaItemEntity>,
  favoriteMediaIds: Set<Long>,
  loadThumbnail: suspend (String) -> ImageBitmap?,
  onDismiss: () -> Unit,
  onAddMediaIds: (List<Long>) -> Unit,
  onBrowseFiles: () -> Unit,
  onBrowseFolder: () -> Unit,
) {
  var query by remember { mutableStateOf("") }
  var sourceFilter by remember { mutableStateOf(PickerMediaSourceFilter.ALL) }
  var selectedIds by remember { mutableStateOf<List<Long>>(emptyList()) }
  val selectedSet = remember(selectedIds) { selectedIds.toSet() }

  val matching =
    remember(allMedia, favoriteMediaIds, query, sourceFilter) {
      val q = query.trim()
      allMedia.filter { item ->
        val matchesSource =
          when (sourceFilter) {
            PickerMediaSourceFilter.ALL -> true
            PickerMediaSourceFilter.AUDIO -> item.mediaType == MediaType.AUDIO
            PickerMediaSourceFilter.VIDEO -> item.mediaType == MediaType.VIDEO
            PickerMediaSourceFilter.FAVORITES -> item.id in favoriteMediaIds
          }
        val matchesQuery =
          q.isEmpty() ||
            item.displayName.contains(q, ignoreCase = true) ||
            item.trackTitle?.contains(q, ignoreCase = true) == true ||
            item.artist?.contains(q, ignoreCase = true) == true ||
            item.album?.contains(q, ignoreCase = true) == true
        matchesSource && matchesQuery
      }
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp)
          .testTag("pick_media_for_playlist_sheet"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Add Media to Playlist",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onBrowseFiles,
          modifier = Modifier.testTag("playlist_browse_files_btn"),
        ) {
          Icon(Icons.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Import Files")
        }
        OutlinedButton(
          onClick = onBrowseFolder,
          modifier = Modifier.testTag("playlist_browse_folder_btn"),
        ) {
          Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Import Folder")
        }
      }

      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Filter by title, artist, album, or file") },
        singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
          if (query.isNotEmpty()) {
            IconButton(onClick = { query = "" }) {
              Icon(Icons.Filled.Clear, contentDescription = "Clear filter")
            }
          }
        },
        modifier = Modifier.fillMaxWidth().testTag("picker_search_input"),
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        PickerMediaSourceFilter.entries.forEach { filter ->
          FilterChip(
            selected = sourceFilter == filter,
            onClick = { sourceFilter = filter },
            label = { Text(filter.label) },
            modifier = Modifier.testTag("picker_filter_${filter.name.lowercase()}"),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(
          onClick = {
            selectedIds =
              if (selectedSet.size == matching.size && matching.isNotEmpty()) {
                emptyList()
              } else {
                matching.map { it.id }
              }
          },
          enabled = matching.isNotEmpty(),
          modifier = Modifier.testTag("picker_select_all_matching_btn"),
        ) {
          Text(
            if (selectedSet.size == matching.size && matching.isNotEmpty()) {
              "Clear Matching"
            } else {
              "Select All Matching (${matching.size})"
            }
          )
        }
        Button(
          onClick = {
            onAddMediaIds(selectedIds)
            onDismiss()
          },
          enabled = selectedIds.isNotEmpty(),
          modifier = Modifier.testTag("picker_confirm_add_btn"),
        ) {
          Text("Add Selected (${selectedIds.size})")
        }
      }

      if (matching.isEmpty()) {
        Text(
          text = "No matching local media found. Import folders or files in Library first.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(vertical = 20.dp),
        )
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp),
          contentPadding = PaddingValues(vertical = 4.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(matching, key = { it.id }) { item ->
            val checked = item.id in selectedSet
            val title = item.trackTitle?.takeIf { it.isNotBlank() } ?: item.displayName
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .testTag("picker_media_row_${item.id}")
                  .clickable {
                    selectedIds =
                      if (checked) selectedIds.filterNot { it == item.id } else selectedIds + item.id
                  },
              shape = MaterialTheme.shapes.medium,
              color =
                if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.surface,
              border =
                BorderStroke(
                  width = 1.dp,
                  color =
                    if (checked) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Checkbox(
                  checked = checked,
                  onCheckedChange = null,
                )
                MediaThumbnailBox(
                  thumbnailPath = item.thumbnailPath,
                  mediaType = item.mediaType,
                  loadThumbnail = loadThumbnail,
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
                    text = "${item.mediaType.label} · ${formatDuration(item.duration)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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

@Composable
fun SelectionIndicatorIcon(
  selected: Boolean,
  modifier: Modifier = Modifier,
) {
  Icon(
    imageVector =
      if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
    contentDescription = if (selected) "Selected" else "Not selected",
    tint =
      if (selected) MaterialTheme.colorScheme.primary
      else MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier.size(22.dp),
  )
}
