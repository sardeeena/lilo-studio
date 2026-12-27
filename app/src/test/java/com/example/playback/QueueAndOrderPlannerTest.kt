package com.example.playback

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.DatabaseMigrations
import com.example.data.local.db.LiloDatabase
import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.data.local.db.RepeatMode
import com.example.data.repository.PlaybackRepository
import com.example.data.repository.PlaylistMutationResult
import com.example.data.repository.PlaylistRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QueueAndOrderPlannerTest {

  private lateinit var database: LiloDatabase
  private lateinit var playlistRepository: PlaylistRepository
  private lateinit var playbackRepository: PlaybackRepository

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    database =
      Room.inMemoryDatabaseBuilder(context, LiloDatabase::class.java)
        .allowMainThreadQueries()
        .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
        .build()
    playlistRepository = PlaylistRepository(database.playlistDao())
    playbackRepository = PlaybackRepository(database.playbackStateDao())
  }

  @After
  fun tearDown() {
    database.close()
  }

  private suspend fun seedMedia(name: String, type: MediaType): Long =
    database.mediaItemDao().insertIgnore(
      MediaItemEntity(
        contentUri = "content://queue/$name",
        displayName = name,
        mediaType = type,
        duration = 60_000L,
        dateAdded = 1_000L,
        lastModified = 1_000L,
      )
    )

  @Test
  fun `queue supports append, play next, duplicate, remove, reorder and keeps saved playlist untouched`() =
    runTest {
      val m1 = seedMedia("One.mp3", MediaType.AUDIO)
      val m2 = seedMedia("Two.mp4", MediaType.VIDEO)
      val m3 = seedMedia("Three.mp3", MediaType.AUDIO)
      val m4 = seedMedia("Four.mp4", MediaType.VIDEO)

      val playlistId =
        (playlistRepository.createPlaylist("Saved Order", listOf(m1, m2, m3))
            as PlaylistMutationResult.Success)
          .playlistId
      val playlistEntries = playlistRepository.getPlaylistEntriesSync(playlistId)

      // Load playlist into separate queue
      val initialQueueIds =
        playbackRepository.replaceWithPlaylistEntries(playlistId, playlistEntries, startIndex = 0)
      assertEquals(3, initialQueueIds.size)

      var queue = playbackRepository.queue.first()
      assertEquals(
        playlistEntries.map { it.id },
        queue.map { it.entry.sourcePlaylistEntryId },
      )
      assertEquals(initialQueueIds[0], playbackRepository.playbackState.first().currentEntryId)

      // Play Next inserts immediately after current entry (index 0 -> inserts at index 1)
      val playNextIds = playbackRepository.playNextMedia(listOf(m4))
      assertEquals(1, playNextIds.size)
      queue = playbackRepository.queue.first()
      assertEquals(listOf(m1, m4, m2, m3), queue.map { it.media.id })
      assertEquals(listOf(0, 1, 2, 3), queue.map { it.entry.position })

      // Reorder queue independently without modifying saved playlist
      playbackRepository.moveQueueEntry(fromIndex = 3, toIndex = 0)
      queue = playbackRepository.queue.first()
      assertEquals(listOf(m3, m1, m4, m2), queue.map { it.media.id })

      // Verify saved playlist order is completely unchanged
      val savedPlaylistAfterQueueEdit = playlistRepository.getPlaylistEntriesSync(playlistId)
      assertEquals(listOf(m1, m2, m3), savedPlaylistAfterQueueEdit.map { it.mediaId })

      // Duplicate a queue entry and remove only the copy
      val targetEntryId = queue[1].entry.id // m1
      val dupIds = playbackRepository.duplicateQueueEntries(setOf(targetEntryId))
      assertEquals(1, dupIds.size)
      queue = playbackRepository.queue.first()
      assertEquals(listOf(m3, m1, m1, m4, m2), queue.map { it.media.id })
      assertNotEquals(queue[1].entry.id, queue[2].entry.id)

      playbackRepository.removeQueueEntries(setOf(dupIds.first()))
      queue = playbackRepository.queue.first()
      assertEquals(listOf(m3, m1, m4, m2), queue.map { it.media.id })
      assertEquals(listOf(0, 1, 2, 3), queue.map { it.entry.position })

      playbackRepository.clearQueue()
      assertTrue(playbackRepository.queue.first().isEmpty())
      assertNull(playbackRepository.playbackState.first().currentEntryId)
    }

  @Test
  fun `deterministic queue order planner handles shuffle and repeat modes without mutating queue or playlist`() =
    runTest {
      val m1 = seedMedia("A.mp3", MediaType.AUDIO)
      val m2 = seedMedia("B.mp4", MediaType.VIDEO)
      val m3 = seedMedia("C.mp3", MediaType.AUDIO)
      val m4 = seedMedia("D.mp4", MediaType.VIDEO)

      val queueIds = playbackRepository.appendMedia(listOf(m1, m2, m3, m4))
      val canonical = playbackRepository.queue.first()

      // Canonical order when shuffle disabled
      val canonicalOrder =
        QueueOrderPlanner.buildEffectiveOrder(
          canonicalQueue = canonical,
          currentEntryId = queueIds[1],
          shuffleEnabled = false,
          shuffleSeed = 42L,
        )
      assertEquals(queueIds, canonicalOrder.map { it.entry.id })

      // Shuffled order is a single deterministic permutation, independent of current track.
      val shuffledA =
        QueueOrderPlanner.buildEffectiveOrder(
          canonicalQueue = canonical,
          currentEntryId = queueIds[1],
          shuffleEnabled = true,
          shuffleSeed = 42L,
        )
      val shuffledB =
        QueueOrderPlanner.buildEffectiveOrder(
          canonicalQueue = canonical,
          currentEntryId = queueIds[1],
          shuffleEnabled = true,
          shuffleSeed = 42L,
        )
      assertEquals(shuffledA.map { it.entry.id }, shuffledB.map { it.entry.id })
      assertNotEquals("Shuffle must change traversal order for a multi-item queue", queueIds, shuffledA.map { it.entry.id })
      assertEquals(queueIds.toSet(), shuffledA.map { it.entry.id }.toSet())

      // Advancing changes only the current ID, never the seeded permutation.
      val shuffledFromAnotherCurrent =
        QueueOrderPlanner.buildEffectiveOrder(
          canonicalQueue = canonical,
          currentEntryId = queueIds.last(),
          shuffleEnabled = true,
          shuffleSeed = 42L,
        )
      assertEquals(shuffledA.map { it.entry.id }, shuffledFromAnotherCurrent.map { it.entry.id })

      val traversed = mutableListOf<Long>()
      var currentId: Long? = shuffledA.first().entry.id
      repeat(shuffledA.size) {
        val next =
          QueueOrderPlanner.nextEntry(
            canonicalQueue = canonical,
            currentEntryId = currentId,
            shuffleEnabled = true,
            repeatMode = RepeatMode.OFF,
            shuffleSeed = 42L,
          )
        if (next != null) {
          traversed += next.entry.id
          currentId = next.entry.id
        }
      }
      assertEquals(shuffledA.drop(1).map { it.entry.id }, traversed)
      assertEquals(traversed.size, traversed.toSet().size)

      // RepeatMode.ONE repeats current entry on auto-advance
      val repeatOneNext =
        QueueOrderPlanner.nextEntry(
          canonicalQueue = canonical,
          currentEntryId = queueIds[1],
          shuffleEnabled = false,
          repeatMode = RepeatMode.ONE,
          shuffleSeed = 42L,
          isAutoAdvance = true,
        )
      assertEquals(queueIds[1], repeatOneNext?.entry?.id)

      // RepeatMode.OFF returns null at end, RepeatMode.ALL wraps around
      assertNull(
        QueueOrderPlanner.nextEntry(
          canonicalQueue = canonical,
          currentEntryId = queueIds.last(),
          shuffleEnabled = false,
          repeatMode = RepeatMode.OFF,
          shuffleSeed = 42L,
          isAutoAdvance = true,
        )
      )
      assertEquals(
        queueIds.first(),
        QueueOrderPlanner.nextEntry(
            canonicalQueue = canonical,
            currentEntryId = queueIds.last(),
            shuffleEnabled = false,
            repeatMode = RepeatMode.ALL,
            shuffleSeed = 42L,
            isAutoAdvance = true,
          )
          ?.entry
          ?.id,
      )
      assertEquals(
        queueIds.last(),
        QueueOrderPlanner.previousEntry(
            canonicalQueue = canonical,
            currentEntryId = queueIds.first(),
            shuffleEnabled = false,
            repeatMode = RepeatMode.ALL,
            shuffleSeed = 42L,
          )
          ?.entry
          ?.id,
      )
    }
}
