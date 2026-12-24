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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.pannulabs.staffvalt.ui.theme.TINT_ALPHA
import com.pannulabs.staffvalt.ui.theme.vaultColors
import com.pannulabs.staffvalt.ui.viewmodel.AddPreset
import com.pannulabs.staffvalt.ui.viewmodel.VaultStats
import java.time.LocalDate
import java.time.temporal.ChronoUnit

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
    actions: VaultActions,
    listState: LazyListState = rememberLazyListState()
) {
    val columns = folderColumns()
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
        state = listState,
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
                    EmptyHint(
                        "Nothing matches \"$searchQuery\". Try an order number, office or type.",
                        icon = Icons.Filled.SearchOff,
                        button = "Clear search",
                        onButton = { onSearch("") }
                    )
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
        folderGrid(DocFolder.of(DocumentCategory.SERVICE), byFolder, columns, actions)

        item(key = "personal_title") {
            SectionTitle("Personal", action = "See all") { actions.showTab(HomeTab.PERSONAL) }
        }
        folderGrid(DocFolder.of(DocumentCategory.PERSONAL), byFolder, columns, actions)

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
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(HeroGradient)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "StaffVault",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    modifier = Modifier.semantics { heading() }
                )
                BackupSummary(stats, accountState)
            }
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = actions.openSettings,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = Color.White.copy(alpha = 0.16f),
                    contentColor = Color.White
                ),
                modifier = Modifier.size(48.dp).testTag("top_settings_button")
            ) {
                Icon(Icons.Filled.Settings, contentDescription = "Backup and privacy settings")
            }
        }
        Spacer(Modifier.height(16.dp))
        TextField(
            value = searchQuery,
            onValueChange = onSearch,
            placeholder = { Text("Search orders, numbers, offices", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = if (searchQuery.isEmpty()) null else {
                { IconButton(onClick = { onSearch("") }) { Icon(Icons.Filled.Clear, contentDescription = "Clear search") } }
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = LocalFocusManager.current.let { focus -> KeyboardActions(onSearch = { focus.clearFocus() }) },
            shape = RoundedCornerShape(18.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth().testTag("search_input_field")
        )
    }
}

/** "16 documents · all backed up", with a cloud that shows the same thing at a glance. */
@Composable
private fun BackupSummary(stats: VaultStats, accountState: GoogleAccountState) {
    val connected = accountState.isConnected && !accountState.needsReauth
    val allSafe = connected && stats.total > 0 && stats.synced == stats.total
    val text = when {
        stats.total == 0 -> "Your service record, safe and in order"
        allSafe -> "${countOf(stats.total)} · all backed up"
        connected -> "${countOf(stats.total)} · ${stats.synced} backed up"
        else -> "${countOf(stats.total)} · backup is off"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (stats.total > 0) {
            Icon(
                if (allSafe) Icons.Filled.CloudDone else if (connected) Icons.Filled.CloudUpload else Icons.Filled.CloudOff,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f))
    }
}

private fun countOf(documents: Int) = "$documents document${if (documents == 1) "" else "s"}"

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
            color = MaterialTheme.vaultColors.warning,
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
            color = MaterialTheme.vaultColors.warning,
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
            color = MaterialTheme.vaultColors.warning,
            title = "${stats.pendingSync} not backed up yet",
            text = "Only on this phone",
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
        if (service.isNotEmpty()) {
            item(key = "glance") {
                CareerSummary(
                    joined = joined,
                    transfers = counts[DocFolder.TRANSFER] ?: 0,
                    promotions = counts[DocFolder.PROMOTION] ?: 0,
                    macp = macpReached
                )
            }
        }
        if (service.isNotEmpty()) item(key = "filters") {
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
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
                // Folders with nothing in them would only filter to an empty list.
                DocFolder.of(DocumentCategory.SERVICE).filter { it in counts || it == filter }.forEach { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filterName = if (filter == f) null else f.name },
                        label = { Text("${f.title} ${counts[f] ?: 0}") },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = f.color.copy(alpha = TINT_ALPHA),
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
            item(key = "year_$year") { TimelineYear(year, isFirst = docs.first() == shown.first()) }
            items(docs, key = { "t_${it.id}" }) { doc ->
                TimelineEntry(doc, isLast = doc == shown.last(), onClick = { actions.openDocument(doc.id) })
            }
        }
    }
}

/** When the career started, how long it has been, and the milestones on file. */
@Composable
private fun CareerSummary(joined: LocalDate?, transfers: Int, promotions: Int, macp: String) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            if (joined != null) {
                val years = ChronoUnit.YEARS.between(joined, LocalDate.now()).coerceAtLeast(0)
                Text(
                    "In service since ${prettyDate(joined.toString())}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    if (years == 0L) "First year of service" else "$years year${if (years == 1L) "" else "s"} of service",
                    style = MaterialTheme.typography.headlineSmall
                )
                HorizontalDivider(Modifier.padding(vertical = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Milestone(DocFolder.TRANSFER, transfers.toString(), "Transfers", Modifier.weight(1f))
                Milestone(DocFolder.PROMOTION, promotions.toString(), "Promotions", Modifier.weight(1f))
                Milestone(DocFolder.MACP, macp, "MACP", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Milestone(folder: DocFolder, value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) { }) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = folder.color, maxLines = 1)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The line that ties the timeline together, drawn behind its icons and years. */
@Composable
private fun Modifier.timelineLine(from: Dp? = null, to: Dp? = null): Modifier {
    val color = MaterialTheme.colorScheme.outlineVariant
    return drawBehind {
        val x = size.width / 2
        drawLine(color, Offset(x, from?.toPx() ?: 0f), Offset(x, to?.toPx() ?: size.height), strokeWidth = 2.dp.toPx())
    }
}

@Composable
private fun TimelineYear(year: String, isFirst: Boolean) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.width(40.dp).fillMaxHeight().timelineLine(from = if (isFirst) 24.dp else null),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            year,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(vertical = 10.dp).semantics { heading() }
        )
    }
}

