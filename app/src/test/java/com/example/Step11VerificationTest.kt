package com.example

import com.example.data.local.SavedHuntSnapshot
import com.example.data.local.SavedLevelSnapshot
import com.example.domain.engine.BatchCatalog
import com.example.domain.engine.HuntMood
import com.example.ui.GameUiState
import com.example.domain.engine.LevelMasteryTier
import com.example.domain.engine.LevelPersonalBest
import com.example.domain.engine.LevelStarRating
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.model.GameMode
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
import java.io.File
import java.util.zip.GZIPInputStream

class Step11VerificationTest {

    @Test
    fun levelsAssistCosts_independentUncappedDoubling() {
        assertEquals(20, HuntCoinEconomy.LEVELS_HINT_BASE_COINS)
        assertEquals(40, HuntCoinEconomy.LEVELS_CLUE_HELPER_BASE_COINS)
        assertEquals(60, HuntCoinEconomy.LEVELS_REVEALER_BASE_COINS)

        // Hint: 20 -> 40 -> 80 -> 160 -> 320 -> 640
        assertEquals(listOf(20, 40, 80, 160, 320, 640), (0..5).map { HuntCoinEconomy.nextLevelsHintCoinCost(it) })
        // Clue Helper: 40 -> 80 -> 160 -> 320 -> 640 -> 1280
        assertEquals(listOf(40, 80, 160, 320, 640, 1280), (0..5).map { HuntCoinEconomy.nextLevelsClueHelperCoinCost(it) })
        // Revealer: 60 -> 120 -> 240 -> 480 -> 960 -> 1920 (no cap at 1)
        assertEquals(listOf(60, 120, 240, 480, 960, 1920), (0..5).map { HuntCoinEconomy.nextLevelsRevealerCoinCost(it) })

        // Negative counts safely clamp to base cost
        assertEquals(20, HuntCoinEconomy.nextLevelsHintCoinCost(-2))
        assertEquals(40, HuntCoinEconomy.nextLevelsClueHelperCoinCost(-1))
        assertEquals(60, HuntCoinEconomy.nextLevelsRevealerCoinCost(-5))
    }

    @Test
    fun batchCatalog_firstLevelFlagAndV2Headings() {
        // First level of each 100-level batch -> true
        assertTrue(BatchCatalog.isFirstLevelOfBatch(1))
        assertTrue(BatchCatalog.isFirstLevelOfBatch(101))
        assertTrue(BatchCatalog.isFirstLevelOfBatch(201))
        assertTrue(BatchCatalog.isFirstLevelOfBatch(9_901))

        // Non-first and out-of-range levels -> false
        listOf(-1, 0, 2, 50, 100, 102, 200, 10_000, 10_001).forEach { lvl ->
            assertFalse("Expected isFirstLevelOfBatch($lvl) == false", BatchCatalog.isFirstLevelOfBatch(lvl))
        }

        // Batch 1 is no longer hardcoded to Geography; follows the v2 easy-to-hard lineup
        assertEquals(1, BatchCatalog.batchNumberForLevel(1))
        assertEquals(1, BatchCatalog.batchNumberForLevel(100))
        assertEquals(2, BatchCatalog.batchNumberForLevel(101))
        assertEquals("Animals", BatchCatalog.batchHeadingForLevel(1))
        assertEquals("Animals", BatchCatalog.batchHeadingForLevel(100))
        assertEquals("Animals", BatchCatalog.infoForBatch(1).heading)
        assertEquals("Fruits and Vegetables", BatchCatalog.infoForBatch(7).heading)
        assertEquals("Books", BatchCatalog.infoForBatch(21).heading)
        assertEquals("Geography", BatchCatalog.infoForBatch(53).heading)
        assertEquals("Quantum Mechanics", BatchCatalog.infoForBatch(100).heading)
        assertEquals(100, BatchCatalog.allBatches().map { it.heading }.toSet().size)
    }

