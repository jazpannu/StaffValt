package com.pannulabs.staffvalt.ui.components

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.pannulabs.staffvalt.data.model.DocumentEntity
import java.io.File

/** Decrypts the attachment to a temporary copy and hands it to another app, to send or to open. */
suspend fun Context.launchWithFile(
    action: String,
    document: DocumentEntity,
    exportForSharing: suspend (DocumentEntity) -> File
) {
    try {
        val file = exportForSharing(document)
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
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
        startActivity(Intent.createChooser(intent, chooserTitle))
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Toast.makeText(this, "Could not open the file: ${e.message}", Toast.LENGTH_LONG).show()
    }
}