@Composable
private fun TimelineEntry(doc: DocumentEntity, isLast: Boolean, onClick: () -> Unit) {
    val folder = DocFolder.forDocument(doc)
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
                .timelineLine(to = if (isLast) 28.dp else null),
            contentAlignment = Alignment.TopCenter
        ) {
            FolderIconTile(folder, size = 36.dp, solid = true, modifier = Modifier.padding(top = 12.dp))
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
    val columns = folderColumns()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = FabClearance)) {
        item(key = "header") { TabHeader("Personal", "IDs, certificates, bank and family papers", actions) }
        folderGrid(DocFolder.of(DocumentCategory.PERSONAL), byFolder, columns, actions)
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
    val usual = remember(folder) { folder.types.filterNot { it.startsWith("Other") } }
    val have = remember(docs) { docs.groupingBy { it.docType.lowercase() }.eachCount() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = FabClearance)) {
        item(key = "header") {
            Column(
                Modifier
                    .fillMaxWidth()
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
                        Text(folder.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                        Text(
                            folder.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (docs.isNotEmpty()) {
            item(key = "docs_title") { SectionTitle("Documents") }
            documentItems(docs, actions)
        }

        if (usual.isNotEmpty()) item(key = "checklist_title") {
            val saved = usual.count { it.lowercase() in have }
            Column(Modifier.padding(bottom = 6.dp)) {
                SectionTitle("Checklist", trailing = "$saved of ${usual.size} saved")
                LinearProgressIndicator(
                    progress = { saved / usual.size.toFloat() },
                    color = folder.color,
                    trackColor = folder.color.copy(alpha = 0.16f),
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                        .clearAndSetSemantics { }
                )
            }
        }
        if (usual.isNotEmpty()) item(key = "checklist") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    usual.forEach { type ->
                        val count = have[type.lowercase()] ?: 0
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(onClickLabel = if (count > 0) "Add another" else "Scan $type") {
                                    actions.add(AddPreset(folder.category, folder, type, startScan = count == 0))
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (count > 0) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                                contentDescription = null,
                                tint = if (count > 0) MaterialTheme.vaultColors.success else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(22.dp)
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
                                Icon(Icons.Filled.Add, contentDescription = "Missing", tint = folder.color, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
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

/** Three folders side by side on a phone, two when text is enlarged, more on wide screens. */
@Composable
private fun folderColumns(): Int {
    val config = LocalConfiguration.current
    val tileWidth = 116 * config.fontScale.coerceIn(1f, 1.5f)
    return (config.screenWidthDp / tileWidth).toInt().coerceIn(2, 7)
}

private fun LazyListScope.folderGrid(
    folders: List<DocFolder>,
    byFolder: Map<DocFolder, List<DocumentEntity>>,
    columns: Int,
    actions: VaultActions
) {
    folders.chunked(columns).forEach { row ->
        item(key = "grid_${row.first().name}") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { f ->
                    FolderTile(f, byFolder[f]?.size ?: 0, Modifier.weight(1f)) { actions.openFolder(f) }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun FolderTile(folder: DocFolder, count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag("folder_${folder.name.lowercase()}")
    ) {
        Column(Modifier.padding(12.dp)) {
            FolderIconTile(folder, size = 40.dp)
            Spacer(Modifier.height(10.dp))
            Text(
                folder.title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (count == 0) "Empty" else "$count saved",
                style = MaterialTheme.typography.labelSmall,
                color = if (count == 0) MaterialTheme.colorScheme.onSurfaceVariant else folder.color,
                maxLines = 1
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
            Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = actions.openSettings) {
            Icon(Icons.Filled.Settings, contentDescription = "Backup and privacy settings")
        }
    }
}

@Composable
private fun SectionTitle(text: String, trailing: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 14.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
        if (trailing != null) {
            Text(
                trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp)
            )
        }
        if (action != null) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAction, role = Role.Button)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp),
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
    // Beside the text there is only room for the button when the text is short and not enlarged.
    val buttonBelow = text.length > 40 || LocalConfiguration.current.fontScale > 1.15f
    val action: @Composable (Modifier) -> Unit = { modifier ->
        if (button != null) {
            Button(onClick = onButton, shape = RoundedCornerShape(14.dp), modifier = modifier.heightIn(min = 48.dp)) {
                Text(button)
            }
        }
    }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = TINT_ALPHA)),
                    contentAlignment = Alignment.Center
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = color)
                    else Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!buttonBelow) action(Modifier.padding(start = 8.dp))
            }
            if (buttonBelow) action(Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    }
}

@Composable
private fun EmptyHint(
    text: String,
    icon: ImageVector = Icons.Filled.FolderOpen,
    button: String? = null,
    onButton: () -> Unit = {}
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (button != null) {
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onButton,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(button) }
        }
    }
}
