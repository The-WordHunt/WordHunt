package com.example.domain.engine

import com.example.domain.model.Difficulty
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageToken
import com.example.domain.model.PuzzleSession
import com.example.domain.model.SentenceChunk
import com.example.domain.model.ShrinkLevel
import com.example.domain.model.TargetDisplayMode
import com.example.domain.model.TargetWord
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

    private val tokenSplitRegex = Regex("""([A-Za-z]+(?:['’-][A-Za-z]+)*|\d+|[^\sA-Za-z\d]+|\s+)""")

    fun buildSession(
        document: PassageDocument,
        difficulty: Difficulty,
        displayMode: TargetDisplayMode
    ): PuzzleSession {
        val sentences = tokenizePassage(document.cleanedBody)
        val targets = selectTargetWords(
            sentences = sentences,
            difficulty = difficulty,
            handcraftedClues = document.handcraftedClues
        )
        val totalWords = sentences.sumOf { it.wordCount }
        return PuzzleSession(
            document = document,
            allSentences = sentences,
            visibleSentences = sentences,
            targetWords = targets,
            shrinkLevel = ShrinkLevel.FULL,
            difficulty = difficulty,
            displayMode = displayMode,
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
                    // Include trailing closing quote if present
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

    private fun selectTargetWords(
        sentences: List<SentenceChunk>,
        difficulty: Difficulty,
        handcraftedClues: Map<String, String>
    ): List<TargetWord> {
        val allWordTokens = sentences.flatMap { it.tokens }.filter { it.isWord }
        val frequencyByNorm = mutableMapOf<String, Int>()
        val firstDisplayByNorm = mutableMapOf<String, String>()
        val sentenceIndicesByNorm = mutableMapOf<String, MutableSet<Int>>()

        for (token in allWordTokens) {
            val norm = token.normalizedWord
            if (norm.length < difficulty.minWordLength || norm.length > 16) continue
            if (norm in stopWords) continue
            if (token.text.contains('\'') || token.text.contains('’')) continue
            // Skip capitalized proper nouns mid-sentence when easier options exist, unless handcrafted
            frequencyByNorm[norm] = (frequencyByNorm[norm] ?: 0) + 1
            firstDisplayByNorm.putIfAbsent(norm, token.text.lowercase(Locale.ROOT))
            sentenceIndicesByNorm.getOrPut(norm) { mutableSetOf() }.add(token.sentenceIndex)
        }

        // Prioritize handcrafted clues if available, then score candidates for rich vocabulary & spread
        val rankedCandidates = frequencyByNorm.keys.sortedWith(
            compareByDescending<String> { norm ->
                val isHandcrafted = handcraftedClues.containsKey(norm)
                val freq = frequencyByNorm[norm] ?: 1
                val lenScore = norm.length.coerceIn(5, 11)
                val spreadBonus = if (freq in 1..2) 12 else 4
                val handcraftedBonus = if (isHandcrafted) 50 else 0
                handcraftedBonus + lenScore * 2 + spreadBonus
            }
        )

        val picked = mutableListOf<String>()
        val usedStems = mutableSetOf<String>()
        val usedSentenceBuckets = mutableMapOf<Int, Int>()

        for (candidate in rankedCandidates) {
            if (picked.size >= difficulty.targetCount) break
            val stem = candidate.take(5)
            if (stem in usedStems && rankedCandidates.size > difficulty.targetCount * 2) continue

            val sIndices = sentenceIndicesByNorm[candidate].orEmpty()
            val primarySentence = sIndices.firstOrNull() ?: 0
            val countInSentence = usedSentenceBuckets[primarySentence] ?: 0
            // Spread targets across sentences so Shrink has meaningful filler vs essential sentences
            if (countInSentence >= 2 && sentences.size >= 5) continue

            picked.add(candidate)
            usedStems.add(stem)
            usedSentenceBuckets[primarySentence] = countInSentence + 1
        }

        // Second pass if we still need more words
        if (picked.size < difficulty.targetCount) {
            for (candidate in rankedCandidates) {
                if (picked.size >= difficulty.targetCount) break
                if (candidate !in picked) picked.add(candidate)
            }
        }

        return picked.mapIndexed { idx, norm ->
            val displayWord = firstDisplayByNorm[norm] ?: norm
            val sIndices = sentenceIndicesByNorm[norm]?.toSet() ?: emptySet()
            val clue = handcraftedClues[norm] ?: buildContextClue(sentences, norm, displayWord)
            TargetWord(
                id = "target_${idx}_$norm",
                word = displayWord.replaceFirstChar { it.uppercaseChar() },
                normalizedWord = norm,
                blankedDisplay = buildBlankedWord(displayWord),
                contextClue = clue,
                sentenceIndices = sIndices
            )
        }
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
        return raw.lowercase(Locale.ROOT).filter { it.isLetter() }
    }
}
