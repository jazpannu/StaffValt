package com.pannulabs.staffvalt.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Remembers whether the welcome screens still have to be shown on this phone. */
class Onboarding(context: Context) {
    private val prefs = context.getSharedPreferences("staffvalt_onboarding", Context.MODE_PRIVATE)
    private val _needed: MutableStateFlow<Boolean>

    /** True from a fresh install until the user finishes or skips the last step. */
    val needed: StateFlow<Boolean>

    init {
        val saved = if (prefs.contains(KEY_NEEDED)) prefs.getBoolean(KEY_NEEDED, false) else null
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val value = isNeeded(saved, info.firstInstallTime, info.lastUpdateTime)
        // Saved straight away, so an app update halfway through does not end onboarding early.
        if (saved == null) prefs.edit().putBoolean(KEY_NEEDED, value).apply()
        _needed = MutableStateFlow(value)
        needed = _needed.asStateFlow()
    }

    fun finish() {
        prefs.edit().putBoolean(KEY_NEEDED, false).apply()
        _needed.value = false
    }

    companion object {
        private const val KEY_NEEDED = "needed"

        /**
         * With nothing saved yet, an app that was updated since it was installed belongs to someone
         * who already uses the vault, so only a fresh install gets the welcome screens.
         */
        fun isNeeded(saved: Boolean?, firstInstallTime: Long, lastUpdateTime: Long): Boolean =
            saved ?: (firstInstallTime == lastUpdateTime)
    }
}
