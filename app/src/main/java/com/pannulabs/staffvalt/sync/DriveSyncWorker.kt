package com.pannulabs.staffvalt.sync

import android.app.Application
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.pannulabs.staffvalt.container
import com.pannulabs.staffvalt.data.repository.SyncOutcome

/**
 * Backs up one document (when given an id) or every document not yet synced. Network and server
 * problems are retried with exponential backoff, up to [MAX_ATTEMPTS] times.
 */
class DriveSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as Application).container
        container.ready.await()
        val repository = container.repository

        val id = inputData.getLong(KEY_DOCUMENT_ID, -1L)
        val ids = if (id >= 0) listOf(id) else repository.unsyncedIds()

        var needsRetry = false
        for (docId in ids) {
            when (repository.syncDocumentToDrive(docId)) {
                SyncOutcome.RETRY -> needsRetry = true
                // Without an account or a valid sign-in, no other document can succeed either.
                SyncOutcome.NEEDS_AUTH, SyncOutcome.NOT_CONNECTED -> return Result.failure()
                SyncOutcome.SUCCESS, SyncOutcome.FAILED -> Unit
            }
        }
        return when {
            !needsRetry -> Result.success()
            runAttemptCount + 1 < MAX_ATTEMPTS -> Result.retry()
            else -> Result.failure()
        }
    }

    companion object {
        const val KEY_DOCUMENT_ID = "document_id"
        private const val MAX_ATTEMPTS = 6
    }
}
