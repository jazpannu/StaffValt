package com.pannulabs.staffvalt.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pannulabs.staffvalt.data.model.DocFolder
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.data.model.ExpiryRules
import com.pannulabs.staffvalt.data.model.SyncStatus
import com.pannulabs.staffvalt.ui.theme.StatusError
import com.pannulabs.staffvalt.ui.theme.StatusSuccess
import com.pannulabs.staffvalt.ui.theme.StatusWarning

/** One document in a list: folder icon, title, type, order number and date, and its backup state. */
@Composable
fun DocumentCard(
    document: DocumentEntity,
    onClick: () -> Unit,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val folder = DocFolder.forDocument(document)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("document_card_${document.id}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FolderIconTile(folder)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = document.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!document.title.equals(document.docType, ignoreCase = true)) {
                    Text(
                        text = document.docType,
                        style = MaterialTheme.typography.bodySmall,
                        color = folder.color,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val meta = listOfNotNull(
                    prettyDate(document.issueDate),
                    document.documentNumber?.takeIf { it.isNotBlank() }?.let { "No. $it" },
                    document.issuingAuthority?.takeIf { it.isNotBlank() }
                ).joinToString("  ·  ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ExpiryChip(document.expiryDate)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SyncStatusBadge(status = document.syncStatus, onSyncClick = onSyncClick)
                if (document.localFilePath != null) {
                    Icon(
                        Icons.Default.AttachFile,
                        contentDescription = "Has a file",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

/** "Expires in 20 days" or "Expired", only when the date is near or past. */
@Composable
fun ExpiryChip(expiryDate: String?, modifier: Modifier = Modifier) {
    val days = ExpiryRules.daysUntil(expiryDate) ?: return
    if (days > ExpiryRules.EXPIRING_SOON_DAYS) return
    val (text, color) = when {
        days < 0 -> "Expired" to StatusError
        days == 0L -> "Expires today" to StatusError
        else -> "Expires in $days day${if (days == 1L) "" else "s"}" to StatusWarning
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.12f),
        modifier = modifier.padding(top = 4.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

/** A small round backup indicator. Tapping it retries or starts a backup when it isn't done. */
@Composable
fun SyncStatusBadge(
    status: String,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (icon, tint, label) = when (status) {
        SyncStatus.SYNCED.name -> Triple(Icons.Default.CloudDone, StatusSuccess, "Backed up to Drive")
        SyncStatus.PENDING_SYNC.name -> Triple(Icons.Default.CloudUpload, StatusWarning, "Waiting to back up")
        SyncStatus.ERROR.name -> Triple(Icons.Default.ErrorOutline, StatusError, "Backup failed, tap to retry")
        SyncStatus.SYNCING.name -> Triple(null, MaterialTheme.colorScheme.primary, "Backing up")
        else -> Triple(Icons.Default.CloudOff, MaterialTheme.colorScheme.onSurfaceVariant, "Only on this phone, tap to back up")
    }
    val clickable = status != SyncStatus.SYNCED.name && status != SyncStatus.SYNCING.name
    Surface(
        shape = CircleShape,
        color = tint.copy(alpha = 0.12f),
        modifier = modifier
            .size(30.dp)
            .clip(CircleShape)
            .then(if (clickable) Modifier.clickable(onClick = onSyncClick) else Modifier)
    ) {
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
            if (icon == null) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = tint)
            } else {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
            }
        }
    }
}

