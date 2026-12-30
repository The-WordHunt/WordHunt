package com.example

import com.example.ui.CloudSyncUiState
import com.example.ui.canReuseCachedProfileDuringSync
import com.example.ui.shouldShowSignedInProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileAuthGateTest {

    @Test
    fun hidesProfileDuringNewAccountSignInAndUsernameSetup() {
        assertFalse(shouldShowSignedInProfile(false, CloudSyncUiState.SignedOut))
        assertFalse(shouldShowSignedInProfile(true, CloudSyncUiState.SignedOut))
        assertFalse(
            shouldShowSignedInProfile(
                hasAuthUser = true,
                cloudSyncState = CloudSyncUiState.Syncing(
                    message = "Checking account...",
                    isAccountVerified = false,
                    username = ""
                )
            )
        )
        assertFalse(
            shouldShowSignedInProfile(
                hasAuthUser = true,
                cloudSyncState = CloudSyncUiState.NeedsUsernameSetup(
                    email = "new@example.com",
                    displayName = "New User",
                    isNewCloudAccount = true
                )
            )
        )
        assertFalse(
            shouldShowSignedInProfile(
                hasAuthUser = true,
                cloudSyncState = CloudSyncUiState.Synced(
                    username = "",
                    needsUsernameSetup = true
                )
            )
        )
        assertFalse(
            shouldShowSignedInProfile(
                hasAuthUser = true,
                cloudSyncState = CloudSyncUiState.Error(
                    message = "Failed to fetch",
                    username = ""
                )
            )
        )
    }

    @Test
    fun showsProfileForVerifiedAccountsDuringSyncErrorAndConflict() {
        assertTrue(
            shouldShowSignedInProfile(
                hasAuthUser = true,
                cloudSyncState = CloudSyncUiState.Synced(
                    username = "wordhunter",
                    needsUsernameSetup = false
                )
            )
        )
        assertTrue(
            shouldShowSignedInProfile(
                hasAuthUser = true,
                cloudSyncState = CloudSyncUiState.Syncing(
                    message = "Syncing progress...",
                    isAccountVerified = true,
                    username = "wordhunter"
                )
            )
        )
        assertTrue(
            shouldShowSignedInProfile(
                hasAuthUser = true,
                cloudSyncState = CloudSyncUiState.Error(
                    message = "Offline — changes saved locally.",
                    username = "wordhunter"
                )
            )
        )
        assertFalse(
            shouldShowSignedInProfile(
                hasAuthUser = true,
                cloudSyncState = CloudSyncUiState.Syncing(
                    message = "Syncing progress...",
                    isAccountVerified = true,
                    username = ""
                )
            )
        )
    }

    @Test
    fun reusesCachedProfileOnlyForMatchingUidWithUsername() {
        // Cold start for the same returning user: keep profile visible while verifying in background.
        assertTrue(
            canReuseCachedProfileDuringSync(
                currentUid = "uid_alpha",
                lastSyncedUid = "uid_alpha",
                cachedUsername = "wordhunter",
                isSessionVerified = false
            )
        )
        // Switching to a different Google account: never flash the previous user's profile card.
        assertFalse(
            canReuseCachedProfileDuringSync(
                currentUid = "uid_beta",
                lastSyncedUid = "uid_alpha",
                cachedUsername = "wordhunter",
                isSessionVerified = false
            )
        )
        // Fresh/unlinked account or blank cached handle: stay gated.
        assertFalse(
            canReuseCachedProfileDuringSync(
                currentUid = "uid_alpha",
                lastSyncedUid = "",
                cachedUsername = "wordhunter",
                isSessionVerified = false
            )
        )
        assertFalse(
            canReuseCachedProfileDuringSync(
                currentUid = "uid_alpha",
                lastSyncedUid = "uid_alpha",
                cachedUsername = "",
                isSessionVerified = true
            )
        )
        // Verified session stays visible even if lastSyncedUid isn't populated yet in memory.
        assertTrue(
            canReuseCachedProfileDuringSync(
                currentUid = "uid_alpha",
                lastSyncedUid = "",
                cachedUsername = "wordhunter",
                isSessionVerified = true
            )
        )
    }
}
