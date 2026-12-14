package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.drive.GoogleAccountState
import com.example.data.drive.GoogleAuthManager
import com.example.data.drive.GoogleDriveService
import com.example.data.local.AppDatabase
import com.example.data.model.DocumentCategory
import com.example.data.model.DocumentEntity
import com.example.data.model.SyncStatus
import com.example.data.repository.DocumentRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VaultStats(
    val total: Int = 0,
    val personal: Int = 0,
    val service: Int = 0,
    val synced: Int = 0,
    val pendingSync: Int = 0,
    val expiringSoon: Int = 0
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val driveService = GoogleDriveService(application)
    val authManager = GoogleAuthManager(application)
    val repository = DocumentRepository(application, db.documentDao(), driveService, authManager)

    val accountState: StateFlow<GoogleAccountState> = authManager.accountState

    val allDocuments: StateFlow<List<DocumentEntity>> = repository.allDocuments
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val selectedCategory = MutableStateFlow<String?>("ALL") // "ALL", "PERSONAL", "SERVICE"
    val selectedSubtype = MutableStateFlow<String?>(null)
    val searchQuery = MutableStateFlow("")

    private val _isSyncingAll = MutableStateFlow(false)
    val isSyncingAll: StateFlow<Boolean> = _isSyncingAll.asStateFlow()

    private val _eventFlow = MutableSharedFlow<String>()
    val eventFlow = _eventFlow.asSharedFlow()

    val selectedDocument = MutableStateFlow<DocumentEntity?>(null)
    val showAddDialog = MutableStateFlow(false)
    val showAccountDialog = MutableStateFlow(false)

    // Filtered documents combining category, subtype, and search query
    val filteredDocuments: StateFlow<List<DocumentEntity>> = combine(
        allDocuments,
        selectedCategory,
        selectedSubtype,
        searchQuery
    ) { docs, category, subtype, query ->
        docs.filter { doc ->
            val matchesCategory = when (category) {
                "PERSONAL" -> doc.category == DocumentCategory.PERSONAL.name
                "SERVICE" -> doc.category == DocumentCategory.SERVICE.name
                else -> true
            }
            val matchesSubtype = subtype == null || doc.docType.equals(subtype, ignoreCase = true)
            val matchesQuery = query.isBlank() ||
                doc.title.contains(query, ignoreCase = true) ||
                doc.docType.contains(query, ignoreCase = true) ||
                (doc.documentNumber?.contains(query, ignoreCase = true) == true) ||
                (doc.issuingAuthority?.contains(query, ignoreCase = true) == true) ||
                (doc.notes?.contains(query, ignoreCase = true) == true)

            matchesCategory && matchesSubtype && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Dynamic stats computation
    val vaultStats: StateFlow<VaultStats> = allDocuments.combine(accountState) { docs, _ ->
        val total = docs.size
        val personal = docs.count { it.category == DocumentCategory.PERSONAL.name }
        val service = docs.count { it.category == DocumentCategory.SERVICE.name }
        val synced = docs.count { it.syncStatus == SyncStatus.SYNCED.name }
        val pending = docs.count { it.syncStatus != SyncStatus.SYNCED.name }
        val expiring = docs.count { isExpiringSoon(it.expiryDate) }

        VaultStats(
            total = total,
            personal = personal,
            service = service,
            synced = synced,
            pendingSync = pending,
            expiringSoon = expiring
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VaultStats()
    )

    init {
        // Seed initial example documents if empty
        viewModelScope.launch {
            repository.allDocuments.collect { docs ->
                if (docs.isEmpty()) {
                    seedStarterDocuments()
                }
            }
        }
    }

    private suspend fun seedStarterDocuments() {
        val sample1 = DocumentEntity(
            title = "Passport (Front & Back)",
            category = DocumentCategory.PERSONAL.name,
            docType = "Passport",
            documentNumber = "Z98471203",
            issuingAuthority = "Passport Authority",
            issueDate = "2023-01-15",
            expiryDate = "2033-01-14",
            notes = "Official international identification document. Kept securely.",
            syncStatus = SyncStatus.LOCAL_ONLY.name
        )
        val sample2 = DocumentEntity(
            title = "Employment Agreement & Offer Letter",
            category = DocumentCategory.SERVICE.name,
            docType = "Employment Contract / Agreement",
            documentNumber = "EMP-2024-884",
            issuingAuthority = "Global Tech Enterprises Inc.",
            issueDate = "2024-03-01",
            expiryDate = null,
            notes = "Signed employment agreement detailing role, benefits, and workplace terms.",
            syncStatus = SyncStatus.LOCAL_ONLY.name
        )
        val sample3 = DocumentEntity(
            title = "Annual Appraisal & Increment Letter",
            category = DocumentCategory.SERVICE.name,
            docType = "Annual Appraisal / Increment Letter",
            documentNumber = "HR-APP-2025-01",
            issuingAuthority = "Human Resources Department",
            issueDate = "2025-04-10",
            expiryDate = null,
            notes = "Annual performance evaluation and merit salary revision notice.",
            syncStatus = SyncStatus.LOCAL_ONLY.name
        )

        db.documentDao().insertDocument(sample1)
        db.documentDao().insertDocument(sample2)
        db.documentDao().insertDocument(sample3)
    }

    fun saveDocument(
        title: String,
        category: String,
        docType: String,
        documentNumber: String?,
        issuingAuthority: String?,
        issueDate: String?,
        expiryDate: String?,
        notes: String?,
        fileUri: Uri?,
        mimeType: String?,
        autoSync: Boolean
    ) {
        viewModelScope.launch {
            try {
                val newId = repository.saveDocument(
                    title = title,
                    category = category,
                    docType = docType,
                    documentNumber = documentNumber,
                    issuingAuthority = issuingAuthority,
                    issueDate = issueDate,
                    expiryDate = expiryDate,
                    notes = notes,
                    fileUri = fileUri,
                    mimeType = mimeType,
                    autoSync = autoSync
                )
                _eventFlow.emit("Document saved successfully!")
                showAddDialog.value = false
            } catch (e: Exception) {
                _eventFlow.emit("Failed to save: ${e.message}")
            }
        }
    }

    fun syncSingleDocument(documentId: Long) {
        viewModelScope.launch {
            _eventFlow.emit("Syncing to Google Drive...")
            val success = repository.syncDocumentToDrive(documentId)
            if (success) {
                _eventFlow.emit("Document backed up to Google Drive folder!")
            } else {
                _eventFlow.emit("Sync failed. Check Google connection.")
            }
        }
    }

    fun syncAllPending() {
        viewModelScope.launch {
            _isSyncingAll.value = true
            _eventFlow.emit("Starting backup to Google Drive...")
            try {
                val count = repository.syncAllPending()
                _eventFlow.emit("Backed up $count document(s) to 'StaffVault Documents' on Google Drive!")
            } catch (e: Exception) {
                _eventFlow.emit("Backup error: ${e.message}")
            } finally {
                _isSyncingAll.value = false
            }
        }
    }

    fun deleteDocument(document: DocumentEntity, deleteFromDrive: Boolean) {
        viewModelScope.launch {
            try {
                repository.deleteDocument(document, deleteFromDrive)
                if (selectedDocument.value?.id == document.id) {
                    selectedDocument.value = null
                }
                _eventFlow.emit("Document deleted" + if (deleteFromDrive) " (including from Drive)" else "")
            } catch (e: Exception) {
                _eventFlow.emit("Error deleting: ${e.message}")
            }
        }
    }

    fun handleGoogleSignInResult(data: Intent?) {
        viewModelScope.launch {
            val result = authManager.handleSignInResult(data)
            result.onSuccess { state ->
                _eventFlow.emit("Connected Google Drive: ${state.email}")
                // Auto sync pending docs if enabled
                if (state.autoSyncEnabled) {
                    syncAllPending()
                }
            }.onFailure { e ->
                _eventFlow.emit("Sign in cancelled or failed")
            }
        }
    }

    fun connectManualDemo(email: String, name: String) {
        authManager.connectAccountManual(email, name)
        viewModelScope.launch {
            _eventFlow.emit("Connected with Google Drive as $email")
            syncAllPending()
        }
    }

    fun disconnectGoogleAccount() {
        authManager.disconnectAccount()
        viewModelScope.launch {
            _eventFlow.emit("Google Account disconnected.")
        }
    }

    fun setAutoSync(enabled: Boolean) {
        authManager.setAutoSync(enabled)
        viewModelScope.launch {
            _eventFlow.emit("Auto-sync to Google Drive " + if (enabled) "Enabled" else "Disabled")
        }
    }

    private fun isExpiringSoon(expiryDateStr: String?): Boolean {
        if (expiryDateStr.isNullOrBlank()) return false
        try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val date = sdf.parse(expiryDateStr) ?: return false
            val diffMs = date.time - System.currentTimeMillis()
            val diffDays = diffMs / (1000 * 60 * 60 * 24)
            return diffDays in 0..90 // Expiring within 90 days
        } catch (e: Exception) {
            return false
        }
    }
}
