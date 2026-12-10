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
}
