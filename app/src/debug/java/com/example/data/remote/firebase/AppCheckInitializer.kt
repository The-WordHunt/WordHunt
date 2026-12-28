package com.example.data.remote.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

/**
 * Debug-only App Check initializer. Uses [DebugAppCheckProviderFactory] and reads any
 * externally provided debug token from launch [intent] extras (never hardcoded in source).
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        if (FirebaseApp.getApps(context).isEmpty()) {
            Log.w(TAG, "FirebaseApp unavailable; skipping debug App Check init.")
            return
        }

        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
        if (!debugToken.isNullOrBlank()) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            // Synchronous commit() ensures the debug secret exists before the provider reads it.
            prefs.edit()
                .putString(DEBUG_SECRET_KEY, debugToken.trim())
                .commit()
            Log.d(TAG, "App Check debug secret stored from intent extra.")
        } else {
            Log.d(TAG, "No debug token extra provided; using default debug provider flow.")
        }

        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        Log.d(TAG, "DebugAppCheckProviderFactory installed.")
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize debug Firebase App Check", e)
    }
}
