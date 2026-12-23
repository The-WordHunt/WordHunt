package com.example

import com.example.domain.engine.HuntAdaptiveEngine
import com.example.domain.engine.HuntMasteryBadge
import com.example.domain.engine.HuntMood
import com.example.domain.engine.LevelStarRating
import com.example.domain.engine.SmartShrinkEngine
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HuntAndLevelsStep2Test {

    @Test
    fun huntAdaptiveEngine_tierAdjustmentsAndClamping() {
        assertEquals(6, HuntAdaptiveEngine.adjustTier(currentTier = 4, accuracyPct = 95, assistsUsed = 0, gaveUp = false))
        assertEquals(5, HuntAdaptiveEngine.adjustTier(currentTier = 4, accuracyPct = 90, assistsUsed = 1, gaveUp = false))
        assertEquals(5, HuntAdaptiveEngine.adjustTier(currentTier = 4, accuracyPct = 85, assistsUsed = 0, gaveUp = false))
        assertEquals(4, HuntAdaptiveEngine.adjustTier(currentTier = 4, accuracyPct = 70, assistsUsed = 0, gaveUp = false))
        assertEquals(3, HuntAdaptiveEngine.adjustTier(currentTier = 4, accuracyPct = 49, assistsUsed = 0, gaveUp = false))
        assertEquals(3, HuntAdaptiveEngine.adjustTier(currentTier = 4, accuracyPct = 100, assistsUsed = 0, gaveUp = true))

        // Clamped strictly to 0..11
        assertEquals(0, HuntAdaptiveEngine.adjustTier(currentTier = 0, accuracyPct = 20, assistsUsed = 3, gaveUp = true))
        assertEquals(11, HuntAdaptiveEngine.adjustTier(currentTier = 11, accuracyPct = 100, assistsUsed = 0, gaveUp = false))
    }

    @Test
    fun huntAdaptiveEngine_moodLevelResolutionAndTier11Freeze() {
        assertEquals(0, HuntAdaptiveEngine.resolveEffectiveLevel(hiddenTier = 0, mood = HuntMood.RELAX))
        assertEquals(3, HuntAdaptiveEngine.resolveEffectiveLevel(hiddenTier = 9, mood = HuntMood.RELAX))
        assertEquals(5, HuntAdaptiveEngine.resolveEffectiveLevel(hiddenTier = 5, mood = HuntMood.AUTO))
        assertEquals(10, HuntAdaptiveEngine.resolveEffectiveLevel(hiddenTier = 11, mood = HuntMood.AUTO))
        assertEquals(8, HuntAdaptiveEngine.resolveEffectiveLevel(hiddenTier = 2, mood = HuntMood.INTENSE))
        assertEquals(10, HuntAdaptiveEngine.resolveEffectiveLevel(hiddenTier = 11, mood = HuntMood.INTENSE))

        assertEquals(HuntMasteryBadge.BRONZE, HuntAdaptiveEngine.masteryBadgeFor(0))
        assertEquals(HuntMasteryBadge.BRONZE, HuntAdaptiveEngine.masteryBadgeFor(3))
        assertEquals(HuntMasteryBadge.SILVER, HuntAdaptiveEngine.masteryBadgeFor(4))
        assertEquals(HuntMasteryBadge.SILVER, HuntAdaptiveEngine.masteryBadgeFor(7))
        assertEquals(HuntMasteryBadge.GOLD, HuntAdaptiveEngine.masteryBadgeFor(8))
        assertEquals(HuntMasteryBadge.GOLD, HuntAdaptiveEngine.masteryBadgeFor(11))
    }

    @Test
    fun huntAdaptiveEngine_performanceCoinsThreeFreeSlipsAndPenaltyFloor() {
        val zeroSlip = HuntAdaptiveEngine.calculateHuntReward(
            source = PassageSource.CURATED,
            hiddenTier = 5,
            mood = HuntMood.AUTO,
            accuracyPct = 95,
            assistsUsed = 0,
            mistakes = 0
        )
        val threeSlips = HuntAdaptiveEngine.calculateHuntReward(
            source = PassageSource.CURATED,
            hiddenTier = 5,
            mood = HuntMood.AUTO,
            accuracyPct = 95,
            assistsUsed = 0,
            mistakes = 3
        )
        assertEquals(zeroSlip.grossCoins, threeSlips.netCoins)
        assertEquals(3, threeSlips.freeSlipsUsed)
        assertEquals(0, threeSlips.penalizedMistakes)
        assertEquals(0, threeSlips.totalPenaltyCoins)

        val fiveSlips = HuntAdaptiveEngine.calculateHuntReward(
            source = PassageSource.CURATED,
            hiddenTier = 5,
            mood = HuntMood.AUTO,
            accuracyPct = 95,
            assistsUsed = 0,
            mistakes = 5
        )
        assertEquals(2, fiveSlips.penalizedMistakes)
        assertTrue("Penalty per mistake D must be strictly less than gross E", fiveSlips.penaltyPerMistake < fiveSlips.grossCoins)
        assertEquals(fiveSlips.grossCoins - (2 * fiveSlips.penaltyPerMistake), fiveSlips.netCoins)

        // Heavy mistakes floor cleanly at 0 coins
        val extremeSlips = HuntAdaptiveEngine.calculateHuntReward(
            source = PassageSource.CURATED,
            hiddenTier = 0,
            mood = HuntMood.RELAX,
            accuracyPct = 20,
            assistsUsed = 4,
            mistakes = 50
        )
        assertEquals(0, extremeSlips.netCoins)

        // Custom pasted text always awards 0 coins
        val custom = HuntAdaptiveEngine.calculateHuntReward(
            source = PassageSource.CUSTOM,
            hiddenTier = 10,
            mood = HuntMood.INTENSE,
            accuracyPct = 100,
            assistsUsed = 0,
            mistakes = 0
        )
        assertEquals(0, custom.netCoins)
        assertEquals(0, custom.grossCoins)
    }

    @Test
    fun huntAdaptiveEngine_recentIdCapAndSavedRunsPruning() {
        var ids = emptyList<String>()
        for (i in 1..200) {
            ids = HuntAdaptiveEngine.capRecentIds(ids, "doc_$i", maxSize = HuntAdaptiveEngine.MAX_RECENT_IDS)
        }
        assertEquals(160, ids.size)
        assertEquals("doc_41", ids.first())
        assertEquals("doc_200", ids.last())

        val saved = (1..7).map { idx -> idx to (idx * 1000L) }
        val kept = HuntAdaptiveEngine.pruneSavedHunts(saved, savedAtMs = { it.second }, maxSaved = 5)
        assertEquals(listOf(7, 6, 5, 4, 3), kept.map { it.first })
    }

    @Test
    fun levelStarRating_relaxedFiveStarRevealerCapAndFloor() {
        // >=85% and 0-1 assist = 5★
        val fiveWithOneAssist = LevelStarRating.calculate(
            accuracyPct = 85,
            nonRevealerAssistsUsed = 1,
            revealerUsed = false,
            fullWordCount = 1_500
        )
        assertEquals(5, fiveWithOneAssist.stars)
        assertEquals(0, fiveWithOneAssist.masteryDiamonds)

        // Accuracy 70-84 (-1), 2 assists (-1) -> 3★
        val threeStars = LevelStarRating.calculate(
            accuracyPct = 75,
            nonRevealerAssistsUsed = 2,
            revealerUsed = false,
            fullWordCount = 1_500
        )
        assertEquals(3, threeStars.stars)

        // <70% (-2) and 3+ assists (-2) -> floor 1★
        val floorStar = LevelStarRating.calculate(
            accuracyPct = 40,
            nonRevealerAssistsUsed = 5,
            revealerUsed = false,
            fullWordCount = 1_500
        )
        assertEquals(1, floorStar.stars)

        // Revealer caps at 2★ even with 100% accuracy
        val capped = LevelStarRating.calculate(
            accuracyPct = 100,
            nonRevealerAssistsUsed = 0,
            revealerUsed = true,
            fullWordCount = 1_500
        )
        assertEquals(2, capped.stars)
        assertTrue(capped.cappedByRevealer)
        assertEquals(0, capped.masteryDiamonds)
    }

    @Test
    fun levelStarRating_masteryDiamondsFirstTimeOnly() {
        val masteryPlus1 = LevelStarRating.calculate(
            accuracyPct = 95,
            nonRevealerAssistsUsed = 0,
            revealerUsed = false,
            fullWordCount = 5_000
        )
        assertEquals(5, masteryPlus1.stars)
        assertEquals(1, masteryPlus1.masteryDiamonds)

        val masteryPlus2Perfect = LevelStarRating.calculate(
            accuracyPct = 100,
            nonRevealerAssistsUsed = 0,
            revealerUsed = false,
            fullWordCount = 1_000
        )
        assertEquals(2, masteryPlus2Perfect.masteryDiamonds)

        val masteryPlus2LongPassage = LevelStarRating.calculate(
            accuracyPct = 95,
            nonRevealerAssistsUsed = 0,
            revealerUsed = false,
            fullWordCount = 10_000
        )
        assertEquals(2, masteryPlus2LongPassage.masteryDiamonds)

        assertEquals(2, LevelStarRating.claimableMasteryDiamonds(1, 2, emptySet()))
        assertEquals(0, LevelStarRating.claimableMasteryDiamonds(1, 2, setOf(1)))
    }

    @Test
    fun levelStarRating_highlighterCurveAnd400StarBatchGate() {
        assertEquals(100, SmartShrinkEngine.hintWindowWordsForCampaignBatch(1))
        assertEquals(1_000, SmartShrinkEngine.hintWindowWordsForCampaignBatch(100))
        assertTrue(SmartShrinkEngine.hintWindowWordsForCampaignBatch(50) in 500..600)
        assertEquals(100, LevelStarRating.highlighterWindowWordsForLevel(1))
        assertEquals(1_000, LevelStarRating.highlighterWindowWordsForLevel(10_000))

        // 79 levels * 5★ = 395★ -> still locked
        val stars79 = (1..79).associateWith { 5 }
        assertEquals(395, LevelStarRating.starsInBatch(1, stars79, stars79.keys, emptySet()))
        assertFalse(LevelStarRating.shouldUnlockNextBatch(1, stars79, stars79.keys, emptySet()))

        // 80 levels * 5★ = 400★ -> unlocked!
        val stars80 = (1..80).associateWith { 5 }
        assertEquals(400, LevelStarRating.starsInBatch(1, stars80, stars80.keys, emptySet()))
        assertTrue(LevelStarRating.shouldUnlockNextBatch(1, stars80, stars80.keys, emptySet()))

        // Constants sanity check
        assertEquals(400, LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD)
        assertEquals(1, LevelSpec.MAX_REVEALERS_PER_LEVEL)
    }
}
