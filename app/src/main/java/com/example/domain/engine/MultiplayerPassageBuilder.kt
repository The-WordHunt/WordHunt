package com.example.domain.engine

import com.example.domain.model.GameMode
import com.example.domain.model.LevelSpec
import com.example.domain.model.MultiplayerSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import com.example.domain.model.PuzzleSession
import com.example.domain.model.TargetDisplayMode
import com.example.domain.model.TargetWord
import com.example.domain.model.VsModeConstants
import com.example.domain.model.WordClueKind
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import kotlin.random.Random

enum class MultiplayerSourceType(val wireName: String) {
    TOPIC_PACK("TOPIC_PACK"),
    LEVEL_BATCH("LEVEL_BATCH"),
    NEWS_PACK("NEWS_PACK");

    companion object {
        fun fromWireName(raw: String?): MultiplayerSourceType =
            entries.firstOrNull { it.wireName.equals(raw?.trim(), ignoreCase = true) } ?: TOPIC_PACK
    }
}

class PassageHashMismatchException(
    val expectedHash: String,
    val actualHash: String
) : IllegalStateException("Passage hash mismatch (expected ${expectedHash.take(12)}…, got ${actualHash.take(12)}…).")

class InsufficientPassageWordsException(
    val requiredWords: Int,
    val availableWords: Int,
    packId: String
) : IllegalStateException("Pack '$packId' has only $availableWords usable words (need at least $requiredWords).")

data class MultiplayerClueSpec(
    val id: String,
    val word: String,
    val normalizedWord: String,
    val blankedDisplay: String,
    val jumbledDisplay: String,
    val contextClue: String,
    val clueKind: String,
    val clueDisplay: String,
    val sentenceIndices: List<Int>
) {
    fun toTargetWord(): TargetWord {
        val kind = WordClueKind.entries.firstOrNull { it.name == clueKind } ?: WordClueKind.DIRECT
        return TargetWord(
            id = id,
            word = word,
            normalizedWord = normalizedWord,
            blankedDisplay = blankedDisplay,
            jumbledDisplay = jumbledDisplay,
            contextClue = contextClue,
            clueKind = kind,
            clueDisplay = clueDisplay,
            sentenceIndices = sentenceIndices.toSet(),
            found = false,
            foundTokenId = null
        )
    }

    fun toFirestoreMap(): Map<String, Any> = linkedMapOf(
        "id" to id,
        "word" to word,
        "normalizedWord" to normalizedWord,
        "blankedDisplay" to blankedDisplay,
        "jumbledDisplay" to jumbledDisplay,
        "contextClue" to contextClue,
        "clueKind" to clueKind,
        "clueDisplay" to clueDisplay,
        "sentenceIndices" to sentenceIndices.map { it.toLong() }
    )

    companion object {
        fun fromTargetWord(target: TargetWord): MultiplayerClueSpec = MultiplayerClueSpec(
            id = target.id,
            word = target.word,
            normalizedWord = target.normalizedWord,
            blankedDisplay = target.blankedDisplay,
            jumbledDisplay = target.jumbledDisplay,
            contextClue = target.contextClue,
            clueKind = target.clueKind.name,
            clueDisplay = target.clueDisplay,
            sentenceIndices = target.sentenceIndices.sorted()
        )

        fun fromFirestoreMap(map: Map<*, *>): MultiplayerClueSpec? {
            val id = map["id"] as? String ?: return null
            val word = map["word"] as? String ?: return null
            val normalizedWord = map["normalizedWord"] as? String ?: return null
            val indices = (map["sentenceIndices"] as? List<*>)
                ?.mapNotNull { (it as? Number)?.toInt() }
                .orEmpty()
            return MultiplayerClueSpec(
                id = id,
                word = word,
                normalizedWord = normalizedWord,
                blankedDisplay = (map["blankedDisplay"] as? String).orEmpty(),
                jumbledDisplay = (map["jumbledDisplay"] as? String).orEmpty(),
                contextClue = (map["contextClue"] as? String).orEmpty(),
                clueKind = (map["clueKind"] as? String) ?: WordClueKind.DIRECT.name,
                clueDisplay = (map["clueDisplay"] as? String) ?: word,
                sentenceIndices = indices
            )
        }
    }
}

/**
 * Compact Firestore-ready descriptor for a synchronized multiplayer passage (`2k–30k` words).
 * Only metadata + locked shared clues are stored in Firestore; passage text always loads from CDN.
 */
