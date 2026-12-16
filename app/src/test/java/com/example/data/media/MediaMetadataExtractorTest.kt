package com.example.data.media

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.MediaType
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaMetadataExtractorTest {

  @get:Rule val tempFolder = TemporaryFolder()

  private class FailingTestContentProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
      return when (uri.lastPathSegment) {
        "revoked" -> throw SecurityException("URI permission revoked")
        "missing" -> throw FileNotFoundException("Source file deleted")
        "null_fd" -> null
        "corrupt" -> throw RuntimeException("Unsupported or corrupt container")
        "bad_arg" -> throw IllegalArgumentException("Invalid data source")
        else -> throw FileNotFoundException("Unknown URI")
      }
    }

    override fun query(
      uri: Uri,
      projection: Array<out String>?,
      selection: String?,
      selectionArgs: Array<out String>?,
      sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
      uri: Uri,
      values: ContentValues?,
      selection: String?,
      selectionArgs: Array<out String>?,
    ): Int = 0
  }

  @Test
  fun `marks missing files safely and falls back cleanly on empty metadata`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val extractor =
      AndroidMediaMetadataExtractor(
        contentResolver = context.contentResolver,
        ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
      )

    val missingResult =
      extractor.extract(
        uri = Uri.fromFile(File(tempFolder.root, "does_not_exist.mp4")),
        mediaType = MediaType.VIDEO,
        mimeType = "video/mp4",
      )
    assertTrue(missingResult.fileMissing)
    assertFalse(missingResult.extractionSucceeded)

    // Real file where retriever returns null metadata keys -> safe fallback without fabricating tags
    val dummyFile = File(tempFolder.newFolder(), "untagged.mp3").apply { writeBytes(byteArrayOf(1, 2, 3)) }
    val fallbackResult =
      extractor.extract(
        uri = Uri.fromFile(dummyFile),
        mediaType = MediaType.AUDIO,
        mimeType = "audio/mpeg",
      )
    assertTrue(fallbackResult.extractionSucceeded)
    assertEquals(0L, fallbackResult.durationMs)
    assertNull(fallbackResult.title)
    assertNull(fallbackResult.artist)
    assertNull(fallbackResult.album)
  }

  @Test
  fun `classifies permission revoked, missing, and corrupt provider failures`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val authority = "com.example.test.failing.media"
    val providerInfo =
      android.content.pm.ProviderInfo().apply {
        this.authority = authority
        exported = true
        grantUriPermissions = true
      }
    val provider = FailingTestContentProvider().apply { attachInfo(context, providerInfo) }
    ShadowContentResolver.registerProviderInternal(authority, provider)

    val extractor =
      AndroidMediaMetadataExtractor(
        contentResolver = context.contentResolver,
        ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
      )

    val revokedResult =
      extractor.extract(
        uri = Uri.parse("content://$authority/revoked"),
        mediaType = MediaType.VIDEO,
        mimeType = "video/mp4",
      )
    assertEquals(ExtractedMediaMetadata(permissionRevoked = true), revokedResult)

    val missingProviderResult =
      extractor.extract(
        uri = Uri.parse("content://$authority/missing"),
        mediaType = MediaType.AUDIO,
        mimeType = "audio/mpeg",
      )
    assertEquals(ExtractedMediaMetadata(fileMissing = true), missingProviderResult)

    val nullFdResult =
      extractor.extract(
        uri = Uri.parse("content://$authority/null_fd"),
        mediaType = MediaType.AUDIO,
        mimeType = "audio/mpeg",
      )
    assertEquals(ExtractedMediaMetadata(fileMissing = true), nullFdResult)

    val corruptResult =
      extractor.extract(
        uri = Uri.parse("content://$authority/corrupt"),
        mediaType = MediaType.VIDEO,
        mimeType = "video/mp4",
      )
    assertEquals(ExtractedMediaMetadata(unsupportedOrCorrupt = true), corruptResult)

    val badArgResult =
      extractor.extract(
        uri = Uri.parse("content://$authority/bad_arg"),
        mediaType = MediaType.VIDEO,
        mimeType = "video/mp4",
      )
    assertEquals(ExtractedMediaMetadata(unsupportedOrCorrupt = true), badArgResult)
  }
}
