package com.pannulabs.staffvalt.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pannulabs.staffvalt.data.drive.GoogleAccountState
import com.pannulabs.staffvalt.data.model.DocFolder
import com.pannulabs.staffvalt.data.model.DocumentCategory
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.data.model.ExpiryRules
import com.pannulabs.staffvalt.data.repository.RestoreState
import com.pannulabs.staffvalt.ui.components.DocumentCard
import com.pannulabs.staffvalt.ui.components.FolderIconTile
import com.pannulabs.staffvalt.ui.components.color
import com.pannulabs.staffvalt.ui.components.prettyDate
import com.pannulabs.staffvalt.ui.theme.HeroGradient
import com.pannulabs.staffvalt.ui.theme.StatusSuccess
import com.pannulabs.staffvalt.ui.theme.StatusWarning
import com.pannulabs.staffvalt.ui.viewmodel.AddPreset
import com.pannulabs.staffvalt.ui.viewmodel.VaultStats
import java.time.LocalDate

/** Room under the list for the floating add button. */
private val FabClearance = 96.dp

private fun List<DocumentEntity>.newestOrderFirst(): List<DocumentEntity> =
    sortedWith(
        compareByDescending<DocumentEntity> { ExpiryRules.parse(it.issueDate) ?: LocalDate.MIN }
            .thenByDescending { it.createdAt }
    )

private fun DocumentEntity.matches(query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return listOfNotNull(title, docType, documentNumber, issuingAuthority, notes, DocFolder.forDocument(this).title)
        .any { it.contains(q, ignoreCase = true) }
}

// ---------------------------------------------------------------------------------------------
// Home
// ---------------------------------------------------------------------------------------------

@Composable
fun HomeOverviewTab(
    documents: List<DocumentEntity>,
    stats: VaultStats,
    accountState: GoogleAccountState,
    isSyncing: Boolean,
    restoreState: RestoreState,
    searchQuery: String,
    onSearch: (String) -> Unit,
    showNoScreenLockWarning: Boolean,
    actions: VaultActions
) {
    val byFolder = remember(documents) { documents.groupBy { DocFolder.forDocument(it) } }
    val attention = remember(documents) {
        documents.filter { ExpiryRules.isExpiringSoon(it.expiryDate) || ExpiryRules.isExpired(it.expiryDate) }
            .sortedBy { it.expiryDate }
    }
    val recent = remember(documents) { documents.sortedByDescending { it.createdAt }.take(4) }
    val results = remember(documents, searchQuery) {
        if (searchQuery.isBlank()) emptyList() else documents.filter { it.matches(searchQuery) }.newestOrderFirst()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("home_list"),
        contentPadding = PaddingValues(bottom = FabClearance)
    ) {
        item(key = "hero") {
            HeroHeader(
                stats = stats,
                accountState = accountState,
                searchQuery = searchQuery,
                onSearch = onSearch,
                actions = actions
            )
        }

        if (searchQuery.isNotBlank()) {
            item(key = "results_title") {
                SectionTitle("${results.size} result${if (results.size == 1) "" else "s"}")
            }
            if (results.isEmpty()) {
                item(key = "no_results") {
                    EmptyHint("Nothing matches \"$searchQuery\". Try an order number, office or type.")
                }
            }
            documentItems(results, actions)
            return@LazyColumn
        }

        if (showNoScreenLockWarning) {
            item(key = "no_screen_lock") {
                Notice(
                    icon = Icons.Filled.Lock,
                    color = MaterialTheme.colorScheme.error,
                    title = "Your phone has no screen lock",
                    text = "StaffVault can't lock itself until you set a PIN, pattern or fingerprint in your phone's settings."
                )
            }
        }

        item(key = "backup") {
            BackupCard(accountState, stats, isSyncing, restoreState, actions)
        }

        if (documents.isEmpty() && restoreState !is RestoreState.Running) {
            item(key = "welcome") { WelcomeCard(actions) }
        }

        if (attention.isNotEmpty()) {
            item(key = "attention_title") { SectionTitle("Needs attention") }
            documentItems(attention, actions, keyPrefix = "attention")
        }

        item(key = "service_title") {
            SectionTitle("Service record", action = "Timeline") { actions.showTab(HomeTab.SERVICE) }
        }
        folderGrid(DocFolder.of(DocumentCategory.SERVICE), byFolder, actions)

        item(key = "personal_title") {
            SectionTitle("Personal file", action = "See all") { actions.showTab(HomeTab.PERSONAL) }
        }
        folderGrid(DocFolder.of(DocumentCategory.PERSONAL), byFolder, actions)

        if (recent.isNotEmpty()) {
            item(key = "recent_title") { SectionTitle("Recently added") }
            documentItems(recent, actions, keyPrefix = "recent")
        }
    }
}

