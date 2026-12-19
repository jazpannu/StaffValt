package com.pannulabs.staffvalt

import com.pannulabs.staffvalt.data.model.DocFolder
import com.pannulabs.staffvalt.data.model.DocumentCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocFolderTest {
    private fun service(type: String) = DocFolder.forDocument(DocumentCategory.SERVICE.name, type)
    private fun personal(type: String) = DocFolder.forDocument(DocumentCategory.PERSONAL.name, type)

    @Test
    fun standardTypes_landInTheirOwnFolder() {
        DocFolder.entries.forEach { folder ->
            folder.types.forEach { type ->
                assertEquals(type, folder, DocFolder.forDocument(folder.category.name, type))
            }
        }
    }

    @Test
    fun typeNames_areUniqueWithinACategory() {
        DocumentCategory.entries.forEach { cat ->
            val types = DocFolder.of(cat).flatMap { it.types }
            assertEquals(types.size, types.toSet().size)
        }
    }

    @Test
    fun olderAndFreeTextTypes_findASensibleFolder() {
        assertEquals(DocFolder.APPOINTMENT, service("Joining & Appointment Letter"))
        assertEquals(DocFolder.APPOINTMENT, service("Offer Letter"))
        assertEquals(DocFolder.PAY, service("Salary Slip / Pay Stub"))
        assertEquals(DocFolder.PAY, service("Annual Appraisal / Increment Letter"))
        assertEquals(DocFolder.TRANSFER, service("Experience & Relieving Letter"))
        assertEquals(DocFolder.MACP, service("2nd MACP sanction"))
        assertEquals(DocFolder.MACP, service("MACP Order"))
        assertEquals(DocFolder.PROMOTION, service("promotion to Superintendent"))
        assertEquals(DocFolder.OTHER_SERVICE, service("Non-Disclosure Agreement (NDA)"))

        assertEquals(DocFolder.IDENTITY, personal("Passport"))
        assertEquals(DocFolder.IDENTITY, personal("PAN / Tax ID"))
        assertEquals(DocFolder.IDENTITY, personal("National ID / Aadhaar / SSN"))
        assertEquals(DocFolder.EDUCATION, personal("Educational Degree / Diploma"))
        assertEquals(DocFolder.FINANCE, personal("Banking & Cancelled Cheque"))
        assertEquals(DocFolder.FINANCE, personal("Health & Medical Insurance"))
        assertEquals(DocFolder.OTHER_PERSONAL, personal("Something else"))
    }

    @Test
    fun foldersBelongToTheRightCategory() {
        assertTrue(DocFolder.of(DocumentCategory.SERVICE).all { it.category == DocumentCategory.SERVICE })
        assertEquals(DocFolder.OTHER_PERSONAL, personal("Company Policy Acknowledgment"))
    }
}
