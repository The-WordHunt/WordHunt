package com.example.data.remote.firebase

import com.example.domain.engine.MultiplayerPassageSpec
import com.example.domain.engine.MultiplayerScoreBreakdown
import com.example.domain.engine.MultiplayerSourceType
import com.example.domain.engine.MultiplayerTeamSummary
import com.example.domain.engine.TvTPayoutBreakdown
import com.example.domain.model.MultiplayerSpec

enum class MultiplayerRoomStatus(val wireName: String) {
    LOBBY("LOBBY"),
    LOADING("LOADING"),
    COUNTDOWN("COUNTDOWN"),
    IN_PROGRESS("IN_PROGRESS"),
    COMPLETED("COMPLETED"),
    CANCELLED("CANCELLED");

    companion object {
        fun fromWireName(raw: String?): MultiplayerRoomStatus =
            entries.firstOrNull { it.wireName.equals(raw?.trim(), ignoreCase = true) } ?: LOBBY
    }
}

data class MultiplayerPackOption(
    val sourceType: MultiplayerSourceType,
    val packId: String,
    val title: String,
    val subtitle: String
)

object MultiplayerPackCatalog {
    val options: List<MultiplayerPackOption> = listOf(
        MultiplayerPackOption(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_science",
            title = "Science & Physics",
            subtitle = "Curated topic pack (2k–30k)"
        ),
        MultiplayerPackOption(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_history",
            title = "History & World",
            subtitle = "Civilizations & events"
        ),
        MultiplayerPackOption(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_literature",
            title = "Classic Literature",
            subtitle = "Public-domain prose"
        ),
        MultiplayerPackOption(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_nature",
            title = "Nature & Biology",
            subtitle = "Ecosystems & life science"
        ),
        MultiplayerPackOption(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_technology",
            title = "Technology & AI",
            subtitle = "Computing & engineering"
        ),
        MultiplayerPackOption(
            sourceType = MultiplayerSourceType.NEWS_PACK,
            packId = "daily_edition",
            title = "Daily Edition News",
            subtitle = "Fresh global dispatches"
        ),
        MultiplayerPackOption(
            sourceType = MultiplayerSourceType.LEVEL_BATCH,
            packId = "levels_batch_001",
            title = "Campaign Folio 1",
            subtitle = "Levels 1–100 offline pack"
        )
    )

    val defaultOption: MultiplayerPackOption = options.first()
}

data class MultiplayerRoomConfig(
    val mode: String = MultiplayerConstants.MODE_PVP_1V1,
    val stakeCoins: Int = MultiplayerSpec.PVP_1V1_STAKE_COINS,
    val targetWordCount: Int = MultiplayerSpec.DEFAULT_WORDS,
    val difficultyLevel: Int = 4,
    val displayMode: String = "MIXED",
    val selectedPack: MultiplayerPackOption = MultiplayerPackCatalog.defaultOption
) {
    val isTvT: Boolean
        get() = mode == MultiplayerConstants.MODE_TVT_2V2
}

data class MultiplayerRoomDoc(
    val roomId: String,
    val roomCode: String,
    val hostUid: String,
    val mode: String,
    val status: MultiplayerRoomStatus,
    val stakeCoins: Int,
    val rakePercent: Int,
    val memberUids: List<String>,
    val invitedUids: List<String>,
    val teamA: List<String>,
    val teamB: List<String>,
    val passage: MultiplayerPassageSpec? = null,
    val passageHash: String = "",
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val winnerTeam: String? = null,
    val settledAtMs: Long = 0L
) {
    val isTvT: Boolean
        get() = mode == MultiplayerConstants.MODE_TVT_2V2

    val requiredPlayers: Int
        get() = if (isTvT) 4 else 2

    val isFullForPvP: Boolean
        get() = memberUids.size >= 2

    val isFullForMode: Boolean
        get() = if (isTvT) {
            memberUids.size == 4 && teamA.size == 2 && teamB.size == 2
        } else {
            memberUids.size >= 2
        }

    fun teamOf(uid: String): String = when {
        uid in teamA -> "A"
        uid in teamB -> "B"
        else -> "A"
    }
}

