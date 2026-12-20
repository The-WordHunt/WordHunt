package com.example.domain.model

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Progressive rollout stages so Day-1 readers only see Coins & Hints
 * while deeper collectible & competitive economy layers unlock naturally.
 */
enum class EconomyStage(
    val order: Int,
    val label: String,
    val shortSummary: String,
    val unlockRequirement: String
) {
    STARTER(
        order = 0,
        label = "Starter",
        shortSummary = "Coins, Daily Check-In & Hints",
        unlockRequirement = "Unlocked Day 1"
    ),
    COMPETITOR(
        order = 1,
        label = "Competitor",
        shortSummary = "Pure 1v1 ready · 3 core gadgets",
        unlockRequirement = "Clear 5 passages"
    ),
    TACTICIAN(
        order = 2,
        label = "Tactician",
        shortSummary = "Tactical Stakes & Upgrade Shards",
        unlockRequirement = "Clear 15 passages"
    ),
    CHAMPION(
        order = 3,
        label = "Champion",
        shortSummary = "Knockout Cups & Seasonal Vault",
        unlockRequirement = "Clear 25 passages or unlock Batch 2"
    )
}

enum class GadgetCategory(
    val label: String,
    val shortLabel: String
) {
    VISION_CLUE("Vision & Clue", "Vision"),
    TEMPO("Tempo & Risk-Reward", "Tempo"),
    TEAM_SYNERGY("Team Synergy (2v2)", "Team"),
    PRE_MATCH_META("Pre-Match & Meta", "Meta")
}

data class CollectibleGadget(
    val id: String,
    val name: String,
    val category: GadgetCategory,
    val tier: String,
    val draftCostCoins: Int,
    val draftCostDiamonds: Int,
    val maxCharges: Int = EconomyGuardrails.MAX_GADGET_CHARGES,
    val summary: String,
    val unlockStage: EconomyStage = EconomyStage.COMPETITOR
)

data class ChargeApplyResult(
    val newCount: Int,
    val addedCount: Int,
    val overflowCount: Int,
    val recycledCoins: Int,
    val recycledShards: Int
)

data class TicketPieceResult(
    val totalTickets: Int,
    val remainingPieces: Int,
    val ticketsCompleted: Int
)

data class CollectibleDropOutcome(
    val gadgetId: String? = null,
    val gadgetName: String? = null,
    val chargesAdded: Int = 0,
    val overflowRecycled: Int = 0,
    val recycledCoins: Int = 0,
    val recycledShards: Int = 0,
    val shardsAdded: Int = 0,
    val ticketPiecesAdded: Int = 0,
    val ticketsCompleted: Int = 0
) {
    val hasAnyDrop: Boolean
        get() = chargesAdded > 0 ||
            overflowRecycled > 0 ||
            shardsAdded > 0 ||
            ticketPiecesAdded > 0 ||
            ticketsCompleted > 0
}

data class SeasonalEditionInfo(
    val seasonNumber: Int,
    val title: String,
    val durationWeeks: Int,
    val daysRemaining: Int
)

/**
 * Complete 15-item zero-sabotage catalog from discussion.md.
 * Collectible-only in the current build; powers activate in future Multiplayer.
 */
