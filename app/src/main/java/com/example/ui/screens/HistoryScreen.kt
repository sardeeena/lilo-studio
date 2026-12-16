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
import androidx.compose.material.icons.filled.History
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
import com.example.data.local.db.HistoryWithVideo
import com.example.ui.components.LiloStudioTopHeader
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.formatDuration

@Composable
fun HistoryScreen(
  history: List<HistoryWithVideo>,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize().testTag("screen_history")) {
    LiloStudioTopHeader(
      title = "History",
      subtitle = "On-device playback timeline & resume markers",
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
                "Once you start watching local videos, Lilo Studio automatically saves your resume position and play count in the local database.",
            )
          }
        }
      } else {
        items(history, key = { it.video.id }) { item ->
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
                  imageVector = Icons.Filled.History,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(24.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = item.video.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text =
                      "Position ${formatDuration(item.history.lastPosition)} · ${item.history.playCount} plays",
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
