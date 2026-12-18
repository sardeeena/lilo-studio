package com.example.ui

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModelProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.example.LiloApplication
import com.example.MainActivity
import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.data.repository.PlaylistMutationResult
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaylistUiAndDragDropTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `playlist ui supports validation, multi-select, drag-and-drop reorder, and queue controls`() {
    val app = composeRule.activity.application as LiloApplication
    val db = app.container.database
    val playlistRepo = app.container.playlistRepository
    val mainViewModel = ViewModelProvider(composeRule.activity, MainViewModel.factory(app.container))[MainViewModel::class.java]

    val (m1, m2, m3, playlistId) =
      runBlocking {
        val a1 =
          db.mediaItemDao().insertIgnore(
            MediaItemEntity(
              contentUri = "content://ui/audio1",
              displayName = "Alpha.mp3",
              mediaType = MediaType.AUDIO,
              artist = "Lilo Band",
              trackTitle = "Alpha Track",
              duration = 90_000L,
              dateAdded = 100L,
              lastModified = 100L,
            )
          )
        val v1 =
          db.mediaItemDao().insertIgnore(
            MediaItemEntity(
              contentUri = "content://ui/video1",
              displayName = "Beta.mp4",
              mediaType = MediaType.VIDEO,
              width = 1920,
              height = 1080,
              duration = 120_000L,
              dateAdded = 200L,
              lastModified = 200L,
            )
          )
        val a2 =
          db.mediaItemDao().insertIgnore(
            MediaItemEntity(
              contentUri = "content://ui/audio2",
              displayName = "Gamma.flac",
              mediaType = MediaType.AUDIO,
              artist = "Studio Trio",
              trackTitle = "Gamma Session",
              duration = 150_000L,
              dateAdded = 300L,
              lastModified = 300L,
            )
          )
        val pid =
          (playlistRepo.createPlaylist("Stage Mix", listOf(a1, v1, a2))
              as PlaylistMutationResult.Success)
            .playlistId
        listOf(a1, v1, a2, pid)
      }

    composeRule.waitForIdle()
    // Do not let the first-launch welcome overlay intercept the playlist-card tap.
    composeRule.mainClock.advanceTimeBy(3_500)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_tab_playlists").performClick()
    composeRule.waitForIdle()

    // Test playlist creation validation via UI dialog (blank + duplicate name)
    composeRule.onNodeWithTag("playlists_create_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("playlist_name_confirm_btn").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule
        .onAllNodesWithTag("playlist_name_error", useUnmergedTree = true)
        .fetchSemanticsNodes()
        .isNotEmpty()
    }
    composeRule
      .onNodeWithTag("playlist_name_error", useUnmergedTree = true)
      .assertIsDisplayed()

    composeRule.onNodeWithTag("playlist_name_input").performTextInput("stage mix")
    composeRule.onNodeWithTag("playlist_name_confirm_btn").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule
        .onAllNodesWithTag("playlist_name_error", useUnmergedTree = true)
        .fetchSemanticsNodes()
        .isNotEmpty()
    }
    composeRule
      .onNodeWithTag("playlist_name_error", useUnmergedTree = true)
      .assertIsDisplayed()
    composeRule.onNodeWithTag("playlist_name_cancel_btn").performClick()
    composeRule.waitForIdle()

    // Open Stage Mix playlist details
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("playlist_card_$playlistId").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("playlist_card_$playlistId").performTouchInput { click(center) }
    composeRule.waitForIdle()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("screen_playlist_detail").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("screen_playlist_detail").assertIsDisplayed()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule
        .onAllNodesWithText("3 entries", substring = true)
        .fetchSemanticsNodes()
        .isNotEmpty()
    }

    val entriesBefore = runBlocking { playlistRepo.getPlaylistEntriesSync(playlistId) }
    assertEquals(listOf(m1, m2, m3), entriesBefore.map { it.mediaId })

    // A normal playlist tap starts the selected item and makes the playlist itself the queue.
    val tappedEntry = entriesBefore[1]
    val tappedEntryTag = "playlist_entry_row_${tappedEntry.id}"
    // Compose only materializes nearby LazyColumn rows; first bring the target into
    // composition, then request full visibility before sending the semantic click.
    composeRule.onNodeWithTag("playlist_detail_list").performScrollToIndex(3)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag(tappedEntryTag).performScrollTo()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag(tappedEntryTag).assertIsDisplayed()
    // Use a physical pointer gesture (not a semantics-only performClick) so this
    // exercises the same combinedClickable/drag-handle hit testing as a real tap.
    composeRule.onNodeWithTag(tappedEntryTag).performTouchInput { click(center) }

    // Observe the Room-backed playback repository directly. The UI StateFlow also
    // combines Media3 session updates, which are intentionally independent from
    // the persisted queue transaction and are not needed to verify this contract.
    val playbackRepository = app.container.playbackRepository
    val playbackQueue = runBlocking {
      kotlinx.coroutines.withTimeout(30_000) {
        playbackRepository.queue.first { queue ->
          queue.size == entriesBefore.size &&
            queue.map { it.entry.sourcePlaylistEntryId } == entriesBefore.map { it.id }
        }
      }
    }
    val playbackStateAfterTap = runBlocking {
      kotlinx.coroutines.withTimeout(30_000) {
        playbackRepository.playbackState.first { state ->
          state.currentEntryId == playbackQueue.first { it.entry.sourcePlaylistEntryId == tappedEntry.id }.entry.id
        }
      }
    }
    assertEquals(entriesBefore.map { it.id }, playbackQueue.map { it.entry.sourcePlaylistEntryId })
    assertEquals(
      playbackQueue.first { it.entry.sourcePlaylistEntryId == tappedEntry.id }.entry.id,
      playbackStateAfterTap?.currentEntryId,
    )

    // The selected entry is a video. Verify it opens the full player, then return to the
    // playlist before continuing the playlist reorder assertions.
    composeRule.onNodeWithContentDescription("Exit fullscreen").assertIsDisplayed()
    composeRule.activity.onBackPressedDispatcher.onBackPressed()
    composeRule.waitForIdle()
    composeRule.onNodeWithContentDescription("Minimize video").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("screen_playlist_detail").assertIsDisplayed()

    // Scroll LazyColumn past the stats header so entry 0..2 are visible, then drag handle 0 downward
    composeRule.onNodeWithTag("playlist_detail_list").performScrollToIndex(2)
    composeRule.waitForIdle()

    val firstHandleTag = "playlist_entry_drag_handle_${entriesBefore[0].id}"
    composeRule.onNodeWithTag(firstHandleTag, useUnmergedTree = true).performTouchInput {
      down(center)
      repeat(14) {
        moveBy(Offset(0f, 12f), delayMillis = 16L)
      }
      up()
    }
    composeRule.waitUntil(timeoutMillis = 5_000) {
      runBlocking { playlistRepo.getPlaylistEntriesSync(playlistId).map { it.id } } !=
        entriesBefore.map { it.id }
    }

    val entriesAfterDrag = runBlocking { playlistRepo.getPlaylistEntriesSync(playlistId) }
    assertEquals(3, entriesAfterDrag.size)
    assertEquals(listOf(0, 1, 2), entriesAfterDrag.map { it.position })
    assertNotEquals(entriesBefore.first().id, entriesAfterDrag.first().id)

    // Multi-selection: long-press entry -> toolbar appears -> select all -> add to queue
    val targetEntryId = entriesAfterDrag.first().id
    composeRule.onNodeWithTag("playlist_entry_row_$targetEntryId").performTouchInput { longClick() }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("selection_action_toolbar").assertIsDisplayed()
    composeRule.onNodeWithTag("selection_select_all_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("3 selected").assertIsDisplayed()

    composeRule.onNodeWithTag("selection_add_to_queue_btn").performClick()
    composeRule.waitForIdle()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      runBlocking { db.playbackStateDao().getQueueSync().size } == 6
    }

    // Navigate to Queue screen and toggle shuffle & repeat
    composeRule.onNodeWithTag("playlist_detail_queue_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("screen_queue").assertIsDisplayed()
    composeRule.onNodeWithTag("queue_shuffle_chip").performClick()
    composeRule.onNodeWithTag("queue_repeat_chip").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      runBlocking { db.playbackStateDao().getPlaybackState()?.shuffleEnabled } == true
    }

    val playbackState = runBlocking { db.playbackStateDao().getPlaybackState() }
    assertEquals(true, playbackState?.shuffleEnabled)
  }
}
