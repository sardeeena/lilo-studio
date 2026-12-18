package com.example

import android.app.Application
import com.example.di.AppContainer
import android.util.Log
import dev.ffmpegkit_maintained.ytdlp.YtDlp

class LiloApplication : Application() {

  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    runCatching { YtDlp.init(this) }
      .onFailure { Log.e("LiloStudio", "yt-dlp initialization failed", it) }
  }
}
