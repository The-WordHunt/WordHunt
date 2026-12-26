package com.example.domain.engine

import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageTheme
import com.example.domain.model.PassageToken
import com.example.domain.model.PuzzleSession
import com.example.domain.model.SentenceChunk
import com.example.domain.model.ShrinkLevel
import com.example.domain.model.TargetWord
import com.example.domain.model.WordClueKind
import java.util.Locale

object PuzzleGenerator {

    private val stopWords = setOf(
        "about", "above", "across", "after", "again", "against", "almost", "alone", "along",
        "already", "although", "always", "among", "another", "answer", "anyone", "anything",
        "anywhere", "around", "asked", "away", "became", "because", "become", "becomes",
        "before", "began", "begin", "beginning", "behind", "being", "below", "beneath",
        "beside", "between", "beyond", "both", "bring", "brought", "build", "built",
        "called", "cannot", "carry", "cause", "certain", "clear", "close", "comes", "coming",
        "common", "complete", "consider", "continue", "could", "course", "create", "current",
        "during", "earlier", "early", "either", "enough", "entire", "especially", "even",
        "every", "everyone", "everything", "example", "except", "extra", "famous", "farther",
        "first", "following", "forever", "found", "fourth", "from", "front", "further",
        "general", "given", "gives", "going", "great", "greater", "greatest", "group",
        "having", "heard", "herself", "himself", "however", "hundred", "important", "include",
        "including", "indeed", "inside", "instead", "interest", "into", "itself", "known",
        "large", "larger", "largest", "later", "least", "leave", "length", "less", "letter",
        "level", "light", "likely", "little", "living", "local", "longer", "looked", "looking",
        "lower", "mainly", "making", "many", "matter", "maybe", "meaning", "means", "meant",
        "measure", "member", "members", "might", "million", "modern", "moment", "month",
        "months", "moreover", "morning", "mostly", "mother", "moved", "moving", "multiple",
        "myself", "named", "natural", "nearly", "necessary", "neither", "never", "newly",
        "nothing", "number", "numbers", "object", "often", "order", "original", "other",
        "others", "otherwise", "outside", "overall", "paper", "particular", "particularly",
        "parts", "passed", "people", "percent", "perhaps", "period", "person", "place",
        "placed", "places", "plain", "point", "points", "possible", "possibly", "power",
        "present", "probably", "problem", "process", "produce", "program", "provide", "public",
        "purpose", "quite", "rather", "reached", "really", "reason", "recent", "recently",
        "record", "region", "related", "remain", "remained", "remains", "report", "require",
        "research", "result", "results", "return", "right", "round", "running", "saying",
        "second", "section", "seems", "several", "shall", "short", "should", "showed",
        "shown", "shows", "significant", "similar", "simple", "simply", "since", "single",
        "small", "smaller", "smallest", "social", "someone", "something", "sometimes", "somewhat",
        "sound", "source", "space", "special", "specific", "started", "state", "states",
        "still", "story", "study", "subject", "such", "suddenly", "sufficient", "suggest",
        "support", "system", "taken", "takes", "taking", "telling", "terms", "thank", "thanks",
        "their", "theirs", "themselves", "there", "therefore", "these", "thing", "things",
        "think", "thinking", "third", "those", "though", "thought", "thousand", "three",
        "through", "throughout", "times", "today", "together", "toward", "towards", "tried",
        "trying", "turned", "under", "understand", "united", "unless", "until", "upper",
        "usually", "using", "value", "values", "various", "version", "viewed", "wants",
        "water", "where", "whereas", "whether", "which", "while", "whose", "within", "without",
        "woman", "women", "words", "worked", "working", "works", "world", "would", "write",
        "written", "wrong", "wrote", "years", "yesterday", "young", "yourself"
    )

    private val suffixShields = listOf(
        "ations", "ation", "ingly", "fully", "lessly", "ously", "edly", "ments",
        "ment", "ness", "ities", "ity", "ables", "ible", "able", "ally", "ings", "ing"
    )
    private val rareGiveawayLetters = setOf('q', 'x', 'z', 'j')
    private val tokenSplitRegex = Regex("""(\p{L}+(?:['’]\p{L}+)*|\d+|[^\s\p{L}\d]+|\s+)""")

    fun buildSession(
        document: PassageDocument,
        levelSpec: LevelSpec,
        isJourneyMode: Boolean,
        gameMode: com.example.domain.model.GameMode = if (isJourneyMode) com.example.domain.model.GameMode.LEVELS else com.example.domain.model.GameMode.HUNT,
        attemptIndex: Int = 0,
        deterministicSeed: Long? = null
    ): PuzzleSession {
        val wordCap = if (document.source == com.example.domain.model.PassageSource.CUSTOM) {
            HuntDifficultyCatalog.CUSTOM_PARAGRAPH_WORD_LIMIT
        } else {
            levelSpec.maxPassageWords
        }
        val cappedBody = TextCleaner.cleanCustomText(document.cleanedBody, maxWords = wordCap)
        val scopedDoc = document.copy(
            cleanedBody = cappedBody,
            wordCount = TextCleaner.countWords(cappedBody)
        )
        val sentences = tokenizePassage(cappedBody)
        val targets = selectBrilliantStratifiedTargets(
            sentences = sentences,
            levelSpec = levelSpec,
            theme = scopedDoc.theme,
            handcraftedClues = scopedDoc.handcraftedClues,
            attemptIndex = attemptIndex,
            deterministicSeed = deterministicSeed
        )
        val totalWords = sentences.sumOf { it.wordCount }
        return PuzzleSession(
            document = scopedDoc,
            allSentences = sentences,
            visibleSentences = sentences,
            targetWords = targets,
            shrinkLevel = ShrinkLevel.FULL,
            levelSpec = levelSpec,
            isJourneyMode = isJourneyMode,
            gameMode = gameMode,
            fullWordCount = totalWords,
            visibleWordCount = totalWords
        )
    }

