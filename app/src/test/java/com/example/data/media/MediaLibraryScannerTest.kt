package com.example.data.media

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.ui.graphics.ImageBitmap
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.DatabaseMigrations
import com.example.data.local.db.LiloDatabase
import com.example.data.local.db.MediaAvailability
import com.example.data.local.db.MediaType
import com.example.data.local.db.PlaylistEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class MediaLibraryScannerTest {

  private lateinit var database: LiloDatabase
  private lateinit var fakeAccessor: FakeDocumentTreeAccessor
  private lateinit var fakeExtractor: FakeMediaMetadataExtractor
  private lateinit var fakeThumbs: FakeThumbnailGenerator
  private lateinit var scanner: MediaLibraryScanner

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    database =
      Room.inMemoryDatabaseBuilder(context, LiloDatabase::class.java)
        .allowMainThreadQueries()
        .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
        .build()

    fakeAccessor = FakeDocumentTreeAccessor()
    fakeExtractor = FakeMediaMetadataExtractor()
    fakeThumbs = FakeThumbnailGenerator()
    scanner =
      MediaLibraryScanner(
        mediaItemDao = database.mediaItemDao(),
        mediaFolderDao = database.mediaFolderDao(),
        documentAccessor = fakeAccessor,
        metadataExtractor = fakeExtractor,
        thumbnailGenerator = fakeThumbs,
        ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
      )
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun `scans mixed audio and video nested folders and skips unsupported files`() = runTest {
    val treeUri = Uri.parse("content://com.test.provider/tree/media_root")
    fakeAccessor.treeNames[treeUri] = "My Media"
    fakeAccessor.rootDocIds[treeUri] = "root"

    val subDir = docEntry(treeUri, "sub_1", "Concerts", DocumentsContract.Document.MIME_TYPE_DIR, isDir = true)
    val audio1 = docEntry(treeUri, "doc_a1", "Song.mp3", "audio/mpeg", size = 5_000_000L)
    val pdfSkip = docEntry(treeUri, "doc_pdf", "Notes.pdf", "application/pdf", size = 10_000L)
    val video1 = docEntry(treeUri, "doc_v1", "Encore.mkv", "video/x-matroska", size = 80_000_000L)

    fakeAccessor.children[treeUri to "root"] = FolderListResult.Success(listOf(subDir, audio1, pdfSkip))
    fakeAccessor.children[treeUri to "sub_1"] = FolderListResult.Success(listOf(video1))

    fakeExtractor.results[audio1.uri] =
      ExtractedMediaMetadata(
        durationMs = 210_000L,
        title = "Studio Song",
        artist = "Lilo",
        album = "Live",
        extractionSucceeded = true,
      )
    fakeExtractor.results[video1.uri] =
      ExtractedMediaMetadata(
        durationMs = 600_000L,
        width = 1920,
        height = 1080,
        extractionSucceeded = true,
      )

    val progress = scanner.importFolder(treeUri)

    assertFalse(progress.isScanning)
    assertEquals(3, progress.discoveredCount)
    assertEquals(2, progress.importedCount)
    assertEquals(1, progress.skippedCount)
    assertEquals(0, progress.failedCount)

    val items = database.mediaItemDao().observeAllMedia().first()
    assertEquals(2, items.size)
    val audio = items.first { it.mediaType == MediaType.AUDIO }
    val video = items.first { it.mediaType == MediaType.VIDEO }
    assertEquals("Studio Song", audio.trackTitle)
    assertEquals("Lilo", audio.artist)
    assertEquals(1920, video.width)
    assertNotNull(video.thumbnailPath)
  }

  @Test
  fun `handles corrupt metadata and missing metadata fallbacks without crashing`() = runTest {
    val treeUri = Uri.parse("content://com.test.provider/tree/edge")
    fakeAccessor.treeNames[treeUri] = "Edge"
    fakeAccessor.rootDocIds[treeUri] = "root"

    val noMetaAudio = docEntry(treeUri, "doc_raw", "Untagged.wav", "audio/wav")
    val corruptVideo = docEntry(treeUri, "doc_bad", "Broken.mp4", "video/mp4")

    fakeAccessor.children[treeUri to "root"] = FolderListResult.Success(listOf(noMetaAudio, corruptVideo))
    fakeExtractor.results[noMetaAudio.uri] =
      ExtractedMediaMetadata(durationMs = 0L, extractionSucceeded = true)
    fakeExtractor.results[corruptVideo.uri] =
      ExtractedMediaMetadata(unsupportedOrCorrupt = true)

    val progress = scanner.importFolder(treeUri)

    assertEquals(1, progress.importedCount)
    assertEquals(1, progress.failedCount)

    val untagged = database.mediaItemDao().getByContentUri(noMetaAudio.uri.toString())
    val broken = database.mediaItemDao().getByContentUri(corruptVideo.uri.toString())
    assertEquals(MediaAvailability.AVAILABLE, untagged?.availabilityStatus)
    assertNull(untagged?.trackTitle)
    assertEquals(MediaAvailability.UNSUPPORTED, broken?.availabilityStatus)
  }

  @Test
  fun `duplicate URI rescan preserves database ID and existing playlist references`() = runTest {
    val treeUri = Uri.parse("content://com.test.provider/tree/dup")
    fakeAccessor.treeNames[treeUri] = "Dup"
    fakeAccessor.rootDocIds[treeUri] = "root"
    val fileEntry = docEntry(treeUri, "doc_1", "Track.flac", "audio/flac", size = 10_000L)
    fakeAccessor.children[treeUri to "root"] = FolderListResult.Success(listOf(fileEntry))
    fakeExtractor.results[fileEntry.uri] =
      ExtractedMediaMetadata(durationMs = 100_000L, artist = "Original", extractionSucceeded = true)

    scanner.importFolder(treeUri)
    val initial = database.mediaItemDao().getByContentUri(fileEntry.uri.toString())!!

    val playlistId =
      database.playlistDao().insertPlaylist(
        PlaylistEntity(name = "My Mix", createdAt = 1L, updatedAt = 1L)
      )
    database.playlistDao().appendMediaToPlaylist(playlistId, listOf(initial.id), timestamp = 2L)

    // Rescan with updated metadata
    fakeExtractor.results[fileEntry.uri] =
      ExtractedMediaMetadata(durationMs = 155_000L, artist = "Remastered", extractionSucceeded = true)
    val rescanProgress = scanner.rescanAll()

    assertEquals(0, rescanProgress.importedCount)
    assertEquals(1, rescanProgress.updatedCount)

    val allMedia = database.mediaItemDao().observeAllMedia().first()
    assertEquals(1, allMedia.size)
    assertEquals(initial.id, allMedia.first().id)
    assertEquals("Remastered", allMedia.first().artist)
    assertEquals(1, database.playlistDao().observePlaylistEntries(playlistId).first().size)
  }

  @Test
  fun `marks missing files and revoked permissions while preserving playlists`() = runTest {
    val treeUri = Uri.parse("content://com.test.provider/tree/perms")
    fakeAccessor.treeNames[treeUri] = "Folder"
    fakeAccessor.rootDocIds[treeUri] = "root"
    val docA = docEntry(treeUri, "a", "A.mp4", "video/mp4")
    val docB = docEntry(treeUri, "b", "B.mp3", "audio/mpeg")
    fakeAccessor.children[treeUri to "root"] = FolderListResult.Success(listOf(docA, docB))
    fakeExtractor.results[docA.uri] = ExtractedMediaMetadata(durationMs = 10_000L, extractionSucceeded = true)
    fakeExtractor.results[docB.uri] = ExtractedMediaMetadata(durationMs = 20_000L, extractionSucceeded = true)

    scanner.importFolder(treeUri)
    val itemA = database.mediaItemDao().getByContentUri(docA.uri.toString())!!
    val playlistId =
      database.playlistDao().insertPlaylist(
        PlaylistEntity(name = "Safe Playlist", createdAt = 1L, updatedAt = 1L)
      )
    database.playlistDao().appendMediaToPlaylist(playlistId, listOf(itemA.id), timestamp = 2L)

    // Simulate docA deleted from folder
    fakeAccessor.children[treeUri to "root"] = FolderListResult.Success(listOf(docB))
    scanner.rescanAll()
    assertEquals(
      MediaAvailability.MISSING,
      database.mediaItemDao().getById(itemA.id)?.availabilityStatus,
    )
    assertEquals(1, database.playlistDao().observePlaylistEntries(playlistId).first().size)

    // Simulate folder permission revoked
    fakeAccessor.children[treeUri to "root"] = FolderListResult.PermissionRevoked
    scanner.rescanAll()
    val folder = database.mediaFolderDao().getByTreeUri(treeUri.toString())
    assertEquals(MediaAvailability.PERMISSION_REVOKED, folder?.status)
    assertEquals(
      MediaAvailability.PERMISSION_REVOKED,
      database.mediaItemDao().getByContentUri(docB.uri.toString())?.availabilityStatus,
    )
  }

  @Test
  fun `imports multiple standalone documents and handles revoked standalone URI on rescan`() = runTest {
    val doc1 = Uri.parse("content://com.test.provider/document/solo1")
    val doc2 = Uri.parse("content://com.test.provider/document/solo2")
    fakeAccessor.singleDocs[doc1] =
      DocumentEntry(doc1, "solo1", "Solo.mp3", "audio/mpeg", 1000L, 1000L, false) to
        DocumentCheckResult.Readable
    fakeAccessor.singleDocs[doc2] =
      DocumentEntry(doc2, "solo2", "Solo.webm", "video/webm", 2000L, 1000L, false) to
        DocumentCheckResult.Readable
    fakeAccessor.accessChecks[doc1] = DocumentCheckResult.Readable
    fakeAccessor.accessChecks[doc2] = DocumentCheckResult.Readable

    fakeExtractor.results[doc1] = ExtractedMediaMetadata(durationMs = 60_000L, extractionSucceeded = true)
    fakeExtractor.results[doc2] = ExtractedMediaMetadata(durationMs = 90_000L, extractionSucceeded = true)

    val result = scanner.importDocuments(listOf(doc1, doc2))
    assertEquals(2, result.importedCount)

    fakeAccessor.accessChecks[doc1] = DocumentCheckResult.PermissionRevoked
    fakeAccessor.accessChecks[doc2] = DocumentCheckResult.Missing
    scanner.rescanAll()

    assertEquals(
      MediaAvailability.PERMISSION_REVOKED,
      database.mediaItemDao().getByContentUri(doc1.toString())?.availabilityStatus,
    )
    assertEquals(
      MediaAvailability.MISSING,
      database.mediaItemDao().getByContentUri(doc2.toString())?.availabilityStatus,
    )
  }

  @Test
  fun `does not index folders or files when persistable SAF access cannot be retained`() = runTest {
    fakeAccessor.persistablePermissionAllowed = false

    val treeUri = Uri.parse("content://com.test.provider/tree/temporary_only")
    fakeAccessor.treeNames[treeUri] = "Temporary Folder"
    fakeAccessor.rootDocIds[treeUri] = "root"
    val folderMedia = docEntry(treeUri, "song", "Song.mp3", "audio/mpeg")
    fakeAccessor.children[treeUri to "root"] = FolderListResult.Success(listOf(folderMedia))

    val folderResult = scanner.importFolder(treeUri)
    assertEquals(0, folderResult.importedCount)
    assertTrue(folderResult.failedCount > 0)
    assertTrue(folderResult.errorMessage?.contains("retain folder access") == true)
    assertEquals(0, database.mediaItemDao().observeAllMedia().first().size)
    assertEquals(
      MediaAvailability.PERMISSION_REVOKED,
      database.mediaFolderDao().getByTreeUri(treeUri.toString())?.status,
    )

    val standaloneUri = Uri.parse("content://com.test.provider/document/temporary_song")
    fakeAccessor.singleDocs[standaloneUri] =
      DocumentEntry(
        standaloneUri,
        "temporary_song",
        "Temporary.mp3",
        "audio/mpeg",
        1000L,
        1000L,
        false,
      ) to DocumentCheckResult.Readable
    val fileResult = scanner.importDocuments(listOf(standaloneUri))
    assertEquals(0, fileResult.importedCount)
    assertEquals(1, fileResult.failedCount)
    assertTrue(fileResult.errorMessage?.contains("retain access") == true)
    assertNull(database.mediaItemDao().getByContentUri(standaloneUri.toString()))
  }

  @Test
  fun `cancellation stops scan mid-flight and resets scanning flag`() = runTest {
    val treeUri = Uri.parse("content://com.test.provider/tree/cancel")
    fakeAccessor.treeNames[treeUri] = "Large"
    fakeAccessor.rootDocIds[treeUri] = "root"
    val entries = (1..20).map { i -> docEntry(treeUri, "d$i", "File$i.mp4", "video/mp4") }
    fakeAccessor.children[treeUri to "root"] = FolderListResult.Success(entries)
    fakeExtractor.perItemDelayMs = 50L

    val deferred = async(start = CoroutineStart.UNDISPATCHED) { scanner.importFolder(treeUri) }
    delay(80L)
    deferred.cancel()

    val caught =
      try {
        deferred.await()
        false
      } catch (_: CancellationException) {
        true
      }

    assertTrue(caught)
    assertFalse(scanner.scanProgress.value.isScanning)
    assertTrue(scanner.scanProgress.value.wasCancelled)
    assertTrue(scanner.scanProgress.value.discoveredCount < 20)
  }

  @Test
  fun `handles large folder with 250 mixed media items cleanly`() = runTest {
    val treeUri = Uri.parse("content://com.test.provider/tree/large")
    fakeAccessor.treeNames[treeUri] = "Archive"
    fakeAccessor.rootDocIds[treeUri] = "root"

    val entries =
      (1..250).map { idx ->
        if (idx % 2 == 0) {
          docEntry(treeUri, "v_$idx", "Video_$idx.mp4", "video/mp4", size = 10_000_000L)
        } else {
          docEntry(treeUri, "a_$idx", "Audio_$idx.mp3", "audio/mpeg", size = 3_000_000L)
        }
      }
    fakeAccessor.children[treeUri to "root"] = FolderListResult.Success(entries)

    val progress = scanner.importFolder(treeUri)
    assertEquals(250, progress.discoveredCount)
    assertEquals(250, progress.importedCount)
    assertEquals(0, progress.failedCount)
    assertEquals(250, database.mediaItemDao().observeAllMedia().first().size)
  }

  private fun docEntry(
    treeUri: Uri,
    docId: String,
    name: String,
    mime: String?,
    size: Long = 1024L,
    isDir: Boolean = false,
  ) =
    DocumentEntry(
      uri = Uri.parse("$treeUri/document/$docId"),
      documentId = docId,
      displayName = name,
      mimeType = mime,
      size = size,
      lastModified = 1_000L,
      isDirectory = isDir,
    )

  private class FakeDocumentTreeAccessor : DocumentTreeAccessor {
    val rootDocIds = mutableMapOf<Uri, String>()
    val treeNames = mutableMapOf<Uri, String>()
    val children = mutableMapOf<Pair<Uri, String>, FolderListResult>()
    val singleDocs = mutableMapOf<Uri, Pair<DocumentEntry?, DocumentCheckResult>>()
    val accessChecks = mutableMapOf<Uri, DocumentCheckResult>()
    val persistedUris = mutableSetOf<Uri>()
    var persistablePermissionAllowed: Boolean = true

    override fun takePersistableReadPermission(uri: Uri): Boolean {
      if (!persistablePermissionAllowed) return false
      persistedUris.add(uri)
      return true
    }

    override fun hasPersistedReadPermission(uri: Uri): Boolean = persistedUris.contains(uri)

    override fun checkDocumentAccess(uri: Uri): DocumentCheckResult =
      accessChecks[uri] ?: DocumentCheckResult.Readable

    override fun getTreeRootDocumentId(treeUri: Uri): String? = rootDocIds[treeUri]

    override fun queryTreeDisplayName(treeUri: Uri): String = treeNames[treeUri] ?: "Folder"

    override fun listChildren(treeUri: Uri, parentDocumentId: String): FolderListResult =
      children[treeUri to parentDocumentId] ?: FolderListResult.Missing

    override fun querySingleDocument(documentUri: Uri): Pair<DocumentEntry?, DocumentCheckResult> =
      singleDocs[documentUri] ?: (null to DocumentCheckResult.Missing)
  }

  private class FakeMediaMetadataExtractor : MediaMetadataExtractor {
    val results = mutableMapOf<Uri, ExtractedMediaMetadata>()
    var perItemDelayMs: Long = 0L

    override suspend fun extract(
      uri: Uri,
      mediaType: MediaType,
      mimeType: String?,
    ): ExtractedMediaMetadata {
      if (perItemDelayMs > 0L) delay(perItemDelayMs)
      return results[uri] ?: ExtractedMediaMetadata(durationMs = 30_000L, extractionSucceeded = true)
    }
  }

  private class FakeThumbnailGenerator : ThumbnailGenerator {
    override suspend fun ensureThumbnail(
      contentUri: Uri,
      mediaType: MediaType,
      embeddedArtwork: ByteArray?,
    ): String? =
      if (mediaType == MediaType.VIDEO) "/cache/${contentUri.lastPathSegment}.jpg" else null

    override suspend fun loadThumbnailBitmap(path: String): ImageBitmap? = null
  }
}