object GadgetCatalog {
    val all: List<CollectibleGadget> = listOf(
        // Category A — Vision & Clue ("Eyes")
        CollectibleGadget(
            id = "radar_pulse",
            name = "Radar Pulse",
            category = GadgetCategory.VISION_CLUE,
            tier = "Common",
            draftCostCoins = 40,
            draftCostDiamonds = 0,
            summary = "Softly highlights a 75–120w zone around the next target word.",
            unlockStage = EconomyStage.COMPETITOR
        ),
        CollectibleGadget(
            id = "focus_ruler",
            name = "Focus Ruler",
            category = GadgetCategory.VISION_CLUE,
            tier = "Common",
            draftCostCoins = 25,
            draftCostDiamonds = 0,
            summary = "Keeps active reading lines crisp and dims distraction for 8–12s.",
            unlockStage = EconomyStage.COMPETITOR
        ),
        CollectibleGadget(
            id = "clue_decoder",
            name = "Clue Decoder",
            category = GadgetCategory.VISION_CLUE,
            tier = "Tactical",
            draftCostCoins = 60,
            draftCostDiamonds = 0,
            summary = "Converts a hard clue into a partial blanked letter pattern.",
            unlockStage = EconomyStage.TACTICIAN
        ),
        CollectibleGadget(
            id = "exact_magnifier",
            name = "Exact Magnifier",
            category = GadgetCategory.VISION_CLUE,
            tier = "Rare",
            draftCostCoins = 0,
            draftCostDiamonds = 1,
            summary = "Reveals the exact single token for one clutch target word.",
            unlockStage = EconomyStage.TACTICIAN
        ),
        // Category B — Tempo & Risk-Reward ("Brain")
        CollectibleGadget(
            id = "flow_surge",
            name = "Flow Surge (2×)",
            category = GadgetCategory.TEMPO,
            tier = "Tactical",
            draftCostCoins = 75,
            draftCostDiamonds = 0,
            summary = "Doubles points for 10–14s; breaks immediately on a mistap.",
            unlockStage = EconomyStage.TACTICIAN
        ),
        CollectibleGadget(
            id = "precision_lock",
            name = "Precision Lock",
            category = GadgetCategory.TEMPO,
            tier = "Common",
            draftCostCoins = 30,
            draftCostDiamonds = 0,
            summary = "Absorbs the next wrong tap with no streak or accuracy break.",
            unlockStage = EconomyStage.COMPETITOR
        ),
        CollectibleGadget(
            id = "clutch_time",
            name = "Clutch Time (+8s)",
            category = GadgetCategory.TEMPO,
            tier = "Rare",
            draftCostCoins = 120,
            draftCostDiamonds = 0,
            summary = "Adds +8s to your personal clock during tight timed finishes.",
            unlockStage = EconomyStage.TACTICIAN
        ),
        CollectibleGadget(
            id = "streak_magnet",
            name = "Streak Magnet",
            category = GadgetCategory.TEMPO,
            tier = "Tactical",
            draftCostCoins = 65,
            draftCostDiamonds = 0,
            summary = "Rewards 2 accurate hits in a row with bonus pace points.",
            unlockStage = EconomyStage.TACTICIAN
        ),
        // Category C — Team Synergy (2v2 launch format)
        CollectibleGadget(
            id = "beacon_ping",
            name = "Beacon Ping",
            category = GadgetCategory.TEAM_SYNERGY,
            tier = "Tactical",
            draftCostCoins = 50,
            draftCostDiamonds = 0,
            summary = "Shares a discovered word zone directly to your 2v2 teammate.",
            unlockStage = EconomyStage.TACTICIAN
        ),
        CollectibleGadget(
            id = "relay_boost",
            name = "Relay Boost",
            category = GadgetCategory.TEAM_SYNERGY,
            tier = "Tactical",
            draftCostCoins = 50,
            draftCostDiamonds = 0,
            summary = "Grants your teammate a 5s 1.5× speed boost on word find.",
            unlockStage = EconomyStage.TACTICIAN
        ),
        CollectibleGadget(
            id = "shared_lock",
            name = "Shared Lock",
            category = GadgetCategory.TEAM_SYNERGY,
            tier = "Tactical",
            draftCostCoins = 55,
            draftCostDiamonds = 0,
            summary = "Squad-wide shield that blocks the next mistap by either player.",
            unlockStage = EconomyStage.TACTICIAN
        ),
        // Category D — Pre-Match & Meta Strategy
        CollectibleGadget(
            id = "topic_pick",
            name = "Topic Pick",
            category = GadgetCategory.PRE_MATCH_META,
            tier = "Tactical",
            draftCostCoins = 80,
            draftCostDiamonds = 0,
            summary = "Prefer a passage category during public matchmaking.",
            unlockStage = EconomyStage.CHAMPION
        ),
        CollectibleGadget(
            id = "topic_veto",
            name = "Topic Veto",
            category = GadgetCategory.PRE_MATCH_META,
            tier = "Tactical",
            draftCostCoins = 80,
            draftCostDiamonds = 0,
            summary = "Ban one weak passage category before the match starts.",
            unlockStage = EconomyStage.CHAMPION
        ),
        CollectibleGadget(
            id = "title_peek",
            name = "Title Peek (5s)",
            category = GadgetCategory.PRE_MATCH_META,
            tier = "Common",
            draftCostCoins = 35,
            draftCostDiamonds = 0,
            summary = "Adds a 5s pre-round preview of passage title and length.",
            unlockStage = EconomyStage.TACTICIAN
        ),
        CollectibleGadget(
            id = "rank_shield",
            name = "Rank Shield",
            category = GadgetCategory.PRE_MATCH_META,
            tier = "Rare",
            draftCostCoins = 0,
            draftCostDiamonds = 1,
            summary = "Protects RP from dropping after one Ranked defeat.",
            unlockStage = EconomyStage.CHAMPION
        )
    )

