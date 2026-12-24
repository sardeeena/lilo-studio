package com.example.playback

import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.data.local.db.QueueEntryEntity
import com.example.data.local.db.QueueEntryWithMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackMediaItemTest {
  @Test fun `opaque SAF video URI receives MIME type from indexed extension`() {
    val item = mediaItem("content://provider/document/opaque-123", "concert.mp4", MediaType.VIDEO)
    assertEquals("video/mp4", buildPlaybackMediaItem(item).localConfiguration?.mimeType)
  }

  @Test fun `provider MIME type takes precedence over extension fallback`() {
    val item = mediaItem("content://provider/document/opaque-123", "concert.mp4", MediaType.VIDEO, "video/x-matroska")
    assertEquals("video/x-matroska", buildPlaybackMediaItem(item).localConfiguration?.mimeType)
  }

  @Test fun `unknown extension leaves MIME type unset instead of guessing`() {
    assertNull(resolvePlaybackMimeType(null, "clip.unknown", MediaType.VIDEO))
  }

  @Test fun `audio formats retain explicit MIME selection`() {
    assertEquals("audio/mpeg", resolvePlaybackMimeType(null, "track.mp3", MediaType.AUDIO))
    assertEquals("audio/flac", resolvePlaybackMimeType("application/octet-stream", "track.flac", MediaType.AUDIO))
  }

  private fun mediaItem(uri: String, name: String, type: MediaType, mime: String? = null) =
    QueueEntryWithMedia(
      entry = QueueEntryEntity(id = 42L, mediaId = 7L, position = 0, addedAt = 1L),
      media = MediaItemEntity(
        id = 7L, contentUri = uri, displayName = name, mediaType = type, mimeType = mime,
        dateAdded = 1L, lastModified = 1L,
      ),
    )
}
