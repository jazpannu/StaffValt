package com.pannulabs.staffvalt.data.repository

import android.net.Uri
import android.util.Log
import com.pannulabs.staffvalt.data.drive.BackupCatalog
import com.pannulabs.staffvalt.data.drive.DriveHttpException
import com.pannulabs.staffvalt.data.drive.DriveRestorer
import com.pannulabs.staffvalt.data.drive.GoogleAuthManager
import com.pannulabs.staffvalt.data.drive.GoogleDriveService
import com.pannulabs.staffvalt.data.drive.RestoreTarget
import com.pannulabs.staffvalt.data.drive.UploadSource
import com.pannulabs.staffvalt.data.local.DocumentDao
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.data.model.SyncStatus
import com.pannulabs.staffvalt.security.EncryptedFileStore
import com.pannulabs.staffvalt.security.FileNames
import com.pannulabs.staffvalt.ui.viewer.DocumentPages
import com.pannulabs.staffvalt.ui.viewer.PdfPages
import com.pannulabs.staffvalt.ui.viewer.PhotoPages
import com.pannulabs.staffvalt.ui.viewer.UnsupportedDocumentException
import com.pannulabs.staffvalt.ui.viewer.decodePhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream

/** Result of one attempt to back a document up to Google Drive. */
enum class SyncOutcome {
    SUCCESS,

    /** A network or server problem; trying again later may work. */
    RETRY,

    /** Google needs the user to sign in again. */
    NEEDS_AUTH,

    /** No Google account is connected. */
    NOT_CONNECTED,

    /** The document can't be uploaded as it is (for example its file is missing). */
    FAILED
}

/** Progress of bringing earlier backups back from Google Drive. */
sealed interface RestoreState {
    data object Idle : RestoreState

    /** [total] is 0 while Drive is still being searched. */
    data class Running(val done: Int, val total: Int) : RestoreState

    /** Stopped by a network or server problem; it carries on by itself. */
    data object Waiting : RestoreState

    data class Finished(val restored: Int, val failed: Int) : RestoreState

    data class Failed(val message: String) : RestoreState
}

