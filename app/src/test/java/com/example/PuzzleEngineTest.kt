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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
        assertEquals(80, LevelSpec.BATCH_UNLOCK_CLEAR_THRESHOLD)
        assertEquals(90, LevelSpec.PURE_READ_ACCURACY_THRESHOLD)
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
        assertTrue(syn?.second?.contains("(${"ephemeral".length})") == true)
        assertFalse(syn?.second?.contains("starts with", ignoreCase = true) == true)
        assertTrue(ant?.second?.contains("Sturdy") == true)
        assertTrue(ant?.second?.contains("(${"fragile".length})") == true)
        assertFalse(ant?.second?.contains("starts with", ignoreCase = true) == true)
        assertTrue(def?.second?.contains("clock", ignoreCase = true) == true)
        assertTrue(def?.second?.contains("(${"chronometer".length})") == true)
        assertFalse(def?.second?.contains("starts with", ignoreCase = true) == true)
    }

    @Test
    fun offlineLexicon_accuracyPrefersDefinitionOverLooseTruthSynonymWithLength() {
        val accuracyClue = com.example.domain.engine.OfflineLexicon.resolveOfflineClue(
            "accuracy",
            com.example.domain.model.WordClueKind.SYNONYM
        )
        assertEquals(com.example.domain.model.WordClueKind.DEFINITION, accuracyClue?.first)
        val text = accuracyClue?.second.orEmpty()
        assertFalse("Loose 'Truth' synonym should not override definition: $text", text.contains("Truth", ignoreCase = true))
        assertTrue("Expected word length '(8)' hint: $text", text.contains("(8)"))
        assertFalse("Clue must not expose 'starts with' hint: $text", text.contains("starts with", ignoreCase = true))
    }

    @Test
    fun wordClueEnricher_datamuseSynonymsShowTwoCloseMatchesWithLength() = kotlinx.coroutines.runBlocking {
        val mockClient = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url
                val body = when {
                    url.host == "api.datamuse.com" && url.queryParameter("rel_syn") == "clarivox" ->
                        """[{"word":"exactness","score":950},{"word":"precision","score":840},{"word":"weakword","score":40}]"""
                    else -> "[]"
                }
                okhttp3.Response.Builder()
                    .request(chain.request())
                    .protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val enricher = com.example.data.remote.WordClueEnricher(client = mockClient)
        val target = com.example.domain.model.TargetWord(
            id = "t_clarivox",
            word = "clarivox",
            normalizedWord = "clarivox",
            blankedDisplay = "c _ _ _ _ _ _ _",
            jumbledDisplay = "XOVLRCAI",
            contextClue = "Her ____ was never doubted.",
            clueKind = com.example.domain.model.WordClueKind.SYNONYM,
            clueDisplay = "Placeholder",
            sentenceIndices = setOf(0),
            found = false
        )
        val enriched = enricher.enrichTargets(listOf(target), emptyMap(), allowNetworkLookup = true).single()
        assertEquals(com.example.domain.model.WordClueKind.SYNONYM, enriched.clueKind)
        assertEquals("""Similar to "Exactness", "Precision" (8)""", enriched.clueDisplay)
    }

    @Test
    fun readingPreferences_initialBatchShows100AndTracksClears() {
        val initial = com.example.domain.model.ReadingPreferences()
        assertEquals(100, initial.visibleCampaignLevelEnd)
        assertEquals(1..100, initial.activeBatchRange)
        assertEquals(0, initial.clearedInActiveBatch)
        assertEquals(1, initial.nextRecommendedCampaignLevel)

        val partial = initial.copy(
            completedCampaignLevels = setOf(1, 2, 15, 99),
            pureReadCampaignLevels = setOf(1, 15)
        )
        assertEquals(4, partial.clearedInActiveBatch)
        assertEquals(2, partial.pureReadsInActiveBatch)
        assertEquals(3, partial.nextRecommendedCampaignLevel)
    }

    @Test
    fun huntCoinEconomy_scalesByDifficulty_appliesPureMultipliersAndReplayPenalty() {
        val eco = com.example.domain.model.HuntCoinEconomy
        assertEquals(100, eco.WELCOME_BONUS_COINS)
        assertEquals(2_500, eco.BATCH_EARLY_UNLOCK_COINS)
        assertEquals(1, eco.EXACT_REVEAL_DIAMOND_COST)
        assertEquals(50, eco.rewardForHuntDifficulty(0))
        assertEquals(142, eco.rewardForHuntDifficulty(4))
        assertEquals(280, eco.rewardForHuntDifficulty(10))
        assertEquals(50, eco.rewardForCampaignWordCount(1_000))
        assertEquals(140, eco.rewardForCampaignWordCount(5_000))
        assertEquals(280, eco.rewardForCampaignWordCount(20_000))

        // 0 hints + >=90% accuracy => 1.5 * 1.25 = 1.875x
        assertEquals(
            309,
            eco.rewardForCompletedSession(
                com.example.domain.model.GameMode.HUNT,
                PassageSource.CURATED,
                customLevel = 5,
                hintsUsed = 0,
                accuracyPct = 95
            )
        )
        // Using 1 hint removes x1.5, >=90% keeps x1.25
        assertEquals(
            206,
            eco.rewardForCompletedSession(
                com.example.domain.model.GameMode.HUNT,
                PassageSource.CURATED,
                customLevel = 5,
                hintsUsed = 1,
                accuracyPct = 92
            )
        )
        // Campaign 20,000w with hint & <90% accuracy => base 280
        assertEquals(
            280,
            eco.rewardForCompletedSession(
                com.example.domain.model.GameMode.LEVELS,
                PassageSource.OFFLINE_LEVEL,
                customLevel = 10_000,
                fullWordCount = 20_000,
                hintsUsed = 1,
                accuracyPct = 80
            )
        )
        // Anti-farm replay rule: 25% coins on already-cleared campaign level
        assertEquals(
            70,
            eco.rewardForCompletedSession(
                com.example.domain.model.GameMode.LEVELS,
                PassageSource.OFFLINE_LEVEL,
                customLevel = 10_000,
                fullWordCount = 20_000,
                hintsUsed = 1,
                accuracyPct = 80,
                isReplayOfClearedLevel = true
            )
        )
        // Daily Edition: 120 base + 20 * streak (capped +100)
        assertEquals(
            220,
            eco.rewardForCompletedSession(
                com.example.domain.model.GameMode.DAILY,
                PassageSource.NEWS,
                customLevel = 5,
                hintsUsed = 1,
                accuracyPct = 80,
                dailyStreak = 9
            )
        )
        // Custom pasted text stays strictly excluded
        assertEquals(
            0,
            eco.rewardForCompletedSession(
                com.example.domain.model.GameMode.HUNT,
                PassageSource.CUSTOM,
                customLevel = 10,
                hintsUsed = 0,
                accuracyPct = 100
            )
        )

        val prefs = com.example.domain.model.ReadingPreferences(
            unlockedCampaignBatches = 1,
            completedCampaignLevels = setOf(1, 2, 3),
            pureReadCampaignLevels = setOf(1, 3),
            coins = 250
        )
        assertEquals(1, prefs.activeBatchNumber)
        assertEquals(3, prefs.clearedInActiveBatch)
        assertEquals(2, prefs.pureReadsInActiveBatch)

        val batch2Prefs = prefs.copy(unlockedCampaignBatches = 2)
        assertEquals(2, batch2Prefs.activeBatchNumber)
        assertEquals(0, batch2Prefs.clearedInActiveBatch)
        assertEquals(0, batch2Prefs.pureReadsInActiveBatch)
    }

    @Test
    fun huntCoinEconomy_diamondsAndSevenDayCheckInStreakBoundaries() {
        val eco = com.example.domain.model.HuntCoinEconomy
        assertEquals(1_000, eco.COINS_PER_DIAMOND)
        assertEquals(listOf(50, 75, 100, 125, 150, 200, 200), eco.DAILY_CHECKIN_COINS)
        assertEquals(1, eco.DAILY_CHECKIN_DAY7_DIAMONDS)
        assertEquals(86_400_000L, eco.DAILY_CLAIM_COOLDOWN_MS)

        // Check-in streak progression, wrap after Day 7, and reset after >48h gap
        val base = 1_700_000_000_000L
        assertEquals(1, eco.nextCheckInDay(0, 0L, base))
        assertEquals(2, eco.nextCheckInDay(1, base, base + eco.DAILY_CLAIM_COOLDOWN_MS))
        assertEquals(7, eco.nextCheckInDay(6, base, base + eco.DAILY_CLAIM_COOLDOWN_MS))
        assertEquals(1, eco.nextCheckInDay(7, base, base + eco.DAILY_CLAIM_COOLDOWN_MS))
        assertEquals(1, eco.nextCheckInDay(4, base, base + eco.DAILY_STREAK_RESET_MS + 1L))
        assertEquals(50, eco.checkInCoinsForDay(1))
        assertEquals(200, eco.checkInCoinsForDay(7))
        assertEquals(0, eco.checkInDiamondsForDay(6))
        assertEquals(1, eco.checkInDiamondsForDay(7))

        val defaults = com.example.domain.model.ReadingPreferences()
        assertEquals(0, defaults.diamonds)
        assertEquals(0L, defaults.lastDailyCoinsClaimMs)

        // Never claimed before -> immediately claimable
        assertEquals(0L, eco.remainingDailyClaimCooldownMs(0L, 1_000_000L))
        assertTrue(eco.canClaimDailyCoins(0L, 1_000_000L))

        val lastClaim = 1_700_000_000_000L
        // 1 ms before 24h boundary -> blocked
        val justBefore = lastClaim + eco.DAILY_CLAIM_COOLDOWN_MS - 1L
        assertEquals(1L, eco.remainingDailyClaimCooldownMs(lastClaim, justBefore))
        assertFalse(eco.canClaimDailyCoins(lastClaim, justBefore))

        // Halfway through cooldown -> 12h remaining
        val halfway = lastClaim + (12L * 60L * 60L * 1_000L)
        assertEquals(12L * 60L * 60L * 1_000L, eco.remainingDailyClaimCooldownMs(lastClaim, halfway))
        assertFalse(eco.canClaimDailyCoins(lastClaim, halfway))

        // Exact 24h boundary and after -> allowed
        val exact = lastClaim + eco.DAILY_CLAIM_COOLDOWN_MS
        assertEquals(0L, eco.remainingDailyClaimCooldownMs(lastClaim, exact))
        assertTrue(eco.canClaimDailyCoins(lastClaim, exact))

        val after = exact + 5_000L
        assertEquals(0L, eco.remainingDailyClaimCooldownMs(lastClaim, after))
        assertTrue(eco.canClaimDailyCoins(lastClaim, after))

        // Clock skewed backwards -> clamped cleanly to max 24h
        assertEquals(eco.DAILY_CLAIM_COOLDOWN_MS, eco.remainingDailyClaimCooldownMs(lastClaim, lastClaim - 60_000L))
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
        // With verticalTolerancePx = 0f, taps in line spacing (above or below ink box) must return null
        assertEquals(null, com.example.ui.screens.resolveTappedTokenId(50f, 44f, boxes, maxTolerancePx = 10f, verticalTolerancePx = 0f))
        assertEquals(null, com.example.ui.screens.resolveTappedTokenId(50f, -2f, boxes, maxTolerancePx = 10f, verticalTolerancePx = 0f))
        // Small horizontal edge tap on the same line still resolves to the word
        assertEquals("tok_hello", com.example.ui.screens.resolveTappedTokenId(105f, 20f, boxes, maxTolerancePx = 10f, verticalTolerancePx = 0f))
    }

    @Test
    fun tokenizePassage_preservesAccentedUnicodeWords() {
        val chunks = PuzzleGenerator.tokenizePassage("The café served naïve guests.")
        val wordTexts = chunks.flatMap { it.tokens }.filter { it.isWord }.map { it.text }
        assertEquals(listOf("The", "café", "served", "naïve", "guests"), wordTexts)
    }

    @Test
    fun huntCoinEconomy_pureReadBadgeAndDirectDoublingHints() {
        val eco = com.example.domain.model.HuntCoinEconomy
        assertTrue(eco.isPureRead(hintsUsed = 0, accuracyPct = 90))
        assertTrue(eco.isPureRead(hintsUsed = 0, accuracyPct = 100))
        assertFalse(eco.isPureRead(hintsUsed = 0, accuracyPct = 89))
        assertFalse(eco.isPureRead(hintsUsed = 1, accuracyPct = 100))

        // 0 free hints: 25 -> 50 -> 100 -> 200 -> 400 -> 800 -> 1600 -> 3200 (uncapped)
        assertEquals(25, eco.nextHintCoinCost(0))
        assertEquals(50, eco.nextHintCoinCost(1))
        assertEquals(100, eco.nextHintCoinCost(2))
        assertEquals(200, eco.nextHintCoinCost(3))
        assertEquals(400, eco.nextHintCoinCost(4))
        assertEquals(800, eco.nextHintCoinCost(5))
        assertEquals(1600, eco.nextHintCoinCost(6))
        assertEquals(3200, eco.nextHintCoinCost(7))

        // Adaptive hint window clamped cleanly to 75..150 words
        assertEquals(75, SmartShrinkEngine.hintWindowWordsForPassage(1_000))
        assertEquals(120, SmartShrinkEngine.hintWindowWordsForPassage(2_000))
        assertEquals(150, SmartShrinkEngine.hintWindowWordsForPassage(20_000))
    }

    @Test
    fun smartShrink_compounding20Free10PaidStopsAtEssentialFloorAndOffCenter75WordHint() {
        val doc = com.example.domain.engine.OfflineLevelsSource.generateDummyOfflinePassage(1, 1_000)
        val session = PuzzleGenerator.buildSession(
            document = doc,
            levelSpec = LevelSpec.forCampaignLevel(1),
            isJourneyMode = true
        )

        val shrink1 = SmartShrinkEngine.applyNextShrink(session, shrinkCountUsed = 0)
        val shrink2 = SmartShrinkEngine.applyNextShrink(shrink1, shrinkCountUsed = 1)
        val shrink3 = SmartShrinkEngine.applyNextShrink(shrink2, shrinkCountUsed = 2)

        val ratio1 = shrink1.visibleWordCount.toDouble() / session.fullWordCount.toDouble()
        val ratio2 = shrink2.visibleWordCount.toDouble() / shrink1.visibleWordCount.toDouble()
        val ratio3 = shrink3.visibleWordCount.toDouble() / shrink2.visibleWordCount.toDouble()

        assertEquals(ShrinkLevel.CONDENSED, shrink1.shrinkLevel)
        assertEquals(ShrinkLevel.FOCUSED, shrink2.shrinkLevel)
        assertTrue("Expected free shrink 1 around 80% remaining, got $ratio1", ratio1 in 0.72..0.88)
        assertTrue("Expected paid shrink 1 around 90% of remaining, got $ratio2", ratio2 in 0.82..0.97)
        assertTrue("Expected paid shrink 2 around 90% of remaining, got $ratio3", ratio3 in 0.82..0.97)
        assertTrue(shrink2.visibleWordCount < shrink1.visibleWordCount)
        assertTrue(shrink3.visibleWordCount < shrink2.visibleWordCount)

        // Repeatedly shrinking stops cleanly once only target-containing sentences remain.
        var current = shrink3
        var used = 3
        var guard = 0
        while (SmartShrinkEngine.canShrinkMore(current) && guard < 100) {
            val next = SmartShrinkEngine.applyNextShrink(current, shrinkCountUsed = used)
            assertTrue(next.visibleSentences.size < current.visibleSentences.size)
            current = next
            used++
            guard++
        }
        assertFalse(SmartShrinkEngine.canShrinkMore(current))
        val targetWordsSet = session.targetWords.map { it.normalizedWord }.toSet()
        assertTrue(current.visibleSentences.all { it.containsAnyWord(targetWordsSet) })
        assertTrue(targetWordsSet.all { word -> current.visibleSentences.any { it.containsAnyWord(setOf(word)) } })

        // Verify 75-word hint window contains the target word and avoids dead center.
        val allWordTokens = session.visibleSentences.flatMap { it.tokens }.filter { it.isWord }
        val wordTokensById = allWordTokens.associateBy { it.id }
        val target = session.targetWords.first()
        val hintIds = SmartShrinkEngine.buildHintWindowTokenIds(
            visibleSentences = session.visibleSentences,
            targetNormalizedWord = target.normalizedWord,
            windowWordCount = SmartShrinkEngine.HINT_WINDOW_WORDS,
            seedKey = "test_seed_${target.id}"
        )
        val hintWordIndices = allWordTokens.mapIndexedNotNull { idx, tok -> if (tok.id in hintIds) idx else null }
        assertEquals(SmartShrinkEngine.HINT_WINDOW_WORDS, hintWordIndices.size)
        val targetPosInWindow = hintWordIndices.indexOfFirst { idx ->
            PuzzleGenerator.matchesTarget(target.normalizedWord, allWordTokens[idx].normalizedWord)
        }
        assertTrue("Target word '${target.normalizedWord}' must be inside hint window", targetPosInWindow >= 0)
        val centerPos = (SmartShrinkEngine.HINT_WINDOW_WORDS - 1) / 2
        if (hintWordIndices.first() > 15 && hintWordIndices.last() < allWordTokens.lastIndex - 15) {
            assertTrue(
                "Expected off-center placement, got position $targetPosInWindow (center=$centerPos)",
                kotlin.math.abs(targetPosInWindow - centerPos) > 5
            )
        }
    }

    @Test
    fun puzzleGenerator_pncReplayGivesDisjointWordsThenFreshCombinations() {
        val doc = com.example.domain.engine.OfflineLevelsSource.generateDummyOfflinePassage(1, 1_000)
        val spec = LevelSpec.forCampaignLevel(1)

        val attemptWordSets = (0 until 15).map { attempt ->
            val session = PuzzleGenerator.buildSession(
                document = doc,
                levelSpec = spec,
                isJourneyMode = true,
                attemptIndex = attempt
            )
            assertEquals(spec.targetWordCount, session.targetWords.size)
            assertTrue(session.targetWords.all { it.normalizedWord.length >= spec.minWordLength })
            session.targetWords.map { it.normalizedWord }.toSet()
        }

        // First 10 consecutive attempts on a 1,000-word passage must have zero overlapping words
        val seenEarly = mutableSetOf<String>()
        for (i in 0 until 10) {
            for (word in attemptWordSets[i]) {
                assertTrue("Word '$word' repeated too early on attempt $i", seenEarly.add(word))
            }
        }
        // Every attempt produces a distinct combination set
        assertEquals(attemptWordSets.size, attemptWordSets.distinct().size)
    }

    @Test
    fun puzzleGenerator_pncReplayCyclesDynamicallyOnSmallerPassages() {
        val doc = CuratedPassages.all.first()
        val spec = LevelSpec.forCustomDifficulty(3, TargetDisplayMode.DIRECT)

        val attemptWordSets = (0 until 12).map { attempt ->
            val session = PuzzleGenerator.buildSession(
                document = doc,
                levelSpec = spec,
                isJourneyMode = false,
                attemptIndex = attempt
            )
            assertEquals(spec.targetWordCount, session.targetWords.size)
            session.targetWords.map { it.normalizedWord }.toSet()
        }

        // Attempt 0 and Attempt 1 should have no overlap
        assertTrue(
            "Expected attempt 0 and attempt 1 to use different words",
            attemptWordSets[0].intersect(attemptWordSets[1]).isEmpty()
        )
        // Across 12 attempts spanning multiple dynamic cycles, P&C avoids repeating exact combinations
        assertTrue(
            "Expected fresh P&C combinations across cycles, got ${attemptWordSets.distinct().size}",
            attemptWordSets.distinct().size >= 10
        )
    }

    @Test
    fun wordSwarmGenerator_producesMixedLengthsAndRotatesViaPnC() {
        val generator = com.example.domain.engine.WordSwarmGenerator(context = null)
        val spec = LevelSpec.forCustomDifficulty(5, TargetDisplayMode.MIXED)

        val doc0 = generator.generateDocument(spec, attemptIndex = 0)
        val doc1 = generator.generateDocument(spec, attemptIndex = 1)

        assertEquals(PassageTheme.WORD_SWARM, doc0.theme)
        assertTrue("Expected >= 1,000 words in Word Swarm, got ${doc0.wordCount}", doc0.wordCount >= 1_000)
        assertFalse("Consecutive Word Swarm plays should rotate words via P&C", doc0.cleanedBody == doc1.cleanedBody)

        val words0 = doc0.cleanedBody.split(Regex("""\s+"""))
            .map { PuzzleGenerator.normalizeWord(it) }
            .filter { it.isNotEmpty() }
        assertTrue("Word Swarm should include 3-4 letter words", words0.any { it.length in 3..4 })
        assertTrue("Word Swarm should include 7+ letter words", words0.any { it.length >= 7 })
    }

    @Test
    fun puzzleGenerator_wordSwarmAllowsShortWordsExcludesStopWordsAndAvoidsContextClues() {
        val generator = com.example.domain.engine.WordSwarmGenerator(context = null)
        val spec = LevelSpec.forCustomDifficulty(10, TargetDisplayMode.MIXED)
        val doc = generator.generateDocument(spec, attemptIndex = 0)

        val session0 = PuzzleGenerator.buildSession(
            document = doc,
            levelSpec = spec,
            isJourneyMode = false,
            attemptIndex = 0
        )
        val session1 = PuzzleGenerator.buildSession(
            document = doc,
            levelSpec = spec,
            isJourneyMode = false,
            attemptIndex = 1
        )

        assertEquals(spec.targetWordCount, session0.targetWords.size)
        assertTrue(
            "All Word Swarm targets should be >= 3 letters and non-stopwords",
            session0.targetWords.all {
                it.normalizedWord.length >= 3 &&
                    it.normalizedWord !in com.example.domain.engine.WordSwarmGenerator.swarmStopWords
            }
        )
        assertFalse(
            "Word Swarm should not assign CONTEXT clues",
            session0.targetWords.any { it.clueKind == com.example.domain.model.WordClueKind.CONTEXT }
        )
        assertTrue(
            "Replaying same Word Swarm board should rotate targets via P&C",
            session0.targetWords.map { it.normalizedWord }.toSet() !=
                session1.targetWords.map { it.normalizedWord }.toSet()
        )
    }

    @Test
    fun puzzleGenerator_threeLetterBlankAndScrambleWorkCorrectly() {
        val blanked = PuzzleGenerator.buildBlankedWord("orb", revealRatio = 0.34f)
        assertEquals("O _ _", blanked)
        val scrambled = PuzzleGenerator.scrambleWord("orb")
        assertFalse("3-letter scramble should differ from original order", scrambled.replace(" ", "") == "ORB")
    }

    @Test
    fun offlineLexicon_supportsShortVividWordsForWordSwarm() {
        val entry = com.example.domain.engine.OfflineLexicon.entryFor("crux")
        assertTrue(entry != null && entry.definition != null && entry.synonym != null)
        assertTrue(com.example.domain.engine.OfflineLexicon.allKnownWords().any { it.length == 3 })
    }

    @Test
    fun offlineLexicon_loadsWordNetResolvesLemmasAndProtectsAgainstSpoilers() {
        val lexicon = com.example.domain.engine.OfflineLexicon
        val wnSize = lexicon.wordNetSize()
        assertTrue("Expected >= 60,000 WordNet entries, got $wnSize", wnSize >= 60_000)

        val nebula = lexicon.entryFor("nebula")
        val planet = lexicon.entryFor("planet")
        val luminescent = lexicon.entryFor("luminescent")
        assertTrue(nebula?.definition?.isNotBlank() == true && nebula.partOfSpeech != null)
        assertTrue(planet?.definition?.isNotBlank() == true && planet.partOfSpeech != null)
        assertTrue(luminescent?.definition?.isNotBlank() == true)

        val observed = lexicon.entryFor("observed")
        val stories = lexicon.entryFor("stories")
        val silently = lexicon.entryFor("silently")
        val arm = lexicon.entryFor("arm")
        val arms = lexicon.entryFor("arms")
        val hydrogen = lexicon.entryFor("hydrogen")
        val gravity = lexicon.entryFor("gravity")
        assertTrue("Expected lemma lookup for 'observed'", observed?.definition?.isNotBlank() == true)
        assertTrue("Expected lemma lookup for 'stories'", stories?.definition?.isNotBlank() == true)
        assertTrue("Expected lemma lookup for 'silently'", silently?.definition?.isNotBlank() == true)
        assertTrue("Expected offline entry for 'arm'", arm?.definition?.isNotBlank() == true)
        assertTrue("Expected offline lemma lookup for 'arms'", arms?.definition?.isNotBlank() == true)
        assertTrue("Expected offline entry for 'hydrogen'", hydrogen?.definition?.isNotBlank() == true)
        assertTrue("Expected offline entry for 'gravity'", gravity?.definition?.isNotBlank() == true)

        val sampleWords = listOf("planet", "nebula", "ancient", "observed", "glacier", "chronometer")
        val kinds = listOf(
            com.example.domain.model.WordClueKind.DEFINITION,
            com.example.domain.model.WordClueKind.SYNONYM,
            com.example.domain.model.WordClueKind.ANTONYM
        )
        for (word in sampleWords) {
            val root = PuzzleGenerator.canonicalRoot(word)
            for (kind in kinds) {
                val clue = lexicon.resolveOfflineClue(word, kind) ?: continue
                val clueLower = clue.second.lowercase()
                assertFalse(
                    "Clue for '$word' leaked target word: ${clue.second}",
                    Regex("\\b${Regex.escape(word)}\\b").containsMatchIn(clueLower)
                )
                if (root.length >= 4 && clue.first != com.example.domain.model.WordClueKind.DEFINITION) {
                    assertFalse(
                        "Clue for '$word' leaked root '$root': ${clue.second}",
                        clueLower.contains(root)
                    )
                }
            }
        }
    }

    @Test
    fun textCleaner_cleanLevelPassageRemovesWikiAndNewsBoilerplate() {
        val raw = """
            == History ==
            Deep space interferometry revealed faint dust ribbons[1] drifting around young stars (https://observatory.example.org/survey).

            See also
            List of space observatories

            References
            Smith, J. (2025). Infrared Sky Surveys.

            External links
            Official telescope archive

            Archived from the original on May 4, 2025.

            Retrieved June 10, 2025.
        """.trimIndent()

        val cleaned = TextCleaner.cleanLevelPassage(raw)
        assertTrue(cleaned.contains("Deep space interferometry revealed faint dust ribbons"))
        assertFalse(cleaned.contains("== History =="))
        assertFalse(cleaned.contains("[1]"))
        assertFalse(cleaned.contains("https://"))
        assertFalse(cleaned.contains("See also"))
        assertFalse(cleaned.contains("References"))
        assertFalse(cleaned.contains("External links"))
        assertFalse(cleaned.contains("Archived from"))
        assertFalse(cleaned.contains("Retrieved June"))
    }

    @Test
    fun splitSentencesIntoReadingChunks_chunksGiantParagraphAndTracksShrinkGaps() {
        val singleGiantParagraph = (1..13).joinToString(" ") { idx ->
            "Sentence number $idx explores a bright cosmic observatory under clear mountain skies."
        } + "\n\n" + "Paragraph two begins fresh observational records near the ridge."

        val sentences = PuzzleGenerator.tokenizePassage(singleGiantParagraph)
        val chunks = com.example.ui.screens.splitSentencesIntoReadingChunks(sentences, maxSentencesPerChunk = 5)

        // 13 sentences in paragraph 0 => chunks of size <= 5 (balanced 4+4+4+1 or 5+5+3), plus 1 chunk for paragraph 1
        val para0Chunks = chunks.dropLast(1)
        assertTrue(para0Chunks.all { it.sentences.size <= 5 })
        assertEquals(13, para0Chunks.sumOf { it.sentences.size })
        assertFalse("First chunk should not have startsNewParagraph", chunks.first().startsNewParagraph)
        assertTrue(
            "Intra-paragraph chunks should not mark startsNewParagraph",
            para0Chunks.drop(1).none { it.startsNewParagraph }
        )
        assertTrue("Second paragraph chunk should mark startsNewParagraph", chunks.last().startsNewParagraph)

        // Simulate Smart Shrink dropping sentences 2..5
        val shrunkSentences = sentences.filter { it.index !in 2..5 }
        val shrunkChunks = com.example.ui.screens.splitSentencesIntoReadingChunks(shrunkSentences, maxSentencesPerChunk = 5)
        assertTrue(
            "Expected shrink gap marker before the sentence following skipped indices",
            shrunkChunks.any { it.hasShrinkGapBefore } ||
                shrunkChunks.any { block ->
                    block.sentences.zipWithNext().any { (a, b) -> b.index > a.index + 1 }
                }
        )
    }

    @Test
    fun wordClueEnricher_resolvesArmHydrogenGravityOffline() = kotlinx.coroutines.test.runTest {
        val enricher = com.example.data.remote.WordClueEnricher()
        for (word in listOf("arm", "arms", "hydrogen", "gravity")) {
            val state = enricher.lookupWordMeaning(word)
            assertTrue("Expected Ready state offline for '$word', got $state", state is com.example.data.remote.WordMeaningState.Ready)
            val ready = state as com.example.data.remote.WordMeaningState.Ready
            assertTrue("Expected non-blank definition for '$word'", ready.definition.isNotBlank())
            assertTrue("Expected offline flag for '$word'", ready.isOffline)
        }
    }

    @Test
    fun huntTopicsCatalog_andSeparateLoremGibberishGeneratorsWorkCleanly() {
        assertTrue(com.example.domain.engine.HuntTopicsCatalog.all.size >= 24)
        assertTrue(
            com.example.domain.engine.HuntTopicsCatalog.all.all {
                it.title.isNotBlank() && it.keywords.isNotEmpty()
            }
        )

        val spec = LevelSpec.forCustomDifficulty(4, TargetDisplayMode.MIXED, PassageTheme.LOREM_IPSUM)
        val gibSpec = LevelSpec.forCustomDifficulty(4, TargetDisplayMode.MIXED, PassageTheme.GIBBERISH)
        val loremDoc = com.example.domain.engine.LoremScrambleGenerator.generateLoremDocument(spec)
        val loremDoc2 = com.example.domain.engine.LoremScrambleGenerator.generateLoremDocument(spec)
        val gibberishDoc = com.example.domain.engine.LoremScrambleGenerator.generateGibberishDocument(gibSpec)

        assertEquals(PassageTheme.LOREM_IPSUM, loremDoc.theme)
        assertEquals(PassageTheme.GIBBERISH, gibberishDoc.theme)
        assertTrue(loremDoc.handcraftedClues.isEmpty())
        assertTrue(gibberishDoc.handcraftedClues.isEmpty())
        assertFalse(loremDoc.cleanedBody.startsWith("Lorem ipsum", ignoreCase = true))
        val firstLine1 = loremDoc.cleanedBody.substringBefore('.')
        val firstLine2 = loremDoc2.cleanedBody.substringBefore('.')
        assertTrue("Expected fresh Lorem first lines, got identical '$firstLine1'", firstLine1 != firstLine2)

        val loremSession = PuzzleGenerator.buildSession(loremDoc, spec, isJourneyMode = false)
        val gibberishSession = PuzzleGenerator.buildSession(gibberishDoc, gibSpec, isJourneyMode = false)
        assertEquals(spec.targetWordCount, loremSession.targetWords.size)
        assertEquals(gibSpec.targetWordCount, gibberishSession.targetWords.size)

        val allowedPnCClues = setOf(
            com.example.domain.model.WordClueKind.DIRECT,
            com.example.domain.model.WordClueKind.BLANKS,
            com.example.domain.model.WordClueKind.CONTEXT
        )
        assertTrue(loremSession.targetWords.all { it.clueKind in allowedPnCClues })
        assertTrue(gibberishSession.targetWords.all { it.clueKind in allowedPnCClues })

        // Verify natural 1-2 letter prose texture & 2-4x session repeats without picking 1-2 letter prey
        val loremWords = loremSession.allSentences.flatMap { it.tokens }.filter { it.isWord }.map { it.normalizedWord }
        assertTrue("Expected 1-2 letter filler words in Lorem prose", loremWords.any { it.length <= 2 })
        val freqMap = loremWords.groupingBy { it }.eachCount()
        assertTrue("Expected natural 2+ repeats in Lorem session vocab", freqMap.values.any { it >= 2 })
        assertTrue("Never pick 1-2 letter words as prey", loremSession.targetWords.none { it.normalizedWord.length <= 2 })
        assertTrue("Never pick 1-2 letter words as prey in Gibberish", gibberishSession.targetWords.none { it.normalizedWord.length <= 2 })
    }

    @Test
    fun huntDifficultyCurves_andPnCLoremGibberishRulesHold() {
        // Level 0 baseline across every point: 4 DIRECT prey words
        val tracks = listOf(
            LevelSpec.forCustomDifficulty(0, TargetDisplayMode.MIXED, PassageTheme.WORD_SWARM, isCustomParagraph = false),
            LevelSpec.forCustomDifficulty(0, TargetDisplayMode.MIXED, PassageTheme.ASTRONOMY, isCustomParagraph = false),
            LevelSpec.forCustomDifficulty(0, TargetDisplayMode.MIXED, PassageTheme.LOREM_IPSUM, isCustomParagraph = false),
            LevelSpec.forCustomDifficulty(0, TargetDisplayMode.MIXED, PassageTheme.GIBBERISH, isCustomParagraph = false),
            LevelSpec.forCustomDifficulty(0, TargetDisplayMode.MIXED, PassageTheme.MIXED, isCustomParagraph = true)
        )
        for (lv0 in tracks) {
            assertEquals(0, lv0.levelNumber)
            assertEquals(4, lv0.targetWordCount)
            assertEquals(listOf(com.example.domain.model.WordClueKind.DIRECT), lv0.allowedClueKinds)
        }

        // Level 10 caps: 15 prey words & 5,000 generated passage words; custom user text stays untruncated
        val lorem10 = LevelSpec.forCustomDifficulty(10, TargetDisplayMode.MIXED, PassageTheme.LOREM_IPSUM)
        val gib10 = LevelSpec.forCustomDifficulty(10, TargetDisplayMode.MIXED, PassageTheme.GIBBERISH)
        val swarm10 = LevelSpec.forCustomDifficulty(10, TargetDisplayMode.MIXED, PassageTheme.WORD_SWARM)
        val custom10 = LevelSpec.forCustomDifficulty(10, TargetDisplayMode.MIXED, PassageTheme.MIXED, isCustomParagraph = true)

        assertEquals(15, lorem10.targetWordCount)
        assertEquals(5_000, lorem10.maxPassageWords)
        assertEquals(15, gib10.targetWordCount)
        assertEquals(5_000, gib10.maxPassageWords)
        assertEquals(15, swarm10.targetWordCount)
        assertEquals(5_000, swarm10.maxPassageWords)
        assertEquals(15, custom10.targetWordCount)
        assertTrue(custom10.maxPassageWords >= 20_000)

        // Check strict clue exclusion for Lorem & Gibberish even at Lv 10
        val forbiddenSemantic = setOf(
            com.example.domain.model.WordClueKind.SYNONYM,
            com.example.domain.model.WordClueKind.ANTONYM,
            com.example.domain.model.WordClueKind.DEFINITION,
            com.example.domain.model.WordClueKind.JUMBLED,
            com.example.domain.model.WordClueKind.RHYME
        )
        assertTrue(lorem10.allowedClueKinds.none { it in forbiddenSemantic })
        assertTrue(gib10.allowedClueKinds.none { it in forbiddenSemantic })

        // Verify Lv 10 5,000-word generation & unique target selection in Lorem + Gibberish + Word Swarm
        val gibDoc10 = com.example.domain.engine.LoremScrambleGenerator.generateGibberishDocument(gib10)
        assertTrue("Expected ~5000w gibberish doc, got ${gibDoc10.wordCount}", gibDoc10.wordCount in 4_950..5_000)
        val gibSession10 = PuzzleGenerator.buildSession(gibDoc10, gib10, isJourneyMode = false)
        assertEquals(15, gibSession10.targetWords.size)
        assertTrue(gibSession10.targetWords.none { it.clueKind in forbiddenSemantic })

        // Verify unique blank disambiguation on Lorem/Gibberish
        val loremDoc10 = com.example.domain.engine.LoremScrambleGenerator.generateLoremDocument(lorem10)
        assertTrue("Expected ~5000w lorem doc, got ${loremDoc10.wordCount}", loremDoc10.wordCount in 4_950..5_000)
        val loremSession10 = PuzzleGenerator.buildSession(loremDoc10, lorem10, isJourneyMode = false)
        assertEquals(15, loremSession10.targetWords.size)
        assertTrue(loremSession10.targetWords.none { it.clueKind in forbiddenSemantic })

        val allTokensNorm = loremSession10.allSentences.flatMap { it.tokens }
            .filter { it.isWord }
            .map { it.normalizedWord }
            .distinct()
        for (t in loremSession10.targetWords.filter { it.clueKind == com.example.domain.model.WordClueKind.BLANKS }) {
            val maskSlots = t.blankedDisplay.split(' ')
            assertEquals(t.normalizedWord.length, maskSlots.size)
            val matches = allTokensNorm.filter { cand ->
                cand.length == t.normalizedWord.length &&
                    maskSlots.indices.all { i -> maskSlots[i] == "_" || maskSlots[i].equals(cand[i].toString(), ignoreCase = true) }
            }
            assertEquals("Blank pattern ${t.blankedDisplay} matched multiple words: $matches", 1, matches.size)
        }

        // Verify Meaningful Words scales cleanly to 5,000w at Lv 10 and avoids alphabetical first-letter clustering
        val swarmDoc10 = com.example.domain.engine.WordSwarmGenerator().generateDocument(swarm10)
        assertTrue("Expected ~5000w swarm doc, got ${swarmDoc10.wordCount}", swarmDoc10.wordCount in 4_900..5_050)
        val swarmSession10 = PuzzleGenerator.buildSession(swarmDoc10, swarm10, isJourneyMode = false)
        assertEquals(15, swarmSession10.targetWords.size)
        val distinctInitials = swarmSession10.targetWords.map { it.normalizedWord.first() }.toSet()
        assertTrue("Expected diverse non-alphabetical initials across Meaningful Words targets, got $distinctInitials", distinctInitials.size >= 6)
    }

    @Test
    fun textCleaner_stripsWikiHeadingsCastAndRssHtml() {
        val rawWiki = """
            Solar observation instruments evolved dramatically across the nineteenth century as glassmakers refined lens clarity and brass tracking mounts.

            == History ==
            Observatories perched atop dry mountain ridges reduced atmospheric shimmer during long photographic exposures of distant nebulae.

            === Cast ===
            John Smith as Astronomer
            Clara Vance as Observatory Director

            == Track listing ==
            1. Dawn Telescope Overture
            2. Nebula Drift

            == References ==
            Available at https://example.org/ref [1]
        """.trimIndent()

        val cleanedWiki = com.example.domain.engine.TextCleaner.cleanWikiExtract(rawWiki, maxWords = 500)
        assertTrue(cleanedWiki.contains("Solar observation instruments"))
        assertTrue(cleanedWiki.contains("Observatories perched atop dry mountain ridges"))
        assertFalse("Should strip == History == heading", cleanedWiki.contains("History"))
        assertFalse("Should drop Cast section entirely", cleanedWiki.contains("John Smith"))
        assertFalse("Should drop Track listing section entirely", cleanedWiki.contains("Dawn Telescope Overture"))
        assertFalse("Should drop References section", cleanedWiki.contains("Available at"))

        val rawRssHtml = "<p>Scientists announced &amp; confirmed fresh volcanic ridges beneath icy moons today. <a href=\"https://example.com\">Continue reading...</a></p><p>Follow-up orbital radar scans will map deeper subsurface oceans next autumn across the outer system.</p>"
        val cleanedNews = com.example.domain.engine.TextCleaner.cleanNewsSummaryOrArticle(rawRssHtml, maxWords = 500)
        assertTrue(cleanedNews.contains("Scientists announced & confirmed"))
        assertTrue(cleanedNews.contains("Follow-up orbital radar scans"))
        assertFalse(cleanedNews.contains("<p>"))
        assertFalse(cleanedNews.contains("Continue reading"))

        val topNewsTopic = com.example.domain.engine.HuntNewsCatalog.byId("news_top_headlines")
        assertEquals("Top Headlines", topNewsTopic.title)
        assertTrue(com.example.domain.engine.HuntTopicsCatalog.all.size >= 48)
        assertTrue(com.example.domain.engine.HuntNewsCatalog.all.size >= 24)
        assertTrue(com.example.domain.engine.HuntTopicsCatalog.all.all { it.keywords.isNotEmpty() })
        assertTrue(com.example.domain.engine.HuntNewsCatalog.all.all { it.fallbackKeywords.isNotEmpty() })
    }

    @Test
    fun offlineLexicon_cmudictRhymesAndFrequencyRarityWorkOffline() {
        val lexicon = com.example.domain.engine.OfflineLexicon
        assertTrue("Expected >= 75,000 CMUdict rhyme words, got ${lexicon.rhymeIndexSize()}", lexicon.rhymeIndexSize() >= 75_000)
        assertTrue("Expected >= 75,000 frequency-ranked words, got ${lexicon.frequencyIndexSize()}", lexicon.frequencyIndexSize() >= 75_000)

        // Real rhymes resolved 100% offline for words beyond curated entries
        for (word in listOf("planet", "ocean", "observed", "stories", "ephemeral", "telescope", "astronomy", "curiosity", "gravity")) {
            assertTrue("Expected offline RHYME support for '$word'", lexicon.supportsClueKindOffline(word, com.example.domain.model.WordClueKind.RHYME))
            val resolved = lexicon.resolveOfflineClue(word, com.example.domain.model.WordClueKind.RHYME)
            assertEquals("Expected RHYME clue kind for '$word'", com.example.domain.model.WordClueKind.RHYME, resolved?.first)
            val clueText = resolved?.second.orEmpty().lowercase()
            assertFalse("Rhyme clue leaked '$word': $clueText", clueText.contains(word))
            assertTrue("Expected 'Rhymes with' formatting: $clueText", clueText.startsWith("rhymes with"))
        }

        // Frequency-based rarity accurately treats long everyday words as COMMON and rare short words as RARE_LITERARY
        assertEquals(com.example.domain.engine.VocabRarity.COMMON, lexicon.rarityOf("everything"))
        assertEquals(com.example.domain.engine.VocabRarity.COMMON, lexicon.rarityOf("understand"))
        assertEquals(com.example.domain.engine.VocabRarity.COMMON, lexicon.rarityOf("mountain"))
        assertEquals(com.example.domain.engine.VocabRarity.STANDARD, lexicon.rarityOf("barometer"))
        assertEquals(com.example.domain.engine.VocabRarity.RARE_LITERARY, lexicon.rarityOf("astrolabe"))
        assertEquals(com.example.domain.engine.VocabRarity.RARE_LITERARY, lexicon.rarityOf("chiaroscuro"))
        assertEquals(com.example.domain.engine.VocabRarity.RARE_LITERARY, lexicon.rarityOf("ephemeral"))
    }

    @Test
    fun shortCustomParagraph_highDifficultyMaintainsClueHardnessAndRotatesPrey() {
        // Short 52-word paragraph with mostly 4-6 letter everyday words (very few >=7 letter words)
        val shortBody = """
            Early morning mist drifted over quiet green hills while birds woke near a stone bridge.
            Boats slid past wooden docks under pale clouds, and warm bread cooled inside a small shop.
            Two boys ran down damp steps toward clear water, carrying bright lanterns before noon arrived.
        """.trimIndent()
        val doc = PassageDocument(
            id = "custom_short_test",
            title = "Short Custom",
            subtitle = "Custom",
            source = PassageSource.CUSTOM,
            theme = PassageTheme.MIXED,
            cleanedBody = shortBody,
            wordCount = TextCleaner.countWords(shortBody)
        )

        val lv10Spec = LevelSpec.forCustomDifficulty(
            customLevel = 10,
            displayMode = TargetDisplayMode.MIXED,
            theme = PassageTheme.MIXED,
            isCustomParagraph = true
        )
        val attempt0 = PuzzleGenerator.buildSession(doc, lv10Spec, isJourneyMode = false, attemptIndex = 0)
        val attempt1 = PuzzleGenerator.buildSession(doc, lv10Spec, isJourneyMode = false, attemptIndex = 1)

        // Should fill target count via length fallback rather than starving at only the few 7+ letter words
        assertEquals(lv10Spec.targetWordCount, attempt0.targetWords.size)
        assertEquals(lv10Spec.targetWordCount, attempt1.targetWords.size)
        // High difficulty on short paragraph must NEVER drop down to DIRECT clues
        assertTrue(attempt0.targetWords.none { it.clueKind == com.example.domain.model.WordClueKind.DIRECT })
        assertTrue(attempt1.targetWords.none { it.clueKind == com.example.domain.model.WordClueKind.DIRECT })
        // Successive attempts on the same short paragraph should rotate prey words or clue types
        val sig0 = attempt0.targetWords.map { "${it.normalizedWord}:${it.clueKind}" }.toSet()
        val sig1 = attempt1.targetWords.map { "${it.normalizedWord}:${it.clueKind}" }.toSet()
        assertFalse("Expected P&C attempt 1 to differ from attempt 0: $sig0", sig0 == sig1)
    }

    @Test
    fun wordClueEnricher_observeWordMeaningEmitsStructuredOfflinePreview() = kotlinx.coroutines.test.runTest {
        // Empty fake client forces immediate network failure so test stays deterministic & offline
        val offlineClient = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                throw java.io.IOException("Simulated offline mode for ${chain.request().url}")
            }
            .build()
        val enricher = com.example.data.remote.WordClueEnricher(client = offlineClient)
        val emissions = mutableListOf<com.example.data.remote.WordMeaningState>()
        enricher.observeWordMeaning("gravity").collect { emissions.add(it) }

        assertTrue("Expected at least 2 emissions (refreshing preview + final), got ${emissions.size}", emissions.size >= 2)
        val first = emissions.first() as com.example.data.remote.WordMeaningState.Ready
        val finalState = emissions.last() as com.example.data.remote.WordMeaningState.Ready

        assertTrue(first.isRefreshingDetails)
        assertFalse(finalState.isRefreshingDetails)
        assertEquals("OFFLINE", finalState.sourceLabel)
        assertTrue(finalState.isOffline)
        assertTrue(finalState.meanings.isNotEmpty())
        assertTrue(finalState.meanings.first().senses.isNotEmpty())
        assertTrue(finalState.definition.isNotBlank())
    }

    @Test
    fun wordClueEnricher_parsesRichMultiSenseDictionaryEntry() {
        val sampleJson = """
            [
              {
                "word": "spring",
                "phonetic": "/spɹɪŋ/",
                "meanings": [
                  {
                    "partOfSpeech": "noun",
                    "synonyms": ["coil", "fountainhead"],
                    "antonyms": ["winter"],
                    "definitions": [
                      {
                        "definition": "the season between winter and summer when plants begin to grow.",
                        "example": "wildflowers bloom every spring across the valley.",
                        "synonyms": ["springtime"],
                        "antonyms": []
                      },
                      {
                        "definition": "a resilient elastic device that stores mechanical energy.",
                        "example": "the old mattress had a broken spring.",
                        "synonyms": ["coil"],
                        "antonyms": []
                      }
                    ]
                  },
                  {
                    "partOfSpeech": "verb",
                    "synonyms": ["leap", "bound"],
                    "antonyms": [],
                    "definitions": [
                      {
                        "definition": "move or jump suddenly or rapidly upward or forward.",
                        "example": "she sprang out of her chair to greet them."
                      }
                    ]
                  }
                ]
              }
            ]
        """.trimIndent()

        val enricher = com.example.data.remote.WordClueEnricher()
        val parsed = enricher.parseDictionaryApiJson(sampleJson, "Spring")
        assertNotNull("Expected parsed Ready state", parsed)
        val ready = parsed!!

        assertEquals("Spring", ready.word)
        assertEquals("/spɹɪŋ/", ready.phonetic)
        assertEquals("DICTIONARY", ready.sourceLabel)
        assertFalse(ready.isOffline)
        assertEquals(2, ready.meanings.size)

        val nounGroup = ready.meanings[0]
        assertEquals("Noun", nounGroup.partOfSpeech)
        assertEquals(2, nounGroup.senses.size)
        assertTrue(nounGroup.senses[0].definition.startsWith("The season"))
        assertEquals("Wildflowers bloom every spring across the valley.", nounGroup.senses[0].example)

        val verbGroup = ready.meanings[1]
        assertEquals("Verb", verbGroup.partOfSpeech)
        assertEquals(1, verbGroup.senses.size)

        assertTrue(ready.synonyms.containsAll(listOf("Coil", "Fountainhead", "Springtime", "Leap", "Bound")))
        assertTrue(ready.antonyms.contains("Winter"))
    }

    @Test
    fun wordClueEnricher_persistsRichEntryToLocalCacheAndServesOffline() = kotlinx.coroutines.runBlocking {
        val sampleJson = """
            [
              {
                "word": "aurora",
                "phonetics": [{ "text": "/ɔːˈɹɔːɹə/" }],
                "meanings": [
                  {
                    "partOfSpeech": "noun",
                    "synonyms": ["polar lights"],
                    "antonyms": ["darkness"],
                    "definitions": [
                      {
                        "definition": "a natural electrical phenomenon creating streamers of reddish or greenish light in the sky.",
                        "example": "the green aurora rippled above the snowfields."
                      },
                      {
                        "definition": "the dawn or first light of morning.",
                        "example": "travelers set out at aurora."
                      }
                    ]
                  }
                ]
              }
            ]
        """.trimIndent()

        val store = linkedMapOf<String, com.example.data.local.CachedWordMeaningEntity>()
        val fakeDao = object : com.example.data.local.WordMeaningCacheDao {
            override suspend fun getByWord(normalizedWord: String) = store[normalizedWord]
            override suspend fun upsertMeaning(entity: com.example.data.local.CachedWordMeaningEntity) {
                store[entity.normalizedWord] = entity
            }
            override suspend fun pruneOldEntries() = Unit
        }

        val onlineClient = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                okhttp3.Response.Builder()
                    .request(chain.request())
                    .protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(sampleJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val firstEnricher = com.example.data.remote.WordClueEnricher(client = onlineClient, wordMeaningCacheDao = fakeDao)
        val firstEmissions = mutableListOf<com.example.data.remote.WordMeaningState>()
        firstEnricher.observeWordMeaning("aurora").collect { firstEmissions.add(it) }

        val liveFinal = firstEmissions.last() as com.example.data.remote.WordMeaningState.Ready
        assertEquals("DICTIONARY", liveFinal.sourceLabel)
        assertEquals("/ɔːˈɹɔːɹə/", liveFinal.phonetic)
        assertEquals(2, liveFinal.meanings.first().senses.size)
        assertTrue(store.containsKey("aurora"))

        val offlineClient = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                throw java.io.IOException("Offline mode for ${chain.request().url}")
            }
            .build()
        val offlineEnricher = com.example.data.remote.WordClueEnricher(client = offlineClient, wordMeaningCacheDao = fakeDao)
        val cachedEmissions = mutableListOf<com.example.data.remote.WordMeaningState>()
        offlineEnricher.observeWordMeaning("aurora").collect { cachedEmissions.add(it) }

        assertEquals(1, cachedEmissions.size)
        val cachedState = cachedEmissions.single() as com.example.data.remote.WordMeaningState.Ready
        assertEquals("CACHED", cachedState.sourceLabel)
        assertFalse(cachedState.isRefreshingDetails)
        assertEquals("/ɔːˈɹɔːɹə/", cachedState.phonetic)
        assertEquals(2, cachedState.meanings.first().senses.size)
        assertEquals(
            "The green aurora rippled above the snowfields.",
            cachedState.meanings.first().senses.first().example
        )
        assertTrue(cachedState.synonyms.contains("Polar lights"))
        assertTrue(cachedState.antonyms.contains("Darkness"))
    }

    @Test
    fun cdnModels_parsesManifestDictPackAndLevelBatchWithMoshi() {
        val manifestJson = """
            {
              "schemaVersion": 1,
              "contentVersion": "2026.12.17.1",
              "generatedAtUtc": "2026-12-17T08:00:00Z",
              "dictionaryPacks": [
                {
                  "id": "dict_a",
                  "bucket": "a",
                  "path": "dict/dict_a.json.gz",
                  "sha256": "abc123",
                  "compressedBytes": 184320,
                  "entryCount": 5240
                }
              ],
              "levelBatches": [
                {
                  "id": "levels_0001_0100",
                  "batchIndex": 0,
                  "startLevel": 1,
                  "endLevel": 100,
                  "path": "levels/levels_0001_0100.json.gz",
                  "sha256": "def456",
                  "compressedBytes": 312450,
                  "levelCount": 100
                }
              ]
            }
        """.trimIndent()

        val manifest = com.example.data.remote.cdn.parseManifestJson(manifestJson)
        assertNotNull("Expected manifest to parse", manifest)
        assertEquals(1, manifest!!.schemaVersion)
        assertEquals("2026.12.17.1", manifest.contentVersion)
        assertEquals(1, manifest.dictionaryPacks.size)
        assertEquals("dict_a", manifest.dictionaryPacks.first().id)
        assertEquals("abc123", manifest.dictionaryPacks.first().sha256)
        assertEquals(1, manifest.levelBatches.size)
        assertEquals(1, manifest.levelBatches.first().startLevel)
        assertEquals(100, manifest.levelBatches.first().endLevel)

        val roundTripped = com.example.data.remote.cdn.parseManifestJson(
            com.example.data.remote.cdn.serializeManifestJson(manifest)
        )
        assertEquals(manifest, roundTripped)

        val dictPackJson = """
            {
              "Aurora": {
                "word": "Aurora",
                "phonetic": "/ɔːˈɹɔːɹə/",
                "meanings": [
                  {
                    "partOfSpeech": "Noun",
                    "synonyms": ["Polar lights", "Dawn"],
                    "antonyms": ["Darkness"],
                    "senses": [
                      {
                        "definition": "A natural electrical phenomenon creating streamers of reddish or greenish light in the sky.",
                        "example": "The green aurora rippled above the snowfields.",
                        "synonyms": ["Northern lights"],
                        "antonyms": []
                      }
                    ]
                  }
                ],
                "synonyms": ["Polar lights", "Dawn", "Northern lights"],
                "antonyms": ["Darkness"]
              }
            }
        """.trimIndent()

        val dictPack = com.example.data.remote.cdn.parseDictPackJson(dictPackJson)
        assertNotNull("Expected dict pack to parse", dictPack)
        val aurora = dictPack!!["aurora"]
        assertNotNull("Expected normalized lowercase lookup key 'aurora'", aurora)
        assertEquals("Aurora", aurora!!.word)
        assertEquals("/ɔːˈɹɔːɹə/", aurora.phonetic)
        assertEquals(1, aurora.meanings.size)
        assertEquals("Noun", aurora.meanings.first().partOfSpeech)
        assertEquals(1, aurora.meanings.first().senses.size)
        assertTrue(aurora.synonyms.contains("Northern lights"))
        assertEquals(listOf("Darkness"), aurora.antonyms)

        val levelBatchJson = """
            {
              "batchIndex": 0,
              "startLevel": 1,
              "endLevel": 100,
              "levels": [
                {
                  "level": 1,
                  "title": "The Observatory on the Ridge",
                  "theme": "SCIENCE",
                  "wordCount": 1012,
                  "body": "Paragraph one.\n\nParagraph two.",
                  "handcraftedClues": {
                    "nebula": "Glowing cosmic cloud of dust and gas (6)"
                  }
                }
              ]
            }
        """.trimIndent()

        val levelBatch = com.example.data.remote.cdn.parseLevelBatchJson(levelBatchJson)
        assertNotNull("Expected level batch to parse", levelBatch)
        assertEquals(0, levelBatch!!.batchIndex)
        assertEquals(1, levelBatch.levels.size)
        val lv1 = levelBatch.levels.first()
        assertEquals(1, lv1.level)
        assertEquals("The Observatory on the Ridge", lv1.title)
        assertEquals("SCIENCE", lv1.theme)
        assertEquals(1012, lv1.wordCount)
        assertEquals("Glowing cosmic cloud of dust and gas (6)", lv1.handcraftedClues["nebula"])

        // Invalid or blank JSON should safely return null
        assertEquals(null, com.example.data.remote.cdn.parseManifestJson(""))
        assertEquals(null, com.example.data.remote.cdn.parseDictPackJson("{not_valid"))
        assertEquals(null, com.example.data.remote.cdn.parseLevelBatchJson("{not_valid"))

        // Verify BuildConfig.CDN_BASE_URL is exposed and safe when unset
        assertNotNull(BuildConfig.CDN_BASE_URL)
    }

    @Test
    fun cdnStateStore_persistsManifestEtagChecksumsAndOverrideUrl() = kotlinx.coroutines.runBlocking {
        val tempDir = java.nio.file.Files.createTempDirectory("cdn_state_store_test").toFile()
        try {
            val dataStore = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
                produceFile = { java.io.File(tempDir, "wordhunt_cdn_prefs.preferences_pb") }
            )
            val store = com.example.data.local.CdnStateStore(dataStore)

            assertEquals(null, store.getCachedManifestJson())
            assertEquals(0L, store.getManifestLastCheckedMs())

            store.saveManifest(
                manifestJson = "{\"schemaVersion\":1}",
                etag = "\"etag-v1\"",
                checkedAtMs = 1_700_000_000_000L
            )
            assertEquals("{\"schemaVersion\":1}", store.getCachedManifestJson())
            assertEquals("\"etag-v1\"", store.getManifestEtag())
            assertEquals(1_700_000_000_000L, store.getManifestLastCheckedMs())

            store.updateManifestLastChecked(1_700_000_050_000L)
            assertEquals(1_700_000_050_000L, store.getManifestLastCheckedMs())

            store.setInstalledPackSha("dict_a", "sha256_aaa")
            assertEquals("sha256_aaa", store.getInstalledPackSha("dict_a"))
            store.clearInstalledPackSha("dict_a")
            assertEquals(null, store.getInstalledPackSha("dict_a"))

            store.setOverrideBaseUrl("https://cdn.jsdelivr.net/gh/user/wordhunt-cdn-data@main/")
            assertEquals("https://cdn.jsdelivr.net/gh/user/wordhunt-cdn-data@main", store.getOverrideBaseUrl())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun wordClueEnricher_threeLayerPriority_cdnHitSkipsLiveApi_missTriggersLiveApi_offlineFallsBackToLayer1() = kotlinx.coroutines.runBlocking {
        val tempDir = java.nio.file.Files.createTempDirectory("three_layer_dict_test").toFile()
        try {
            val ds = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
                produceFile = { java.io.File(tempDir, "wordhunt_cdn_prefs.preferences_pb") }
            )
            val cdnStore = com.example.data.local.CdnStateStore(ds)

            fun gzipText(s: String): ByteArray {
                val bos = java.io.ByteArrayOutputStream()
                java.util.zip.GZIPOutputStream(bos).use { it.write(s.toByteArray(Charsets.UTF_8)) }
                return bos.toByteArray()
            }
            fun sha256(bytes: ByteArray): String =
                java.security.MessageDigest.getInstance("SHA-256")
                    .digest(bytes)
                    .joinToString("") { "%02x".format(it.toInt() and 0xff) }

            val dictAGz = gzipText(
                """
                {
                  "aurora": {
                    "word": "Aurora",
                    "phonetic": "/ɔːˈɹɔːɹə/",
                    "meanings": [
                      {
                        "partOfSpeech": "Noun",
                        "synonyms": ["Polar lights"],
                        "antonyms": ["Darkness"],
                        "senses": [
                          {
                            "definition": "Luminous streamers of light visible in high-latitude night skies.",
                            "example": "The aurora glowed green above the ridge."
                          }
                        ]
                      }
                    ],
                    "synonyms": ["Polar lights"],
                    "antonyms": ["Darkness"]
                  }
                }
                """.trimIndent()
            )
            val dictASha = sha256(dictAGz)
            val manifestJson = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.17.1",
                  "generatedAtUtc": "2026-12-17T08:00:00Z",
                  "dictionaryPacks": [
                    {
                      "id": "dict_a",
                      "bucket": "a",
                      "path": "dict/dict_a.json.gz",
                      "sha256": "$dictASha",
                      "compressedBytes": ${dictAGz.size},
                      "entryCount": 1
                    }
                  ],
                  "levelBatches": []
                }
            """.trimIndent()

            val cdnClient = okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val path = chain.request().url.encodedPath
                    when {
                        path.endsWith("/manifest.json") -> okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(manifestJson.toResponseBody("application/json".toMediaType()))
                            .build()
                        path.endsWith("/dict/dict_a.json.gz") -> okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(dictAGz.toResponseBody("application/gzip".toMediaType()))
                            .build()
                        else -> okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(404)
                            .message("Not Found")
                            .body(ByteArray(0).toResponseBody(null))
                            .build()
                    }
                }
                .build()

            val cdnManager = com.example.data.remote.cdn.CdnPackManager(
                context = null,
                client = cdnClient,
                cdnStateStore = cdnStore,
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/user/wordhunt-cdn-data@main" },
                cacheRootDir = java.io.File(tempDir, "cdn_packs")
            )

            val liveApiCalls = java.util.concurrent.atomic.AtomicInteger(0)
            val liveDictionaryJson = """
                [
                  {
                    "word": "nebula",
                    "phonetic": "/ˈnɛbjʊlə/",
                    "meanings": [
                      {
                        "partOfSpeech": "noun",
                        "definitions": [
                          {
                            "definition": "a giant interstellar cloud of dust and ionized gases in deep space.",
                            "example": "Astronomers photographed the bright nebula."
                          }
                        ]
                      }
                    ]
                  }
                ]
            """.trimIndent()

            val liveApiClient = okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain ->
                    liveApiCalls.incrementAndGet()
                    okhttp3.Response.Builder()
                        .request(chain.request())
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(liveDictionaryJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()

            val roomStore = linkedMapOf<String, com.example.data.local.CachedWordMeaningEntity>()
            val fakeDao = object : com.example.data.local.WordMeaningCacheDao {
                override suspend fun getByWord(normalizedWord: String) = roomStore[normalizedWord]
                override suspend fun upsertMeaning(entity: com.example.data.local.CachedWordMeaningEntity) {
                    roomStore[entity.normalizedWord] = entity
                }
                override suspend fun pruneOldEntries() = Unit
            }

            val enricher = com.example.data.remote.WordClueEnricher(
                client = liveApiClient,
                wordMeaningCacheDao = fakeDao,
                cdnPackManager = cdnManager
            )

            // 1. Layer 2 CDN hit ("aurora") must NOT trigger live API
            val cdnEmissions = mutableListOf<com.example.data.remote.WordMeaningState>()
            enricher.observeWordMeaning("aurora").collect { cdnEmissions.add(it) }
            val cdnFinal = cdnEmissions.last() as com.example.data.remote.WordMeaningState.Ready
            assertEquals("CDN", cdnFinal.sourceLabel)
            assertFalse(cdnFinal.isRefreshingDetails)
            assertEquals("/ɔːˈɹɔːɹə/", cdnFinal.phonetic)
            assertEquals("Expected Layer 2 CDN hit to skip live dictionaryapi.dev", 0, liveApiCalls.get())
            assertTrue(roomStore.containsKey("aurora"))

            // 2. Layer 2 CDN miss ("nebula" not in CDN) must trigger Layer 3 live API
            val liveEmissions = mutableListOf<com.example.data.remote.WordMeaningState>()
            enricher.observeWordMeaning("nebula").collect { liveEmissions.add(it) }
            val liveFinal = liveEmissions.last() as com.example.data.remote.WordMeaningState.Ready
            assertEquals("DICTIONARY", liveFinal.sourceLabel)
            assertFalse(liveFinal.isRefreshingDetails)
            assertTrue("Expected Layer 2 miss to call live API", liveApiCalls.get() >= 1)

            // 3. Offline failure in Layer 2 & Layer 3 falls back cleanly to Layer 1 WordNet
            val offlineFailingClient = okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain -> throw java.io.IOException("Offline ${chain.request().url}") }
                .build()
            val offlineCdn = com.example.data.remote.cdn.CdnPackManager(
                context = null,
                client = offlineFailingClient,
                cdnStateStore = cdnStore,
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/user/wordhunt-cdn-data@main" },
                cacheRootDir = java.io.File(tempDir, "cdn_packs_empty")
            )
            val offlineEnricher = com.example.data.remote.WordClueEnricher(
                client = offlineFailingClient,
                wordMeaningCacheDao = null,
                cdnPackManager = offlineCdn
            )
            val offlineEmissions = mutableListOf<com.example.data.remote.WordMeaningState>()
            offlineEnricher.observeWordMeaning("gravity").collect { offlineEmissions.add(it) }
            val offlineFinal = offlineEmissions.last() as com.example.data.remote.WordMeaningState.Ready
            assertEquals("OFFLINE", offlineFinal.sourceLabel)
            assertFalse(offlineFinal.isRefreshingDetails)
            assertTrue(offlineFinal.isOffline)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun offlineLevelsSource_prefersLayer2CdnBatchAndFallsBackToDeterministicDummy() = kotlinx.coroutines.runBlocking {
        val tempDir = java.nio.file.Files.createTempDirectory("three_layer_levels_test").toFile()
        try {
            val ds = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
                produceFile = { java.io.File(tempDir, "wordhunt_cdn_prefs.preferences_pb") }
            )
            val cdnStore = com.example.data.local.CdnStateStore(ds)

            val batchJson = """
                {
                  "batchIndex": 0,
                  "startLevel": 1,
                  "endLevel": 100,
                  "levels": [
                    {
                      "level": 1,
                      "title": "CDN Ridge Observatory",
                      "theme": "ASTRONOMY",
                      "wordCount": 1015,
                      "body": "Astronomers calibrated the brass telescope atop the high ridge.",
                      "handcraftedClues": {}
                    }
                  ]
                }
            """.trimIndent()
            val bos = java.io.ByteArrayOutputStream()
            java.util.zip.GZIPOutputStream(bos).use { it.write(batchJson.toByteArray(Charsets.UTF_8)) }
            val batchGz = bos.toByteArray()
            val batchSha = java.security.MessageDigest.getInstance("SHA-256")
                .digest(batchGz)
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }

            val manifestJson = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.17.1",
                  "generatedAtUtc": "2026-12-17T08:00:00Z",
                  "dictionaryPacks": [],
                  "levelBatches": [
                    {
                      "id": "levels_0001_0100",
                      "batchIndex": 0,
                      "startLevel": 1,
                      "endLevel": 100,
                      "path": "levels/levels_0001_0100.json.gz",
                      "sha256": "$batchSha",
                      "compressedBytes": ${batchGz.size},
                      "levelCount": 1
                    }
                  ]
                }
            """.trimIndent()

            val cdnClient = okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val path = chain.request().url.encodedPath
                    when {
                        path.endsWith("/manifest.json") -> okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(manifestJson.toResponseBody("application/json".toMediaType()))
                            .build()
                        path.endsWith("/levels/levels_0001_0100.json.gz") -> okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(batchGz.toResponseBody("application/gzip".toMediaType()))
                            .build()
                        else -> okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(404)
                            .message("Not Found")
                            .body(ByteArray(0).toResponseBody(null))
                            .build()
                    }
                }
                .build()

            val cdnManager = com.example.data.remote.cdn.CdnPackManager(
                context = null,
                client = cdnClient,
                cdnStateStore = cdnStore,
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/user/wordhunt-cdn-data@main" },
                cacheRootDir = java.io.File(tempDir, "cdn_packs")
            )
            val source = com.example.domain.engine.OfflineLevelsSource(
                context = null,
                cdnPackManager = cdnManager
            )

            // Level 1 served from Layer 2 CDN batch
            val lv1 = source.loadLevelPassage(1)
            assertEquals("cdn_lv_1", lv1.id)
            assertEquals("CDN Ridge Observatory", lv1.title)
            assertEquals(PassageSource.OFFLINE_LEVEL, lv1.source)
            assertEquals(PassageTheme.ASTRONOMY, lv1.theme)

            // Level 205 not in CDN batch -> falls back cleanly to deterministic Layer 1 generator
            val lv205 = source.loadLevelPassage(205)
            assertTrue(lv205.id.startsWith("offline_dummy_lv_205_"))
            assertTrue(lv205.wordCount >= LevelSpec.offlineCampaignWordCount(205))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun endToEnd_pythonSamplePacks_servedOverRealHttp_verifySha256AndGzipDecompression() = kotlinx.coroutines.runBlocking {
        val scriptFile = listOf(
            java.io.File("tools/cdn_builder/build_cdn_packs.py"),
            java.io.File("../tools/cdn_builder/build_cdn_packs.py")
        ).firstOrNull { it.isFile }
        assertNotNull("Expected tools/cdn_builder/build_cdn_packs.py to exist", scriptFile)

        val tempRoot = java.nio.file.Files.createTempDirectory("cdn_e2e_smoke_test").toFile()
        val cdnDistDir = java.io.File(tempRoot, "dist_cdn")
        val appCacheDir = java.io.File(tempRoot, "app_cdn_cache")
        val dsDir = java.io.File(tempRoot, "datastore")
        dsDir.mkdirs()

        var server: com.sun.net.httpserver.HttpServer? = null
        try {
            val proc = ProcessBuilder(
                "python3",
                scriptFile!!.absolutePath,
                "--sample",
                "--out",
                cdnDistDir.absolutePath
            )
                .redirectErrorStream(true)
                .start()
            val cliOutput = proc.inputStream.bufferedReader().readText()
            val exitCode = proc.waitFor()
            assertEquals("Python sample builder failed: $cliOutput", 0, exitCode)

            val recordedAcceptEncoding = java.util.Collections.synchronizedList(mutableListOf<Pair<String, String?>>())
            server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/") { exchange ->
                val relPath = exchange.requestURI.path.trimStart('/')
                recordedAcceptEncoding.add(relPath to exchange.requestHeaders.getFirst("Accept-Encoding"))
                val target = java.io.File(cdnDistDir, relPath).canonicalFile
                if (!target.path.startsWith(cdnDistDir.canonicalPath) || !target.isFile) {
                    exchange.sendResponseHeaders(404, -1)
                    exchange.close()
                    return@createContext
                }
                val bytes = target.readBytes()
                val contentType = if (relPath.endsWith(".gz")) "application/gzip" else "application/json; charset=utf-8"
                exchange.responseHeaders.set("Content-Type", contentType)
                exchange.responseHeaders.set("ETag", "\"smoke-v1\"")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()

            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val ds = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
                produceFile = { java.io.File(dsDir, "wordhunt_cdn_prefs.preferences_pb") }
            )
            val cdnStore = com.example.data.local.CdnStateStore(ds)
            val realClient = okhttp3.OkHttpClient.Builder().build()

            val cdnManager = com.example.data.remote.cdn.CdnPackManager(
                context = null,
                client = realClient,
                cdnStateStore = cdnStore,
                baseUrlProvider = { baseUrl },
                cacheRootDir = appCacheDir
            )

            val manifest = cdnManager.refreshManifest(force = true)
            assertNotNull("Expected manifest fetched over HTTP", manifest)
            assertEquals(26, manifest!!.dictionaryPacks.size)
            assertEquals(1, manifest.levelBatches.size)

            val enricher = com.example.data.remote.WordClueEnricher(
                client = realClient,
                wordMeaningCacheDao = null,
                cdnPackManager = cdnManager
            )

            val beaconEmissions = mutableListOf<com.example.data.remote.WordMeaningState>()
            enricher.observeWordMeaning("beacon").collect { beaconEmissions.add(it) }
            val beaconReady = beaconEmissions.last() as com.example.data.remote.WordMeaningState.Ready
            assertEquals("CDN", beaconReady.sourceLabel)
            assertEquals("/ˈbiːkən/", beaconReady.phonetic)
            assertEquals(2, beaconReady.meanings.size)
            assertEquals("Noun", beaconReady.meanings[0].partOfSpeech)
            assertEquals("Verb", beaconReady.meanings[1].partOfSpeech)

            val auroraEmissions = mutableListOf<com.example.data.remote.WordMeaningState>()
            enricher.observeWordMeaning("aurora").collect { auroraEmissions.add(it) }
            val auroraReady = auroraEmissions.last() as com.example.data.remote.WordMeaningState.Ready
            assertEquals("CDN", auroraReady.sourceLabel)
            assertEquals(2, auroraReady.meanings.first().senses.size)

            val levelsSource = com.example.domain.engine.OfflineLevelsSource(
                context = null,
                cdnPackManager = cdnManager
            )
            val lv1 = levelsSource.loadLevelPassage(1)
            val lv42 = levelsSource.loadLevelPassage(42)
            assertEquals("cdn_lv_1", lv1.id)
            assertEquals("cdn_lv_42", lv42.id)
            assertTrue("Expected Level 1 >= 950 words, got ${lv1.wordCount}", lv1.wordCount >= 950)
            assertTrue("Expected Level 42 >= 1000 words, got ${lv42.wordCount}", lv42.wordCount >= 1_000)

            // Confirm every .json.gz request explicitly sent Accept-Encoding: identity
            val gzRequests = recordedAcceptEncoding.filter { it.first.endsWith(".json.gz") }
            assertEquals(3, gzRequests.size)
            assertTrue(gzRequests.all { it.second == "identity" })

            // Shut down HTTP server and verify fresh CdnPackManager reads cached .json.gz packs offline
            server.stop(0)
            server = null

            val offlineManager = com.example.data.remote.cdn.CdnPackManager(
                context = null,
                client = realClient,
                cdnStateStore = cdnStore,
                baseUrlProvider = { baseUrl },
                cacheRootDir = appCacheDir
            )
            val offlineBeacon = offlineManager.getOrFetchDictPackEntry("beacon")
            val offlineLv42 = offlineManager.getOrFetchCampaignLevel(42)
            assertNotNull(offlineBeacon)
            assertNotNull(offlineLv42)
            assertEquals("CDN", offlineBeacon!!.sourceLabel)
            assertEquals("cdn_lv_42", offlineLv42!!.id)
        } finally {
            server?.stop(0)
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun broadCatalogs_haveUniqueIdsNonEmptyKeywordsAndValidRssFeeds() {
        val topics = com.example.domain.engine.HuntTopicsCatalog.all
        val newsBeats = com.example.domain.engine.HuntNewsCatalog.all
        val rssSource = com.example.data.remote.RssNewsRemoteSource()

        // Topic catalog breadth & integrity
        assertTrue("Expected >= 48 knowledge topics, got ${topics.size}", topics.size >= 48)
        assertEquals("Topic IDs must be strictly unique", topics.size, topics.map { it.id }.toSet().size)
        val legacyTopicIds = listOf(
            "surprise_mix", "astronomy_cosmos", "quantum_physics", "aviation_flight",
            "deep_oceans", "biology_genetics", "botany_forests", "wildlife_safari",
            "volcanoes_earth", "climate_weather", "ancient_history", "archaeology_ruins",
            "mythology_folklore", "classic_literature", "mystery_detective", "art_cinema",
            "music_rhythm", "ai_computing", "architecture_cities", "medicine_anatomy",
            "psychology_mind", "philosophy_ethics", "economics_trade", "culinary_spices"
        )
        val currentTopicIds = topics.map { it.id }.toSet()
        for (legacyId in legacyTopicIds) {
            assertTrue("Missing backward-compatible topic ID: $legacyId", legacyId in currentTopicIds)
        }
        for (topic in topics) {
            assertTrue("Blank metadata in topic ${topic.id}", topic.id.isNotBlank() && topic.title.isNotBlank() && topic.subtitle.isNotBlank() && topic.category.isNotBlank())
            assertTrue("Expected >= 4 non-blank keywords for ${topic.id}", topic.keywords.count { it.isNotBlank() } >= 4)
            topic.rssCategory?.let { rssCat ->
                assertTrue("Expected >= 2 RSS feeds for ${rssCat.name}", rssSource.configuredFeeds(rssCat).size >= 2)
            }
        }

        // News catalog breadth & integrity
        assertTrue("Expected >= 24 news beats, got ${newsBeats.size}", newsBeats.size >= 24)
        assertEquals("News beat IDs must be strictly unique", newsBeats.size, newsBeats.map { it.id }.toSet().size)
        val legacyNewsIds = listOf(
            "news_top_headlines", "news_world_affairs", "news_tech_ai", "news_space_missions",
            "news_science_discoveries", "news_business_economy", "news_health_medicine",
            "news_climate_energy", "news_nature_wildlife", "news_culture_arts",
            "news_archaeology_finds", "news_sports_world"
        )
        val currentNewsIds = newsBeats.map { it.id }.toSet()
        for (legacyId in legacyNewsIds) {
            assertTrue("Missing backward-compatible news ID: $legacyId", legacyId in currentNewsIds)
        }
        for (beat in newsBeats) {
            assertTrue("Blank metadata in news beat ${beat.id}", beat.id.isNotBlank() && beat.title.isNotBlank() && beat.subtitle.isNotBlank() && beat.category.isNotBlank())
            assertTrue("Expected >= 3 non-blank fallback keywords for ${beat.id}", beat.fallbackKeywords.count { it.isNotBlank() } >= 3)
            assertTrue("Expected >= 2 RSS feeds for ${beat.rssCategory.name}", rssSource.configuredFeeds(beat.rssCategory).size >= 2)
        }

        // Every RssTopicCategory enum entry has >= 2 valid HTTPS RSS URLs
        for (category in com.example.data.remote.RssTopicCategory.entries) {
            val feeds = rssSource.configuredFeeds(category)
            assertTrue("Expected >= 2 feeds for ${category.name}, got ${feeds.size}", feeds.size >= 2)
            assertTrue("Expected HTTPS feeds for ${category.name}", feeds.all { it.startsWith("https://") })
        }
    }

    @Test
    fun passageRepository_prefersLayer2CdnFeedPacks_andFallsBackToLayer3ApisOnMiss() = kotlinx.coroutines.runBlocking {
        val tempRoot = java.nio.file.Files.createTempDirectory("repo_layer2_routing_test").toFile()
        try {
            val ds = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
                produceFile = { java.io.File(tempRoot, "cdn_prefs.preferences_pb") }
            )
            val cdnStore = com.example.data.local.CdnStateStore(ds)

            fun gzipUtf8(text: String): ByteArray {
                val bos = java.io.ByteArrayOutputStream()
                java.util.zip.GZIPOutputStream(bos).use { it.write(text.toByteArray(Charsets.UTF_8)) }
                return bos.toByteArray()
            }

            fun sha256Hex(bytes: ByteArray): String =
                java.security.MessageDigest.getInstance("SHA-256")
                    .digest(bytes)
                    .joinToString("") { "%02x".format(it.toInt() and 0xff) }

            val topicBody = (1..155).joinToString(" ") { idx ->
                "Exoplanet transit telemetry record $idx tracks atmospheric absorption spectra."
            }
            val newsBody = (1..155).joinToString(" ") { idx ->
                "Global dispatch bulletin $idx summarizes international science cooperation today."
            }
            val dailyBody = (1..155).joinToString(" ") { idx ->
                "Daily feature paragraph $idx highlights polar aurora forecasting and climate sensors."
            }
            val layer3WikiBody = (1..200).joinToString(" ") { idx ->
                "Savanna wildlife migration observation $idx records seasonal bird flight corridors."
            }

            val topicGz = gzipUtf8(
                """{"categoryId":"astronomy_cosmos","updatedAtUtc":"2026-12-17T08:00:00Z","retentionDays":365,"articles":[{"id":"t1","title":"CDN Astronomy Transit","sourceName":"Wikipedia","publishedDate":"2026-12-17","theme":"ASTRONOMY","wordCount":155,"body":"$topicBody"}]}"""
            )
            val newsGz = gzipUtf8(
                """{"categoryId":"news_top_headlines","updatedAtUtc":"2026-12-17T08:00:00Z","retentionDays":15,"articles":[{"id":"n1","title":"CDN World Accord","sourceName":"The Guardian","publishedDate":"2026-12-17","theme":"WORLD","wordCount":155,"body":"$newsBody"}]}"""
            )
            val dailyGz = gzipUtf8(
                """{"categoryId":"daily_edition","updatedAtUtc":"2026-12-17T08:00:00Z","retentionDays":15,"articles":[{"id":"d1","title":"CDN Daily Aurora Feature","sourceName":"BBC World","publishedDate":"2026-12-17","theme":"WORLD","wordCount":155,"body":"$dailyBody"}]}"""
            )

            val manifestJson = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.17.6",
                  "generatedAtUtc": "2026-12-17T08:00:00Z",
                  "newsUpdatedAtUtc": "2026-12-17T08:00:00Z",
                  "newsRetentionDays": 15,
                  "dictionaryPacks": [],
                  "topicPacks": [
                    {
                      "id": "topic_astronomy_cosmos",
                      "categoryId": "astronomy_cosmos",
                      "path": "topics/topic_astronomy_cosmos.json.gz",
                      "sha256": "${sha256Hex(topicGz)}",
                      "compressedBytes": ${topicGz.size},
                      "articleCount": 1
                    }
                  ],
                  "newsPacks": [
                    {
                      "id": "news_top_headlines",
                      "categoryId": "news_top_headlines",
                      "path": "news/news_top_headlines.json.gz",
                      "sha256": "${sha256Hex(newsGz)}",
                      "compressedBytes": ${newsGz.size},
                      "articleCount": 1,
                      "latestPublishedDate": "2026-12-17"
                    },
                    {
                      "id": "daily_edition",
                      "categoryId": "daily_edition",
                      "path": "news/daily_edition.json.gz",
                      "sha256": "${sha256Hex(dailyGz)}",
                      "compressedBytes": ${dailyGz.size},
                      "articleCount": 1,
                      "latestPublishedDate": "2026-12-17"
                    }
                  ],
                  "levelBatches": []
                }
            """.trimIndent()

            val cdnClient = okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val path = chain.request().url.encodedPath
                    when {
                        path.endsWith("/manifest.json") -> okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(manifestJson.toResponseBody("application/json".toMediaType()))
                            .build()
                        path.endsWith("/topics/topic_astronomy_cosmos.json.gz") -> okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(topicGz.toResponseBody("application/gzip".toMediaType()))
                            .build()
                        path.endsWith("/news/news_top_headlines.json.gz") -> okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(newsGz.toResponseBody("application/gzip".toMediaType()))
                            .build()
                        path.endsWith("/news/daily_edition.json.gz") -> okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(dailyGz.toResponseBody("application/gzip".toMediaType()))
                            .build()
                        else -> okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(404)
                            .message("Not Found")
                            .body(ByteArray(0).toResponseBody(null))
                            .build()
                    }
                }
                .build()

            val layer3Calls = java.util.concurrent.atomic.AtomicInteger(0)
            val layer3WikiPayload = """
                {
                  "query": {
                    "pages": {
                      "9001": {
                        "title": "Layer3 Savanna Migration",
                        "fullurl": "https://en.wikipedia.org/wiki/Bird_migration",
                        "extract": "$layer3WikiBody"
                      }
                    }
                  }
                }
            """.trimIndent()

            val layer3Client = okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain ->
                    layer3Calls.incrementAndGet()
                    okhttp3.Response.Builder()
                        .request(chain.request())
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(layer3WikiPayload.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()

            val cdnManager = com.example.data.remote.cdn.CdnPackManager(
                context = null,
                client = cdnClient,
                cdnStateStore = cdnStore,
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/user/wordhunt-cdn-data@main" },
                cacheRootDir = java.io.File(tempRoot, "cdn_packs")
            )

            val repo = com.example.data.repository.PassageRepository(
                context = null,
                cdnPackManager = cdnManager,
                wikiSource = com.example.data.remote.WikiRemoteSource(layer3Client),
                gutendexSource = com.example.data.remote.GutendexRemoteSource(layer3Client),
                openAlexSource = com.example.data.remote.OpenAlexRemoteSource(layer3Client),
                rssNewsSource = com.example.data.remote.RssNewsRemoteSource(layer3Client),
                spaceflightSource = com.example.data.remote.SpaceflightNewsSource(layer3Client),
                europePmcSource = com.example.data.remote.EuropePmcRemoteSource(layer3Client),
                arxivSource = com.example.data.remote.ArxivRemoteSource(layer3Client)
            )

            val spec = LevelSpec.forCustomDifficulty(5, TargetDisplayMode.MIXED)

            // 1. Topic CDN hit skips Layer 3 HTTP sources completely
            val topicResult = repo.fetchForHuntTopic(
                topic = com.example.domain.engine.HuntTopicsCatalog.byId("astronomy_cosmos"),
                levelSpec = spec
            )
            assertFalse(topicResult.usedFallback)
            assertEquals("cdn_topic_astronomy_cosmos_t1", topicResult.document.id)
            assertEquals("CDN Astronomy Transit", topicResult.document.title)
            assertEquals(0, layer3Calls.get())

            // 2. News CDN hit skips Layer 3 RSS/Wiki sources completely
            val newsResult = repo.fetchForNewsTopic(
                newsTopic = com.example.domain.engine.HuntNewsCatalog.byId("news_top_headlines"),
                levelSpec = spec
            )
            assertFalse(newsResult.usedFallback)
            assertEquals("cdn_news_news_top_headlines_n1", newsResult.document.id)
            assertEquals("CDN World Accord", newsResult.document.title)
            assertEquals(0, layer3Calls.get())

            // 3. Daily Edition CDN hit skips Layer 3 live sources completely
            val dailyResult = repo.fetchDailyChallenge("2026-12-17", spec)
            assertFalse(dailyResult.usedFallback)
            assertEquals("daily_2026-12-17_d1", dailyResult.document.id)
            assertEquals("CDN Daily Aurora Feature", dailyResult.document.title)
            assertEquals(0, layer3Calls.get())

            // 4. Unlisted topic in manifest falls back smoothly to Layer 3 live API
            val fallbackTopicResult = repo.fetchForHuntTopic(
                topic = com.example.domain.engine.HuntTopicsCatalog.byId("wildlife_safari"),
                levelSpec = spec
            )
            assertFalse(fallbackTopicResult.usedFallback)
            assertEquals("Layer3 Savanna Migration", fallbackTopicResult.document.title)
            assertTrue("Expected Layer 3 HTTP call on CDN miss", layer3Calls.get() >= 1)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun endToEnd_pythonNewsTopicsSamplePacks_servedOverRealHttp_verifyCdnFirstAndOfflineCache() = kotlinx.coroutines.runBlocking {
        val syncScript = listOf(
            java.io.File("tools/cdn_builder/sync_news_topics.py"),
            java.io.File("../tools/cdn_builder/sync_news_topics.py")
        ).firstOrNull { it.isFile }
        assertNotNull("Expected tools/cdn_builder/sync_news_topics.py to exist", syncScript)

        val tempRoot = java.nio.file.Files.createTempDirectory("cdn_feeds_e2e_test").toFile()
        val cdnDistDir = java.io.File(tempRoot, "dist_feeds")
        val appCacheDir = java.io.File(tempRoot, "app_cdn_cache")
        val dsDir = java.io.File(tempRoot, "datastore")
        dsDir.mkdirs()

        var server: com.sun.net.httpserver.HttpServer? = null
        try {
            val proc = ProcessBuilder(
                "python3",
                syncScript!!.absolutePath,
                "--sample",
                "--out",
                cdnDistDir.absolutePath
            )
                .redirectErrorStream(true)
                .start()
            val cliOutput = proc.inputStream.bufferedReader().readText()
            val exitCode = proc.waitFor()
            assertEquals("Python sync_news_topics --sample failed: $cliOutput", 0, exitCode)

            val recordedAcceptEncoding = java.util.Collections.synchronizedList(mutableListOf<Pair<String, String?>>())
            server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/") { exchange ->
                val relPath = exchange.requestURI.path.trimStart('/')
                recordedAcceptEncoding.add(relPath to exchange.requestHeaders.getFirst("Accept-Encoding"))
                val target = java.io.File(cdnDistDir, relPath).canonicalFile
                if (!target.path.startsWith(cdnDistDir.canonicalPath) || !target.isFile) {
                    exchange.sendResponseHeaders(404, -1)
                    exchange.close()
                    return@createContext
                }
                val bytes = target.readBytes()
                val contentType = if (relPath.endsWith(".gz")) "application/gzip" else "application/json; charset=utf-8"
                exchange.responseHeaders.set("Content-Type", contentType)
                exchange.responseHeaders.set("ETag", "\"feeds-smoke-v1\"")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()

            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val ds = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
                produceFile = { java.io.File(dsDir, "wordhunt_cdn_prefs.preferences_pb") }
            )
            val cdnStore = com.example.data.local.CdnStateStore(ds)
            val realClient = okhttp3.OkHttpClient.Builder().build()

            val layer3Calls = java.util.concurrent.atomic.AtomicInteger(0)
            val failingLayer3Client = okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain ->
                    layer3Calls.incrementAndGet()
                    throw java.io.IOException("Layer 3 should not be invoked when CDN serves ${chain.request().url}")
                }
                .build()

            val cdnManager = com.example.data.remote.cdn.CdnPackManager(
                context = null,
                client = realClient,
                cdnStateStore = cdnStore,
                baseUrlProvider = { baseUrl },
                cacheRootDir = appCacheDir
            )
            val repo = com.example.data.repository.PassageRepository(
                context = null,
                cdnPackManager = cdnManager,
                wikiSource = com.example.data.remote.WikiRemoteSource(failingLayer3Client),
                gutendexSource = com.example.data.remote.GutendexRemoteSource(failingLayer3Client),
                openAlexSource = com.example.data.remote.OpenAlexRemoteSource(failingLayer3Client),
                rssNewsSource = com.example.data.remote.RssNewsRemoteSource(failingLayer3Client),
                spaceflightSource = com.example.data.remote.SpaceflightNewsSource(failingLayer3Client),
                europePmcSource = com.example.data.remote.EuropePmcRemoteSource(failingLayer3Client),
                arxivSource = com.example.data.remote.ArxivRemoteSource(failingLayer3Client)
            )

            val manifest = cdnManager.refreshManifest(force = true)
            assertNotNull("Expected feed manifest over real HTTP", manifest)
            assertEquals(50, manifest!!.topicPacks.size)
            assertEquals(29, manifest.newsPacks.size)
            assertEquals(15, manifest.newsRetentionDays)

            val spec = LevelSpec.forCustomDifficulty(5, TargetDisplayMode.MIXED)

            val topicResult = repo.fetchForHuntTopic(
                topic = com.example.domain.engine.HuntTopicsCatalog.byId("astronomy_cosmos"),
                levelSpec = spec
            )
            assertFalse(topicResult.usedFallback)
            assertTrue(topicResult.document.id.startsWith("cdn_topic_astronomy_cosmos_"))
            assertTrue("Expected >= 110 words for topic passage", topicResult.document.wordCount >= 110)

            val newsResult = repo.fetchForNewsTopic(
                newsTopic = com.example.domain.engine.HuntNewsCatalog.byId("news_india_dispatches"),
                levelSpec = spec
            )
            assertFalse(newsResult.usedFallback)
            assertTrue(newsResult.document.id.startsWith("cdn_news_news_india_dispatches_"))
            assertTrue("Expected >= 110 words for news passage", newsResult.document.wordCount >= 110)

            val dailyResult = repo.fetchDailyChallenge("2026-12-17", spec)
            assertFalse(dailyResult.usedFallback)
            assertTrue(dailyResult.document.id.startsWith("daily_2026-12-17_"))
            assertTrue("Expected >= 110 words for daily challenge", dailyResult.document.wordCount >= 110)

            assertEquals("Expected zero Layer 3 HTTP calls when CDN packs are present", 0, layer3Calls.get())

            // Every .json.gz request must explicitly use Accept-Encoding: identity
            val gzRequests = recordedAcceptEncoding.filter { it.first.endsWith(".json.gz") }
            assertEquals(3, gzRequests.size)
            assertTrue(gzRequests.all { it.second == "identity" })

            // Shut down HTTP server and verify fresh CdnPackManager reads downloaded news & topic packs offline
            server.stop(0)
            server = null

            val offlineCdnManager = com.example.data.remote.cdn.CdnPackManager(
                context = null,
                client = failingLayer3Client,
                cdnStateStore = cdnStore,
                baseUrlProvider = { baseUrl },
                cacheRootDir = appCacheDir
            )
            val cachedTopic = offlineCdnManager.getOrFetchTopicPassage("astronomy_cosmos", attemptIndex = 0, maxWords = spec.maxPassageWords)
            val cachedNews = offlineCdnManager.getOrFetchNewsPassage("news_india_dispatches", attemptIndex = 0, maxWords = spec.maxPassageWords)
            val cachedDaily = offlineCdnManager.getOrFetchDailyEdition("2026-12-17", maxWords = spec.maxPassageWords)
            assertNotNull(cachedTopic)
            assertNotNull(cachedNews)
            assertNotNull(cachedDaily)
        } finally {
            server?.stop(0)
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun bundledBatch1Assets_all100LevelsExistWithValidHeadlinesAndWordCounts() {
        val levelsDir = listOf(
            java.io.File("app/src/main/assets/levels"),
            java.io.File("src/main/assets/levels"),
            java.io.File("../app/src/main/assets/levels")
        ).firstOrNull { it.isDirectory }
        assertNotNull("Expected app/src/main/assets/levels directory to exist", levelsDir)

        val lv1 = java.io.File(levelsDir, "level_0001.txt")
        assertTrue("Expected bundled level_0001.txt", lv1.isFile)
        assertTrue(TextCleaner.countWords(lv1.readText(Charsets.UTF_8)) >= 900)

        for (lvl in 2..100) {
            val padded = String.format(java.util.Locale.US, "%04d", lvl)
            val gzFile = java.io.File(levelsDir, "level_$padded.txt.gz")
            assertTrue("Expected bundled level_$padded.txt.gz", gzFile.isFile)
            val text = java.util.zip.GZIPInputStream(gzFile.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val lines = text.replace("\r\n", "\n").lines().filter { it.isNotBlank() }
            assertTrue("Expected headline + body in level_$padded.txt.gz", lines.size >= 2)
            val headline = lines.first().trim()
            assertTrue("Headline too long in level $lvl", headline.split(Regex("\\s+")).size <= 14)
            val bodyWords = TextCleaner.countWords(lines.drop(1).joinToString("\n"))
            assertTrue("Expected >= 1000 words in bundled level $lvl, got $bodyWords", bodyWords >= 1000)
        }
    }

    @Test
    fun endToEnd_fetchLevelsCorpusSample_servedOverRealHttp_verify2dMaturityAndCdnLoad() = kotlinx.coroutines.runBlocking {
        val levelsScript = listOf(
            java.io.File("tools/cdn_builder/fetch_levels_corpus.py"),
            java.io.File("../tools/cdn_builder/fetch_levels_corpus.py")
        ).firstOrNull { it.isFile }
        assertNotNull("Expected tools/cdn_builder/fetch_levels_corpus.py to exist", levelsScript)

        val tempRoot = java.nio.file.Files.createTempDirectory("levels_corpus_e2e_test").toFile()
        val cdnDistDir = java.io.File(tempRoot, "dist_levels")
        val appCacheDir = java.io.File(tempRoot, "app_cdn_cache")
        val dsDir = java.io.File(tempRoot, "datastore")
        dsDir.mkdirs()

        var server: com.sun.net.httpserver.HttpServer? = null
        try {
            val proc = ProcessBuilder(
                "python3",
                levelsScript!!.absolutePath,
                "--batch-start",
                "1",
                "--batch-end",
                "2",
                "--sample",
                "--out-cdn",
                cdnDistDir.absolutePath
            )
                .redirectErrorStream(true)
                .start()
            val cliOutput = proc.inputStream.bufferedReader().readText()
            val exitCode = proc.waitFor()
            assertEquals("Python fetch_levels_corpus --sample failed: $cliOutput", 0, exitCode)

            server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/") { exchange ->
                val relPath = exchange.requestURI.path.trimStart('/')
                val target = java.io.File(cdnDistDir, relPath).canonicalFile
                if (!target.path.startsWith(cdnDistDir.canonicalPath) || !target.isFile) {
                    exchange.sendResponseHeaders(404, -1)
                    exchange.close()
                    return@createContext
                }
                val bytes = target.readBytes()
                val contentType = if (relPath.endsWith(".gz")) "application/gzip" else "application/json; charset=utf-8"
                exchange.responseHeaders.set("Content-Type", contentType)
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()

            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val ds = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
                produceFile = { java.io.File(dsDir, "wordhunt_cdn_prefs.preferences_pb") }
            )
            val cdnStore = com.example.data.local.CdnStateStore(ds)
            val realClient = okhttp3.OkHttpClient.Builder().build()
            val cdnManager = com.example.data.remote.cdn.CdnPackManager(
                context = null,
                client = realClient,
                cdnStateStore = cdnStore,
                baseUrlProvider = { baseUrl },
                cacheRootDir = appCacheDir
            )
            val levelsSource = com.example.domain.engine.OfflineLevelsSource(context = null, cdnPackManager = cdnManager)

            assertTrue(cdnManager.prewarmCampaignBatchFileOnly(101))
            val doc101 = levelsSource.loadLevelPassage(101)
            val doc200 = levelsSource.loadLevelPassage(200)
            assertEquals("cdn_lv_101", doc101.id)
            assertEquals("cdn_lv_200", doc200.id)
            assertTrue(doc101.wordCount >= LevelSpec.offlineCampaignWordCount(101))
            assertTrue(doc200.wordCount >= LevelSpec.offlineCampaignWordCount(200))
        } finally {
            server?.stop(0)
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun newsPhotoCredits_strippedCleanlyWithoutDamagingNormalProse() {
        val raw = """
            Photograph/CNN. Rescue crews cleared flooded coastal highways across Kerala before sunrise after overnight storms damaged power lines. (Photo: AP/File)

            Photo by Jane Doe/Getty Images

            Historians examined a rare photograph taken in 1924 showing the original harbour lighthouse and wooden piers during winter reconstruction.
        """.trimIndent()

        val cleaned = TextCleaner.cleanNewsSummaryOrArticle(raw, maxWords = 400)
        assertFalse("Expected Photograph/CNN stripped: $cleaned", cleaned.contains("Photograph/CNN", ignoreCase = true))
        assertFalse("Expected (Photo: AP/File) stripped: $cleaned", cleaned.contains("AP/File", ignoreCase = true))
        assertFalse("Expected Getty credit line stripped: $cleaned", cleaned.contains("Getty Images", ignoreCase = true))
        assertFalse("Expected no leading stray dot: $cleaned", cleaned.startsWith("."))
        assertTrue("Expected story prose preserved", cleaned.contains("Rescue crews cleared flooded coastal highways"))
        assertTrue("Expected normal word 'photograph' preserved", cleaned.contains("rare photograph taken in 1924"))
    }

    @Test
    fun newsStoryClusterer_mergesOnlySameStoryAcrossDistinctOutletsAndDeduplicatesWireSentences() {
        val sharedSentence = "Negotiators confirmed that customs barriers on solar wafers and medical devices will phase down over five years."
        val guardianBody = (
            "Trade officials from Brussels and Tokyo signed a comprehensive semiconductor pact on Friday afternoon. " +
                "$sharedSentence " +
                "Domestic fabs will receive coordinated supply-chain alerts, joint testing standards, and transparent port monitoring across Pacific shipping lanes. " +
                "Industry groups said the agreement should shorten lead times for hospitals, universities, and small electronics workshops preparing autumn production cycles."
            )
        val bbcBody = (
            "European and Japanese ministers finalized their landmark semiconductor trade accord during a televised ceremony in Tokyo. " +
                "$sharedSentence " +
                "Analysts noted that joint export verification and shared silicon reserves are meant to prevent sudden factory halts during extreme storms or maritime bottlenecks. " +
                "Lawmakers in both capitals plan committee briefings next week before formal ratification hearings begin."
            )
        val unrelatedCricketBody = (
            "Fast bowlers dominated the opening morning in Melbourne after heavy overnight dew left sharp seam movement across the pitch. " +
                "Openers battled patiently through twenty cautious overs while fielders packed the slip cordon waiting for defensive edges. " +
                "By lunch the visitors had reached seventy for two, hoping calmer afternoon sunshine would flatten the bounce and ease stroke play. " +
                "Coaches praised the disciplined bowling plans designed around tight off-stump lines and relentless patience. " +
                "Spectators filled the southern stand before play resumed, watching spinners warm up along the boundary rope as cool winds swept across the outfield beneath clearing clouds and crisp midday temperatures throughout the afternoon session. " +
                "Broadcasters noted that reserve batters continued extended net drills behind the pavilion preparing for variable bounce during the final hour before stumps and shifting evening shadows."
            )

        val stories = com.example.data.remote.NewsStoryClusterer.clusterStories(
            listOf(
                com.example.data.remote.RawNewsClusterItem(
                    title = "Brussels and Tokyo sign landmark semiconductor trade pact",
                    body = guardianBody,
                    link = "https://example.org/guardian/chips",
                    outlet = "The Guardian",
                    epochDay = 100L
                ),
                com.example.data.remote.RawNewsClusterItem(
                    title = "Tokyo and Brussels finalize landmark semiconductor trade accord",
                    body = bbcBody,
                    link = "https://example.org/bbc/chips",
                    outlet = "BBC World",
                    epochDay = 100L
                ),
                com.example.data.remote.RawNewsClusterItem(
                    title = "Fast bowlers dominate opening morning in Melbourne test",
                    body = unrelatedCricketBody,
                    link = "https://example.org/bbc/cricket",
                    outlet = "NPR News",
                    epochDay = 100L
                )
            ),
            maxWords = 900
        )

        assertEquals("Expected 2 clusters (merged chips story + standalone cricket story)", 2, stories.size)
        val merged = stories.first()
        assertEquals(setOf("The Guardian", "BBC World"), merged.outlets.toSet())
        assertTrue("Expected clean paragraph break", merged.body.contains("\n\n"))
        assertFalse("Expected no inline outlet header prefix", merged.body.contains("From BBC", ignoreCase = true))
        assertEquals(
            "Expected duplicate wire sentence to appear only once",
            1,
            Regex(Regex.escape(sharedSentence)).findAll(merged.body).count()
        )
        val cricket = stories.last()
        assertEquals(1, cricket.outlets.size)
        assertFalse("Unrelated story must not mix into chips story", merged.body.contains("Melbourne"))
    }

    @Test
    fun textCleaner_stripPhotoCredits_preservesShortProseParagraphsStartingWithCreditPrefix() {
        val creditLead = "Credit: NASA. Engineers installed solar panels across twelve coastal hubs. The new array will supply power for years."
        val cleanedCredit = TextCleaner.stripPhotoCredits(creditLead)
        assertFalse("Expected credit prefix removed", cleanedCredit.contains("Credit: NASA", ignoreCase = true))
        assertTrue(
            "Expected story prose preserved",
            cleanedCredit.contains("Engineers installed solar panels across twelve coastal hubs.")
        )

        val photoByLead = "Photo by Jane Doe/Reuters. The prime minister announced new transit links for regional commuters this morning."
        val cleanedPhotoBy = TextCleaner.stripPhotoCredits(photoByLead)
        assertFalse("Expected Photo by credit removed", cleanedPhotoBy.contains("Jane Doe", ignoreCase = true))
        assertTrue(
            "Expected sentence after Photo by preserved",
            cleanedPhotoBy.contains("The prime minister announced new transit links")
        )

        val bareSourceLead = "Source documents confirmed that three regional hospitals reopened their pediatric wards ahead of winter."
        val cleanedSource = TextCleaner.stripPhotoCredits(bareSourceLead)
        assertEquals(bareSourceLead, cleanedSource)
    }

    @Test
    fun pureEconomy_weeklyDiamondCapAndCoreRules() {
        val econ = com.example.domain.model.HuntCoinEconomy

        // Weekly Diamond exchange cap & ISO week reset
        assertEquals(1, econ.MAX_WEEKLY_DIAMOND_CONVERSIONS)
        assertEquals(1_000, econ.COINS_PER_DIAMOND)
        assertEquals(1, econ.EXACT_REVEAL_DIAMOND_COST)

        val mondayMs = 1_767_571_200_000L // 2026-01-05T00:00:00Z (ISO week 2)
        val sundayMs = mondayMs + 6L * 86_400_000L + 3_600_000L
        val nextMondayMs = mondayMs + 7L * 86_400_000L
        val wk1 = econ.isoWeekKey(mondayMs)
        val wk1End = econ.isoWeekKey(sundayMs)
        val wk2 = econ.isoWeekKey(nextMondayMs)
        assertEquals(wk1, wk1End)
        assertTrue(wk1 != wk2)

        val prefsUsed = com.example.domain.model.ReadingPreferences(
            weeklyDiamondConversionsUsed = 1,
            diamondConversionWeekKey = wk1
        )
        assertEquals(0, prefsUsed.weeklyDiamondConversionsRemaining(mondayMs))
        assertEquals(0, prefsUsed.weeklyDiamondConversionsRemaining(sundayMs))
        assertEquals(1, prefsUsed.weeklyDiamondConversionsRemaining(nextMondayMs))

        val prefsFresh = com.example.domain.model.ReadingPreferences()
        assertEquals(1, prefsFresh.weeklyDiamondConversionsRemaining(mondayMs))

        // Core pure-economy invariants
        assertEquals(100, econ.WELCOME_BONUS_COINS)
        assertEquals(25, econ.PURE_READ_MILESTONE_INTERVAL)
        assertEquals(2, econ.PURE_READ_MILESTONE_DIAMONDS)
        assertEquals(5, econ.FULL_BATCH_CLEAR_DIAMONDS)
        assertEquals(2_500, econ.BATCH_EARLY_UNLOCK_COINS)
        assertEquals(listOf(50, 75, 100, 125, 150, 200, 200), econ.DAILY_CHECKIN_COINS)
        assertEquals(1, econ.checkInDiamondsForDay(7))
        assertEquals(0, econ.checkInDiamondsForDay(1))
    }

    @Test
    fun multiplayerSpec_boundsPresetsAndPreservesOfflineLevelsCurve() {
        val mp = com.example.domain.model.MultiplayerSpec

        // Multiplayer bounds & presets
        assertEquals(2_000, mp.MIN_WORDS)
        assertEquals(30_000, mp.MAX_WORDS)
        assertEquals(5_000, mp.DEFAULT_WORDS)
        assertEquals(listOf(2_000, 5_000, 10_000, 15_000, 20_000, 30_000), mp.WORD_COUNT_PRESETS)
        assertTrue(mp.WORD_COUNT_PRESETS.all { it in mp.MIN_WORDS..mp.MAX_WORDS })
        assertEquals(2_000, mp.clampWordCount(500))
        assertEquals(15_000, mp.clampWordCount(15_000))
        assertEquals(30_000, mp.clampWordCount(50_000))

        // Difficulty & stakes
        assertEquals(0, mp.MIN_DIFFICULTY_LEVEL)
        assertEquals(10, mp.MAX_DIFFICULTY_LEVEL)
        assertEquals(0, mp.clampDifficultyLevel(-3))
        assertEquals(10, mp.clampDifficultyLevel(12))
        assertEquals(0, mp.PVP_1V1_STAKE_COINS)
        assertEquals(listOf(50, 100, 200), mp.TVT_STAKE_TIERS_COINS)
        assertTrue(mp.isValidTvTStake(50))
        assertTrue(mp.isValidTvTStake(100))
        assertTrue(mp.isValidTvTStake(200))
        assertFalse(mp.isValidTvTStake(25))
        assertFalse(mp.isValidTvTStake(500))
        assertEquals(0, mp.tvtRakePercent(50))
        assertEquals(5, mp.tvtRakePercent(100))
        assertEquals(5, mp.tvtRakePercent(200))
        assertEquals(5, mp.MAX_REWARDED_FREE_DUELS_PER_DAY)

        // Offline Levels 1..10,000 curve remains completely untouched (1k -> 20k)
        assertEquals(1_000, LevelSpec.MIN_PASSAGE_WORDS)
        assertEquals(20_000, LevelSpec.MAX_PASSAGE_WORDS)
        assertEquals(1_000, LevelSpec.offlineCampaignWordCount(1))
        assertEquals(20_000, LevelSpec.offlineCampaignWordCount(LevelSpec.MAX_CAMPAIGN_LEVEL))
        assertTrue(LevelSpec.offlineCampaignWordCount(5_000) in 2_000..5_000)
    }

    @Test
    fun textCleaner_cleanLevelPassageSupports30kMultiplayerWordBudget() {
        val sentence = "Curiosity guides every careful reader across dense chapters of history and science." // 12 words
        val paragraph = List(10) { sentence }.joinToString(" ") // 120 words per paragraph
        // 260 paragraphs * 120 words = 31,200 words (exceeds both 20k Levels cap and 30k MP cap)
        val rawPassage = List(260) { paragraph }.joinToString("\n\n")

        val cleaned = TextCleaner.cleanLevelPassage(
            rawText = rawPassage,
            maxWords = com.example.domain.model.MultiplayerSpec.MAX_WORDS
        )
        val wordCount = TextCleaner.countWords(cleaned)

        assertTrue("Expected > 20,000 words so 20k cap is not hit, got $wordCount", wordCount > 20_000)
        assertTrue("Expected <= 30,000 words, got $wordCount", wordCount <= 30_000)
        assertTrue("Expected near-full 30k fill (>= 29,900), got $wordCount", wordCount >= 29_900)
        assertTrue("Expected clean sentence ending", cleaned.endsWith('.'))
    }
}
