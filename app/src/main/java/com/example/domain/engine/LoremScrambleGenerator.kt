package com.example.domain.engine

import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import java.util.Locale

object LoremScrambleGenerator {

    private val loremOpeners = listOf(
        "lorem", "ipsum", "dolor", "amet", "consectetur", "adipiscing", "tempor",
        "incididunt", "labore", "magna", "aliqua", "veniam", "nostrud", "ullamco",
        "commodo", "duis", "aute", "irure", "voluptate", "velit", "cillum",
        "fugiat", "nulla", "pariatur", "excepteur", "occaecat", "cupidatat",
        "proident", "culpa", "officia", "deserunt", "mollit", "anim", "laborum"
    )

    private val gibberishPool = listOf(
        "veltra", "mendar", "solmic", "tavrik", "plorin", "kestor", "dravik",
        "belmak", "trivena", "soran", "nashuk", "drelmo", "fenrik", "calvor",
        "merith", "talvos", "grendor", "silmar", "vorak", "lentha", "quorin",
        "basken", "morlan", "virex", "trelon", "ospar", "halvik", "corven",
        "zendra", "palmik", "nervos", "keldor", "sarnex", "ulmar", "tovik",
        "brelan", "falmir", "jexor", "wintor", "carmik", "delvan", "rovik",
        "spelor", "mirvak", "torven", "naldor", "phelon", "gravor", "selnar",
        "travor", "kelmak", "vorlen", "bravor", "cindor", "melrik", "vaskor",
        "darven", "tormak", "pelvos", "quendal", "zolvik", "harnok", "lurik",
        "fendal", "marnov", "polsen", "nespra", "garvik", "selmak", "tovran",
        "valkor", "bernik", "clovik", "dormen", "elvik", "fravor", "galmik",
        "helvor", "ilmar", "jorvak", "kalmor", "lomvik", "mestor", "nolvar",
        "olmik", "pervak", "quorik", "ralven", "somvik", "telmor", "ulvik",
        "venrik", "walmor", "xandor", "yelvik", "zarmok", "blenrik", "cralor"
    )

    private val easyWords = listOf(
        "lantern", "compass", "crystal", "horizon", "meadow", "feather", "whisper",
        "anchor", "beacon", "canyon", "velvet", "glacier", "harbor", "orchid",
        "silver", "marble", "prism", "summit", "voyage", "breeze", "candle",
        "mirror", "pebble", "falcon", "timber", "sparkle", "cascade", "nectar",
        "spiral", "ribbon", "tunnel", "cobalt", "ember", "fossil", "mosaic",
        "aurora", "island", "garden", "silver", "planet", "rocket", "forest"
    ).distinct()

    private val advancedWords = listOf(
        "labyrinth", "silhouette", "telescope", "pendulum", "chronicle",
        "obsidian", "monolith", "sanctuary", "tapestry", "blueprint",
        "longitude", "wavelength", "atmosphere", "lighthouse", "phosphorus",
        "wilderness", "expedition", "hourglass", "turbulence", "moonlight",
        "sunflower", "butterfly", "nightfall", "sandstone", "parchment",
        "sculpture", "compassion", "telescope", "maritime", "navigator"
    ).distinct()

    private val chillTitles = listOf(
        "Lorem Drift",
        "Velvet Gibberish",
        "Ipsum Whisper Grid",
        "Randomia Scroll",
        "Chilled Cipher",
        "Tangled Ipsum"
    )

    fun generateDocument(levelSpec: LevelSpec): PassageDocument {
        val targetCount = levelSpec.targetWordCount.coerceIn(4, 10)
        val desiredWords = levelSpec.maxPassageWords.coerceIn(280, 520)

        val wordPool = if (levelSpec.minWordLength >= 6) {
            (advancedWords + easyWords.filter { it.length >= 6 }).distinct()
        } else {
            (easyWords + advancedWords).distinct()
        }

        val chosenTargets = mutableListOf<String>()
        val chosenRoots = mutableSetOf<String>()
        for (candidate in wordPool.shuffled()) {
            if (chosenTargets.size >= targetCount) break
            if (candidate.length < levelSpec.minWordLength) continue
            val root = PuzzleGenerator.canonicalRoot(candidate)
            if (root !in chosenRoots) {
                chosenTargets.add(candidate)
                chosenRoots.add(root)
            }
        }

        val forbiddenFillerWords = chosenTargets.map { it.lowercase(Locale.ROOT) }.toSet()
        val combinedFiller = (loremOpeners + gibberishPool)
            .filter { it !in forbiddenFillerWords }

        // Build ~28 to 38 sentences across 4 or 5 paragraphs
        val totalParagraphs = if (desiredWords >= 380) 5 else 4
        val wordsPerParagraph = (desiredWords / totalParagraphs).coerceIn(65, 110)

        val paragraphSentences = mutableListOf<MutableList<MutableList<String>>>()
        for (p in 0 until totalParagraphs) {
            val sentences = mutableListOf<MutableList<String>>()
            var paraWordCount = 0
            while (paraWordCount < wordsPerParagraph) {
                val sentenceLen = (11..17).random()
                val words = MutableList(sentenceLen) { idx ->
                    if (p == 0 && sentences.isEmpty() && idx < 4) {
                        loremOpeners[idx]
                    } else {
                        combinedFiller.random()
                    }
                }
                sentences.add(words)
                paraWordCount += sentenceLen
            }
            paragraphSentences.add(sentences)
        }

        // Flatten sentence references so we can place 1 target word per stratified zone
        val allSentences = paragraphSentences.flatten()
        val totalSentences = allSentences.size.coerceAtLeast(targetCount)

        chosenTargets.forEachIndexed { zoneIdx, targetWord ->
            val zoneStart = (zoneIdx * totalSentences) / chosenTargets.size
            val zoneEnd = (((zoneIdx + 1) * totalSentences) / chosenTargets.size - 1)
                .coerceAtLeast(zoneStart)
                .coerceAtMost(allSentences.lastIndex)
            val chosenSentenceIdx = (zoneStart..zoneEnd).random()
            val sentenceWords = allSentences[chosenSentenceIdx]
            val insertPos = (2 until (sentenceWords.size - 1).coerceAtLeast(3)).random()
            sentenceWords[insertPos] = targetWord
        }

        val bodyText = paragraphSentences.joinToString("\n\n") { sentences ->
            sentences.joinToString(" ") { words ->
                formatSentence(words)
            }
        }

        val wordCount = TextCleaner.countWords(bodyText)
        val cluesMap = chosenTargets.associateWith { w ->
            "Hidden ${w.length}-letter English word inside the Lorem text"
        }

        return PassageDocument(
            id = "lorem_${System.currentTimeMillis()}_${(100..999).random()}",
            title = "${chillTitles.random()} · Lv ${levelSpec.levelNumber}",
            subtitle = "Lorem Scramble • $wordCount words",
            source = PassageSource.CURATED,
            theme = PassageTheme.GIBBERISH,
            cleanedBody = bodyText,
            wordCount = wordCount,
            handcraftedClues = cluesMap
        )
    }

    private fun formatSentence(words: List<String>): String {
        if (words.isEmpty()) return ""
        val copy = words.toMutableList()
        copy[0] = copy[0].replaceFirstChar { it.uppercaseChar() }
        if (copy.size >= 10 && (0..2).random() == 0) {
            val commaIdx = (3..(copy.size - 4)).random()
            copy[commaIdx] = "${copy[commaIdx]},"
        }
        return copy.joinToString(" ") + "."
    }
}
