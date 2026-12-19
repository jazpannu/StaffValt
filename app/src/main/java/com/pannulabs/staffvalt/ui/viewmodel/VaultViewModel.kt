package com.pannulabs.staffvalt.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.pannulabs.staffvalt.container
import com.pannulabs.staffvalt.data.drive.ConnectStep
import com.pannulabs.staffvalt.data.drive.GoogleAccountState
import com.pannulabs.staffvalt.data.model.DocumentCategory
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.data.model.ExpiryRules
import com.pannulabs.staffvalt.data.model.SyncStatus
import com.pannulabs.staffvalt.sync.SyncScheduler
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class VaultStats(
    val total: Int = 0,
    val personal: Int = 0,
    val service: Int = 0,
    val synced: Int = 0,
    val pendingSync: Int = 0,
    val expiringSoon: Int = 0
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {
    private val container = application.container
    private val repository = container.repository
    private val authManager = container.authManager
    private val scheduler = container.syncScheduler

    val accountState: StateFlow<GoogleAccountState> = authManager.accountState

    val allDocuments: StateFlow<List<DocumentEntity>> = flow {
        container.ready.await()
        repository.allDocuments.collect { emit(it) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedCategory = MutableStateFlow<String?>("ALL") // "ALL", "PERSONAL", "SERVICE"
    val selectedSubtype = MutableStateFlow<String?>(null)
    val searchQuery = MutableStateFlow("")

    /** True while any Drive backup is running in the background. */
    val isSyncingAll: StateFlow<Boolean> = WorkManager.getInstance(application)
        .getWorkInfosByTagFlow(SyncScheduler.TAG)
        .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _eventFlow = MutableSharedFlow<String>()
    val eventFlow = _eventFlow.asSharedFlow()

    /** Google's consent screens for the UI to launch. */
    private val _consentRequests = MutableSharedFlow<IntentSender>()
    val consentRequests = _consentRequests.asSharedFlow()

    val selectedDocumentId = MutableStateFlow<Long?>(null)

    /** The open document, kept up to date as its sync status changes. */
    val selectedDocument: StateFlow<DocumentEntity?> = combine(allDocuments, selectedDocumentId) { docs, id ->
        id?.let { wanted -> docs.firstOrNull { it.id == wanted } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val showAddDialog = MutableStateFlow(false)
    val showAccountDialog = MutableStateFlow(false)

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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vaultStats: StateFlow<VaultStats> = allDocuments.map { docs ->
        VaultStats(
            total = docs.size,
            personal = docs.count { it.category == DocumentCategory.PERSONAL.name },
            service = docs.count { it.category == DocumentCategory.SERVICE.name },
            synced = docs.count { it.syncStatus == SyncStatus.SYNCED.name },
            pendingSync = docs.count { it.syncStatus != SyncStatus.SYNCED.name },
            expiringSoon = docs.count { ExpiryRules.isExpiringSoon(it.expiryDate) }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VaultStats())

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
        fileName: String?,
        mimeType: String?,
        autoSync: Boolean
    ) {
        viewModelScope.launch {
            try {
                container.ready.await()
                val (newId, shouldSync) = repository.saveDocument(
                    title = title,
                    category = category,
                    docType = docType,
                    documentNumber = documentNumber,
                    issuingAuthority = issuingAuthority,
                    issueDate = issueDate,
                    expiryDate = expiryDate,
                    notes = notes,
                    fileUri = fileUri,
                    originalFileName = fileName,
                    mimeType = mimeType,
                    autoSync = autoSync
                )
                if (shouldSync) scheduler.syncDocument(newId)
                showAddDialog.value = false
                _eventFlow.emit(if (shouldSync) "Document saved. Backing up to Google Drive." else "Document saved securely.")
            } catch (e: Exception) {
                _eventFlow.emit("Could not save the document: ${e.message}")
            }
        }
    }

    fun syncSingleDocument(documentId: Long) {
        viewModelScope.launch {
            if (!accountState.value.isConnected) {
                showAccountDialog.value = true
                return@launch
            }
            repository.markPending(listOf(documentId))
            scheduler.syncDocument(documentId)
            _eventFlow.emit("Backup queued. It will finish even if you close the app.")
        }
    }

    fun syncAllPending() {
        viewModelScope.launch {
            if (!accountState.value.isConnected) {
                showAccountDialog.value = true
                return@launch
            }
            val ids = repository.unsyncedIds()
            if (ids.isEmpty()) {
                _eventFlow.emit("Everything is already backed up.")
                return@launch
            }
            repository.markPending(ids)
            scheduler.syncAll()
            _eventFlow.emit("Backing up ${ids.size} document(s) to Google Drive.")
        }
    }

    fun deleteDocument(document: DocumentEntity, deleteFromDrive: Boolean) {
        viewModelScope.launch {
            try {
                val driveOk = repository.deleteDocument(document, deleteFromDrive)
                if (selectedDocumentId.value == document.id) selectedDocumentId.value = null
                _eventFlow.emit(
                    when {
                        !deleteFromDrive || document.driveFileId == null -> "Document deleted."
                        driveOk -> "Document deleted here and from Google Drive."
                        else -> "Document deleted here, but the Drive copy could not be removed."
                    }
                )
            } catch (e: Exception) {
                _eventFlow.emit("Error deleting: ${e.message}")
            }
        }
    }

    /** Starts connecting Google Drive; may ask the UI to show Google's consent screen. */
    fun connectGoogle() {
        viewModelScope.launch {
            try {
                when (val step = authManager.beginConnect()) {
                    is ConnectStep.ShowConsent -> _consentRequests.emit(step.intentSender)
                    is ConnectStep.Connected -> onConnected(step.state)
                }
            } catch (e: Exception) {
                _eventFlow.emit("Could not reach Google: ${e.message}")
            }
        }
    }

    fun onConsentResult(resultCode: Int, data: Intent?) {
        viewModelScope.launch {
            if (resultCode != Activity.RESULT_OK) {
                _eventFlow.emit("Google sign-in was cancelled.")
                return@launch
            }
            try {
                onConnected(authManager.completeConnect(data))
            } catch (e: Exception) {
                _eventFlow.emit("Google sign-in failed: ${e.message}")
            }
        }
    }

    private suspend fun onConnected(state: GoogleAccountState) {
        _eventFlow.emit("Connected Google Drive: ${state.email}")
        if (state.autoSyncEnabled) {
            val ids = repository.unsyncedIds()
            if (ids.isNotEmpty()) {
                repository.markPending(ids)
                scheduler.syncAll()
            }
        }
    }

    fun disconnectGoogleAccount() {
        viewModelScope.launch {
            scheduler.cancelAll()
            authManager.disconnectAccount()
            _eventFlow.emit("Google account disconnected.")
        }
    }

    fun setAutoSync(enabled: Boolean) {
        authManager.setAutoSync(enabled)
        viewModelScope.launch {
            _eventFlow.emit("Auto-backup to Google Drive " + if (enabled) "on" else "off")
        }
    }

    suspend fun exportForSharing(document: DocumentEntity): File = repository.exportForSharing(document)

    suspend fun loadAttachment(document: DocumentEntity): ByteArray? = repository.readAttachment(document)
}