    val byId: Map<String, CollectibleGadget> = all.associateBy { it.id }

    fun byIdOrNull(id: String): CollectibleGadget? = byId[id]
}

/**
 * Approved economy guardrails and pure-math contract helpers
 * covering all 6 framework improvements.
 */
object EconomyGuardrails {
    // 1. Charge hoarding cap & auto-recycle
    const val MAX_GADGET_CHARGES = 10
    const val OVERFLOW_RECYCLE_COINS = 25
    const val OVERFLOW_RECYCLE_SHARDS = 1

    // 2. Loss-aversion safeguard (close-loss effort rebate)
    const val CLOSE_LOSS_ACCURACY_THRESHOLD = 90
    const val CLOSE_LOSS_REBATE_PERCENT = 20

    // 3. Anti-cheat / coin-dumping guardrails
    const val MAX_WEEKLY_DIAMOND_CONVERSIONS = 1
    const val PRIVATE_ROOM_STAKE_ALLOWED = false
    const val PRIVATE_ROOM_AWARDS_RP = false
    const val DIAMONDS_FROM_1V1_STAKES = false

    // 4. Queue consolidation & scheduled Knockout Cups
    val LAUNCH_STAKE_TIERS_COINS: List<Int> = listOf(50, 200)
    const val LAUNCH_TEAM_FORMAT = "2v2"
    const val KNOCKOUT_SCHEDULE_LABEL = "Peak Hours & Weekend Cups"
    const val TICKET_PIECES_PER_TICKET = 2

    // 5. Progressive unlock thresholds
    const val COMPETITOR_SOLVED_THRESHOLD = 5
    const val TACTICIAN_SOLVED_THRESHOLD = 15
    const val CHAMPION_SOLVED_THRESHOLD = 25

    // 6. 6-Week Seasonal Edition cycle
    const val SEASON_DURATION_WEEKS = 6
    private const val SEASON_EPOCH_MS = 1_767_225_600_000L // 2026-01-01T00:00:00Z
    private const val DAY_MS = 86_400_000L
    private const val SEASON_DURATION_MS = SEASON_DURATION_WEEKS * 7L * DAY_MS

    private val SEASON_TITLES = listOf(
        "Ink Edition",
        "Parchment Edition",
        "Quill Edition",
        "Folio Edition",
        "Broadsheet Edition",
        "Laureate Edition"
    )

    fun stakeFeePercent(stakeCoins: Int): Int = when {
        stakeCoins <= 50 -> 0
        stakeCoins <= 200 -> 5
        stakeCoins <= 500 -> 8
        else -> 10
    }

    fun closeLossCoinRebate(stakeCoins: Int, accuracyPct: Int): Int {
        if (stakeCoins <= 0 || accuracyPct < CLOSE_LOSS_ACCURACY_THRESHOLD) return 0
        return (stakeCoins * CLOSE_LOSS_REBATE_PERCENT) / 100
    }

    fun applyChargeWithCap(current: Int, delta: Int, cap: Int = MAX_GADGET_CHARGES): ChargeApplyResult {
        val safeCurrent = current.coerceIn(0, cap)
        val safeDelta = delta.coerceAtLeast(0)
        if (safeDelta == 0) {
            return ChargeApplyResult(safeCurrent, 0, 0, 0, 0)
        }
        val room = (cap - safeCurrent).coerceAtLeast(0)
        val added = safeDelta.coerceAtMost(room)
        val overflow = (safeDelta - added).coerceAtLeast(0)
        return ChargeApplyResult(
            newCount = safeCurrent + added,
            addedCount = added,
            overflowCount = overflow,
            recycledCoins = overflow * OVERFLOW_RECYCLE_COINS,
            recycledShards = overflow * OVERFLOW_RECYCLE_SHARDS
        )
    }

