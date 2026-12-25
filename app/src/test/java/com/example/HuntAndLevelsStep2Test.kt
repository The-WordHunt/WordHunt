package com.example

import com.example.domain.engine.ClueHelperEngine
import com.example.domain.engine.HuntAdaptiveEngine
import com.example.domain.engine.HuntAssistQuota
import com.example.domain.engine.HuntDifficultyCatalog
import com.example.domain.engine.HuntMasteryBadge
import com.example.domain.engine.HuntMood
import com.example.domain.engine.LevelBitsetCodec
import com.example.domain.engine.LevelMasteryTier
import com.example.domain.engine.LevelPersonalBest
import com.example.domain.engine.LevelStarRating
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.engine.SmartShrinkEngine
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import com.example.domain.model.PuzzleSession
import com.example.domain.model.TargetWord
import com.example.domain.model.WordClueKind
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
    fun huntDifficultyCatalog_lockedQuotasCoinBoundsAndCustomMinWords() {
        val expectedQuotas = listOf(
            HuntAssistQuota(1, 0, 0), // LV 0 (all Direct; Clue Helper unlocks LV 1+)
            HuntAssistQuota(1, 1, 0), // LV 1
            HuntAssistQuota(2, 1, 0), // LV 2
            HuntAssistQuota(2, 1, 0), // LV 3
            HuntAssistQuota(2, 2, 0), // LV 4
            HuntAssistQuota(3, 2, 1), // LV 5
            HuntAssistQuota(3, 2, 1), // LV 6
            HuntAssistQuota(3, 3, 1), // LV 7
            HuntAssistQuota(4, 3, 1), // LV 8
            HuntAssistQuota(4, 3, 2), // LV 9
            HuntAssistQuota(5, 4, 2)  // LV 10
        )
        for (lv in 0..10) {
            assertEquals("Quota mismatch at LV $lv", expectedQuotas[lv], HuntDifficultyCatalog.freeAssistQuotaFor(lv))
            assertEquals("Coin range mismatch at LV $lv", (20 + 8 * lv) to (60 + 24 * lv), HuntDifficultyCatalog.coinRangeFor(lv))
            assertEquals("minCustomWords mismatch at LV $lv", 80 + 72 * lv, HuntDifficultyCatalog.minCustomWordsFor(lv))
        }
        assertEquals(80, HuntDifficultyCatalog.minCustomWordsFor(0))
        assertEquals(800, HuntDifficultyCatalog.minCustomWordsFor(10))
        assertEquals(20 to 60, HuntDifficultyCatalog.coinRangeFor(-3))
        assertEquals(100 to 300, HuntDifficultyCatalog.coinRangeFor(99))
    }

    @Test
    fun huntDifficultyCatalog_weighted5050RewardFormulaAndAdPenalty() {
        // LV 0 has quota (1H, 0C, 0R): 100% acc + 1 Hint -> 40c (50/50)
        val lv0FullAssists = HuntDifficultyCatalog.calculateHuntReward(
            source = PassageSource.CURATED,
            level = 0,
            accuracyPct = 100,
            freeHintsUsed = 1,
            freeClueHelpersUsed = 0,
            freeRevealersUsed = 0,
            adAssistsUsed = 0
        )
        assertEquals(50.0, lv0FullAssists.accuracyPts, 0.001)
        assertEquals(0.0, lv0FullAssists.assistPts, 0.001)
        assertEquals(40, lv0FullAssists.netCoins)

        // LV 1 has quota (1H, 1C, 0R): 100% acc + all assists (1H + 1C) -> 56c (halfway between 28..84)
        val lv1FullAssists = HuntDifficultyCatalog.calculateHuntReward(
            source = PassageSource.CURATED,
            level = 1,
            accuracyPct = 100,
            freeHintsUsed = 1,
            freeClueHelpersUsed = 1,
            freeRevealersUsed = 0,
            adAssistsUsed = 0
        )
        assertEquals(50.0, lv1FullAssists.accuracyPts, 0.001)
        assertEquals(0.0, lv1FullAssists.assistPts, 0.001)
        assertEquals(56, lv1FullAssists.netCoins)

        // LV 0 perfect clean -> 60c; worst (<=50% acc + all assists) -> 20c
        val lv0Best = HuntDifficultyCatalog.calculateHuntReward(PassageSource.CURATED, level = 0, accuracyPct = 100)
        assertEquals(60, lv0Best.netCoins)
        val lv0Worst = HuntDifficultyCatalog.calculateHuntReward(
            PassageSource.CURATED, level = 0, accuracyPct = 40, freeHintsUsed = 1, freeClueHelpersUsed = 0
        )
        assertEquals(20, lv0Worst.netCoins)

        // LV 10 bounds -> 100c..300c
        val lv10Best = HuntDifficultyCatalog.calculateHuntReward(PassageSource.CURATED, level = 10, accuracyPct = 100)
        assertEquals(300, lv10Best.netCoins)
        val lv10Worst = HuntDifficultyCatalog.calculateHuntReward(
            PassageSource.CURATED, level = 10, accuracyPct = 50,
            freeHintsUsed = 5, freeClueHelpersUsed = 4, freeRevealersUsed = 2
        )
        assertEquals(100, lv10Worst.netCoins)

        // -30 pts per Ad assist, floored at score=0 (worstCoins)
        val withTwoAds = HuntDifficultyCatalog.calculateHuntReward(
            PassageSource.CURATED, level = 0, accuracyPct = 100, adAssistsUsed = 2
        )
        assertEquals(40.0, withTwoAds.finalScore, 0.001)
        assertEquals(36, withTwoAds.netCoins)

        val withManyAds = HuntDifficultyCatalog.calculateHuntReward(
            PassageSource.CURATED, level = 0, accuracyPct = 100, adAssistsUsed = 10
        )
        assertEquals(0.0, withManyAds.finalScore, 0.001)
        assertEquals(20, withManyAds.netCoins)

        // Custom pasted text always awards 0c
        val custom = HuntDifficultyCatalog.calculateHuntReward(
            PassageSource.CUSTOM, level = 10, accuracyPct = 100
        )
        assertTrue(custom.isCustomPlayground)
        assertEquals(0, custom.netCoins)

        // Legacy HuntAdaptiveEngine overload ignores mood multiplier & slip-tap penalty
        val relaxOut = HuntAdaptiveEngine.calculateHuntReward(
            PassageSource.CURATED, hiddenTier = 5, mood = HuntMood.RELAX, accuracyPct = 90, assistsUsed = 0, mistakes = 12
        )
        val intenseOut = HuntAdaptiveEngine.calculateHuntReward(
            PassageSource.CURATED, hiddenTier = 5, mood = HuntMood.INTENSE, accuracyPct = 90, assistsUsed = 0, mistakes = 0
        )
        assertEquals(relaxOut.netCoins, intenseOut.netCoins)
        assertEquals(0, relaxOut.totalPenaltyCoins)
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

        assertEquals(10, HuntAdaptiveEngine.MAX_SAVED_HUNTS)
        val saved = (1..12).map { idx -> idx to (idx * 1000L) }
        val kept = HuntAdaptiveEngine.pruneSavedHunts(saved, savedAtMs = { it.second })
        assertEquals(listOf(12, 11, 10, 9, 8, 7, 6, 5, 4, 3), kept.map { it.first })
    }

    @Test
    fun levelStarRating_lockedTiersRevealerCapAndFloor() {
        // 1★: <60% acc OR 4+ assists (0c, 0💎)
        val lowAcc = LevelStarRating.calculate(59, 0, false, 1_500)
        assertEquals(1, lowAcc.stars)
        assertEquals(LevelMasteryTier.NONE, lowAcc.masteryTier)
        assertEquals(0, lowAcc.masteryCoins)
        assertEquals(0, lowAcc.masteryDiamonds)

        val tooManyAssists = LevelStarRating.calculate(99, 4, false, 1_500)
        assertEquals(1, tooManyAssists.stars)
        assertEquals(LevelMasteryTier.NONE, tooManyAssists.masteryTier)

        // 2★: >=60% & <=3 assists
        val twoStars = LevelStarRating.calculate(65, 3, false, 1_500)
        assertEquals(2, twoStars.stars)
        assertEquals(0, twoStars.masteryCoins)

        // 3★: >=70% & <=2 assists
        val threeStars = LevelStarRating.calculate(75, 2, false, 1_500)
        assertEquals(3, threeStars.stars)
        assertEquals(0, threeStars.masteryCoins)

        // 4★: >=80% & <=1 assist (85% with 1 assist stays 4★)
        val fourStars = LevelStarRating.calculate(85, 1, false, 1_500)
        assertEquals(4, fourStars.stars)
        assertEquals(LevelMasteryTier.NONE, fourStars.masteryTier)
        assertEquals(0, fourStars.masteryCoins)

        // Revealer caps at 2★ even with 100% accuracy and grants no mastery reward
        val capped = LevelStarRating.calculate(100, 0, true, 1_500)
        assertEquals(2, capped.stars)
        assertTrue(capped.cappedByRevealer)
        assertEquals(LevelMasteryTier.NONE, capped.masteryTier)
        assertEquals(0, capped.masteryCoins)
        assertEquals(0, capped.masteryDiamonds)
    }

    @Test
    fun levelStarRating_fiveStarSubTiersOptionAAndPersonalBest() {
        // 5★ Base: (>=85% & 0 assists) OR (>=90% & <=1 assist) -> B1 1,500w scales to 20c, 0💎
        val baseZero = LevelStarRating.calculate(85, 0, false, 1_500)
        assertEquals(5, baseZero.stars)
        assertEquals(LevelMasteryTier.BASE, baseZero.masteryTier)
        assertEquals(20, baseZero.masteryCoins)
        assertEquals(0, baseZero.masteryDiamonds)

        val baseOne = LevelStarRating.calculate(95, 1, false, 1_500)
        assertEquals(5, baseOne.stars)
        assertEquals(LevelMasteryTier.BASE, baseOne.masteryTier)
        assertEquals(20, baseOne.masteryCoins)
        assertEquals(0, baseOne.masteryDiamonds)

        // 5★ Sharp: >=90% & 0 assists -> B1 1,500w scales to 35c, +1💎
        val sharp = LevelStarRating.calculate(90, 0, false, 1_500)
        assertEquals(LevelMasteryTier.SHARP, sharp.masteryTier)
        assertEquals(35, sharp.masteryCoins)
        assertEquals(1, sharp.masteryDiamonds)

        // 5★ Clean: >=95% & 0 assists -> B1 5,000w scales to 50c, +2💎
        val clean = LevelStarRating.calculate(95, 0, false, 5_000)
        assertEquals(LevelMasteryTier.CLEAN, clean.masteryTier)
        assertEquals(50, clean.masteryCoins)
        assertEquals(2, clean.masteryDiamonds)

        // 5★ Perfect: 100% & 0 assists OR >=95% & 0 assists on >=10,000w
        val perfect100 = LevelStarRating.calculate(100, 0, false, 1_000)
        assertEquals(LevelMasteryTier.PERFECT, perfect100.masteryTier)
        assertEquals(50, perfect100.masteryCoins)
        assertEquals(3, perfect100.masteryDiamonds)

        val perfectLong = LevelStarRating.calculate(95, 0, false, 10_000)
        assertEquals(LevelMasteryTier.PERFECT, perfectLong.masteryTier)
        assertEquals(70, perfectLong.masteryCoins)
        assertEquals(3, perfectLong.masteryDiamonds)

        // Option A: direct Perfect pays 50c + 3💎 on B1 1,000w and locks all lower tiers
        val directPerfect = LevelStarRating.evaluateMasteryPayout(LevelMasteryTier.PERFECT, LevelMasteryTier.NONE)
        assertEquals(50, directPerfect.coinsAwarded)
        assertEquals(3, directPerfect.diamondsAwarded)
        assertEquals(LevelMasteryTier.PERFECT, directPerfect.newHighestTier)
        assertTrue(directPerfect.isNewSubTier)

        val replaySharp = LevelStarRating.evaluateMasteryPayout(LevelMasteryTier.SHARP, directPerfect.newHighestTier)
        assertEquals(0, replaySharp.coinsAwarded)
        assertEquals(0, replaySharp.diamondsAwarded)
        assertEquals(LevelMasteryTier.PERFECT, replaySharp.newHighestTier)
        assertFalse(replaySharp.isNewSubTier)

        // Option A climb: Base -> Sharp awards full Sharp reward (30c + 1💎)
        val climbSharp = LevelStarRating.evaluateMasteryPayout(LevelMasteryTier.SHARP, LevelMasteryTier.BASE)
        assertEquals(30, climbSharp.coinsAwarded)
        assertEquals(1, climbSharp.diamondsAwarded)
        assertEquals(LevelMasteryTier.SHARP, climbSharp.newHighestTier)

        // Personal Best order: Stars -> sub-tier -> Accuracy % -> fewer Assists
        val savedPb = LevelPersonalBest(5, LevelMasteryTier.SHARP, 92, 0)
        assertFalse(LevelStarRating.isNewPersonalBest(LevelPersonalBest(5, LevelMasteryTier.SHARP, 91, 0), savedPb))
        assertTrue(LevelStarRating.isNewPersonalBest(LevelPersonalBest(5, LevelMasteryTier.SHARP, 94, 0), savedPb))
        assertTrue(LevelStarRating.isNewPersonalBest(LevelPersonalBest(5, LevelMasteryTier.CLEAN, 95, 0), savedPb))

        // Codec round-trip for 5★+ mastery tiers
        val encoded = LevelBitsetCodec.encodeLevelMasteryTiers(
            mapOf(1 to LevelMasteryTier.BASE, 2 to LevelMasteryTier.PERFECT, 100 to LevelMasteryTier.CLEAN)
        )
        val decoded = LevelBitsetCodec.decodeLevelMasteryTiers(encoded)
        assertEquals(LevelMasteryTier.BASE, decoded[1])
        assertEquals(LevelMasteryTier.PERFECT, decoded[2])
        assertEquals(LevelMasteryTier.CLEAN, decoded[100])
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

        // Constants sanity check (Revealer is now uncapped doubling in Coins)
        assertEquals(400, LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD)
        assertEquals(480, HuntCoinEconomy.nextLevelsRevealerCoinCost(3))
    }

    @Test
    fun clueHelperEngine_worksAcrossAllModesWithoutSpoiling() {
        val body = "Ancient explorers navigated volcanic archipelagos across turbulent waters."
        val sentences = PuzzleGenerator.tokenizePassage(body)
        val meaningfulDoc = PassageDocument(
            id = "m1", title = "Islands", subtitle = "Test",
            source = PassageSource.CURATED, theme = PassageTheme.MIXED,
            cleanedBody = body, wordCount = 8
        )
        val target = TargetWord(
            id = "t1", word = "volcanic", normalizedWord = "volcanic",
            blankedDisplay = "v______c", jumbledDisplay = "calnivoc",
            contextClue = "___", clueKind = WordClueKind.SYNONYM,
            clueDisplay = "fiery mountain", sentenceIndices = setOf(0)
        )
        val meaningfulSession = PuzzleSession(
            document = meaningfulDoc, allSentences = sentences, visibleSentences = sentences,
            targetWords = listOf(target), levelSpec = LevelSpec.forCustomDifficulty(5),
            isJourneyMode = false, fullWordCount = 8, visibleWordCount = 8
        )
        val meaningfulBoost = ClueHelperEngine.buildBoostHint(target, meaningfulSession)
        assertTrue(meaningfulBoost.contains("8 letters"))
        assertTrue(meaningfulBoost.contains("____"))
        assertFalse(meaningfulBoost.contains("volcanic", ignoreCase = true))

        // Deterministic across resume
        assertEquals(meaningfulBoost, ClueHelperEngine.buildBoostHint(target, meaningfulSession))

        // Synthetic Lorem Ipsum / Gibberish mode
        val loremDoc = meaningfulDoc.copy(id = "l1", theme = PassageTheme.LOREM_IPSUM)
        val loremSession = meaningfulSession.copy(document = loremDoc)
        val loremBoost = ClueHelperEngine.buildBoostHint(target, loremSession)
        assertTrue(loremBoost.contains("V O"))
        assertTrue(loremBoost.contains("8 letters"))
        assertFalse(loremBoost.contains("volcanic", ignoreCase = true))

        // Clue Helper doubling cost helper
        assertEquals(40, HuntCoinEconomy.nextClueHelperCoinCost(0))
        assertEquals(80, HuntCoinEconomy.nextClueHelperCoinCost(1))
        assertEquals(160, HuntCoinEconomy.nextClueHelperCoinCost(2))
    }

    @Test
    fun clueHelperEngine_optionAEligibilityAndSolvedText() {
        val direct = TargetWord(
            id = "d1", word = "river", normalizedWord = "river",
            blankedDisplay = "r___r", jumbledDisplay = "verri",
            contextClue = "___", clueKind = WordClueKind.DIRECT,
            clueDisplay = "river", sentenceIndices = setOf(0)
        )
        val jumbled = TargetWord(
            id = "j1", word = "canyon", normalizedWord = "canyon",
            blankedDisplay = "c____n", jumbledDisplay = "nonyac",
            contextClue = "___", clueKind = WordClueKind.JUMBLED,
            clueDisplay = "nonyac", sentenceIndices = setOf(0)
        )
        val foundJumbled = jumbled.copy(id = "j2", found = true)

        assertFalse(ClueHelperEngine.isEligibleTarget(direct, emptySet()))
        assertFalse(ClueHelperEngine.isEligibleTarget(foundJumbled, emptySet()))
        assertFalse(ClueHelperEngine.isEligibleTarget(jumbled, setOf("j1")))
        assertTrue(ClueHelperEngine.isEligibleTarget(jumbled, emptySet()))
        assertEquals("CANYON", ClueHelperEngine.buildSolvedClueText(jumbled))
    }
}
