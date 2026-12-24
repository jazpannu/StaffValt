package com.pannulabs.staffvalt.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pannulabs.staffvalt.data.model.DocFolder
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.data.model.ExpiryRules
import com.pannulabs.staffvalt.data.model.SyncStatus
import com.pannulabs.staffvalt.ui.theme.TINT_ALPHA
import com.pannulabs.staffvalt.ui.theme.vaultColors

/** One document in a list: folder icon, title, type, date and number, and its backup state. */
@Composable
fun DocumentCard(
    document: DocumentEntity,
    onClick: () -> Unit,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val folder = DocFolder.forDocument(document)
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().testTag("document_card_${document.id}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.heightIn(min = 72.dp).padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FolderIconTile(folder)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = document.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!document.title.equals(document.docType, ignoreCase = true)) {
                    Text(
                        text = document.docType,
                        style = MaterialTheme.typography.labelMedium,
                        color = folder.color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // Two facts fit on one line; the office is only shown when one of the others is missing.
                val meta = listOfNotNull(
                    prettyDate(document.issueDate),
                    document.documentNumber?.takeIf { it.isNotBlank() },
                    document.issuingAuthority?.takeIf { it.isNotBlank() }
                ).take(2).joinToString("  ·  ")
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
            SyncStatusBadge(status = document.syncStatus, onSyncClick = onSyncClick)
        }
    }
}

/** "Expires in 20 days" or "Expired", only when the date is near or past. */
@Composable
fun ExpiryChip(expiryDate: String?, modifier: Modifier = Modifier) {
    val days = ExpiryRules.daysUntil(expiryDate) ?: return
    if (days > ExpiryRules.EXPIRING_SOON_DAYS) return
    val color = if (days <= 0) MaterialTheme.colorScheme.error else MaterialTheme.vaultColors.warning
    val text = when {
        days < 0 -> "Expired"
        days == 0L -> "Expires today"
        else -> "Expires in $days day${if (days == 1L) "" else "s"}"
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = TINT_ALPHA),
        modifier = modifier.padding(top = 4.dp)
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Schedule, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(text = text, style = MaterialTheme.typography.labelMedium, color = color)
        }
    }
}

/**
 * A cloud showing whether the document is in Google Drive. When it isn't, the cloud is a button
 * that starts or retries the backup.
 */
@Composable
fun SyncStatusBadge(
    status: String,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (status) {
        SyncStatus.SYNCED.name -> Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.CloudDone,
                contentDescription = "Backed up to Google Drive",
                tint = MaterialTheme.vaultColors.success,
                modifier = Modifier.size(20.dp)
            )
        }
        SyncStatus.SYNCING.name -> Box(
            modifier.size(48.dp).semantics { contentDescription = "Backing up" },
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        }
        else -> {
            val failed = status == SyncStatus.ERROR.name
            val color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.vaultColors.warning
            IconButton(onClick = onSyncClick, modifier = modifier.size(48.dp)) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(color.copy(alpha = TINT_ALPHA)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (failed) Icons.Default.ErrorOutline else Icons.Default.CloudUpload,
                        contentDescription = when {
                            failed -> "Backup failed. Try again"
                            status == SyncStatus.PENDING_SYNC.name -> "Waiting to back up. Back up now"
                            else -> "Only on this phone. Back up now"
                        },
                        tint = color,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
