package com.example.core.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

// App Check contract keys defined by the Firebase SDK and runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private val initLock = Any()

@Volatile
private var appCheckInstalled = false

@Volatile
private var lastDebugToken: String? = null

@Volatile
var lastFirebaseInitError: String? = null
    private set

private fun readStringResource(context: Context, name: String): String? {
    val packages = listOfNotNull(
        context.packageName,
        context.applicationInfo?.packageName,
        BuildConfig.APPLICATION_ID,
        "com.example"
    ).distinct()

    for (pkg in packages) {
        val resId = context.resources.getIdentifier(name, "string", pkg)
        if (resId != 0) {
            val value = runCatching { context.getString(resId) }.getOrNull()
            if (!value.isNullOrBlank()) {
                return value.trim()
            }
        }
    }
    return null
}

private fun buildOptionsFromResources(context: Context): Pair<FirebaseOptions?, String?> {
    val appId = readStringResource(context, "google_app_id")
    val apiKey = readStringResource(context, "google_api_key")
    val projectId = readStringResource(context, "project_id")
    val senderId = readStringResource(context, "gcm_defaultSenderId")
    val storageBucket = readStringResource(context, "google_storage_bucket")
    val recaptchaKey = readStringResource(context, RECAPTCHA_SITE_KEY_RES)

    if (appId.isNullOrBlank() || apiKey.isNullOrBlank()) {
        val missing = buildList {
            if (appId.isNullOrBlank()) add("google_app_id")
            if (apiKey.isNullOrBlank()) add("google_api_key")
        }.joinToString(", ")
        return null to "Firebase configuration missing from app resources ($missing). Please rebuild the app with google-services.json."
    }

    val builder = FirebaseOptions.Builder()
        .setApplicationId(appId)
        .setApiKey(apiKey)
    if (!projectId.isNullOrBlank()) builder.setProjectId(projectId)
    if (!senderId.isNullOrBlank()) builder.setGcmSenderId(senderId)
    if (!storageBucket.isNullOrBlank()) builder.setStorageBucket(storageBucket)
    if (!recaptchaKey.isNullOrBlank()) builder.setRecaptchaSiteKey(recaptchaKey)

    return builder.build() to null
}

/**
 * Ensures the default [FirebaseApp] is initialized before any Firebase or App Check call.
 * First tries standard auto-discovery via [FirebaseApp.initializeApp], then falls back to
 * reading google-services generated string resources directly (no hardcoded keys).
 */
fun ensureFirebaseAppInitialized(context: Context): FirebaseApp? = synchronized(initLock) {
    val appContext = context.applicationContext ?: context
    try {
        if (FirebaseApp.getApps(appContext).isNotEmpty()) {
            lastFirebaseInitError = null
            return FirebaseApp.getInstance()
        }

        // Standard google-services initialization using application context, then caller context.
        FirebaseApp.initializeApp(appContext)?.let {
            lastFirebaseInitError = null
            Log.d(TAG, "FirebaseApp initialized via default resources (appContext).")
            return it
        }
        if (context !== appContext) {
            FirebaseApp.initializeApp(context)?.let {
                lastFirebaseInitError = null
                Log.d(TAG, "FirebaseApp initialized via default resources (context).")
                return it
            }
        }

        // Explicit fallback when StringResourceValueReader fails to resolve resource package name.
        val (options, missingReason) = buildOptionsFromResources(appContext)
        if (options != null) {
            val initialized = FirebaseApp.initializeApp(appContext, options)
            lastFirebaseInitError = null
            Log.d(TAG, "FirebaseApp initialized via explicit resource FirebaseOptions fallback.")
            return initialized
        }

        lastFirebaseInitError = missingReason
            ?: "FirebaseApp failed to initialize from app resources."
        Log.e(TAG, lastFirebaseInitError.orEmpty())
        null
    } catch (e: Exception) {
        val message = e.localizedMessage ?: e::class.java.simpleName
        lastFirebaseInitError = "FirebaseApp initialization error: $message"
        Log.e(TAG, lastFirebaseInitError.orEmpty(), e)
        null
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
        if (!debugToken.isNullOrEmpty()) {
            lastDebugToken = debugToken
        }

        val firebaseApp = ensureFirebaseAppInitialized(context)
        if (firebaseApp == null) {
            Log.e(TAG, "Skipping App Check install because FirebaseApp is not initialized: $lastFirebaseInitError")
            return
        }

        installAppCheckProvider(context.applicationContext ?: context, firebaseApp)
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

private fun installAppCheckProvider(context: Context, firebaseApp: FirebaseApp) {
    synchronized(initLock) {
        if (appCheckInstalled) return
        if (BuildConfig.DEBUG) {
            val debugToken = lastDebugToken
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = firebaseApp.persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit ensures the secret exists before provider reads it.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            appCheckInstalled = true
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val siteKey = readStringResource(context, RECAPTCHA_SITE_KEY_RES)
            if (!siteKey.isNullOrBlank()) {
                FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                appCheckInstalled = true
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found or blank.")
            }
        }
    }
}
