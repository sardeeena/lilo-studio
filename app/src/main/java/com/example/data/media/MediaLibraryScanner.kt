package com.example.data.media

import android.net.Uri
import com.example.data.local.db.MediaAvailability
import com.example.data.local.db.MediaFolderDao
import com.example.data.local.db.MediaFolderEntity
import com.example.data.local.db.MediaItemDao
import com.example.data.local.db.MediaItemEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ScanProgress(
  val isScanning: Boolean = false,
  val currentFolderName: String? = null,
  val currentItemName: String? = null,
  val discoveredCount: Int = 0,
  val importedCount: Int = 0,
  val updatedCount: Int = 0,
  val skippedCount: Int = 0,
  val failedCount: Int = 0,
  val errorMessage: String? = null,
  val wasCancelled: Boolean = false,
  val lastCompletedAt: Long? = null,
)

class MediaLibraryScanner(
  private val mediaItemDao: MediaItemDao,
  private val mediaFolderDao: MediaFolderDao,
  private val documentAccessor: DocumentTreeAccessor,
  private val metadataExtractor: MediaMetadataExtractor,
  private val thumbnailGenerator: ThumbnailGenerator,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val clock: () -> Long = System::currentTimeMillis,
) {

  private val _scanProgress = MutableStateFlow(ScanProgress())
  val scanProgress: StateFlow<ScanProgress> = _scanProgress.asStateFlow()

  private val scanMutex = Mutex()
  private var activeScanJob: Job? = null

  fun launchFolderImport(scope: CoroutineScope, treeUri: Uri): Job {
    activeScanJob?.cancel()
    return scope.launch(ioDispatcher) { importFolder(treeUri) }.also { activeScanJob = it }
  }

  fun launchDocumentsImport(scope: CoroutineScope, uris: List<Uri>): Job {
    activeScanJob?.cancel()
    return scope.launch(ioDispatcher) { importDocuments(uris) }.also { activeScanJob = it }
  }

  fun launchRescanAll(scope: CoroutineScope): Job {
    activeScanJob?.cancel()
    return scope.launch(ioDispatcher) { rescanAll() }.also { activeScanJob = it }
  }

  fun cancelScan() {
    activeScanJob?.cancel()
  }

  suspend fun importFolder(treeUri: Uri): ScanProgress =
    scanMutex.withLock {
      _scanProgress.value = ScanProgress(isScanning = true)
      try {
        val hasDurableAccess =
          documentAccessor.takePersistableReadPermission(treeUri) ||
            documentAccessor.hasPersistedReadPermission(treeUri)
        val folderName = documentAccessor.queryTreeDisplayName(treeUri)
        val now = clock()
        val folderId =
          mediaFolderDao.upsertFolder(
            MediaFolderEntity(
              treeUri = treeUri.toString(),
              displayName = folderName,
              addedAt = now,
              status =
                if (hasDurableAccess) MediaAvailability.AVAILABLE
                else MediaAvailability.PERMISSION_REVOKED,
            )
          )

        if (!hasDurableAccess) {
          markFolderUnavailable(folderId, treeUri.toString(), MediaAvailability.PERMISSION_REVOKED)
          _scanProgress.value =
            ScanProgress(
              failedCount = 1,
              errorMessage =
                "Lilo Studio could not retain folder access. Re-select this folder and allow access.",
              lastCompletedAt = clock(),
            )
          return@withLock _scanProgress.value
        }

        scanFolderInternal(folderId = folderId, treeUri = treeUri, folderName = folderName)

        _scanProgress.update {
          it.copy(
            isScanning = false,
            currentFolderName = null,
            currentItemName = null,
            lastCompletedAt = clock(),
          )
        }
      } catch (cancel: CancellationException) {
        _scanProgress.update {
          it.copy(
            isScanning = false,
            currentFolderName = null,
            currentItemName = null,
            wasCancelled = true,
          )
        }
        throw cancel
      }
      _scanProgress.value
    }

  suspend fun importDocuments(uris: List<Uri>): ScanProgress =
    scanMutex.withLock {
      _scanProgress.value =
        ScanProgress(isScanning = true, currentFolderName = "Selected Files")
      try {
        for (uri in uris) {
          currentCoroutineContext().ensureActive()
          val hasDurableAccess =
            documentAccessor.takePersistableReadPermission(uri) ||
              documentAccessor.hasPersistedReadPermission(uri)
          if (!hasDurableAccess) {
            handleUnavailableDocumentUri(uri, MediaAvailability.PERMISSION_REVOKED)
            _scanProgress.update {
              it.copy(
                failedCount = it.failedCount + 1,
                errorMessage =
                  "Lilo Studio could not retain access to a selected file. Re-select the file to import it.",
              )
            }
            continue
          }
          val (entry, checkResult) = documentAccessor.querySingleDocument(uri)
          when (checkResult) {
            DocumentCheckResult.PermissionRevoked -> {
              handleUnavailableDocumentUri(uri, MediaAvailability.PERMISSION_REVOKED)
              _scanProgress.update { it.copy(failedCount = it.failedCount + 1) }
            }
            DocumentCheckResult.Missing -> {
              handleUnavailableDocumentUri(uri, MediaAvailability.MISSING)
              _scanProgress.update { it.copy(failedCount = it.failedCount + 1) }
            }
            is DocumentCheckResult.Error -> {
              _scanProgress.update {
                it.copy(failedCount = it.failedCount + 1, errorMessage = checkResult.reason)
              }
            }
            DocumentCheckResult.Readable -> {
              if (entry != null) {
                processDiscoveredEntry(entry = entry, sourceTreeUri = null)
              } else {
                _scanProgress.update { it.copy(skippedCount = it.skippedCount + 1) }
              }
            }
          }
        }

        _scanProgress.update {
          it.copy(
            isScanning = false,
            currentFolderName = null,
            currentItemName = null,
            lastCompletedAt = clock(),
          )
        }
      } catch (cancel: CancellationException) {
        _scanProgress.update {
          it.copy(
            isScanning = false,
            currentFolderName = null,
            currentItemName = null,
            wasCancelled = true,
          )
        }
        throw cancel
      }
      _scanProgress.value
    }

  suspend fun rescanAll(): ScanProgress =
    scanMutex.withLock {
      _scanProgress.value = ScanProgress(isScanning = true)
      try {
        val folders = mediaFolderDao.getAllFoldersSync()
        for (folder in folders) {
          currentCoroutineContext().ensureActive()
          val treeUri = Uri.parse(folder.treeUri)
          scanFolderInternal(
            folderId = folder.id,
            treeUri = treeUri,
            folderName = folder.displayName,
          )
        }

        // Re-verify individually imported documents that do not belong to a scanned folder
        val standalone = mediaItemDao.getStandaloneMedia()
        if (standalone.isNotEmpty()) {
          _scanProgress.update { it.copy(currentFolderName = "Imported Files") }
        }
        for (item in standalone) {
          currentCoroutineContext().ensureActive()
          _scanProgress.update {
            it.copy(
              discoveredCount = it.discoveredCount + 1,
              currentItemName = item.displayName,
            )
          }
          val uri = Uri.parse(item.contentUri)
          when (documentAccessor.checkDocumentAccess(uri)) {
            DocumentCheckResult.Readable -> {
              val (entry, _) = documentAccessor.querySingleDocument(uri)
              if (entry != null) {
                processDiscoveredEntry(entry = entry, sourceTreeUri = null)
              } else {
                mediaItemDao.updateAvailability(item.id, MediaAvailability.AVAILABLE)
                _scanProgress.update { it.copy(updatedCount = it.updatedCount + 1) }
              }
            }
            DocumentCheckResult.PermissionRevoked -> {
              mediaItemDao.updateAvailability(item.id, MediaAvailability.PERMISSION_REVOKED)
              _scanProgress.update { it.copy(failedCount = it.failedCount + 1) }
            }
            DocumentCheckResult.Missing -> {
              mediaItemDao.updateAvailability(item.id, MediaAvailability.MISSING)
              _scanProgress.update { it.copy(failedCount = it.failedCount + 1) }
            }
            is DocumentCheckResult.Error -> {
              _scanProgress.update { it.copy(failedCount = it.failedCount + 1) }
            }
          }
        }

        _scanProgress.update {
          it.copy(
            isScanning = false,
            currentFolderName = null,
            currentItemName = null,
            lastCompletedAt = clock(),
          )
        }
      } catch (cancel: CancellationException) {
        _scanProgress.update {
          it.copy(
            isScanning = false,
            currentFolderName = null,
            currentItemName = null,
            wasCancelled = true,
          )
        }
        throw cancel
      }
      _scanProgress.value
    }

  private suspend fun scanFolderInternal(
    folderId: Long,
    treeUri: Uri,
    folderName: String,
  ) {
    _scanProgress.update { it.copy(currentFolderName = folderName) }

    val rootDocId = documentAccessor.getTreeRootDocumentId(treeUri)
    if (rootDocId == null) {
      markFolderUnavailable(folderId, treeUri.toString(), MediaAvailability.MISSING)
      _scanProgress.update { it.copy(errorMessage = "Folder URI is invalid or missing") }
      return
    }

    val visitedDocIds = HashSet<String>()
    val pendingDirs = ArrayDeque<Pair<String, String>>()
    val seenFileUris = HashSet<String>()
    var folderMediaCount = 0
    var folderEnumerationClean = true

    pendingDirs.add(rootDocId to "")

    while (pendingDirs.isNotEmpty()) {
      currentCoroutineContext().ensureActive()
      val (dirId, relativePath) = pendingDirs.removeFirst()
      if (!visitedDocIds.add(dirId)) continue

      when (val result = documentAccessor.listChildren(treeUri, dirId)) {
        is FolderListResult.PermissionRevoked -> {
          markFolderUnavailable(
            folderId,
            treeUri.toString(),
            MediaAvailability.PERMISSION_REVOKED,
          )
          _scanProgress.update {
            it.copy(errorMessage = "Read permission revoked for $folderName")
          }
          return
        }
        is FolderListResult.Missing -> {
          if (dirId == rootDocId) {
            markFolderUnavailable(folderId, treeUri.toString(), MediaAvailability.MISSING)
            _scanProgress.update { it.copy(errorMessage = "Folder not found: $folderName") }
            return
          } else {
            folderEnumerationClean = false
          }
        }
        is FolderListResult.ProviderError -> {
          folderEnumerationClean = false
          _scanProgress.update { it.copy(errorMessage = result.reason) }
          if (dirId == rootDocId) return
        }
        is FolderListResult.Success -> {
          for (entry in result.entries) {
            currentCoroutineContext().ensureActive()
            if (entry.isDirectory) {
              if (!visitedDocIds.contains(entry.documentId)) {
                val childPath = if (relativePath.isBlank()) entry.displayName else "$relativePath/${entry.displayName}"
                pendingDirs.add(entry.documentId to childPath)
              }
            } else {
              seenFileUris.add(entry.uri.toString())
              val importedOrUpdated =
                processDiscoveredEntry(entry = entry, sourceTreeUri = treeUri.toString(), sourceFolderPath = relativePath)
              if (importedOrUpdated) {
                folderMediaCount++
              }
            }
          }
        }
      }
    }

    // Reconcile items that were previously indexed under this folder but are no longer listed
    if (folderEnumerationClean) {
      val existingInFolder = mediaItemDao.getBySourceTreeUri(treeUri.toString())
      for (existing in existingInFolder) {
        currentCoroutineContext().ensureActive()
        if (!seenFileUris.contains(existing.contentUri)) {
          mediaItemDao.updateAvailability(existing.id, MediaAvailability.MISSING)
        }
      }
    }

    val updatedFolder = mediaFolderDao.getById(folderId)
    if (updatedFolder != null) {
      mediaFolderDao.update(
        updatedFolder.copy(
          status = MediaAvailability.AVAILABLE,
          lastScannedAt = clock(),
          itemCount = folderMediaCount,
        )
      )
    }
  }

  private suspend fun processDiscoveredEntry(
    entry: DocumentEntry,
    sourceTreeUri: String?,
    sourceFolderPath: String = "",
  ): Boolean {
    _scanProgress.update {
      it.copy(
        discoveredCount = it.discoveredCount + 1,
        currentItemName = entry.displayName,
      )
    }

    val mediaType = MediaFormatClassifier.classify(entry.mimeType, entry.displayName)
    if (mediaType == null) {
      _scanProgress.update { it.copy(skippedCount = it.skippedCount + 1) }
      return false
    }

    val existing = mediaItemDao.getByContentUri(entry.uri.toString())
    val extracted = metadataExtractor.extract(entry.uri, mediaType, entry.mimeType)

    val availability =
      when {
        extracted.permissionRevoked -> MediaAvailability.PERMISSION_REVOKED
        extracted.fileMissing -> MediaAvailability.MISSING
        extracted.unsupportedOrCorrupt -> MediaAvailability.UNSUPPORTED
        else -> MediaAvailability.AVAILABLE
      }

    val thumbnailPath =
      if (availability == MediaAvailability.AVAILABLE) {
        val existingThumbValid =
          existing?.thumbnailPath != null && java.io.File(existing.thumbnailPath).exists()
        if (existingThumbValid) {
          existing?.thumbnailPath
        } else {
          thumbnailGenerator.ensureThumbnail(
            contentUri = entry.uri,
            mediaType = mediaType,
            embeddedArtwork = extracted.embeddedArtwork,
          )
        }
      } else {
        existing?.thumbnailPath
      }

    val now = clock()
    val entity =
      MediaItemEntity(
        contentUri = entry.uri.toString(),
        displayName = entry.displayName,
        mediaType = mediaType,
        mimeType = entry.mimeType,
        duration = extracted.durationMs,
        size = entry.size,
        dateAdded = existing?.dateAdded ?: now,
        lastModified = entry.lastModified,
        availabilityStatus = availability,
        width = extracted.width,
        height = extracted.height,
        artist = extracted.artist,
        album = extracted.album,
        trackTitle = extracted.title,
        sourceTreeUri = sourceTreeUri ?: existing?.sourceTreeUri,
        thumbnailPath = thumbnailPath,
        folderPath = if (sourceTreeUri != null) sourceFolderPath else existing?.folderPath.orEmpty(),
      )

    mediaItemDao.upsertPreservingIdentity(entity)

    if (availability != MediaAvailability.AVAILABLE) {
      _scanProgress.update { it.copy(failedCount = it.failedCount + 1) }
    } else if (existing == null) {
      _scanProgress.update { it.copy(importedCount = it.importedCount + 1) }
    } else {
      _scanProgress.update { it.copy(updatedCount = it.updatedCount + 1) }
    }

    return true
  }

  private suspend fun handleUnavailableDocumentUri(uri: Uri, status: MediaAvailability) {
    val existing = mediaItemDao.getByContentUri(uri.toString()) ?: return
    mediaItemDao.updateAvailability(existing.id, status)
  }

  private suspend fun markFolderUnavailable(
    folderId: Long,
    treeUri: String,
    status: MediaAvailability,
  ) {
    mediaFolderDao.updateStatus(folderId = folderId, status = status, scannedAt = clock())
    mediaItemDao.updateAvailabilityForFolder(treeUri = treeUri, status = status)
  }
}
