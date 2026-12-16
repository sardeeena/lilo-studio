package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.MediaType
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.test.runTest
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
class ThumbnailManagerTest {

  private lateinit var context: Context
  private lateinit var manager: LocalThumbnailManager

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    manager =
      LocalThumbnailManager(
        context = context,
        contentResolver = context.contentResolver,
        ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
      )
  }

  @Test
  fun `caches embedded audio artwork once and reuses stable file key`() = runTest {
    val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    val bytes =
      ByteArrayOutputStream().use { out ->
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        out.toByteArray()
      }
    bmp.recycle()

    val uri = Uri.parse("content://media/audio/cover_test")
    manager.thumbnailFileFor(uri.toString()).delete()

    val path1 = manager.ensureThumbnail(uri, MediaType.AUDIO, bytes)
    assertNotNull(path1)
    val cachedFile = File(path1!!)
    assertTrue(cachedFile.exists() && cachedFile.length() > 0L)
    val firstModified = cachedFile.lastModified()

    // Second call with null bytes should still return the cached file without re-extracting
    val path2 = manager.ensureThumbnail(uri, MediaType.AUDIO, null)
    assertEquals(path1, path2)
    assertEquals(firstModified, cachedFile.lastModified())

    val loadedBitmap = manager.loadThumbnailBitmap(path1)
    assertNotNull(loadedBitmap)
  }

  @Test
  fun `returns null gracefully when audio has no art or video URI is inaccessible`() = runTest {
    val audioNoArt =
      manager.ensureThumbnail(
        Uri.parse("content://media/audio/no_art"),
        MediaType.AUDIO,
        null,
      )
    assertNull(audioNoArt)

    val badVideo =
      manager.ensureThumbnail(
        Uri.parse("content://media/video/nonexistent"),
        MediaType.VIDEO,
        null,
      )
    assertNull(badVideo)
  }
}
