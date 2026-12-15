package com.example.domain.engine

import com.example.domain.model.DecoyPressure
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import kotlin.random.Random

/**
 * Generates dynamic, offline Permutations & Combinations (P&C) paragraphs for:
 * - LOREM_IPSUM: Pronounceable phonotactic Latin-style P&C words (zero injected English prey).
 * - GIBBERISH: Unpronounceable 26-letter P&C consonant-cluster tokens (zero injected English prey).
 *
 * Prey words are selected directly from the generated P&C words inside [PuzzleGenerator].
 * Word count scales smoothly from 350 words (Lv 0) up to 5,000 words (Lv 10), with
 * progressive length distribution and near-twin lookalike decoys at higher levels.
 */
object LoremScrambleGenerator {

    private val loremOpeningWords = listOf("lorem", "ipsum", "dolor", "sit")

    private val loremVowels = charArrayOf('a', 'e', 'i', 'o', 'u')
    private val loremOnsets = arrayOf(
        "b", "c", "d", "f", "g", "h", "l", "m", "n", "p", "r", "s", "t", "v",
        "br", "cr", "dr", "fl", "fr", "gl", "gr", "pl", "pr", "sc", "sp", "st", "tr", "cl", "qu"
    )
    private val loremMedials = arrayOf(
        "b", "c", "d", "f", "g", "l", "m", "n", "p", "r", "s", "t", "v",
        "lt", "nd", "nt", "rm", "rn", "rt", "sp", "st", "lv", "vr"
    )
    private val loremCodas = arrayOf(
        "", "", "m", "n", "r", "s", "t",
        "um", "us", "is", "as", "es", "ae", "or", "ar", "en", "on", "io", "ia",
        "tur", "tis", "rum", "tas", "tus", "lis", "mus", "ris"
    )

    private val allAlphabet = ('a'..'z').toList().toCharArray()
    private val consonants = ('a'..'z').filter { it !in setOf('a', 'e', 'i', 'o', 'u') }.toCharArray()
    private val vowels = charArrayOf('a', 'e', 'i', 'o', 'u')

    private val loremTitles = listOf(
        "Lorem Broadsheet",
        "Classic Ipsum Column",
        "Latin Folio Edition",
        "Editorial Ipsum Dispatch",
        "Syllable Chronicle"
    )

    private val gibberishTitles = listOf(
        "Cipher Scramble",
        "Alphabet Matrix",
        "Pseudo-Cluster Sheet",
        "Cryptic Folio",
        "Gibberish Dispatch"
    )

    fun generateDocument(levelSpec: LevelSpec): PassageDocument =
        generateForTheme(levelSpec, PassageTheme.GIBBERISH)

    fun generateLoremDocument(levelSpec: LevelSpec): PassageDocument =
        generateForTheme(levelSpec, PassageTheme.LOREM_IPSUM)

    fun generateGibberishDocument(levelSpec: LevelSpec): PassageDocument =
        generateForTheme(levelSpec, PassageTheme.GIBBERISH)