@Composable
private fun HeroHeader(
    stats: VaultStats,
    accountState: GoogleAccountState,
    searchQuery: String,
    onSearch: (String) -> Unit,
    actions: VaultActions
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(HeroGradient)
    ) {
        // Soft light circles for depth.
        Box(
            Modifier
                .padding(start = 220.dp, top = 0.dp)
                .size(220.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.07f))
        )
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("StaffVault", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    Text(
                        "Your service record, safe and in order",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
                DrivePill(accountState, onClick = actions.openSettings)
                IconButton(onClick = actions.openSettings, modifier = Modifier.testTag("top_settings_button")) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = Color.White)
                }
            }

            Spacer(Modifier.height(20.dp))
            Row(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassStat("Service", stats.service.toString(), Modifier.weight(1f)) { actions.showTab(HomeTab.SERVICE) }
                GlassStat("Personal", stats.personal.toString(), Modifier.weight(1f)) { actions.showTab(HomeTab.PERSONAL) }
                GlassStat("Backed up", "${stats.synced}/${stats.total}", Modifier.weight(1f), onClick = actions.openSettings)
            }

            Spacer(Modifier.height(16.dp))
            TextField(
                value = searchQuery,
                onValueChange = onSearch,
                placeholder = { Text("Search orders, numbers, offices…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearch("") }) { Icon(Icons.Filled.Clear, contentDescription = "Clear search") }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp)
                    .testTag("search_input_field")
            )
        }
    }
}

@Composable
private fun DrivePill(accountState: GoogleAccountState, onClick: () -> Unit) {
    val ok = accountState.isConnected && !accountState.needsReauth
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.16f),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("top_bar_drive_chip")
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (ok) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                if (ok) "Drive on" else "Drive off",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun GlassStat(label: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = Color.White)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
    }
}

@Composable
private fun BackupCard(
    accountState: GoogleAccountState,
    stats: VaultStats,
    isSyncing: Boolean,
    restoreState: RestoreState,
    actions: VaultActions
) {
    when {
        !accountState.isConnected -> Notice(
            icon = Icons.Filled.CloudOff,
            color = MaterialTheme.colorScheme.primary,
            title = "Back up to Google Drive",
            text = "Keep a copy of every document in your own Drive, in case this phone is lost.",
            button = "Connect",
            onButton = actions.connectDrive
        )
        accountState.needsReauth -> Notice(
            icon = Icons.Filled.CloudOff,
            color = StatusWarning,
            title = "Sign in to Google again",
            text = "Backups are paused until you sign in again.",
            button = "Sign in",
            onButton = actions.connectDrive
        )
        restoreState is RestoreState.Running -> Notice(
            icon = Icons.Filled.CloudSync,
            color = MaterialTheme.colorScheme.primary,
            title = "Restoring from Google Drive…",
            text = if (restoreState.total == 0) "Looking for documents you backed up earlier."
            else "${restoreState.done} of ${restoreState.total} documents are back on this phone.",
            busy = true
        )
        restoreState is RestoreState.Waiting -> Notice(
            icon = Icons.Filled.CloudOff,
            color = StatusWarning,
            title = "Restore paused",
            text = "Google Drive can't be reached. The restore carries on by itself."
        )
        isSyncing -> Notice(
            icon = Icons.Filled.CloudSync,
            color = MaterialTheme.colorScheme.primary,
            title = "Backing up…",
            text = "${stats.synced} of ${stats.total} documents are in Google Drive.",
            busy = true
        )
        stats.pendingSync > 0 -> Notice(
            icon = Icons.Filled.CloudSync,
            color = StatusWarning,
            title = "${stats.pendingSync} not backed up yet",
            text = "Back them up to Google Drive now.",
            button = "Back up",
            onButton = actions.syncAll
        )
        else -> Unit
    }
}

