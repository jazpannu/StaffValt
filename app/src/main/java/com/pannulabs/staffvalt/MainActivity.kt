package com.pannulabs.staffvalt

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pannulabs.staffvalt.security.AppLock
import com.pannulabs.staffvalt.sync.ExpiryReminderWorker
import com.pannulabs.staffvalt.ui.screens.LockScreen
import com.pannulabs.staffvalt.ui.screens.OnboardingScreen
import com.pannulabs.staffvalt.ui.screens.VaultHomeScreen
import com.pannulabs.staffvalt.ui.theme.StaffVaultTheme
import com.pannulabs.staffvalt.ui.viewmodel.VaultViewModel

class MainActivity : FragmentActivity() {
    private val vaultViewModel: VaultViewModel by viewModels()
    private lateinit var appLock: AppLock

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keeps document contents out of screenshots and the recent-apps preview.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        appLock = AppLock(this)

        setContent {
            StaffVaultTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val locked by appLock.locked.collectAsStateWithLifecycle()
                    val onboarding by application.container.onboarding.needed.collectAsStateWithLifecycle()
                    if (onboarding) {
                        OnboardingScreen(viewModel = vaultViewModel, onFinish = ::finishOnboarding)
                    } else if (locked) {
                        LockScreen(onUnlock = { appLock.authenticate() })
                    } else {
                        AskForNotifications()
                        VaultHomeScreen(viewModel = vaultViewModel, showNoScreenLockWarning = !appLock.isAvailable())
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // The welcome screens show nothing from the vault, so the lock waits until they are done.
        if (!application.container.onboarding.needed.value) appLock.onStart()
    }

    private fun finishOnboarding() {
        application.container.onboarding.finish()
        appLock.authenticate()
    }

    override fun onStop() {
        super.onStop()
        appLock.onStop()
    }
}

/** Asks once for permission to post expiry reminders (Android 13 and later). */
@androidx.compose.runtime.Composable
private fun AskForNotifications() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("staffvalt_reminders", android.content.Context.MODE_PRIVATE)
        if (!ExpiryReminderWorker.canNotify(context) && !prefs.getBoolean("asked_permission", false)) {
            prefs.edit().putBoolean("asked_permission", true).apply()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
