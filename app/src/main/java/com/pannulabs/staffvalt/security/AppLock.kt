package com.pannulabs.staffvalt.security

import android.os.Build
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Locks the vault behind the phone's fingerprint, face or screen lock. The app locks on launch
 * and again after it has been in the background for [RELOCK_AFTER_MS].
 */
class AppLock(private val activity: FragmentActivity) {
    private val _locked = MutableStateFlow(true)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private var backgroundedAt: Long? = null
    private var prompting = false

    // Created up front, while the activity is being created, as BiometricPrompt requires.
    private val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                prompting = false
                _locked.value = false
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                prompting = false
            }
        }
    )

    private val authenticators: Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        else BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    /** False when the phone has no screen lock, so the vault can't be protected. */
    fun isAvailable(): Boolean =
        BiometricManager.from(activity).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    fun onStop() {
        if (!_locked.value) backgroundedAt = SystemClock.elapsedRealtime()
    }

    fun onStart() {
        val since = backgroundedAt
        if (since != null && SystemClock.elapsedRealtime() - since > RELOCK_AFTER_MS) _locked.value = true
        backgroundedAt = null
        if (_locked.value) authenticate()
    }

    fun authenticate() {
        if (!_locked.value || prompting) return
        if (!isAvailable()) {
            // Without a screen lock there is nothing to check against; the UI warns the user.
            _locked.value = false
            return
        }
        prompting = true
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock StaffVault")
                .setSubtitle("Your documents are protected")
                .setAllowedAuthenticators(authenticators)
                .build()
        )
    }

    companion object {
        private const val RELOCK_AFTER_MS = 60_000L
    }
}
