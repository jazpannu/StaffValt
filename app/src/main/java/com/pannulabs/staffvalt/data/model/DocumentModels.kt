package com.pannulabs.staffvalt.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class DocumentCategory(val displayName: String, val description: String) {
    PERSONAL("Personal Documents", "Identity, education, certificates, bank & health"),
    SERVICE("Service Documents", "Appointment, transfers, promotions, MACP & increments")
}

enum class SyncStatus(val label: String) {
    SYNCED("Synced to Drive"),
    PENDING_SYNC("Pending Sync"),
    SYNCING("Syncing..."),
    LOCAL_ONLY("Local Only"),
    ERROR("Sync Failed")
}

/** Every standard type, by category, in folder order. See [DocFolder]. */
object PredefinedDocTypes {
    val personalTypes: List<String> = DocFolder.of(DocumentCategory.PERSONAL).flatMap { it.types }
    val serviceTypes: List<String> = DocFolder.of(DocumentCategory.SERVICE).flatMap { it.types }
}

@Entity(tableName = "employee_documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val category: String, // DocumentCategory.name (PERSONAL or SERVICE)
    val docType: String,
    val documentNumber: String? = null,
    val issuingAuthority: String? = null,
    val issueDate: String? = null,
    val expiryDate: String? = null,
    val notes: String? = null,
    val localFilePath: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val fileSizeBytes: Long = 0L,
    val syncStatus: String = SyncStatus.LOCAL_ONLY.name,
    val driveFileId: String? = null,
    val driveWebViewLink: String? = null,
    val driveFolderId: String? = null,
    val lastSyncedAt: Long? = null,
    val syncErrorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
