package com.pannulabs.staffvalt.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Stairs
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pannulabs.staffvalt.data.model.DocFolder
import com.pannulabs.staffvalt.data.model.ExpiryRules
import com.pannulabs.staffvalt.ui.theme.TINT_ALPHA
import com.pannulabs.staffvalt.ui.theme.vaultColors
import java.time.format.DateTimeFormatter
import java.util.Locale

val DocFolder.icon: ImageVector
    get() = when (this) {
        DocFolder.APPOINTMENT -> Icons.Filled.HowToReg
        DocFolder.TRANSFER -> Icons.Filled.SwapHoriz
        DocFolder.PROMOTION -> Icons.AutoMirrored.Filled.TrendingUp
        DocFolder.MACP -> Icons.Filled.Stairs
        DocFolder.PAY -> Icons.Filled.CurrencyRupee
        DocFolder.LEAVE -> Icons.Filled.EventAvailable
        DocFolder.RECORDS -> Icons.AutoMirrored.Filled.MenuBook
        DocFolder.OTHER_SERVICE -> Icons.Filled.FolderOpen
        DocFolder.IDENTITY -> Icons.Filled.Badge
        DocFolder.EDUCATION -> Icons.Filled.School
        DocFolder.CERTIFICATES -> Icons.Filled.Verified
        DocFolder.FINANCE -> Icons.Filled.AccountBalance
        DocFolder.HEALTH -> Icons.Filled.FamilyRestroom
        DocFolder.OTHER_PERSONAL -> Icons.Filled.Folder
    }

val DocFolder.color: Color
    @Composable @ReadOnlyComposable
    get() = MaterialTheme.vaultColors.folders.let { it[ordinal % it.size] }

/** A rounded tile with the folder's icon on its colour, or on a soft tint of it. */
@Composable
fun FolderIconTile(folder: DocFolder, modifier: Modifier = Modifier, size: Dp = 44.dp, solid: Boolean = false) {
    val c = folder.color
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(
                if (solid) c else c.copy(alpha = TINT_ALPHA)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = folder.icon,
            contentDescription = null,
            tint = if (solid) MaterialTheme.vaultColors.onFolder else c,
            modifier = Modifier.size(size * 0.5f)
        )
    }
}

private val DisplayDate = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** "2021-03-12" shown as "12 Mar 2021"; anything unparseable is shown as stored. */
fun prettyDate(iso: String?): String? {
    if (iso.isNullOrBlank()) return null
    return ExpiryRules.parse(iso)?.format(DisplayDate) ?: iso
}
