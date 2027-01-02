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
import com.pannulabs.staffvalt.data.model.DocFolder
import com.pannulabs.staffvalt.data.model.DocumentCategory
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.data.model.ExpiryRules
import com.pannulabs.staffvalt.data.model.SyncStatus
import com.pannulabs.staffvalt.data.repository.RestoreState
import com.pannulabs.staffvalt.sync.SyncScheduler
import com.pannulabs.staffvalt.ui.viewer.PdfPages
import com.pannulabs.staffvalt.ui.viewer.PdfPasswordException
import com.pannulabs.staffvalt.ui.viewer.UnsupportedDocumentException
import com.pannulabs.staffvalt.ui.viewer.ViewerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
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

data class AddPreset(
    val category: DocumentCategory = DocumentCategory.SERVICE,
    val folder: DocFolder? = null,
    val docType: String? = null,
    /** Open the camera scanner straight away. */
    val startScan: Boolean = false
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

    val searchQuery = MutableStateFlow("")

    /** True while any Drive backup is running in the background. */
    val isSyncingAll: StateFlow<Boolean> = WorkManager.getInstance(application)
        .getWorkInfosByTagFlow(SyncScheduler.TAG)
        .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** Progress of bringing earlier backups back from Drive. */
    val restoreState: StateFlow<RestoreState> = flow {
        container.ready.await()
        repository.restoreState.collect { emit(it) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RestoreState.Idle)

    /** The user pressed Restore, so say so even when there was nothing to bring back. */
    private var restoreRequested = false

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

    /** True while the add form's document is being encrypted and saved. */
    val isSaving = MutableStateFlow(false)

    /** Why the last save failed. The add form shows it, since the form covers the snackbar. */
    val saveError = MutableStateFlow<String?>(null)

    /** What the add form opens with: a category, and optionally a folder and type. */
    val addPreset = MutableStateFlow(AddPreset())

    fun openAdd(preset: AddPreset = AddPreset()) {
        addPreset.value = preset
        saveError.value = null
        showAddDialog.value = true
    }
    val showAccountDialog = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            restoreState.collect { state ->
                val message = when (state) {
                    is RestoreState.Finished -> restoreMessage(state)
                    is RestoreState.Failed -> state.message
                    else -> return@collect
                }
                restoreRequested = false
                repository.clearRestoreOutcome()
                message?.let { _eventFlow.emit(it) }
            }
        }
        viewModelScope.launch {
            // Phones connected before restoring existed: fill an empty vault without being asked.
            container.ready.await()
            if (accountState.value.isConnected && !authManager.isRestoreDone && repository.allDocuments.first().isEmpty()) {
                scheduler.restore()
            }
        }
    }

    private fun restoreMessage(result: RestoreState.Finished): String? = when {
        result.failed > 0 ->
            "Restored ${result.restored} document(s). ${result.failed} could not be downloaded; try again from Google Drive settings."
        result.restored > 0 -> "Restored ${result.restored} document(s) from Google Drive."
        restoreRequested -> "No other StaffVault documents were found in this Google Drive."
        else -> null
    }

    fun restoreFromDrive() {
        if (!accountState.value.isConnected) {
            showAccountDialog.value = true
            return
        }
        restoreRequested = true
        scheduler.restore()
    }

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
        if (isSaving.value) return
        isSaving.value = true
        saveError.value = null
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
                discardScan(fileUri)
                showAddDialog.value = false
                isSaving.value = false // Before the message, which waits until the screen has shown it.
                _eventFlow.emit(if (shouldSync) "Document saved. Backing up to Google Drive." else "Document saved securely.")
            } catch (e: Exception) {
                isSaving.value = false
                saveError.value = "Could not save the document: ${e.message}"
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
        // Queued before the message, which waits until the screen has shown it.
        if (!authManager.isRestoreDone) scheduler.restore()
        if (state.autoSyncEnabled) {
            val ids = repository.unsyncedIds()
            if (ids.isNotEmpty()) {
                repository.markPending(ids)
                scheduler.syncAll()
            }
        }
        _eventFlow.emit("Connected Google Drive: ${state.email}")
    }

    fun disconnectGoogleAccount() {
        viewModelScope.launch {
            scheduler.cancelAll()
            authManager.disconnectAccount()
            _eventFlow.emit("Google account disconnected. Your backups stay in your Drive.")
        }
    }

    fun setAutoSync(enabled: Boolean) {
        authManager.setAutoSync(enabled)
        viewModelScope.launch {
            _eventFlow.emit("Auto-backup to Google Drive " + if (enabled) "on" else "off")
        }
    }

    /**
     * Deletes a camera scan's temporary PDF. The scanner writes it unencrypted into this app's
     * cache, so it is removed once it has been encrypted into the vault or the user discards it.
     * Files the user picked from elsewhere are never touched.
     */
    fun discardScan(uri: Uri?) {
        if (uri == null || uri.scheme != "file") return
        val path = uri.path ?: return
        val cache = getApplication<Application>().cacheDir.canonicalPath
        val file = File(path)
        viewModelScope.launch(Dispatchers.IO) {
            if (file.canonicalPath.startsWith(cache + File.separator)) file.delete()
        }
    }

    private val _viewer = MutableStateFlow<ViewerState?>(null)

    /** The open document's file in the in-app viewer, or null when the viewer is closed. */
    val viewer: StateFlow<ViewerState?> = _viewer.asStateFlow()
    private var viewerJob: Job? = null

    fun openViewer(document: DocumentEntity, password: String? = null) {
        val wrongTries = (_viewer.value as? ViewerState.NeedsPassword)?.wrongTries ?: 0
        closeViewer()
        _viewer.value = ViewerState.Loading
        viewerJob = viewModelScope.launch {
            val state = try {
                ViewerState.Ready(repository.openForViewing(document, password))
            } catch (e: CancellationException) {
                throw e
            } catch (e: PdfPasswordException) {
                if (PdfPages.canUsePasswords) ViewerState.NeedsPassword(if (password == null) 0 else wrongTries + 1)
                else ViewerState.Failed("This PDF has a password, and this phone's Android version can't unlock it here.")
            } catch (e: UnsupportedDocumentException) {
                ViewerState.Failed("StaffVault shows PDFs and photos. This is another kind of file.")
            } catch (e: OutOfMemoryError) {
                ViewerState.Failed("The file is too large to show on this phone.")
            } catch (e: Exception) {
                ViewerState.Failed("The file could not be read. It may be damaged.")
            }
            if (isActive) _viewer.value = state else close(state)
        }
    }

    fun closeViewer() {
        viewerJob?.cancel()
        close(_viewer.value)
        _viewer.value = null
    }

    /** Closing waits for a page that is being drawn, so it is done off the main thread. */
    private fun close(state: ViewerState?) {
        if (state is ViewerState.Ready) container.appScope.launch(Dispatchers.IO) { state.pages.close() }
    }

    override fun onCleared() {
        closeViewer()
    }

    suspend fun exportForSharing(document: DocumentEntity): File = repository.exportForSharing(document)

    suspend fun loadAttachment(document: DocumentEntity): ByteArray? = repository.readAttachment(document)
}
