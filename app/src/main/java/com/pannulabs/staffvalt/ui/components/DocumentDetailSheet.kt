package com.pannulabs.staffvalt.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.pannulabs.staffvalt.data.model.DocFolder
import com.pannulabs.staffvalt.data.model.DocumentCategory
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.data.model.SyncStatus
import com.pannulabs.staffvalt.ui.theme.vaultColors
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentDetailSheet(
    document: DocumentEntity,
    onDismiss: () -> Unit,
    onSyncNow: (Long) -> Unit,
    onDelete: (DocumentEntity, Boolean) -> Unit,
    loadAttachment: suspend (DocumentEntity) -> ByteArray?,
    exportForSharing: suspend (DocumentEntity) -> File,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isImage = document.mimeType?.startsWith("image/") == true
    val preview by produceState<ImageBitmap?>(initialValue = null, document.localFilePath) {
        value = if (isImage) {
            try {
                loadAttachment(document)?.let { bytes ->
                    withContext(Dispatchers.Default) { decodeSampled(bytes, 1080)?.asImageBitmap() }
                }
            } catch (e: Exception) {
                null
            }
        } else {
            null
        }
    }

    // Decrypts the attachment to a temporary copy and hands it to another app.
    fun launchWithFile(action: String) {
        scope.launch {
            try {
                val file = exportForSharing(document)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val mime = document.mimeType ?: "application/octet-stream"
                val intent = Intent(action).apply {
                    if (action == Intent.ACTION_SEND) {
                        type = mime
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, document.title)
                    } else {
                        setDataAndType(uri, mime)
                    }
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooserTitle = if (action == Intent.ACTION_SEND) "Share document" else "Open with"
                context.startActivity(Intent.createChooser(intent, chooserTitle))
            } catch (e: Exception) {
                Toast.makeText(context, "Could not open the file: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var alsoDeleteFromDrive by remember { mutableStateOf(true) }

    val isPersonal = document.category == DocumentCategory.PERSONAL.name
    val folder = DocFolder.forDocument(document)
    val hasFile = remember(document.localFilePath) { document.localFilePath?.let { File(it).exists() } == true }

    fun share() {
        if (document.localFilePath != null) {
            launchWithFile(Intent.ACTION_SEND)
            return
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, document.title)
            putExtra(
                Intent.EXTRA_TEXT,
                "${document.title}\nType: ${document.docType}" +
                    (document.documentNumber?.let { "\nNumber: $it" } ?: "") +
                    (document.expiryDate?.let { "\nExpires: $it" } ?: "")
            )
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share document"))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                FolderIconTile(folder, size = 48.dp, solid = true)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = document.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = if (document.title.equals(document.docType, ignoreCase = true)) folder.title
                        else "${document.docType} · ${folder.title}",
                        style = MaterialTheme.typography.bodySmall,
                        color = folder.color
                    )
                    ExpiryChip(document.expiryDate)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close") }
            }

            if (hasFile) {
                FilePreview(document, preview, isImage, onOpen = { launchWithFile(Intent.ACTION_VIEW) })
            }

            // What people open a document for comes first: reading it and sending it to an office.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (hasFile) {
                    SheetButton(
                        "Open",
                        Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = { launchWithFile(Intent.ACTION_VIEW) },
                        modifier = Modifier.weight(1f).testTag("open_file_button")
                    )
                }
                FilledTonalButton(
                    onClick = { share() },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("share_document_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Share")
                }
            }

            SheetCard {
                DetailRow(if (isPersonal) "Document no." else "Order / letter no.", document.documentNumber)
                RowDivider()
                DetailRow(if (isPersonal) "Issue date" else "Order date", prettyDate(document.issueDate))
                RowDivider()
                DetailRow("Issued by", document.issuingAuthority)
                if (!document.expiryDate.isNullOrBlank()) {
                    RowDivider()
                    DetailRow("Valid until", prettyDate(document.expiryDate))
                }
                if (!document.notes.isNullOrBlank()) {
                    RowDivider()
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text("Notes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(2.dp))
                        Text(document.notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            BackupRow(
                document = document,
                onSyncNow = { onSyncNow(document.id) },
                onOpenInDrive = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(document.driveWebViewLink)))
                    } catch (e: Exception) {
                        Toast.makeText(context, "No app here can open Google Drive.", Toast.LENGTH_SHORT).show()
                    }
                }
            )

            TextButton(
                onClick = { showDeleteConfirm = true },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("delete_document_button")
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Delete document")
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            icon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Delete this document?") },
            text = {
                Column {
                    Text("\"${document.title}\" will be removed from this phone. You can't undo this.")
                    if (document.driveFileId != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .toggleable(alsoDeleteFromDrive, role = Role.Checkbox) { alsoDeleteFromDrive = it },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = alsoDeleteFromDrive, onCheckedChange = null)
                            Spacer(Modifier.width(12.dp))
                            Text("Also delete the copy in Google Drive", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(document, alsoDeleteFromDrive)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Keep it") }
            }
        )
    }
}

/** The attached file: the picture itself, or a card naming the PDF. Tapping either opens it. */
@Composable
private fun FilePreview(document: DocumentEntity, preview: ImageBitmap?, isImage: Boolean, onOpen: () -> Unit) {
    if (isImage) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClickLabel = "Open", role = Role.Button, onClick = onOpen)
        ) {
            preview?.let {
                Image(it, contentDescription = "Photo of ${document.title}", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        return
    }
    val isPdf = document.mimeType?.contains("pdf") == true
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (isPdf) Icons.Default.PictureAsPdf else Icons.Default.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    document.fileName ?: "Attached file",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${if (isPdf) "PDF" else "File"} · ${formatFileSize(document.fileSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Whether the document is in Google Drive, in words, with the one thing to do about it. */
@Composable
private fun BackupRow(document: DocumentEntity, onSyncNow: () -> Unit, onOpenInDrive: () -> Unit) {
    val status = SyncStatus.entries.firstOrNull { it.name == document.syncStatus } ?: SyncStatus.LOCAL_ONLY
    val color = when (status) {
        SyncStatus.SYNCED -> MaterialTheme.vaultColors.success
        SyncStatus.ERROR -> MaterialTheme.colorScheme.error
        SyncStatus.SYNCING -> MaterialTheme.colorScheme.primary
        SyncStatus.PENDING_SYNC, SyncStatus.LOCAL_ONLY -> MaterialTheme.vaultColors.warning
    }
    val (title, text) = when (status) {
        SyncStatus.SYNCED -> "Backed up" to "In your Google Drive"
        SyncStatus.SYNCING -> "Backing up…" to "Uploading to your Google Drive"
        SyncStatus.PENDING_SYNC -> "Waiting to back up" to "Uploads when you're online"
        SyncStatus.ERROR -> "Backup failed" to (document.syncErrorMessage ?: "Check your connection and try again")
        SyncStatus.LOCAL_ONLY -> "Not backed up" to "Only on this phone"
    }
    SheetCard {
        Row(
            Modifier.heightIn(min = 64.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (status == SyncStatus.SYNCING) {
                CircularProgressIndicator(Modifier.size(24.dp), color = color, strokeWidth = 2.dp)
            } else {
                Icon(
                    when (status) {
                        SyncStatus.SYNCED -> Icons.Default.CloudDone
                        SyncStatus.ERROR -> Icons.Default.ErrorOutline
                        else -> Icons.Default.CloudUpload
                    },
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (status == SyncStatus.SYNCED) {
                if (!document.driveWebViewLink.isNullOrBlank()) {
                    TextButton(
                        onClick = onOpenInDrive,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("open_in_drive_button")
                    ) { Text("View in Drive") }
                }
            } else if (status != SyncStatus.SYNCING) {
                TextButton(
                    onClick = onSyncNow,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("detail_sync_button")
                ) { Text(if (status == SyncStatus.ERROR) "Try again" else "Back up now") }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String?) {
    val missing = value.isNullOrBlank()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            if (missing) "Not added" else value.orEmpty(),
            style = if (missing) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleSmall,
            color = if (missing) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.6f)
        )
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) {
        String.format(Locale.getDefault(), "%.1f MB", mb)
    } else {
        String.format(Locale.getDefault(), "%.1f KB", kb)
    }
}

/** Decodes an image no larger than about [maxSide] pixels on its longest side, to save memory. */
private fun decodeSampled(bytes: ByteArray, maxSide: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxSide || bounds.outHeight / (sample * 2) >= maxSide) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}
