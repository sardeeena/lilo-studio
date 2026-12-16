package com.example.data.media

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.FileNotFoundException

data class DocumentEntry(
  val uri: Uri,
  val documentId: String,
  val displayName: String,
  val mimeType: String?,
  val size: Long,
  val lastModified: Long,
  val isDirectory: Boolean,
)

sealed class DocumentCheckResult {
  data object Readable : DocumentCheckResult()

  data object Missing : DocumentCheckResult()

  data object PermissionRevoked : DocumentCheckResult()

  data class Error(val reason: String) : DocumentCheckResult()
}

sealed class FolderListResult {
  data class Success(val entries: List<DocumentEntry>) : FolderListResult()

  data object PermissionRevoked : FolderListResult()

  data object Missing : FolderListResult()

  data class ProviderError(val reason: String) : FolderListResult()
}

interface DocumentTreeAccessor {
  fun takePersistableReadPermission(uri: Uri): Boolean

  fun hasPersistedReadPermission(uri: Uri): Boolean

  fun releasePersistedReadPermission(uri: Uri) = Unit

  fun releaseAllPersistedReadPermissions() = Unit

  fun checkDocumentAccess(uri: Uri): DocumentCheckResult

  fun getTreeRootDocumentId(treeUri: Uri): String?

  fun queryTreeDisplayName(treeUri: Uri): String

  fun listChildren(treeUri: Uri, parentDocumentId: String): FolderListResult

  fun querySingleDocument(documentUri: Uri): Pair<DocumentEntry?, DocumentCheckResult>
}

class SafDocumentTreeAccessor(private val contentResolver: ContentResolver) : DocumentTreeAccessor {

  override fun takePersistableReadPermission(uri: Uri): Boolean =
    try {
      contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
      true
    } catch (_: SecurityException) {
      false
    } catch (_: UnsupportedOperationException) {
      false
    }

  override fun hasPersistedReadPermission(uri: Uri): Boolean =
    contentResolver.persistedUriPermissions.any { permission ->
      permission.uri == uri && permission.isReadPermission
    }

  override fun releasePersistedReadPermission(uri: Uri) {
    runCatching {
      contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  }

  override fun releaseAllPersistedReadPermissions() {
    contentResolver.persistedUriPermissions
      .filter { it.isReadPermission }
      .forEach { permission -> releasePersistedReadPermission(permission.uri) }
  }

  override fun checkDocumentAccess(uri: Uri): DocumentCheckResult {
    return try {
      contentResolver.openAssetFileDescriptor(uri, "r")?.use {
        DocumentCheckResult.Readable
      } ?: DocumentCheckResult.Missing
    } catch (_: SecurityException) {
      DocumentCheckResult.PermissionRevoked
    } catch (_: FileNotFoundException) {
      DocumentCheckResult.Missing
    } catch (_: IllegalArgumentException) {
      DocumentCheckResult.Missing
    } catch (e: Exception) {
      DocumentCheckResult.Error(e.message ?: "Provider error")
    }
  }

  override fun getTreeRootDocumentId(treeUri: Uri): String? =
    try {
      DocumentsContract.getTreeDocumentId(treeUri)
    } catch (_: IllegalArgumentException) {
      null
    }

  override fun queryTreeDisplayName(treeUri: Uri): String {
    val rootId = getTreeRootDocumentId(treeUri) ?: return treeUri.lastPathSegment ?: "Selected Folder"
    val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
    return try {
      contentResolver
        .query(
          rootDocUri,
          arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
          null,
          null,
          null,
        )
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            cursor.getString(0)?.takeIf { it.isNotBlank() }
          } else {
            null
          }
        } ?: rootId
    } catch (_: Exception) {
      rootId
    }
  }

  override fun listChildren(treeUri: Uri, parentDocumentId: String): FolderListResult {
    val childrenUri =
      try {
        DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
      } catch (_: IllegalArgumentException) {
        return FolderListResult.Missing
      }

    val projection =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
      )

    return try {
      val entries = mutableListOf<DocumentEntry>()
      contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
        val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

        while (cursor.moveToNext()) {
          val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
          if (docId.isNullOrBlank()) continue
          val displayName =
            (if (nameIdx >= 0) cursor.getString(nameIdx) else null)?.takeIf { it.isNotBlank() }
              ?: docId
          val mimeType = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
          val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
          val lastModified =
            if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
          entries.add(
            DocumentEntry(
              uri = docUri,
              documentId = docId,
              displayName = displayName,
              mimeType = mimeType,
              size = size.coerceAtLeast(0L),
              lastModified = lastModified.coerceAtLeast(0L),
              isDirectory = MediaFormatClassifier.isDirectory(mimeType),
            )
          )
        }
      } ?: return FolderListResult.Missing
      FolderListResult.Success(entries)
    } catch (_: SecurityException) {
      FolderListResult.PermissionRevoked
    } catch (_: FileNotFoundException) {
      FolderListResult.Missing
    } catch (_: IllegalArgumentException) {
      FolderListResult.Missing
    } catch (e: Exception) {
      FolderListResult.ProviderError(e.message ?: "Unable to read folder")
    }
  }

  override fun querySingleDocument(documentUri: Uri): Pair<DocumentEntry?, DocumentCheckResult> {
    val projection =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
      )
    return try {
      contentResolver.query(documentUri, projection, null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst()) {
          return null to DocumentCheckResult.Missing
        }
        val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

        val docId =
          (if (idIdx >= 0) cursor.getString(idIdx) else null)
            ?: documentUri.lastPathSegment
            ?: documentUri.toString()
        val displayName =
          (if (nameIdx >= 0) cursor.getString(nameIdx) else null)?.takeIf { it.isNotBlank() }
            ?: documentUri.lastPathSegment
            ?: "Media Item"
        val mimeType =
          (if (mimeIdx >= 0) cursor.getString(mimeIdx) else null)
            ?: contentResolver.getType(documentUri)
        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
        val lastModified =
          if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L

        DocumentEntry(
          uri = documentUri,
          documentId = docId,
          displayName = displayName,
          mimeType = mimeType,
          size = size.coerceAtLeast(0L),
          lastModified = lastModified.coerceAtLeast(0L),
          isDirectory = MediaFormatClassifier.isDirectory(mimeType),
        ) to DocumentCheckResult.Readable
      } ?: (null to DocumentCheckResult.Missing)
    } catch (_: SecurityException) {
      null to DocumentCheckResult.PermissionRevoked
    } catch (_: FileNotFoundException) {
      null to DocumentCheckResult.Missing
    } catch (_: IllegalArgumentException) {
      null to DocumentCheckResult.Missing
    } catch (e: Exception) {
      null to DocumentCheckResult.Error(e.message ?: "Provider error")
    }
  }
}
