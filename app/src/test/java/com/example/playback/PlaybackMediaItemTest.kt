package com.example.playback

import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.data.local.db.QueueEntryEntity
import com.example.data.local.db.QueueEntryWithMedia
import androidx.media3.common.PlaybackException
import java.io.FileNotFoundException
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@UnstableApi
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

  @Test fun `mismatched provider MIME falls back to the media extension`() {
    assertEquals("audio/mpeg", resolvePlaybackMimeType("application/pdf", "track.mp3", MediaType.AUDIO))
    assertEquals("video/mp4", resolvePlaybackMimeType("application/octet-stream", "clip.mp4", MediaType.VIDEO))
  }

  @Test fun `audio formats retain explicit MIME selection`() {
    assertEquals("audio/mpeg", resolvePlaybackMimeType(null, "track.mp3", MediaType.AUDIO))
    assertEquals("audio/flac", resolvePlaybackMimeType("application/octet-stream", "track.flac", MediaType.AUDIO))
  }

  @Test fun `unsupported decoder failures explain codec limitations`() {
    val error = PlaybackException(
      "unsupported sample format",
      null,
      PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    )
    val message = describePlaybackFailure(error, "concert.avi")
    assertTrue(message.contains("container or audio/video codec"))
    assertTrue(message.contains("concert.avi"))
  }

  @Test fun `revoked document access produces a reimport instruction`() {
    val error = PlaybackException(
      "permission denied",
      SecurityException("URI permission revoked"),
      PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
    )
    assertTrue(describePlaybackFailure(error, "clip.mp4").contains("Re-import it"))
  }

  @Test fun `missing original media produces a clear file recovery message`() {
    val error = PlaybackException(
      "file missing",
      FileNotFoundException("No such file"),
      PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
    )
    assertTrue(describePlaybackFailure(error, "clip.mp4").contains("moved"))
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
