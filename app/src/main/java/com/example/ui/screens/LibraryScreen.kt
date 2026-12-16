package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.db.LibraryMediaFilter
import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.ui.components.LiloStudioTopHeader
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.formatDuration

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
  mediaItems: List<MediaItemEntity>,
  totalMediaCount: Int,
  audioCount: Int,
  videoCount: Int,
  selectedFilter: LibraryMediaFilter,
  onFilterSelected: (LibraryMediaFilter) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize().testTag("screen_library")) {
    LiloStudioTopHeader(
      title = "Library",
      subtitle = "$totalMediaCount items ($audioCount audio · $videoCount video)",
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      item {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            LibraryMediaFilter.entries.forEach { filter ->
              val count =
                when (filter) {
                  LibraryMediaFilter.ALL -> totalMediaCount
                  LibraryMediaFilter.AUDIO -> audioCount
                  LibraryMediaFilter.VIDEO -> videoCount
                }
              FilterChip(
                selected = selectedFilter == filter,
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
        }
      }

      if (mediaItems.isEmpty()) {
        item {
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            val emptyTitle =
              when (selectedFilter) {
                LibraryMediaFilter.ALL -> "No Local Media Indexed Yet"
                LibraryMediaFilter.AUDIO -> "No Audio Files Indexed Yet"
                LibraryMediaFilter.VIDEO -> "No Video Files Indexed Yet"
              }
            StudioEmptyState(
              icon = Icons.Filled.FolderOpen,
              title = emptyTitle,
              description =
                "Lilo Studio uses Android's Storage Access Framework so original audio and video files remain untouched in their folders. Folder scanning and metadata extraction will be added in Milestone 2.",
            )
          }
        }
      } else {
        items(mediaItems, key = { it.id }) { item ->
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceContainer,
              border =
                androidx.compose.foundation.BorderStroke(
                  width = 1.dp,
                  color = MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector =
                    if (item.mediaType == MediaType.AUDIO) {
                      Icons.Filled.AudioFile
                    } else {
                      Icons.Outlined.VideoFile
                    },
                  contentDescription = item.mediaType.label,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(28.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = item.trackTitle?.takeIf { it.isNotBlank() } ?: item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  val detail =
                    if (item.mediaType == MediaType.AUDIO) {
                      val artistText = item.artist?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
                      "Audio · ${formatDuration(item.duration)} · $artistText"
                    } else {
                      val dims =
                        if (item.width > 0 && item.height > 0) " · ${item.width}x${item.height}"
                        else ""
                      "Video · ${formatDuration(item.duration)}$dims"
                    }
                  Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
