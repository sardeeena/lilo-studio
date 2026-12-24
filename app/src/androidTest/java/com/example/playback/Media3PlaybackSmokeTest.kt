package com.example.playback

import android.content.ComponentName
import android.net.Uri
import android.util.Base64
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real MediaSessionService/ExoPlayer smoke tests. Run on an Android emulator or physical device;
 * local fixtures deliberately avoid network access and exercise opaque content-independent file URIs.
 */
@UnstableApi
@RunWith(AndroidJUnit4::class)
class Media3PlaybackSmokeTest {
  @Test fun localMp4VideoReachesEndedStateThroughPlaybackService() {
    playFixture("lilo_video_smoke.mp4.b64", "lilo-video-smoke.mp4")
  }

  @Test fun localMp3AudioReachesEndedStateThroughPlaybackService() {
    playFixture("lilo_audio_smoke.mp3.b64", "lilo-audio-smoke.mp3")
  }

  private fun playFixture(assetName: String, fileName: String) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val context = instrumentation.targetContext
    val fixture = File(context.cacheDir, fileName)
    instrumentation.context.assets.open(assetName).use { input ->
      fixture.writeBytes(Base64.decode(input.readBytes(), Base64.DEFAULT))
    }

    val future = MediaController.Builder(
      context,
      SessionToken(context, ComponentName(context, LiloPlaybackService::class.java)),
    ).buildAsync()
    val controller = future.get(15, TimeUnit.SECONDS)
    val ended = CountDownLatch(1)
    val failure = AtomicReference<PlaybackException?>(null)
    val listener = object : Player.Listener {
      override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) ended.countDown()
      }
      override fun onPlayerError(error: PlaybackException) {
        failure.set(error)
        ended.countDown()
      }
    }
    try {
      controller.addListener(listener)
      val ready = CountDownLatch(1)
      val readyListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
          if (playbackState == Player.STATE_READY) ready.countDown()
        }
      }
      controller.addListener(readyListener)
      controller.setMediaItem(MediaItem.fromUri(Uri.fromFile(fixture)))
      controller.prepare()
      assertTrue("Media3 did not become ready for $fileName", ready.await(15, TimeUnit.SECONDS))
      if (controller.duration > 250L) {
        controller.seekTo(150L)
        assertTrue("Seek position was not applied for $fileName", controller.currentPosition >= 100L)
      }
      controller.removeListener(readyListener)
      controller.play()
      assertTrue("Media3 did not finish local fixture: $fileName", ended.await(20, TimeUnit.SECONDS))
      assertNull("Media3 playback error for $fileName: ${failure.get()?.message}", failure.get())
      assertEquals(Player.STATE_ENDED, controller.playbackState)
    } finally {
      controller.removeListener(listener)
      MediaController.releaseFuture(future)
      fixture.delete()
    }
  }
}
