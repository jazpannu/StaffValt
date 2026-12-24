package com.pannulabs.staffvalt.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/** Queues Google Drive backups and restores with WorkManager, so they finish even if the app is closed. */
class SyncScheduler(context: Context) {
    private val workManager = WorkManager.getInstance(context)

    fun syncDocument(documentId: Long) {
        val request = OneTimeWorkRequestBuilder<DriveSyncWorker>()
            .setInputData(workDataOf(DriveSyncWorker.KEY_DOCUMENT_ID to documentId))
            .setConstraints(networkConstraint())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(TAG)
            .build()
        workManager.enqueueUniqueWork("drive_sync_$documentId", ExistingWorkPolicy.REPLACE, request)
    }

    fun syncAll() {
        val request = OneTimeWorkRequestBuilder<DriveSyncWorker>()
            .setConstraints(networkConstraint())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(TAG)
            .build()
        workManager.enqueueUniqueWork("drive_sync_all", ExistingWorkPolicy.KEEP, request)
    }

    /** Brings earlier backups back from Drive. A new request replaces one waiting to retry. */
    fun restore() {
        val request = OneTimeWorkRequestBuilder<DriveRestoreWorker>()
            .setConstraints(networkConstraint())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(TAG)
            .build()
        workManager.enqueueUniqueWork("drive_restore", ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelAll() {
        workManager.cancelAllWorkByTag(TAG)
    }

    private fun networkConstraint() = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    companion object {
        const val TAG = "drive_sync"
    }
}
