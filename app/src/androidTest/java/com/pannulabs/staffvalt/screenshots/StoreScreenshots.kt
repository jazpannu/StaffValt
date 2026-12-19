package com.pannulabs.staffvalt.screenshots

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pannulabs.staffvalt.MainActivity
import com.pannulabs.staffvalt.container
import com.pannulabs.staffvalt.data.drive.GoogleAccountState
import com.pannulabs.staffvalt.data.model.DocumentCategory
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.data.model.SyncStatus
import com.pannulabs.staffvalt.ui.screens.LockScreen
import com.pannulabs.staffvalt.ui.screens.VaultHomeScreen
import com.pannulabs.staffvalt.ui.theme.StaffVaultTheme
import com.pannulabs.staffvalt.ui.viewmodel.VaultViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Captures Play Store screenshots of the real app with made-up sample documents.
 * Runs only in the screenshot workflow; nothing here ships in the app.
 */
@RunWith(AndroidJUnit4::class)
class StoreScreenshots {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as Application

    init {
        // Skip the notification permission prompt so it doesn't cover the screens.
        app.getSharedPreferences("staffvalt_reminders", Context.MODE_PRIVATE)
            .edit().putBoolean("asked_permission", true).commit()
        seed()
    }

    @get:org.junit.Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val outDir = File(app.getExternalFilesDir(null), "screens").apply { mkdirs() }

    private fun seed() = runBlocking {
        val c = app.container
        c.ready.await()
        val dao = c.database.documentDao()
        if (dao.getAllDocumentsOnce().isNotEmpty()) return@runBlocking
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        fun doc(
            title: String, cat: DocumentCategory, type: String, issue: String, authority: String? = null,
            number: String? = null, expiry: String? = null, notes: String? = null, age: Int, size: Long = 420_000
        ) = DocumentEntity(
            title = title, category = cat.name, docType = type, documentNumber = number,
            issuingAuthority = authority, issueDate = issue, expiryDate = expiry, notes = notes,
            fileName = title.replace(' ', '_') + ".pdf", mimeType = "application/pdf", fileSizeBytes = size,
            syncStatus = SyncStatus.SYNCED.name, driveFileId = "sample", lastSyncedAt = now - age * day / 2,
            createdAt = now - age * day, updatedAt = now - age * day
        )
        val s = DocumentCategory.SERVICE
        val p = DocumentCategory.PERSONAL
        listOf(
            doc("Appointment as Junior Assistant", s, "First Appointment Letter", "2012-07-02", "Directorate of School Education", "DSE/EST/2012/1184", age = 40),
            doc("Joining Report, Govt. Sr. Sec. School", s, "Joining Report / Application", "2012-07-16", "Principal, GSSS", age = 39),
            doc("Confirmation in Service", s, "Probation / Confirmation Order", "2014-08-01", "Directorate of School Education", "DSE/CNF/2014/552", age = 38),
            doc("Transfer to District Education Office", s, "Transfer Order", "2016-04-11", "Department of Education", "EDU/TR/2016/2291", age = 30),
            doc("Relieving Order", s, "Relieving Order", "2016-04-20", "Principal, GSSS", age = 29),
            doc("Promotion to Senior Assistant", s, "Promotion Order", "2019-10-03", "Department of Education", "EDU/PRM/2019/417", notes = "Promoted on DPC recommendation of Sept 2019", age = 12),
            doc("Pay Fixation on Promotion", s, "Pay Fixation on Promotion", "2019-11-15", "District Treasury Office", age = 11),
            doc("1st MACP after 10 years", s, "MACP Order", "2022-07-02", "Department of Education", "EDU/MACP/2022/96", age = 6),
            doc("Annual Increment, July 2024", s, "Annual Increment Order", "2024-07-01", "District Education Office", age = 3),
            doc("Induction Training Certificate", s, "Training Certificate", "2013-03-22", "State Institute of Training", age = 20),
            doc("APAR 2023-24", s, "APAR / ACR", "2024-05-30", "Reporting Officer", age = 2),
            doc("Aadhaar Card", p, "Aadhaar Card", "2015-02-10", "UIDAI", "XXXX XXXX 4821", age = 50),
            doc("PAN Card", p, "PAN Card", "2011-09-05", "Income Tax Department", "ABCPS1234K", age = 49),
            doc("Passport", p, "Passport", "2018-06-14", "Regional Passport Office", "S1234567", expiry = java.time.LocalDate.now().plusDays(70).toString(), age = 45),
            doc("Graduation Degree (B.A.)", p, "Graduation Degree", "2010-08-20", "State University", age = 47),
            doc("12th Certificate", p, "12th Certificate", "2007-05-25", "State School Board", age = 48),
            doc("Form 16, FY 2023-24", p, "Form 16", "2024-06-10", "District Treasury Office", age = 4),
            doc("Health Card", p, "Health Card (CGHS / State)", "2020-01-08", "State Health Scheme", age = 25)
        ).forEach { dao.insertDocument(it) }
    }

    private fun showConnectedDrive(vm: VaultViewModel) {
        val field = app.container.authManager.javaClass.getDeclaredField("_accountState").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val flow = field.get(app.container.authManager) as MutableStateFlow<GoogleAccountState>
        flow.value = GoogleAccountState(
            isConnected = true, email = "a.sharma@example.com", displayName = "A. Sharma",
            autoSyncEnabled = true, driveFolderId = "sample"
        )
    }

    private fun showApp(): VaultViewModel {
        lateinit var vm: VaultViewModel
        rule.runOnUiThread {
            val activity = rule.activity
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            vm = VaultViewModel(app)
            showConnectedDrive(vm)
            activity.setContent {
                StaffVaultTheme {
                    Surface(Modifier.fillMaxSize()) { VaultHomeScreen(viewModel = vm, showNoScreenLockWarning = false) }
                }
            }
        }
        rule.waitForIdle()
        Thread.sleep(2500)
        return vm
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        Thread.sleep(1500)
        val bmp: Bitmap = instrumentation.uiAutomation.takeScreenshot()
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun capture() {
        val vm = showApp()
        shot("01_home")

        rule.onNodeWithTag("home_list").performScrollToNode(hasTestTag("folder_pay"))
        shot("02_home_folders")

        rule.onNodeWithTag("folder_promotion").performClick()
        shot("03_folder_promotions")

        val promotion = runBlocking { app.container.database.documentDao().getAllDocumentsOnce() }
            .first { it.docType == "Promotion Order" }
        rule.runOnUiThread { vm.selectedDocumentId.value = promotion.id }
        shot("04_document_detail")
        rule.runOnUiThread { vm.selectedDocumentId.value = null }
        rule.waitForIdle()
        Thread.sleep(800)

        rule.onNodeWithTag("folder_back").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("tab_service").performClick()
        shot("05_service_timeline")

        rule.onNodeWithTag("tab_personal").performClick()
        shot("06_personal")

        rule.onNodeWithTag("tab_home").performClick()
        rule.runOnUiThread { vm.openAdd() }
        shot("07_add_document")
        rule.runOnUiThread { vm.showAddDialog.value = false }
        rule.waitForIdle()

        rule.runOnUiThread { vm.showAccountDialog.value = true }
        shot("08_drive_backup")
        rule.runOnUiThread { vm.showAccountDialog.value = false }

        rule.runOnUiThread {
            rule.activity.setContent { StaffVaultTheme { Surface(Modifier.fillMaxSize()) { LockScreen(onUnlock = {}) } } }
        }
        shot("09_lock_screen")
    }
}
