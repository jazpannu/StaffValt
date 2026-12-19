package com.pannulabs.staffvalt.data.model

import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

/** Expiry date rules shared by the stats header and the reminder notifications. */
object ExpiryRules {
    const val EXPIRING_SOON_DAYS = 90L

    /** Reminder thresholds, in days before expiry. Each is notified once per document. */
    val REMINDER_THRESHOLDS = listOf(60L, 30L, 7L, 0L)

    fun parse(date: String?): LocalDate? {
        if (date.isNullOrBlank()) return null
        return try {
            LocalDate.parse(date.trim())
        } catch (e: DateTimeParseException) {
            null
        }
    }

    /** Days from [today] until [expiry]; negative once expired. Null when there is no valid date. */
    fun daysUntil(expiry: String?, today: LocalDate = LocalDate.now()): Long? =
        parse(expiry)?.let { ChronoUnit.DAYS.between(today, it) }

    fun isExpiringSoon(expiry: String?, today: LocalDate = LocalDate.now()): Boolean =
        daysUntil(expiry, today)?.let { it in 0..EXPIRING_SOON_DAYS } ?: false

    fun isExpired(expiry: String?, today: LocalDate = LocalDate.now()): Boolean =
        daysUntil(expiry, today)?.let { it < 0 } ?: false

    /**
     * The smallest threshold the document has reached, or null when no reminder is due yet.
     * For example 25 days left returns 30, and 3 days left returns 7.
     */
    fun dueThreshold(expiry: String?, today: LocalDate = LocalDate.now()): Long? {
        val days = daysUntil(expiry, today) ?: return null
        if (days < 0) return null
        return REMINDER_THRESHOLDS.filter { days <= it }.minOrNull()
    }
}
