package com.example.data.repository

import com.example.data.local.db.FavoriteDao
import com.example.data.local.db.FavoriteEntity
import com.example.data.local.db.FavoriteWithVideo
import com.example.data.local.db.HistoryDao
import com.example.data.local.db.HistoryWithVideo
import com.example.data.local.db.VideoDao
import com.example.data.local.db.VideoEntity
import kotlinx.coroutines.flow.Flow

class LibraryRepository(
  private val videoDao: VideoDao,
  private val favoriteDao: FavoriteDao,
  private val historyDao: HistoryDao,
) {
  val allVideos: Flow<List<VideoEntity>> = videoDao.observeAllVideos()
  val recentlyAdded: Flow<List<VideoEntity>> = videoDao.observeRecentlyAdded()
  val favorites: Flow<List<FavoriteWithVideo>> = favoriteDao.observeFavorites()
  val history: Flow<List<HistoryWithVideo>> = historyDao.observeHistory()
  val continueWatching: Flow<List<HistoryWithVideo>> = historyDao.observeContinueWatching()
  val recentlyPlayed: Flow<List<HistoryWithVideo>> = historyDao.observeRecentlyPlayed()

  suspend fun toggleFavorite(videoId: Long, isFavorite: Boolean, now: Long = System.currentTimeMillis()) {
    if (isFavorite) {
      favoriteDao.removeFavorite(videoId)
    } else {
      favoriteDao.addFavorite(FavoriteEntity(videoId = videoId, createdAt = now))
    }
  }

  suspend fun clearHistory() = historyDao.clearHistory()
}
