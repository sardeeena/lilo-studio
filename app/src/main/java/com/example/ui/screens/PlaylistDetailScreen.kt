package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.data.local.db.MediaAvailability
import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.data.local.db.PlaylistEntity
import com.example.data.local.db.PlaylistEntryEntity
import com.example.data.local.db.PlaylistEntryWithMedia
import com.example.data.local.db.PlaylistSummary
import com.example.data.local.db.PlaylistThumbnailRow
import com.example.data.local.db.RepeatMode
import com.example.data.repository.PlaylistMutationResult
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.PickMediaForPlaylistSheet
import com.example.ui.components.PlaylistArtworkCollage
import com.example.ui.components.PlaylistNameDialog
import com.example.ui.components.SelectionActionToolbar
import com.example.ui.components.SelectionIndicatorIcon
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.dragHandleGesture
import com.example.ui.components.formatDuration
import com.example.ui.components.rememberDragDropListState
import java.text.DateFormat
import java.util.Date

@OptIn(
  ExperimentalMaterial3Api::class,
  ExperimentalLayoutApi::class,
  ExperimentalFoundationApi::class,
)
@Composable
fun PlaylistDetailScreen(
  playlist: PlaylistEntity?,
  entries: List<PlaylistEntryWithMedia>,
  allPlaylists: List<PlaylistSummary>,
  thumbnailsByPlaylist: Map<Long, List<PlaylistThumbnailRow>>,
  allLibraryMedia: List<MediaItemEntity>,
  favoriteMediaIds: Set<Long>,
  queueCount: Int,
  onBack: () -> Unit,
  onOpenQueue: () -> Unit,
  onLoadThumbnail: suspend (String) -> ImageBitmap?,
  onRenamePlaylist: suspend (Long, String) -> PlaylistMutationResult,
  onDuplicatePlaylist: (Long) -> Unit,
  onClearPlaylist: (Long) -> Unit,
  onDeletePlaylist: (Long) -> Unit,
  onAppendMediaToPlaylist: (playlistId: Long, mediaIds: List<Long>) -> Unit,
  onImportDocumentsToPlaylist: (playlistId: Long, uris: List<Uri>) -> Unit,
  onImportFolderToPlaylist: (playlistId: Long, treeUri: Uri) -> Unit,
  onCreatePlaylistAndAdd: suspend (name: String, mediaIds: List<Long>) -> PlaylistMutationResult,
  onRemoveEntries: (playlistId: Long, entryIds: Set<Long>) -> Unit,
  onReorderEntries: (playlistId: Long, orderedEntryIds: List<Long>) -> Unit,
  onUpdatePlaylistPrefs: (playlistId: Long, repeatMode: RepeatMode, shuffle: Boolean) -> Unit,
  onReplaceQueueWithPlaylist: (playlistId: Long, entries: List<PlaylistEntryEntity>) -> Unit,
  onAddEntriesToQueue: (entries: List<PlaylistEntryEntity>, activePlaylistId: Long?) -> Unit,
  onPlayEntriesNext: (entries: List<PlaylistEntryEntity>) -> Unit,
  onPlayPlaylistEntryNow: (playlistId: Long, entries: List<PlaylistEntryEntity>, selectedEntryId: Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedEntryIds by remember(playlist?.id) { mutableStateOf<Set<Long>>(emptySet()) }
  var showAddMediaPicker by remember { mutableStateOf(false) }
  var addToOtherPlaylistMediaIds by remember { mutableStateOf<List<Long>?>(null) }
  var showRenameDialog by remember { mutableStateOf(false) }
  var showClearDialog by remember { mutableStateOf(false) }
  var showDeleteDialog by remember { mutableStateOf(false) }
  var topMenuExpanded by remember { mutableStateOf(false) }

  val importFilesLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      val playlistId = playlist?.id
      if (playlistId != null && uris.isNotEmpty()) onImportDocumentsToPlaylist(playlistId, uris)
    }
  val importFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      val playlistId = playlist?.id
      if (playlistId != null && uri != null) onImportFolderToPlaylist(playlistId, uri)
    }

  // Keep selection valid after deletions without losing selection during reorder
  LaunchedEffect(entries) {
    val validIds = entries.mapTo(HashSet()) { it.entry.id }
    val pruned = selectedEntryIds.intersect(validIds)
    if (pruned != selectedEntryIds) {
      selectedEntryIds = pruned
    }
  }

  BackHandler(enabled = selectedEntryIds.isNotEmpty()) {
    selectedEntryIds = emptySet()
  }

  if (playlist == null) {
    Column(modifier = modifier.fillMaxSize().testTag("screen_playlist_detail")) {
      TopAppBar(
        title = { Text("Playlist") },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("playlist_detail_back_btn")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to playlists")
          }
        },
      )
      Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
        StudioEmptyState(
          icon = Icons.AutoMirrored.Filled.QueueMusic,
          title = "Playlist Unavailable",
          description = "This playlist may have been deleted.",
          actionLabel = "Back to Playlists",
          onAction = onBack,
        )
      }
    }
    return
  }

  val lazyListState = rememberLazyListState()
  val dragState =
    rememberDragDropListState(
      lazyListState = lazyListState,
      items = entries,
      keySelector = { it.entry.id },
      selectedKeys = selectedEntryIds,
      onCommit = { reordered ->
        onReorderEntries(playlist.id, reordered.map { it.entry.id })
      },
    )

  val audioCount = remember(entries) { entries.count { it.media.mediaType == MediaType.AUDIO } }
  val videoCount = remember(entries) { entries.count { it.media.mediaType == MediaType.VIDEO } }
  val totalDuration = remember(entries) { entries.sumOf { it.media.duration } }
  val createdStr =
    remember(playlist.createdAt) {
      DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(playlist.createdAt))
    }
  val updatedStr =
    remember(playlist.updatedAt) {
      DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(playlist.updatedAt))
    }

  val isSelectionMode = selectedEntryIds.isNotEmpty()

  Column(modifier = modifier.fillMaxSize().testTag("screen_playlist_detail")) {
    TopAppBar(
      title = {
        Text(
          text = playlist.name,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      navigationIcon = {
        IconButton(onClick = onBack, modifier = Modifier.testTag("playlist_detail_back_btn")) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to playlists")
        }
      },
      actions = {
        IconButton(
          onClick = onOpenQueue,
          modifier = Modifier.testTag("playlist_detail_queue_btn"),
        ) {
          Icon(
            imageVector = Icons.Filled.Queue,
            contentDescription = "Open queue ($queueCount)",
          )
        }
        Box {
          IconButton(
            onClick = { topMenuExpanded = true },
            modifier = Modifier.testTag("playlist_detail_more_btn"),
          ) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Playlist options")
          }
          DropdownMenu(
            expanded = topMenuExpanded,
            onDismissRequest = { topMenuExpanded = false },
          ) {
            DropdownMenuItem(
              text = { Text("Rename Playlist") },
              onClick = {
                topMenuExpanded = false
                showRenameDialog = true
              },
            )
            DropdownMenuItem(
              text = { Text("Duplicate Playlist") },
              onClick = {
                topMenuExpanded = false
                onDuplicatePlaylist(playlist.id)
              },
            )
            DropdownMenuItem(
              text = { Text("Clear Entries") },
              enabled = entries.isNotEmpty(),
              onClick = {
                topMenuExpanded = false
                showClearDialog = true
              },
            )
            HorizontalDivider()
            DropdownMenuItem(
              text = { Text("Delete Playlist", color = MaterialTheme.colorScheme.error) },
              onClick = {
                topMenuExpanded = false
                showDeleteDialog = true
              },
            )
          }
        }
      },
      colors =
        TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
        ),
    )

    if (isSelectionMode) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
      ) {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          val selectedOrderedEntries =
            dragState.displayItems.filter { it.entry.id in selectedEntryIds }
          SelectionActionToolbar(
            selectedCount = selectedEntryIds.size,
            totalCount = dragState.displayItems.size,
            onSelectAll = {
              selectedEntryIds = dragState.displayItems.mapTo(HashSet()) { it.entry.id }
            },
            onClearSelection = { selectedEntryIds = emptySet() },
            onPlayNext = {
              onPlayEntriesNext(selectedOrderedEntries.map { it.entry })
              selectedEntryIds = emptySet()
            },
            onAddToQueue = {
              onAddEntriesToQueue(selectedOrderedEntries.map { it.entry }, playlist.id)
              selectedEntryIds = emptySet()
            },
            onAddToPlaylist = {
              addToOtherPlaylistMediaIds = selectedOrderedEntries.map { it.media.id }
            },
            onRemoveSelected = {
              onRemoveEntries(playlist.id, selectedEntryIds)
              selectedEntryIds = emptySet()
            },
            removeLabel = "Remove Selected",
          )
        }
      }
    }

    LazyColumn(
      state = lazyListState,
      modifier = Modifier.fillMaxSize().testTag("playlist_detail_list"),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      item(key = "header_stats") {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                PlaylistArtworkCollage(
                  thumbnails = thumbnailsByPlaylist[playlist.id].orEmpty(),
                  loadThumbnail = onLoadThumbnail,
                  size = 76.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text =
                      "${entries.size} entries · $audioCount audio · $videoCount video",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("playlist_detail_stats_text"),
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = "Total Duration: ${formatDuration(totalDuration)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = "Created $createdStr · Updated $updatedStr",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Button(
                  onClick = { showAddMediaPicker = true },
                  modifier = Modifier.testTag("playlist_detail_add_media_btn"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Add Media")
                }
                FilledTonalButton(
                  onClick = {
                    onAddEntriesToQueue(entries.map { it.entry }, playlist.id)
                  },
                  enabled = entries.isNotEmpty(),
                  modifier = Modifier.testTag("playlist_detail_add_to_queue_btn"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Queue,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Add to Queue")
                }
                OutlinedButton(
                  onClick = {
                    onReplaceQueueWithPlaylist(playlist.id, entries.map { it.entry })
                    onOpenQueue()
                  },
                  enabled = entries.isNotEmpty(),
                  modifier = Modifier.testTag("playlist_detail_load_queue_btn"),
                ) {
                  Text("Load in Queue")
                }
                OutlinedButton(
                  onClick = { onPlayEntriesNext(entries.map { it.entry }) },
                  enabled = entries.isNotEmpty(),
                  modifier = Modifier.testTag("playlist_detail_play_next_btn"),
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

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                FilterChip(
                  selected = playlist.shufflePreference,
                  onClick = {
                    onUpdatePlaylistPrefs(
                      playlist.id,
                      playlist.repeatMode,
                      !playlist.shufflePreference,
                    )
                  },
                  leadingIcon = {
                    Icon(
                      imageVector = Icons.Filled.Shuffle,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  label = {
                    Text(if (playlist.shufflePreference) "Shuffle Preferred" else "Shuffle Off")
                  },
                  modifier = Modifier.testTag("playlist_detail_shuffle_chip"),
                )
                FilterChip(
                  selected = playlist.repeatMode != RepeatMode.OFF,
                  onClick = {
                    val nextRepeat =
                      when (playlist.repeatMode) {
                        RepeatMode.OFF -> RepeatMode.ONE
                        RepeatMode.ONE -> RepeatMode.ALL
                        RepeatMode.ALL -> RepeatMode.OFF
                      }
                    onUpdatePlaylistPrefs(playlist.id, nextRepeat, playlist.shufflePreference)
                  },
                  leadingIcon = {
                    Icon(
                      imageVector =
                        if (playlist.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne
                        else Icons.Filled.Repeat,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  label = { Text("Repeat: ${playlist.repeatMode.label}") },
                  modifier = Modifier.testTag("playlist_detail_repeat_chip"),
                )
              }
            }
          }
        }
      }

      if (dragState.displayItems.isEmpty()) {
        item(key = "empty_playlist") {
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            StudioEmptyState(
              icon = Icons.AutoMirrored.Filled.PlaylistAdd,
              title = "This Playlist Is Empty",
              description =
                "Add local audio or video files from your library, favorites, or search results. Duplicate entries and custom drag-and-drop ordering are supported.",
              actionLabel = "Add Media",
              actionTestTag = "playlist_detail_empty_add_btn",
              onAction = { showAddMediaPicker = true },
            )
          }
        }
      } else {
        item(key = "drag_hint") {
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            Text(
              text =
                if (isSelectionMode) {
                  "Drag any selected row's handle to move all ${selectedEntryIds.size} selected items together."
                } else {
                  "Long-press an entry to multi-select · Drag the handle to reorder"
                },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        itemsIndexed(
          items = dragState.displayItems,
          key = { _, item -> item.entry.id },
        ) { index, itemWithMedia ->
          val entryId = itemWithMedia.entry.id
          val isDragged = dragState.draggedKey == entryId
          val isSelected = entryId in selectedEntryIds
          val itemTranslationY = dragState.offsetForItem(entryId)

          Box(
            modifier =
              Modifier.widthIn(max = 840.dp)
                .fillMaxWidth()
                .then(if (isDragged) Modifier.zIndex(1f) else Modifier.animateItem())
                .graphicsLayer {
                  translationY = itemTranslationY
                  if (isDragged) {
                    scaleX = 1.02f
                    scaleY = 1.02f
                  }
                }
          ) {
            PlaylistEntryRow(
              index = index,
              itemWithMedia = itemWithMedia,
              isSelected = isSelected,
              isSelectionMode = isSelectionMode,
              isDragged = isDragged,
              onLoadThumbnail = onLoadThumbnail,
              dragHandleModifier =
                Modifier.dragHandleGesture(dragState = dragState, itemKey = entryId),
              onTap = {
                if (isSelectionMode) {
                  selectedEntryIds =
                    if (isSelected) selectedEntryIds - entryId else selectedEntryIds + entryId
                } else {
                  onPlayPlaylistEntryNow(playlist.id, entries.map { it.entry }, entryId)
                }
              },
              onLongPress = {
                selectedEntryIds =
                  if (isSelected) selectedEntryIds - entryId else selectedEntryIds + entryId
              },
              onPlayNext = { onPlayEntriesNext(listOf(itemWithMedia.entry)) },
              onAddToQueue = { onAddEntriesToQueue(listOf(itemWithMedia.entry), playlist.id) },
              onAddToOtherPlaylist = {
                addToOtherPlaylistMediaIds = listOf(itemWithMedia.media.id)
              },
              onRemoveEntry = { onRemoveEntries(playlist.id, setOf(entryId)) },
            )
          }
        }
      }
    }
  }

  if (showAddMediaPicker) {
    PickMediaForPlaylistSheet(
      allMedia = allLibraryMedia,
      favoriteMediaIds = favoriteMediaIds,
      loadThumbnail = onLoadThumbnail,
      onDismiss = { showAddMediaPicker = false },
      onAddMediaIds = { ids -> onAppendMediaToPlaylist(playlist.id, ids) },
      onBrowseFiles = {
        showAddMediaPicker = false
        importFilesLauncher.launch(arrayOf("audio/*", "video/*"))
      },
      onBrowseFolder = {
        showAddMediaPicker = false
        importFolderLauncher.launch(null)
      },
    )
  }

  addToOtherPlaylistMediaIds?.let { mediaIds ->
    AddToPlaylistSheet(
      mediaIds = mediaIds,
      playlists = allPlaylists,
      thumbnailsByPlaylist = thumbnailsByPlaylist,
      loadThumbnail = onLoadThumbnail,
      excludePlaylistId = playlist.id,
      onDismiss = { addToOtherPlaylistMediaIds = null },
      onSelectExistingPlaylist = { targetId ->
        onAppendMediaToPlaylist(targetId, mediaIds)
        selectedEntryIds = emptySet()
      },
      onCreatePlaylistAndAdd = { newName, ids ->
        val res = onCreatePlaylistAndAdd(newName, ids)
        if (res is PlaylistMutationResult.Success) {
          selectedEntryIds = emptySet()
        }
        res
      },
    )
  }

  if (showRenameDialog) {
    PlaylistNameDialog(
      title = "Rename Playlist",
      confirmLabel = "Save",
      initialName = playlist.name,
      onDismiss = { showRenameDialog = false },
      onConfirm = { newName -> onRenamePlaylist(playlist.id, newName) },
    )
  }

  if (showClearDialog) {
    ConfirmActionDialog(
      title = "Clear Playlist",
      message =
        "Remove all ${entries.size} entries from \"${playlist.name}\"? Original media files stay untouched.",
      confirmLabel = "Clear All",
      onDismiss = { showClearDialog = false },
      onConfirm = {
        onClearPlaylist(playlist.id)
        selectedEntryIds = emptySet()
      },
    )
  }

  if (showDeleteDialog) {
    ConfirmActionDialog(
      title = "Delete Playlist",
      message = "Delete \"${playlist.name}\"? Original media files remain in your library.",
      confirmLabel = "Delete",
      onDismiss = { showDeleteDialog = false },
      onConfirm = {
        onDeletePlaylist(playlist.id)
        onBack()
      },
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistEntryRow(
  index: Int,
  itemWithMedia: PlaylistEntryWithMedia,
  isSelected: Boolean,
  isSelectionMode: Boolean,
  isDragged: Boolean,
  onLoadThumbnail: suspend (String) -> ImageBitmap?,
  dragHandleModifier: Modifier,
  onTap: () -> Unit,
  onLongPress: () -> Unit,
  onPlayNext: () -> Unit,
  onAddToQueue: () -> Unit,
  onAddToOtherPlaylist: () -> Unit,
  onRemoveEntry: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val media = itemWithMedia.media
  val entry = itemWithMedia.entry
  val title = media.trackTitle?.takeIf { it.isNotBlank() } ?: media.displayName
  val metaLine =
    if (media.mediaType == MediaType.AUDIO) {
      val artist = media.artist?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
      "Audio · $artist · ${formatDuration(media.duration)}"
    } else {
      val res = if (media.width > 0 && media.height > 0) " · ${media.width}×${media.height}" else ""
      "Video · ${formatDuration(media.duration)}$res"
    }

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .testTag("playlist_entry_row_${entry.id}")
        .combinedClickable(
          onClick = onTap,
          onLongClick = onLongPress,
        ),
    shape = MaterialTheme.shapes.medium,
    color =
      when {
        isDragged -> MaterialTheme.colorScheme.surfaceContainerHighest
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.surfaceContainer
      },
    shadowElevation = if (isDragged) 10.dp else 0.dp,
    border =
      BorderStroke(
        width = if (isDragged || isSelected) 2.dp else 1.dp,
        color =
          when {
            isDragged || isSelected -> MaterialTheme.colorScheme.primary
            media.availabilityStatus != MediaAvailability.AVAILABLE ->
              MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            else -> MaterialTheme.colorScheme.outlineVariant
          },
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (isSelectionMode) {
        SelectionIndicatorIcon(selected = isSelected)
      } else {
        Text(
          text = String.format("%02d", index + 1),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.width(24.dp),
        )
      }

      MediaThumbnailBox(
        thumbnailPath = media.thumbnailPath,
        mediaType = media.mediaType,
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
          text = metaLine,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (media.availabilityStatus != MediaAvailability.AVAILABLE) {
          Spacer(modifier = Modifier.height(4.dp))
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.errorContainer,
          ) {
            Text(
              text = media.availabilityStatus.label,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }

      Box {
        IconButton(
          onClick = { menuExpanded = true },
          modifier = Modifier.testTag("playlist_entry_menu_${entry.id}"),
        ) {
          Icon(Icons.Filled.MoreVert, contentDescription = "Entry actions")
        }
        DropdownMenu(
          expanded = menuExpanded,
          onDismissRequest = { menuExpanded = false },
        ) {
          DropdownMenuItem(
            text = { Text("Play Next in Queue") },
            onClick = {
              menuExpanded = false
              onPlayNext()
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
            text = { Text("Add to Another Playlist") },
            onClick = {
              menuExpanded = false
              onAddToOtherPlaylist()
            },
          )
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text("Remove from Playlist", color = MaterialTheme.colorScheme.error) },
            onClick = {
              menuExpanded = false
              onRemoveEntry()
            },
          )
        }
      }

      // Dedicated 48.dp touch target drag handle for smooth touch-based reordering
      Box(
        modifier =
          Modifier.size(48.dp)
            .testTag("playlist_entry_drag_handle_${entry.id}")
            .then(dragHandleModifier),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.DragHandle,
          contentDescription = "Reorder $title",
          tint =
            if (isDragged) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
