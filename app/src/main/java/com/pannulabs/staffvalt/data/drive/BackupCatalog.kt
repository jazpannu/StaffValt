package com.pannulabs.staffvalt.data.drive

import com.pannulabs.staffvalt.data.model.DocumentCategory
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.data.model.SyncStatus
import org.json.JSONArray
import org.json.JSONObject

/** What the catalog on Drive says about one backed-up document. */
data class CatalogEntry(
    val driveFileId: String,
    val title: String,
    val category: String,
    val docType: String,
    val documentNumber: String? = null,
    val issuingAuthority: String? = null,
    val issueDate: String? = null,
    val expiryDate: String? = null,
    val notes: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    /** Null in catalogs written before this was recorded. */
    val hasFile: Boolean? = null,
    val createdAt: Long? = null
)

/**
 * The formats StaffVault writes to Google Drive, and how to read them back into documents: the
 * catalog file, the text file that stands in for a record without an attachment, and the names
 * and descriptions of the files themselves.
 */
object BackupCatalog {
    private const val RECORD_HEADER = "StaffVault record"
    private val driveName = Regex("""^(.*) \((PERSONAL|SERVICE)\)( record)?\.[^.]+$""", RegexOption.DOT_MATCHES_ALL)
    private val driveDescription = Regex("""^StaffVault (personal|service) document\. Type: (.+)$""", RegexOption.DOT_MATCHES_ALL)

    fun toJson(docs: List<DocumentEntity>): String {
        val array = JSONArray()
        for (d in docs) {
            array.put(JSONObject().apply {
                put("id", d.id)
                put("title", d.title)
                put("category", d.category)
                put("docType", d.docType)
                put("documentNumber", d.documentNumber ?: "")
                put("issuingAuthority", d.issuingAuthority ?: "")
                put("issueDate", d.issueDate ?: "")
                put("expiryDate", d.expiryDate ?: "")
                put("notes", d.notes ?: "")
                put("fileName", d.fileName ?: "")
                put("mimeType", d.mimeType ?: "")
                put("hasFile", d.localFilePath != null)
                put("createdAt", d.createdAt)
                put("driveFileId", d.driveFileId ?: "")
                put("syncStatus", d.syncStatus)
                put("syncedAt", d.lastSyncedAt ?: 0L)
            })
        }
        return array.toString(2)
    }

    /** Reads a catalog. Documents that were never uploaded have no Drive file and are left out. */
    fun parse(json: String): List<CatalogEntry> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val fileId = o.text("driveFileId") ?: return@mapNotNull null
            CatalogEntry(
                driveFileId = fileId,
                title = o.text("title").orEmpty(),
                category = o.text("category").orEmpty(),
                docType = o.text("docType").orEmpty(),
                documentNumber = o.text("documentNumber"),
                issuingAuthority = o.text("issuingAuthority"),
                issueDate = o.text("issueDate"),
                expiryDate = o.text("expiryDate"),
                notes = o.text("notes"),
                fileName = o.text("fileName"),
                mimeType = o.text("mimeType"),
                hasFile = if (o.has("hasFile")) o.optBoolean("hasFile") else null,
                createdAt = o.optLong("createdAt", 0L).takeIf { it > 0 }
            )
        }
    }

    fun recordText(doc: DocumentEntity) = buildString {
        appendLine(RECORD_HEADER)
        appendLine("Title: ${doc.title}")
        appendLine("Category: ${doc.category}")
        appendLine("Type: ${doc.docType}")
        doc.documentNumber?.let { appendLine("Number: $it") }
        doc.issuingAuthority?.let { appendLine("Issued by: $it") }
        doc.issueDate?.let { appendLine("Issue date: $it") }
        doc.expiryDate?.let { appendLine("Expiry date: $it") }
        doc.notes?.let { appendLine("Notes: $it") }
    }

    /** Reads what [recordText] wrote, or returns null when [text] is something else. */
    fun parseRecordText(driveFileId: String, text: String): CatalogEntry? {
        val lines = text.lines()
        if (lines.firstOrNull()?.trim() != RECORD_HEADER) return null
        // Notes come last and may span several lines.
        val notesAt = lines.indexOfFirst { it.startsWith("Notes: ") }
        val notes = if (notesAt < 0) null else {
            lines.drop(notesAt).joinToString("\n").removePrefix("Notes: ").trim().ifBlank { null }
        }
        val fields = (if (notesAt < 0) lines else lines.take(notesAt)).drop(1)
        fun field(label: String) =
            fields.firstOrNull { it.startsWith("$label: ") }?.removePrefix("$label: ")?.trim()?.ifBlank { null }
        return CatalogEntry(
            driveFileId = driveFileId,
            title = field("Title").orEmpty(),
            category = field("Category").orEmpty(),
            docType = field("Type").orEmpty(),
            documentNumber = field("Number"),
            issuingAuthority = field("Issued by"),
            issueDate = field("Issue date"),
            expiryDate = field("Expiry date"),
            notes = notes,
            hasFile = false
        )
    }

    /** True when [file] only stands in for a record that never had an attachment. */
    fun isRecordOnly(file: DriveFile, entry: CatalogEntry?): Boolean =
        entry?.hasFile?.not()
            ?: (file.mimeType == "text/plain" && driveName.matchEntire(file.name)?.groupValues?.get(3)?.isNotEmpty() == true)

    /**
     * Builds the document for a file found on Drive. [entry] is what the catalog says about it;
     * without one, the title, category and type are read from the file's name and description.
     */
    fun toDocument(
        file: DriveFile,
        entry: CatalogEntry?,
        localFilePath: String?,
        size: Long,
        now: Long = System.currentTimeMillis()
    ): DocumentEntity {
        val name = driveName.matchEntire(file.name)
        val description = driveDescription.matchEntire(file.description.orEmpty().trim())
        val category = sequenceOf(entry?.category, name?.groupValues?.get(2), description?.groupValues?.get(1)?.uppercase())
            .firstOrNull { c -> DocumentCategory.entries.any { it.name == c } }
            ?: DocumentCategory.SERVICE.name
        val fallbackType =
            if (category == DocumentCategory.PERSONAL.name) "Other Personal Document" else "Other Service Document"
        val modified = file.modifiedAt ?: now
        return DocumentEntity(
            title = entry?.title?.ifBlank { null }
                ?: name?.groupValues?.get(1)?.ifBlank { null }
                ?: file.name.substringBeforeLast('.').ifBlank { "Document" },
            category = category,
            docType = entry?.docType?.ifBlank { null } ?: description?.groupValues?.get(2)?.trim() ?: fallbackType,
            documentNumber = entry?.documentNumber,
            issuingAuthority = entry?.issuingAuthority,
            issueDate = entry?.issueDate,
            expiryDate = entry?.expiryDate,
            notes = entry?.notes,
            localFilePath = localFilePath,
            fileName = if (localFilePath != null) entry?.fileName ?: file.name else null,
            mimeType = if (localFilePath != null) entry?.mimeType ?: file.mimeType else null,
            fileSizeBytes = if (localFilePath != null) size else 0L,
            syncStatus = SyncStatus.SYNCED.name,
            driveFileId = file.id,
            driveWebViewLink = file.webViewLink,
            driveFolderId = file.parentId,
            lastSyncedAt = modified,
            createdAt = entry?.createdAt ?: file.createdAt ?: modified,
            updatedAt = modified
        )
    }

    private fun JSONObject.text(key: String): String? =
        if (isNull(key)) null else optString(key).ifBlank { null }
}