    fun applyTicketPieces(
        currentTickets: Int,
        currentPieces: Int,
        addedPieces: Int
    ): TicketPieceResult {
        val safeTickets = currentTickets.coerceAtLeast(0)
        val safePieces = currentPieces.coerceAtLeast(0) + addedPieces.coerceAtLeast(0)
        val completed = safePieces / TICKET_PIECES_PER_TICKET
        val remaining = safePieces % TICKET_PIECES_PER_TICKET
        return TicketPieceResult(
            totalTickets = (safeTickets.toLong() + completed.toLong())
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt(),
            remainingPieces = remaining,
            ticketsCompleted = completed
        )
    }

    fun shardsForCampaignWordCount(wordCount: Int): Int {
        val clamped = wordCount.coerceIn(1_000, LevelSpec.MAX_PASSAGE_WORDS)
        return when {
            clamped >= 12_000 -> 5
            clamped >= 7_000 -> 4
            clamped >= 3_000 -> 3
            else -> 2
        }
    }

    fun gadgetDropForHunt(
        theme: PassageTheme,
        source: PassageSource,
        seed: Int
    ): CollectibleGadget {
        val poolIds = when {
            source == PassageSource.NEWS -> listOf("topic_pick", "topic_veto", "clue_decoder")
            theme == PassageTheme.WORD_SWARM -> listOf("radar_pulse", "flow_surge")
            theme == PassageTheme.GIBBERISH || theme == PassageTheme.LOREM_IPSUM ->
                listOf("focus_ruler", "precision_lock")
            theme == PassageTheme.ASTRONOMY ||
                theme == PassageTheme.BIOLOGY ||
                theme == PassageTheme.HISTORY ||
                theme == PassageTheme.LITERATURE ||
                theme == PassageTheme.TECHNOLOGY ||
                theme == PassageTheme.WORLD ->
                listOf("clue_decoder", "topic_pick", "topic_veto", "title_peek")
            else -> listOf("radar_pulse", "focus_ruler", "precision_lock", "streak_magnet")
        }
        val idx = (seed and Int.MAX_VALUE) % poolIds.size
        return GadgetCatalog.byId.getValue(poolIds[idx])
    }

    fun stageFor(totalSolved: Int, unlockedBatches: Int): EconomyStage {
        return when {
            unlockedBatches >= 2 || totalSolved >= CHAMPION_SOLVED_THRESHOLD -> EconomyStage.CHAMPION
            totalSolved >= TACTICIAN_SOLVED_THRESHOLD -> EconomyStage.TACTICIAN
            totalSolved >= COMPETITOR_SOLVED_THRESHOLD -> EconomyStage.COMPETITOR
            else -> EconomyStage.STARTER
        }
    }

    fun nextStageAfter(current: EconomyStage): EconomyStage? {
        return EconomyStage.entries.firstOrNull { it.order == current.order + 1 }
    }

    fun isoWeekKey(nowMs: Long): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            timeInMillis = nowMs
        }
        val week = cal.get(Calendar.WEEK_OF_YEAR)
        var year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        if (month == Calendar.JANUARY && week >= 52) {
            year -= 1
        } else if (month == Calendar.DECEMBER && week == 1) {
            year += 1
        }
        return String.format(Locale.US, "%04d-W%02d", year, week)
    }

    fun currentSeasonInfo(nowMs: Long): SeasonalEditionInfo {
        val elapsed = (nowMs - SEASON_EPOCH_MS).coerceAtLeast(0L)
        val index = (elapsed / SEASON_DURATION_MS).toInt()
        val posInSeasonMs = elapsed % SEASON_DURATION_MS
        val remainingMs = (SEASON_DURATION_MS - posInSeasonMs).coerceAtLeast(DAY_MS)
        val daysRemaining = ((remainingMs + DAY_MS - 1L) / DAY_MS)
            .toInt()
            .coerceIn(1, SEASON_DURATION_WEEKS * 7)
        val title = SEASON_TITLES[index % SEASON_TITLES.size]
        return SeasonalEditionInfo(
            seasonNumber = index + 1,
            title = "Season ${index + 1} · $title",
            durationWeeks = SEASON_DURATION_WEEKS,
            daysRemaining = daysRemaining
        )
    }
}
