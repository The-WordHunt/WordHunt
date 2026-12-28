package com.example.domain.engine

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Daily Challenge rules. Each player's challenge unlocks and resets at 00:00 in their local timezone.
 */
object GlobalChallengeSpec {
    const val TARGET_WORDS = 20_000
    const val CLUE_DIFFICULTY_LEVEL = 4
    const val CLUE_COUNT = 30
    const val ASSIST_DIFFICULTY_LEVEL = 10
    const val AD_BONUS_ASSISTS = 5
    const val MAX_ATTEMPTS_PER_DAY = 3
    const val RETRY_2_DIAMOND_COST = 5
    const val RETRY_3_DIAMOND_COST = 10
    const val COMPLETION_COINS_REWARD = 350
    const val COMPLETION_ONLINE_POINTS = 100
    const val LEADERBOARD_DEFAULT_LIMIT = 20
    const val LEADERBOARD_TOP_LIMIT = 50
    const val LEADERBOARD_CACHE_TTL_MS = 20L * 60L * 1_000L
    const val MAX_SCORE = 100_000
    const val PAR_SECONDS = 3_600

    private val ATTEMPT_COSTS = intArrayOf(0, RETRY_2_DIAMOND_COST, RETRY_3_DIAMOND_COST)

    fun diamondCostForAttemptIndex(attemptsUsedToday: Int): Int {
        val safe = attemptsUsedToday.coerceAtLeast(0)
        return if (safe < ATTEMPT_COSTS.size) ATTEMPT_COSTS[safe] else -1
    }

    /**
     * Player's local date key (`yyyy-MM-dd`) so the Daily Challenge resets at 00:00 local time.
     */
    fun localDateKey(
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }
        return sdf.format(Date(nowMs))
    }

    /**
     * DST-safe previous local calendar day (`yyyy-MM-dd`).
     */
    fun yesterdayLocalDateKey(
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, -1)
        }
        return localDateKey(cal.timeInMillis, timeZone)
    }

    /**
     * Seconds until the next 00:00:00 midnight in the given timezone (DST-safe).
     */
    fun secondsUntilNextLocalMidnight(
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return ((cal.timeInMillis - nowMs) / 1_000L).coerceAtLeast(0L)
    }

    /**
     * Exact UTC date key (`yyyy-MM-dd`), retained for UTC-based rewards/tests.
     */
    fun utcDateKey(nowMs: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(nowMs))
    }

    fun yesterdayUtcDateKey(nowMs: Long = System.currentTimeMillis()): String =
        utcDateKey(nowMs - 86_400_000L)

    fun utcDaySeed(dateKey: String): Int {
        val clean = dateKey.trim()
        var h = 1125899906842597L
        for (ch in clean) {
            h = 31L * h + ch.code.toLong()
        }
        return (h xor (h ushr 32)).toInt().let { raw ->
            val pos = if (raw == Int.MIN_VALUE) Int.MAX_VALUE else kotlin.math.abs(raw)
            pos.coerceAtLeast(1)
        }
    }

    fun secondsUntilNextUtcMidnight(nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return ((cal.timeInMillis - nowMs) / 1_000L).coerceAtLeast(0L)
    }

    fun formatCountdownHhMm(secondsRemaining: Long): String {
        val safe = secondsRemaining.coerceAtLeast(0L)
        val hrs = safe / 3_600L
        val mins = (safe % 3_600L) / 60L
        return String.format(Locale.US, "%dh %02dm", hrs, mins)
    }

    fun freeAssistQuota(): HuntAssistQuota =
        HuntDifficultyCatalog.freeAssistQuotaFor(ASSIST_DIFFICULTY_LEVEL)
}

data class GlobalAttemptAccess(
    val attemptsUsedToday: Int,
    val attemptsRemaining: Int,
    val nextAttemptNumber: Int,
    val diamondCost: Int,
    val isAlreadyCompleted: Boolean,
    val isLockedOut: Boolean
) {
    val canStart: Boolean
        get() = !isAlreadyCompleted && !isLockedOut
}

data class RankBadgeInfo(
    val tierName: String,
    val points: Int,
    val nextTierName: String?,
    val currentTierFloor: Int,
    val nextTierThreshold: Int?,
    val progressFraction: Float
)

object GlobalChallengeEngine {

