package com.example.di

import android.content.Context
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.example.data.local.db.LiloDatabase
import com.example.data.media.AndroidMediaMetadataExtractor
import com.example.data.media.DocumentTreeAccessor
import com.example.data.media.LocalThumbnailManager
import com.example.data.media.MediaLibraryScanner
import com.example.data.media.MediaMetadataExtractor
import com.example.data.media.SafDocumentTreeAccessor
import com.example.data.media.ThumbnailGenerator
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.liloPreferencesDataStore
import com.example.data.repository.LibraryRepository
import com.example.data.repository.PlaybackRepository
import com.example.data.repository.PlaylistRepository
import com.example.playback.Media3PlaybackController
import com.example.playback.PlaybackController
import com.example.playback.SessionPlaybackController

@OptIn(markerClass = [UnstableApi::class])
class AppContainer(context: Context) {

  private val appContext = context.applicationContext

  val database: LiloDatabase by lazy { LiloDatabase.create(appContext) }

  val userPreferencesRepository: UserPreferencesRepository by lazy {
    UserPreferencesRepository(appContext.liloPreferencesDataStore)
  }

  val documentAccessor: DocumentTreeAccessor by lazy {
    SafDocumentTreeAccessor(appContext.contentResolver)
  }

  val metadataExtractor: MediaMetadataExtractor by lazy {
    AndroidMediaMetadataExtractor(appContext.contentResolver)
  }

  val thumbnailGenerator: ThumbnailGenerator by lazy {
    LocalThumbnailManager(appContext, appContext.contentResolver)
  }

  val mediaLibraryScanner: MediaLibraryScanner by lazy {
    MediaLibraryScanner(
      mediaItemDao = database.mediaItemDao(),
      mediaFolderDao = database.mediaFolderDao(),
      documentAccessor = documentAccessor,
      metadataExtractor = metadataExtractor,
      thumbnailGenerator = thumbnailGenerator,
    )
  }

  val libraryRepository: LibraryRepository by lazy {
    LibraryRepository(
      mediaItemDao = database.mediaItemDao(),
      mediaFolderDao = database.mediaFolderDao(),
      favoriteDao = database.favoriteDao(),
      historyDao = database.historyDao(),
      scanner = mediaLibraryScanner,
      thumbnailGenerator = thumbnailGenerator,
      documentAccessor = documentAccessor,
      database = database,
    )
  }

  val playlistRepository: PlaylistRepository by lazy {
    PlaylistRepository(database.playlistDao())
  }

  val playbackRepository: PlaybackRepository by lazy {
    PlaybackRepository(database.playbackStateDao())
  }

  val playbackController: PlaybackController by lazy {
    // Robolectric has no real Android media-session service/binder. Keep UI tests
    // deterministic while physical devices always use the production Media3 engine.
    if (Build.FINGERPRINT.contains("robolectric", ignoreCase = true)) {
      SessionPlaybackController()
    } else {
      Media3PlaybackController(appContext)
    }
  }
}
