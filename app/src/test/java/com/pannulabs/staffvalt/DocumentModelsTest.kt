package com.pannulabs.staffvalt

import com.pannulabs.staffvalt.data.model.DocumentCategory
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.data.model.PredefinedDocTypes
import com.pannulabs.staffvalt.data.model.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentModelsTest {
    @Test
    fun documentCategories_areCorrect() {
        assertEquals("Personal Documents", DocumentCategory.PERSONAL.displayName)
        assertEquals("Service Documents", DocumentCategory.SERVICE.displayName)
    }

    @Test
    fun predefinedDocTypes_containExpectedTypes() {
        assertTrue(PredefinedDocTypes.personalTypes.contains("Passport"))
        assertTrue(PredefinedDocTypes.personalTypes.contains("PAN / Tax ID"))
        assertTrue(PredefinedDocTypes.serviceTypes.contains("Offer Letter"))
        assertTrue(PredefinedDocTypes.serviceTypes.contains("Salary Slip / Pay Stub"))
    }

    @Test
    fun documentEntity_creationAndDefaults() {
        val entity = DocumentEntity(
            title = "Passport",
            category = DocumentCategory.PERSONAL.name,
            docType = "Passport",
            syncStatus = SyncStatus.LOCAL_ONLY.name
        )
        assertEquals("Passport", entity.title)
        assertEquals("PERSONAL", entity.category)
        assertEquals("LOCAL_ONLY", entity.syncStatus)
        assertTrue(entity.createdAt > 0)
    }
}
