package com.example

import com.example.data.local.CuratedPassages
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.engine.SmartShrinkEngine
import com.example.domain.engine.TextCleaner
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import com.example.domain.model.ShrinkLevel
import com.example.domain.model.TargetDisplayMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PuzzleEngineTest {

    @Test
    fun cleanWikiExtract_removesHeadingsAndCitations() {
        val raw = """
            == History ==
            The observatory was built in 1892[1] near the southern ridge[citation needed].

            === Early Instruments ===
            Astronomers calibrated a brass meridian telescope[2][a] to measure planetary transits accurately.

            See also
            List of observatories
        """.trimIndent()

        val cleaned = TextCleaner.cleanWikiExtract(raw)
        assertFalse(cleaned.contains("== History =="))
        assertFalse(cleaned.contains("=== Early Instruments ==="))
        assertFalse(cleaned.contains("[1]"))
        assertFalse(cleaned.contains("[citation needed]"))
        assertFalse(cleaned.contains("See also"))
        assertTrue(cleaned.contains("The observatory was built in 1892"))
        assertTrue(cleaned.contains("brass meridian telescope"))
    }

    @Test
    fun puzzleGenerator_picksSingleBestFromSameRootGroup() {
        val body = """
            Astronomers observe distant nebulae through cooled infrared mirrors every autumn.
            Their patient observation reveals faint molecular filaments drifting slowly across dark cosmic clouds.
            Careful calibration of the spectrometer helps researchers decode shifting stellar spectra across galaxies.
            Meanwhile, sensitive detectors capture faint thermal echoes lingering beside newborn stars.
            Later measurements confirm how gravitational collapse shapes every emerging planetary system.
        """.trimIndent()

        val doc = PassageDocument(
            id = "root_test",
            title = "Root Test",
            subtitle = "Test",
            source = PassageSource.CURATED,
            theme = PassageTheme.ASTRONOMY,
            cleanedBody = body,
            wordCount = TextCleaner.countWords(body)
        )

        val session = PuzzleGenerator.buildSession(
            document = doc,
            levelSpec = LevelSpec.forCustomDifficulty(5, TargetDisplayMode.DIRECT),
            isJourneyMode = false
        )

        val pickedNorms = session.targetWords.map { it.normalizedWord }
        val observeCount = pickedNorms.count { it == "observe" || it == "observation" }
        assertTrue("Expected at most one word from observe/observation root", observeCount <= 1)
    }

    @Test
    fun smartShrink_preservesAllRemainingTargetWords() {
        val doc = CuratedPassages.all.first()
        val session = PuzzleGenerator.buildSession(
            document = doc,
            levelSpec = LevelSpec.forCustomDifficulty(3, TargetDisplayMode.DIRECT),
            isJourneyMode = true
        )

        val updatedTargets = session.targetWords.mapIndexed { idx, t ->
            if (idx == 0) t.copy(found = true) else t
        }
        val activeSession = session.copy(targetWords = updatedTargets)

        val condensed = SmartShrinkEngine.applyNextShrink(activeSession)
        val focused = SmartShrinkEngine.applyShrinkLevel(activeSession, ShrinkLevel.FOCUSED)

        val remainingWords = updatedTargets.filter { !it.found }.map { it.normalizedWord }.toSet()

        assertTrue(focused.visibleWordCount <= condensed.visibleWordCount)
        assertTrue(condensed.visibleWordCount <= activeSession.fullWordCount)

        for (word in remainingWords) {
            assertTrue(
                "Missing '$word' in condensed passage",
                condensed.visibleSentences.any { it.containsAnyWord(setOf(word)) }
            )
            assertTrue(
                "Missing '$word' in focused passage",
                focused.visibleSentences.any { it.containsAnyWord(setOf(word)) }
            )
        }
        assertEquals(ShrinkLevel.FOCUSED, focused.shrinkLevel)
    }

    @Test
    fun textCleaner_removesUrlsDomainsAndMarkdownLinks() {
        val raw = """
            Scientists at https://observatory.example.org/deep-space discovered a bright nebula (www.space-news.com/article).
            Read [the full survey](https://arxiv.org/abs/2401.12345) or check doi:10.1038/s41586-024-0001 for details.
            Additional observations from the southern array confirmed silicate dust grains along the spiral rim.
        """.trimIndent()

        val cleaned = TextCleaner.cleanCustomText(raw)
        assertFalse(cleaned.contains("https://"))
        assertFalse(cleaned.contains("www."))
        assertFalse(cleaned.contains("doi:"))
        assertTrue(cleaned.contains("the full survey"))
        assertTrue(cleaned.contains("silicate dust grains"))
    }

    @Test
    fun puzzleGenerator_neverListsTargetsInExactReadingOrder() {
        val doc = CuratedPassages.all.first()
        repeat(10) {
            val session = PuzzleGenerator.buildSession(
                document = doc,
                levelSpec = LevelSpec.forCustomDifficulty(6, TargetDisplayMode.DIRECT),
                isJourneyMode = false
            )
            val allTokens = session.allSentences.flatMap { it.tokens }.filter { it.isWord }
            val firstPositions = session.targetWords.map { target ->
                allTokens.indexOfFirst { it.normalizedWord == target.normalizedWord }
            }
            val strictlyAscending = firstPositions.zipWithNext().all { (a, b) -> a < b }
            assertFalse("Targets should never be strictly in passage reading order: $firstPositions", strictlyAscending)
        }
    }

    @Test
    fun offlineCampaign_smoothlyScalesFrom1000To20000Words() {
        assertEquals(1_000, LevelSpec.offlineCampaignWordCount(1))
        assertEquals(20_000, LevelSpec.offlineCampaignWordCount(10_000))
        val lv2500 = LevelSpec.offlineCampaignWordCount(2_500)
        val lv5000 = LevelSpec.offlineCampaignWordCount(5_000)
        val lv7500 = LevelSpec.offlineCampaignWordCount(7_500)
        assertTrue(lv2500 in 1_100..2_000)
        assertTrue(lv5000 in 2_800..4_200)
        assertTrue(lv7500 in 8_000..10_500)
        assertTrue(lv2500 < lv5000 && lv5000 < lv7500)
    }

    @Test
    fun offlineDummyLevels_generateExactLengthAndUniquePassages() {
        val doc1 = com.example.domain.engine.OfflineLevelsSource.generateDummyOfflinePassage(1, 1_000)
        val doc2 = com.example.domain.engine.OfflineLevelsSource.generateDummyOfflinePassage(2, 1_001)
        assertTrue("Expected ~1000+ words on Level 1, got ${doc1.wordCount}", doc1.wordCount >= 1_000)
        assertTrue("Expected ~1001+ words on Level 2, got ${doc2.wordCount}", doc2.wordCount >= 1_001)
        assertFalse("Level 1 and Level 2 passages should not repeat", doc1.cleanedBody == doc2.cleanedBody)
    }

    @Test
    fun preyDifficultyCurve_stepsEveryTenLevelsAndRisesFastEarly() {
        val lv1Spec = LevelSpec.forCampaignLevel(1)
        val lv100Spec = LevelSpec.forCampaignLevel(100)
        val lv5000Spec = LevelSpec.forCampaignLevel(5_000)
        val lv10000Spec = LevelSpec.forCampaignLevel(10_000)

        val lv1 = lv1Spec.difficultyProfile
        val lv10 = LevelSpec.forCampaignLevel(10).difficultyProfile
        val lv20 = LevelSpec.forCampaignLevel(20).difficultyProfile
        val lv100 = lv100Spec.difficultyProfile
        val lv500 = LevelSpec.forCampaignLevel(500).difficultyProfile
        val lv5000 = lv5000Spec.difficultyProfile
        val lv10000 = lv10000Spec.difficultyProfile

        assertTrue(lv1.difficultyScore < lv10.difficultyScore)
        assertTrue(lv10.difficultyScore < lv20.difficultyScore)
        assertTrue(lv20.difficultyScore < lv100.difficultyScore)
        assertTrue(lv100.difficultyScore < lv500.difficultyScore)
        assertTrue(lv500.difficultyScore < lv5000.difficultyScore)
        assertTrue(lv5000.difficultyScore <= lv10000.difficultyScore)
        assertTrue("Expected Level 500 to feel clearly harder than Level 1 (>=38 score)", lv500.difficultyScore >= 38)
        assertEquals(4, lv1.targetWordCount)
        assertTrue("Early levels must not spike to high target counts", lv100.targetWordCount <= 8)
        assertTrue("Mid levels should stay in mid count range", lv500.targetWordCount in 6..10)
        assertEquals(30, lv10000.targetWordCount)
        assertEquals(100, lv10000.difficultyScore)
        assertEquals(5, lv1Spec.minWordLength)
        assertEquals(5, lv100Spec.minWordLength)
        assertEquals(5, lv5000Spec.minWordLength)
        assertEquals(5, lv10000Spec.minWordLength)
        assertEquals(75, LevelSpec.MIN_UNLOCK_ACCURACY_PCT)
        assertEquals(2, LevelSpec.MAX_UNLOCK_HINTS)
        assertFalse(
            "Level 10 and Level 20 should not use identical clue/factor config",
            lv10.allowedClueKinds == lv20.allowedClueKinds &&
                lv10.targetWordCount == lv20.targetWordCount &&
                lv10.blankRevealRatio == lv20.blankRevealRatio
        )
    }

    @Test
    fun buildBlankedWord_protectsSuffixesAndScalesDownToFirstLetter() {
        val mediumCarefully = PuzzleGenerator.buildBlankedWord("carefully", 0.34f)
        assertTrue(mediumCarefully.startsWith("C "))
        assertFalse("Suffix -FULLY should remain hidden", mediumCarefully.endsWith("Y"))

        val brutal = PuzzleGenerator.buildBlankedWord("telescopic", 0.12f)
        assertEquals("T _ _ _ _ _ _ _ _ _", brutal)
    }

    @Test
    fun offlineLexicon_resolvesSynonymsAntonymsDefinitionsOffline() {
        val syn = com.example.domain.engine.OfflineLexicon.resolveOfflineClue(
            "ephemeral",
            com.example.domain.model.WordClueKind.SYNONYM
        )
        val ant = com.example.domain.engine.OfflineLexicon.resolveOfflineClue(
            "fragile",
            com.example.domain.model.WordClueKind.ANTONYM
        )
        val def = com.example.domain.engine.OfflineLexicon.resolveOfflineClue(
            "chronometer",
            com.example.domain.model.WordClueKind.DEFINITION
        )
        assertTrue(syn?.second?.contains("Fleeting") == true)
        assertTrue(ant?.second?.contains("Sturdy") == true)
        assertTrue(def?.second?.contains("clock", ignoreCase = true) == true)
    }

    @Test
    fun readingPreferences_initialBatchShows100AndTracksClears() {
        val initial = com.example.domain.model.ReadingPreferences()
        assertEquals(100, initial.visibleCampaignLevelEnd)
        assertEquals(1..100, initial.activeBatchRange)
        assertEquals(0, initial.clearedInActiveBatch)
        assertEquals(1, initial.nextRecommendedCampaignLevel)

        val partial = initial.copy(completedCampaignLevels = setOf(1, 2, 15, 99))
        assertEquals(4, partial.clearedInActiveBatch)
        assertEquals(3, partial.nextRecommendedCampaignLevel)
    }

    @Test
    fun resolveTappedTokenId_preventsNeighborBleedAndIgnoresBlankMargins() {
        val boxes = listOf(
            com.example.ui.screens.WordHitBox("tok_hello", left = 20f, top = 0f, right = 100f, bottom = 40f),
            com.example.ui.screens.WordHitBox("tok_world", left = 128f, top = 0f, right = 220f, bottom = 40f)
        )

        // Left edge of second word must strictly hit second word, never neighbor
        assertEquals("tok_world", com.example.ui.screens.resolveTappedTokenId(128.5f, 20f, boxes, maxTolerancePx = 24f))
        // Tap on trailing comma right after first word resolves to first word
        assertEquals("tok_hello", com.example.ui.screens.resolveTappedTokenId(106f, 20f, boxes, maxTolerancePx = 24f))
        // Tap in wide empty area past end of line returns null
        assertEquals(null, com.example.ui.screens.resolveTappedTokenId(360f, 20f, boxes, maxTolerancePx = 24f))
    }

    @Test
    fun tokenizePassage_preservesAccentedUnicodeWords() {
        val chunks = PuzzleGenerator.tokenizePassage("The café served naïve guests.")
        val wordTexts = chunks.flatMap { it.tokens }.filter { it.isWord }.map { it.text }
        assertEquals(listOf("The", "café", "served", "naïve", "guests"), wordTexts)
    }
}
