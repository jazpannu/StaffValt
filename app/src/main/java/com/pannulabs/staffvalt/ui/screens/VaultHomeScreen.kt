package com.pannulabs.staffvalt.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pannulabs.staffvalt.ui.components.AddDocumentSheet
import com.pannulabs.staffvalt.ui.components.DocumentCard
import com.pannulabs.staffvalt.ui.components.DocumentDetailSheet
import com.pannulabs.staffvalt.ui.components.GoogleDriveBanner
import com.pannulabs.staffvalt.ui.components.GoogleDriveSettingsDialog
import com.pannulabs.staffvalt.ui.components.StatsHeader
import com.pannulabs.staffvalt.ui.theme.PrimaryBlue
import com.pannulabs.staffvalt.ui.theme.StatusSuccess
import com.pannulabs.staffvalt.ui.viewmodel.VaultViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultHomeScreen(
    viewModel: VaultViewModel,
    modifier: Modifier = Modifier,
    showNoScreenLockWarning: Boolean = false
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val accountState by viewModel.accountState.collectAsStateWithLifecycle()
    val documents by viewModel.filteredDocuments.collectAsStateWithLifecycle()
    val stats by viewModel.vaultStats.collectAsStateWithLifecycle()
    val isSyncingAll by viewModel.isSyncingAll.collectAsStateWithLifecycle()

    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedSubtype by viewModel.selectedSubtype.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

    val selectedDocument by viewModel.selectedDocument.collectAsStateWithLifecycle()
    val showAddDialog by viewModel.showAddDialog.collectAsStateWithLifecycle()
    val showAccountDialog by viewModel.showAccountDialog.collectAsStateWithLifecycle()

    // Listen to ViewModel events (Snackbars)
    LaunchedEffect(Unit) {
        viewModel.eventFlow.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Google's Drive consent screen
    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onConsentResult(result.resultCode, result.data)
    }
    LaunchedEffect(Unit) {
        viewModel.consentRequests.collect { sender ->
            consentLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(PrimaryBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column {
                            Text(
                                text = "StaffVault",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Employee Documents & Drive Backup",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    // Google Drive Status Chip in Top Bar
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { viewModel.showAccountDialog.value = true }
                            .testTag("top_bar_drive_chip"),
                        shape = RoundedCornerShape(20.dp),
                        color = if (accountState.isConnected) {
                            StatusSuccess.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (accountState.isConnected) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = if (accountState.isConnected) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (accountState.isConnected) "Drive OK" else "Drive Off",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (accountState.isConnected) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.showAccountDialog.value = true },
                        modifier = Modifier.testTag("top_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { viewModel.showAddDialog.value = true },
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("add_document_fab"),
                containerColor = PrimaryBlue,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = "Add Document")
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add Document", fontWeight = FontWeight.Bold)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Google Drive Auto-Sync Banner
            if (showNoScreenLockWarning) {
                item(key = "no_screen_lock") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Your phone has no screen lock, so StaffVault can't lock itself. Set a PIN, pattern or fingerprint in your phone's settings to protect your documents.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            item(key = "drive_banner") {
                GoogleDriveBanner(
                    accountState = accountState,
                    isSyncing = isSyncingAll,
                    pendingCount = stats.pendingSync,
                    onConnectGoogle = { viewModel.connectGoogle() },
                    onSyncAll = { viewModel.syncAllPending() },
                    onOpenSettings = { viewModel.showAccountDialog.value = true }
                )
            }

            // Stats Dashboard Card
            item(key = "stats_dashboard") {
                StatsHeader(
                    stats = stats,
                    selectedCategory = selectedCategory,
                    onSelectCategory = { cat ->
                        viewModel.selectedCategory.value = cat
                    }
                )
            }

            // Search Bar & Filter Chips
            item(key = "search_and_filters") {
                Column {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.searchQuery.value = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_input_field"),
                        placeholder = { Text("Search title, doc #, authority...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.searchQuery.value = "" }) {
                                    Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedContainerColor = MaterialTheme.colorScheme.surface
                        )
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Subcategory Filter Chips Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedSubtype == null,
                            onClick = { viewModel.selectedSubtype.value = null },
                            label = { Text("All Types", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlue.copy(alpha = 0.15f),
                                selectedLabelColor = PrimaryBlue
                            ),
                            shape = RoundedCornerShape(8.dp)
                        )

                        val popularFilters = listOf("Passport", "National ID", "Contract", "Salary Slip", "Appraisal", "Tax & PAN")
                        popularFilters.forEach { type ->
                            FilterChip(
                                selected = selectedSubtype == type,
                                onClick = {
                                    viewModel.selectedSubtype.value = if (selectedSubtype == type) null else type
                                },
                                label = { Text(type, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryBlue.copy(alpha = 0.15f),
                                    selectedLabelColor = PrimaryBlue
                                ),
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                }
            }

            // Section Header
            item(key = "section_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (selectedCategory) {
                            "PERSONAL" -> "Personal Documents (${documents.size})"
                            "SERVICE" -> "Service Documents (${documents.size})"
                            else -> "All Vault Documents (${documents.size})"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (selectedCategory != "ALL" || selectedSubtype != null) {
                        Text(
                            text = "Reset Filter",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrimaryBlue,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable {
                                viewModel.selectedCategory.value = "ALL"
                                viewModel.selectedSubtype.value = null
                            }
                        )
                    }
                }
            }

            // Empty State
            if (documents.isEmpty()) {
                item(key = "empty_state") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(PrimaryBlue.copy(alpha = 0.1f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = null,
                                    tint = PrimaryBlue,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No documents found",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (searchQuery.isNotBlank()) "Try adjusting your search query or filter" else "Add your personal IDs or service letters to get started.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Document Cards
            items(
                items = documents,
                key = { it.id }
            ) { doc ->
                DocumentCard(
                    document = doc,
                    onClick = { viewModel.selectedDocumentId.value = doc.id },
                    onSyncClick = { viewModel.syncSingleDocument(doc.id) }
                )
            }

            // Bottom spacer for FAB
            item(key = "bottom_fab_spacer") {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }
    }

    // Add Document Sheet
    if (showAddDialog) {
        AddDocumentSheet(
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
            isGoogleConnected = accountState.isConnected
        )
    }

    // Document Detail Sheet
    selectedDocument?.let { doc ->
        DocumentDetailSheet(
            document = doc,
            onDismiss = { viewModel.selectedDocumentId.value = null },
            onSyncNow = { id -> viewModel.syncSingleDocument(id) },
            loadAttachment = { viewModel.loadAttachment(it) },
            exportForSharing = { viewModel.exportForSharing(it) },
            onDelete = { docToDelete, alsoFromDrive ->
                viewModel.deleteDocument(docToDelete, alsoFromDrive)
            }
        )
    }

    // Google Drive Settings & Account Dialog
    if (showAccountDialog) {
        GoogleDriveSettingsDialog(
            accountState = accountState,
            onDismiss = { viewModel.showAccountDialog.value = false },
            onConnectGoogle = { viewModel.connectGoogle() },
            onDisconnect = {
                viewModel.disconnectGoogleAccount()
            },
            onToggleAutoSync = { enabled ->
                viewModel.setAutoSync(enabled)
            },
            onSyncAll = {
                viewModel.syncAllPending()
            }
        )
    }
}
