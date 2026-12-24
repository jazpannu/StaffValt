package com.pannulabs.staffvalt

import com.pannulabs.staffvalt.data.drive.BackupCatalog
import com.pannulabs.staffvalt.data.drive.DriveFile
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.data.model.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCatalogTest {
    private val doc = DocumentEntity(
        id = 3, title = "Transfer: Pune", category = "SERVICE", docType = "Transfer Order",
        documentNumber = "T/12", issuingAuthority = "HQ", issueDate = "2020-01-02", expiryDate = null,
        notes = "Line one\nNumber: not a field\nline three", localFilePath = "/vault/a.enc", fileName = "scan.pdf",
        mimeType = "application/pdf", fileSizeBytes = 9, driveFileId = "f1", createdAt = 1000
    )

    @Test
    fun catalog_roundTripsEveryField() {
        val entry = BackupCatalog.parse(BackupCatalog.toJson(listOf(doc, doc.copy(driveFileId = null)))).single()
        val back = BackupCatalog.toDocument(DriveFile("f1", "x.pdf", "application/pdf", modifiedAt = 5000), entry, "/vault/b.enc", 9)
        assertEquals(
            doc.copy(
                id = 0, localFilePath = "/vault/b.enc", syncStatus = SyncStatus.SYNCED.name,
                lastSyncedAt = 5000, updatedAt = 5000
            ),
            back
        )
    }

    @Test
    fun catalog_fromEarlierVersionsIsRead() {
        val old = """[{"id":1,"title":"PAN","category":"PERSONAL","docType":"PAN Card","documentNumber":"A1",
            "issuingAuthority":"","issueDate":"","expiryDate":"","driveFileId":"f9","syncStatus":"SYNCED","syncedAt":7}]"""
        val entry = BackupCatalog.parse(old).single()
        assertEquals("A1", entry.documentNumber)
        assertNull(entry.issuingAuthority)
        assertNull(entry.hasFile)
        assertNull(entry.createdAt)
    }

    @Test
    fun recordText_roundTripsWithMultiLineNotes() {
        val entry = BackupCatalog.parseRecordText("f1", BackupCatalog.recordText(doc))!!
        assertEquals(doc.title, entry.title)
        assertEquals("T/12", entry.documentNumber)
        assertEquals("HQ", entry.issuingAuthority)
        assertEquals(doc.notes, entry.notes)
        assertNull(BackupCatalog.parseRecordText("f1", "some other text"))
    }

    @Test
    fun fileWithoutCatalogEntry_usesNameAndDescription() {
        val file = DriveFile(
            "f2", "Pay slip (June) (SERVICE).pdf", "application/pdf",
            description = "StaffVault service document. Type: Salary Slip", createdAt = 10, modifiedAt = 20
        )
        val back = BackupCatalog.toDocument(file, null, "/v/x.enc", 4)
        assertEquals("Pay slip (June)", back.title)
        assertEquals("SERVICE", back.category)
        assertEquals("Salary Slip", back.docType)
        assertEquals(10L, back.createdAt)
    }

    @Test
    fun recordOnly_isToldApartFromATextAttachment() {
        assertTrue(BackupCatalog.isRecordOnly(DriveFile("a", "NOC (SERVICE) record.txt", "text/plain"), null))
        assertFalse(BackupCatalog.isRecordOnly(DriveFile("a", "NOC (SERVICE).txt", "text/plain"), null))
    }
}