    @Test
    fun batchOneAssets_hundredGeographyFilesAndLevelOneAtLeast900Words() {
        val candidates = listOf(
            File("src/main/assets/levels"),
            File("app/src/main/assets/levels")
        )
        val levelsDir = candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate assets/levels directory from ${File(".").absolutePath}")

        val level1File = File(levelsDir, "level_0001.txt")
        assertTrue("Missing level_0001.txt in ${levelsDir.absolutePath}", level1File.exists())
        val level1Text = level1File.readText(Charsets.UTF_8)
        val level1Words = level1Text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        assertTrue("Expected Level 1 >= 900 words, got ${level1Words.size}", level1Words.size >= 900)
        assertTrue("Expected Level 1 Geography article to mention Grand Canyon", level1Text.contains("Grand Canyon", ignoreCase = true))

        var foundCount = 1
        for (level in 2..100) {
            val fileName = "level_%04d.txt.gz".format(level)
            val gzFile = File(levelsDir, fileName)
            assertTrue("Missing Batch 1 asset $fileName", gzFile.exists() && gzFile.length() > 0L)
            val text = GZIPInputStream(gzFile.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val wordCount = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            assertTrue("Expected $fileName >= 900 words, got $wordCount", wordCount >= 900)
            foundCount++
        }
        assertEquals(100, foundCount)
    }

    @Test
    fun levelsPersonalBest_equalAndWorseReplaysKeepBestWithZeroReward() {
        val currentPb = LevelPersonalBest(
            stars = 5,
            masteryTier = LevelMasteryTier.SHARP,
            accuracyPct = 92,
            assistsUsed = 0
        )

        // Equal PB -> not a new PB, 0 reward
        val equalReplay = LevelPersonalBest(5, LevelMasteryTier.SHARP, 92, 0)
        assertFalse(LevelStarRating.isNewPersonalBest(equalReplay, currentPb))
        val equalPayout = LevelStarRating.evaluateMasteryPayout(LevelMasteryTier.SHARP, LevelMasteryTier.SHARP)
        assertEquals(0, equalPayout.coinsAwarded)
        assertEquals(0, equalPayout.diamondsAwarded)
        assertEquals(LevelMasteryTier.SHARP, equalPayout.newHighestTier)

        // Worse star / worse tier / worse accuracy -> keep PB, 0 reward
        assertFalse(LevelStarRating.isNewPersonalBest(LevelPersonalBest(4, LevelMasteryTier.NONE, 88, 1), currentPb))
        assertFalse(LevelStarRating.isNewPersonalBest(LevelPersonalBest(5, LevelMasteryTier.BASE, 99, 1), currentPb))
        assertFalse(LevelStarRating.isNewPersonalBest(LevelPersonalBest(5, LevelMasteryTier.SHARP, 90, 0), currentPb))
        val lowerPayout = LevelStarRating.evaluateMasteryPayout(LevelMasteryTier.BASE, LevelMasteryTier.SHARP)
        assertEquals(0, lowerPayout.coinsAwarded)
        assertEquals(0, lowerPayout.diamondsAwarded)

        // Legacy migration: masteryDiamondLevels -> CLEAN, legacy 5★ -> BASE
        assertEquals(
            LevelMasteryTier.CLEAN,
            LevelStarRating.effectiveMasteryTierForLevel(
                levelNumber = 7,
                storedTiers = emptyMap(),
                storedStars = mapOf(7 to 5),
                completedLevels = setOf(7),
                legacyMasteryDiamondLevels = setOf(7)
            )
        )
        assertEquals(
            LevelMasteryTier.BASE,
            LevelStarRating.effectiveMasteryTierForLevel(
                levelNumber = 8,
                storedTiers = emptyMap(),
                storedStars = mapOf(8 to 5),
                completedLevels = setOf(8),
                legacyMasteryDiamondLevels = emptySet()
            )
        )
    }

    @Test
    fun legacySavedHuntSnapshot_defaultsV2AssistFieldsSafely() {
        val body = "Ocean currents shape coastal climates around every continent."
        val sentences = PuzzleGenerator.tokenizePassage(body)
        val doc = PassageDocument(
            id = "legacy_1",
            title = "Currents",
            subtitle = "Legacy v1 snapshot",
            source = PassageSource.CURATED,
            theme = PassageTheme.MIXED,
            cleanedBody = body,
            wordCount = 8
        )
        val target = TargetWord(
            id = "t1",
            word = "currents",
            normalizedWord = "currents",
            blankedDisplay = "c______s",
            jumbledDisplay = "rtscuern",
            contextClue = "___",
            clueKind = WordClueKind.DIRECT,
            clueDisplay = "currents",
            sentenceIndices = setOf(0)
        )
        val session = PuzzleSession(
            document = doc,
            allSentences = sentences,
            visibleSentences = sentences,
            targetWords = listOf(target),
            levelSpec = LevelSpec.forCustomDifficulty(3),
            isJourneyMode = false,
            gameMode = GameMode.HUNT,
            fullWordCount = 8,
            visibleWordCount = 8
        )

        // Construct with legacy v1 fields only; v2 fields must default to zero/empty
        val legacySnapshot = SavedHuntSnapshot(
            id = "hunt_legacy",
            session = session,
            topicKey = "curated_nature",
            hiddenTier = 3,
            mood = HuntMood.AUTO,
            score = 120,
            streak = 2,
            bestStreak = 2,
            mistakes = 1,
            hintsUsed = 1,
            revealerCount = 0,
            shrinkCount = 0,
            peakShrinkPct = 0,
            activeHintZones = emptyMap(),
            elapsedSeconds = 42,
            savedAtMs = 1_700_000_000_000L
        )

        assertEquals(0, legacySnapshot.freeHintsUsed)
        assertEquals(0, legacySnapshot.freeClueHelpersUsed)
        assertEquals(0, legacySnapshot.freeRevealersUsed)
        assertEquals(0, legacySnapshot.adAssistsUsed)
        assertTrue(legacySnapshot.clueHelperRevealedIds.isEmpty())
    }

    @Test
    fun savedLevelSnapshot_preservesClueHelperAndIndependentCostsOnResume() {
        val body = "Ancient rivers carved wide granite canyons across high plateaus."
        val sentences = PuzzleGenerator.tokenizePassage(body)
        val doc = PassageDocument(
            id = "lvl_1",
            title = "Grand Canyon",
            subtitle = "Geography",
            source = PassageSource.OFFLINE_LEVEL,
            theme = PassageTheme.MIXED,
            cleanedBody = body,
            wordCount = 9
        )
        val target = TargetWord(
            id = "t1",
            word = "granite",
            normalizedWord = "granite",
            blankedDisplay = "g_____e",
            jumbledDisplay = "etinarg",
            contextClue = "___",
            clueKind = WordClueKind.SYNONYM,
            clueDisplay = "hard rock",
            sentenceIndices = setOf(0)
        )
        val session = PuzzleSession(
            document = doc,
            allSentences = sentences,
            visibleSentences = sentences,
            targetWords = listOf(target),
            levelSpec = LevelSpec.forCampaignLevel(1),
            isJourneyMode = true,
            gameMode = GameMode.LEVELS,
            fullWordCount = 9,
            visibleWordCount = 9
        )

        // Legacy v1 level snapshot defaults cleanly
        val legacyLevel = SavedLevelSnapshot(
            levelNumber = 1,
            session = session,
            score = 50,
            streak = 0,
            bestStreak = 0,
            mistakes = 0,
            hintsUsed = 0,
            shrinkCount = 0,
            peakShrinkPct = 0,
            activeHintZones = emptyMap(),
            elapsedSeconds = 10
        )
        assertEquals(0, legacyLevel.clueHelperCount)
        assertTrue(legacyLevel.clueHelperRevealedIds.isEmpty())

        // Snapshot after 1 Clue Helper bought must keep Hint at 20c and Clue Helper at 80c on resume
        val withClueHelper = legacyLevel.copy(
            hintsUsed = 1,
            clueHelperCount = 1,
            clueHelperRevealedIds = setOf("t1")
        )
        val resumedState = GameUiState(
            session = withClueHelper.session,
            hintsUsed = withClueHelper.hintsUsed,
            clueHelperCount = withClueHelper.clueHelperCount,
            clueHelperRevealedIds = withClueHelper.clueHelperRevealedIds,
            revealerCount = withClueHelper.revealerCount
        )
        assertEquals(0, resumedState.highlighterCount)
        assertEquals(1, resumedState.clueHelperCount)
        assertEquals(setOf("t1"), resumedState.clueHelperRevealedIds)
        assertEquals(20, HuntCoinEconomy.nextLevelsHintCoinCost(resumedState.highlighterCount))
        assertEquals(80, HuntCoinEconomy.nextLevelsClueHelperCoinCost(resumedState.clueHelperCount))
        assertEquals(60, HuntCoinEconomy.nextLevelsRevealerCoinCost(resumedState.revealerCount))
    }

    @Test
    fun batchCatalog_allUnlockStatusesMatchesPerBatchUnlockStatus() {
        val storedStars = mapOf(
            1 to 5,
            2 to 4,
            100 to 5,
            101 to 3,
            150 to 5,
            200 to 4,
            201 to 5,
            9901 to 5,
            10_000 to 3
        )
        val completed = setOf(1, 2, 3, 100, 101, 150, 200, 201, 9901, 10_000)
        val unlockedBatches = 2

        val fastList = BatchCatalog.allUnlockStatuses(
            unlockedCampaignBatches = unlockedBatches,
            storedStars = storedStars,
            completedLevels = completed
        )
        val referenceList = BatchCatalog.allBatches().map { info ->
            BatchCatalog.unlockStatus(
                batchNumber = info.batchNumber,
                unlockedCampaignBatches = unlockedBatches,
                storedStars = storedStars,
                completedLevels = completed
            )
        }

        assertEquals(LevelSpec.MAX_CAMPAIGN_BATCHES, fastList.size)
        assertEquals(referenceList, fastList)
    }
}
