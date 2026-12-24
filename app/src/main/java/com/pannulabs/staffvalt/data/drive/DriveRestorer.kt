package com.pannulabs.staffvalt.data.drive

import com.pannulabs.staffvalt.data.model.DocumentEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.io.InputStream

/** Where a restore puts what it downloads. */
interface RestoreTarget {
    /** Drive ids of the documents already on this device. */
    suspend fun knownDriveIds(): Set<String>

    /** Encrypts an attachment into the vault. Returns the stored file and its plaintext size. */
    fun store(input: InputStream): Pair<File, Long>

    suspend fun insert(document: DocumentEntity)
}

/** [found] counts files that weren't on this device; [failed] those Drive would not give back. */
data class RestoreResult(val found: Int, val restored: Int, val failed: Int)

/**
 * Brings documents backed up earlier, for example from another phone or before a reinstall, back
 * into the vault. Documents already on the device are skipped, so it can stop at any point and be
 * run again to carry on from there.
 */
class DriveRestorer(private val drive: GoogleDriveService, private val target: RestoreTarget) {

    /** Lists what to restore. No upload may be running, or its file would look like a missing one. */
    suspend fun findMissing(token: String): Pair<List<DriveFile>, List<DriveFile>> {
        val (catalogs, files) = drive.listFiles(token).partition { it.name == GoogleDriveService.MANIFEST_NAME }
        val known = target.knownDriveIds()
        return catalogs to files.filter { it.id !in known }
    }

    /**
     * Downloads [files]. A server or sign-in problem is thrown at once, to be retried. A broken
     * download is thrown too, but only after trying the next file, so one bad file can't keep the
     * others back. Files Drive refuses to give are counted and the rest carry on.
     */
    suspend fun restore(
        token: String,
        catalogs: List<DriveFile>,
        files: List<DriveFile>,
        onProgress: (done: Int, total: Int) -> Unit
    ): RestoreResult {
        if (files.isEmpty()) return RestoreResult(0, 0, 0)
        val entries = readCatalogs(token, catalogs)
        var restored = 0
        var failed = 0
        var broken: IOException? = null
        var brokenInARow = 0
        for (file in files) {
            currentCoroutineContext().ensureActive()
            onProgress(restored + failed, files.size)
            try {
                restoreOne(token, file, entries[file.id])
                restored++
                brokenInARow = 0
            } catch (e: CancellationException) {
                throw e
            } catch (e: DriveHttpException) {
                if (e.isRetryable || e.isAuthError) throw e
                failed++
            } catch (e: IOException) {
                broken = e
                if (++brokenInARow >= 2) throw e
            } catch (e: Exception) {
                failed++
            }
        }
        broken?.let { throw it }
        return RestoreResult(files.size, restored, failed)
    }

    /** Every install writes its own catalog, so all are read; the newest one listing a file wins. */
    private suspend fun readCatalogs(token: String, catalogs: List<DriveFile>): Map<String, CatalogEntry> {
        val entries = HashMap<String, CatalogEntry>()
        for (catalog in catalogs.sortedByDescending { it.modifiedAt ?: 0L }) {
            val parsed = try {
                BackupCatalog.parse(drive.download(token, catalog.id) { it.readBytes() }.toString(Charsets.UTF_8))
            } catch (e: DriveHttpException) {
                if (e.isRetryable || e.isAuthError) throw e
                continue
            } catch (e: org.json.JSONException) {
                continue
            }
            parsed.forEach { entry -> entries.getOrPut(entry.driveFileId) { entry } }
        }
        return entries
    }

    private suspend fun restoreOne(token: String, file: DriveFile, entry: CatalogEntry?) {
        if (BackupCatalog.isRecordOnly(file, entry)) {
            val text = drive.download(token, file.id) { it.readBytes() }.toString(Charsets.UTF_8)
            // The record holds everything, including notes that older catalogs left out.
            val record = BackupCatalog.parseRecordText(file.id, text)?.copy(createdAt = entry?.createdAt)
            target.insert(BackupCatalog.toDocument(file, record ?: entry, null, 0L))
            return
        }
        var stored: File? = null
        try {
            val (path, size) = drive.download(token, file.id) { input ->
                target.store(input).also { stored = it.first }
            }
            currentCoroutineContext().ensureActive()
            target.insert(BackupCatalog.toDocument(file, entry, path.absolutePath, size))
        } catch (e: Exception) {
            stored?.delete()
            throw e
        }
    }
}