@Composable
private fun WelcomeCard(actions: VaultActions) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(Modifier.padding(20.dp)) {
            Text("Start your service file", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                "Begin with your first appointment letter and joining order. Scan them with the camera; every page goes into one PDF.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    actions.add(
                        AddPreset(
                            category = DocumentCategory.SERVICE,
                            folder = DocFolder.APPOINTMENT,
                            docType = DocFolder.APPOINTMENT.types.first(),
                            startScan = true
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp)
            ) { Text("Scan first appointment letter") }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Service record: a timeline of the career, newest order first
// ---------------------------------------------------------------------------------------------

@Composable
fun ServiceRecordTab(documents: List<DocumentEntity>, actions: VaultActions) {
    val service = remember(documents) {
        documents.filter { it.category == DocumentCategory.SERVICE.name }.newestOrderFirst()
    }
    val counts = remember(service) { service.groupingBy { DocFolder.forDocument(it) }.eachCount() }
    var filterName by rememberSaveable { mutableStateOf<String?>(null) }
    val filter = filterName?.let { DocFolder.valueOf(it) }
    val shown = if (filter == null) service else service.filter { DocFolder.forDocument(it) == filter }
    val byYear = shown.groupBy { ExpiryRules.parse(it.issueDate)?.year?.toString() ?: "Date not set" }

    val joined = service
        .filter { DocFolder.forDocument(it) == DocFolder.APPOINTMENT }
        .mapNotNull { ExpiryRules.parse(it.issueDate) }
        .minOrNull()

    // The highest of the three MACP upgradations on file, e.g. "2nd".
    val macpTypes = service.map { it.docType.lowercase() }.toSet()
    val macpReached = listOf("3rd", "2nd", "1st").firstOrNull { "$it macp order" in macpTypes }
        ?: (counts[DocFolder.MACP] ?: 0).toString()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = FabClearance)) {
        item(key = "header") {
            TabHeader("Service record", "Your career, order by order", actions)
        }
        item(key = "glance") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlanceTile("In service since", joined?.year?.toString() ?: "—", Modifier.weight(1f))
                GlanceTile("Transfers", (counts[DocFolder.TRANSFER] ?: 0).toString(), Modifier.weight(1f))
                GlanceTile("Promotions", (counts[DocFolder.PROMOTION] ?: 0).toString(), Modifier.weight(1f))
                GlanceTile("MACP", macpReached, Modifier.weight(1f))
            }
        }
        item(key = "filters") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filter == null,
                    onClick = { filterName = null },
                    label = { Text("All ${service.size}") },
                    shape = RoundedCornerShape(50)
                )
                DocFolder.of(DocumentCategory.SERVICE).forEach { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filterName = if (filter == f) null else f.name },
                        label = { Text("${f.title} ${counts[f] ?: 0}") },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = f.color.copy(alpha = 0.16f),
                            selectedLabelColor = f.color
                        )
                    )
                }
            }
        }

        if (shown.isEmpty()) {
            item(key = "empty") {
                EmptyHint(
                    if (filter == null) "Add your first appointment letter to start your service timeline."
                    else "No ${filter.title.lowercase()} documents yet.",
                    button = "Add ${filter?.title?.lowercase() ?: "first appointment"}",
                    onButton = {
                        val f = filter ?: DocFolder.APPOINTMENT
                        actions.add(AddPreset(category = DocumentCategory.SERVICE, folder = f))
                    }
                )
            }
        }

        byYear.forEach { (year, docs) ->
            item(key = "year_$year") {
                Text(
                    year,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp)
                )
            }
            items(docs, key = { "t_${it.id}" }) { doc ->
                TimelineEntry(doc, isLast = doc == docs.last(), onClick = { actions.openDocument(doc.id) })
            }
        }
    }
}