    private fun generateForTheme(
        levelSpec: LevelSpec,
        modeTheme: PassageTheme,
        seed: Long = System.nanoTime()
    ): PassageDocument {
        val isPureLorem = modeTheme == PassageTheme.LOREM_IPSUM
        val desiredWords = levelSpec.maxPassageWords.coerceIn(300, 5_000)
        val lvl = levelSpec.levelNumber.coerceIn(0, 10)
        val decoyPressure = levelSpec.difficultyProfile.decoyPressure
        val rng = Random(seed xor (lvl.toLong() * 0x1E3779B97F4A7C15L))

        val seenWords = HashSet<String>(desiredWords * 2)
        if (isPureLorem) {
            seenWords.addAll(loremOpeningWords)
        }
        val twinAnchors = ArrayList<String>(240)
        val decoyChancePct = when (decoyPressure) {
            DecoyPressure.NONE -> 0
            DecoyPressure.MILD -> 12
            DecoyPressure.HIGH -> 24
        }

        val targetParagraphSize = when {
            desiredWords <= 500 -> 65
            desiredWords <= 1_200 -> 85
            else -> 105
        }

        val paragraphs = mutableListOf<String>()
        var remainingBudget = desiredWords
        var paragraphIndex = 0

        while (remainingBudget > 0) {
            val paraTarget = minOf(targetParagraphSize + rng.nextInt(-10, 16), remainingBudget)
                .coerceAtLeast(1)
            val sentences = mutableListOf<String>()
            var paraWordsUsed = 0

            while (paraWordsUsed < paraTarget && remainingBudget > 0) {
                val sentenceMax = minOf(17, remainingBudget)
                val sentenceMin = minOf(8, sentenceMax)
                val sentenceLen = if (sentenceMin >= sentenceMax) {
                    sentenceMax
                } else {
                    rng.nextInt(sentenceMin, sentenceMax + 1)
                }

                val words = MutableList(sentenceLen) { wordIdx ->
                    if (isPureLorem && paragraphIndex == 0 && sentences.isEmpty() && wordIdx < loremOpeningWords.size) {
                        loremOpeningWords[wordIdx]
                    } else {
                        val useTwin = decoyChancePct > 0 &&
                            twinAnchors.size >= 8 &&
                            rng.nextInt(100) < decoyChancePct
                        val generated = if (useTwin) {
                            val anchor = twinAnchors[rng.nextInt(twinAnchors.size)]
                            mutateNearTwin(anchor, isPureLorem, rng, seenWords)
                        } else {
                            null
                        } ?: nextUniquePnCWord(isPureLorem, lvl, rng, seenWords)

                        if (generated.length >= levelSpec.minWordLength && twinAnchors.size < 220) {
                            twinAnchors.add(generated)
                        }
                        generated
                    }
                }

                sentences.add(formatSentence(words, rng))
                paraWordsUsed += sentenceLen
                remainingBudget -= sentenceLen
            }

            if (sentences.isNotEmpty()) {
                paragraphs.add(sentences.joinToString(" "))
            }
            paragraphIndex++
        }

        val bodyText = paragraphs.joinToString("\n\n")
        val exactWordCount = TextCleaner.countWords(bodyText)

        return PassageDocument(
            id = "${if (isPureLorem) "lorem" else "gibberish"}_${lvl}_${System.currentTimeMillis()}_${rng.nextInt(100, 999)}",
            title = "${(if (isPureLorem) loremTitles else gibberishTitles)[rng.nextInt(if (isPureLorem) loremTitles.size else gibberishTitles.size)]} · Hunt Lv $lvl",
            subtitle = "${if (isPureLorem) "Lorem Ipsum" else "Gibberish"} • $exactWordCount words",
            source = PassageSource.CURATED,
            theme = modeTheme,
            cleanedBody = bodyText,
            wordCount = exactWordCount,
            handcraftedClues = emptyMap()
        )
    }

    private fun pickDesiredWordLength(lvl: Int, rng: Random): Int {
        val roll = rng.nextInt(100)
        return when {
            lvl <= 2 -> when {
                roll < 28 -> rng.nextInt(3, 5)
                roll < 82 -> rng.nextInt(5, 7)
                else -> rng.nextInt(7, 9)
            }
            lvl <= 5 -> when {
                roll < 18 -> rng.nextInt(3, 5)
                roll < 74 -> rng.nextInt(5, 8)
                else -> rng.nextInt(8, 10)
            }
            else -> when {
                roll < 12 -> rng.nextInt(4, 6)
                roll < 64 -> rng.nextInt(6, 9)
                else -> rng.nextInt(9, 12)
            }
        }
    }

    private fun nextUniquePnCWord(
        isPureLorem: Boolean,
        lvl: Int,
        rng: Random,
        seenWords: HashSet<String>
    ): String {
        val targetLen = pickDesiredWordLength(lvl, rng)
        repeat(16) {
            val candidate = if (isPureLorem) {
                buildPronounceableLoremWord(targetLen, rng)
            } else {
                buildUnpronounceableGibberishWord(targetLen, rng)
            }
            if (seenWords.add(candidate)) {
                return candidate
            }
        }
        // Fallback with slightly longer length guarantees uniqueness
        while (true) {
            val candidate = if (isPureLorem) {
                buildPronounceableLoremWord(targetLen + 2, rng)
            } else {
                buildUnpronounceableGibberishWord(targetLen + 2, rng)
            }
            if (seenWords.add(candidate)) return candidate
        }
    }

