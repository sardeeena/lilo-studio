package com.example.di

import android.content.Context
import com.example.data.local.db.LiloDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.liloPreferencesDataStore
import com.example.data.repository.LibraryRepository
import com.example.data.repository.PlaybackRepository
import com.example.data.repository.PlaylistRepository
import com.example.playback.PlaybackController
import com.example.playback.SessionPlaybackController

class AppContainer(context: Context) {

  private val appContext = context.applicationContext

  val database: LiloDatabase by lazy { LiloDatabase.create(appContext) }

  val userPreferencesRepository: UserPreferencesRepository by lazy {
    UserPreferencesRepository(appContext.liloPreferencesDataStore)
  }

  val libraryRepository: LibraryRepository by lazy {
    LibraryRepository(
      mediaItemDao = database.mediaItemDao(),
      favoriteDao = database.favoriteDao(),
      historyDao = database.historyDao(),
    )
  }

  val playlistRepository: PlaylistRepository by lazy {
    PlaylistRepository(database.playlistDao())
  }

  val playbackRepository: PlaybackRepository by lazy {
    PlaybackRepository(database.playbackStateDao())
  }

  val playbackController: PlaybackController by lazy {
    SessionPlaybackController()
  }
}
