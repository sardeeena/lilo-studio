package com.example.data.local.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiloDatabaseTest {

  @get:Rule val tempFolder = TemporaryFolder()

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
  fun `folder media order is persisted independently of import date`() = runTest {
    val dao = database.mediaItemDao()
    val treeUri = "content://tree/live-set"
    val first = dao.insertIgnore(sampleAudio(uri = "content://audio/folder-a").copy(sourceTreeUri = treeUri))
    val second = dao.insertIgnore(sampleVideo(uri = "content://video/folder-b").copy(sourceTreeUri = treeUri))

    dao.reorderFolderMedia(treeUri, listOf(second, first))

    assertEquals(0, dao.getById(second)?.folderOrder)
    assertEquals(1, dao.getById(first)?.folderOrder)
  }

  @Test
  fun `upsertPreservingIdentity updates metadata without breaking playlist entries`() = runTest {
    val mediaDao = database.mediaItemDao()
    val playlistDao = database.playlistDao()

    val originalId = mediaDao.upsertPreservingIdentity(sampleAudio(duration = 100_000L))
    val playlistId =
      playlistDao.insertPlaylist(
        PlaylistEntity(name = "Preserve Test", createdAt = 1_000L, updatedAt = 1_000L)
      )
    playlistDao.appendMediaToPlaylist(playlistId, listOf(originalId), timestamp = 1_000L)

    val updatedId =
      mediaDao.upsertPreservingIdentity(
        sampleAudio(duration = 222_000L, artist = "Updated Artist").copy(
          thumbnailPath = "/tmp/thumb.jpg",
          folderPath = "Live Set/Encore",
        )
      )

    assertEquals(originalId, updatedId)
    val stored = mediaDao.getById(originalId)
    assertEquals(222_000L, stored?.duration)
    assertEquals("Updated Artist", stored?.artist)
    assertEquals("/tmp/thumb.jpg", stored?.thumbnailPath)
    assertEquals("Live Set/Encore", stored?.folderPath)

    val entries = playlistDao.observePlaylistEntries(playlistId).first()
    assertEquals(1, entries.size)
    assertEquals(originalId, entries.first().media.id)
    assertEquals(222_000L, entries.first().media.duration)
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

    val entryIds =
      playlistDao.appendMediaToPlaylist(playlistId, listOf(audioId, videoId, audioId), timestamp = 3_000L)
    assertEquals(3, entryIds.size)
    assertEquals(3, entryIds.distinct().size)

    val summary = playlistDao.observePlaylistSummaries().first().first()
    assertEquals(3, summary.entryCount)
    assertEquals(2, summary.audioCount)
    assertEquals(1, summary.videoCount)
    assertEquals(185_000L + 420_000L + 185_000L, summary.totalDuration)

    val reorderedIds = listOf(entryIds[2], entryIds[1], entryIds[0])
    playlistDao.reorderPlaylistEntries(playlistId, reorderedIds, updatedAt = 4_000L)

    val reordered = playlistDao.observePlaylistEntries(playlistId).first()
    assertEquals(reorderedIds, reordered.map { it.entry.id })
    assertEquals(
      listOf(MediaType.AUDIO, MediaType.VIDEO, MediaType.AUDIO),
      reordered.map { it.media.mediaType },
    )
    assertEquals(listOf(0, 1, 2), reordered.map { it.entry.position })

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

    database.historyDao().clearResumePositions()
    assertTrue(database.historyDao().observeContinueWatching().first().isEmpty())
    val historyAfterResumeReset = database.historyDao().observeHistory().first()
    assertEquals(1, historyAfterResumeReset.first { it.media.id == audioId }.history.playCount)
    assertEquals(2, historyAfterResumeReset.first { it.media.id == videoId }.history.playCount)
  }

  @Test
  fun `clear library removes indexed media and dependent records but preserves playlists`() = runTest {
    val mediaDao = database.mediaItemDao()
    val folderDao = database.mediaFolderDao()
    val playlistDao = database.playlistDao()
    val playbackDao = database.playbackStateDao()

    val audioId = mediaDao.insertIgnore(sampleAudio().copy(sourceTreeUri = "content://tree/music"))
    folderDao.upsertFolder(
      MediaFolderEntity(treeUri = "content://tree/music", displayName = "Music", addedAt = 1_000L)
    )
    val playlistId = playlistDao.insertPlaylist(
      PlaylistEntity(name = "Keep this playlist", createdAt = 1_000L, updatedAt = 1_000L)
    )
    playlistDao.appendMediaToPlaylist(playlistId, listOf(audioId), timestamp = 1_000L)
    database.favoriteDao().addFavorite(FavoriteEntity(mediaId = audioId, createdAt = 1_000L))
    database.historyDao().upsertHistory(
      PlaybackHistoryEntity(mediaId = audioId, lastPlayedAt = 1_000L, lastPosition = 12_000L, playCount = 1)
    )
    playbackDao.insertQueueEntries(
      listOf(QueueEntryEntity(mediaId = audioId, position = 0, addedAt = 1_000L))
    )

    mediaDao.clearAllMedia()
    folderDao.clearAllFolders()

    assertTrue(mediaDao.observeAllMedia().first().isEmpty())
    assertTrue(folderDao.observeAllFolders().first().isEmpty())
    assertTrue(database.favoriteDao().observeFavorites().first().isEmpty())
    assertTrue(database.historyDao().observeHistory().first().isEmpty())
    assertTrue(playbackDao.observeQueue().first().isEmpty())
    assertTrue(playlistDao.observePlaylistEntries(playlistId).first().isEmpty())
    assertNotNull(playlistDao.getPlaylistById(playlistId))
  }

  @Test
  fun `migration 1 through 4 preserves existing media, playlists, and adds nested folder paths`() = runTest {
    val dbFile = File(tempFolder.newFolder(), "migration_test.db")
    val v1SchemaFile = findSchemaFile(version = 1)
    assertNotNull("Expected exported v1 schema 1.json", v1SchemaFile)

    val v1Json = JSONObject(v1SchemaFile!!.readText()).getJSONObject("database")
    val v1Entities = v1Json.getJSONArray("entities")

    // Create v1 SQLite database using exact exported v1 DDL and seed sample v1 records
    val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
    rawDb.execSQL("PRAGMA foreign_keys=ON;")
    for (i in 0 until v1Entities.length()) {
      val entity = v1Entities.getJSONObject(i)
      val tableName = entity.getString("tableName")
      val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
      rawDb.execSQL(createSql)
      val indices = entity.optJSONArray("indices")
      if (indices != null) {
        for (j in 0 until indices.length()) {
          val indexSql =
            indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tableName)
          rawDb.execSQL(indexSql)
        }
      }
    }
    rawDb.execSQL(
      """
      INSERT INTO media_items (id, content_uri, display_name, media_type, mime_type, duration, size, date_added, last_modified, availability_status, width, height, artist, album, track_title, source_tree_uri)
      VALUES (7, 'content://audio/v1', 'LegacyTrack.mp3', 'AUDIO', 'audio/mpeg', 90000, 4096, 1000, 1000, 'AVAILABLE', 0, 0, 'Artist', 'Album', 'Legacy', NULL)
      """.trimIndent()
    )
    rawDb.execSQL(
      "INSERT INTO playlists (id, name, created_at, updated_at, repeat_mode, shuffle_preference) VALUES (3, 'Legacy Playlist', 1000, 1000, 'OFF', 0)"
    )
    rawDb.execSQL(
      "INSERT INTO playlist_entries (id, playlist_id, media_id, position, added_at) VALUES (11, 3, 7, 0, 1000)"
    )
    rawDb.version = 1
    rawDb.close()

    // Open through Room v4 with the registered 1→2→3→4 migrations
    val migratedDb =
      Room.databaseBuilder(context, LiloDatabase::class.java, dbFile.absolutePath)
        .allowMainThreadQueries()
        .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
        .build()

    try {
      val migratedItem = migratedDb.mediaItemDao().getById(7L)
      assertNotNull(migratedItem)
      assertEquals("LegacyTrack.mp3", migratedItem?.displayName)
      assertNull(migratedItem?.thumbnailPath)
      assertEquals(0, migratedItem?.folderOrder)
      assertEquals("", migratedItem?.folderPath)

      val entries = migratedDb.playlistDao().observePlaylistEntries(3L).first()
      assertEquals(1, entries.size)
      assertEquals(7L, entries.first().media.id)

      val folderId =
        migratedDb.mediaFolderDao().upsertFolder(
          MediaFolderEntity(
            treeUri = "content://tree/music",
            displayName = "Music",
            addedAt = 2_000L,
          )
        )
      assertTrue(folderId > 0L)
    } finally {
      migratedDb.close()
    }
  }

  @Test
  fun `exported Room schema v4 includes nested folder paths and live database tables`() {
    val schemaFile = findSchemaFile(version = 4)
    assertNotNull("Expected exported Room schema 4.json to exist", schemaFile)

    val schemaJson = schemaFile!!.readText()
    val root = JSONObject(schemaJson)
    val dbObj = root.getJSONObject("database")
    assertEquals(LiloDatabase.DATABASE_VERSION, dbObj.getInt("version"))
    assertTrue(dbObj.getString("identityHash").isNotBlank())

    val entities = dbObj.getJSONArray("entities")
    val exportedTables = buildSet {
      for (i in 0 until entities.length()) {
        add(entities.getJSONObject(i).getString("tableName"))
      }
    }
    assertEquals(
      setOf(
        "media_items",
        "media_folders",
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
    val mediaItemsSchema = (0 until entities.length()).map { entities.getJSONObject(it) }
      .first { it.getString("tableName") == "media_items" }
    val mediaItemColumns = mediaItemsSchema.getJSONArray("fields")
    assertTrue((0 until mediaItemColumns.length()).any {
      mediaItemColumns.getJSONObject(it).getString("columnName") == "folder_path"
    })

    val hashCursor = sqlite.query("SELECT identity_hash FROM room_master_table WHERE id = 42")
    assertTrue(hashCursor.moveToFirst())
    val liveIdentityHash = hashCursor.getString(0)
    hashCursor.close()
    assertTrue(liveIdentityHash.isNotBlank())
  }

  private fun findSchemaFile(version: Int): File? =
    listOf(
        File("schemas/com.example.data.local.db.LiloDatabase/$version.json"),
        File("app/schemas/com.example.data.local.db.LiloDatabase/$version.json"),
      )
      .firstOrNull { it.exists() }
}
