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
}
