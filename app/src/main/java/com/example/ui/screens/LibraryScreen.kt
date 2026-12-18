package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.absoluteValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.db.LibraryMediaFilter
import com.example.data.local.db.LibrarySortOption
import com.example.data.local.db.MediaAvailability
import com.example.data.local.db.MediaFolderEntity
import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.data.media.ScanProgress
import com.example.data.repository.PlaylistMutationResult
import com.example.ui.MainUiState
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.LiloStudioTopHeader
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.SelectionActionToolbar
import com.example.ui.components.SelectionIndicatorIcon
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.formatDuration
import com.example.ui.components.formatFileSize
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
  uiState: MainUiState,
  onFilterSelected: (LibraryMediaFilter) -> Unit,
  onFolderFilterSelected: (String?) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSortSelected: (LibrarySortOption) -> Unit,
  onImportFolder: (Uri) -> Unit,
  onImportDocuments: (List<Uri>) -> Unit,
  onRescan: () -> Unit,
  onCancelScan: () -> Unit,
  onRemoveFolder: (Long) -> Unit,
  onToggleFavorite: (Long) -> Unit,
  onLoadThumbnail: suspend (String) -> ImageBitmap?,
  onAppendMediaToPlaylist: (playlistId: Long, mediaIds: List<Long>) -> Unit,
  onCreatePlaylistAndAdd: suspend (name: String, mediaIds: List<Long>) -> PlaylistMutationResult,
  onAddToQueue: (mediaIds: List<Long>) -> Unit,
  onPlayMediaNow: (mediaId: Long) -> Unit,
  onReorderFolderMedia: (folderId: Long, orderedMediaIds: List<Long>) -> Unit,
  onPlayNext: (mediaIds: List<Long>) -> Unit,
  onOpenQueue: () -> Unit,
  onClearLibrary: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val folderPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        onImportFolder(uri)
      }
    }

  val importFilesLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      if (uris.isNotEmpty()) onImportDocuments(uris)
    }

  val reconnectDocumentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) onImportDocuments(listOf(uri))
    }

  var inspectedItem by remember { mutableStateOf<MediaItemEntity?>(null) }
  var openedFolder by remember { mutableStateOf<MediaFolderEntity?>(null) }
  var selectedMediaIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
  var addToPlaylistMediaIds by remember { mutableStateOf<List<Long>?>(null) }
  var confirmClearLibrary by remember { mutableStateOf(false) }

  LaunchedEffect(uiState.mediaItems) {
    val validIds = uiState.mediaItems.mapTo(HashSet()) { it.id }
    val pruned = selectedMediaIds.intersect(validIds)
    if (pruned != selectedMediaIds) {
      selectedMediaIds = pruned
    }
  }

  BackHandler(enabled = selectedMediaIds.isNotEmpty()) {
    selectedMediaIds = emptySet()
  }

  val isSelectionMode = selectedMediaIds.isNotEmpty()

  Column(modifier = modifier.fillMaxSize().testTag("screen_library")) {
    LiloStudioTopHeader(
      title = "Library",
      subtitle =
        "${uiState.mediaItems.size} items (${uiState.audioCount} audio · ${uiState.videoCount} video)",
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      item {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = { folderPickerLauncher.launch(null) },
              enabled = !uiState.scanProgress.isScanning,
              modifier = Modifier.testTag("library_add_folder_btn"),
            ) {
              Icon(
                imageVector = Icons.Filled.CreateNewFolder,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.size(6.dp))
              Text("Browse Folder")
            }
            OutlinedButton(
              onClick = { importFilesLauncher.launch(arrayOf("audio/*", "video/*")) },
              enabled = !uiState.scanProgress.isScanning,
              modifier = Modifier.testTag("library_add_files_btn"),
            ) {
              Icon(Icons.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.size(6.dp))
              Text("Browse Files")
            }
            if (uiState.folders.isNotEmpty() || uiState.mediaItems.isNotEmpty()) {
              OutlinedButton(
                onClick = onRescan,
                enabled = !uiState.scanProgress.isScanning,
                modifier = Modifier.testTag("library_rescan_btn"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Refresh,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("Rescan")
              }
            }
            if (uiState.mediaItems.isNotEmpty() || uiState.folders.isNotEmpty()) {
              OutlinedButton(
                onClick = { confirmClearLibrary = true },
                modifier = Modifier.testTag("library_clear_index_btn"),
              ) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Clear Library")
              }
            }
            OutlinedButton(
              onClick = onOpenQueue,
              modifier = Modifier.testTag("library_open_queue_btn"),
            ) {
              Icon(
                imageVector = Icons.Filled.Queue,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.size(6.dp))
              Text("Queue (${uiState.queue.size})")
            }
          }
        }
      }

      if (uiState.scanProgress.isScanning || uiState.scanProgress.errorMessage != null) {
        item {
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            ScanProgressCard(
              progress = uiState.scanProgress,
              onCancel = onCancelScan,
            )
          }
        }
      }

      if (uiState.folders.isNotEmpty()) {
        item {
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            SavedFoldersCard(
              folders = uiState.folders,
              isScanning = uiState.scanProgress.isScanning,
              onReconnectFolder = { folderPickerLauncher.launch(null) },
              onRemoveFolder = onRemoveFolder,
              onOpenFolder = { openedFolder = it },
            )
          }
        }
      }

      item {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          OutlinedTextField(
            value = uiState.libraryQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier.fillMaxWidth().testTag("library_search_input"),
            placeholder = { Text("Search title, filename, artist, or album") },
            singleLine = true,
            leadingIcon = {
              Icon(imageVector = Icons.Filled.Search, contentDescription = "Search media")
            },
            trailingIcon = {
              if (uiState.libraryQuery.isNotEmpty()) {
                IconButton(
                  onClick = { onSearchQueryChange("") },
                  modifier = Modifier.testTag("library_search_clear_btn"),
                ) {
                  Icon(imageVector = Icons.Filled.Clear, contentDescription = "Clear search")
                }
              }
            },
          )
        }
      }

      item {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              LibraryMediaFilter.entries.forEach { filter ->
                val count =
                  when (filter) {
                    LibraryMediaFilter.ALL -> uiState.mediaItems.size
                    LibraryMediaFilter.AUDIO -> uiState.audioCount
                    LibraryMediaFilter.VIDEO -> uiState.videoCount
                  }
                FilterChip(
                  selected = uiState.libraryFilter == filter,
                  onClick = { onFilterSelected(filter) },
                  modifier = Modifier.testTag("library_filter_${filter.name.lowercase()}"),
                  label = { Text("${filter.label} ($count)") },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                      selectedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                )
              }
            }

            if (uiState.folders.isNotEmpty()) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                FilterChip(
                  selected = uiState.libraryFolderFilter == null,
                  onClick = { onFolderFilterSelected(null) },
                  modifier = Modifier.testTag("library_folder_filter_all"),
                  label = { Text("All folders") },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                  ),
                )
                uiState.folders.forEach { folder ->
                  val count = uiState.mediaItems.count { it.sourceTreeUri == folder.treeUri }
                  FilterChip(
                    selected = uiState.libraryFolderFilter == folder.treeUri,
                    onClick = { onFolderFilterSelected(folder.treeUri) },
                    modifier = Modifier.testTag("library_folder_filter_${folder.id}"),
                    label = { Text("${folder.displayName} ($count)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = FilterChipDefaults.filterChipColors(
                      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                      selectedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                  )
                }
              }
            }

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              LibrarySortOption.entries.forEach { sortOption ->
                val selected = uiState.librarySort == sortOption
                FilterChip(
                  selected = selected,
                  onClick = { onSortSelected(sortOption) },
                  modifier = Modifier.testTag("library_sort_${sortOption.name.lowercase()}"),
                  label = { Text(sortOption.label) },
                  trailingIcon =
                    if (selected) {
                      {
                        Icon(
                          imageVector =
                            if (uiState.sortAscending) Icons.Filled.ArrowUpward
                            else Icons.Filled.ArrowDownward,
                          contentDescription =
                            if (uiState.sortAscending) "Ascending" else "Descending",
                          modifier = Modifier.size(16.dp),
                        )
                      }
                    } else null,
                )
              }
            }
          }
        }
      }

      if (uiState.filteredMediaItems.isNotEmpty() && !isSelectionMode) {
        item {
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              FilledTonalButton(
                onClick = {
                  addToPlaylistMediaIds = uiState.filteredMediaItems.map { it.id }
                },
                modifier = Modifier.testTag("library_add_all_matching_playlist_btn"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add All (${uiState.filteredMediaItems.size}) to Playlist")
              }
              OutlinedButton(
                onClick = { onAddToQueue(uiState.filteredMediaItems.map { it.id }) },
                modifier = Modifier.testTag("library_add_all_matching_queue_btn"),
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
              uiState.filteredMediaItems.filter { it.id in selectedMediaIds }.map { it.id }
            SelectionActionToolbar(
              selectedCount = selectedMediaIds.size,
              totalCount = uiState.filteredMediaItems.size,
              onSelectAll = {
                selectedMediaIds = uiState.filteredMediaItems.mapTo(HashSet()) { it.id }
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

      if (uiState.isLibraryLoading) {
        item {
          Box(
            modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth().padding(32.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
          }
        }
      } else if (uiState.filteredMediaItems.isEmpty()) {
        item {
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            val isQueryActive = uiState.libraryQuery.isNotBlank()
            val emptyTitle =
              when {
                isQueryActive -> "No Matching Media Found"
                uiState.libraryFolderFilter != null -> "No Media in This Folder"
                uiState.libraryFilter == LibraryMediaFilter.ALL -> "No Local Media Indexed Yet"
                uiState.libraryFilter == LibraryMediaFilter.AUDIO -> "No Audio Files Indexed Yet"
                else -> "No Video Files Indexed Yet"
              }
            val emptyDesc =
              if (isQueryActive) {
                "No items match \"${uiState.libraryQuery}\". Try clearing the search filter."
              } else if (uiState.libraryFolderFilter != null) {
                "This imported folder currently has no indexed media files."
              } else {
                "Select local folders or individual audio and video files using Android's Storage Access Framework. Original files stay untouched in their folders."
              }
            StudioEmptyState(
              icon = Icons.Filled.FolderOpen,
              title = emptyTitle,
              description = emptyDesc,
              actionLabel = if (isQueryActive) "Clear Search" else "Select Media Folder",
              actionTestTag = "library_empty_action_btn",
              onAction = {
                if (isQueryActive) {
                  onSearchQueryChange("")
                } else {
                  folderPickerLauncher.launch(null)
                }
              },
            )
          }
        }
      } else {
        items(uiState.filteredMediaItems, key = { it.id }) { item ->
          val isSelected = item.id in selectedMediaIds
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            MediaLibraryRow(
              item = item,
              isFavorite = uiState.favoriteMediaIds.contains(item.id),
              isSelected = isSelected,
              isSelectionMode = isSelectionMode,
              onToggleFavorite = { onToggleFavorite(item.id) },
              onLoadThumbnail = onLoadThumbnail,
              onTap = {
                if (isSelectionMode) {
                  selectedMediaIds =
                    if (isSelected) selectedMediaIds - item.id else selectedMediaIds + item.id
                } else {
                  onPlayMediaNow(item.id)
                }
              },
              onLongPress = {
                selectedMediaIds =
                  if (isSelected) selectedMediaIds - item.id else selectedMediaIds + item.id
              },
              onAddToPlaylist = { addToPlaylistMediaIds = listOf(item.id) },
              onAddToQueue = { onAddToQueue(listOf(item.id)) },
              onPlayNext = { onPlayNext(listOf(item.id)) },
            )
          }
        }
      }
    }
  }

  if (confirmClearLibrary) {
    AlertDialog(
      onDismissRequest = { confirmClearLibrary = false },
      title = { Text("Clear Lilo Studio library?") },
      text = { Text("This removes the indexed media list and saved folder references from Lilo Studio. It does NOT delete music or videos from your tablet. You can browse storage again afterwards.") },
      confirmButton = {
        TextButton(onClick = {
          confirmClearLibrary = false
          selectedMediaIds = emptySet()
          onClearLibrary()
        }) { Text("Clear library") }
      },
      dismissButton = {
        TextButton(onClick = { confirmClearLibrary = false }) { Text("Cancel") }
      },
    )
  }

  openedFolder?.let { folder ->
    val folderItems = uiState.mediaItems.filter { it.sourceTreeUri == folder.treeUri }
    FolderContentsSheet(
      folder = folder,
      mediaItems = folderItems,
      onDismiss = { openedFolder = null },
      onPlay = { mediaId ->
        openedFolder = null
        onPlayMediaNow(mediaId)
      },
      onAddToPlaylist = { mediaIds ->
        openedFolder = null
        addToPlaylistMediaIds = mediaIds
      },
      onReorder = { orderedIds -> onReorderFolderMedia(folder.id, orderedIds) },
    )
  }

  val activeInspection = inspectedItem
  if (activeInspection != null) {
    ModalBottomSheet(
      onDismissRequest = { inspectedItem = null },
      containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
      MediaMetadataSheet(
        item = activeInspection,
        isFavorite = uiState.favoriteMediaIds.contains(activeInspection.id),
        onToggleFavorite = { onToggleFavorite(activeInspection.id) },
        onAddToPlaylist = {
          inspectedItem = null
          addToPlaylistMediaIds = listOf(activeInspection.id)
        },
        onAddToQueue = {
          inspectedItem = null
          onAddToQueue(listOf(activeInspection.id))
        },
        onPlayNext = {
          inspectedItem = null
          onPlayNext(listOf(activeInspection.id))
        },
        onReconnectDocument = {
          inspectedItem = null
          reconnectDocumentLauncher.launch(arrayOf("audio/*", "video/*"))
        },
        onReconnectFolder = {
          inspectedItem = null
          folderPickerLauncher.launch(null)
        },
      )
    }
  }

  addToPlaylistMediaIds?.let { mediaIds ->
    AddToPlaylistSheet(
      mediaIds = mediaIds,
      playlists = uiState.playlists,
      thumbnailsByPlaylist = uiState.playlistThumbnails,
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

@Composable
private fun ScanProgressCard(
  progress: ScanProgress,
  onCancel: () -> Unit,
) {
  val hasError = progress.errorMessage != null
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("library_scan_progress_card"),
    shape = MaterialTheme.shapes.medium,
    color =
      if (hasError && !progress.isScanning) {
        MaterialTheme.colorScheme.errorContainer
      } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
      },
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (hasError && !progress.isScanning) {
            MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
          } else {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
          },
      ),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          if (hasError && !progress.isScanning) {
            Icon(
              imageVector = Icons.Filled.ErrorOutline,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(18.dp),
            )
          }
          Text(
            text =
              if (progress.isScanning) {
                "Scanning ${progress.currentFolderName ?: "Media"}..."
              } else {
                progress.errorMessage ?: "Scan Complete"
              },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (progress.isScanning) {
          TextButton(
            onClick = onCancel,
            modifier = Modifier.testTag("library_cancel_scan_btn"),
          ) {
            Text("Cancel")
          }
        }
      }
      if (progress.isScanning) {
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
          modifier = Modifier.fillMaxWidth(),
          color = MaterialTheme.colorScheme.primary,
        )
        progress.currentItemName?.let { currentName ->
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = currentName,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text =
          "Found ${progress.discoveredCount} · Imported ${progress.importedCount} · Updated ${progress.updatedCount} · Skipped ${progress.skippedCount} · Failed ${progress.failedCount}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SavedFoldersCard(
  folders: List<MediaFolderEntity>,
  isScanning: Boolean,
  onReconnectFolder: () -> Unit,
  onRemoveFolder: (Long) -> Unit,
  onOpenFolder: (MediaFolderEntity) -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("library_folders_card"),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(width = 1.dp, color = MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
      Text(
        text = "INDEXED FOLDERS (${folders.size})",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
      )
      Spacer(modifier = Modifier.height(8.dp))
      folders.forEachIndexed { index, folder ->
        if (index > 0) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).combinedClickable(onClick = { onOpenFolder(folder) }, onLongClick = { onOpenFolder(folder) }),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector =
              if (folder.status == MediaAvailability.AVAILABLE) Icons.Filled.Folder
              else Icons.Filled.WarningAmber,
            contentDescription = null,
            tint =
              if (folder.status == MediaAvailability.AVAILABLE) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = folder.displayName,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${folder.itemCount} items · ${folder.status.label}",
              style = MaterialTheme.typography.labelSmall,
              color =
                if (folder.status == MediaAvailability.AVAILABLE) {
                  MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                  MaterialTheme.colorScheme.error
                },
            )
          }
          if (folder.status != MediaAvailability.AVAILABLE) {
            TextButton(
              onClick = onReconnectFolder,
              enabled = !isScanning,
            ) {
              Text("Reconnect")
            }
          }
          IconButton(
            onClick = { onRemoveFolder(folder.id) },
            enabled = !isScanning,
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteOutline,
              contentDescription = "Remove folder reference",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun FolderContentsSheet(
  folder: MediaFolderEntity,
  mediaItems: List<MediaItemEntity>,
  onDismiss: () -> Unit,
  onPlay: (Long) -> Unit,
  onAddToPlaylist: (List<Long>) -> Unit,
  onReorder: (List<Long>) -> Unit,
) {
  var currentPath by remember(folder.id) { mutableStateOf("") }
  var sortMode by remember(folder.id) { mutableStateOf("MANUAL") }
  var folderSearch by remember(folder.id) { mutableStateOf("") }
  var folderMediaType by remember(folder.id) { mutableStateOf("ALL") }
  val prefix = if (currentPath.isBlank()) "" else "$currentPath/"
  val childFolders = remember(mediaItems, currentPath) {
    mediaItems.mapNotNull { item ->
      val path = item.folderPath
      if (!path.startsWith(prefix) || path == currentPath) null
      else path.removePrefix(prefix).substringBefore('/').takeIf { it.isNotBlank() }
    }.distinct().sortedBy { it.lowercase() }
  }
  val currentItems = remember(mediaItems, currentPath, folderSearch, folderMediaType) {
    mediaItems.filter { item ->
      item.folderPath == currentPath &&
        (folderMediaType == "ALL" ||
          (folderMediaType == "AUDIO" && item.mediaType == MediaType.AUDIO) ||
          (folderMediaType == "VIDEO" && item.mediaType == MediaType.VIDEO)) &&
        (folderSearch.isBlank() ||
          item.displayName.contains(folderSearch, ignoreCase = true) ||
          item.trackTitle?.contains(folderSearch, ignoreCase = true) == true ||
          item.artist?.contains(folderSearch, ignoreCase = true) == true ||
          item.album?.contains(folderSearch, ignoreCase = true) == true)
    }
  }
  var manualOrderIds by remember(folder.id, currentPath, currentItems) {
    mutableStateOf(currentItems.sortedBy { it.folderOrder }.map { it.id })
  }
  val orderedItems = when (sortMode) {
    "NAME" -> currentItems.sortedBy { it.displayName.lowercase() }
    "RECENT" -> currentItems.sortedByDescending { it.dateAdded }
    else -> {
      val byId = currentItems.associateBy { it.id }
      manualOrderIds.mapNotNull { byId[it] } + currentItems.filter { it.id !in manualOrderIds }
    }
  }
  BackHandler(enabled = currentPath.isNotBlank()) {
    currentPath = currentPath.substringBeforeLast('/', "")
  }
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
      Text(folder.displayName, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
      Text(if (currentPath.isBlank()) "Root folder" else currentPath, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      if (currentPath.isNotBlank()) {
        TextButton(onClick = { currentPath = currentPath.substringBeforeLast('/', "") }) { Text("← Parent folder") }
      }
      Text(currentItems.size.toString() + " matching media items · " + childFolders.size.toString() + " subfolders", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      OutlinedTextField(
        value = folderSearch,
        onValueChange = { folderSearch = it },
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        placeholder = { Text("Search this folder") },
        singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search this folder") },
        trailingIcon = {
          if (folderSearch.isNotBlank()) {
            IconButton(onClick = { folderSearch = "" }) {
              Icon(Icons.Filled.Clear, contentDescription = "Clear folder search")
            }
          }
        },
      )
      Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("ALL" to "All", "AUDIO" to "Music", "VIDEO" to "Music videos").forEach { (type, label) ->
          FilterChip(
            selected = folderMediaType == type,
            onClick = { folderMediaType = type },
            label = { Text(label) },
          )
        }
      }
      Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = sortMode == "MANUAL", onClick = { sortMode = "MANUAL" }, label = { Text("Manual order") })
        FilterChip(selected = sortMode == "NAME", onClick = { sortMode = "NAME" }, label = { Text("Name") })
        FilterChip(selected = sortMode == "RECENT", onClick = { sortMode = "RECENT" }, label = { Text("Recently added") })
      }
      LazyColumn(modifier = Modifier.fillMaxWidth().height(420.dp)) {
        items(childFolders, key = { "folder:$it" }) { child ->
          val targetPath = if (currentPath.isBlank()) child else "$currentPath/$child"
          Row(
            modifier = Modifier.fillMaxWidth().combinedClickable(onClick = { currentPath = targetPath }, onLongClick = { currentPath = targetPath }).padding(vertical = 12.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Filled.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(child, modifier = Modifier.weight(1f).padding(start = 12.dp), color = MaterialTheme.colorScheme.onSurface)
            TextButton(onClick = { currentPath = targetPath }) { Text("Open") }
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        items(orderedItems, key = { it.id }) { item ->
          val itemIndex = orderedItems.indexOfFirst { it.id == item.id }
          Row(
            modifier = Modifier.fillMaxWidth()
              .pointerInput(item.id, orderedItems, sortMode, manualOrderIds) {
                if (sortMode == "MANUAL") {
                  var dragDistance = 0f
                  detectDragGesturesAfterLongPress(
                    onDragEnd = { dragDistance = 0f },
                    onDragCancel = { dragDistance = 0f },
                  ) { change, dragAmount ->
                    change.consume()
                    dragDistance += dragAmount.y
                    val threshold = 44.dp.toPx()
                    if (dragDistance.absoluteValue >= threshold && itemIndex in manualOrderIds.indices) {
                      val direction = if (dragDistance > 0f) 1 else -1
                      val target = (itemIndex + direction).coerceIn(0, manualOrderIds.lastIndex)
                      if (target != itemIndex) {
                        val next = manualOrderIds.toMutableList()
                        val moved = next.removeAt(itemIndex)
                        next.add(target, moved)
                        manualOrderIds = next
                        onReorder(next)
                      }
                      dragDistance = 0f
                    }
                  }
                }
              }
              .combinedClickable(onClick = { onPlay(item.id) }, onLongClick = {})
              .padding(vertical = 10.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(if (item.mediaType == MediaType.VIDEO) Icons.Filled.FolderOpen else Icons.Filled.NoteAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
              Text(item.trackTitle?.takeIf { it.isNotBlank() } ?: item.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
              Text(item.mediaType.label + " · " + formatDuration(item.duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (sortMode == "MANUAL") {
              TextButton(
                onClick = {
                  val next = manualOrderIds.toMutableList()
                  if (itemIndex > 0) {
                    val moved = next.removeAt(itemIndex)
                    next.add(itemIndex - 1, moved)
                    manualOrderIds = next
                    onReorder(next)
                  }
                },
                enabled = itemIndex > 0,
              ) { Text("↑") }
              TextButton(
                onClick = {
                  val next = manualOrderIds.toMutableList()
                  if (itemIndex < next.lastIndex) {
                    val moved = next.removeAt(itemIndex)
                    next.add(itemIndex + 1, moved)
                    manualOrderIds = next
                    onReorder(next)
                  }
                },
                enabled = itemIndex < orderedItems.lastIndex,
              ) { Text("↓") }
            }
            TextButton(onClick = { onPlay(item.id) }, enabled = item.availabilityStatus == MediaAvailability.AVAILABLE) { Text("Play") }
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (childFolders.isEmpty() && orderedItems.isEmpty()) {
          item { Text("No indexed media found in this folder.", modifier = Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
      }
      Spacer(Modifier.height(20.dp))
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaLibraryRow(
  item: MediaItemEntity,
  isFavorite: Boolean,
  isSelected: Boolean,
  isSelectionMode: Boolean,
  onToggleFavorite: () -> Unit,
  onLoadThumbnail: suspend (String) -> ImageBitmap?,
  onTap: () -> Unit,
  onLongPress: () -> Unit,
  onAddToPlaylist: () -> Unit,
  onAddToQueue: () -> Unit,
  onPlayNext: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val title = item.trackTitle?.takeIf { it.isNotBlank() } ?: item.displayName
  val subtitle =
    if (item.mediaType == MediaType.AUDIO) {
      val artistPart = item.artist?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
      val locationPart = item.folderPath.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
      "Audio · ${formatDuration(item.duration)} · $artistPart$locationPart"
    } else {
      val resolutionPart =
        if (item.width > 0 && item.height > 0) " · ${item.width}x${item.height}" else ""
      val locationPart = item.folderPath.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
      "Video · ${formatDuration(item.duration)}$resolutionPart · ${formatFileSize(item.size)}$locationPart"
    }

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .testTag("library_media_row_${item.id}")
        .combinedClickable(
          onClick = onTap,
          onLongClick = onLongPress,
        ),
    shape = MaterialTheme.shapes.medium,
    color =
      if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
      else MaterialTheme.colorScheme.surfaceContainer,
    border =
      BorderStroke(
        width = if (isSelected) 2.dp else 1.dp,
        color =
          when {
            isSelected -> MaterialTheme.colorScheme.primary
            item.availabilityStatus != MediaAvailability.AVAILABLE ->
              MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
            else -> MaterialTheme.colorScheme.outlineVariant
          },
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
        thumbnailPath = item.thumbnailPath,
        mediaType = item.mediaType,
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
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (item.availabilityStatus != MediaAvailability.AVAILABLE) {
          Spacer(modifier = Modifier.height(4.dp))
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.errorContainer,
          ) {
            Text(
              text = item.availabilityStatus.label,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }
      IconButton(
        onClick = onToggleFavorite,
        modifier = Modifier.testTag("library_favorite_btn_${item.id}"),
      ) {
        Icon(
          imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
          contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
          tint =
            if (isFavorite) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Box {
        IconButton(
          onClick = { menuExpanded = true },
          modifier = Modifier.testTag("library_media_menu_${item.id}"),
        ) {
          Icon(Icons.Filled.MoreVert, contentDescription = "More actions for $title")
        }
        DropdownMenu(
          expanded = menuExpanded,
          onDismissRequest = { menuExpanded = false },
        ) {
          DropdownMenuItem(
            text = { Text("Add to Playlist") },
            onClick = {
              menuExpanded = false
              onAddToPlaylist()
            },
          )
          DropdownMenuItem(
            text = { Text("Add to Queue") },
            onClick = {
              menuExpanded = false
              onAddToQueue()
            },
          )
          DropdownMenuItem(
            text = { Text("Play Next in Queue") },
            onClick = {
              menuExpanded = false
              onPlayNext()
            },
          )
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text("Select") },
            onClick = {
              menuExpanded = false
              onLongPress()
            },
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaMetadataSheet(
  item: MediaItemEntity,
  isFavorite: Boolean,
  onToggleFavorite: () -> Unit,
  onAddToPlaylist: () -> Unit,
  onAddToQueue: () -> Unit,
  onPlayNext: () -> Unit,
  onReconnectDocument: () -> Unit,
  onReconnectFolder: () -> Unit,
) {
  val dateStr = remember(item.dateAdded) {
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
      .format(Date(item.dateAdded))
  }

  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = item.trackTitle?.takeIf { it.isNotBlank() } ?: item.displayName,
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
      text = "${item.mediaType.label} · ${item.availabilityStatus.label}",
      style = MaterialTheme.typography.labelMedium,
      color =
        if (item.availabilityStatus == MediaAvailability.AVAILABLE) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.error,
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    MetadataRow("File Name", item.displayName)
    MetadataRow("Duration", formatDuration(item.duration))
    MetadataRow("Size", formatFileSize(item.size))
    MetadataRow("MIME Type", item.mimeType ?: "Unknown")
    if (item.mediaType == MediaType.VIDEO) {
      MetadataRow(
        "Resolution",
        if (item.width > 0 && item.height > 0) "${item.width} × ${item.height}" else "Unknown",
      )
    } else {
      MetadataRow("Artist", item.artist ?: "Unknown")
      MetadataRow("Album", item.album ?: "Unknown")
    }
    MetadataRow("Date Added", dateStr)

    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(onClick = onAddToPlaylist) {
        Text("Add to Playlist")
      }
      FilledTonalButton(onClick = onAddToQueue) {
        Text("Add to Queue")
      }
      OutlinedButton(onClick = onPlayNext) {
        Text("Play Next")
      }
      FilledTonalButton(onClick = onToggleFavorite) {
        Icon(
          imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.size(6.dp))
        Text(if (isFavorite) "Favorited" else "Favorite")
      }
      if (item.availabilityStatus == MediaAvailability.PERMISSION_REVOKED ||
        item.availabilityStatus == MediaAvailability.MISSING
      ) {
        Button(
          onClick =
            if (item.sourceTreeUri != null) onReconnectFolder else onReconnectDocument,
        ) {
          Text("Reconnect")
        }
      }
    }
    Spacer(modifier = Modifier.height(16.dp))
  }
}

@Composable
private fun MetadataRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(end = 12.dp),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
