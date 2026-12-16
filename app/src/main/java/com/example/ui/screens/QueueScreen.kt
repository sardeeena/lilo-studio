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
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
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
import com.example.data.local.db.MediaType
import com.example.data.local.db.PlaybackStateEntity
import com.example.data.local.db.PlaylistSummary
import com.example.data.local.db.PlaylistThumbnailRow
import com.example.data.local.db.QueueEntryWithMedia
import com.example.data.local.db.RepeatMode
import com.example.data.repository.PlaylistMutationResult
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.SelectionActionToolbar
import com.example.ui.components.SelectionIndicatorIcon
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.dragHandleGesture
import com.example.ui.components.formatDuration
import com.example.ui.components.rememberDragDropListState

@OptIn(
  ExperimentalMaterial3Api::class,
  ExperimentalLayoutApi::class,
  ExperimentalFoundationApi::class,
)
@Composable
fun QueueScreen(
  queue: List<QueueEntryWithMedia>,
  plannedQueue: List<QueueEntryWithMedia>,
  playbackState: PlaybackStateEntity,
  playlists: List<PlaylistSummary>,
  thumbnailsByPlaylist: Map<Long, List<PlaylistThumbnailRow>>,
  onBack: () -> Unit,
  onLoadThumbnail: suspend (String) -> ImageBitmap?,
  onSelectCurrentEntry: (Long) -> Unit,
  onToggleShuffle: () -> Unit,
  onCycleRepeatMode: () -> Unit,
  onReorderQueue: (List<Long>) -> Unit,
  onDuplicateQueueEntries: (Set<Long>) -> Unit,
  onRemoveQueueEntries: (Set<Long>) -> Unit,
  onClearQueue: () -> Unit,
  onAppendMediaToPlaylist: (Long, List<Long>) -> Unit,
  onCreatePlaylistAndAdd: suspend (String, List<Long>) -> PlaylistMutationResult,
  modifier: Modifier = Modifier,
) {
  var selectedQueueIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
  var showClearConfirm by remember { mutableStateOf(false) }
  var addToPlaylistMediaIds by remember { mutableStateOf<List<Long>?>(null) }

  LaunchedEffect(queue) {
    val validIds = queue.mapTo(HashSet()) { it.entry.id }
    val pruned = selectedQueueIds.intersect(validIds)
    if (pruned != selectedQueueIds) {
      selectedQueueIds = pruned
    }
  }

  BackHandler(enabled = selectedQueueIds.isNotEmpty()) {
    selectedQueueIds = emptySet()
  }

  val lazyListState = rememberLazyListState()
  val dragState =
    rememberDragDropListState(
      lazyListState = lazyListState,
      items = queue,
      keySelector = { it.entry.id },
      selectedKeys = selectedQueueIds,
      onCommit = { reordered ->
        onReorderQueue(reordered.map { it.entry.id })
      },
    )

  val audioCount = remember(queue) { queue.count { it.media.mediaType == MediaType.AUDIO } }
  val videoCount = remember(queue) { queue.count { it.media.mediaType == MediaType.VIDEO } }
  val totalDuration = remember(queue) { queue.sumOf { it.media.duration } }
  val activePlaylistName =
    remember(playbackState.activePlaylistId, playlists) {
      playbackState.activePlaylistId?.let { id ->
        playlists.firstOrNull { it.playlist.id == id }?.playlist?.name
      }
    }
  val isSelectionMode = selectedQueueIds.isNotEmpty()

  Column(modifier = modifier.fillMaxSize().testTag("screen_queue")) {
    TopAppBar(
      title = { Text("Playback Queue") },
      navigationIcon = {
        IconButton(onClick = onBack, modifier = Modifier.testTag("queue_back_btn")) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
      },
      actions = {
        if (queue.isNotEmpty()) {
          IconButton(
            onClick = { addToPlaylistMediaIds = queue.map { it.media.id } },
            modifier = Modifier.testTag("queue_save_as_playlist_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
              contentDescription = "Save queue to playlist",
            )
          }
          IconButton(
            onClick = { showClearConfirm = true },
            modifier = Modifier.testTag("queue_clear_btn"),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteSweep,
              contentDescription = "Clear queue",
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
          val selectedItems = dragState.displayItems.filter { it.entry.id in selectedQueueIds }
          SelectionActionToolbar(
            selectedCount = selectedQueueIds.size,
            totalCount = dragState.displayItems.size,
            onSelectAll = {
              selectedQueueIds = dragState.displayItems.mapTo(HashSet()) { it.entry.id }
            },
            onClearSelection = { selectedQueueIds = emptySet() },
            onAddToPlaylist = {
              addToPlaylistMediaIds = selectedItems.map { it.media.id }
            },
            onDuplicateSelected = {
              onDuplicateQueueEntries(selectedQueueIds)
              selectedQueueIds = emptySet()
            },
            onRemoveSelected = {
              onRemoveQueueEntries(selectedQueueIds)
              selectedQueueIds = emptySet()
            },
            removeLabel = "Remove Selected",
          )
        }
      }
    }

    LazyColumn(
      state = lazyListState,
      modifier = Modifier.fillMaxSize().testTag("queue_list"),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      item(key = "queue_summary") {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text =
                  "${queue.size} queued · $audioCount audio · $videoCount video · ${formatDuration(totalDuration)}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("queue_stats_text"),
              )
              if (activePlaylistName != null) {
                Text(
                  text =
                    "Source playlist: $activePlaylistName (queue edits never modify the saved playlist)",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              } else {
                Text(
                  text =
                    "Separate active queue · Playback transitions activate in Milestone 4.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                FilterChip(
                  selected = playbackState.shuffleEnabled,
                  onClick = onToggleShuffle,
                  leadingIcon = {
                    Icon(
                      imageVector = Icons.Filled.Shuffle,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  label = {
                    Text(if (playbackState.shuffleEnabled) "Shuffle On" else "Shuffle Off")
                  },
                  modifier = Modifier.testTag("queue_shuffle_chip"),
                )
                FilterChip(
                  selected = playbackState.repeatMode != RepeatMode.OFF,
                  onClick = onCycleRepeatMode,
                  leadingIcon = {
                    Icon(
                      imageVector =
                        if (playbackState.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne
                        else Icons.Filled.Repeat,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  label = { Text("Repeat: ${playbackState.repeatMode.label}") },
                  modifier = Modifier.testTag("queue_repeat_chip"),
                )
                if (queue.isNotEmpty()) {
                  FilledTonalButton(
                    onClick = { addToPlaylistMediaIds = queue.map { it.media.id } },
                    modifier = Modifier.testTag("queue_export_playlist_btn"),
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Queue to Playlist")
                  }
                }
              }

              if (playbackState.shuffleEnabled && plannedQueue.size > 1) {
                val previewNames =
                  plannedQueue.take(4).joinToString(" -> ") {
                    it.media.trackTitle?.takeIf { t -> t.isNotBlank() } ?: it.media.displayName
                  }
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                ) {
                  Text(
                    text = "Deterministic Shuffle Order: $previewNames",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }
            }
          }
        }
      }

      if (dragState.displayItems.isEmpty()) {
        item(key = "queue_empty") {
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            StudioEmptyState(
              icon = Icons.Filled.Queue,
              title = "Playback Queue Is Empty",
              description =
                "Add audio or video items from Library, Favorites, or any Playlist using Add to Queue or Play Next.",
            )
          }
        }
      } else {
        itemsIndexed(
          items = dragState.displayItems,
          key = { _, item -> item.entry.id },
        ) { index, queueItem ->
          val queueId = queueItem.entry.id
          val isDragged = dragState.draggedKey == queueId
          val isSelected = queueId in selectedQueueIds
          val isCurrent = queueId == playbackState.currentEntryId
          val translationY = dragState.offsetForItem(queueId)

          Box(
            modifier =
              Modifier.widthIn(max = 840.dp)
                .fillMaxWidth()
                .then(if (isDragged) Modifier.zIndex(1f) else Modifier.animateItem())
                .graphicsLayer {
                  this.translationY = translationY
                  if (isDragged) {
                    scaleX = 1.02f
                    scaleY = 1.02f
                  }
                }
          ) {
            QueueEntryRow(
              index = index,
              queueItem = queueItem,
              isCurrent = isCurrent,
              isSelected = isSelected,
              isSelectionMode = isSelectionMode,
              isDragged = isDragged,
              onLoadThumbnail = onLoadThumbnail,
              dragHandleModifier =
                Modifier.dragHandleGesture(dragState = dragState, itemKey = queueId),
              onTap = {
                if (isSelectionMode) {
                  selectedQueueIds =
                    if (isSelected) selectedQueueIds - queueId else selectedQueueIds + queueId
                } else {
                  onSelectCurrentEntry(queueId)
                }
              },
              onLongPress = {
                selectedQueueIds =
                  if (isSelected) selectedQueueIds - queueId else selectedQueueIds + queueId
              },
              onDuplicate = { onDuplicateQueueEntries(setOf(queueId)) },
              onAddToPlaylist = { addToPlaylistMediaIds = listOf(queueItem.media.id) },
              onRemove = { onRemoveQueueEntries(setOf(queueId)) },
            )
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
        selectedQueueIds = emptySet()
      },
      onCreatePlaylistAndAdd = { name, ids ->
        val res = onCreatePlaylistAndAdd(name, ids)
        if (res is PlaylistMutationResult.Success) {
          selectedQueueIds = emptySet()
        }
        res
      },
    )
  }

  if (showClearConfirm) {
    ConfirmActionDialog(
      title = "Clear Playback Queue",
      message = "Remove all ${queue.size} entries from the active queue? Saved playlists are unaffected.",
      confirmLabel = "Clear Queue",
      onDismiss = { showClearConfirm = false },
      onConfirm = {
        onClearQueue()
        selectedQueueIds = emptySet()
      },
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueueEntryRow(
  index: Int,
  queueItem: QueueEntryWithMedia,
  isCurrent: Boolean,
  isSelected: Boolean,
  isSelectionMode: Boolean,
  isDragged: Boolean,
  onLoadThumbnail: suspend (String) -> ImageBitmap?,
  dragHandleModifier: Modifier,
  onTap: () -> Unit,
  onLongPress: () -> Unit,
  onDuplicate: () -> Unit,
  onAddToPlaylist: () -> Unit,
  onRemove: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val media = queueItem.media
  val entry = queueItem.entry
  val title = media.trackTitle?.takeIf { it.isNotBlank() } ?: media.displayName
  val subtitle =
    if (media.mediaType == MediaType.AUDIO) {
      val artist = media.artist?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
      "Audio · $artist · ${formatDuration(media.duration)}"
    } else {
      "Video · ${formatDuration(media.duration)}"
    }

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .testTag("queue_entry_row_${entry.id}")
        .combinedClickable(
          onClick = onTap,
          onLongClick = onLongPress,
        ),
    shape = MaterialTheme.shapes.medium,
    color =
      when {
        isDragged -> MaterialTheme.colorScheme.surfaceContainerHighest
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.surfaceContainer
      },
    shadowElevation = if (isDragged) 10.dp else 0.dp,
    border =
      BorderStroke(
        width = if (isDragged || isSelected || isCurrent) 2.dp else 1.dp,
        color =
          when {
            isDragged || isSelected || isCurrent -> MaterialTheme.colorScheme.primary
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
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (isCurrent) {
            Surface(
              shape = RoundedCornerShape(4.dp),
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
            ) {
              Text(
                text = "Current",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
          if (entry.sourcePlaylistEntryId != null) {
            Surface(
              shape = RoundedCornerShape(4.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
              Text(
                text = "From Playlist",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
          if (media.availabilityStatus != MediaAvailability.AVAILABLE) {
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
      }

      Box {
        IconButton(
          onClick = { menuExpanded = true },
          modifier = Modifier.testTag("queue_entry_menu_${entry.id}"),
        ) {
          Icon(Icons.Filled.MoreVert, contentDescription = "Queue entry options")
        }
        DropdownMenu(
          expanded = menuExpanded,
          onDismissRequest = { menuExpanded = false },
        ) {
          DropdownMenuItem(
            text = { Text("Duplicate in Queue") },
            onClick = {
              menuExpanded = false
              onDuplicate()
            },
          )
          DropdownMenuItem(
            text = { Text("Add to Playlist") },
            onClick = {
              menuExpanded = false
              onAddToPlaylist()
            },
          )
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text("Remove from Queue", color = MaterialTheme.colorScheme.error) },
            onClick = {
              menuExpanded = false
              onRemove()
            },
          )
        }
      }

      Box(
        modifier =
          Modifier.size(48.dp)
            .testTag("queue_entry_drag_handle_${entry.id}")
            .then(dragHandleModifier),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.DragHandle,
          contentDescription = "Reorder $title in queue",
          tint =
            if (isDragged) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
