package com.example.core.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

private const val TAG = "AppCheckDebug"

// App Check contract keys defined by the Firebase SDK and AI Studio launch harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val TOKEN_STORE_PREFIX = "com.google.firebase.appcheck.store."
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val INTENT_SECRET_MARKER_KEY = "ray_intent_debug_secret_verified"

/**
 * Debug-only Firebase App Check provider installer.
 *
 * Lives strictly in `src/debug` and depends on `debugImplementation(firebase-appcheck-debug)`
 * so the Debug Provider can never be compiled into or bundled inside production Release builds.
 */
internal object AppCheckProviderInstaller {

    fun hasDebugTokenExtra(intent: Intent?): Boolean {
        return !intent?.getStringExtra(DEBUG_TOKEN_EXTRA).isNullOrEmpty()
    }

    fun getDebugToken(context: Context): String? {
        return runCatching {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val debugPrefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            debugPrefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun install(context: Context, intent: Intent?) {
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val debugPrefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        val tokenPrefs = context.getSharedPreferences(
            "$TOKEN_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )

        val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
        if (!intentDebugToken.isNullOrEmpty()) {
            val previousSecret = debugPrefs.getString(DEBUG_SECRET_KEY, null)
            // Synchronous commit ensures DebugAppCheckProviderFactory reads the secret immediately.
            debugPrefs.edit()
                .putString(DEBUG_SECRET_KEY, intentDebugToken)
                .putBoolean(INTENT_SECRET_MARKER_KEY, true)
                .commit()
            if (previousSecret != intentDebugToken) {
                tokenPrefs.edit().clear().commit()
            }
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            AppCheckStatus.activeProviderLabel = "Debug (intent token)"
            AppCheckStatus.isUsingDebugProvider = true
            AppCheckStatus.isUsingPlayIntegrity = false
            Log.d(TAG, "DebugAppCheckProviderFactory installed from launch intent secret.")
            return
        }

        val savedSecret = debugPrefs.getString(DEBUG_SECRET_KEY, null)
        val fromIntent = debugPrefs.getBoolean(INTENT_SECRET_MARKER_KEY, false)
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        AppCheckStatus.isUsingDebugProvider = true
        AppCheckStatus.isUsingPlayIntegrity = false
        if (AppCheckStatus.shouldReuseSavedDebugSecret(savedSecret, fromIntent)) {
            AppCheckStatus.activeProviderLabel = "Debug (saved intent token)"
            Log.d(TAG, "DebugAppCheckProviderFactory installed from saved intent secret.")
        } else {
            AppCheckStatus.activeProviderLabel = "Debug Provider"
            Log.d(
                TAG,
                "DebugAppCheckProviderFactory installed for local debugging. Register the debug secret logged by Firebase App Check in the Firebase Console allowlist."
            )
        }
    }
}
