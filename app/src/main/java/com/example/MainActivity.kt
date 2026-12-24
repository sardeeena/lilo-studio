package com.example

import android.os.Bundle
import android.content.res.Configuration
import android.app.PictureInPictureParams
import android.util.Rational
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.example.ui.MainViewModel
import com.example.playback.shouldAutoEnterPictureInPicture
import com.example.ui.components.LiloStudioRoot
import com.example.ui.theme.LiloStudioTheme
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.notifications.ComplimentNotificationWorker
import java.util.concurrent.TimeUnit

@OptIn(markerClass = [UnstableApi::class])
class MainActivity : ComponentActivity() {
  @Volatile private var videoPlayingForPip = false
  @Volatile private var videoAvailableForPip = false
  @Volatile private var videoAspectRatio = Rational(16, 9)
  var isInPipMode by mutableStateOf(false)
    private set

  override fun onUserLeaveHint() {
    super.onUserLeaveHint()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      shouldAutoEnterPictureInPicture(
        sdkInt = Build.VERSION.SDK_INT,
        isVideo = videoAvailableForPip,
        isPlaying = videoPlayingForPip,
        alreadyInPictureInPicture = isInPipMode,
      )
    ) {
      runCatching { enterPictureInPictureMode(buildPipParams()) }
    }
  }

  /** Allow the player controls to request PiP directly instead of relying only on Home gestures. */
  fun enterPictureInPictureFromPlayer() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      Toast.makeText(this, "Picture-in-picture requires Android 8.0 or newer.", Toast.LENGTH_SHORT).show()
      return
    }
    if (!videoAvailableForPip || isInPipMode) return
    val entered = runCatching { enterPictureInPictureMode(buildPipParams()) }.getOrDefault(false)
    if (!entered) {
      Toast.makeText(this, "Could not open picture-in-picture on this device. Check Android's PiP permission for Lilo Studio.", Toast.LENGTH_SHORT).show()
    }
  }

  override fun onPictureInPictureModeChanged(
    isInPictureInPictureMode: Boolean,
    newConfig: Configuration,
  ) {
    super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
    isInPipMode = isInPictureInPictureMode
  }

  @androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
  private fun buildPipParams(): PictureInPictureParams {
    val builder = PictureInPictureParams.Builder().setAspectRatio(videoAspectRatio)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      builder.setAutoEnterEnabled(videoPlayingForPip)
      builder.setSeamlessResizeEnabled(true)
    }
    return builder.build()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val container = (application as LiloApplication).container
    setContent {
      val mainViewModel: MainViewModel = viewModel(factory = MainViewModel.factory(container))
      val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
      val context = LocalContext.current
      val hasCurrentVideo = uiState.currentQueueItem?.media?.mediaType == com.example.data.local.db.MediaType.VIDEO
      val isPlayingVideo = hasCurrentVideo && (uiState.isPlaying || uiState.isPlaybackBuffering)
      SideEffect {
        videoAvailableForPip = hasCurrentVideo
        videoPlayingForPip = isPlayingVideo
        val media = uiState.currentQueueItem?.media
        val width = media?.width ?: 0
        val height = media?.height ?: 0
        val ratio = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else (16f / 9f)
        videoAspectRatio = if (width > 0 && height > 0 && ratio in (1f / 2.39f)..2.39f) Rational(width, height) else Rational(16, 9)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) setPictureInPictureParams(buildPipParams())
      }
      DisposableEffect(mainViewModel, this@MainActivity) {
        val observer = LifecycleEventObserver { _, event ->
          if (event == Lifecycle.Event.ON_STOP) mainViewModel.onAppBackgrounded(isInPictureInPicture = isInPipMode)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
      }
      val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
      ) { granted ->
        if (!granted) Toast.makeText(context, "Notifications are disabled. You can enable them in Android Settings.", Toast.LENGTH_LONG).show()
      }

      val previousNotificationsEnabled = remember {
        mutableStateOf(uiState.preferences.complimentNotificationsEnabled)
      }
      LaunchedEffect(uiState.preferences.complimentNotificationsEnabled) {
        val enabled = uiState.preferences.complimentNotificationsEnabled
        // Do not initialize WorkManager on every clean launch when reminders are off.
        // Robolectric and lightweight app startup do not need its scheduler in this state.
        if (enabled) {
          val workManager = WorkManager.getInstance(context)
          val request = PeriodicWorkRequestBuilder<ComplimentNotificationWorker>(8, TimeUnit.HOURS)
            .setInitialDelay(1, TimeUnit.HOURS)
            .build()
          workManager.enqueueUniquePeriodicWork(
            "lilo_compliment_reminders",
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
          )
        } else if (previousNotificationsEnabled.value) {
          WorkManager.getInstance(context).cancelUniqueWork("lilo_compliment_reminders")
        }
        previousNotificationsEnabled.value = enabled
      }

      LiloStudioTheme(themeMode = uiState.preferences.themeMode) {
        LiloStudioRoot(
          uiState = uiState,
          viewModel = mainViewModel,
          onRequestNotificationPermission = {
            if (Build.VERSION.SDK_INT >= 33 &&
              ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          },
        )
      }
    }
  }
}
