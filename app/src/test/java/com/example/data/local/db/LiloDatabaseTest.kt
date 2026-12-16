package com.example.data.local.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiloDatabaseTest {

  private lateinit var database: LiloDatabase

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    database =
      Room.inMemoryDatabaseBuilder(context, LiloDatabase::class.java)
        .allowMainThreadQueries()
        .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
        .build()
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun `playlist supports duplicate video entries and transactional reordering`() = runTest {
    val videoDao = database.videoDao()
    val playlistDao = database.playlistDao()

    val v1 =
      videoDao.insertIgnore(
        VideoEntity(
          contentUri = "content://media/external/video/1",
          displayName = "Intro.mp4",
          duration = 120_000L,
          size = 10_000_000L,
          mimeType = "video/mp4",
          width = 1920,
          height = 1080,
          dateAdded = 1_000L,
          lastModified = 1_000L,
        )
      )
    val v2 =
      videoDao.insertIgnore(
        VideoEntity(
          contentUri = "content://media/external/video/2",
          displayName = "Chorus.mkv",
          duration = 240_000L,
          size = 20_000_000L,
          mimeType = "video/x-matroska",
          width = 1920,
          height = 1080,
          dateAdded = 2_000L,
          lastModified = 2_000L,
        )
      )

    val playlistId =
      playlistDao.insertPlaylist(
        PlaylistEntity(name = "Studio Set", createdAt = 1_000L, updatedAt = 1_000L)
      )

    // Add v1 twice to verify duplicate entries are allowed with distinct IDs
    val entryIds = playlistDao.appendVideosToPlaylist(playlistId, listOf(v1, v2, v1), timestamp = 3_000L)
    assertEquals(3, entryIds.size)
    assertEquals(3, entryIds.distinct().size)

    val initialEntries = playlistDao.observePlaylistEntries(playlistId).first()
    assertEquals(listOf(v1, v2, v1), initialEntries.map { it.video.id })
    assertEquals(listOf(0, 1, 2), initialEntries.map { it.entry.position })

    // Reorder: move entry at position 2 to position 0
    val reorderedIds = listOf(entryIds[2], entryIds[0], entryIds[1])
    playlistDao.reorderPlaylistEntries(playlistId, reorderedIds, updatedAt = 4_000L)

    val reordered = playlistDao.observePlaylistEntries(playlistId).first()
    assertEquals(reorderedIds, reordered.map { it.entry.id })
    assertEquals(listOf(0, 1, 2), reordered.map { it.entry.position })

    // Remove middle entry and verify contiguous re-indexing
    playlistDao.removeEntryAndReindex(playlistId, entryIds[0], updatedAt = 5_000L)
    val afterRemoval = playlistDao.observePlaylistEntries(playlistId).first()
    assertEquals(2, afterRemoval.size)
    assertEquals(listOf(0, 1), afterRemoval.map { it.entry.position })
  }

  @Test
  fun `playback state preserves session and sets null on deleted playlist or queue entry`() = runTest {
    val videoId =
      database.videoDao().insertIgnore(
        VideoEntity(
          contentUri = "content://media/external/video/99",
          displayName = "Clip.mp4",
          duration = 60_000L,
          size = 5_000_000L,
          dateAdded = 1_000L,
          lastModified = 1_000L,
        )
      )
    val playlistId =
      database.playlistDao().insertPlaylist(
        PlaylistEntity(name = "Queue Source", createdAt = 1_000L, updatedAt = 1_000L)
      )
    val queueIds =
      database.playbackStateDao().insertQueueEntries(
        listOf(QueueEntryEntity(videoId = videoId, position = 0, addedAt = 1_000L))
      )

    database.playbackStateDao().upsertPlaybackState(
      PlaybackStateEntity(
        activePlaylistId = playlistId,
        currentEntryId = queueIds.first(),
        currentPosition = 15_500L,
        repeatMode = RepeatMode.ALL,
        shuffleEnabled = true,
        playbackSpeed = 1.25f,
      )
    )

    val saved = database.playbackStateDao().getPlaybackState()
    assertNotNull(saved)
    assertEquals(playlistId, saved?.activePlaylistId)
    assertEquals(queueIds.first(), saved?.currentEntryId)
    assertEquals(15_500L, saved?.currentPosition)

    database.playlistDao().deletePlaylist(playlistId)
    val afterPlaylistDelete = database.playbackStateDao().getPlaybackState()
    assertNull(afterPlaylistDelete?.activePlaylistId)
    assertEquals(queueIds.first(), afterPlaylistDelete?.currentEntryId)
  }

  @Test
  fun `favorites and playback history queries link to videos`() = runTest {
    val videoId =
      database.videoDao().insertIgnore(
        VideoEntity(
          contentUri = "content://media/external/video/7",
          displayName = "Concert.webm",
          duration = 300_000L,
          size = 50_000_000L,
          dateAdded = 1_000L,
          lastModified = 1_000L,
        )
      )

    database.favoriteDao().addFavorite(FavoriteEntity(videoId = videoId, createdAt = 2_000L))
    database.historyDao().upsertHistory(
      PlaybackHistoryEntity(
        videoId = videoId,
        lastPlayedAt = 3_000L,
        lastPosition = 45_000L,
        playCount = 2,
      )
    )

    val favorites = database.favoriteDao().observeFavorites().first()
    assertEquals(1, favorites.size)
    assertEquals("Concert.webm", favorites.first().video.displayName)

    val continueWatching = database.historyDao().observeContinueWatching().first()
    assertEquals(1, continueWatching.size)
    assertEquals(45_000L, continueWatching.first().history.lastPosition)
    assertTrue(database.favoriteDao().observeIsFavorite(videoId).first())
  }
}
