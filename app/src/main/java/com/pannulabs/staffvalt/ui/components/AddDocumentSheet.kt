package com.pannulabs.staffvalt.ui.components

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.pannulabs.staffvalt.data.model.DocFolder
import com.pannulabs.staffvalt.data.model.DocumentCategory
import com.pannulabs.staffvalt.ui.theme.HeroGradient
import com.pannulabs.staffvalt.ui.theme.TINT_ALPHA
import com.pannulabs.staffvalt.ui.theme.findActivity
import com.pannulabs.staffvalt.ui.viewmodel.AddPreset
import kotlinx.coroutines.launch

/** The most pages one scan may hold; enough for a service book or a long order. */
private const val SCAN_PAGE_LIMIT = 60

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddDocumentSheet(
    preset: AddPreset,
    onDismiss: () -> Unit,
    onSave: (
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
    ) -> Unit,
    onDiscardScan: (Uri?) -> Unit,
    isGoogleConnected: Boolean,
    isSaving: Boolean = false,
    error: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Saveable, so turning the phone or switching the theme keeps what was typed.
    var category by rememberSaveable { mutableStateOf(preset.folder?.category ?: preset.category) }
    var folder by rememberSaveable { mutableStateOf(preset.folder ?: DocFolder.of(category).first()) }
    var docType by rememberSaveable { mutableStateOf(preset.docType ?: folder.types.first()) }
    var customType by rememberSaveable { mutableStateOf("") }
    var useCustomType by rememberSaveable { mutableStateOf(false) }

    var title by rememberSaveable { mutableStateOf("") }
    var documentNumber by rememberSaveable { mutableStateOf("") }
    var issuingAuthority by rememberSaveable { mutableStateOf("") }
    var issueDate by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var autoSyncToDrive by rememberSaveable { mutableStateOf(isGoogleConnected) }

    var fileUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var fileName by rememberSaveable { mutableStateOf<String?>(null) }
    var mimeType by rememberSaveable { mutableStateOf<String?>(null) }
    var scanUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pageCount by rememberSaveable { mutableIntStateOf(0) }
    var idSides by rememberSaveable { mutableIntStateOf(0) }

    val effectiveType = if (useCustomType && customType.isNotBlank()) customType.trim() else docType
    val isService = category == DocumentCategory.SERVICE

    // A scan is named after the type chosen when saving, since the file can be added first.
    fun attachedName(): String? {
        if (scanUri == null) return fileName
        val base = effectiveType.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_').ifBlank { "Scan" }
        return if (idSides > 0) "$base.pdf" else "${base}_scan.pdf"
    }

    // Closing the form by accident must not lose a scan or typed details.
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    val saving by rememberUpdatedState(isSaving)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = remember {
            { target ->
                val unsaved = fileUri != null ||
                    listOf(title, documentNumber, issuingAuthority, issueDate, notes, customType).any { it.isNotBlank() }
                when {
                    target != SheetValue.Hidden -> true
                    saving -> false
                    unsaved -> {
                        askDiscard = true
                        false
                    }
                    else -> true
                }
            }
        }
    )

    fun setFile(uri: Uri, name: String, mime: String, scanned: Boolean, pages: Int) {
        // Replacing a scan throws the old temporary PDF away.
        if (scanUri != null && scanUri != uri) onDiscardScan(scanUri)
        scanUri = if (scanned) uri else null
        idSides = 0
        fileUri = uri
        fileName = name
        mimeType = mime
        pageCount = pages
    }

    fun clearFile() {
        onDiscardScan(scanUri)
        scanUri = null
        fileUri = null
        fileName = null
        mimeType = null
        pageCount = 0
        idSides = 0
    }

    val dismiss = {
        onDiscardScan(scanUri)
        onDismiss()
    }

    // Camera scanner (ML Kit): batch pages, auto edge detection, corner adjust, filters, PDF out.
    val scanLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pdf = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pdf
            if (pdf != null) {
                setFile(pdf.uri, "Scan.pdf", "application/pdf", scanned = true, pages = pdf.pageCount)
            }
        }
    }

    fun startScan() {
        val activity = context.findActivity()
        if (activity == null) {
            Toast.makeText(context, "The scanner can't open here.", Toast.LENGTH_SHORT).show()
            return
        }
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(SCAN_PAGE_LIMIT)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options)
            .getStartScanIntent(activity)
            .addOnSuccessListener { sender -> scanLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
            .addOnFailureListener { e ->
                Toast.makeText(
                    context,
                    "Scanner not available: ${e.message ?: "Google Play services is needed"}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // ID card: two sides scanned as images, then put on one page.
    val scope = rememberCoroutineScope()
    var combining by remember { mutableStateOf(false) }
    val idScanLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val sides = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages?.map { it.imageUri }.orEmpty()
        if (sides.isEmpty()) return@rememberLauncherForActivityResult
        combining = true
        scope.launch {
            try {
                val pdf = IdCardPdf.combine(context, sides)
                setFile(Uri.fromFile(pdf), "ID_card.pdf", "application/pdf", scanned = true, pages = sides.size.coerceAtMost(2))
                idSides = sides.size.coerceAtMost(2)
            } catch (e: Exception) {
                Toast.makeText(context, "Could not make the ID card PDF: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                sides.forEach { onDiscardScan(it) }
                combining = false
            }
        }
    }

    fun startIdScan() {
        val activity = context.findActivity() ?: return
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(2)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options)
            .getStartScanIntent(activity)
            .addOnSuccessListener { sender -> idScanLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
            .addOnFailureListener { e ->
                Toast.makeText(
                    context,
                    "Scanner not available: ${e.message ?: "Google Play services is needed"}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    var scanOffered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (preset.startScan && !scanOffered) {
            scanOffered = true
            if (preset.folder == DocFolder.IDENTITY) startIdScan() else startScan()
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            setFile(
                uri,
                queryFileName(context, uri) ?: "Photo.jpg",
                context.contentResolver.getType(uri) ?: "image/jpeg",
                scanned = false,
                pages = 1
            )
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            setFile(
                uri,
                queryFileName(context, uri) ?: "Document.pdf",
                context.contentResolver.getType(uri) ?: "application/pdf",
                scanned = false,
                pages = 0
            )
        }
    }

    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { Text("Discard this document?") },
            text = { Text("The file and details you added here haven't been saved.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        askDiscard = false
                        dismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { askDiscard = false }) { Text("Keep editing") } }
        )
    }

    fun close() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { if (!sheetState.isVisible) dismiss() }
    }

    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = sheetState,
        // The sheet's own Back handling closes it without asking about unsaved details.
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) {
        BackHandler { close() }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Add document",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            IconButton(onClick = { close() }) { Icon(Icons.Default.Close, contentDescription = "Close") }
        }

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp)
        ) {
            SectionLabel("File")
            Column(Modifier.padding(horizontal = 20.dp)) {
                val uri = fileUri
                if (combining) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Putting both sides on one page…", style = MaterialTheme.typography.bodyMedium)
                    }
                } else if (uri == null) {
                    val idFirst = folder == DocFolder.IDENTITY
                    if (idFirst) {
                        ScanCard(
                            title = "Scan ID card",
                            text = "Front and back on one page, ready to print",
                            onClick = { startIdScan() },
                            tag = "scan_id_button"
                        )
                    } else {
                        ScanCard(
                            title = "Scan with camera",
                            text = "All pages in one PDF, cropped for you",
                            onClick = { startScan() },
                            tag = "scan_document_button"
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val tile = Modifier.weight(1f).fillMaxHeight()
                        if (idFirst) {
                            SourceTile("Scan pages", Icons.Default.DocumentScanner, tile) { startScan() }
                        } else {
                            SourceTile("Scan ID card", Icons.Default.CreditCard, tile) { startIdScan() }
                        }
                        SourceTile("Photo", Icons.Default.Image, tile.testTag("pick_photo_button")) {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        SourceTile("PDF file", Icons.Default.PictureAsPdf, tile.testTag("pick_document_button")) {
                            filePicker.launch(arrayOf("application/pdf", "image/*"))
                        }
                    }
                } else {
                    AttachedFile(
                        name = attachedName() ?: "Document",
                        detail = when {
                            idSides == 2 -> "ID card · front and back on one page"
                            idSides == 1 -> "ID card · one side"
                            scanUri != null -> "Scanned PDF · $pageCount page${if (pageCount == 1) "" else "s"}"
                            mimeType?.contains("pdf") == true -> "PDF"
                            else -> "Photo"
                        },
                        isPdf = mimeType?.contains("pdf") == true,
                        canRescan = scanUri != null,
                        onRescan = { if (idSides > 0) startIdScan() else startScan() },
                        onRemove = { clearFile() }
                    )
                }
            }

            SectionLabel("Where it belongs")
            // Service record or personal file
            CategorySwitch(
                selected = category,
                onSelect = { cat ->
                    if (cat != category) {
                        category = cat
                        folder = DocFolder.of(cat).first()
                        docType = folder.types.first()
                        useCustomType = false
                    }
                },
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(Modifier.height(12.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(DocFolder.of(category), key = { it.name }) { f ->
                    FolderChoice(
                        folder = f,
                        selected = f == folder,
                        onClick = {
                            folder = f
                            docType = f.types.first()
                            useCustomType = false
                            }
                    )
                }
            }

            SectionLabel("Document type")
            FlowRow(
                modifier = Modifier.padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                folder.types.forEach { type ->
                    FilterChip(
                        selected = !useCustomType && docType == type,
                        onClick = {
                            docType = type
                            useCustomType = false
                        },
                        label = { Text(type) },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = folder.color.copy(alpha = TINT_ALPHA),
                            selectedLabelColor = folder.color
                        )
                    )
                }
                FilterChip(
                    selected = useCustomType,
                    onClick = { useCustomType = true },
                    label = { Text("Something else…") },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = folder.color.copy(alpha = TINT_ALPHA),
                        selectedLabelColor = folder.color
                    )
                )
            }
            AnimatedVisibility(useCustomType) {
                OutlinedTextField(
                    value = customType,
                    onValueChange = { customType = it },
                    label = { Text("Type of document") },
                    placeholder = { Text(if (isService) "e.g. Re-employment order" else "e.g. Ration card") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }

            SectionLabel("Details (optional)")
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Name") },
                    placeholder = { Text(effectiveType) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("doc_title_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = documentNumber,
                        onValueChange = { documentNumber = it },
                        label = { Text(if (isService) "Order no." else "Document no.") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("doc_number_input")
                    )
                    DateField(
                        label = if (isService) "Order date" else "Issue date",
                        value = issueDate,
                        onValueChange = { issueDate = it },
                        modifier = Modifier.weight(1f).testTag("issue_date_input")
                    )
                }
                OutlinedTextField(
                    value = issuingAuthority,
                    onValueChange = { issuingAuthority = it },
                    label = { Text(if (isService) "Issued by (office / authority)" else "Issued by") },
                    placeholder = { Text(if (isService) "e.g. Director of Education, Punjab" else "e.g. UIDAI") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("issuing_authority_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    placeholder = { Text(if (isService) "e.g. Posted at GSSS Ludhiana" else "Anything worth remembering") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("doc_notes_input")
                )
            }

            Spacer(Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Back up to Google Drive", style = MaterialTheme.typography.labelLarge)
                        Text(
                            if (isGoogleConnected) "Uploads right after saving" else "Connect Google Drive in settings first",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoSyncToDrive,
                        onCheckedChange = { autoSyncToDrive = it },
                        enabled = isGoogleConnected,
                        modifier = Modifier.testTag("auto_sync_switch")
                    )
                }
            }
        }

        // Always in reach, however long the form is.
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp).imePadding()) {
            if (error != null) {
                Row(
                    Modifier.padding(bottom = 10.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            Button(
                onClick = {
                    onSave(
                        title.trim().ifBlank { effectiveType },
                        category.name,
                        effectiveType,
                        documentNumber.takeIf { it.isNotBlank() },
                        issuingAuthority.takeIf { it.isNotBlank() },
                        issueDate.takeIf { it.isNotBlank() },
                        null,
                        notes.takeIf { it.isNotBlank() },
                        fileUri,
                        attachedName(),
                        mimeType,
                        autoSyncToDrive && isGoogleConnected
                    )
                },
                enabled = !isSaving && !combining && (!useCustomType || customType.isNotBlank()),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("save_document_button"),
                shape = RoundedCornerShape(18.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Text(if (isSaving) "Saving…" else "Save to ${folder.title}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 10.dp).semantics { heading() }
    )
}

/** Two big pills: Service record and Personal. */
@Composable
fun CategorySwitch(selected: DocumentCategory, onSelect: (DocumentCategory) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(4.dp)) {
            listOf(DocumentCategory.SERVICE to "Service record", DocumentCategory.PERSONAL to "Personal").forEach { (cat, label) ->
                val isSel = cat == selected
                val bg by animateColorAsState(if (isSel) MaterialTheme.colorScheme.surface else Color.Transparent, label = "pill")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(bg)
                        .selectable(isSel, role = Role.Tab) { onSelect(cat) }
                        .heightIn(min = 48.dp)
                        .testTag("select_category_${cat.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderChoice(folder: DocFolder, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) folder.color.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) folder.color else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(116.dp)
            .clip(RoundedCornerShape(18.dp))
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
    ) {
        Column(Modifier.padding(12.dp)) {
            FolderIconTile(folder, size = 36.dp, solid = selected)
            Spacer(Modifier.height(8.dp))
            Text(
                folder.title,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ScanCard(title: String, text: String, onClick: () -> Unit, tag: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(HeroGradient)
            .clickable(onClick = onClick)
            .padding(18.dp)
            .testTag(tag)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
        }
    }
}

/** A smaller way to add the file, next to its icon. */
@Composable
private fun SourceTile(text: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            Modifier.heightIn(min = 76.dp).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(6.dp))
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun AttachedFile(
    name: String,
    detail: String,
    isPdf: Boolean,
    canRescan: Boolean,
    onRescan: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (isPdf) Icons.Default.PictureAsPdf else Icons.Default.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (canRescan) {
                TextButton(onClick = onRescan) { Text("Rescan") }
            }
            IconButton(onClick = onRemove) { Icon(Icons.Default.Close, contentDescription = "Remove file") }
        }
    }
}

private fun queryFileName(context: Context, uri: Uri): String? {
    var name: String? = null
    try {
        context.contentResolver.query(uri, null, null, null, null)?.use {
            if (it.moveToFirst()) {
                val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index != -1) name = it.getString(index)
            }
        }
    } catch (e: Exception) {
        // Fall back to the last path segment.
    }
    return name ?: uri.lastPathSegment
}
