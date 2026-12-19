package com.pannulabs.staffvalt.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class DocumentCategory(val displayName: String, val description: String) {
    PERSONAL("Personal Documents", "Identity, Education, Medical, Tax & Banking"),
    SERVICE("Service Documents", "Employment, Contracts, Payroll, Appraisals & Badges")
}

enum class SyncStatus(val label: String) {
    SYNCED("Synced to Drive"),
    PENDING_SYNC("Pending Sync"),
    SYNCING("Syncing..."),
    LOCAL_ONLY("Local Only"),
    ERROR("Sync Failed")
}

object PredefinedDocTypes {
    val personalTypes = listOf(
        "Passport",
        "National ID / Aadhaar / SSN",
        "Driver's License",
        "PAN / Tax ID",
        "Educational Degree / Diploma",
        "Academic Transcript",
        "Health & Medical Insurance",
        "Banking & Cancelled Cheque",
        "Address Proof / Utility Bill",
        "Personal Certificate",
        "Other Personal Document"
    )

    val serviceTypes = listOf(
        "Offer Letter",
        "Employment Contract / Agreement",
        "Joining & Appointment Letter",
        "Salary Slip / Pay Stub",
        "Annual Appraisal / Increment Letter",
        "Experience & Relieving Letter",
        "Professional Certification / Badge",
        "Non-Disclosure Agreement (NDA)",
        "Employee ID / Badge Scan",
        "Leave / Deputation Approval",
        "Company Policy Acknowledgment",
        "Other Service Document"
    )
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
