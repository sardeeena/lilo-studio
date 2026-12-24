package com.example.playback

import com.example.data.local.db.MediaType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackLifecyclePolicyTest {
  @Test fun `background audio preference preserves audio but not video`() {
    assertTrue(shouldKeepPlaybackInBackground(true, MediaType.AUDIO, false, true, false))
    assertFalse(shouldKeepPlaybackInBackground(true, MediaType.VIDEO, false, true, false))
    assertFalse(shouldKeepPlaybackInBackground(false, MediaType.AUDIO, false, true, false))
  }

  @Test fun `PiP retains video while playing or buffering`() {
    assertTrue(shouldKeepPlaybackInBackground(false, MediaType.VIDEO, true, true, false))
    assertTrue(shouldKeepPlaybackInBackground(false, MediaType.VIDEO, true, false, true))
    assertFalse(shouldKeepPlaybackInBackground(false, MediaType.VIDEO, false, true, false))
    assertFalse(shouldKeepPlaybackInBackground(false, MediaType.AUDIO, true, true, false))
  }

  @Test fun `automatic PiP requires supported Android version and active video`() {
    assertFalse(shouldAutoEnterPictureInPicture(25, true, true, false))
    assertFalse(shouldAutoEnterPictureInPicture(35, true, false, false))
    assertFalse(shouldAutoEnterPictureInPicture(35, false, true, false))
    assertFalse(shouldAutoEnterPictureInPicture(35, true, true, true))
    assertTrue(shouldAutoEnterPictureInPicture(35, true, true, false))
  }
}
