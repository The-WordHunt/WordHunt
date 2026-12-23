package com.example.ui

import com.example.domain.engine.CloudUserSnapshot

sealed interface CloudSyncUiState {
    data object SignedOut : CloudSyncUiState
    data class Syncing(val message: String = "Syncing progress...") : CloudSyncUiState
    data class Synced(
        val username: String = "",
        val lastSyncedMs: Long = 0L,
        val restoredFromCloud: Boolean = false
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
