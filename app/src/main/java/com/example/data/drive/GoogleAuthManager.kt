package com.example.data.drive

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class GoogleAccountState(
    val isConnected: Boolean = false,
    val email: String? = null,
    val displayName: String? = null,
    val photoUrl: String? = null,
    val autoSyncEnabled: Boolean = true,
    val driveFolderId: String? = null,
    val driveFolderLink: String? = null,
    val isSimulatedMode: Boolean = false
)

class GoogleAuthManager(private val context: Context) {
    private val tag = "GoogleAuthManager"
    private val prefs: SharedPreferences = context.getSharedPreferences("staffvault_google_prefs", Context.MODE_PRIVATE)

    private val driveScope = "https://www.googleapis.com/auth/drive.file"

    private val _accountState = MutableStateFlow(loadInitialState())
    val accountState: StateFlow<GoogleAccountState> = _accountState.asStateFlow()

    private fun loadInitialState(): GoogleAccountState {
        val lastAccount = GoogleSignIn.getLastSignedInAccount(context)
        val hasGoogleAccount = lastAccount != null && GoogleSignIn.hasPermissions(lastAccount, Scope(driveScope))
        
        val isConnected = prefs.getBoolean("is_connected", false) || hasGoogleAccount
        val email = lastAccount?.email ?: prefs.getString("user_email", null)
        val name = lastAccount?.displayName ?: prefs.getString("user_name", null)
        val photo = lastAccount?.photoUrl?.toString() ?: prefs.getString("user_photo", null)
        val autoSync = prefs.getBoolean("auto_sync_enabled", true)
        val folderId = prefs.getString("drive_folder_id", null)
        val folderLink = prefs.getString("drive_folder_link", null)
        val isSimulated = prefs.getBoolean("is_simulated_mode", false)

        return GoogleAccountState(
            isConnected = isConnected && !email.isNullOrBlank(),
            email = email,
            displayName = name ?: "Employee User",
            photoUrl = photo,
            autoSyncEnabled = autoSync,
            driveFolderId = folderId,
            driveFolderLink = folderLink,
            isSimulatedMode = isSimulated
        )
    }

    fun getGoogleSignInClient(): GoogleSignInClient {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
            .requestScopes(Scope(driveScope))
            .build()
        return GoogleSignIn.getClient(context, gso)
    }

    suspend fun handleSignInResult(data: Intent?): Result<GoogleAccountState> = withContext(Dispatchers.IO) {
        try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            val account = task.getResult(ApiException::class.java)
            val email = account.email ?: "user@workplace.com"
            val name = account.displayName ?: "Employee User"
            val photo = account.photoUrl?.toString()

            prefs.edit()
                .putBoolean("is_connected", true)
                .putString("user_email", email)
                .putString("user_name", name)
                .putString("user_photo", photo)
                .putBoolean("is_simulated_mode", false)
                .apply()

            val newState = _accountState.value.copy(
                isConnected = true,
                email = email,
                displayName = name,
                photoUrl = photo,
                isSimulatedMode = false
            )
            _accountState.value = newState
            Result.success(newState)
        } catch (e: Exception) {
            Log.e(tag, "Google Sign-In failed or was cancelled", e)
            Result.failure(e)
        }
    }

    fun connectAccountManual(email: String, name: String) {
        prefs.edit()
            .putBoolean("is_connected", true)
            .putString("user_email", email)
            .putString("user_name", name)
            .putBoolean("is_simulated_mode", true)
            .apply()

        _accountState.value = _accountState.value.copy(
            isConnected = true,
            email = email,
            displayName = name,
            isSimulatedMode = true
        )
    }

    fun disconnectAccount() {
        try {
            getGoogleSignInClient().signOut()
        } catch (e: Exception) {
            Log.w(tag, "Error signing out of Google client: ${e.message}")
        }

        prefs.edit()
            .putBoolean("is_connected", false)
            .remove("user_email")
            .remove("user_name")
            .remove("user_photo")
            .remove("drive_folder_id")
            .remove("drive_folder_link")
            .remove("is_simulated_mode")
            .apply()

        _accountState.value = GoogleAccountState(
            isConnected = false,
            email = null,
            displayName = null,
            photoUrl = null,
            autoSyncEnabled = _accountState.value.autoSyncEnabled,
            driveFolderId = null,
            driveFolderLink = null,
            isSimulatedMode = false
        )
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
        _accountState.value = _accountState.value.copy(
            driveFolderId = folderId,
            driveFolderLink = folderLink
        )
    }

    suspend fun getAccessToken(): String? = withContext(Dispatchers.IO) {
        val lastAccount = GoogleSignIn.getLastSignedInAccount(context)
        if (lastAccount?.account != null) {
            try {
                return@withContext GoogleAuthUtil.getToken(
                    context,
                    lastAccount.account!!,
                    "oauth2:$driveScope"
                )
            } catch (e: Exception) {
                Log.w(tag, "GoogleAuthUtil token fetch failed: ${e.message}")
            }
        }
        null
    }
}
