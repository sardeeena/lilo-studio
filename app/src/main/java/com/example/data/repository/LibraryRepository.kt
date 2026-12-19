package com.example.data.repository

import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import com.example.data.local.db.FavoriteDao
import com.example.data.local.db.FavoriteEntity
import com.example.data.local.db.FavoriteWithMedia
import com.example.data.local.db.HistoryDao
import com.example.data.local.db.HistoryWithMedia
import com.example.data.local.db.LibraryMediaFilter
import com.example.data.local.db.MediaFolderDao
import com.example.data.local.db.MediaFolderEntity
import com.example.data.local.db.LiloDatabase
import com.example.data.local.db.MediaItemDao
import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.data.local.db.PlaybackHistoryEntity
import com.example.data.media.DocumentTreeAccessor
import com.example.data.media.MediaLibraryScanner
import com.example.data.media.ScanProgress
import com.example.data.media.ThumbnailGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.room.withTransaction

class LibraryRepository(
  private val mediaItemDao: MediaItemDao,
  private val mediaFolderDao: MediaFolderDao,
  private val favoriteDao: FavoriteDao,
  private val historyDao: HistoryDao,
  private val scanner: MediaLibraryScanner? = null,
  private val thumbnailGenerator: ThumbnailGenerator? = null,
  private val documentAccessor: DocumentTreeAccessor? = null,
  private val database: LiloDatabase? = null,
) {
  val allMedia: Flow<List<MediaItemEntity>> = mediaItemDao.observeAllMedia()
  val audioMedia: Flow<List<MediaItemEntity>> = mediaItemDao.observeAudioOnly()
  val videoMedia: Flow<List<MediaItemEntity>> = mediaItemDao.observeVideoOnly()
  val recentlyAdded: Flow<List<MediaItemEntity>> = mediaItemDao.observeRecentlyAdded()
  val folders: Flow<List<MediaFolderEntity>> = mediaFolderDao.observeAllFolders()
  val favorites: Flow<List<FavoriteWithMedia>> = favoriteDao.observeFavorites()
  val history: Flow<List<HistoryWithMedia>> = historyDao.observeHistory()
  val continueWatching: Flow<List<HistoryWithMedia>> = historyDao.observeContinueWatching()
  val recentlyPlayed: Flow<List<HistoryWithMedia>> = historyDao.observeRecentlyPlayed()

  val scanProgress: StateFlow<ScanProgress>? = scanner?.scanProgress

  private val historyMutex = Mutex()

  fun observeMedia(filter: LibraryMediaFilter): Flow<List<MediaItemEntity>> =
    when (filter) {
      LibraryMediaFilter.ALL -> allMedia
      LibraryMediaFilter.AUDIO -> audioMedia
      LibraryMediaFilter.VIDEO -> videoMedia
    }

  fun searchMedia(
    query: String,
    filter: LibraryMediaFilter = LibraryMediaFilter.ALL,
  ): Flow<List<MediaItemEntity>> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return observeMedia(filter)
    return when (filter) {
      LibraryMediaFilter.ALL -> mediaItemDao.searchMedia(trimmed)
      LibraryMediaFilter.AUDIO -> mediaItemDao.searchMediaByType(trimmed, MediaType.AUDIO)
      LibraryMediaFilter.VIDEO -> mediaItemDao.searchMediaByType(trimmed, MediaType.VIDEO)
    }
  }

  fun launchFolderImport(scope: CoroutineScope, treeUri: Uri) {
    scanner?.launchFolderImport(scope, treeUri)
  }

  fun launchDocumentsImport(scope: CoroutineScope, uris: List<Uri>) {
    if (uris.isNotEmpty()) {
      scanner?.launchDocumentsImport(scope, uris)
    }
  }

  suspend fun importDocumentsNow(uris: List<Uri>): ScanProgress? =
    if (uris.isEmpty()) null else scanner?.importDocuments(uris)

  suspend fun importFolderNow(treeUri: Uri): ScanProgress? =
    scanner?.importFolder(treeUri)

  suspend fun getBySourceTreeUri(treeUri: String): List<MediaItemEntity> =
    mediaItemDao.getBySourceTreeUri(treeUri)

  fun launchRescanAll(scope: CoroutineScope) {
    scanner?.launchRescanAll(scope)
  }

  fun cancelScan() {
    scanner?.cancelScan()
  }

  suspend fun removeFolderReference(folderId: Long) {
    val folder = mediaFolderDao.getById(folderId) ?: return
    database?.withTransaction {
      mediaItemDao.deleteBySourceTreeUri(folder.treeUri)
      mediaFolderDao.deleteById(folderId)
    } ?: run {
      mediaItemDao.deleteBySourceTreeUri(folder.treeUri)
      mediaFolderDao.deleteById(folderId)
    }
    documentAccessor?.releasePersistedReadPermission(Uri.parse(folder.treeUri))
  }

  suspend fun clearIndexedLibrary() {
    // Release the app's persisted read grants as well as deleting its index.
    // The media files themselves are never deleted from device storage.
    database?.withTransaction {
      mediaItemDao.clearAllMedia()
      mediaFolderDao.clearAllFolders()
    } ?: run {
      mediaItemDao.clearAllMedia()
      mediaFolderDao.clearAllFolders()
    }
    documentAccessor?.releaseAllPersistedReadPermissions()
  }

  suspend fun reorderFolderMedia(treeUri: String, orderedMediaIds: List<Long>) {
    mediaItemDao.reorderFolderMedia(treeUri = treeUri, orderedMediaIds = orderedMediaIds)
  }

  suspend fun loadThumbnailBitmap(path: String): ImageBitmap? =
    thumbnailGenerator?.loadThumbnailBitmap(path)

  suspend fun getById(mediaId: Long): MediaItemEntity? = mediaItemDao.getById(mediaId)

  suspend fun getByContentUri(contentUri: String): MediaItemEntity? =
    mediaItemDao.getByContentUri(contentUri)

  suspend fun toggleFavorite(
    mediaId: Long,
    isFavorite: Boolean,
    now: Long = System.currentTimeMillis(),
  ) {
    if (isFavorite) {
      favoriteDao.removeFavorite(mediaId)
    } else {
      favoriteDao.addFavorite(FavoriteEntity(mediaId = mediaId, createdAt = now))
    }
  }

  suspend fun playbackPosition(mediaId: Long): Long =
    historyDao.getHistoryForMedia(mediaId)?.lastPosition ?: 0L

  suspend fun recordPlayback(
    mediaId: Long,
    positionMs: Long,
    incrementPlayCount: Boolean,
    now: Long = System.currentTimeMillis(),
  ) = historyMutex.withLock {
    val previous = historyDao.getHistoryForMedia(mediaId)
    historyDao.upsertHistory(
      PlaybackHistoryEntity(
        mediaId = mediaId,
        lastPlayedAt = now,
        lastPosition = positionMs.coerceAtLeast(0L),
        playCount = (previous?.playCount ?: 0) + if (incrementPlayCount) 1 else 0,
      )
    )
  }

  suspend fun clearResumePositions() = historyDao.clearResumePositions()

  suspend fun clearHistory() = historyDao.clearHistory()
}
