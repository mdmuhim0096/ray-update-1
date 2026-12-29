package com.example.core.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.suspendCancellableCoroutine

private const val TAG = "AppCheckInit"

/**
 * Tracks the active Firebase App Check provider so diagnostics accurately reflect the build variant.
 */
object AppCheckStatus {
    @Volatile
    var activeProviderLabel: String = "Uninitialized"
        internal set

    @Volatile
    var isUsingPlayIntegrity: Boolean = false
        internal set

    @Volatile
    var isUsingDebugProvider: Boolean = false
        internal set

    @Volatile
    private var initializedForProcess: Boolean = false

    internal fun markInitialized() {
        initializedForProcess = true
    }

    internal fun isInitialized(): Boolean = initializedForProcess

    /**
     * Pure helper deciding whether a stored debug secret came from a trusted launch intent
     * rather than being auto-generated randomly by `DebugAppCheckProviderFactory`.
     */
    fun shouldReuseSavedDebugSecret(savedSecret: String?, fromIntentMarker: Boolean): Boolean {
        return fromIntentMarker && !savedSecret.isNullOrBlank()
    }
}

/**
 * Result of forcing a fresh App Check token exchange so error UIs can show the real underlying
 * Play Integrity / Debug Provider failure reason.
 */
data class AppCheckRefreshResult(
    val success: Boolean,
    val errorDetail: String? = null
)

/**
 * Requests a fresh App Check token from the active provider before retrying a rejected request.
 */
suspend fun forceRefreshAppCheckToken(): AppCheckRefreshResult = suspendCancellableCoroutine { cont ->
    runCatching {
        FirebaseAppCheck.getInstance().getAppCheckToken(/* forceRefresh = */ true)
            .addOnSuccessListener { result ->
                if (cont.isActive) {
                    cont.resumeWith(
                        Result.success(
                            if (result.token.isNotBlank()) {
                                AppCheckRefreshResult(success = true)
                            } else {
                                AppCheckRefreshResult(success = false, errorDetail = "Provider returned an empty token.")
                            }
                        )
                    )
                }
            }
            .addOnFailureListener { err ->
                val detail = buildString {
                    append(err.javaClass.simpleName)
                    err.message?.takeIf { it.isNotBlank() }?.let { append(": ").append(it.trim()) }
                    err.cause?.message?.takeIf { it.isNotBlank() && it != err.message }?.let {
                        append(" (cause: ").append(it.trim()).append(")")
                    }
                }
                Log.w(TAG, "Forced App Check token refresh failed: $detail", err)
                if (cont.isActive) cont.resumeWith(Result.success(AppCheckRefreshResult(false, detail)))
            }
    }.onFailure { err ->
        val detail = "${err.javaClass.simpleName}: ${err.message.orEmpty()}"
        Log.w(TAG, "Unable to trigger App Check token refresh: $detail", err)
        if (cont.isActive) cont.resumeWith(Result.success(AppCheckRefreshResult(false, detail)))
    }
}

/**
 * Initializes Firebase and installs the build-variant-specific App Check provider:
 * - Release (`src/release`): Play Integrity (`PlayIntegrityAppCheckProviderFactory`)
 * - Debug (`src/debug`): Debug Provider (`DebugAppCheckProviderFactory`)
 *
 * Must be called from `MainActivity.onCreate()` before `setContent`, ViewModels, or Firebase calls.
 * Automatically enables background token refresh so tokens are kept fresh and attached to Firebase requests.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val hasNewDebugToken = AppCheckProviderInstaller.hasDebugTokenExtra(intent)
        if (AppCheckStatus.isInitialized() && !hasNewDebugToken) {
            return
        }

        AppCheckProviderInstaller.install(context, intent)
        FirebaseAppCheck.getInstance().setTokenAutoRefreshEnabled(true)
        AppCheckStatus.markInitialized()
        Log.d(
            TAG,
            "Firebase App Check initialized (provider=${AppCheckStatus.activeProviderLabel}, autoRefresh=true)."
        )
    } catch (e: Exception) {
        AppCheckStatus.activeProviderLabel = "Init Error: ${e.message ?: e.javaClass.simpleName}"
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

/**
 * Returns the local Firebase App Check debug token UUID in Debug builds so developers can
 * copy it into Firebase Console without needing `adb logcat`. Always returns `null` in Release builds.
 */
fun getAppCheckDebugTokenForDisplay(context: Context): String? {
    return AppCheckProviderInstaller.getDebugToken(context)
}

