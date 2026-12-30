package com.example

import com.example.ui.CloudSyncUiState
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
}
