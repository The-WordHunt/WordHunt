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

    private val weakAdverbSuffixes = listOf("ingly", "edly", "fully", "lessly", "ously", "ally")
    private val tokenSplitRegex = Regex("""([A-Za-z]+(?:['’][A-Za-z]+)*|\d+|[^\sA-Za-z\d]+|\s+)""")

    fun buildSession(
        document: PassageDocument,
        levelSpec: LevelSpec,
        isJourneyMode: Boolean,
        gameMode: com.example.domain.model.GameMode = if (isJourneyMode) com.example.domain.model.GameMode.LEVELS else com.example.domain.model.GameMode.HUNT
    ): PuzzleSession {
        val cappedBody = TextCleaner.cleanCustomText(document.cleanedBody, maxWords = levelSpec.maxPassageWords)
        val scopedDoc = document.copy(
            cleanedBody = cappedBody,
            wordCount = TextCleaner.countWords(cappedBody)
        )
        val sentences = tokenizePassage(cappedBody)
        val targets = selectBrilliantStratifiedTargets(
            sentences = sentences,
            levelSpec = levelSpec,
            theme = scopedDoc.theme,
            handcraftedClues = scopedDoc.handcraftedClues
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
        val positions: List<Int>,
        val sentenceIndices: Set<Int>
    )

    private fun selectBrilliantStratifiedTargets(
        sentences: List<SentenceChunk>,
        levelSpec: LevelSpec,
        theme: PassageTheme,
        handcraftedClues: Map<String, String>
    ): List<TargetWord> {
        val wordTokens = sentences.flatMap { it.tokens }.filter { it.isWord }
        if (wordTokens.isEmpty()) return emptyList()

        val positionsByNorm = mutableMapOf<String, MutableList<Int>>()
        val firstDisplayByNorm = mutableMapOf<String, String>()
        val sentenceIndicesByNorm = mutableMapOf<String, MutableSet<Int>>()
        val capitalizedCountByNorm = mutableMapOf<String, Int>()
        val totalCountByNorm = mutableMapOf<String, Int>()
        val isLoremMode = theme == PassageTheme.GIBBERISH

        wordTokens.forEachIndexed { wordPos, token ->
            val norm = token.normalizedWord
            if (isLoremMode) {
                if (norm !in handcraftedClues.keys) return@forEachIndexed
            } else {
                if (norm.length < levelSpec.minWordLength || norm.length > 15) return@forEachIndexed
                if (norm in stopWords) return@forEachIndexed
                if (token.text.contains('\'') || token.text.contains('’')) return@forEachIndexed
            }

            positionsByNorm.getOrPut(norm) { mutableListOf() }.add(wordPos)
            firstDisplayByNorm.putIfAbsent(norm, token.text.lowercase(Locale.ROOT))
            sentenceIndicesByNorm.getOrPut(norm) { mutableSetOf() }.add(token.sentenceIndex)
            totalCountByNorm[norm] = (totalCountByNorm[norm] ?: 0) + 1
            if (token.text.firstOrNull()?.isUpperCase() == true) {
                capitalizedCountByNorm[norm] = (capitalizedCountByNorm[norm] ?: 0) + 1
            }
        }

        // Build candidate scores & root groups (if observe & observation both exist, pick the single best one)
        val bestPerRoot = mutableMapOf<String, CandidateInfo>()
        for (norm in positionsByNorm.keys) {
            val positions = positionsByNorm[norm].orEmpty()
            val freq = totalCountByNorm[norm] ?: 1
            val capCount = capitalizedCountByNorm[norm] ?: 0
            val isHandcrafted = handcraftedClues.containsKey(norm)

            // Brilliancy scoring: favor rich 6-11 letter words, unique/rare occurrences, non-proper nouns, non-filler adverbs
            val lengthScore = when (norm.length) {
                in 6..10 -> 20
                5 -> 13
                in 11..12 -> 15
                else -> 8
            }
            val uniquenessScore = when (freq) {
                1 -> 18
                2 -> 12
                3 -> 5
                else -> -8
            }
            val properNounPenalty = if (capCount == freq && !isHandcrafted) -14 else 0
            val adverbPenalty = if (weakAdverbSuffixes.any { norm.endsWith(it) }) -8 else 0
            val handcraftedBonus = if (isHandcrafted) 40 else 0

            val totalScore = lengthScore + uniquenessScore + properNounPenalty + adverbPenalty + handcraftedBonus
            val root = canonicalRoot(norm)
            val candidate = CandidateInfo(
                normalized = norm,
                displayWord = firstDisplayByNorm[norm] ?: norm,
                rootKey = root,
                score = totalScore,
                positions = positions,
                sentenceIndices = sentenceIndicesByNorm[norm]?.toSet() ?: emptySet()
            )

            val existing = bestPerRoot[root]
            if (existing == null || candidate.score > existing.score) {
                bestPerRoot[root] = candidate
            }
        }

        val candidates = bestPerRoot.values.sortedByDescending { it.score }
        val targetCount = levelSpec.targetWordCount
        val totalWordPositions = wordTokens.size.coerceAtLeast(1)
        val minSpacing = (totalWordPositions / (targetCount * 3)).coerceIn(8, 22)

        val picked = mutableListOf<CandidateInfo>()
        val pickedPositions = mutableListOf<Int>()

        // Pass 1: Stratified zone sampling (split passage into N equal zones from start to end)
        for (zoneIdx in 0 until targetCount) {
            val zoneStart = (zoneIdx * totalWordPositions) / targetCount
            val zoneEnd = ((zoneIdx + 1) * totalWordPositions) / targetCount

            val bestInZone = candidates
                .filter { cand ->
                    cand !in picked &&
                        cand.positions.any { pos ->
                            pos in zoneStart..zoneEnd &&
                                pickedPositions.all { kotlin.math.abs(it - pos) >= minSpacing }
                        }
                }
                .maxByOrNull { it.score }

            if (bestInZone != null) {
                val chosenPos = bestInZone.positions.first { it in zoneStart..zoneEnd }
                picked.add(bestInZone)
                pickedPositions.add(chosenPos)
            }
        }

        // Pass 2: Fill remaining slots preferring candidates farthest from already-picked positions
        if (picked.size < targetCount) {
            val remainingPool = candidates.filter { it !in picked }
            for (cand in remainingPool) {
                if (picked.size >= targetCount) break
                val bestPos = cand.positions.maxByOrNull { pos ->
                    if (pickedPositions.isEmpty()) pos else pickedPositions.minOf { kotlin.math.abs(it - pos) }
                } ?: continue
                val distanceOk = pickedPositions.all { kotlin.math.abs(it - bestPos) >= (minSpacing / 2).coerceAtLeast(4) }
                if (distanceOk || remainingPool.size <= targetCount) {
                    picked.add(cand)
                    pickedPositions.add(bestPos)
                }
            }
        }

        // Guarantee top target pills do NOT mirror passage reading order
        val displayOrdered = scrambleTargetDisplayOrder(picked)
        val allowedKinds = if (isLoremMode) {
            listOf(WordClueKind.JUMBLED)
        } else {
            levelSpec.allowedClueKinds.ifEmpty { listOf(WordClueKind.DIRECT) }
        }

        return displayOrdered.mapIndexed { idx, cand ->
            val assignedKind = allowedKinds[idx % allowedKinds.size]
            val blanked = buildBlankedWord(cand.displayWord)
            val jumbled = scrambleWord(cand.displayWord)
            val fallbackClue = handcraftedClues[cand.normalized]
                ?: buildContextClue(sentences, cand.normalized, cand.displayWord)
            val initialDisplay = when (assignedKind) {
                WordClueKind.DIRECT -> cand.displayWord.replaceFirstChar { it.uppercaseChar() }
                WordClueKind.BLANKS -> blanked
                WordClueKind.JUMBLED -> jumbled
                WordClueKind.CONTEXT -> fallbackClue
                else -> cand.displayWord.replaceFirstChar { it.uppercaseChar() }
            }

            TargetWord(
                id = "target_${idx}_${cand.normalized}",
                word = cand.displayWord.replaceFirstChar { it.uppercaseChar() },
                normalizedWord = cand.normalized,
                blankedDisplay = blanked,
                jumbledDisplay = jumbled,
                contextClue = fallbackClue,
                clueKind = assignedKind,
                clueDisplay = initialDisplay,
                sentenceIndices = cand.sentenceIndices
            )
        }
    }

    private fun scrambleTargetDisplayOrder(picked: List<CandidateInfo>): List<CandidateInfo> {
        if (picked.size <= 1) return picked
        val asc = picked.sortedBy { it.positions.minOrNull() ?: 0 }
        if (asc.size == 2) return listOf(asc[1], asc[0])

        val minInversions = (asc.size / 2).coerceAtLeast(1)
        repeat(60) {
            val candidate = asc.shuffled()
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

    fun scrambleWord(word: String): String {
        val chars = word.uppercase(Locale.ROOT).toCharArray()
        if (chars.size <= 3) return chars.joinToString(" ")
        val original = String(chars)
        val list = chars.toMutableList()
        var attempts = 0
        do {
            list.shuffle()
            attempts++
        } while (list.joinToString("") == original && attempts < 8)
        if (list.joinToString("") == original) {
            val temp = list[0]
            list[0] = list[list.lastIndex]
            list[list.lastIndex] = temp
        }
        return list.joinToString(" ")
    }

    private fun buildBlankedWord(word: String): String {
        val upper = word.uppercase(Locale.ROOT)
        if (upper.length <= 4) return upper
        return upper.mapIndexed { index, c ->
            when {
                index == 0 -> c.toString()
                index == upper.lastIndex -> c.toString()
                index % 2 == 1 -> "_"
                upper.length >= 8 && index == upper.length / 2 -> "_"
                else -> c.toString()
            }
        }.joinToString(" ")
    }

    private fun buildContextClue(
        sentences: List<SentenceChunk>,
        normalizedTarget: String,
        displayWord: String
    ): String {
        val sentence = sentences.firstOrNull { chunk ->
            chunk.tokens.any { it.isWord && it.normalizedWord == normalizedTarget }
        } ?: return "${displayWord.length} letters"

        val wordTokens = sentence.tokens.filter { !it.text.isBlank() }
        val targetPos = wordTokens.indexOfFirst { it.isWord && it.normalizedWord == normalizedTarget }
        if (targetPos == -1) return "${displayWord.length} letters"

        val start = (targetPos - 3).coerceAtLeast(0)
        val end = (targetPos + 3).coerceAtMost(wordTokens.lastIndex)
        val snippet = (start..end).joinToString(" ") { idx ->
            val t = wordTokens[idx]
            if (idx == targetPos) "_____" else t.text
        }.replace(Regex("""\s+([,.;:!?])"""), "$1")

        return "(${displayWord.length}) \"...$snippet...\""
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
