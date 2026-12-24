package com.pannulabs.staffvalt

import android.app.Application
import com.pannulabs.staffvalt.data.drive.GoogleAuthManager
import com.pannulabs.staffvalt.data.drive.GoogleDriveService
import com.pannulabs.staffvalt.data.local.AppDatabase
import com.pannulabs.staffvalt.data.local.LegacyDataMigrator
import com.pannulabs.staffvalt.data.local.Onboarding
import com.pannulabs.staffvalt.data.repository.DocumentRepository
import com.pannulabs.staffvalt.security.EncryptedFileStore
import com.pannulabs.staffvalt.security.KeyVault
import com.pannulabs.staffvalt.sync.ExpiryReminderWorker
import com.pannulabs.staffvalt.sync.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

class StaffValtApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.appScope.launch(Dispatchers.IO) { container.fileStore.clearSharedCopies() }
        ExpiryReminderWorker.schedule(this)
    }
}

/** Creates the app's shared objects once, for activities, view models and background workers. */
class AppContainer(app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val keyVault = KeyVault(app)
    val fileStore = EncryptedFileStore(app, keyVault)
    val driveService = GoogleDriveService()
    val authManager = GoogleAuthManager(app, driveService)
    val database: AppDatabase by lazy { AppDatabase.getInstance(app, keyVault) }
    val repository: DocumentRepository by lazy {
        DocumentRepository(database.documentDao(), driveService, authManager, fileStore)
    }
    val syncScheduler = SyncScheduler(app)
    val onboarding = Onboarding(app)

    /** Completes once data from the first, unencrypted version of the app has been moved over. */
    val ready: Deferred<Unit> = appScope.async(Dispatchers.IO) {
        LegacyDataMigrator(app, database.documentDao(), fileStore).migrateIfNeeded()
    }
}

val Application.container: AppContainer get() = (this as StaffValtApp).container
