package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.VideoFile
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
import com.example.data.local.db.HistoryWithMedia
import com.example.data.local.db.MediaAvailability
import com.example.data.local.db.MediaType
import com.example.ui.components.LiloStudioTopHeader
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.formatDuration

@Composable
fun HistoryScreen(
  history: List<HistoryWithMedia>,
  onPlayMediaNow: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize().testTag("screen_history")) {
    LiloStudioTopHeader(
      title = "History",
      subtitle = "On-device audio & video playback timeline",
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      if (history.isEmpty()) {
        item {
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            StudioEmptyState(
              icon = Icons.Filled.History,
              title = "No Playback History Yet",
              description =
                "Once you start playing local audio or video files, Lilo Studio automatically saves your resume position and play count in the local database.",
            )
          }
        }
      } else {
        items(history, key = { it.media.id }) { item ->
          Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            Surface(
              modifier = Modifier.fillMaxWidth().clickable(enabled = item.media.availabilityStatus == MediaAvailability.AVAILABLE) { onPlayMediaNow(item.media.id) },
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
                    if (item.media.mediaType == MediaType.AUDIO) {
                      Icons.Filled.AudioFile
                    } else {
                      Icons.Outlined.VideoFile
                    },
                  contentDescription = item.media.mediaType.label,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(24.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = item.media.trackTitle?.takeIf { it.isNotBlank() } ?: item.media.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text =
                      "${item.media.mediaType.label} · Position ${formatDuration(item.history.lastPosition)} · ${item.history.playCount} plays",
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
