package com.pannulabs.staffvalt

import com.pannulabs.staffvalt.data.model.ExpiryRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ExpiryRulesTest {
    private val today = LocalDate.of(2026, 12, 19)

    @Test
    fun daysUntil_handlesValidAndInvalidDates() {
        assertEquals(12L, ExpiryRules.daysUntil("2026-12-31", today))
        assertEquals(-1L, ExpiryRules.daysUntil("2026-12-18", today))
        assertNull(ExpiryRules.daysUntil("31/12/2026", today))
        assertNull(ExpiryRules.daysUntil(null, today))
        assertNull(ExpiryRules.daysUntil("", today))
    }

    @Test
    fun expiringSoon_isWithinNinetyDaysAndNotExpired() {
        assertTrue(ExpiryRules.isExpiringSoon("2026-12-19", today))
        assertTrue(ExpiryRules.isExpiringSoon("2027-03-19", today))
        assertFalse(ExpiryRules.isExpiringSoon("2027-03-20", today))
        assertFalse(ExpiryRules.isExpiringSoon("2026-12-01", today))
        assertTrue(ExpiryRules.isExpired("2026-12-01", today))
    }

    @Test
    fun dueThreshold_picksTheSmallestReachedThreshold() {
        assertNull(ExpiryRules.dueThreshold("2027-06-01", today))
        assertEquals(60L, ExpiryRules.dueThreshold("2027-02-10", today))
        assertEquals(30L, ExpiryRules.dueThreshold("2027-01-10", today))
        assertEquals(7L, ExpiryRules.dueThreshold("2026-12-22", today))
        assertEquals(0L, ExpiryRules.dueThreshold("2026-12-19", today))
        assertNull(ExpiryRules.dueThreshold("2026-12-18", today))
    }
}
