package com.example.playback

import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.data.local.db.QueueEntryEntity
import com.example.data.local.db.QueueEntryWithMedia
import com.example.data.local.db.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackControllerTest {

  @Test
  fun `explicit selection forces timeline replacement even when queue identity is unchanged`() {
    val mediaIds = listOf("10", "20")
    assertTrue(shouldReplaceMediaTimeline(true, mediaIds, mediaIds, 10L, 10L))
    assertFalse(shouldReplaceMediaTimeline(false, mediaIds, mediaIds, 10L, 10L))
    assertTrue(shouldReplaceMediaTimeline(false, mediaIds, mediaIds, 20L, 10L))
    assertTrue(shouldReplaceMediaTimeline(false, listOf("10"), mediaIds, 10L, 10L))
  }

  @Test
  fun `unified playback controller transitions seamlessly between audio and video queue items`() {
    val controller = SessionPlaybackController()

    val audioItem =
      QueueEntryWithMedia(
        entry = QueueEntryEntity(id = 10L, mediaId = 1L, position = 0, addedAt = 1_000L),
        media =
          MediaItemEntity(
            id = 1L,
            contentUri = "content://audio/1",
            displayName = "Track.mp3",
            mediaType = MediaType.AUDIO,
            duration = 120_000L,
            dateAdded = 1_000L,
            lastModified = 1_000L,
          ),
      )
    val videoItem =
      QueueEntryWithMedia(
        entry = QueueEntryEntity(id = 20L, mediaId = 2L, position = 1, addedAt = 1_001L),
        media =
          MediaItemEntity(
            id = 2L,
            contentUri = "content://video/2",
            displayName = "Clip.mp4",
            mediaType = MediaType.VIDEO,
            duration = 240_000L,
            width = 1920,
            height = 1080,
            dateAdded = 1_001L,
            lastModified = 1_001L,
          ),
      )

    controller.bindQueue(listOf(audioItem, videoItem), currentEntryId = 10L, positionMs = 5_000L)
    assertEquals(MediaType.AUDIO, controller.session.value.mediaType)
    assertEquals(PlaybackStatus.PAUSED, controller.session.value.status)

    controller.togglePlayPause()
    assertEquals(PlaybackStatus.PLAYING, controller.session.value.status)

    controller.seekTo(30_000L)
    assertEquals(30_000L, controller.session.value.positionMs)

    controller.skipNext()
    assertEquals(20L, controller.session.value.currentEntry?.entry?.id)
    assertEquals(MediaType.VIDEO, controller.session.value.mediaType)

    controller.skipPrevious()
    assertEquals(10L, controller.session.value.currentEntry?.entry?.id)
    assertEquals(MediaType.AUDIO, controller.session.value.mediaType)

    controller.setPlaybackSpeed(1.5f)
    controller.setRepeatMode(RepeatMode.ALL)
    controller.setShuffleEnabled(true)
    assertEquals(1.5f, controller.session.value.playbackSpeed)
    assertEquals(RepeatMode.ALL, controller.session.value.repeatMode)
    assertEquals(true, controller.session.value.shuffleEnabled)

    controller.release()
    assertNull(controller.session.value.currentEntry)
    assertEquals(PlaybackStatus.IDLE, controller.session.value.status)
  }
}
