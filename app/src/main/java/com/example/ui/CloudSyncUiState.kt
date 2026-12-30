package com.example.ui

import com.example.domain.engine.CloudUserSnapshot
import com.example.domain.model.AvatarCatalog

sealed interface CloudSyncUiState {
    data object SignedOut : CloudSyncUiState
    data class Syncing(
        val message: String = "Syncing progress...",
        val isAccountVerified: Boolean = false,
        val username: String = ""
    ) : CloudSyncUiState
    data class NeedsUsernameSetup(
        val email: String = "",
        val displayName: String = "",
        val isNewCloudAccount: Boolean = true,
        val pendingMergedSnapshot: CloudUserSnapshot? = null
    ) : CloudSyncUiState
    data class Synced(
        val username: String = "",
        val lastSyncedMs: Long = 0L,
        val restoredFromCloud: Boolean = false,
        val displayName: String = "",
        val avatarId: String = AvatarCatalog.DEFAULT_ID,
        val rankTier: String = AvatarCatalog.DEFAULT_RANK_TIER,
        val needsUsernameSetup: Boolean = false
    ) : CloudSyncUiState
    data class Conflict(
        val summary: String,
        val localSnapshot: CloudUserSnapshot,
        val cloudSnapshot: CloudUserSnapshot,
        val mergedBase: CloudUserSnapshot
    ) : CloudSyncUiState
    data class Error(
        val message: String,
        val username: String = ""
    ) : CloudSyncUiState
}

/**
 * Returns true only when Firebase Auth has a user AND the cloud account check has confirmed
 * a profile with a username (or a conflict/verified error state). Prevents blinking the
 * signed-in profile card before redirecting a new Google account to username setup.
 */
fun shouldShowSignedInProfile(
    hasAuthUser: Boolean,
    cloudSyncState: CloudSyncUiState
): Boolean {
    if (!hasAuthUser) return false
    return when (cloudSyncState) {
        is CloudSyncUiState.Synced ->
            !cloudSyncState.needsUsernameSetup && cloudSyncState.username.isNotBlank()
        is CloudSyncUiState.Syncing ->
            cloudSyncState.isAccountVerified && cloudSyncState.username.isNotBlank()
        is CloudSyncUiState.Conflict -> true
        is CloudSyncUiState.Error -> cloudSyncState.username.isNotBlank()
        is CloudSyncUiState.NeedsUsernameSetup,
        CloudSyncUiState.SignedOut -> false
    }
}

/**
 * Allows an already-linked account on this device to keep showing its cached profile card
 * while the cold-start cloud check runs in the background, without ever flashing a profile
 * card for a brand-new or different Google account before username setup.
 */
fun canReuseCachedProfileDuringSync(
    currentUid: String,
    lastSyncedUid: String,
    cachedUsername: String,
    isSessionVerified: Boolean
): Boolean {
    if (currentUid.isBlank() || cachedUsername.isBlank()) return false
    return lastSyncedUid == currentUid || isSessionVerified
}

