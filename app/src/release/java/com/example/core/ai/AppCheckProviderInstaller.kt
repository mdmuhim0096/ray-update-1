package com.example.core.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

private const val TAG = "AppCheckRelease"

/**
 * Production Release-only Firebase App Check provider installer.
 *
 * Lives strictly in `src/release` and depends on `releaseImplementation(firebase-appcheck-playintegrity)`.
 * Uses Google Play Integrity exclusively; never references or falls back to the Debug Provider.
 */
internal object AppCheckProviderInstaller {

    fun hasDebugTokenExtra(intent: Intent?): Boolean = false

    fun getDebugToken(context: Context): String? = null

    fun install(context: Context, intent: Intent?) {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            PlayIntegrityAppCheckProviderFactory.getInstance()
        )
        AppCheckStatus.activeProviderLabel = "Play Integrity"
        AppCheckStatus.isUsingPlayIntegrity = true
        AppCheckStatus.isUsingDebugProvider = false
        Log.d(TAG, "PlayIntegrityAppCheckProviderFactory installed.")
    }
}
