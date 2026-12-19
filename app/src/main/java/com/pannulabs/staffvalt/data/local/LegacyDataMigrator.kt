package com.pannulabs.staffvalt.data.local

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.data.model.SyncStatus
import com.pannulabs.staffvalt.security.EncryptedFileStore
import java.io.File

/**
 * Moves documents saved by the first version of the app (plain database, plain files) into the
 * encrypted database and file store, then deletes the plaintext copies. The three sample
 * documents that version created on its own are left behind.
 */
class LegacyDataMigrator(
    private val context: Context,
    private val dao: DocumentDao,
    private val fileStore: EncryptedFileStore
) {
    private val tag = "LegacyDataMigrator"

    suspend fun migrateIfNeeded() {
        val legacyDb = context.getDatabasePath(AppDatabase.LEGACY_NAME)
        if (!legacyDb.exists()) return
        try {
            val rows = readLegacyRows(legacyDb)
            for (row in rows) {
                if (isSample(row)) continue
                val (path, size) = encryptLegacyFile(row.localFilePath) ?: (null to 0L)
                dao.insertDocument(
                    row.copy(
                        id = 0L,
                        localFilePath = path,
                        fileSizeBytes = if (path != null) size else 0L,
                        // Earlier "synced" states may have been simulated, so everything is re-checked.
                        syncStatus = SyncStatus.LOCAL_ONLY.name,
                        driveFileId = if (row.syncStatus == SyncStatus.SYNCED.name && isRealDriveId(row.driveFileId)) row.driveFileId else null,
                        driveWebViewLink = if (isRealDriveId(row.driveFileId)) row.driveWebViewLink else null,
                        driveFolderId = null,
                        lastSyncedAt = null,
                        syncErrorMessage = null
                    )
                )
            }
            context.deleteDatabase(AppDatabase.LEGACY_NAME)
            File(context.filesDir, "employee_vault_docs").deleteRecursively()
            Log.i(tag, "Moved ${rows.size} legacy rows into the encrypted vault")
        } catch (e: Exception) {
            // Leave the legacy data in place so the next launch can try again.
            Log.e(tag, "Legacy migration failed", e)
        }
    }

    private fun encryptLegacyFile(path: String?): Pair<String, Long>? {
        val file = path?.let { File(it) }?.takeIf { it.exists() && it.length() > 0 } ?: return null
        val (stored, size) = file.inputStream().use { fileStore.importStream(it) }
        return stored.absolutePath to size
    }

    private fun readLegacyRows(file: File): List<DocumentEntity> {
        val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        return db.use {
            it.rawQuery("SELECT * FROM employee_documents", null).use { c ->
                buildList { while (c.moveToNext()) add(c.toEntity()) }
            }
        }
    }

    private fun Cursor.str(name: String): String? =
        getColumnIndex(name).takeIf { it >= 0 && !isNull(it) }?.let { getString(it) }

    private fun Cursor.long(name: String): Long? =
        getColumnIndex(name).takeIf { it >= 0 && !isNull(it) }?.let { getLong(it) }

    private fun Cursor.toEntity() = DocumentEntity(
        title = str("title").orEmpty(),
        category = str("category").orEmpty(),
        docType = str("docType").orEmpty(),
        documentNumber = str("documentNumber"),
        issuingAuthority = str("issuingAuthority"),
        issueDate = str("issueDate"),
        expiryDate = str("expiryDate"),
        notes = str("notes"),
        localFilePath = str("localFilePath"),
        fileName = str("fileName"),
        mimeType = str("mimeType"),
        fileSizeBytes = long("fileSizeBytes") ?: 0L,
        syncStatus = str("syncStatus") ?: SyncStatus.LOCAL_ONLY.name,
        driveFileId = str("driveFileId"),
        driveWebViewLink = str("driveWebViewLink"),
        driveFolderId = str("driveFolderId"),
        lastSyncedAt = long("lastSyncedAt"),
        syncErrorMessage = str("syncErrorMessage"),
        createdAt = long("createdAt") ?: System.currentTimeMillis(),
        updatedAt = long("updatedAt") ?: System.currentTimeMillis()
    )

    companion object {
        private val SAMPLE_NUMBERS = setOf("Z98471203", "EMP-2024-884", "HR-APP-2025-01")

        fun isSample(doc: DocumentEntity): Boolean =
            doc.documentNumber in SAMPLE_NUMBERS && doc.localFilePath == null

        /** The old simulated sync wrote ids starting with "drive_doc_"; real Drive ids never do. */
        fun isRealDriveId(id: String?): Boolean = !id.isNullOrBlank() && !id.startsWith("drive_doc_")
    }
}
