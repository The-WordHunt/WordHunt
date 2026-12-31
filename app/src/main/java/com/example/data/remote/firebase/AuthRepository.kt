package com.example.data.remote.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import java.io.IOException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class AuthUser(
    val uid: String,
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String = ""
)

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Google Sign-In exclusively via Jetpack Credential Manager.
 * Uses GetSignInWithGoogleOption for interactive sign-in and GetGoogleIdOption
 * in a separate request for silent startup sign-in (one option per request).
 */
class AuthRepository(
    private val auth: FirebaseAuth? = runCatching { Firebase.auth }.getOrNull()
) {
    private val _currentUser = MutableStateFlow(auth?.currentUser?.toAuthUser())
    val currentUser: StateFlow<AuthUser?> = _currentUser.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        _currentUser.value = firebaseAuth.currentUser?.toAuthUser()
    }

    init {
        auth?.addAuthStateListener(authStateListener)
    }

    fun attemptAutoSignIn(
        context: Context,
        scope: CoroutineScope,
        onAuthSuccess: (AuthUser) -> Unit,
        onUnauthenticated: () -> Unit
    ) {
        val firebaseAuth = auth ?: run {
            onUnauthenticated()
            return
        }
        firebaseAuth.currentUser?.toAuthUser()?.let {
            onAuthSuccess(it)
            return
        }
        val activity = context.findActivity() ?: run {
            onUnauthenticated()
            return
        }
        val clientId = resolveWebClientId(context) ?: run {
            onUnauthenticated()
            return
        }
        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val result = firebaseAuth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
                    val signedIn = result.user?.toAuthUser() ?: firebaseAuth.currentUser?.toAuthUser()
                    if (signedIn != null) {
                        _currentUser.value = signedIn
                        onAuthSuccess(signedIn)
                    } else {
                        onUnauthenticated()
                    }
                } else {
                    onUnauthenticated()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    fun signInWithGoogle(
        context: Context,
        scope: CoroutineScope,
        onAuthSuccess: (AuthUser) -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: () -> Unit = {}
    ) {
        val firebaseAuth = auth ?: run {
            onAuthError("Cloud sign-in is unavailable because Firebase isn't configured in this build.")
            return
        }
        val activity = context.findActivity() ?: run {
            onAuthError("Unable to launch Google Sign-In without an Activity context.")
            return
        }
        val clientId = resolveWebClientId(context) ?: run {
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
            return
        }
        val credentialManager = CredentialManager.create(context)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val result = firebaseAuth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
                    val signedIn = result.user?.toAuthUser() ?: firebaseAuth.currentUser?.toAuthUser()
                    if (signedIn != null) {
                        _currentUser.value = signedIn
                        onAuthSuccess(signedIn)
                    } else {
                        onAuthError("Google Sign-In completed without a user profile.")
                    }
                } else {
                    onAuthError("Unexpected credential type.")
                }
            } catch (e: GetCredentialCancellationException) {
                val rawMsg = e.message.orEmpty().trim()
                val isUserCancel = rawMsg.isBlank() ||
                    rawMsg.contains("cancelled by the user", ignoreCase = true) ||
                    rawMsg.contains("canceled by the user", ignoreCase = true) ||
                    rawMsg.contains("cancelled by user", ignoreCase = true) ||
                    rawMsg.contains("canceled by user", ignoreCase = true) ||
                    rawMsg.contains("user cancelled", ignoreCase = true) ||
                    rawMsg.contains("user canceled", ignoreCase = true)
                Log.w("Auth", "Google Sign-In flow cancelled (userCancel=$isUserCancel): type=${e.type}, msg=$rawMsg", e)
                if (isUserCancel) {
                    onAuthCancelled()
                } else {
                    onAuthError("Google Sign-In aborted (${e.javaClass.simpleName}): $rawMsg")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Auth", "Google Sign-In failed: ${e.javaClass.simpleName} ${e.message}", e)
                onAuthError(mapAuthError(e))
            }
        }
    }

    fun signOut(
        context: Context,
        scope: CoroutineScope,
        onBeforeSignOut: suspend () -> Unit = {},
        onSignOutComplete: () -> Unit = {}
    ) {
        val credentialManager = CredentialManager.create(context.applicationContext)
        scope.launch {
            withContext(NonCancellable) {
                try {
                    onBeforeSignOut()
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                } finally {
                    auth?.signOut()
                    _currentUser.value = null
                    onSignOutComplete()
                }
            }
        }
    }

    /**
     * Cancels an incomplete sign-in session before username setup finishes.
     * When [deleteAuthUser] is true (no Firestore `/users/{uid}` doc existed yet),
     * deletes the just-created Firebase Auth account so no orphan record stays on the server.
     */
    suspend fun abandonPendingAccount(
        context: Context,
        deleteAuthUser: Boolean
    ) {
        val credentialManager = CredentialManager.create(context.applicationContext)
        withContext(NonCancellable) {
            if (deleteAuthUser) {
                runCatching { auth?.currentUser?.delete()?.await() }
                    .onFailure { Log.w("Auth", "Could not delete pending Auth user: ${it.message}") }
            }
            runCatching {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }.onFailure {
                Log.w("Auth", "Failed to clear credential state: ${it.message}")
            }
            runCatching { auth?.signOut() }
            _currentUser.value = null
        }
    }

    fun needsRecentLogin(maxAgeMs: Long = 5 * 60_000L): Boolean {
        val lastSignInMs = auth?.currentUser?.metadata?.lastSignInTimestamp ?: return false
        return lastSignInMs > 0L && (System.currentTimeMillis() - lastSignInMs) > maxAgeMs
    }

    suspend fun reauthenticateWithGoogle(context: Context): Result<Unit> {
        val firebaseUser = auth?.currentUser
            ?: return Result.failure(IllegalStateException("Not signed in."))
        val activity = context.findActivity()
            ?: return Result.failure(IllegalStateException("Unable to verify Google account without an Activity context."))
        val clientId = resolveWebClientId(context)
            ?: return Result.failure(IllegalStateException("Google Sign-In configuration missing: default_web_client_id not found."))
        val credentialManager = CredentialManager.create(context)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        return try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                val expectedEmail = firebaseUser.email?.trim().orEmpty()
                val chosenEmail = googleCred.id.trim()
                if (expectedEmail.isNotBlank() && chosenEmail.isNotBlank() &&
                    !expectedEmail.equals(chosenEmail, ignoreCase = true)
                ) {
                    return Result.failure(
                        IllegalStateException(
                            context.getString(R.string.delete_account_reauth_mismatch, expectedEmail)
                        )
                    )
                }
                val token = googleCred.idToken
                firebaseUser.reauthenticate(GoogleAuthProvider.getCredential(token, null)).await()
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Unexpected credential type during verification."))
            }
        } catch (_: GetCredentialCancellationException) {
            Result.failure(IllegalStateException("Account deletion cancelled."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(mapAuthError(e)))
        }
    }

    suspend fun deleteCurrentUser(context: Context): Result<Unit> {
        val firebaseAuth = auth
            ?: return Result.failure(IllegalStateException("Firebase isn't configured in this build."))
        val user = firebaseAuth.currentUser
            ?: return Result.failure(IllegalStateException("Not signed in."))
        val credentialManager = CredentialManager.create(context.applicationContext)
        return try {
            try {
                user.delete().await()
            } catch (_: FirebaseAuthRecentLoginRequiredException) {
                val reauth = reauthenticateWithGoogle(context)
                if (reauth.isFailure) return reauth
                user.delete().await()
            }
            withContext(NonCancellable) {
                runCatching {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                }
                runCatching { firebaseAuth.signOut() }
                _currentUser.value = null
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(mapAuthError(e)))
        }
    }

    fun release() {
        auth?.removeAuthStateListener(authStateListener)
    }

    private fun resolveWebClientId(context: Context): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId == 0) return null
        return runCatching { context.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    internal fun mapAuthError(error: Exception): String {
        val msg = error.message.orEmpty()
        return when {
            error is NoCredentialException ->
                "No Google account available on this device. Add a Google account in device Settings and try again."
            error is GetCredentialProviderConfigurationException ->
                "Google Play Services is missing or outdated. Update Google Play Services to sign in."
            error is FirebaseNetworkException || error is UnknownHostException || error is IOException ||
                msg.contains("network", ignoreCase = true) ->
                "You appear to be offline. Check your internet connection and try again."
            msg.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                msg.contains("ApiException: 10", ignoreCase = true) ||
                msg.contains("status code: 10", ignoreCase = true) ||
                msg.contains("28444", ignoreCase = true) ||
                msg.contains("SHA-1", ignoreCase = true) ||
                msg.contains("reauth failed", ignoreCase = true) ->
                "Google Sign-In setup mismatch (DEVELOPER_ERROR). Verify SHA-1/SHA-256 fingerprints and Google Sign-In provider in Firebase Console."
            error is FirebaseAuthInvalidCredentialsException ->
                "Google Sign-In credential was rejected (${error.errorCode}). Please try signing in again."
            error is FirebaseAuthException ->
                "${error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Sign in failed."} [${error.errorCode}]"
            error is GetCredentialException ->
                "${error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Sign in failed."} [${error.javaClass.simpleName}: ${error.type}]"
            else -> error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Sign in failed. [${error.javaClass.simpleName}]"
        }
    }

    private fun FirebaseUser.toAuthUser(): AuthUser = AuthUser(
        uid = uid,
        email = email.orEmpty(),
        displayName = displayName.orEmpty(),
        photoUrl = photoUrl?.toString().orEmpty()
    )
}