    fun evaluateAttemptAccess(
        storedDateKey: String,
        currentUtcDateKey: String,
        storedAttemptsUsed: Int,
        storedCompleted: Boolean
    ): GlobalAttemptAccess {
        val sameDay = storedDateKey.trim() == currentUtcDateKey.trim() && currentUtcDateKey.isNotBlank()
        val used = if (sameDay) storedAttemptsUsed.coerceAtLeast(0) else 0
        val completed = sameDay && storedCompleted

        if (completed) {
            return GlobalAttemptAccess(
                attemptsUsedToday = used,
                attemptsRemaining = 0,
                nextAttemptNumber = (used + 1).coerceAtMost(GlobalChallengeSpec.MAX_ATTEMPTS_PER_DAY),
                diamondCost = 0,
                isAlreadyCompleted = true,
                isLockedOut = false
            )
        }

        if (used >= GlobalChallengeSpec.MAX_ATTEMPTS_PER_DAY) {
            return GlobalAttemptAccess(
                attemptsUsedToday = used,
                attemptsRemaining = 0,
                nextAttemptNumber = GlobalChallengeSpec.MAX_ATTEMPTS_PER_DAY + 1,
                diamondCost = 0,
                isAlreadyCompleted = false,
                isLockedOut = true
            )
        }

        val cost = GlobalChallengeSpec.diamondCostForAttemptIndex(used).coerceAtLeast(0)
        return GlobalAttemptAccess(
            attemptsUsedToday = used,
            attemptsRemaining = (GlobalChallengeSpec.MAX_ATTEMPTS_PER_DAY - used).coerceAtLeast(0),
            nextAttemptNumber = used + 1,
            diamondCost = cost,
            isAlreadyCompleted = false,
            isLockedOut = false
        )
    }

    /**
     * Deterministic Global Challenge score clamped to `0..100_000` (matches `firestore.rules`).
     * Rewards accuracy (up to 60k), speed (up to 25k), and fewer assists (up to 15k).
     */
    fun calculateScore(
        accuracyPct: Int,
        elapsedSeconds: Int,
        hintsUsed: Int,
        adAssistsUsed: Int = 0
    ): Int {
        val safeAcc = accuracyPct.coerceIn(0, 100)
        val safeElapsed = elapsedSeconds.coerceIn(0, 86_400)
        val safeHints = hintsUsed.coerceIn(0, 500)
        val safeAds = adAssistsUsed.coerceAtLeast(0)

        val accuracyPts = safeAcc * 600
        val speedPts = (((GlobalChallengeSpec.PAR_SECONDS - safeElapsed)
            .coerceIn(0, GlobalChallengeSpec.PAR_SECONDS) * 25_000L) / GlobalChallengeSpec.PAR_SECONDS).toInt()
        val assistPts = ((16 - safeHints.coerceAtMost(16)) * 15_000) / 16
        val adPenalty = safeAds * 2_000
        return (accuracyPts + speedPts + assistPts - adPenalty)
            .coerceIn(0, GlobalChallengeSpec.MAX_SCORE)
    }

    fun allFreeAssistsExhausted(
        freeHintsUsed: Int,
        freeClueHelpersUsed: Int,
        freeRevealersUsed: Int
    ): Boolean {
        val quota = GlobalChallengeSpec.freeAssistQuota()
        return freeHintsUsed >= quota.hints &&
            freeClueHelpersUsed >= quota.clueHelpers &&
            freeRevealersUsed >= quota.revealers
    }
}

object RankBadgeEngine {
    private val tiers = listOf(
        "Novice" to 0,
        "Reader" to 150,
        "Sleuth" to 450,
        "Scholar" to 950,
        "Grandmaster" to 1_800
    )

    fun computeRankPoints(
        totalCampaignStars: Int,
        onlineWins: Int,
        onlinePoints: Int,
        dailyStreak: Int
    ): Int {
        val safeStars = totalCampaignStars.coerceAtLeast(0)
        val safeWins = onlineWins.coerceAtLeast(0)
        val safeOnline = onlinePoints.coerceAtLeast(0)
        val safeStreak = dailyStreak.coerceAtLeast(0)
        return (safeStars * 2) + (safeWins * 40) + safeOnline + (safeStreak * 15)
    }

    fun resolveBadge(
        totalCampaignStars: Int,
        onlineWins: Int,
        onlinePoints: Int,
        dailyStreak: Int
    ): RankBadgeInfo {
        val pts = computeRankPoints(
            totalCampaignStars = totalCampaignStars,
            onlineWins = onlineWins,
            onlinePoints = onlinePoints,
            dailyStreak = dailyStreak
        )
        var currentIdx = 0
        for (i in tiers.indices) {
            if (pts >= tiers[i].second) currentIdx = i
        }
        val (tierName, floor) = tiers[currentIdx]
        val nextPair = tiers.getOrNull(currentIdx + 1)
        val fraction = if (nextPair == null) {
            1f
        } else {
            val span = (nextPair.second - floor).coerceAtLeast(1)
            ((pts - floor).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }
        return RankBadgeInfo(
            tierName = tierName,
            points = pts,
            nextTierName = nextPair?.first,
            currentTierFloor = floor,
            nextTierThreshold = nextPair?.second,
            progressFraction = fraction
        )
    }
}