data class MultiplayerPassageSpec(
    val sourceType: MultiplayerSourceType,
    val packId: String,
    val segmentIds: List<String>,
    val targetWordCount: Int,
    val difficultyLevel: Int,
    val displayMode: String = "MIXED",
    val seed: Long,
    val sha256Hint: String = "",
    val sharedClues: List<MultiplayerClueSpec> = emptyList()
) {
    fun normalizedDisplayMode(): String {
        val upper = displayMode.trim().uppercase(Locale.ROOT)
        return if (upper in VALID_DISPLAY_MODES) upper else "MIXED"
    }

    fun toFirestoreMap(): Map<String, Any> {
        val map = linkedMapOf<String, Any>(
            "sourceType" to sourceType.wireName,
            "packId" to packId.trim().take(128),
            "segmentIds" to segmentIds.take(MultiplayerPassageBuilder.MAX_SEGMENT_IDS),
            "targetWordCount" to targetWordCount.coerceIn(1, MultiplayerSpec.MAX_WORDS),
            "difficultyLevel" to VsModeConstants.clampDifficultyLevel(difficultyLevel),
            "displayMode" to normalizedDisplayMode(),
            "seed" to seed
        )
        if (sha256Hint.isNotBlank()) {
            map["sha256Hint"] = sha256Hint.trim().lowercase(Locale.ROOT).take(128)
        }
        if (sharedClues.isNotEmpty()) {
            map["sharedClues"] = sharedClues
                .take(MultiplayerPassageBuilder.MAX_SHARED_CLUES)
                .map { it.toFirestoreMap() }
        }
        return map
    }

    companion object {
        val VALID_DISPLAY_MODES = setOf(
            "MIXED",
            "DIRECT",
            "SYNONYM",
            "ANTONYM",
            "DEFINITION",
            "CONTEXT",
            "BLANKS",
            "JUMBLED"
        )

        fun fromFirestoreMap(map: Map<*, *>): MultiplayerPassageSpec? {
            val packId = (map["packId"] as? String)?.trim().orEmpty()
            if (packId.isEmpty()) return null
            val segmentIds = (map["segmentIds"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()
            if (segmentIds.isEmpty()) return null
            val targetWords = (map["targetWordCount"] as? Number)?.toInt() ?: return null
            val diffLevel = (map["difficultyLevel"] as? Number)?.toInt() ?: 5
            val seed = (map["seed"] as? Number)?.toLong() ?: 0L
            val displayMode = ((map["displayMode"] as? String) ?: "MIXED").uppercase(Locale.ROOT)
            val shaHint = (map["sha256Hint"] as? String).orEmpty()
            val clues = (map["sharedClues"] as? List<*>)
                ?.mapNotNull { item -> (item as? Map<*, *>)?.let(MultiplayerClueSpec::fromFirestoreMap) }
                .orEmpty()
            return MultiplayerPassageSpec(
                sourceType = MultiplayerSourceType.fromWireName(map["sourceType"] as? String),
                packId = packId,
                segmentIds = segmentIds.take(MultiplayerPassageBuilder.MAX_SEGMENT_IDS),
                targetWordCount = targetWords.coerceIn(1, MultiplayerSpec.MAX_WORDS),
                difficultyLevel = VsModeConstants.clampDifficultyLevel(diffLevel),
                displayMode = if (displayMode in VALID_DISPLAY_MODES) displayMode else "MIXED",
                seed = seed,
                sha256Hint = shaHint,
                sharedClues = clues.take(MultiplayerPassageBuilder.MAX_SHARED_CLUES)
            )
        }
    }
}

data class PassageSegmentInput(
    val id: String,
    val title: String,
    val body: String,
    val theme: String = "MIXED",
    val sourceName: String = ""
)

data class BuiltMultiplayerPassage(
    val spec: MultiplayerPassageSpec,
    val document: PassageDocument,
    val passageHash: String,
    val wordCount: Int,
    val session: PuzzleSession
)

/**
 * Pure-Kotlin deterministic builder for synchronized `2,000–30,000`-word multiplayer passages.
 * Guarantees every client with the same `(packId, segmentIds, targetWordCount, difficulty, seed)`
 * produces the exact same canonical body, SHA-256 `passageHash`, and locked `sharedClues`.
 */
object MultiplayerPassageBuilder {

    const val MAX_SEGMENT_IDS = VsModeConstants.MAX_PASSAGE_SEGMENT_IDS
    const val MAX_SHARED_CLUES = VsModeConstants.MAX_SHARED_CLUES
    const val SEGMENT_DIVIDER = "\n\n———\n\n"
    private const val MIN_SEGMENT_BODY_WORDS = 40
    private const val SENTENCE_BOUNDARY_TOLERANCE_WORDS = 120

    fun normalizeCanonicalText(text: String): String =
        text.replace("\r\n", "\n").replace("\r", "\n").trim()

    fun computeSha256Hex(canonicalText: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = normalizeCanonicalText(canonicalText).toByteArray(StandardCharsets.UTF_8)
        return digest.digest(bytes).joinToString(separator = "") { b ->
            "%02x".format(Locale.US, b.toInt() and 0xff)
        }
    }

    /**
     * Canonically sorts segments by `id`, deterministically shuffles them using [seed],
     * and returns the minimum ordered prefix of distinct segment IDs whose combined raw
     * word count reaches [targetWordCount] (capped at [MAX_SEGMENT_IDS] for Firestore rules).
     */
    fun selectSegmentIdsForWordCount(
        segments: List<PassageSegmentInput>,
        targetWordCount: Int,
        seed: Long
    ): List<String> {
        val safeTarget = MultiplayerSpec.clampWordCount(targetWordCount)
        val eligible = segments
            .filter { it.id.isNotBlank() && it.body.isNotBlank() && TextCleaner.countWords(it.body) >= MIN_SEGMENT_BODY_WORDS }
            .distinctBy { it.id }
            .sortedBy { it.id }
        if (eligible.isEmpty()) return emptyList()

        val rng = Random(seed)
        val shuffled = eligible.toMutableList()
        for (i in shuffled.lastIndex downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = shuffled[i]
            shuffled[i] = shuffled[j]
            shuffled[j] = tmp
        }

        val picked = ArrayList<String>(minOf(shuffled.size, MAX_SEGMENT_IDS))
        var cumulativeWords = 0
        for (segment in shuffled) {
            if (picked.size >= MAX_SEGMENT_IDS) break
            val segWords = TextCleaner.countWords(segment.body)
            picked.add(segment.id)
            cumulativeWords += segWords
            // Add a small headroom buffer so post-cleaning boilerplate removal still meets targetWordCount.
            if (cumulativeWords >= safeTarget + 150) break
        }
        return picked
    }

    fun buildMultiplayerLevelSpec(
        targetWordCount: Int,
        difficultyLevel: Int,
        displayMode: String,
        clueCountOverride: Int? = null,
        clueTypesOverride: List<String>? = null
    ): LevelSpec {
        val safeWords = targetWordCount.coerceIn(1, MultiplayerSpec.MAX_WORDS)
        val safeDifficulty = VsModeConstants.clampDifficultyLevel(difficultyLevel)
        val modeUpper = displayMode.trim().uppercase(Locale.ROOT)
        val targetMode = when (modeUpper) {
            "DIRECT" -> TargetDisplayMode.DIRECT
            "JUMBLED" -> TargetDisplayMode.JUMBLED
            "BLANKS" -> TargetDisplayMode.BLANKS
            "SYNONYM" -> TargetDisplayMode.SYNONYM
            "ANTONYM" -> TargetDisplayMode.ANTONYM
            "DEFINITION" -> TargetDisplayMode.DEFINITION
            else -> TargetDisplayMode.MIXED
        }
        val baseSpec = HuntDifficultyCatalog.specFor(
            customLevel = safeDifficulty,
            displayMode = targetMode,
            theme = PassageTheme.MIXED,
            isCustomParagraph = false
        )
        val customKinds = VsModeConstants.sanitizeClueTypes(clueTypesOverride)
            .takeIf { !clueTypesOverride.isNullOrEmpty() && "MIXED" !in it }
            ?.mapNotNull { code ->
                when (code) {
                    "DIRECT" -> WordClueKind.DIRECT
                    "SYNONYM" -> WordClueKind.SYNONYM
                    "ANTONYM" -> WordClueKind.ANTONYM
                    "DEFINITION" -> WordClueKind.DEFINITION
                    "CONTEXT" -> WordClueKind.CONTEXT
                    "BLANKS" -> WordClueKind.BLANKS
                    "JUMBLED" -> WordClueKind.JUMBLED
                    else -> null
                }
            }
            ?.takeIf { it.isNotEmpty() }
        val allowedKinds = when {
            customKinds != null -> customKinds
            modeUpper == "CONTEXT" -> listOf(WordClueKind.CONTEXT)
            else -> baseSpec.allowedClueKinds
        }
        val resolvedClueCount = clueCountOverride
            ?.let { VsModeConstants.clampCustomClueCount(it) }
            ?: baseSpec.targetWordCount
        return baseSpec.copy(
            targetWordCount = resolvedClueCount,
            maxPassageWords = safeWords,
            allowedClueKinds = allowedKinds,
            tierName = "Duel Lv $safeDifficulty",
            difficultyProfile = baseSpec.difficultyProfile.copy(
                targetWordCount = resolvedClueCount,
                allowedClueKinds = allowedKinds
            )
        )
    }

    /**
     * Locked Vs-Mode **single shared paragraph** builder for Topic + `LV 0..10`.
     * Uses [HuntDifficultyCatalog.wordsFor] when [maxWordsOverride] is omitted so short/medium
     * Topic paragraphs aren't artificially forced up to `2,000` words, produces deterministic
     * ordered `sharedClues` (`Clue 1..N`), and verifies the canonical SHA-256 hash.
     */
    fun buildFromSingleParagraph(
        sourceType: MultiplayerSourceType = MultiplayerSourceType.TOPIC_PACK,
        packId: String,
        segment: PassageSegmentInput,
        difficultyLevel: Int,
        displayMode: String = "MIXED",
        seed: Long,
        maxWordsOverride: Int? = null,
        expectedPassageHash: String? = null,
        sharedCluesOverride: List<MultiplayerClueSpec>? = null
    ): Result<BuiltMultiplayerPassage> {
        val safeDifficulty = VsModeConstants.clampDifficultyLevel(difficultyLevel)
        val targetWords = (maxWordsOverride ?: HuntDifficultyCatalog.wordsFor(safeDifficulty))
            .coerceIn(1, MultiplayerSpec.MAX_WORDS)
        return buildFromOrderedSegmentsInternal(
            sourceType = sourceType,
            packId = packId,
            orderedSegments = listOf(segment),
            safeTargetWords = targetWords,
            difficultyLevel = safeDifficulty,
            displayMode = displayMode,
            seed = seed,
            expectedPassageHash = expectedPassageHash,
            sharedCluesOverride = sharedCluesOverride,
            isNewsPack = sourceType == MultiplayerSourceType.NEWS_PACK,
            requireFullWordCount = false,
            subtitlePrefix = "Live Vs"
        )
    }

    fun buildFromOrderedSegments(
        sourceType: MultiplayerSourceType,
        packId: String,
        orderedSegments: List<PassageSegmentInput>,
        targetWordCount: Int,
        difficultyLevel: Int,
        displayMode: String = "MIXED",
        seed: Long,
        expectedPassageHash: String? = null,
        sharedCluesOverride: List<MultiplayerClueSpec>? = null,
        isNewsPack: Boolean = sourceType == MultiplayerSourceType.NEWS_PACK,
        requireFullWordCount: Boolean = false,
        clueCountOverride: Int? = null,
        clueTypesOverride: List<String>? = null
    ): Result<BuiltMultiplayerPassage> = buildFromOrderedSegmentsInternal(
        sourceType = sourceType,
        packId = packId,
        orderedSegments = orderedSegments,
        safeTargetWords = VsModeConstants.clampCustomWordCount(targetWordCount),
        difficultyLevel = difficultyLevel,
        displayMode = displayMode,
        seed = seed,
        expectedPassageHash = expectedPassageHash,
        sharedCluesOverride = sharedCluesOverride,
        isNewsPack = isNewsPack,
        requireFullWordCount = requireFullWordCount,
        subtitlePrefix = "Live Duel",
        clueCountOverride = clueCountOverride,
        clueTypesOverride = clueTypesOverride
    )

    private fun buildFromOrderedSegmentsInternal(
        sourceType: MultiplayerSourceType,
        packId: String,
        orderedSegments: List<PassageSegmentInput>,
        safeTargetWords: Int,
        difficultyLevel: Int,
        displayMode: String = "MIXED",
        seed: Long,
        expectedPassageHash: String? = null,
        sharedCluesOverride: List<MultiplayerClueSpec>? = null,
        isNewsPack: Boolean = sourceType == MultiplayerSourceType.NEWS_PACK,
        requireFullWordCount: Boolean = false,
        subtitlePrefix: String = "Live Duel",
        clueCountOverride: Int? = null,
        clueTypesOverride: List<String>? = null
    ): Result<BuiltMultiplayerPassage> = runCatching {
        val safeDifficulty = VsModeConstants.clampDifficultyLevel(difficultyLevel)
        val safeDisplayMode = if (displayMode.trim().uppercase(Locale.ROOT) in MultiplayerPassageSpec.VALID_DISPLAY_MODES) {
            displayMode.trim().uppercase(Locale.ROOT)
        } else {
            "MIXED"
        }
        val cleanSegments = orderedSegments.filter { it.id.isNotBlank() && it.body.isNotBlank() }
        if (cleanSegments.isEmpty()) {
            throw InsufficientPassageWordsException(safeTargetWords, 0, packId)
        }

        val combinedRaw = buildString {
            cleanSegments.forEachIndexed { idx, seg ->
                val scrubbed = if (isNewsPack) TextCleaner.stripPhotoCredits(seg.body) else seg.body
                val trimmed = normalizeCanonicalText(scrubbed)
                if (trimmed.isEmpty()) return@forEachIndexed
                if (isNotEmpty()) append(SEGMENT_DIVIDER)
                append(trimmed)
            }
        }

        val canonicalBody = normalizeCanonicalText(
            TextCleaner.cleanLevelPassage(combinedRaw, maxWords = safeTargetWords)
        )
        val actualWordCount = TextCleaner.countWords(canonicalBody)
        val minAllowedWords = if (requireFullWordCount) {
            (safeTargetWords - SENTENCE_BOUNDARY_TOLERANCE_WORDS).coerceAtLeast(500)
        } else {
            1
        }
        if (actualWordCount < minAllowedWords) {
            throw InsufficientPassageWordsException(
                requiredWords = minAllowedWords,
                availableWords = actualWordCount,
                packId = packId
            )
        }

        val passageHash = computeSha256Hex(canonicalBody)
        val expected = expectedPassageHash?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (expected.isNotEmpty() && expected != passageHash) {
            throw PassageHashMismatchException(expectedHash = expected, actualHash = passageHash)
        }

        val leadSegment = cleanSegments.first()
        val resolvedSource = when (sourceType) {
            MultiplayerSourceType.LEVEL_BATCH -> PassageSource.OFFLINE_LEVEL
            MultiplayerSourceType.NEWS_PACK -> PassageSource.NEWS
            MultiplayerSourceType.TOPIC_PACK -> PassageSource.WIKIPEDIA
        }
        val resolvedTheme = PassageTheme.entries.firstOrNull {
            it.name.equals(leadSegment.theme.trim(), ignoreCase = true)
        } ?: PassageTheme.MIXED

        val segmentIds = cleanSegments.map { it.id }.take(MAX_SEGMENT_IDS)
        val doc = PassageDocument(
            id = "mp_${packId}_${seed}",
            title = leadSegment.title.trim().ifBlank { "Multiplayer Match" },
            subtitle = "$subtitlePrefix · $actualWordCount words · Lv $safeDifficulty",
            source = resolvedSource,
            theme = resolvedTheme,
            cleanedBody = canonicalBody,
            wordCount = actualWordCount
        )

        val levelSpec = buildMultiplayerLevelSpec(
            targetWordCount = safeTargetWords,
            difficultyLevel = safeDifficulty,
            displayMode = safeDisplayMode,
            clueCountOverride = clueCountOverride,
            clueTypesOverride = clueTypesOverride
        )
        val deterministicAttempt = ((seed and 0x7FFF_FFFFL) % 1_000L).toInt()
        val generatedSession = PuzzleGenerator.buildSession(
            document = doc,
            levelSpec = levelSpec,
            isJourneyMode = false,
            gameMode = GameMode.HUNT,
            attemptIndex = deterministicAttempt,
            deterministicSeed = seed
        )

        val finalSession = if (!sharedCluesOverride.isNullOrEmpty()) {
            generatedSession.copy(
                targetWords = sharedCluesOverride.take(MAX_SHARED_CLUES).map { it.toTargetWord() }
            )
        } else {
            generatedSession
        }

        val lockedClues = if (!sharedCluesOverride.isNullOrEmpty()) {
            sharedCluesOverride.take(MAX_SHARED_CLUES)
        } else {
            finalSession.targetWords.take(MAX_SHARED_CLUES).map { MultiplayerClueSpec.fromTargetWord(it) }
        }

        val finalSpec = MultiplayerPassageSpec(
            sourceType = sourceType,
            packId = packId,
            segmentIds = segmentIds,
            targetWordCount = safeTargetWords,
            difficultyLevel = safeDifficulty,
            displayMode = safeDisplayMode,
            seed = seed,
            sha256Hint = passageHash,
            sharedClues = lockedClues
        )

        BuiltMultiplayerPassage(
            spec = finalSpec,
            document = finalSession.document,
            passageHash = passageHash,
            wordCount = actualWordCount,
            session = finalSession
        )
    }
}
