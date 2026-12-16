package com.example.data.local.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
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

  private lateinit var context: Context
  private lateinit var database: LiloDatabase

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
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

  private fun sampleAudio(
    uri: String = "content://media/external/audio/1",
    name: String = "Midnight_Session.flac",
    title: String = "Midnight Session",
    artist: String = "Lilo Collective",
    album: String = "Studio Sessions",
    duration: Long = 185_000L,
    dateAdded: Long = 1_000L,
  ) =
    MediaItemEntity(
      contentUri = uri,
      displayName = name,
      mediaType = MediaType.AUDIO,
      mimeType = "audio/flac",
      duration = duration,
      size = 32_000_000L,
      dateAdded = dateAdded,
      lastModified = dateAdded,
      artist = artist,
      album = album,
      trackTitle = title,
    )

  private fun sampleVideo(
    uri: String = "content://media/external/video/1",
    name: String = "Live_Set.mp4",
    duration: Long = 420_000L,
    width: Int = 1920,
    height: Int = 1080,
    dateAdded: Long = 2_000L,
  ) =
    MediaItemEntity(
      contentUri = uri,
      displayName = name,
      mediaType = MediaType.VIDEO,
      mimeType = "video/mp4",
      duration = duration,
      size = 95_000_000L,
      dateAdded = dateAdded,
      lastModified = dateAdded,
      width = width,
      height = height,
    )

  @Test
  fun `audio and video items can be inserted, filtered, and searched separately`() = runTest {
    val dao = database.mediaItemDao()

    val audioId = dao.insertIgnore(sampleAudio())
    val videoId = dao.insertIgnore(sampleVideo())

    val all = dao.observeAllMedia().first()
    val audioOnly = dao.observeAudioOnly().first()
    val videoOnly = dao.observeVideoOnly().first()

    assertEquals(2, all.size)
    assertEquals(listOf(audioId), audioOnly.map { it.id })
    assertEquals(listOf(videoId), videoOnly.map { it.id })

    assertEquals("Lilo Collective", dao.getById(audioId)?.artist)
    assertEquals(1920, dao.getByContentUri("content://media/external/video/1")?.width)

    assertEquals(1, dao.searchMedia("Collective").first().size)
    assertEquals(1, dao.searchMediaByType("Live", MediaType.VIDEO).first().size)
    assertEquals(0, dao.searchMediaByType("Live", MediaType.AUDIO).first().size)
  }

  @Test
  fun `mixed audio and video playlist supports duplicates and transactional reordering`() = runTest {
    val mediaDao = database.mediaItemDao()
    val playlistDao = database.playlistDao()

    val audioId = mediaDao.insertIgnore(sampleAudio())
    val videoId = mediaDao.insertIgnore(sampleVideo())

    val playlistId =
      playlistDao.insertPlaylist(
        PlaylistEntity(name = "Mixed Studio Set", createdAt = 1_000L, updatedAt = 1_000L)
      )

    // Add [audio, video, audio] to verify mixed types and duplicate entries
    val entryIds =
      playlistDao.appendMediaToPlaylist(playlistId, listOf(audioId, videoId, audioId), timestamp = 3_000L)
    assertEquals(3, entryIds.size)
    assertEquals(3, entryIds.distinct().size)

    val summary = playlistDao.observePlaylistSummaries().first().first()
    assertEquals(3, summary.entryCount)
    assertEquals(2, summary.audioCount)
    assertEquals(1, summary.videoCount)
    assertEquals(185_000L + 420_000L + 185_000L, summary.totalDuration)

    // Reorder mixed entries: [entry2 (audio), entry1 (video), entry0 (audio)]
    val reorderedIds = listOf(entryIds[2], entryIds[1], entryIds[0])
    playlistDao.reorderPlaylistEntries(playlistId, reorderedIds, updatedAt = 4_000L)

    val reordered = playlistDao.observePlaylistEntries(playlistId).first()
    assertEquals(reorderedIds, reordered.map { it.entry.id })
    assertEquals(
      listOf(MediaType.AUDIO, MediaType.VIDEO, MediaType.AUDIO),
      reordered.map { it.media.mediaType },
    )
    assertEquals(listOf(0, 1, 2), reordered.map { it.entry.position })

    // Remove video entry and verify contiguous re-indexing
    playlistDao.removeEntryAndReindex(playlistId, entryIds[1], updatedAt = 5_000L)
    val remaining = playlistDao.observePlaylistEntries(playlistId).first()
    assertEquals(2, remaining.size)
    assertEquals(listOf(0, 1), remaining.map { it.entry.position })
  }

  @Test
  fun `unified queue and playback state support both audio and video`() = runTest {
    val mediaDao = database.mediaItemDao()
    val playbackDao = database.playbackStateDao()
    val playlistDao = database.playlistDao()

    val audioId = mediaDao.insertIgnore(sampleAudio())
    val videoId = mediaDao.insertIgnore(sampleVideo())
    val playlistId =
      playlistDao.insertPlaylist(
        PlaylistEntity(name = "Queue Source", createdAt = 1_000L, updatedAt = 1_000L)
      )

    val queueIds =
      playbackDao.insertQueueEntries(
        listOf(
          QueueEntryEntity(mediaId = audioId, position = 0, addedAt = 1_000L),
          QueueEntryEntity(mediaId = videoId, position = 1, addedAt = 1_001L),
        )
      )

    val queue = playbackDao.observeQueue().first()
    assertEquals(2, queue.size)
    assertEquals(MediaType.AUDIO, queue[0].media.mediaType)
    assertEquals(MediaType.VIDEO, queue[1].media.mediaType)

    playbackDao.upsertPlaybackState(
      PlaybackStateEntity(
        activePlaylistId = playlistId,
        currentEntryId = queueIds[1],
        currentPosition = 15_500L,
        repeatMode = RepeatMode.ALL,
        shuffleEnabled = true,
        playbackSpeed = 1.25f,
      )
    )

    val saved = playbackDao.getPlaybackState()
    assertNotNull(saved)
    assertEquals(playlistId, saved?.activePlaylistId)
    assertEquals(queueIds[1], saved?.currentEntryId)
    assertEquals(15_500L, saved?.currentPosition)

    playlistDao.deletePlaylist(playlistId)
    val afterPlaylistDelete = playbackDao.getPlaybackState()
    assertNull(afterPlaylistDelete?.activePlaylistId)
    assertEquals(queueIds[1], afterPlaylistDelete?.currentEntryId)
  }

  @Test
  fun `favorites and playback history work for both audio and video`() = runTest {
    val mediaDao = database.mediaItemDao()
    val audioId = mediaDao.insertIgnore(sampleAudio())
    val videoId = mediaDao.insertIgnore(sampleVideo())

    database.favoriteDao().addFavorite(FavoriteEntity(mediaId = audioId, createdAt = 2_000L))
    database.favoriteDao().addFavorite(FavoriteEntity(mediaId = videoId, createdAt = 2_500L))

    database.historyDao().upsertHistory(
      PlaybackHistoryEntity(
        mediaId = audioId,
        lastPlayedAt = 3_000L,
        lastPosition = 30_000L,
        playCount = 1,
      )
    )
    database.historyDao().upsertHistory(
      PlaybackHistoryEntity(
        mediaId = videoId,
        lastPlayedAt = 4_000L,
        lastPosition = 45_000L,
        playCount = 2,
      )
    )

    val favorites = database.favoriteDao().observeFavorites().first()
    assertEquals(2, favorites.size)
    assertTrue(favorites.any { it.media.mediaType == MediaType.AUDIO })
    assertTrue(favorites.any { it.media.mediaType == MediaType.VIDEO })

    val continuePlaying = database.historyDao().observeContinueWatching().first()
    assertEquals(2, continuePlaying.size)
    assertEquals(videoId, continuePlaying.first().media.id)
    assertTrue(database.favoriteDao().observeIsFavorite(audioId).first())
    assertTrue(database.favoriteDao().observeIsFavorite(videoId).first())
  }

  @Test
  fun `exported Room schema matches live database tables and identity hash`() {
    val schemaFile =
      listOf(
          java.io.File("schemas/com.example.data.local.db.LiloDatabase/1.json"),
          java.io.File("app/schemas/com.example.data.local.db.LiloDatabase/1.json"),
        )
        .firstOrNull { it.exists() }
    assertNotNull("Expected exported Room schema 1.json to exist", schemaFile)

    val schemaJson = schemaFile!!.readText()
    val root = JSONObject(schemaJson)
    val dbObj = root.getJSONObject("database")
    assertEquals(LiloDatabase.DATABASE_VERSION, dbObj.getInt("version"))
    val exportedIdentityHash = dbObj.getString("identityHash")

    val entities = dbObj.getJSONArray("entities")
    val exportedTables = buildSet {
      for (i in 0 until entities.length()) {
        add(entities.getJSONObject(i).getString("tableName"))
      }
    }
    assertEquals(
      setOf(
        "media_items",
        "playlists",
        "playlist_entries",
        "queue_entries",
        "playback_state",
        "favorites",
        "playback_history",
      ),
      exportedTables,
    )

    val sqlite = database.openHelper.writableDatabase
    val tablesCursor = sqlite.query("SELECT name FROM sqlite_master WHERE type='table'")
    val liveTables = buildSet {
      while (tablesCursor.moveToNext()) {
        add(tablesCursor.getString(0))
      }
    }
    tablesCursor.close()
    assertTrue(liveTables.containsAll(exportedTables))

    val hashCursor = sqlite.query("SELECT identity_hash FROM room_master_table WHERE id = 42")
    assertTrue(hashCursor.moveToFirst())
    val liveIdentityHash = hashCursor.getString(0)
    hashCursor.close()
    assertEquals(exportedIdentityHash, liveIdentityHash)
  }
}
