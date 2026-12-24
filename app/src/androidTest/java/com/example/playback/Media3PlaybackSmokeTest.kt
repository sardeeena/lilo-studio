package com.example.playback

import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.view.LayoutInflater
import android.view.SurfaceView
import android.net.Uri
import android.os.Looper
import android.util.Base64
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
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


  @Test fun fullscreenVideoViewUsesSurfaceViewAndRetainsSubtitleLayer() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val context = instrumentation.targetContext
    val playerView = AtomicReference<PlayerView>()
    instrumentation.runOnMainSync {
      playerView.set(
        LayoutInflater.from(context).inflate(
          com.example.R.layout.lilo_player_view_texture,
          null,
        ) as PlayerView
      )
    }
    assertTrue("PiP-compatible SurfaceView is required", playerView.get().videoSurfaceView is SurfaceView)
    assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FIT, playerView.get().resizeMode)
    assertTrue("Subtitle overlay must remain available", playerView.get().subtitleView != null)
  }

  @Test fun activityHandlesOrientationAndScreenSizeChangesWithoutRecreatingPlaybackHost() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val activityInfo = context.packageManager.getActivityInfo(
      ComponentName(context, com.example.MainActivity::class.java),
      0,
    )
    assertTrue((activityInfo.configChanges and ActivityInfo.CONFIG_ORIENTATION) != 0)
    assertTrue((activityInfo.configChanges and ActivityInfo.CONFIG_SCREEN_SIZE) != 0)
    assertTrue((activityInfo.configChanges and ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE) != 0)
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
    ).setApplicationLooper(Looper.getMainLooper()).buildAsync()
    val controller = future.get(15, TimeUnit.SECONDS)
    val ended = CountDownLatch(1)
    val failure = AtomicReference<PlaybackException?>(null)
    val finalState = AtomicInteger(Player.STATE_IDLE)
    val durationMs = AtomicLong(0L)
    val listener = object : Player.Listener {
      override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) { finalState.set(playbackState); ended.countDown() }
      }
      override fun onPlayerError(error: PlaybackException) {
        failure.set(error)
        ended.countDown()
      }
    }
    val ready = CountDownLatch(1)
    val readyListener = object : Player.Listener {
      override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_READY) {
          durationMs.set(controller.duration)
          ready.countDown()
        }
      }
    }
    try {
      instrumentation.runOnMainSync {
        controller.addListener(listener)
        controller.addListener(readyListener)
        controller.setMediaItem(MediaItem.fromUri(Uri.fromFile(fixture)))
        controller.prepare()
      }
      assertTrue("Media3 did not become ready for $fileName", ready.await(15, TimeUnit.SECONDS))
      if (durationMs.get() > 250L) {
        val seekPosition = AtomicLong(0L)
        instrumentation.runOnMainSync {
          controller.seekTo(150L)
          seekPosition.set(controller.currentPosition)
        }
        assertTrue("Seek position was not applied for $fileName", seekPosition.get() >= 100L)
      }
      instrumentation.runOnMainSync { controller.play() }
      assertTrue("Media3 did not finish local fixture: $fileName", ended.await(20, TimeUnit.SECONDS))
      assertNull("Media3 playback error for $fileName: ${failure.get()?.message}", failure.get())
      assertEquals(Player.STATE_ENDED, finalState.get())
    } finally {
      instrumentation.runOnMainSync {
        controller.removeListener(listener)
        controller.removeListener(readyListener)
        MediaController.releaseFuture(future)
      }
      fixture.delete()
    }
  }
}
