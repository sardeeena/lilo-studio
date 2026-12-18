package com.example.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.DatabaseMigrations
import com.example.data.local.db.LiloDatabase
import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.data.local.db.RepeatMode
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
class PlaylistRepositoryTest {

  @get:Rule val tempFolder = TemporaryFolder()

  private lateinit var context: Context
  private lateinit var database: LiloDatabase
  private lateinit var repository: PlaylistRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database =
      Room.inMemoryDatabaseBuilder(context, LiloDatabase::class.java)
        .allowMainThreadQueries()
        .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
        .build()
    repository = PlaylistRepository(database.playlistDao())
  }

  @After
  fun tearDown() {
    database.close()
  }

  private suspend fun seedMedia(
    uri: String,
    name: String,
    type: MediaType,
    durationMs: Long,
  ): Long =
    database.mediaItemDao().insertIgnore(
      MediaItemEntity(
        contentUri = uri,
        displayName = name,
        mediaType = type,
        duration = durationMs,
        dateAdded = 1_000L,
        lastModified = 1_000L,
      )
    )

  @Test
  fun `validates playlist names for blank, max length, and case-insensitive uniqueness`() = runTest {
    val blank = repository.createPlaylist("   \n ")
    assertEquals(PlaylistMutationResult.ValidationError(PlaylistNameError.BLANK), blank)

    val tooLong = repository.createPlaylist("A".repeat(PlaylistNamePolicy.MAX_NAME_LENGTH + 1))
    assertEquals(PlaylistMutationResult.ValidationError(PlaylistNameError.TOO_LONG), tooLong)

    val first = repository.createPlaylist("Studio Mix")
    assertTrue(first is PlaylistMutationResult.Success)
    val firstId = (first as PlaylistMutationResult.Success).playlistId

    val duplicate = repository.createPlaylist("  studio mix ")
    assertEquals(PlaylistMutationResult.ValidationError(PlaylistNameError.DUPLICATE), duplicate)

    // Renaming to same name with different case is allowed for the same playlist
    val samePlaylistRename = repository.renamePlaylist(firstId, "STUDIO MIX")
    assertTrue(samePlaylistRename is PlaylistMutationResult.Success)

    val second = repository.createPlaylist("Video Reels") as PlaylistMutationResult.Success
    val renameConflict = repository.renamePlaylist(second.playlistId, "studio mix")
    assertEquals(PlaylistMutationResult.ValidationError(PlaylistNameError.DUPLICATE), renameConflict)
  }

  @Test
  fun `new empty playlists are immediately present in the visible summary stream`() = runTest {
    val created =
      repository.createPlaylist("Visible Empty Playlist") as PlaylistMutationResult.Success

    val summaries = repository.playlistSummaries.first()
    val summary = summaries.firstOrNull { it.playlist.id == created.playlistId }

    assertNotNull("Created playlist must appear even before media is added", summary)
    assertEquals("Visible Empty Playlist", summary?.playlist?.name)
    assertEquals(0, summary?.entryCount)
    assertEquals(0L, summary?.totalDuration)
    assertEquals(0, summary?.audioCount)
    assertEquals(0, summary?.videoCount)
  }

  @Test
  fun `crud lifecycle duplicate playlist and clear preserve library media`() = runTest {
    val audioId = seedMedia("content://a/1", "Track.flac", MediaType.AUDIO, 120_000L)
    val videoId = seedMedia("content://v/1", "Clip.mp4", MediaType.VIDEO, 240_000L)

    val created = repository.createPlaylist("Live Set", listOf(audioId, videoId))
    val playlistId = (created as PlaylistMutationResult.Success).playlistId

    repository.updatePlaylistPlaybackPrefs(playlistId, RepeatMode.ALL, shufflePreference = true)
    val copyId = repository.duplicatePlaylist(playlistId, now = 5_000L)
    assertNotNull(copyId)

    val copyPlaylist = repository.getPlaylistById(copyId!!)
    assertEquals("Live Set (Copy)", copyPlaylist?.name)
    assertEquals(RepeatMode.ALL, copyPlaylist?.repeatMode)
    assertEquals(true, copyPlaylist?.shufflePreference)

    val originalEntries = repository.getPlaylistEntriesSync(playlistId)
    val copiedEntries = repository.getPlaylistEntriesSync(copyId)
    assertEquals(listOf(audioId, videoId), copiedEntries.map { it.mediaId })
    // Copied entries have distinct stable entry IDs
    assertTrue(originalEntries.map { it.id }.intersect(copiedEntries.map { it.id }.toSet()).isEmpty())

    repository.clearPlaylist(playlistId, now = 6_000L)
    assertEquals(0, repository.getPlaylistEntriesSync(playlistId).size)
    assertEquals(2, repository.getPlaylistEntriesSync(copyId).size)
    assertNotNull(database.mediaItemDao().getById(audioId))

    repository.deletePlaylist(playlistId)
    assertNull(repository.getPlaylistById(playlistId))
  }

  @Test
  fun `supports duplicate media entries and removing one duplicate keeps the other`() = runTest {
    val audioId = seedMedia("content://a/dup", "Intro.mp3", MediaType.AUDIO, 60_000L)
    val videoId = seedMedia("content://v/dup", "Outro.mp4", MediaType.VIDEO, 90_000L)

    val playlistId =
      (repository.createPlaylist("Duplicates Set", listOf(audioId, videoId, audioId))
          as PlaylistMutationResult.Success)
        .playlistId

    val entries = repository.observePlaylistEntries(playlistId).first()
    assertEquals(3, entries.size)
    val firstDupEntryId = entries[0].entry.id
    val secondDupEntryId = entries[2].entry.id
    assertNotEquals(firstDupEntryId, secondDupEntryId)

    // Remove ONLY the first duplicate entry
    repository.removeEntry(playlistId, firstDupEntryId, now = 9_000L)

    val afterRemove = repository.observePlaylistEntries(playlistId).first()
    assertEquals(listOf(entries[1].entry.id, secondDupEntryId), afterRemove.map { it.entry.id })
    assertEquals(listOf(0, 1), afterRemove.map { it.entry.position })
    assertEquals(listOf(videoId, audioId), afterRemove.map { it.media.id })
  }

  @Test
  fun `transactional single and group reorders handle first middle last and preserve entry ids`() =
    runTest {
      val m1 = seedMedia("content://m/1", "1.mp3", MediaType.AUDIO, 10_000L)
      val m2 = seedMedia("content://m/2", "2.mp4", MediaType.VIDEO, 20_000L)
      val m3 = seedMedia("content://m/3", "3.mp3", MediaType.AUDIO, 30_000L)
      val m4 = seedMedia("content://m/4", "4.mp4", MediaType.VIDEO, 40_000L)
      val m5 = seedMedia("content://m/5", "5.mp3", MediaType.AUDIO, 50_000L)

      val playlistId =
        (repository.createPlaylist("Order Test", listOf(m1, m2, m3, m4, m5))
            as PlaylistMutationResult.Success)
          .playlistId
      val initialIds = repository.getPlaylistEntriesSync(playlistId).map { it.id }

      // Single move: first -> last
      repository.moveEntry(playlistId, fromIndex = 0, toIndex = 4, now = 2_000L)
      assertEquals(
        listOf(initialIds[1], initialIds[2], initialIds[3], initialIds[4], initialIds[0]),
        repository.getPlaylistEntriesSync(playlistId).map { it.id },
      )

      // Single move: last -> middle
      repository.moveEntry(playlistId, fromIndex = 4, toIndex = 2, now = 3_000L)
      assertEquals(
        listOf(initialIds[1], initialIds[2], initialIds[0], initialIds[3], initialIds[4]),
        repository.getPlaylistEntriesSync(playlistId).map { it.id },
      )

      // Group move to first: select [initialIds[2], initialIds[4]] -> move to index 0
      val group = setOf(initialIds[2], initialIds[4])
      repository.moveSelectedEntries(
        playlistId = playlistId,
        selectedEntryIds = group,
        targetIndex = 0,
        anchorFromIndex = 4,
        now = 4_000L,
      )
      val afterGroupFirst = repository.getPlaylistEntriesSync(playlistId)
      assertEquals(
        listOf(initialIds[2], initialIds[4], initialIds[1], initialIds[0], initialIds[3]),
        afterGroupFirst.map { it.id },
      )
      assertEquals(listOf(0, 1, 2, 3, 4), afterGroupFirst.map { it.position })

      // Group move to last: select [initialIds[2], initialIds[4]] -> move to index 4
      repository.moveSelectedEntries(
        playlistId = playlistId,
        selectedEntryIds = group,
        targetIndex = 4,
        anchorFromIndex = 0,
        now = 5_000L,
      )
      val afterGroupLast = repository.getPlaylistEntriesSync(playlistId)
      assertEquals(
        listOf(initialIds[1], initialIds[0], initialIds[3], initialIds[2], initialIds[4]),
        afterGroupLast.map { it.id },
      )
      assertEquals(listOf(0, 1, 2, 3, 4), afterGroupLast.map { it.position })
      assertEquals(5_000L, repository.getPlaylistById(playlistId)?.updatedAt)
    }

  @Test
  fun `rapid concurrent reorders maintain valid unique positions and persist across db reopen`() =
    runTest {
      val dbFile = File(tempFolder.newFolder(), "persist_order.db")
      val diskDb =
        Room.databaseBuilder(context, LiloDatabase::class.java, dbFile.absolutePath)
          .allowMainThreadQueries()
          .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
          .build()
      val diskRepo = PlaylistRepository(diskDb.playlistDao())

      val mediaIds =
        (1..6).map { idx ->
          diskDb.mediaItemDao().insertIgnore(
            MediaItemEntity(
              contentUri = "content://rapid/$idx",
              displayName = "Item_$idx.mp3",
              mediaType = if (idx % 2 == 0) MediaType.VIDEO else MediaType.AUDIO,
              duration = idx * 1_000L,
              dateAdded = idx.toLong(),
              lastModified = idx.toLong(),
            )
          )
        }
      val playlistId =
        (diskRepo.createPlaylist("Rapid Reorder", mediaIds) as PlaylistMutationResult.Success)
          .playlistId
      val entries = diskRepo.getPlaylistEntriesSync(playlistId).map { it.id }

      // Launch rapid concurrent reorders; Mutex + Room @Transaction guarantee clean positions
      val jobs =
        (0 until 10).map { step ->
          async {
            val rotated = entries.drop(step % entries.size) + entries.take(step % entries.size)
            diskRepo.reorderEntries(playlistId, rotated, now = 10_000L + step)
          }
        }
      jobs.awaitAll()

      val finalOrder = diskRepo.getPlaylistEntriesSync(playlistId)
      assertEquals(entries.size, finalOrder.size)
      assertEquals((0 until entries.size).toList(), finalOrder.map { it.position })
      assertEquals(entries.toSet(), finalOrder.map { it.id }.toSet())
      val savedIds = finalOrder.map { it.id }
      diskDb.close()

      // Reopen DB from disk and verify exact order restoration
      val reopenedDb =
        Room.databaseBuilder(context, LiloDatabase::class.java, dbFile.absolutePath)
          .allowMainThreadQueries()
          .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
          .build()
      try {
        val restored = reopenedDb.playlistDao().getPlaylistEntriesSync(playlistId)
        assertEquals(savedIds, restored.map { it.id })
        assertEquals((0 until entries.size).toList(), restored.map { it.position })
      } finally {
        reopenedDb.close()
      }
    }
}
