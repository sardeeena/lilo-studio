package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.QueueMusic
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
import com.example.data.local.db.PlaylistSummary
import com.example.ui.components.LiloStudioTopHeader
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.formatDuration

@Composable
fun PlaylistsScreen(
  playlists: List<PlaylistSummary>,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize().testTag("screen_playlists")) {
    LiloStudioTopHeader(
      title = "Playlists",
      subtitle = "AIMP3-inspired mixed audio & video playlist studio",
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      if (playlists.isEmpty()) {
        item {
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            StudioEmptyState(
              icon = Icons.AutoMirrored.Filled.QueueMusic,
              title = "No Playlists Created Yet",
              description =
                "The Room playlist schema is ready for mixed audio and video entries, stable IDs, duplicate-entry support, and transactional manual ordering. Full drag-and-drop playlist management arrives in Milestone 3.",
            )
          }
        }
      } else {
        items(playlists, key = { it.playlist.id }) { summary ->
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
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(28.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = summary.playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text =
                      "${summary.entryCount} entries (${summary.audioCount} audio · ${summary.videoCount} video) · ${formatDuration(summary.totalDuration)}",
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
