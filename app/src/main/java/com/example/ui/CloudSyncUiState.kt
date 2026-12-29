package com.example.ui

import com.example.domain.engine.CloudUserSnapshot
import com.example.domain.model.AvatarCatalog

sealed interface CloudSyncUiState {
    data object SignedOut : CloudSyncUiState
    data class Syncing(val message: String = "Syncing progress...") : CloudSyncUiState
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
