package com.pannulabs.staffvalt.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pannulabs.staffvalt.data.drive.GoogleAccountState
import com.pannulabs.staffvalt.ui.theme.vaultColors

/** The Google account, backing up, restoring, and what the app can see. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupSettingsSheet(
    accountState: GoogleAccountState,
    onDismiss: () -> Unit,
    onConnectGoogle: () -> Unit,
    onDisconnect: () -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onSyncAll: () -> Unit,
    onRestore: () -> Unit,
    isRestoring: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier.testTag("google_drive_settings_dialog")
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Backup and privacy",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close") }
            }

            if (accountState.isConnected) {
                AccountCard(accountState)
                if (accountState.needsReauth) {
                    SheetButton(
                        "Sign in again",
                        Icons.Default.AddToDrive,
                        onClick = onConnectGoogle,
                        modifier = Modifier.fillMaxWidth().testTag("reauth_google_button")
                    )
                }
                SheetCard {
                    AutoBackupRow(accountState.autoSyncEnabled, onToggleAutoSync)
                    RowDivider()
                    ActionRow(
                        Icons.Default.CloudUpload,
                        "Back up now",
                        "Upload everything not in Drive yet",
                        Modifier.testTag("settings_sync_all_button")
                    ) {
                        onSyncAll()
                        onDismiss()
                    }
                    RowDivider()
                    ActionRow(
                        Icons.Default.CloudDownload,
                        if (isRestoring) "Restoring…" else "Restore from Drive",
                        "Bring earlier backups to this phone",
                        Modifier.testTag("settings_restore_button"),
                        enabled = !isRestoring
                    ) {
                        onRestore()
                        onDismiss()
                    }
                    if (!accountState.driveFolderLink.isNullOrBlank()) {
                        RowDivider()
                        ActionRow(
                            Icons.Default.FolderOpen,
                            "Open backup folder",
                            "StaffVault Documents, in Google Drive",
                            Modifier.testTag("open_folder_button")
                        ) {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(accountState.driveFolderLink)))
                            } catch (e: Exception) {
                                Toast.makeText(context, "No app here can open Google Drive.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            } else {
                Text(
                    "Keep a copy of every document in your own Google Drive, so nothing is lost with this phone. " +
                        "Documents you backed up earlier come back when you connect.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SheetButton(
                    "Connect Google Drive",
                    Icons.Default.AddToDrive,
                    onClick = onConnectGoogle,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_connect_google_button")
                )
                SheetCard { AutoBackupRow(accountState.autoSyncEnabled, onToggleAutoSync) }
            }

            Row(Modifier.padding(horizontal = 4.dp)) {
                Icon(
                    Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.vaultColors.success,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "StaffVault can only see files it put in Drive itself. Your other files and photos stay private.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (accountState.isConnected) {
                SheetCard {
                    ActionRow(
                        Icons.AutoMirrored.Filled.Logout,
                        "Disconnect Google account",
                        "Your backups stay in your Drive",
                        Modifier.testTag("disconnect_account_button"),
                        color = MaterialTheme.colorScheme.error,
                        onClick = onDisconnect
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountCard(account: GoogleAccountState) {
    val paused = account.needsReauth
    val color = if (paused) MaterialTheme.colorScheme.error else MaterialTheme.vaultColors.success
    val name = account.displayName?.takeIf { it.isNotBlank() } ?: account.email ?: "Google account"
    SheetCard {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (account.email != null && account.email != name) {
                    Text(
                        account.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (paused) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (paused) "Backups paused until you sign in" else "Connected to Google Drive",
                        style = MaterialTheme.typography.labelMedium,
                        color = color
                    )
                }
            }
        }
    }
}

@Composable
private fun AutoBackupRow(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    SettingRow(
        Icons.Default.Autorenew,
        "Automatic backup",
        "Upload new documents as you add them",
        MaterialTheme.colorScheme.primary,
        Modifier.toggleable(enabled, role = Role.Switch, onValueChange = onToggle).testTag("settings_auto_sync_switch")
    ) { Switch(checked = enabled, onCheckedChange = null) }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    SettingRow(icon, title, text, color, modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick))
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    text: String,
    color: Color,
    modifier: Modifier,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (color == MaterialTheme.colorScheme.error) color else MaterialTheme.colorScheme.onSurface
            )
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}