class DocumentRepository(
    private val documentDao: DocumentDao,
    private val driveService: GoogleDriveService,
    private val authManager: GoogleAuthManager,
    private val fileStore: EncryptedFileStore
) {
    private val tag = "DocumentRepository"
    private val manifestLock = Mutex()

    /**
     * Held while a document is uploaded and while a restore lists Drive, so a file that has just
     * been uploaded, but not yet recorded here, is never mistaken for one to restore.
     */
    private val driveLock = Mutex()
    private val restoreLock = Mutex()

    private val restorer = DriveRestorer(driveService, object : RestoreTarget {
        override suspend fun knownDriveIds() = documentDao.getAllDocumentsOnce().mapNotNull { it.driveFileId }.toSet()
        override fun store(input: InputStream) = fileStore.importStream(input)
        override suspend fun insert(document: DocumentEntity) {
            documentDao.insertDocument(document)
        }
    })

    private val _restoreState = MutableStateFlow<RestoreState>(RestoreState.Idle)
    val restoreState: StateFlow<RestoreState> = _restoreState.asStateFlow()

    val allDocuments: Flow<List<DocumentEntity>> = documentDao.getAllDocuments()

    suspend fun getDocumentById(id: Long): DocumentEntity? = documentDao.getDocumentById(id)

    /**
     * Saves a new document. An attached file is encrypted into the vault first; if that fails the
     * document is not saved and the error is thrown, so a record never silently loses its file.
     * Returns the new id and whether it should be backed up now.
     */
    suspend fun saveDocument(
        title: String,
        category: String,
        docType: String,
        documentNumber: String?,
        issuingAuthority: String?,
        issueDate: String?,
        expiryDate: String?,
        notes: String?,
        fileUri: Uri?,
        originalFileName: String?,
        mimeType: String?,
        autoSync: Boolean
    ): Pair<Long, Boolean> = withContext(Dispatchers.IO) {
        var stored: File? = null
        var size = 0L
        if (fileUri != null) {
            val (file, bytes) = fileStore.importUri(fileUri)
            stored = file
            size = bytes
        }

        val account = authManager.accountState.value
        val shouldSync = autoSync && account.isConnected

        val entity = DocumentEntity(
            title = title.trim(),
            category = category,
            docType = docType,
            documentNumber = documentNumber?.trim()?.takeIf { it.isNotBlank() },
            issuingAuthority = issuingAuthority?.trim()?.takeIf { it.isNotBlank() },
            issueDate = issueDate?.takeIf { it.isNotBlank() },
            expiryDate = expiryDate?.takeIf { it.isNotBlank() },
            notes = notes?.trim()?.takeIf { it.isNotBlank() },
            localFilePath = stored?.absolutePath,
            fileName = if (stored != null) originalFileName else null,
            mimeType = if (stored != null) (mimeType ?: "application/octet-stream") else null,
            fileSizeBytes = size,
            syncStatus = if (shouldSync) SyncStatus.PENDING_SYNC.name else SyncStatus.LOCAL_ONLY.name
        )
        try {
            documentDao.insertDocument(entity) to shouldSync
        } catch (e: Exception) {
            stored?.delete()
            throw e
        }
    }

    suspend fun markPending(ids: List<Long>) = withContext(Dispatchers.IO) {
        ids.forEach { documentDao.setStatus(it, SyncStatus.PENDING_SYNC.name, null) }
    }

    suspend fun unsyncedIds(): List<Long> = withContext(Dispatchers.IO) {
        documentDao.getUnsyncedDocuments().map { it.id }
    }

    /**
     * Uploads one document to the "StaffVault Documents" folder on Google Drive, updating the
     * existing Drive file when there is one. Never reports success unless Drive confirmed it.
     */
    suspend fun syncDocumentToDrive(documentId: Long): SyncOutcome = driveLock.withLock { uploadDocument(documentId) }

    private suspend fun uploadDocument(documentId: Long): SyncOutcome = withContext(Dispatchers.IO) {
        val doc = documentDao.getDocumentById(documentId) ?: return@withContext SyncOutcome.FAILED
        if (!authManager.accountState.value.isConnected) {
            documentDao.setStatus(documentId, SyncStatus.LOCAL_ONLY.name, "Google account not connected")
            return@withContext SyncOutcome.NOT_CONNECTED
        }

        documentDao.setStatus(documentId, SyncStatus.SYNCING.name, null)

        val token = try {
            authManager.getAccessToken()
        } catch (e: Exception) {
            Log.w(tag, "Could not get a Google token", e)
            documentDao.setStatus(documentId, SyncStatus.PENDING_SYNC.name, "Waiting for Google: ${e.message}")
            return@withContext SyncOutcome.RETRY
        }
        if (token == null) {
            documentDao.setStatus(documentId, SyncStatus.ERROR.name, "Sign in to Google again to resume backups")
            return@withContext SyncOutcome.NEEDS_AUTH
        }

        try {
            val folder = driveService.getOrCreateFolder(token, authManager.accountState.value.driveFolderId)
            authManager.saveDriveFolder(folder.id, folder.webViewLink)

            val localFile = doc.localFilePath?.let { File(it) }
            if (doc.localFilePath != null && localFile?.exists() != true) {
                documentDao.setStatus(documentId, SyncStatus.ERROR.name, "The attached file is missing from this device")
                return@withContext SyncOutcome.FAILED
            }

            val description = "StaffVault ${doc.category.lowercase()} document. Type: ${doc.docType}"
            val result = if (localFile != null) {
                driveService.upload(
                    accessToken = token,
                    folderId = folder.id,
                    existingFileId = doc.driveFileId,
                    name = FileNames.driveName(doc.title, doc.category, doc.fileName, doc.mimeType),
                    description = description,
                    source = UploadSource(
                        mimeType = doc.mimeType ?: "application/octet-stream",
                        length = doc.fileSizeBytes.takeIf { it > 0 } ?: -1L,
                        open = { fileStore.openPlaintext(localFile) }
                    )
                )
            } else {
                // A record without an attachment is backed up as a small text file.
                val bytes = BackupCatalog.recordText(doc).toByteArray(Charsets.UTF_8)
                driveService.upload(
                    accessToken = token,
                    folderId = folder.id,
                    existingFileId = doc.driveFileId,
                    name = "${FileNames.safe(doc.title, 60)} (${doc.category}) record.txt",
                    description = description,
                    source = UploadSource("text/plain", bytes.size.toLong()) { bytes.inputStream() }
                )
            }

            documentDao.updateSyncStatus(
                id = documentId,
                status = SyncStatus.SYNCED.name,
                driveFileId = result.fileId,
                driveLink = result.webViewLink,
                folderId = folder.id,
                syncedAt = System.currentTimeMillis(),
                errorMessage = null
            )
            syncManifest(token, folder.id)
            SyncOutcome.SUCCESS
        } catch (e: DriveHttpException) {
            Log.e(tag, "Drive upload failed for doc #$documentId", e)
            when {
                e.isAuthError -> {
                    documentDao.setStatus(documentId, SyncStatus.PENDING_SYNC.name, "Google session expired, retrying")
                    SyncOutcome.RETRY
                }
                e.isRetryable -> {
                    documentDao.setStatus(documentId, SyncStatus.PENDING_SYNC.name, "Drive is busy, will retry")
                    SyncOutcome.RETRY
                }
                else -> {
                    documentDao.setStatus(documentId, SyncStatus.ERROR.name, "Drive refused the upload (HTTP ${e.code})")
                    SyncOutcome.FAILED
                }
            }
        } catch (e: IOException) {
            Log.w(tag, "Network problem syncing doc #$documentId", e)
            documentDao.setStatus(documentId, SyncStatus.PENDING_SYNC.name, "No connection, will retry")
            SyncOutcome.RETRY
        } catch (e: Exception) {
            Log.e(tag, "Unexpected sync failure for doc #$documentId", e)
            documentDao.setStatus(documentId, SyncStatus.ERROR.name, e.message ?: "Upload failed")
            SyncOutcome.FAILED
        }
    }

    /**
     * Brings back every document backed up to the connected account's Drive that isn't on this
     * device. With [lastAttempt] a temporary problem is reported instead of waiting for a retry.
     */
    suspend fun restoreFromDrive(lastAttempt: Boolean): SyncOutcome = restoreLock.withLock {
        withContext(Dispatchers.IO) {
            fun retry(message: String): SyncOutcome {
                _restoreState.value = if (lastAttempt) RestoreState.Failed(message) else RestoreState.Waiting
                return SyncOutcome.RETRY
            }
            val email = authManager.accountState.value.email
            if (!authManager.accountState.value.isConnected || email == null) {
                _restoreState.value = RestoreState.Idle
                return@withContext SyncOutcome.NOT_CONNECTED
            }
            _restoreState.value = RestoreState.Running(0, 0)
            try {
                val token = authManager.getAccessToken()
                if (token == null) {
                    _restoreState.value = RestoreState.Failed("Sign in to Google again to restore your documents.")
                    return@withContext SyncOutcome.NEEDS_AUTH
                }
                val (catalogs, files) = driveLock.withLock { restorer.findMissing(token) }
                val result = restorer.restore(token, catalogs, files) { done, total ->
                    _restoreState.value = RestoreState.Running(done, total)
                }
                if (result.failed == 0) authManager.markRestoreDone(email)
                if (result.restored > 0) updateCatalogAfterRestore(token)
                _restoreState.value = RestoreState.Finished(result.restored, result.failed)
                SyncOutcome.SUCCESS
            } catch (e: CancellationException) {
                _restoreState.value = RestoreState.Idle
                throw e
            } catch (e: DriveHttpException) {
                Log.w(tag, "Drive restore stopped", e)
                if (e.isAuthError || e.isRetryable) {
                    retry("Google Drive is busy. Try restoring again later.")
                } else {
                    _restoreState.value = RestoreState.Failed("Drive refused the restore (HTTP ${e.code}).")
                    SyncOutcome.FAILED
                }
            } catch (e: Exception) {
                Log.w(tag, "Restore stopped", e)
                retry("Could not restore from Google Drive. Check your connection and free space.")
            }
        }
    }

    /** Call once the outcome has been shown, so it isn't shown again. */
    fun clearRestoreOutcome() {
        val state = _restoreState.value
        if (state is RestoreState.Finished || state is RestoreState.Failed) {
            _restoreState.compareAndSet(state, RestoreState.Idle)
        }
    }

    /** Records the restored documents in this install's own catalog. Best effort. */
    private suspend fun updateCatalogAfterRestore(token: String) {
        try {
            val folder = driveService.getOrCreateFolder(token, authManager.accountState.value.driveFolderId)
            authManager.saveDriveFolder(folder.id, folder.webViewLink)
            syncManifest(token, folder.id)
        } catch (e: IOException) {
            Log.w(tag, "Catalog update after restore skipped: ${e.message}")
        }
    }

    /** Keeps one catalog file on Drive, listing every document, updated in place. */
    private suspend fun syncManifest(token: String, folderId: String) = manifestLock.withLock {
        try {
            val docs = documentDao.getAllDocumentsOnce()
            val bytes = BackupCatalog.toJson(docs).toByteArray(Charsets.UTF_8)
            val result = driveService.upload(
                accessToken = token,
                folderId = folderId,
                existingFileId = authManager.manifestFileId,
                name = GoogleDriveService.MANIFEST_NAME,
                description = "Index of the documents backed up by StaffVault.",
                source = UploadSource("application/json", bytes.size.toLong()) { bytes.inputStream() }
            )
            authManager.manifestFileId = result.fileId
        } catch (e: Exception) {
            Log.w(tag, "Catalog update skipped: ${e.message}")
        }
    }

    /** Deletes a document from the device and, if asked, from Google Drive. */
    suspend fun deleteDocument(document: DocumentEntity, deleteFromDrive: Boolean): Boolean = withContext(Dispatchers.IO) {
        var driveOk = true
        if (deleteFromDrive && document.driveFileId != null) {
            val token = try { authManager.getAccessToken() } catch (e: Exception) { null }
            driveOk = token != null && driveService.deleteDriveFile(token, document.driveFileId)
        }
        fileStore.delete(document.localFilePath)
        documentDao.deleteDocument(document)
        driveOk
    }

    suspend fun updateDocument(document: DocumentEntity) = withContext(Dispatchers.IO) {
        documentDao.updateDocument(document.copy(updatedAt = System.currentTimeMillis()))
    }

    /** Decrypts an attachment into the share cache so another app can open it. */
    suspend fun exportForSharing(document: DocumentEntity): File = withContext(Dispatchers.IO) {
        val file = document.localFilePath?.let { File(it) } ?: throw IOException("No file attached")
        val name = document.fileName ?: "${FileNames.safe(document.title)}.${FileNames.extensionFor(document.mimeType)}"
        fileStore.exportForSharing(file, name)
    }

    /**
     * Opens an attachment for the in-app viewer. What it is gets read from the file itself, since
     * the type recorded for it can be missing or wrong.
     */
    suspend fun openForViewing(document: DocumentEntity, password: String?): DocumentPages =
        // Not cancellable, so an opened document always reaches the caller, who closes it.
        withContext(NonCancellable + Dispatchers.IO) {
            val file = document.localFilePath?.let { File(it) }?.takeIf { it.exists() }
                ?: throw IOException("No file attached")
            val start = ByteArray(1024)
            val length = fileStore.openPlaintext(file).use { input ->
                var read = 0
                while (read < start.size) {
                    val n = input.read(start, read, start.size - read)
                    if (n < 0) break
                    read += n
                }
                read
            }
            if (String(start, 0, length, Charsets.ISO_8859_1).contains("%PDF-")) {
                PdfPages.open(fileStore.openForViewing(file), password)
            } else {
                PhotoPages(decodePhoto(fileStore.readAll(file), MAX_PHOTO_SIDE) ?: throw UnsupportedDocumentException())
            }
        }

    /** Reads an attachment's decrypted bytes, for showing image previews. */
    suspend fun readAttachment(document: DocumentEntity): ByteArray? = withContext(Dispatchers.IO) {
        val file = document.localFilePath?.let { File(it) }?.takeIf { it.exists() } ?: return@withContext null
        fileStore.readAll(file)
    }

    suspend fun documentsWithExpiry(): List<DocumentEntity> = withContext(Dispatchers.IO) {
        documentDao.getDocumentsWithExpiry()
    }

    private companion object {
        /** Enough to read small print on a scanned card without filling the phone's memory. */
        const val MAX_PHOTO_SIDE = 4096
    }
}
