package com.pannulabs.staffvalt.data.repository

import android.net.Uri
import android.util.Log
import com.pannulabs.staffvalt.data.drive.DriveHttpException
import com.pannulabs.staffvalt.data.drive.GoogleAuthManager
import com.pannulabs.staffvalt.data.drive.GoogleDriveService
import com.pannulabs.staffvalt.data.drive.UploadSource
import com.pannulabs.staffvalt.data.local.DocumentDao
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.data.model.SyncStatus
import com.pannulabs.staffvalt.security.EncryptedFileStore
import com.pannulabs.staffvalt.security.FileNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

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

class DocumentRepository(
    private val documentDao: DocumentDao,
    private val driveService: GoogleDriveService,
    private val authManager: GoogleAuthManager,
    private val fileStore: EncryptedFileStore
) {
    private val tag = "DocumentRepository"
    private val manifestLock = Mutex()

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
    suspend fun syncDocumentToDrive(documentId: Long): SyncOutcome = withContext(Dispatchers.IO) {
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
                val bytes = recordText(doc).toByteArray(Charsets.UTF_8)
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

    private fun recordText(doc: DocumentEntity) = buildString {
        appendLine("StaffVault record")
        appendLine("Title: ${doc.title}")
        appendLine("Category: ${doc.category}")
        appendLine("Type: ${doc.docType}")
        doc.documentNumber?.let { appendLine("Number: $it") }
        doc.issuingAuthority?.let { appendLine("Issued by: $it") }
        doc.issueDate?.let { appendLine("Issue date: $it") }
        doc.expiryDate?.let { appendLine("Expiry date: $it") }
        doc.notes?.let { appendLine("Notes: $it") }
    }

    /** Keeps one catalog file on Drive, listing every document, updated in place. */
    private suspend fun syncManifest(token: String, folderId: String) = manifestLock.withLock {
        try {
            val docs = documentDao.getAllDocumentsOnce()
            val array = JSONArray()
            for (d in docs) {
                array.put(JSONObject().apply {
                    put("id", d.id)
                    put("title", d.title)
                    put("category", d.category)
                    put("docType", d.docType)
                    put("documentNumber", d.documentNumber ?: "")
                    put("issuingAuthority", d.issuingAuthority ?: "")
                    put("issueDate", d.issueDate ?: "")
                    put("expiryDate", d.expiryDate ?: "")
                    put("driveFileId", d.driveFileId ?: "")
                    put("syncStatus", d.syncStatus)
                    put("syncedAt", d.lastSyncedAt ?: 0L)
                })
            }
            val bytes = array.toString(2).toByteArray(Charsets.UTF_8)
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

    /** Reads an attachment's decrypted bytes, for showing image previews. */
    suspend fun readAttachment(document: DocumentEntity): ByteArray? = withContext(Dispatchers.IO) {
        val file = document.localFilePath?.let { File(it) }?.takeIf { it.exists() } ?: return@withContext null
        fileStore.readAll(file)
    }

    suspend fun documentsWithExpiry(): List<DocumentEntity> = withContext(Dispatchers.IO) {
        documentDao.getDocumentsWithExpiry()
    }
}