data class MultiplayerPlayerDoc(
    val uid: String,
    val memberUids: List<String>,
    val username: String,
    val displayName: String,
    val team: String,
    val ready: Boolean,
    val passageHashVerified: Boolean,
    val foundCount: Int,
    val totalWords: Int,
    val score: Int,
    val accuracyPct: Int,
    val hintsUsed: Int,
    val elapsedSeconds: Int,
    val finished: Boolean,
    val finishedAtMs: Long = 0L,
    val lastHeartbeatMs: Long = 0L,
    val disconnected: Boolean = false,
    val forfeited: Boolean = false,
    val stakeLocked: Boolean = false,
    val stakeSettled: Boolean = false
)

data class MultiplayerInviteDoc(
    val inviteId: String,
    val roomId: String,
    val fromUid: String,
    val fromUsername: String,
    val toUid: String,
    val toUsername: String,
    val mode: String,
    val targetWordCount: Int,
    val difficultyLevel: Int,
    val stakeCoins: Int,
    val teamSlot: String,
    val status: String,
    val expiresAtMs: Long
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs >= expiresAtMs
}

data class MultiplayerLiveHudState(
    val roomId: String,
    val roomCode: String,
    val targetWordCount: Int,
    val difficultyLevel: Int,
    val myScore: Int,
    val myFound: Int,
    val myTotal: Int,
    val opponentName: String,
    val opponentScore: Int,
    val opponentFound: Int,
    val opponentTotal: Int,
    val opponentReconnecting: Boolean,
    val opponentForfeited: Boolean,
    val opponentFinished: Boolean,
    val remainingSeconds: Int,
    val isTvT: Boolean = false,
    val stakeCoins: Int = 0,
    val myTeam: String = "A",
    val teamAScore: Int = 0,
    val teamBScore: Int = 0,
    val teammateStatus: String = "",
    val teammateReconnecting: Boolean = false
)

data class MultiplayerPlayerResultCard(
    val uid: String,
    val displayName: String,
    val username: String,
    val isMe: Boolean,
    val team: String = "A",
    val foundWords: Int,
    val totalWords: Int,
    val accuracyPct: Int,
    val hintsUsed: Int,
    val elapsedSeconds: Int,
    val forfeited: Boolean,
    val breakdown: MultiplayerScoreBreakdown
)

data class MultiplayerMatchResultSummary(
    val roomId: String,
    val roomCode: String,
    val targetWordCount: Int,
    val difficultyLevel: Int,
    val winnerLabel: String,
    val iWon: Boolean,
    val isDraw: Boolean,
    val tieBreakReason: String,
    val me: MultiplayerPlayerResultCard,
    val opponent: MultiplayerPlayerResultCard?,
    val winnerCoinsAwarded: Int,
    val waitingForOpponent: Boolean,
    val dailyRewardsRemaining: Int,
    val isTvT: Boolean = false,
    val stakeCoins: Int = 0,
    val rakePercent: Int = 0,
    val netCoinDelta: Int = 0,
    val tvtPayout: TvTPayoutBreakdown? = null,
    val teamASummary: MultiplayerTeamSummary? = null,
    val teamBSummary: MultiplayerTeamSummary? = null,
    val teamAPlayers: List<MultiplayerPlayerResultCard> = emptyList(),
    val teamBPlayers: List<MultiplayerPlayerResultCard> = emptyList()
)

object MultiplayerConstants {
    const val MODE_PVP_1V1 = "PVP_1V1"
    const val MODE_TVT_2V2 = "TVT_2V2"
    const val HEARTBEAT_INTERVAL_MS = 10_000L
    const val RECONNECT_BANNER_THRESHOLD_MS = 25_000L
    const val RECONNECT_FORFEIT_THRESHOLD_MS = MultiplayerSpec.RECONNECT_GRACE_MS
    private val ROOM_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray()

    fun generateRoomCode(seedRandom: kotlin.random.Random = kotlin.random.Random): String =
        buildString(6) {
            repeat(6) {
                append(ROOM_CODE_ALPHABET[seedRandom.nextInt(ROOM_CODE_ALPHABET.size)])
            }
        }
}
