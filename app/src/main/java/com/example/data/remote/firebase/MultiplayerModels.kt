package com.example.data.remote.firebase

import com.example.domain.engine.HuntTopicsCatalog
import com.example.domain.engine.MultiplayerPassageSpec
import com.example.domain.engine.MultiplayerScoreBreakdown
import com.example.domain.engine.MultiplayerScoring
import com.example.domain.engine.MultiplayerSourceType
import com.example.domain.engine.MultiplayerTeamSummary
import com.example.domain.engine.TvTPayoutBreakdown
import com.example.domain.engine.VsRoundOutcome
import com.example.domain.engine.VsRoundTeamLock
import com.example.domain.engine.VsTeam
import com.example.domain.model.AvatarCatalog
import com.example.domain.model.MultiplayerSpec
import com.example.domain.model.VsModeConstants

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
    val subtitle: String,
    val category: String = "Featured",
    val colorSlot: Int = 0
)

object MultiplayerPackCatalog {
    /** Exact same 50 curated topics as the Hunt tab (`surprise_mix` + 49 topic packs). */
    val options: List<MultiplayerPackOption> = HuntTopicsCatalog.all.map { topic ->
        MultiplayerPackOption(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = topic.id,
            title = topic.title,
            subtitle = topic.subtitle,
            category = topic.category,
            colorSlot = topic.colorSlot
        )
    }

    val categories: List<String> = options.map { it.category }.distinct()

    private val legacyFallback: Map<String, MultiplayerPackOption> = mapOf(
        "topic_science" to MultiplayerPackOption(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_science",
            title = "Science & Physics",
            subtitle = "Curated topic pack"
        ),
        "topic_history" to MultiplayerPackOption(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_history",
            title = "History & World",
            subtitle = "Civilizations & events"
        ),
        "topic_literature" to MultiplayerPackOption(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_literature",
            title = "Classic Literature",
            subtitle = "Public-domain prose"
        ),
        "topic_nature" to MultiplayerPackOption(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_nature",
            title = "Nature & Biology",
            subtitle = "Ecosystems & life science"
        ),
        "topic_technology" to MultiplayerPackOption(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_technology",
            title = "Technology & AI",
            subtitle = "Computing & engineering"
        ),
        "daily_edition" to MultiplayerPackOption(
            sourceType = MultiplayerSourceType.NEWS_PACK,
            packId = "daily_edition",
            title = "Daily Edition News",
            subtitle = "Fresh global dispatches"
        ),
        "levels_0001_0100" to MultiplayerPackOption(
            sourceType = MultiplayerSourceType.LEVEL_BATCH,
            packId = "levels_0001_0100",
            title = "Campaign Folio 1",
            subtitle = "Levels 1–100 pack"
        )
    )

    val defaultOption: MultiplayerPackOption = options.first()

    fun findById(packId: String?): MultiplayerPackOption? {
        val clean = packId?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return options.firstOrNull { it.packId.equals(clean, ignoreCase = true) }
            ?: legacyFallback[clean.lowercase()]
    }
}

data class MultiplayerRoomConfig(
    val mode: String = MultiplayerConstants.MODE_PVP_1V1,
    val difficultyLevel: Int = 4,
    val topicId: String = VsModeConstants.DEFAULT_TOPIC_ID,
    val wordCount: Int = VsModeConstants.DEFAULT_CUSTOM_WORDS,
    val clueCount: Int = VsModeConstants.DEFAULT_CUSTOM_CLUES,
    val clueTypes: List<String> = listOf("MIXED"),
    val displayMode: String = "MIXED",
    val selectedPack: MultiplayerPackOption = MultiplayerPackCatalog.defaultOption,
    @Deprecated("Legacy pre-sticky-buzzer stake field; removed in Steps 6–7.")
    val stakeCoins: Int = 0,
    @Deprecated("Legacy pre-sticky-buzzer word count field; removed in Steps 6–7.")
    val targetWordCount: Int = MultiplayerSpec.DEFAULT_WORDS
) {
    val isTvT: Boolean
        get() = mode == MultiplayerConstants.MODE_TVT_2V2
}

/**
 * Clean `(default)` Firestore room document matching `rooms/{roomId}` 1:1.
 * Single unified model powers both `PVP_1V1` and `TVT_2V2` via `teamA` / `teamB`.
 */