    /**
     * Pronounceable Latin-style P&C: alternating smooth onset/medial consonant clusters and vowels
     * with classic Latin codas so every generated word is cleanly pronounceable.
     */
    internal fun buildPronounceableLoremWord(targetLen: Int, rng: Random): String {
        val safeLen = targetLen.coerceIn(3, 12)
        val sb = StringBuilder(safeLen + 3)

        val startWithVowel = rng.nextInt(6) == 0
        if (startWithVowel) {
            sb.append(loremVowels[rng.nextInt(loremVowels.size)])
        } else {
            val onset = loremOnsets[rng.nextInt(loremOnsets.size)]
            sb.append(onset)
            sb.append(loremVowels[rng.nextInt(loremVowels.size)])
        }

        while (sb.length < safeLen - 2) {
            val medial = loremMedials[rng.nextInt(loremMedials.size)]
            val lastChar = sb[sb.length - 1]
            if (medial[0] == lastChar) continue
            sb.append(medial)
            sb.append(loremVowels[rng.nextInt(loremVowels.size)])
        }

        if (sb.length < safeLen) {
            val coda = loremCodas[rng.nextInt(loremCodas.size)]
            if (coda.isNotEmpty() && sb[sb.length - 1] != coda[0]) {
                sb.append(coda)
            } else if (sb.length < 3) {
                sb.append(loremMedials[rng.nextInt(loremMedials.size)].first())
            }
        }

        val raw = sb.toString()
        return if (raw.length > safeLen + 1) raw.substring(0, safeLen + 1) else raw
    }

    /**
     * Unpronounceable 26-alphabet P&C: constructs words over all 26 letters while enforcing
     * heavy consonant clustering (max 0-1 non-syllabic vowel) so words stay unpronounceable.
     */
    internal fun buildUnpronounceableGibberishWord(targetLen: Int, rng: Random): String {
        val safeLen = targetLen.coerceIn(3, 12)
        val chars = CharArray(safeLen)

        // Allow at most 1 vowel in longer tokens (placed in consonant-locked position) so all 26 letters appear
        val includeSingleVowel = safeLen >= 5 && rng.nextInt(3) == 0
        val vowelSlot = if (includeSingleVowel) rng.nextInt(1, safeLen - 1) else -1

        for (i in 0 until safeLen) {
            var ch: Char
            var tries = 0
            do {
                ch = if (i == vowelSlot) {
                    vowels[rng.nextInt(vowels.size)]
                } else {
                    // Use full 26-letter spread biased cleanly toward consonants so clustering remains non-pronounceable
                    val pick = allAlphabet[rng.nextInt(allAlphabet.size)]
                    if (pick in vowels) consonants[rng.nextInt(consonants.size)] else pick
                }
                tries++
            } while (tries < 12 && (
                (i > 0 && chars[i - 1] == ch) ||
                    (i > 1 && chars[i - 2] == ch && chars[i - 1] == ch)
                )
            )
            chars[i] = ch
        }

        return String(chars)
    }

    private fun mutateNearTwin(
        anchor: String,
        isPureLorem: Boolean,
        rng: Random,
        seenWords: HashSet<String>
    ): String? {
        if (anchor.length < 4) return null
        val chars = anchor.toCharArray()
        val mutIdx = rng.nextInt(1, chars.size - 1)
        val orig = chars[mutIdx]

        val replacement = if (isPureLorem) {
            if (orig in vowels) {
                vowels.filter { it != orig }.random(rng)
            } else {
                val smoothCons = charArrayOf('l', 'm', 'n', 'r', 's', 't', 'v', 'p', 'c', 'd')
                smoothCons.filter { it != orig }.random(rng)
            }
        } else {
            if (orig in vowels) {
                vowels.filter { it != orig }.random(rng)
            } else {
                consonants.filter { it != orig }.random(rng)
            }
        }

        chars[mutIdx] = replacement
        val mutated = String(chars)
        return if (mutated != anchor && seenWords.add(mutated)) mutated else null
    }

    private fun formatSentence(words: List<String>, rng: Random): String {
        if (words.isEmpty()) return ""
        val copy = words.toMutableList()
        copy[0] = copy[0].replaceFirstChar { it.uppercaseChar() }
        if (copy.size >= 10 && rng.nextInt(3) == 0) {
            val commaIdx = rng.nextInt(3, copy.size - 3)
            copy[commaIdx] = "${copy[commaIdx]},"
        }
        val terminator = if (rng.nextInt(18) == 0) "?" else "."
        return copy.joinToString(" ") + terminator
    }
}
