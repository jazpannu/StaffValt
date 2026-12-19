package com.pannulabs.staffvalt

import com.pannulabs.staffvalt.data.local.LegacyDataMigrator
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.security.FileNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNamesTest {
    @Test
    fun safe_removesPathAndReservedCharacters() {
        assertEquals("a_b_c", FileNames.safe("a/b\\c"))
        assertEquals("Offer letter_ v2", FileNames.safe("  Offer   letter: v2  "))
        assertEquals("document", FileNames.safe("///".replace("/", "")))
        assertEquals("document", FileNames.safe(".."))
        assertEquals(10, FileNames.safe("x".repeat(50), 10).length)
    }

    @Test
    fun driveName_keepsOriginalExtension() {
        assertEquals("Passport (PERSONAL).pdf", FileNames.driveName("Passport", "PERSONAL", "scan.pdf", "image/jpeg"))
        assertEquals("Payslip (SERVICE).png", FileNames.driveName("Payslip", "SERVICE", null, "image/png"))
        assertEquals("Odd (SERVICE).bin", FileNames.driveName("Odd", "SERVICE", "noext", "application/x-unknown"))
    }

    @Test
    fun legacyMigration_skipsOnlyTheBuiltInSamples() {
        val sample = DocumentEntity(title = "Passport", category = "PERSONAL", docType = "Passport", documentNumber = "Z98471203")
        val real = sample.copy(documentNumber = "K1234567")
        val sampleWithFile = sample.copy(localFilePath = "/data/x.jpg")
        assertTrue(LegacyDataMigrator.isSample(sample))
        assertFalse(LegacyDataMigrator.isSample(real))
        assertFalse(LegacyDataMigrator.isSample(sampleWithFile))
    }

    @Test
    fun legacyMigration_dropsSimulatedDriveIds() {
        assertFalse(LegacyDataMigrator.isRealDriveId("drive_doc_3_1700000000000"))
        assertFalse(LegacyDataMigrator.isRealDriveId(null))
        assertTrue(LegacyDataMigrator.isRealDriveId("1AbCdEfGhIjKlMnOp"))
    }
}
