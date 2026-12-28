package com.pannulabs.staffvalt.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pannulabs.staffvalt.data.model.DocFolder
import com.pannulabs.staffvalt.data.model.DocumentCategory
import com.pannulabs.staffvalt.data.repository.RestoreState
import com.pannulabs.staffvalt.ui.components.AddDocumentSheet
import com.pannulabs.staffvalt.ui.components.BackupSettingsSheet
import com.pannulabs.staffvalt.ui.components.DocumentDetailSheet
import com.pannulabs.staffvalt.ui.components.launchWithFile
import com.pannulabs.staffvalt.ui.theme.StatusBarIcons
import com.pannulabs.staffvalt.ui.viewer.DocumentViewer
import com.pannulabs.staffvalt.ui.viewmodel.AddPreset
import com.pannulabs.staffvalt.ui.viewmodel.VaultViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val accountState by viewModel.accountState.collectAsStateWithLifecycle()
    val documents by viewModel.allDocuments.collectAsStateWithLifecycle()
    val stats by viewModel.vaultStats.collectAsStateWithLifecycle()
    val isSyncingAll by viewModel.isSyncingAll.collectAsStateWithLifecycle()
    val restoreState by viewModel.restoreState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedDocument by viewModel.selectedDocument.collectAsStateWithLifecycle()
    val viewer by viewModel.viewer.collectAsStateWithLifecycle()
    val viewerDocument = selectedDocument.takeIf { viewer != null }
    val showAddDialog by viewModel.showAddDialog.collectAsStateWithLifecycle()
    val addPreset by viewModel.addPreset.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val saveError by viewModel.saveError.collectAsStateWithLifecycle()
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
    val homeListState = rememberLazyListState()

    VaultScaffold(
        tab = tab,
        openFolder = openFolder,
        onSelectTab = { tabName = it.name },
        onAdd = {
            viewModel.openAdd(
                if (openFolder != null) AddPreset(category = openFolder.category, folder = openFolder)
                else AddPreset(category = defaultCategory)
            )
        },
        homeListState = homeListState,
        snackbarHostState = snackbarHostState,
        // The viewer covers this screen, so screen readers should not find it underneath.
        modifier = if (viewerDocument != null) modifier.clearAndSetSemantics { } else modifier
    ) { shownTab, folder ->
        when {
            folder != null -> FolderScreen(
                folder = folder,
                documents = documents,
                actions = actions,
                onBack = { folderName = null }
            )
            shownTab == HomeTab.SERVICE -> ServiceRecordTab(documents, actions)
            shownTab == HomeTab.PERSONAL -> PersonalTab(documents, actions)
            else -> HomeOverviewTab(
                documents = documents,
                stats = stats,
                accountState = accountState,
                isSyncing = isSyncingAll,
                restoreState = restoreState,
                searchQuery = searchQuery,
                onSearch = { viewModel.searchQuery.value = it },
                showNoScreenLockWarning = showNoScreenLockWarning,
                actions = actions,
                listState = homeListState
            )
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
            isGoogleConnected = accountState.isConnected,
            isSaving = isSaving,
            error = saveError
        )
    }

    selectedDocument?.takeIf { viewer == null }?.let { doc ->
        DocumentDetailSheet(
            document = doc,
            onOpen = { viewModel.openViewer(it) },
            onDismiss = { viewModel.selectedDocumentId.value = null },
            onSyncNow = { id -> viewModel.syncSingleDocument(id) },
            loadAttachment = { viewModel.loadAttachment(it) },
            exportForSharing = { viewModel.exportForSharing(it) },
            onDelete = { d, alsoFromDrive -> viewModel.deleteDocument(d, alsoFromDrive) }
        )
    }

    val shownFile = viewer
    if (viewerDocument != null && shownFile != null) {
        DocumentViewer(
            title = viewerDocument.title,
            state = shownFile,
            onClose = { viewModel.closeViewer() },
            onShare = {
                scope.launch {
                    context.launchWithFile(Intent.ACTION_SEND, viewerDocument) { viewModel.exportForSharing(it) }
                }
            },
            onPassword = { viewModel.openViewer(viewerDocument, it) },
            onOpenElsewhere = {
                scope.launch {
                    context.launchWithFile(Intent.ACTION_VIEW, viewerDocument) { viewModel.exportForSharing(it) }
                }
            }
        )
    }

    if (showAccountDialog) {
        BackupSettingsSheet(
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

/**
 * The frame around every screen: bottom tabs, the add button and the status bar. The add button
 * shrinks to its icon while scrolling down so it covers less of the list, and each tab keeps its
 * scroll position when the user comes back to it.
 */
@Composable
fun VaultScaffold(
    tab: HomeTab,
    openFolder: DocFolder?,
    onSelectTab: (HomeTab) -> Unit,
    onAdd: () -> Unit,
    homeListState: LazyListState,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    content: @Composable (HomeTab, DocFolder?) -> Unit
) {
    var addExpanded by remember(tab, openFolder) { mutableStateOf(true) }
    val scrollWatcher = remember(tab, openFolder) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -1f) addExpanded = false else if (available.y > 1f) addExpanded = true
                return Offset.Zero
            }
        }
    }
    val savedScreens = rememberSaveableStateHolder()
    val onHeroHeader by remember(tab, openFolder) {
        derivedStateOf { tab == HomeTab.HOME && openFolder == null && homeListState.firstVisibleItemIndex == 0 }
    }
    StatusBarIcons(onDarkBackground = onHeroHeader || isSystemInDarkTheme())

    Scaffold(
        modifier = modifier.fillMaxSize().nestedScroll(scrollWatcher),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (openFolder == null) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                        HomeTab.entries.forEach { t ->
                            NavigationBarItem(
                                selected = t == tab,
                                onClick = { onSelectTab(t) },
                                icon = { Icon(if (t == tab) t.selectedIcon else t.icon, contentDescription = null) },
                                label = { Text(t.label, maxLines = 1) },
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
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                expanded = addExpanded && LocalConfiguration.current.fontScale < 1.3f,
                icon = { Icon(Icons.Filled.DocumentScanner, contentDescription = "Add document") },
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
                targetState = tab to openFolder,
                transitionSpec = {
                    val (_, from) = initialState
                    val (_, to) = targetState
                    when {
                        from == null && to != null ->
                            (slideInHorizontally(tween(260)) { it / 6 } + fadeIn(tween(260))) togetherWith fadeOut(tween(120))
                        from != null && to == null ->
                            fadeIn(tween(200)) togetherWith (slideOutHorizontally(tween(200)) { it / 6 } + fadeOut(tween(160)))
                        else -> fadeIn(tween(200)) togetherWith fadeOut(tween(120))
                    }
                },
                label = "screen"
            ) { (shownTab, folder) ->
                if (folder != null) {
                    content(shownTab, folder) // Not saved: a folder opens at its top each time.
                } else {
                    savedScreens.SaveableStateProvider(shownTab.name) { content(shownTab, null) }
                }
            }
            if (!onHeroHeader) {
                // Keeps scrolled text from showing through behind the clock and battery.
                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(MaterialTheme.colorScheme.background)
                )
            }
        }
    }
}
