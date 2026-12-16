package com.example.data.repository

import com.example.data.local.db.FavoriteDao
import com.example.data.local.db.FavoriteEntity
import com.example.data.local.db.FavoriteWithMedia
import com.example.data.local.db.HistoryDao
import com.example.data.local.db.HistoryWithMedia
import com.example.data.local.db.LibraryMediaFilter
import com.example.data.local.db.MediaItemDao
import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import kotlinx.coroutines.flow.Flow

class LibraryRepository(
  private val mediaItemDao: MediaItemDao,
  private val favoriteDao: FavoriteDao,
  private val historyDao: HistoryDao,
) {
  val allMedia: Flow<List<MediaItemEntity>> = mediaItemDao.observeAllMedia()
  val audioMedia: Flow<List<MediaItemEntity>> = mediaItemDao.observeAudioOnly()
  val videoMedia: Flow<List<MediaItemEntity>> = mediaItemDao.observeVideoOnly()
  val recentlyAdded: Flow<List<MediaItemEntity>> = mediaItemDao.observeRecentlyAdded()
  val favorites: Flow<List<FavoriteWithMedia>> = favoriteDao.observeFavorites()
  val history: Flow<List<HistoryWithMedia>> = historyDao.observeHistory()
  val continueWatching: Flow<List<HistoryWithMedia>> = historyDao.observeContinueWatching()
  val recentlyPlayed: Flow<List<HistoryWithMedia>> = historyDao.observeRecentlyPlayed()

  fun observeMedia(filter: LibraryMediaFilter): Flow<List<MediaItemEntity>> =
    when (filter) {
      LibraryMediaFilter.ALL -> allMedia
      LibraryMediaFilter.AUDIO -> audioMedia
      LibraryMediaFilter.VIDEO -> videoMedia
    }

  fun searchMedia(query: String, filter: LibraryMediaFilter = LibraryMediaFilter.ALL): Flow<List<MediaItemEntity>> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return observeMedia(filter)
    return when (filter) {
      LibraryMediaFilter.ALL -> mediaItemDao.searchMedia(trimmed)
      LibraryMediaFilter.AUDIO -> mediaItemDao.searchMediaByType(trimmed, MediaType.AUDIO)
      LibraryMediaFilter.VIDEO -> mediaItemDao.searchMediaByType(trimmed, MediaType.VIDEO)
    }
  }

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

  suspend fun clearHistory() = historyDao.clearHistory()
}
