package com.pannulabs.staffvalt.sync

import android.app.Application
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.pannulabs.staffvalt.container
import com.pannulabs.staffvalt.data.repository.SyncOutcome

/** Brings documents backed up earlier back from Google Drive. A retry carries on where it stopped. */
class DriveRestoreWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as Application).container
        container.ready.await()
        val lastAttempt = runAttemptCount + 1 >= MAX_ATTEMPTS
        return when (container.repository.restoreFromDrive(lastAttempt)) {
            SyncOutcome.SUCCESS -> Result.success()
            SyncOutcome.RETRY -> if (lastAttempt) Result.failure() else Result.retry()
            else -> Result.failure()
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 6
    }
}