    fun tokenizePassage(text: String): List<SentenceChunk> {
        val paragraphs = text.split(Regex("""\n{2,}"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val sentenceChunks = mutableListOf<SentenceChunk>()
        var globalSentenceIdx = 0
        var globalTokenIdx = 0

        paragraphs.forEachIndexed { paragraphIndex, paragraph ->
            val rawSentences = splitIntoSentences(paragraph)
            for (rawSentence in rawSentences) {
                val trimmedSentence = rawSentence.trim()
                if (trimmedSentence.isEmpty()) continue
                val tokens = mutableListOf<PassageToken>()
                val matches = tokenSplitRegex.findAll(trimmedSentence)
                for (match in matches) {
                    val tokenText = match.value
                    val isWord = tokenText.firstOrNull()?.isLetter() == true
                    val normalized = if (isWord) normalizeWord(tokenText) else ""
                    tokens.add(
                        PassageToken(
                            id = "tok_${globalTokenIdx++}",
                            text = tokenText,
                            normalizedWord = normalized,
                            isWord = isWord,
                            sentenceIndex = globalSentenceIdx,
                            paragraphIndex = paragraphIndex
                        )
                    )
                }
                if (tokens.any { it.isWord }) {
                    sentenceChunks.add(
                        SentenceChunk(
                            index = globalSentenceIdx,
                            paragraphIndex = paragraphIndex,
                            tokens = tokens
                        )
                    )
                    globalSentenceIdx++
                }
            }
        }
        return sentenceChunks
    }

    private fun splitIntoSentences(paragraph: String): List<String> {
        val results = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < paragraph.length) {
            val ch = paragraph[i]
            current.append(ch)
            val isSentenceEnd = (ch == '.' || ch == '!' || ch == '?')
            if (isSentenceEnd) {
                val nextIsQuoteOrSpace = i + 1 >= paragraph.length ||
                    paragraph[i + 1].isWhitespace() ||
                    paragraph[i + 1] == '"' ||
                    paragraph[i + 1] == '”'
                val prevWord = current.toString().trimEnd('.', '!', '?').substringAfterLast(' ')
                val isAbbreviation = prevWord.length <= 2 && prevWord.all { it.isLetter() }
                if (nextIsQuoteOrSpace && !isAbbreviation && current.length > 20) {
                    if (i + 1 < paragraph.length && (paragraph[i + 1] == '"' || paragraph[i + 1] == '”')) {
                        i++
                        current.append(paragraph[i])
                    }
                    results.add(current.toString().trim())
                    current.clear()
                }
            }
            i++
        }
        if (current.isNotBlank()) {
            results.add(current.toString().trim())
        }
        return results
    }

    private data class CandidateInfo(
        val normalized: String,
        val displayWord: String,
        val rootKey: String,
        val score: Int,
        val isProperNoun: Boolean,
        val positions: List<Int>,
        val sentenceIndices: Set<Int>
    )

    private fun selectBrilliantStratifiedTargets(
        sentences: List<SentenceChunk>,
        levelSpec: LevelSpec,
        theme: PassageTheme,
        handcraftedClues: Map<String, String>,
        attemptIndex: Int = 0,
        deterministicSeed: Long? = null
    ): List<TargetWord> {
        val wordTokens = mutableListOf<PassageToken>()
        val isSentenceStartByPos = mutableListOf<Boolean>()
        val allDistinctPrefix3 = mutableMapOf<String, MutableSet<String>>()
        val midSentenceCapNorms = mutableSetOf<String>()

        for (chunk in sentences) {
            var wordInSentence = 0
            for (token in chunk.tokens) {
                if (!token.isWord) continue
                val pos = wordTokens.size
                wordTokens.add(token)
                val isStart = wordInSentence == 0
                isSentenceStartByPos.add(isStart)
                val norm = token.normalizedWord
                if (norm.length >= 4) {
                    allDistinctPrefix3.getOrPut(norm.take(3)) { mutableSetOf() }.add(norm)
                }
                if (!isStart && token.text.firstOrNull()?.isUpperCase() == true) {
                    midSentenceCapNorms.add(norm)
                }
                wordInSentence++
            }
        }
        if (wordTokens.isEmpty()) return emptyList()

        val capitalDensity = midSentenceCapNorms.size
        val profile = levelSpec.difficultyProfile

        val positionsByNorm = mutableMapOf<String, MutableList<Int>>()
        val firstDisplayByNorm = mutableMapOf<String, String>()
        val sentenceIndicesByNorm = mutableMapOf<String, MutableSet<Int>>()
        val capitalizedCountByNorm = mutableMapOf<String, Int>()
        val midSentenceCapCountByNorm = mutableMapOf<String, Int>()
        val totalCountByNorm = mutableMapOf<String, Int>()
        val isLoremMode = theme == PassageTheme.GIBBERISH || theme == PassageTheme.LOREM_IPSUM
        val isWordSwarmMode = theme == PassageTheme.WORD_SWARM
        val effectiveMinLength = if (isWordSwarmMode && levelSpec.levelNumber <= 4) 3 else levelSpec.minWordLength

        val fallbackRelaxedNorms = mutableSetOf<String>()

        fun registerToken(wordPos: Int, token: PassageToken) {
            val norm = token.normalizedWord
            positionsByNorm.getOrPut(norm) { mutableListOf() }.add(wordPos)
            firstDisplayByNorm.putIfAbsent(norm, token.text.lowercase(Locale.ROOT))
            sentenceIndicesByNorm.getOrPut(norm) { mutableSetOf() }.add(token.sentenceIndex)
            totalCountByNorm[norm] = (totalCountByNorm[norm] ?: 0) + 1
            if (token.text.firstOrNull()?.isUpperCase() == true) {
                capitalizedCountByNorm[norm] = (capitalizedCountByNorm[norm] ?: 0) + 1
                if (!isSentenceStartByPos[wordPos]) {
                    midSentenceCapCountByNorm[norm] = (midSentenceCapCountByNorm[norm] ?: 0) + 1
                }
            }
        }

        wordTokens.forEachIndexed { wordPos, token ->
            val norm = token.normalizedWord
            if (isLoremMode) {
                if (norm.length < effectiveMinLength) return@forEachIndexed
                if (token.text.contains('\'') || token.text.contains('’')) return@forEachIndexed
            } else {
                if (norm.length < effectiveMinLength) return@forEachIndexed
                if (norm in stopWords) return@forEachIndexed
                if (isWordSwarmMode && norm in WordSwarmGenerator.swarmStopWords) return@forEachIndexed
                if (token.text.contains('\'') || token.text.contains('’')) return@forEachIndexed
            }
            registerToken(wordPos, token)
        }

        // On short user paragraphs or tight passages at high difficulty, strict length (>=6..7) can starve
        // candidates. Progressively admit shorter non-stopwords (and if needed 4+ char words) while
        // escalating their clue types below so difficulty stays high.
        val targetCount = levelSpec.targetWordCount
        val desiredPoolFloor = (targetCount * 2).coerceAtLeast(targetCount)
        if (!isLoremMode) {
            val currentRoots = positionsByNorm.keys.map { canonicalRoot(it) }.toSet().size
            if (currentRoots < desiredPoolFloor && effectiveMinLength > 4) {
                wordTokens.forEachIndexed { wordPos, token ->
                    val norm = token.normalizedWord
                    if (norm in positionsByNorm) return@forEachIndexed
                    if (norm.length < 4 || norm.length >= effectiveMinLength) return@forEachIndexed
                    if (norm in stopWords) return@forEachIndexed
                    if (isWordSwarmMode && norm in WordSwarmGenerator.swarmStopWords) return@forEachIndexed
                    if (token.text.contains('\'') || token.text.contains('’')) return@forEachIndexed
                    fallbackRelaxedNorms.add(norm)
                    registerToken(wordPos, token)
                }
            }
            if (positionsByNorm.keys.map { canonicalRoot(it) }.toSet().size < targetCount) {
                wordTokens.forEachIndexed { wordPos, token ->
                    val norm = token.normalizedWord
                    if (norm in positionsByNorm) return@forEachIndexed
                    if (norm.length < 3) return@forEachIndexed
                    if (norm in stopWords) return@forEachIndexed
                    if (isWordSwarmMode && norm in WordSwarmGenerator.swarmStopWords) return@forEachIndexed
                    if (token.text.contains('\'') || token.text.contains('’')) return@forEachIndexed
                    fallbackRelaxedNorms.add(norm)
                    registerToken(wordPos, token)
                }
            }
            if (positionsByNorm.keys.map { canonicalRoot(it) }.toSet().size < targetCount) {
                wordTokens.forEachIndexed { wordPos, token ->
                    val norm = token.normalizedWord
                    if (norm in positionsByNorm) return@forEachIndexed
                    if (norm.length < 4) return@forEachIndexed
                    if (token.text.contains('\'') || token.text.contains('’')) return@forEachIndexed
                    fallbackRelaxedNorms.add(norm)
                    registerToken(wordPos, token)
                }
            }
        }

        val allWordsByLength = if (isLoremMode) {
            positionsByNorm.keys.groupBy { it.length }
        } else {
            emptyMap()
        }

        val bestPerRoot = mutableMapOf<String, CandidateInfo>()
        for (norm in positionsByNorm.keys) {
            val positions = positionsByNorm[norm].orEmpty()
            val freq = totalCountByNorm[norm] ?: 1
            val capCount = capitalizedCountByNorm[norm] ?: 0
            val midCapCount = midSentenceCapCountByNorm[norm] ?: 0
            val isHandcrafted = handcraftedClues.containsKey(norm)

            if (isLoremMode) {
                val lengthScore = when {
                    norm.length <= 2 -> -12
                    norm.length in 3..4 -> 10
                    else -> when (profile.camouflageStrictness) {
                        com.example.domain.model.CamouflageStrictness.RELAXED -> when (norm.length) {
                            in 5..7 -> 18
                            in 8..9 -> 13
                            else -> 9
                        }
                        com.example.domain.model.CamouflageStrictness.STANDARD -> when (norm.length) {
                            in 5..8 -> 20
                            in 9..10 -> 15
                            else -> 9
                        }
                        com.example.domain.model.CamouflageStrictness.STRICT_MID_SENTENCE -> when (norm.length) {
                            in 5..10 -> 24
                            else -> 14
                        }
                    }
                }
                val isPureLorem = theme == PassageTheme.LOREM_IPSUM
                val rareLetterAdjustment = if (
                    isPureLorem &&
                    profile.camouflageStrictness == com.example.domain.model.CamouflageStrictness.STRICT_MID_SENTENCE
                ) {
                    if (norm.any { it in rareGiveawayLetters }) -8 else 6
                } else {
                    0 // Pure 26-letter Gibberish treats all letters equally without q/x/z/j penalty
                }
                val camouflageBonus = when (profile.camouflageStrictness) {
                    com.example.domain.model.CamouflageStrictness.RELAXED -> 0
                    com.example.domain.model.CamouflageStrictness.STANDARD -> if (capCount == 0) 8 else -4
                    com.example.domain.model.CamouflageStrictness.STRICT_MID_SENTENCE -> if (capCount == 0) 16 else -14
                } + rareLetterAdjustment
                val frequencyScore = when (profile.frequencyPreference) {
                    com.example.domain.model.FrequencyPreference.REPEAT_FRIENDLY -> when {
                        freq >= 3 -> 22
                        freq == 2 -> 16
                        else -> 4
                    }
                    com.example.domain.model.FrequencyPreference.LOW_REPEAT -> when (freq) {
                        2 -> 18
                        1 -> 14
                        3 -> 6
                        else -> -6
                    }
                    com.example.domain.model.FrequencyPreference.STRICT_UNIQUE_ONE -> when (freq) {
                        1 -> 26
                        2 -> 4
                        else -> -12
                    }
                }
                val prefixNeighbors = (allDistinctPrefix3[norm.take(3)]?.size ?: 1) - 1
                val decoyScore = when (profile.decoyPressure) {
                    com.example.domain.model.DecoyPressure.NONE -> 0
                    com.example.domain.model.DecoyPressure.MILD -> if (prefixNeighbors >= 1) 14 else 0
                    com.example.domain.model.DecoyPressure.HIGH -> when {
                        prefixNeighbors >= 2 -> 26
                        prefixNeighbors >= 1 -> 16
                        else -> 0
                    }
                }
                val candidate = CandidateInfo(
                    normalized = norm,
                    displayWord = firstDisplayByNorm[norm] ?: norm,
                    rootKey = norm,
                    score = lengthScore + camouflageBonus + frequencyScore + decoyScore,
                    isProperNoun = false,
                    positions = positions,
                    sentenceIndices = sentenceIndicesByNorm[norm]?.toSet() ?: emptySet()
                )
                bestPerRoot[norm] = candidate
                continue
            }

            // Only treat as Proper Noun if it is capitalized mid-sentence AND always capitalized (fixes sentence-start false positives)
            val isProperNoun = !isHandcrafted && midCapCount > 0 && capCount == freq

            val lengthScore = if (isWordSwarmMode && norm.length in 3..4) {
                18
            } else when (profile.camouflageStrictness) {
                com.example.domain.model.CamouflageStrictness.RELAXED -> when (norm.length) {
                    in 5..8 -> 18
                    in 9..12 -> 14
                    else -> 10
                }
                com.example.domain.model.CamouflageStrictness.STANDARD -> when (norm.length) {
                    in 5..10 -> 18
                    in 11..13 -> 14
                    else -> 10
                }
                com.example.domain.model.CamouflageStrictness.STRICT_MID_SENTENCE -> {
                    val base = when (norm.length) {
                        in 5..9 -> 22
                        in 10..12 -> 18
                        else -> 12
                    }
                    val rareLetterPenalty = if (norm.any { it in rareGiveawayLetters }) -8 else 6
                    val lowercaseMidBonus = if (capCount == 0) 8 else 0
                    base + rareLetterPenalty + lowercaseMidBonus
                }
            }

            val frequencyScore = when (profile.frequencyPreference) {
                com.example.domain.model.FrequencyPreference.REPEAT_FRIENDLY -> when {
                    freq >= 3 -> 20
                    freq == 2 -> 15
                    else -> 6
                }
                com.example.domain.model.FrequencyPreference.LOW_REPEAT -> when (freq) {
                    2 -> 18
                    1 -> 15
                    3 -> 6
                    else -> -6
                }
                com.example.domain.model.FrequencyPreference.STRICT_UNIQUE_ONE -> when (freq) {
                    1 -> 26
                    2 -> 8
                    3 -> -4
                    else -> -16
                }
            }

            val wordRarity = OfflineLexicon.rarityOf(norm)
            val rarityScore = when (profile.rarityPreference) {
                com.example.domain.model.RarityPreference.COMMON -> when (wordRarity) {
                    VocabRarity.COMMON -> 16
                    VocabRarity.STANDARD -> 8
                    VocabRarity.RARE_LITERARY -> -4
                }
                com.example.domain.model.RarityPreference.BALANCED -> when (wordRarity) {
                    VocabRarity.COMMON -> 8
                    VocabRarity.STANDARD -> 16
                    VocabRarity.RARE_LITERARY -> 12
                }
                com.example.domain.model.RarityPreference.RARE_LITERARY -> when (wordRarity) {
                    VocabRarity.COMMON -> 0
                    VocabRarity.STANDARD -> 12
                    VocabRarity.RARE_LITERARY -> 24
                }
            }

            val prefixNeighbors = (allDistinctPrefix3[norm.take(3)]?.size ?: 1) - 1
            val decoyScore = when (profile.decoyPressure) {
                com.example.domain.model.DecoyPressure.NONE -> 0
                com.example.domain.model.DecoyPressure.MILD -> if (prefixNeighbors >= 1) 10 else 0
                com.example.domain.model.DecoyPressure.HIGH -> when {
                    prefixNeighbors >= 3 -> 22
                    prefixNeighbors >= 1 -> 12
                    else -> 0
                }
            }

            // Smart Proper Noun scoring: rarity + capital density matter instead of blind penalty
            val properNounScore = if (isProperNoun) {
                when {
                    capitalDensity < 6 && profile.difficultyScore >= 30 -> -18 // standalone bright capital is too easy on hard levels
                    capitalDensity >= 8 && freq <= 2 -> 8 // blends among many capitalized words & appears rarely
                    freq >= 3 -> -10
                    else -> 0
                }
            } else {
                0
            }

            // Prefer words that have rich offline clues when hard clue kinds are in the mix
            val needsLexiconClue = levelSpec.allowedClueKinds.any {
                it in setOf(WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.RHYME)
            }
            val hasOfflineClue = OfflineLexicon.entryFor(norm) != null ||
                (WordClueKind.RHYME in levelSpec.allowedClueKinds && OfflineLexicon.findOfflineRhyme(norm) != null)
            val lexiconBonus = when {
                !needsLexiconClue || isProperNoun || !hasOfflineClue -> 0
                isWordSwarmMode && deterministicSeed != null -> 4
                else -> 14
            }

            val handcraftedBonus = if (isHandcrafted) 40 else 0
            val strictLengthPriority = if (norm in fallbackRelaxedNorms) -8 else 8

            val totalScore = lengthScore + frequencyScore + rarityScore + decoyScore +
                properNounScore + lexiconBonus + handcraftedBonus + strictLengthPriority
            val root = canonicalRoot(norm)
            val candidate = CandidateInfo(
                normalized = norm,
                displayWord = firstDisplayByNorm[norm] ?: norm,
                rootKey = root,
                score = totalScore,
                isProperNoun = isProperNoun,
                positions = positions,
                sentenceIndices = sentenceIndicesByNorm[norm]?.toSet() ?: emptySet()
            )

            val existing = bestPerRoot[root]
            if (existing == null || candidate.score > existing.score) {
                bestPerRoot[root] = candidate
            }
        }

        val baseSalt = (wordTokens.size * 1315423911) xor (wordTokens.firstOrNull()?.normalizedWord?.hashCode() ?: 0)
        val tieSalt = if (deterministicSeed != null) {
            baseSalt xor deterministicSeed.toInt() xor (deterministicSeed ushr 32).toInt()
        } else {
            baseSalt
        }
        val candidates = bestPerRoot.values.sortedWith(
            compareByDescending<CandidateInfo> { it.score }
                .thenBy { nonAlphabeticalTieKey(it.normalized, tieSalt) }
        )
        val totalWordPositions = wordTokens.size.coerceAtLeast(1)
        val safeAttempt = attemptIndex.coerceAtLeast(0)

        val picked = pickCandidatesByAttemptPnC(
            candidates = candidates,
            targetCount = targetCount,
            totalWordPositions = totalWordPositions,
            attemptIndex = safeAttempt,
            tieSalt = tieSalt
        )

        // Guarantee top target pills do NOT mirror passage reading order
        val orderRng = deterministicSeed?.let { kotlin.random.Random(it) } ?: kotlin.random.Random
        val displayOrdered = scrambleTargetDisplayOrder(picked, orderRng)
        val allowedKinds = when {
            isLoremMode -> {
                val filtered = levelSpec.allowedClueKinds.filter {
                    it == WordClueKind.DIRECT || it == WordClueKind.BLANKS || it == WordClueKind.CONTEXT
                }
                filtered.ifEmpty { listOf(WordClueKind.DIRECT) }
            }
            isWordSwarmMode -> {
                val filtered = levelSpec.allowedClueKinds.map { kind ->
                    if (kind == WordClueKind.CONTEXT) WordClueKind.DEFINITION else kind
                }.distinct()
                filtered.ifEmpty { listOf(WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.JUMBLED) }
            }
            else -> levelSpec.allowedClueKinds.ifEmpty { listOf(WordClueKind.DIRECT) }
        }

        val allSemanticHardKinds = listOf(
            WordClueKind.SYNONYM,
            WordClueKind.ANTONYM,
            WordClueKind.DEFINITION,
            WordClueKind.RHYME
        )
        val isHighDifficulty = !isLoremMode && profile.difficultyScore >= 50
        val isShortOrTightPool = !isLoremMode && (
            candidates.size < targetCount * 2 || bestPerRoot.size <= targetCount + 2
        )
        val allowClueEscalation = isHighDifficulty && allowedKinds != listOf(WordClueKind.DIRECT)

        return displayOrdered.mapIndexed { idx, cand ->
            val needsClueEscalation = allowClueEscalation &&
                (cand.normalized in fallbackRelaxedNorms || isShortOrTightPool)

            val candidateAllowedKinds = if (needsClueEscalation) {
                val hardPool = (allowedKinds.filter { it != WordClueKind.DIRECT } +
                    allSemanticHardKinds.filter {
                        OfflineLexicon.supportsClueKindOffline(cand.normalized, it)
                    } +
                    listOf(WordClueKind.CONTEXT, WordClueKind.JUMBLED, WordClueKind.BLANKS))
                    .distinct()
                hardPool.ifEmpty { allowedKinds }
            } else {
                allowedKinds
            }

            val rawKind = candidateAllowedKinds[(idx + safeAttempt) % candidateAllowedKinds.size]
            // Smart Proper Noun clue routing: never assign SYNONYM/ANTONYM/RHYME to Proper Nouns
            val assignedKind = if (isLoremMode) {
                rawKind
            } else if (cand.isProperNoun) {
                val safeForProper = candidateAllowedKinds.filter { kind ->
                    kind in setOf(WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.JUMBLED, WordClueKind.CONTEXT) ||
                        (kind == WordClueKind.DEFINITION && handcraftedClues.containsKey(cand.normalized))
                }
                when {
                    rawKind in safeForProper -> rawKind
                    safeForProper.isNotEmpty() -> safeForProper[(idx + safeAttempt) % safeForProper.size]
                    else -> if ((idx + safeAttempt) % 2 == 0) WordClueKind.BLANKS else WordClueKind.JUMBLED
                }
            } else if (
                rawKind in allSemanticHardKinds &&
                !handcraftedClues.containsKey(cand.normalized) &&
                !OfflineLexicon.supportsClueKindOffline(cand.normalized, rawKind)
            ) {
                // If an offline lexicon match exists for another semantic clue on this word, prefer that over falling back immediately
                val semanticSearchOrder = if (needsClueEscalation) allSemanticHardKinds else allowedKinds.filter { it in allSemanticHardKinds }
                val altSemantic = semanticSearchOrder
                    .filter { OfflineLexicon.supportsClueKindOffline(cand.normalized, it) }
                    .let { matches ->
                        if (matches.isEmpty()) null else matches[(idx + safeAttempt) % matches.size]
                    }
                altSemantic ?: if (needsClueEscalation) {
                    if ((idx + safeAttempt) % 2 == 0) WordClueKind.CONTEXT else WordClueKind.JUMBLED
                } else {
                    rawKind
                }
            } else {
                rawKind
            }

            val effectiveRevealRatio = if (needsClueEscalation) {
                minOf(profile.blankRevealRatio, 0.15f)
            } else {
                profile.blankRevealRatio
            }
            val effectiveContextRadius = if (needsClueEscalation) 1 else profile.contextWindowRadius
            val effectiveShowLength = if (needsClueEscalation) false else profile.showContextLength

            val blanked = if (isLoremMode) {
                buildUniqueBlankedWord(
                    word = cand.displayWord,
                    revealRatio = effectiveRevealRatio,
                    sameLengthNorms = allWordsByLength[cand.normalized.length].orEmpty()
                )
            } else {
                buildBlankedWord(cand.displayWord, effectiveRevealRatio)
            }
            val jumbled = scrambleWord(
                word = cand.displayWord,
                random = deterministicSeed?.let { kotlin.random.Random(it xor (idx.toLong() * 0x517CC1B727220A95L)) }
                    ?: kotlin.random.Random
            )
            val fallbackClue = handcraftedClues[cand.normalized]
                ?: buildUniqueContextClue(
                    sentences = sentences,
                    normalizedTarget = cand.normalized,
                    displayWord = cand.displayWord,
                    windowRadius = effectiveContextRadius,
                    showLength = effectiveShowLength
                )

            val offlineResolved = OfflineLexicon.resolveOfflineClue(cand.normalized, assignedKind)
            val initialKind: WordClueKind
            val initialDisplay: String
            when (assignedKind) {
                WordClueKind.DIRECT -> {
                    initialKind = WordClueKind.DIRECT
                    initialDisplay = cand.displayWord.replaceFirstChar { it.uppercaseChar() }
                }
                WordClueKind.BLANKS -> {
                    initialKind = WordClueKind.BLANKS
                    initialDisplay = blanked
                }
                WordClueKind.JUMBLED -> {
                    initialKind = WordClueKind.JUMBLED
                    initialDisplay = jumbled
                }
                WordClueKind.CONTEXT -> {
                    initialKind = WordClueKind.CONTEXT
                    initialDisplay = fallbackClue
                }
                WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.RHYME -> {
                    if (handcraftedClues.containsKey(cand.normalized)) {
                        initialKind = WordClueKind.DEFINITION
                        initialDisplay = handcraftedClues[cand.normalized].orEmpty()
                    } else if (offlineResolved != null) {
                        initialKind = offlineResolved.first
                        initialDisplay = offlineResolved.second
                    } else {
                        initialKind = assignedKind
                        initialDisplay = blanked
                    }
                }
            }

            TargetWord(
                id = "target_${idx}_${cand.normalized}",
                word = cand.displayWord.replaceFirstChar { it.uppercaseChar() },
                normalizedWord = cand.normalized,
                blankedDisplay = blanked,
                jumbledDisplay = jumbled,
                contextClue = fallbackClue,
                clueKind = initialKind,
                clueDisplay = initialDisplay,
                sentenceIndices = cand.sentenceIndices
            )
        }
    }

    /**
     * Deterministically selects [targetCount] candidates for [attemptIndex] using Permutations & Combinations:
     * - Distributes all M eligible curve-ranked candidates across [targetCount] passage-zone buckets.
     * - Within each full cycle of B = M / K attempts, guarantees zero word repeats while exhausting all M candidates.
     * - On subsequent cycles (attempt >= B), advances a coprime P&C stride and per-zone shift so word subsets never repeat.
     */
    private fun pickCandidatesByAttemptPnC(
        candidates: List<CandidateInfo>,
        targetCount: Int,
        totalWordPositions: Int,
        attemptIndex: Int,
        tieSalt: Int = 0
    ): List<CandidateInfo> {
        if (candidates.isEmpty() || targetCount <= 0) return emptyList()
        if (candidates.size <= targetCount) return candidates

        val k = targetCount
        val m = candidates.size
        val batchesPerCycle = (m / k).coerceAtLeast(1)

        // Partition candidates by their primary passage zone while preserving curve-score order inside each zone
        val zoneBuckets = Array(k) { mutableListOf<CandidateInfo>() }
        for (cand in candidates) {
            val firstPos = cand.positions.minOrNull() ?: 0
            val zone = ((firstPos.toLong() * k.toLong()) / totalWordPositions.toLong()).toInt().coerceIn(0, k - 1)
            zoneBuckets[zone].add(cand)
        }

        // Rebalance from overfull zones into underfull zones so every bucket holds at least batchesPerCycle items
        for (deficitZone in 0 until k) {
            val zoneCenter = ((deficitZone + 0.5) * totalWordPositions.toDouble()) / k.toDouble()
            while (zoneBuckets[deficitZone].size < batchesPerCycle) {
                val donorZone = (0 until k)
                    .filter { it != deficitZone && zoneBuckets[it].size > batchesPerCycle }
                    .maxByOrNull { zoneBuckets[it].size }
                    ?: break
                val donorList = zoneBuckets[donorZone]
                // Prefer moving a candidate from donor's lower half that appears closest to deficitZone
                val searchStart = (donorList.size / 2).coerceAtMost(donorList.lastIndex)
                var bestIdx = donorList.lastIndex
                var bestDist = Double.MAX_VALUE
                for (i in searchStart until donorList.size) {
                    val dist = donorList[i].positions.minOfOrNull { kotlin.math.abs(it - zoneCenter) } ?: Double.MAX_VALUE
                    if (dist < bestDist) {
                        bestDist = dist
                        bestIdx = i
                    }
                }
                zoneBuckets[deficitZone].add(donorList.removeAt(bestIdx))
            }
        }

        for (z in 0 until k) {
            zoneBuckets[z].sortWith(
                compareByDescending<CandidateInfo> { it.score }
                    .thenBy { nonAlphabeticalTieKey(it.normalized, tieSalt xor (z * 2654435761L).toInt()) }
            )
        }

        val cycle = attemptIndex / batchesPerCycle
        val slice = attemptIndex % batchesPerCycle
        val picked = mutableListOf<CandidateInfo>()
        val pickedNorms = mutableSetOf<String>()

        for (z in 0 until k) {
            val bucket = zoneBuckets[z]
            if (bucket.isEmpty()) continue
            val n = bucket.size
            val stride = if (cycle == 0 || n <= 1) 1 else nextCoprimeStride(cycle, n)
            val shift = if (cycle == 0 || n <= 1) {
                0
            } else {
                ((cycle.toLong() * (z + 1).toLong() + (cycle / n).toLong() * (z.toLong() * z + 1L)) % n).toInt()
            }
            val startIdx = (((slice.toLong() * stride.toLong()) + shift.toLong()) % n).toInt()

            var chosen: CandidateInfo? = null
            for (probe in 0 until n) {
                val cand = bucket[(startIdx + probe) % n]
                if (cand.normalized !in pickedNorms) {
                    chosen = cand
                    break
                }
            }
            if (chosen != null) {
                picked.add(chosen)
                pickedNorms.add(chosen.normalized)
            }
        }

        if (picked.size < targetCount) {
            for (cand in candidates) {
                if (picked.size >= targetCount) break
                if (cand.normalized !in pickedNorms) {
                    picked.add(cand)
                    pickedNorms.add(cand.normalized)
                }
            }
        }
        return picked
    }

    private fun nextCoprimeStride(cycle: Int, modulus: Int): Int {
        if (modulus <= 2) return 1
        var candidate = (1 + (cycle % 7) * 2) % modulus
        if (candidate <= 1) candidate = 2
        while (candidate < modulus) {
            if (gcd(candidate, modulus) == 1) return candidate
            candidate++
        }
        return 1
    }

    private fun nonAlphabeticalTieKey(word: String, salt: Int): Int {
        var h = word.hashCode() xor salt
        h = h xor (h ushr 16)
        h *= -0x7a143595
        h = h xor (h ushr 13)
        h *= -0x3d4d51cb
        h = h xor (h ushr 16)
        return h
    }

    private fun gcd(a: Int, b: Int): Int {
        var x = kotlin.math.abs(a)
        var y = kotlin.math.abs(b)
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return x.coerceAtLeast(1)
    }

    private fun scrambleTargetDisplayOrder(
        picked: List<CandidateInfo>,
        random: kotlin.random.Random = kotlin.random.Random
    ): List<CandidateInfo> {
        if (picked.size <= 1) return picked
        val asc = picked.sortedBy { it.positions.minOrNull() ?: 0 }
        if (asc.size == 2) return listOf(asc[1], asc[0])

        val minInversions = (asc.size / 2).coerceAtLeast(1)
        repeat(60) {
            val candidate = asc.shuffled(random)
            val posList = candidate.map { it.positions.minOrNull() ?: 0 }
            val firstMoved = posList.first() != (asc.first().positions.minOrNull() ?: 0)
            val lastMoved = posList.last() != (asc.last().positions.minOrNull() ?: 0)
            val hasThreeAsc = posList.windowed(3).any { (a, b, c) -> a < b && b < c }
            val inversions = posList.zipWithNext().count { (a, b) -> a > b }
            if (firstMoved && lastMoved && !hasThreeAsc && inversions >= minInversions) {
                return candidate
            }
        }

        // Deterministic zigzag fallback (interleave high & low positions so never sequential)
        val result = mutableListOf<CandidateInfo>()
        var left = 0
        var right = asc.lastIndex
        while (left <= right) {
            result.add(asc[right])
            if (left < right) result.add(asc[left])
            left++
            right--
        }
        return result
    }

    /**
     * Groups morphological siblings (e.g., observe / observed / observation) into one root key
     * so we pick the single best representative rather than dropping both or duplicating both.
     */
    fun canonicalRoot(word: String): String {
        var stem = word.lowercase(Locale.ROOT)
        val suffixes = listOf(
            "ations", "ation", "ments", "ment", "ness", "ingly", "ities", "ity",
            "ables", "ible", "able", "ings", "ing", "edly", "ers", "ors", "ies",
            "ous", "ive", "ally", "ed", "es", "ly", "er", "or", "al", "s"
        )
        for (suffix in suffixes) {
            if (stem.length - suffix.length >= 4 && stem.endsWith(suffix)) {
                stem = stem.dropLast(suffix.length)
                break
            }
        }
        return stem.take(6)
    }

    fun scrambleWord(
        word: String,
        random: kotlin.random.Random = kotlin.random.Random
    ): String {
        val chars = word.uppercase(Locale.ROOT).toCharArray()
        if (chars.size <= 2 || chars.toSet().size <= 1) return chars.joinToString(" ")
        val original = String(chars)
        val list = chars.toMutableList()
        var attempts = 0
        do {
            list.shuffle(random)
            attempts++
        } while (list.joinToString("") == original && attempts < 10)
        if (list.joinToString("") == original) {
            val first = list.removeAt(0)
            list.add(first)
            if (list.joinToString("") == original && list.size >= 2) {
                val temp = list[0]
                list[0] = list[list.lastIndex]
                list[list.lastIndex] = temp
            }
        }
        return list.joinToString(" ")
    }

    /**
     * Builds progressive blank clues:
     * - Always reveals the first letter.
     * - Protects suffixes (-fully, -ingly, -ation, etc.) and trailing letters from giving away endings.
     * - Scales revealed count down by difficulty reveal ratio (from ~48% on easy to 1st-letter-only on brutal).
     */
    fun buildBlankedWord(word: String, revealRatio: Float = 0.35f): String {
        val upper = word.uppercase(Locale.ROOT)
        val len = upper.length
        if (len <= 2) return upper
        if (len == 3) {
            return if (revealRatio > 0.45f) {
                "${upper[0]} _ ${upper[2]}"
            } else {
                "${upper[0]} _ _"
            }
        }

        val lower = word.lowercase(Locale.ROOT)
        val matchedSuffixLen = suffixShields.firstOrNull { lower.endsWith(it) && len - it.length >= 3 }?.length ?: 0
        val protectedTailStart = when {
            matchedSuffixLen > 0 -> (len - matchedSuffixLen).coerceAtLeast(2)
            revealRatio <= 0.38f -> ((len * 2) / 3).coerceAtLeast(2)
            else -> len - 1
        }

        val targetVisible = when {
            revealRatio <= 0.15f -> 1 // Only starting letter
            revealRatio <= 0.25f -> if (len >= 9) 2 else 1
            else -> (len * revealRatio).toInt().coerceIn(2, (len / 2).coerceAtLeast(2))
        }

        val revealed = mutableSetOf(0)
        if (targetVisible > 1) {
            val interiorCandidates = (1 until protectedTailStart).toList()
            val needed = (targetVisible - 1).coerceAtMost(interiorCandidates.size)
            if (needed > 0 && interiorCandidates.isNotEmpty()) {
                val step = interiorCandidates.size.toFloat() / needed.toFloat()
                for (k in 0 until needed) {
                    val idx = interiorCandidates[(k * step + step * 0.45f).toInt().coerceIn(0, interiorCandidates.lastIndex)]
                    revealed.add(idx)
                }
            }
            if (revealRatio >= 0.46f && matchedSuffixLen == 0 && revealed.size < targetVisible && len >= 6) {
                // Only on the easiest tier allow one penultimate/tail anchor if not a protected suffix
                revealed.add(len - 2)
            }
        }

        return upper.mapIndexed { index, c ->
            if (index in revealed) c.toString() else "_"
        }.joinToString(" ")
    }

    /**
     * Disambiguates [buildBlankedWord] for P&C passages so no other word of the same length
     * matches the exact revealed character positions.
     */
    fun buildUniqueBlankedWord(
        word: String,
        revealRatio: Float,
        sameLengthNorms: List<String>
    ): String {
        val initial = buildBlankedWord(word, revealRatio)
        val norm = word.lowercase(Locale.ROOT)
        if (sameLengthNorms.size <= 1) return initial

        val slots = initial.split(' ').toMutableList()
        if (slots.size != norm.length) return initial

        val revealed = mutableSetOf<Int>()
        slots.forEachIndexed { idx, token ->
            if (token != "_") revealed.add(idx)
        }

        fun collidingWords(): List<String> = sameLengthNorms.filter { other ->
            other != norm &&
                other.length == norm.length &&
                revealed.all { pos -> other[pos] == norm[pos] }
        }

        var collisions = collidingWords()
        while (collisions.isNotEmpty() && revealed.size < norm.length) {
            val hiddenPositions = (0 until norm.length).filter { it !in revealed }
            val bestPos = hiddenPositions.maxByOrNull { pos ->
                collisions.count { other -> other[pos] != norm[pos] }
            } ?: break
            revealed.add(bestPos)
            slots[bestPos] = norm[bestPos].uppercaseChar().toString()
            collisions = collidingWords()
        }

        return slots.joinToString(" ")
    }

    private fun buildUniqueContextClue(
        sentences: List<SentenceChunk>,
        normalizedTarget: String,
        displayWord: String,
        windowRadius: Int = 3,
        showLength: Boolean = true
    ): String {
        val sentence = sentences.firstOrNull { chunk ->
            chunk.tokens.any { it.isWord && it.normalizedWord == normalizedTarget }
        } ?: return "${displayWord.length} letters"

        val wordTokens = sentence.tokens.filter { !it.text.isBlank() }
        val targetPos = wordTokens.indexOfFirst { it.isWord && it.normalizedWord == normalizedTarget }
        if (targetPos == -1) return "${displayWord.length} letters"

        var radius = windowRadius.coerceIn(1, 4)
        while (radius < 4) {
            val leftAnchor = if (targetPos - 1 >= 0) wordTokens[targetPos - 1].normalizedWord else ""
            val rightAnchor = if (targetPos + 1 < wordTokens.size) wordTokens[targetPos + 1].normalizedWord else ""
            if (radius >= 2 || (leftAnchor.isNotEmpty() && rightAnchor.isNotEmpty())) {
                val matchCount = sentences.sumOf { s ->
                    val sToks = s.tokens.filter { !it.text.isBlank() }
                    sToks.indices.count { i ->
                        sToks[i].isWord &&
                            (if (leftAnchor.isEmpty()) i == 0 else i > 0 && sToks[i - 1].normalizedWord == leftAnchor) &&
                            (if (rightAnchor.isEmpty()) i == sToks.lastIndex else i < sToks.lastIndex && sToks[i + 1].normalizedWord == rightAnchor)
                    }
                }
                if (matchCount <= 1) break
            }
            radius++
        }

        return buildContextClue(
            sentences = sentences,
            normalizedTarget = normalizedTarget,
            displayWord = displayWord,
            windowRadius = radius,
            showLength = showLength
        )
    }

    private fun buildContextClue(
        sentences: List<SentenceChunk>,
        normalizedTarget: String,
        displayWord: String,
        windowRadius: Int = 3,
        showLength: Boolean = true
    ): String {
        val sentence = sentences.firstOrNull { chunk ->
            chunk.tokens.any { it.isWord && it.normalizedWord == normalizedTarget }
        } ?: return "${displayWord.length} letters"

        val wordTokens = sentence.tokens.filter { !it.text.isBlank() }
        val targetPos = wordTokens.indexOfFirst { it.isWord && it.normalizedWord == normalizedTarget }
        if (targetPos == -1) return "${displayWord.length} letters"

        val radius = windowRadius.coerceIn(1, 4)
        val start = (targetPos - radius).coerceAtLeast(0)
        val end = (targetPos + radius).coerceAtMost(wordTokens.lastIndex)
        val snippet = (start..end).joinToString(" ") { idx ->
            val t = wordTokens[idx]
            if (idx == targetPos) "_____" else t.text
        }.replace(Regex("""\s+([,.;:!?])"""), "$1")

        return if (showLength) {
            "(${displayWord.length}) \"...$snippet...\""
        } else {
            "\"...$snippet...\""
        }
    }

    fun normalizeWord(raw: String): String {
        val withoutPossessive = raw.lowercase(Locale.ROOT)
            .replace(Regex("""['’]s$"""), "")
            .replace(Regex("""['’]$"""), "")
        return withoutPossessive.filter { it.isLetter() }
    }

    fun matchesTarget(targetNorm: String, tappedNorm: String): Boolean {
        if (targetNorm.isEmpty() || tappedNorm.isEmpty()) return false
        if (targetNorm == tappedNorm) return true
        if (targetNorm.length >= 6 && tappedNorm.length >= 6) {
            if (foldDiphthongs(targetNorm) == foldDiphthongs(tappedNorm)) return true
        }
        return false
    }

    private fun foldDiphthongs(word: String): String {
        return word.replace("ae", "e").replace("oe", "e")
    }
}
