package com.pannulabs.staffvalt.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.WorkHistory
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.WorkHistory
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pannulabs.staffvalt.data.model.DocFolder
import com.pannulabs.staffvalt.data.model.DocumentCategory
import com.pannulabs.staffvalt.data.repository.RestoreState
import com.pannulabs.staffvalt.ui.components.AddDocumentSheet
import com.pannulabs.staffvalt.ui.components.DocumentDetailSheet
import com.pannulabs.staffvalt.ui.components.GoogleDriveSettingsDialog
import com.pannulabs.staffvalt.ui.viewmodel.AddPreset
import com.pannulabs.staffvalt.ui.viewmodel.VaultViewModel
import kotlinx.coroutines.flow.collectLatest

enum class HomeTab(val label: String, val selectedIcon: ImageVector, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home),
    SERVICE("Service record", Icons.Filled.WorkHistory, Icons.Outlined.WorkHistory),
    PERSONAL("Personal", Icons.Filled.FolderShared, Icons.Outlined.FolderShared)
}

/** Callbacks every tab and the folder screen share. */
class VaultActions(
    val openDocument: (Long) -> Unit,
    val syncDocument: (Long) -> Unit,
    val openFolder: (DocFolder) -> Unit,
    val add: (AddPreset) -> Unit,
    val openSettings: () -> Unit,
    val connectDrive: () -> Unit,
    val syncAll: () -> Unit,
    val showTab: (HomeTab) -> Unit
)

@Composable
fun VaultHomeScreen(
    viewModel: VaultViewModel,
    modifier: Modifier = Modifier,
    showNoScreenLockWarning: Boolean = false
) {
    val snackbarHostState = remember { SnackbarHostState() }

    val accountState by viewModel.accountState.collectAsStateWithLifecycle()
    val documents by viewModel.allDocuments.collectAsStateWithLifecycle()
    val stats by viewModel.vaultStats.collectAsStateWithLifecycle()
    val isSyncingAll by viewModel.isSyncingAll.collectAsStateWithLifecycle()
    val restoreState by viewModel.restoreState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedDocument by viewModel.selectedDocument.collectAsStateWithLifecycle()
    val showAddDialog by viewModel.showAddDialog.collectAsStateWithLifecycle()
    val addPreset by viewModel.addPreset.collectAsStateWithLifecycle()
    val showAccountDialog by viewModel.showAccountDialog.collectAsStateWithLifecycle()

    var tabName by rememberSaveable { mutableStateOf(HomeTab.HOME.name) }
    var folderName by rememberSaveable { mutableStateOf<String?>(null) }
    val tab = HomeTab.valueOf(tabName)
    val openFolder = folderName?.let { DocFolder.valueOf(it) }

    LaunchedEffect(Unit) {
        viewModel.eventFlow.collectLatest { snackbarHostState.showSnackbar(it) }
    }

    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onConsentResult(result.resultCode, result.data)
    }
    LaunchedEffect(Unit) {
        viewModel.consentRequests.collect { sender ->
            consentLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
    }

    BackHandler(enabled = openFolder != null) { folderName = null }
    BackHandler(enabled = openFolder == null && tab != HomeTab.HOME) { tabName = HomeTab.HOME.name }

    val actions = VaultActions(
        openDocument = { viewModel.selectedDocumentId.value = it },
        syncDocument = { viewModel.syncSingleDocument(it) },
        openFolder = { folderName = it.name },
        add = { viewModel.openAdd(it) },
        openSettings = { viewModel.showAccountDialog.value = true },
        connectDrive = { viewModel.connectGoogle() },
        syncAll = { viewModel.syncAllPending() },
        showTab = { folderName = null; tabName = it.name }
    )

    val defaultCategory = if (tab == HomeTab.PERSONAL) DocumentCategory.PERSONAL else DocumentCategory.SERVICE

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (openFolder == null) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                    HomeTab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = t == tab,
                            onClick = { tabName = t.name },
                            icon = { Icon(if (t == tab) t.selectedIcon else t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("tab_${t.name.lowercase()}")
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    viewModel.openAdd(
                        if (openFolder != null) AddPreset(category = openFolder.category, folder = openFolder)
                        else AddPreset(category = defaultCategory)
                    )
                },
                icon = { Icon(Icons.Filled.DocumentScanner, contentDescription = null) },
                text = { Text("Add document") },
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_document_fab")
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
            AnimatedContent(
                targetState = openFolder?.name ?: tab.name,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "screen"
            ) { key ->
                val folder = DocFolder.entries.firstOrNull { it.name == key }
                when {
                    folder != null -> FolderScreen(
                        folder = folder,
                        documents = documents,
                        actions = actions,
                        onBack = { folderName = null }
                    )
                    key == HomeTab.SERVICE.name -> ServiceRecordTab(documents, actions)
                    key == HomeTab.PERSONAL.name -> PersonalTab(documents, actions)
                    else -> HomeOverviewTab(
                        documents = documents,
                        stats = stats,
                        accountState = accountState,
                        isSyncing = isSyncingAll,
                        restoreState = restoreState,
                        searchQuery = searchQuery,
                        onSearch = { viewModel.searchQuery.value = it },
                        showNoScreenLockWarning = showNoScreenLockWarning,
                        actions = actions
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddDocumentSheet(
            preset = addPreset,
            onDismiss = { viewModel.showAddDialog.value = false },
            onSave = { title, category, docType, docNum, authority, issueDate, expiryDate, notes, uri, fileName, mime, autoSync ->
                viewModel.saveDocument(
                    title = title,
                    category = category,
                    docType = docType,
                    documentNumber = docNum,
                    issuingAuthority = authority,
                    issueDate = issueDate,
                    expiryDate = expiryDate,
                    notes = notes,
                    fileUri = uri,
                    fileName = fileName,
                    mimeType = mime,
                    autoSync = autoSync
                )
            },
            onDiscardScan = { viewModel.discardScan(it) },
            isGoogleConnected = accountState.isConnected
        )
    }

    selectedDocument?.let { doc ->
        DocumentDetailSheet(
            document = doc,
            onDismiss = { viewModel.selectedDocumentId.value = null },
            onSyncNow = { id -> viewModel.syncSingleDocument(id) },
            loadAttachment = { viewModel.loadAttachment(it) },
            exportForSharing = { viewModel.exportForSharing(it) },
            onDelete = { d, alsoFromDrive -> viewModel.deleteDocument(d, alsoFromDrive) }
        )
    }

    if (showAccountDialog) {
        GoogleDriveSettingsDialog(
            accountState = accountState,
            onDismiss = { viewModel.showAccountDialog.value = false },
            onConnectGoogle = { viewModel.connectGoogle() },
            onDisconnect = { viewModel.disconnectGoogleAccount() },
            onToggleAutoSync = { viewModel.setAutoSync(it) },
            onSyncAll = { viewModel.syncAllPending() },
            onRestore = { viewModel.restoreFromDrive() },
            isRestoring = restoreState is RestoreState.Running
        )
    }
}
