package com.pannulabs.staffvalt.data.drive

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.SharedPreferences
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

data class GoogleAccountState(
    val isConnected: Boolean = false,
    val email: String? = null,
    val displayName: String? = null,
    val photoUrl: String? = null,
    val autoSyncEnabled: Boolean = true,
    val driveFolderId: String? = null,
    val driveFolderLink: String? = null,
    /** True when Google needs the user to sign in again before backups can continue. */
    val needsReauth: Boolean = false
)

/** What the screen must do to finish connecting Google Drive. */
sealed interface ConnectStep {
    /** Show Google's consent screen, then pass its result to [GoogleAuthManager.completeConnect]. */
    data class ShowConsent(val intentSender: IntentSender) : ConnectStep

    /** Access was already granted; the account is connected. */
    data class Connected(val state: GoogleAccountState) : ConnectStep
}

/**
 * Connects Google Drive with Google Identity Services' AuthorizationClient, which replaces the
 * deprecated GoogleSignIn API. Only the drive.file scope is requested, so the app can see just the
 * files it created itself.
 */
class GoogleAuthManager(
    private val context: Context,
    private val driveService: GoogleDriveService
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("staffvault_google_prefs", Context.MODE_PRIVATE)
    private val authClient = Identity.getAuthorizationClient(context)

    private val _accountState = MutableStateFlow(loadInitialState())
    val accountState: StateFlow<GoogleAccountState> = _accountState.asStateFlow()

    private fun authorizationRequest(chooseAccount: Boolean = false): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
            .apply { if (chooseAccount) setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT) }
            .build()

    private fun loadInitialState(): GoogleAccountState {
        // Profiles from the old "test profile / emulator mode" were never really connected.
        if (prefs.getBoolean("is_simulated_mode", false)) {
            prefs.edit()
                .putBoolean("is_connected", false)
                .remove("is_simulated_mode")
                .remove("user_email")
                .remove("user_name")
                .remove("drive_folder_id")
                .remove("drive_folder_link")
                .apply()
        }
        val email = prefs.getString("user_email", null)
        return GoogleAccountState(
            isConnected = prefs.getBoolean("is_connected", false) && !email.isNullOrBlank(),
            email = email,
            displayName = prefs.getString("user_name", null),
            photoUrl = prefs.getString("user_photo", null),
            autoSyncEnabled = prefs.getBoolean("auto_sync_enabled", true),
            driveFolderId = prefs.getString("drive_folder_id", null),
            driveFolderLink = prefs.getString("drive_folder_link", null),
            needsReauth = prefs.getBoolean("needs_reauth", false)
        )
    }

    /** Starts connecting. Returns the consent screen to show, or the connected account. */
    suspend fun beginConnect(): ConnectStep = withContext(Dispatchers.IO) {
        // After a disconnect Google still remembers the last account, so let the user pick again.
        val request = authorizationRequest(chooseAccount = prefs.getBoolean(KEY_CHOOSE_ACCOUNT, false))
        val result = Tasks.await(authClient.authorize(request), 30, TimeUnit.SECONDS)
        val pending = result.pendingIntent
        if (result.hasResolution() && pending != null) {
            ConnectStep.ShowConsent(pending.intentSender)
        } else {
            ConnectStep.Connected(finishConnect(result))
        }
    }

    /** Finishes connecting with the result of Google's consent screen. */
    suspend fun completeConnect(data: Intent?): GoogleAccountState = withContext(Dispatchers.IO) {
        val result = authClient.getAuthorizationResultFromIntent(data)
        finishConnect(result)
    }

    private suspend fun finishConnect(result: AuthorizationResult): GoogleAccountState {
        val token = result.accessToken ?: throw IllegalStateException("Google did not grant Drive access")
        val profile = driveService.fetchProfile(token)
        prefs.edit()
            .putBoolean("is_connected", true)
            .putBoolean("needs_reauth", false)
            .remove(KEY_CHOOSE_ACCOUNT)
            .putString("user_email", profile.email)
            .putString("user_name", profile.displayName)
            .putString("user_photo", profile.photoUrl)
            .apply()
        val newState = _accountState.value.copy(
            isConnected = true,
            email = profile.email,
            displayName = profile.displayName,
            photoUrl = profile.photoUrl,
            needsReauth = false
        )
        _accountState.value = newState
        return newState
    }

    /**
     * Returns a fresh access token without showing any screen, or null when the user must sign in
     * again (in which case [GoogleAccountState.needsReauth] becomes true).
     */
    suspend fun getAccessToken(): String? = withContext(Dispatchers.IO) {
        if (!_accountState.value.isConnected) return@withContext null
        val result = Tasks.await(authClient.authorize(authorizationRequest()), 30, TimeUnit.SECONDS)
        val token = result.accessToken
        if (result.hasResolution() || token == null) {
            setNeedsReauth(true)
            null
        } else {
            if (_accountState.value.needsReauth) setNeedsReauth(false)
            token
        }
    }

    private fun setNeedsReauth(value: Boolean) {
        prefs.edit().putBoolean("needs_reauth", value).apply()
        _accountState.value = _accountState.value.copy(needsReauth = value)
    }

    /**
     * Forgets the account on this device. Access is deliberately not revoked at Google: with the
     * drive.file scope, revoking permanently hides every file backed up so far from the app, so
     * connecting again could never restore them.
     */
    suspend fun disconnectAccount() = withContext(Dispatchers.IO) {
        prefs.edit()
            .putBoolean("is_connected", false)
            .putBoolean("needs_reauth", false)
            .remove("user_email")
            .remove("user_name")
            .remove("user_photo")
            .remove("drive_folder_id")
            .remove("drive_folder_link")
            .remove("manifest_file_id")
            .remove(KEY_RESTORED_ACCOUNT)
            .putBoolean(KEY_CHOOSE_ACCOUNT, true)
            .apply()
        _accountState.value = GoogleAccountState(autoSyncEnabled = _accountState.value.autoSyncEnabled)
    }

    fun setAutoSync(enabled: Boolean) {
        prefs.edit().putBoolean("auto_sync_enabled", enabled).apply()
        _accountState.value = _accountState.value.copy(autoSyncEnabled = enabled)
    }

    fun saveDriveFolder(folderId: String, folderLink: String) {
        prefs.edit()
            .putString("drive_folder_id", folderId)
            .putString("drive_folder_link", folderLink)
            .apply()
        _accountState.value = _accountState.value.copy(driveFolderId = folderId, driveFolderLink = folderLink)
    }

    var manifestFileId: String?
        get() = prefs.getString("manifest_file_id", null)
        set(value) {
            prefs.edit().putString("manifest_file_id", value).apply()
        }

    /** True once everything on the connected account's Drive has been brought to this device. */
    val isRestoreDone: Boolean
        get() = _accountState.value.email.let { it != null && it == prefs.getString(KEY_RESTORED_ACCOUNT, null) }

    fun markRestoreDone(email: String) {
        prefs.edit().putString(KEY_RESTORED_ACCOUNT, email).apply()
    }

    companion object {
        private const val KEY_RESTORED_ACCOUNT = "restored_account"
        private const val KEY_CHOOSE_ACCOUNT = "choose_account"
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    }
}