@Composable
private fun GlanceTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TimelineEntry(doc: DocumentEntity, isLast: Boolean, onClick: () -> Unit) {
    val folder = DocFolder.forDocument(doc)
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(horizontal = 16.dp)
    ) {
        Box(
            Modifier
                .width(40.dp)
                .fillMaxHeight()
                .drawBehind {
                    val x = size.width / 2
                    drawLine(
                        lineColor,
                        Offset(x, 0f),
                        Offset(x, if (isLast) 28.dp.toPx() else size.height),
                        strokeWidth = 2.dp.toPx()
                    )
                },
            contentAlignment = Alignment.TopCenter
        ) {
            FolderIconTile(folder, size = 32.dp, solid = true, modifier = Modifier.padding(top = 12.dp))
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onClick)
                .testTag("timeline_${doc.id}")
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        doc.docType,
                        style = MaterialTheme.typography.labelMedium,
                        color = folder.color,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    prettyDate(doc.issueDate)?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (!doc.title.equals(doc.docType, ignoreCase = true)) {
                    Text(doc.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val meta = listOfNotNull(
                    doc.documentNumber?.takeIf { it.isNotBlank() }?.let { "Order no. $it" },
                    doc.issuingAuthority?.takeIf { it.isNotBlank() }
                ).joinToString("  ·  ")
                if (meta.isNotEmpty()) {
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                doc.notes?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Personal file
// ---------------------------------------------------------------------------------------------

@Composable
fun PersonalTab(documents: List<DocumentEntity>, actions: VaultActions) {
    val personal = remember(documents) { documents.filter { it.category == DocumentCategory.PERSONAL.name } }
    val byFolder = remember(personal) { personal.groupBy { DocFolder.forDocument(it) } }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = FabClearance)) {
        item(key = "header") { TabHeader("Personal file", "IDs, certificates, bank and family papers", actions) }
        folderGrid(DocFolder.of(DocumentCategory.PERSONAL), byFolder, actions)
        DocFolder.of(DocumentCategory.PERSONAL).forEach { f ->
            val docs = byFolder[f].orEmpty()
            if (docs.isNotEmpty()) {
                item(key = "h_${f.name}") {
                    SectionTitle(f.title, action = "Open") { actions.openFolder(f) }
                }
                documentItems(docs.newestOrderFirst(), actions, keyPrefix = f.name)
            }
        }
        if (personal.isEmpty()) {
            item(key = "empty") {
                EmptyHint(
                    "Keep your Aadhaar, PAN, certificates and bank papers here, ready whenever an office asks for them.",
                    button = "Add Aadhaar card",
                    onButton = {
                        actions.add(AddPreset(DocumentCategory.PERSONAL, DocFolder.IDENTITY, "Aadhaar Card"))
                    }
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// One folder, with a checklist of the documents it usually holds
// ---------------------------------------------------------------------------------------------

@Composable
fun FolderScreen(folder: DocFolder, documents: List<DocumentEntity>, actions: VaultActions, onBack: () -> Unit) {
    val docs = remember(documents, folder) {
        documents.filter { DocFolder.forDocument(it) == folder }.newestOrderFirst()
    }
    val have = remember(docs) { docs.groupingBy { it.docType.lowercase() }.eachCount() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = FabClearance)) {
        item(key = "header") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(folder.color.copy(alpha = 0.08f))
                    .statusBarsPadding()
                    .padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 20.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("folder_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    FolderIconTile(folder, size = 56.dp, solid = true)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(folder.title, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "${docs.size} document${if (docs.size == 1) "" else "s"} · ${folder.subtitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "checklist_title") { SectionTitle("Checklist") }
        item(key = "checklist") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    folder.types.filterNot { it.startsWith("Other") }.forEach { type ->
                        val count = have[type.lowercase()] ?: 0
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    actions.add(AddPreset(folder.category, folder, type, startScan = count == 0))
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (count > 0) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                                contentDescription = null,
                                tint = if (count > 0) StatusSuccess else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(type, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            if (count > 0) {
                                Text(
                                    if (count == 1) "Saved" else "$count saved",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Icon(Icons.Filled.Add, contentDescription = "Add $type", tint = folder.color, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }

        if (docs.isNotEmpty()) {
            item(key = "docs_title") { SectionTitle("Documents") }
            documentItems(docs, actions)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------------------------

private fun LazyListScope.documentItems(docs: List<DocumentEntity>, actions: VaultActions, keyPrefix: String = "doc") {
    items(docs, key = { "${keyPrefix}_${it.id}" }) { doc ->
        DocumentCard(
            document = doc,
            onClick = { actions.openDocument(doc.id) },
            onSyncClick = { actions.syncDocument(doc.id) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
        )
    }
}

private fun LazyListScope.folderGrid(
    folders: List<DocFolder>,
    byFolder: Map<DocFolder, List<DocumentEntity>>,
    actions: VaultActions
) {
    folders.chunked(2).forEach { pair ->
        item(key = "grid_${pair.first().name}") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { f ->
                    FolderTile(f, byFolder[f]?.size ?: 0, Modifier.weight(1f)) { actions.openFolder(f) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FolderTile(folder: DocFolder, count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("folder_${folder.name.lowercase()}")
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                FolderIconTile(folder, size = 42.dp)
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (count > 0) folder.color.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        count.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (count > 0) folder.color else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(folder.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                folder.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TabHeader(title: String, subtitle: String, actions: VaultActions) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = actions.openSettings) {
            Icon(Icons.Filled.Settings, contentDescription = "Settings")
        }
    }
}

@Composable
private fun SectionTitle(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 20.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (action != null) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun Notice(
    icon: ImageVector,
    color: Color,
    title: String,
    text: String,
    button: String? = null,
    onButton: () -> Unit = {},
    busy: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.2f)),
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = color)
                else Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (button != null) {
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(onClick = onButton, shape = RoundedCornerShape(12.dp)) { Text(button) }
            }
        }
    }
}

@Composable
private fun EmptyHint(text: String, button: String? = null, onButton: () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (button != null) {
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onButton,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors()
            ) { Text(button) }
        }
    }
}