data class MultiplayerRoomDoc(
    val roomId: String,
    val roomCode: String,
    val hostUid: String,
    val mode: String,
    val status: MultiplayerRoomStatus,
    val difficultyLevel: Int = 4,
    val topicId: String = VsModeConstants.DEFAULT_TOPIC_ID,
    val wordCount: Int = VsModeConstants.DEFAULT_CUSTOM_WORDS,
    val clueCount: Int = VsModeConstants.DEFAULT_CUSTOM_CLUES,
    val clueTypes: List<String> = listOf("MIXED"),
    val memberUids: List<String>,
    val invitedUids: List<String>,
    val teamA: List<String>,
    val teamB: List<String>,
    val passage: MultiplayerPassageSpec? = null,
    val passageHash: String = "",
    val totalRounds: Int = 0,
    val currentRoundIndex: Int = 0,
    val roundStartedAtMs: Long = 0L,
    val roundGraceEndsAtMs: Long = 0L,
    val roundFirstTeam: String? = null,
    val teamAPoints: Int = 0,
    val teamBPoints: Int = 0,
    val rounds: List<MultiplayerRoundDoc> = emptyList(),
    val winnerTeam: String? = null,
    val startsAtMs: Long = 0L,
    val endedAtMs: Long = 0L,
    // Legacy compatibility fields (defaulted, not written to Firestore) until Steps 6–7 migrate UI
    @Deprecated("Legacy pre-sticky-buzzer field; removed in Steps 6–7.")
    val stakeCoins: Int = 0,
    @Deprecated("Legacy pre-sticky-buzzer field; removed in Steps 6–7.")
    val rakePercent: Int = 0,
    @Deprecated("Use endedAtMs; removed in Steps 6–7.")
    val endsAtMs: Long = endedAtMs,
    @Deprecated("Legacy pre-sticky-buzzer field; removed in Steps 6–7.")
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

/**
 * Clean `(default)` Firestore player document matching `rooms/{roomId}/players/{uid}` 1:1.
 */
data class MultiplayerPlayerDoc(
    val uid: String,
    val memberUids: List<String>,
    val username: String,
    val displayName: String,
    val avatarId: String = AvatarCatalog.DEFAULT_ID,
    val team: String,
    val ready: Boolean,
    val passageHashVerified: Boolean,
    val totalPoints: Int = 0,
    val roundsWon: Int = 0,
    val totalFound: Int = 0,
    val totalMistakes: Int = 0,
    val hintsUsed: Int = 0,
    val clueHelpersUsed: Int = 0,
    val lastHeartbeatMs: Long = 0L,
    val disconnected: Boolean = false,
    val forfeited: Boolean = false,
    // Legacy compatibility aliases (read from totalFound/totalPoints when unset) until Steps 6–7 migrate UI
    @Deprecated("Use totalFound; removed in Steps 6–7.")
    val foundCount: Int = totalFound,
    @Deprecated("Use room.totalRounds; removed in Steps 6–7.")
    val totalWords: Int = 0,
    @Deprecated("Use totalPoints; removed in Steps 6–7.")
    val score: Int = totalPoints,
    @Deprecated("Computed per-round in sticky buzzer mode; removed in Steps 6–7.")
    val accuracyPct: Int = 100,
    @Deprecated("Computed per-round in sticky buzzer mode; removed in Steps 6–7.")
    val elapsedSeconds: Int = 0,
    @Deprecated("Room status controls completion; removed in Steps 6–7.")
    val finished: Boolean = false,
    @Deprecated("Use room.endedAtMs; removed in Steps 6–7.")
    val finishedAtMs: Long = 0L,
    @Deprecated("Stakes removed in sticky buzzer mode; removed in Steps 6–7.")
    val stakeLocked: Boolean = false,
    @Deprecated("Stakes removed in sticky buzzer mode; removed in Steps 6–7.")
    val stakeSettled: Boolean = false
)

/**
 * Clean `(default)` Firestore sticky single-clue round document matching
 * `rooms/{roomId}/rounds/{roundIndex}` 1:1. Written max 1× per team via transaction.
 */
data class MultiplayerRoundDoc(
    val roundIndex: Int,
    val memberUids: List<String>,
    val teamALocked: Boolean = false,
    val teamAFinderUid: String? = null,
    val teamAPoints: Int = 0,
    val teamAWrongTaps: Int = 0,
    val teamAAssistsUsed: Int = 0,
    val teamAElapsedMs: Long = 0L,
    val teamAClaimedAtMs: Long? = null,
    val teamBLocked: Boolean = false,
    val teamBFinderUid: String? = null,
    val teamBPoints: Int = 0,
    val teamBWrongTaps: Int = 0,
    val teamBAssistsUsed: Int = 0,
    val teamBElapsedMs: Long = 0L,
    val teamBClaimedAtMs: Long? = null,
    val graceSecondsGranted: Int = 0,
    val rivalTeamWithGrace: String? = null,
    val closed: Boolean = false
) {
    fun toRoundOutcome(difficultyLevel: Int): VsRoundOutcome {
        val lockA = if (teamALocked && !teamAFinderUid.isNullOrBlank()) {
            VsRoundTeamLock(
                team = VsTeam.A,
                finderUid = teamAFinderUid,
                locked = true,
                wrongTaps = teamAWrongTaps,
                assistsUsed = teamAAssistsUsed,
                elapsedMs = teamAElapsedMs,
                claimedAtMs = teamAClaimedAtMs ?: 0L,
                isFirstFinder = rivalTeamWithGrace == "B",
                points = teamAPoints
            )
        } else {
            null
        }
        val lockB = if (teamBLocked && !teamBFinderUid.isNullOrBlank()) {
            VsRoundTeamLock(
                team = VsTeam.B,
                finderUid = teamBFinderUid,
                locked = true,
                wrongTaps = teamBWrongTaps,
                assistsUsed = teamBAssistsUsed,
                elapsedMs = teamBElapsedMs,
                claimedAtMs = teamBClaimedAtMs ?: 0L,
                isFirstFinder = rivalTeamWithGrace == "A",
                points = teamBPoints
            )
        } else {
            null
        }
        return MultiplayerScoring.resolveRoundOutcome(
            roundIndex = roundIndex,
            difficultyLevel = difficultyLevel,
            teamALock = lockA,
            teamBLock = lockB
        ).copy(
            graceSecondsGranted = graceSecondsGranted,
            closed = closed
        )
    }

    /**
     * Compact 18-key map embedded directly inside `rooms/{roomId}.rounds["{roundIndex}"]`.
     * Omits duplicated `memberUids` because the parent room doc already holds it.
     */
    fun toCompactMap(): Map<String, Any?> = mapOf(
        "roundIndex" to roundIndex,
        "teamALocked" to teamALocked,
        "teamAFinderUid" to teamAFinderUid,
        "teamAPoints" to teamAPoints,
        "teamAWrongTaps" to teamAWrongTaps,
        "teamAAssistsUsed" to teamAAssistsUsed,
        "teamAElapsedMs" to teamAElapsedMs,
        "teamAClaimedAtMs" to teamAClaimedAtMs,
        "teamBLocked" to teamBLocked,
        "teamBFinderUid" to teamBFinderUid,
        "teamBPoints" to teamBPoints,
        "teamBWrongTaps" to teamBWrongTaps,
        "teamBAssistsUsed" to teamBAssistsUsed,
        "teamBElapsedMs" to teamBElapsedMs,
        "teamBClaimedAtMs" to teamBClaimedAtMs,
        "graceSecondsGranted" to graceSecondsGranted,
        "rivalTeamWithGrace" to rivalTeamWithGrace,
        "closed" to closed
    )

    companion object {
        fun fromCompactMap(
            map: Map<*, *>,
            fallbackRoundIndex: Int,
            memberUids: List<String>
        ): MultiplayerRoundDoc = MultiplayerRoundDoc(
            roundIndex = (map["roundIndex"] as? Number)?.toInt() ?: fallbackRoundIndex,
            memberUids = memberUids,
            teamALocked = (map["teamALocked"] as? Boolean) ?: false,
            teamAFinderUid = map["teamAFinderUid"] as? String,
            teamAPoints = (map["teamAPoints"] as? Number)?.toInt() ?: 0,
            teamAWrongTaps = (map["teamAWrongTaps"] as? Number)?.toInt() ?: 0,
            teamAAssistsUsed = (map["teamAAssistsUsed"] as? Number)?.toInt() ?: 0,
            teamAElapsedMs = (map["teamAElapsedMs"] as? Number)?.toLong() ?: 0L,
            teamAClaimedAtMs = (map["teamAClaimedAtMs"] as? Number)?.toLong(),
            teamBLocked = (map["teamBLocked"] as? Boolean) ?: false,
            teamBFinderUid = map["teamBFinderUid"] as? String,
            teamBPoints = (map["teamBPoints"] as? Number)?.toInt() ?: 0,
            teamBWrongTaps = (map["teamBWrongTaps"] as? Number)?.toInt() ?: 0,
            teamBAssistsUsed = (map["teamBAssistsUsed"] as? Number)?.toInt() ?: 0,
            teamBElapsedMs = (map["teamBElapsedMs"] as? Number)?.toLong() ?: 0L,
            teamBClaimedAtMs = (map["teamBClaimedAtMs"] as? Number)?.toLong(),
            graceSecondsGranted = (map["graceSecondsGranted"] as? Number)?.toInt() ?: 0,
            rivalTeamWithGrace = map["rivalTeamWithGrace"] as? String,
            closed = (map["closed"] as? Boolean) ?: false
        )
    }
}

data class RoundClaimResult(
    val roundIndex: Int,
    val claimed: Boolean,
    val alreadyLocked: Boolean = false,
    val roundAlreadyClosed: Boolean = false,
    val isFirstFinder: Boolean = false,
    val pointsAwarded: Int = 0,
    val graceSecondsGranted: Int = 0,
    val graceEndsAtMs: Long = 0L,
    val roundClosed: Boolean = false,
    val matchCompleted: Boolean = false,
    val nextRoundIndex: Int = roundIndex
)

/**
 * Clean `(default)` Firestore invite document matching `invites/{inviteId}` 1:1.
 */
data class MultiplayerInviteDoc(
    val inviteId: String,
    val roomId: String,
    val fromUid: String,
    val fromUsername: String,
    val fromAvatarId: String = AvatarCatalog.DEFAULT_ID,
    val toUid: String,
    val toUsername: String,
    val mode: String,
    val difficultyLevel: Int,
    val topicId: String = VsModeConstants.DEFAULT_TOPIC_ID,
    val wordCount: Int = VsModeConstants.DEFAULT_CUSTOM_WORDS,
    val clueCount: Int = VsModeConstants.DEFAULT_CUSTOM_CLUES,
    val clueTypes: List<String> = listOf("MIXED"),
    val teamSlot: String,
    val status: String,
    val expiresAtMs: Long,
    // Legacy compatibility fields (defaulted, not written to Firestore) until Steps 6–7 migrate UI
    @Deprecated("Legacy pre-sticky-buzzer field; removed in Steps 6–7.")
    val targetWordCount: Int = MultiplayerSpec.DEFAULT_WORDS,
    @Deprecated("Legacy pre-sticky-buzzer field; removed in Steps 6–7.")
    val stakeCoins: Int = 0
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
    val teammateReconnecting: Boolean = false,
    // Sticky single-clue live state (wired in Step 6)
    val currentRoundIndex: Int = 0,
    val totalRounds: Int = 0,
    val elapsedMatchSeconds: Int = 0,
    val graceSecondsRemaining: Int = 0,
    val graceForMyTeam: Boolean = false,
    val roundFirstTeam: String? = null
)

data class MultiplayerPlayerResultCard(
    val uid: String,
    val displayName: String,
    val username: String,
    val avatarId: String = AvatarCatalog.DEFAULT_ID,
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
    val winnerDiamondsAwarded: Int = 0,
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
    val teamBPlayers: List<MultiplayerPlayerResultCard> = emptyList(),
    val roundBreakdown: List<MultiplayerRoundDoc> = emptyList()
)

object MultiplayerConstants {
    const val MODE_PVP_1V1 = "PVP_1V1"
    const val MODE_TVT_2V2 = "TVT_2V2"
    const val HEARTBEAT_INTERVAL_MS = VsModeConstants.IDLE_HEARTBEAT_INTERVAL_MS
    const val RECONNECT_BANNER_THRESHOLD_MS = 45_000L
    const val RECONNECT_FORFEIT_THRESHOLD_MS = VsModeConstants.RECONNECT_GRACE_MS
    private val ROOM_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray()

    fun generateRoomCode(seedRandom: kotlin.random.Random = kotlin.random.Random): String =
        buildString(6) {
            repeat(6) {
                append(ROOM_CODE_ALPHABET[seedRandom.nextInt(ROOM_CODE_ALPHABET.size)])
            }
        }

    /**
     * Pure-Kotlin state transition helper for `rooms/{roomId}/rounds/{roundIndex}` transactions.
     * Guarantees write-once-per-team, deterministic `firstTeam`, capped grace time (`0..15s`),
     * and exact preservation of the previously locked team's fields (`firestore.rules` parity).
     */
    fun computeRoundClaimTransition(
        existing: MultiplayerRoundDoc?,
        roundIndex: Int,
        memberUids: List<String>,
        difficultyLevel: Int,
        team: VsTeam,
        finderUid: String,
        wrongTaps: Int,
        assistsUsed: Int,
        extraPaidAssistsUsed: Int,
        elapsedMs: Long,
        nowMs: Long
    ): Pair<MultiplayerRoundDoc, RoundClaimResult> {
        val safeRound = roundIndex.coerceIn(0, VsModeConstants.MAX_TOTAL_ROUNDS - 1)
        val base = existing ?: MultiplayerRoundDoc(roundIndex = safeRound, memberUids = memberUids)
        val safeWrong = wrongTaps.coerceIn(0, 500)
        val safeAssists = assistsUsed.coerceIn(0, 100)
        val safeElapsed = elapsedMs.coerceIn(0L, 600_000L)
        val safeNow = nowMs.coerceIn(1L, 9_999_999_999_999L)

        if (base.closed) {
            return base to RoundClaimResult(
                roundIndex = safeRound,
                claimed = false,
                roundAlreadyClosed = true,
                roundClosed = true
            )
        }
        val alreadyTeamLocked = if (team == VsTeam.A) base.teamALocked else base.teamBLocked
        if (alreadyTeamLocked) {
            return base to RoundClaimResult(
                roundIndex = safeRound,
                claimed = false,
                alreadyLocked = true,
                graceSecondsGranted = base.graceSecondsGranted
            )
        }

        val isFirstFinder = !base.teamALocked && !base.teamBLocked
        val breakdown = MultiplayerScoring.calculateRoundScoreBreakdown(
            difficultyLevel = difficultyLevel,
            wrongTaps = safeWrong,
            isFirstFinder = isFirstFinder,
            extraPaidAssistsUsed = extraPaidAssistsUsed
        )
        val points = breakdown.finalPoints.coerceIn(0, VsModeConstants.MAX_ROUND_POINTS)
        val graceSeconds = if (isFirstFinder) {
            MultiplayerScoring.graceSecondsFor(safeWrong).coerceIn(0, VsModeConstants.MAX_GRACE_SECONDS)
        } else {
            base.graceSecondsGranted
        }
        val rivalWithGrace = if (isFirstFinder) team.other().name else base.rivalTeamWithGrace
        val roundClosed = !isFirstFinder
        val graceEndsAtMs = if (isFirstFinder) safeNow + (graceSeconds * 1_000L) else 0L

        val nextDoc = if (team == VsTeam.A) {
            base.copy(
                memberUids = memberUids,
                teamALocked = true,
                teamAFinderUid = finderUid,
                teamAPoints = points,
                teamAWrongTaps = safeWrong,
                teamAAssistsUsed = safeAssists,
                teamAElapsedMs = safeElapsed,
                teamAClaimedAtMs = safeNow,
                graceSecondsGranted = graceSeconds,
                rivalTeamWithGrace = rivalWithGrace,
                closed = roundClosed
            )
        } else {
            base.copy(
                memberUids = memberUids,
                teamBLocked = true,
                teamBFinderUid = finderUid,
                teamBPoints = points,
                teamBWrongTaps = safeWrong,
                teamBAssistsUsed = safeAssists,
                teamBElapsedMs = safeElapsed,
                teamBClaimedAtMs = safeNow,
                graceSecondsGranted = graceSeconds,
                rivalTeamWithGrace = rivalWithGrace,
                closed = roundClosed
            )
        }

        return nextDoc to RoundClaimResult(
            roundIndex = safeRound,
            claimed = true,
            isFirstFinder = isFirstFinder,
            pointsAwarded = points,
            graceSecondsGranted = graceSeconds,
            graceEndsAtMs = graceEndsAtMs,
            roundClosed = roundClosed
        )
    }

    fun winnerTeamFromPoints(teamAPoints: Int, teamBPoints: Int, forfeitedTeam: String? = null): String =
        when {
            forfeitedTeam == "A" -> "B"
            forfeitedTeam == "B" -> "A"
            teamAPoints > teamBPoints -> "A"
            teamBPoints > teamAPoints -> "B"
            else -> "DRAW"
        }
}
