package com.example.domain.engine

import android.content.Context
import com.example.data.local.CuratedPassages
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * Generates "Word Swarm" Hunt walls packed with meaningful English words of all lengths (3+ letters)
 * using deterministic Permutations & Combinations (P&C) across plays so consecutive sessions stay fresh.
 *
 * Optionally loads an expanded user-provided wordlist from `assets/word_swarm.txt` or
 * `assets/word_swarm.txt.gz` if bundled.
 */
class WordSwarmGenerator(private val context: Context? = null) {

    private data class WordListSignature(
        val size: Int,
        val first: String?,
        val middle: String?,
        val last: String?
    )

    @Volatile
    private var pendingCdnWords: List<String> = emptyList()

    @Volatile
    private var cdnSignature: WordListSignature? = null

    @Volatile
    private var cachedFullPool: List<String>? = null

    private val poolLock = Any()

    val hasCdnWords: Boolean
        get() = cdnSignature != null

    fun setCdnWords(words: List<String>) {
        if (words.isEmpty()) return
        val newSig = signatureOf(words)
        synchronized(poolLock) {
            if (newSig == cdnSignature && (cachedFullPool != null || pendingCdnWords.isNotEmpty())) {
                return
            }
            pendingCdnWords = words
            cdnSignature = newSig
            cachedFullPool = null
        }
    }

    /** Clears in-memory pool and staged CDN words; disk cache reloads automatically on next play. */
    fun clearMemoryCache() {
        synchronized(poolLock) {
            pendingCdnWords = emptyList()
            cdnSignature = null
            cachedFullPool = null
        }
    }

    internal fun hasRetainedRawCdnWords(): Boolean =
        synchronized(poolLock) { pendingCdnWords.isNotEmpty() }

    internal fun isFullPoolCached(): Boolean =
        synchronized(poolLock) { cachedFullPool != null }

    private fun signatureOf(words: List<String>): WordListSignature {
        val mid = words.size / 2
        return WordListSignature(
            size = words.size,
            first = words.firstOrNull(),
            middle = words.getOrNull(mid),
            last = words.lastOrNull()
        )
    }

    private fun getFullPool(): List<String> {
        cachedFullPool?.let { return it }
        synchronized(poolLock) {
            cachedFullPool?.let { return it }
            val built = buildFullPool(pendingCdnWords)
            cachedFullPool = built
            // Release raw duplicate CDN list immediately once merged into cachedFullPool.
            pendingCdnWords = emptyList()
            return built
        }
    }

    fun generateDocument(
        levelSpec: LevelSpec,
        attemptIndex: Int = 0,
        randomSeed: Long? = null,
        excludeRecentWords: Set<String> = emptySet()
    ): PassageDocument {
        val targetCount = levelSpec.targetWordCount.coerceIn(4, 15)
        val desiredWords = levelSpec.maxPassageWords.coerceIn(300, 5_000)
        val safeAttempt = attemptIndex.coerceAtLeast(0)
        val profile = levelSpec.difficultyProfile

        val pool = getFullPool()
        if (pool.isEmpty()) {
            return LoremScrambleGenerator.generateLoremDocument(levelSpec)
        }

        val effectiveSeed: Long = randomSeed
            ?: ((safeAttempt.toLong() + 1L) * 0x9E3779B97F4A7C15uL.toLong() xor
                (levelSpec.levelNumber.toLong() + 7L) * 0xBF58476D1CE4E5B9uL.toLong())
        val rng = kotlin.random.Random(effectiveSeed)

        val totalPoolSize = pool.size
        val targetSliceSize = (desiredWords * 3).coerceIn(2_000, 6_000).coerceAtMost(totalPoolSize)
        val stride = nextCoprimeStride(
            seed = ((effectiveSeed and 0x7FFF_FFFFL).toInt() % 997) + safeAttempt + 3,
            modulus = totalPoolSize
        )
        val startOffset = rng.nextInt(totalPoolSize)
        val canExcludeRecent = excludeRecentWords.isNotEmpty() &&
            (totalPoolSize - excludeRecentWords.size) >= desiredWords + 100

        // Sample a fresh slice from the full pool (O(slice) even when CDN provides 60k–100k+ words)
        val sampledSlice = ArrayList<String>(targetSliceSize)
        val seenSampled = HashSet<String>(targetSliceSize * 2)
        var sampleStep = 0
        val maxSampleSteps = (targetSliceSize * 2).coerceAtMost(totalPoolSize)
        while (sampledSlice.size < targetSliceSize && sampleStep < maxSampleSteps) {
            val idx = ((startOffset.toLong() + sampleStep.toLong() * stride.toLong()) % totalPoolSize).toInt()
            val candidate = pool[idx]
            sampleStep++
            if (canExcludeRecent && candidate in excludeRecentWords) continue
            if (seenSampled.add(candidate)) {
                sampledSlice.add(candidate)
            }
        }
        // Guarantee minimum pool if exclusions or small pool left us short
        if (sampledSlice.size < desiredWords.coerceAtMost(totalPoolSize)) {
            for (word in pool) {
                if (seenSampled.add(word)) {
                    sampledSlice.add(word)
                    if (sampledSlice.size >= targetSliceSize) break
                }
            }
        }

        // Partition sampled slice into 3 length bands, shuffle each band, then interleave & weight by rarity
        val shortBand = sampledSlice.filter { it.length in 3..4 }.shuffled(rng)
        val mediumBand = sampledSlice.filter { it.length in 5..7 }.shuffled(rng)
        val longBand = sampledSlice.filter { it.length >= 8 }.shuffled(rng)

        val commonPool = mutableListOf<String>()
        val standardPool = mutableListOf<String>()
        val rarePool = mutableListOf<String>()
        for (w in interleaveBands(shortBand, mediumBand, longBand)) {
            when (OfflineLexicon.rarityOf(w)) {
                VocabRarity.COMMON -> commonPool.add(w)
                VocabRarity.STANDARD -> standardPool.add(w)
                VocabRarity.RARE_LITERARY -> rarePool.add(w)
            }
        }
        commonPool.shuffle(rng)
        standardPool.shuffle(rng)
        rarePool.shuffle(rng)

        val orderedPool = when (profile.rarityPreference) {
            com.example.domain.model.RarityPreference.COMMON ->
                ArrayList<String>(commonPool.size + standardPool.size + rarePool.size).apply {
                    addAll(commonPool)
                    addAll(standardPool)
                    addAll(rarePool)
                }
            com.example.domain.model.RarityPreference.BALANCED ->
                interleaveBands(commonPool, standardPool, rarePool)
            com.example.domain.model.RarityPreference.RARE_LITERARY ->
                ArrayList<String>(rarePool.size + standardPool.size + commonPool.size).apply {
                    addAll(rarePool)
                    addAll(standardPool)
                    addAll(commonPool)
                }
        }
        val orderedSize = orderedPool.size.coerceAtLeast(1)

        val chosenCount = desiredWords.coerceAtMost(orderedPool.size)
        val chosenWords = orderedPool.subList(0, chosenCount)
        val uniqueInWall = HashSet<String>(chosenCount * 2).apply { addAll(chosenWords) }

        // Add prefix-neighbor lookalike decoys scaled by decoyPressure
        val decoyInterval = when (profile.decoyPressure) {
            com.example.domain.model.DecoyPressure.NONE -> Int.MAX_VALUE
            com.example.domain.model.DecoyPressure.MILD -> 8
            com.example.domain.model.DecoyPressure.HIGH -> 5
        }
        val prefixLen = if (profile.decoyPressure == com.example.domain.model.DecoyPressure.HIGH) 3 else 2
        val byPrefix = if (decoyInterval != Int.MAX_VALUE) {
            orderedPool.groupBy { it.take(prefixLen) }
        } else {
            emptyMap()
        }

        val wallWords = ArrayList<String>(desiredWords + 40)
        var cursor = 0
        while (wallWords.size < desiredWords && cursor < chosenWords.size) {
            val word = chosenWords[cursor++]
            wallWords.add(word)
            if (decoyInterval != Int.MAX_VALUE && cursor % decoyInterval == 0 && wallWords.size < desiredWords) {
                val neighbors = byPrefix[word.take(prefixLen)].orEmpty()
                val decoy = neighbors.firstOrNull { it != word && it !in uniqueInWall }
                    ?: neighbors.firstOrNull { it != word }
                if (decoy != null) {
                    wallWords.add(decoy)
                }
            }
        }
        val fillStart = rng.nextInt(orderedSize)
        while (wallWords.size < desiredWords) {
            val idx = ((fillStart + wallWords.size * 13) % orderedSize)
            wallWords.add(orderedPool[idx])
        }

        // Format into crisp ~95-word paragraphs of 10-16 word sentences for smooth mobile reading
        val approxParaWords = if (desiredWords <= 600) 70 else 95
        val totalParagraphs = (wallWords.size / approxParaWords).coerceIn(4, 52)
        val paragraphBuilders = StringBuilder()
        var wordCursor = 0
        val wordsPerParagraph = (wallWords.size / totalParagraphs).coerceAtLeast(45)

        for (p in 0 until totalParagraphs) {
            if (p > 0) paragraphBuilders.append("\n\n")
            val paraLimit = if (p == totalParagraphs - 1) wallWords.size else (wordCursor + wordsPerParagraph).coerceAtMost(wallWords.size)
            val sentences = mutableListOf<String>()
            var sentIdx = 0
            while (wordCursor < paraLimit) {
                val sentenceLen = 10 + ((p * 5 + sentIdx * 3 + rng.nextInt(7)) % 7)
                val endIdx = (wordCursor + sentenceLen).coerceAtMost(paraLimit)
                val slice = wallWords.subList(wordCursor, endIdx).toMutableList()
                wordCursor = endIdx
                if (slice.isNotEmpty()) {
                    slice[0] = slice[0].replaceFirstChar { it.uppercaseChar() }
                    if (slice.size >= 10 && (sentIdx + p) % 3 == 0) {
                        val commaPos = (slice.size / 2).coerceIn(3, slice.lastIndex - 2)
                        slice[commaPos] = "${slice[commaPos]},"
                    }
                    sentences.add(slice.joinToString(" ") + ".")
                }
                sentIdx++
            }
            paragraphBuilders.append(sentences.joinToString(" "))
        }

        val bodyText = paragraphBuilders.toString().trim()
        val exactWordCount = TextCleaner.countWords(bodyText)
        val distinctCount = uniqueInWall.size

        return PassageDocument(
            id = "swarm_${safeAttempt}_${levelSpec.levelNumber}_${System.currentTimeMillis()}",
            title = "Real Words · Lv ${levelSpec.levelNumber}",
            subtitle = "Real Words · $exactWordCount words ($distinctCount unique, $targetCount targets)",
            source = PassageSource.CURATED,
            theme = PassageTheme.WORD_SWARM,
            cleanedBody = bodyText,
            wordCount = exactWordCount
        )
    }

    private fun interleaveBands(
        shortBand: List<String>,
        mediumBand: List<String>,
        longBand: List<String>
    ): List<String> {
        val result = ArrayList<String>(shortBand.size + mediumBand.size + longBand.size)
        val maxLen = maxOf(shortBand.size, mediumBand.size, longBand.size)
        for (i in 0 until maxLen) {
            if (i < shortBand.size) result.add(shortBand[i])
            if (i < mediumBand.size) result.add(mediumBand[i])
            if (i < longBand.size) result.add(longBand[i])
        }
        return result
    }

    private fun isFastCleanLowerWord(word: String): Boolean {
        if (word.length < 3) return false
        for (ch in word) {
            if (ch !in 'a'..'z') return false
        }
        return true
    }

    private fun buildFullPool(cdnSnapshot: List<String>): List<String> {
        val collected = LinkedHashSet<String>((cdnSnapshot.size + 9_500).coerceAtLeast(9_500))

        fun addIfClean(raw: String) {
            if (isFastCleanLowerWord(raw)) {
                if (raw !in swarmStopWords) collected.add(raw)
                return
            }
            val norm = PuzzleGenerator.normalizeWord(raw)
            if (norm.length >= 3 && norm !in swarmStopWords) {
                collected.add(norm)
            }
        }

        // 1. Optional expanded dictionary asset if bundled
        tryLoadAssetWords().forEach(::addIfClean)

        // 2. Massive CDN data-repo dictionary vocabulary (cached on disk after first sync)
        cdnSnapshot.forEach(::addIfClean)

        // 3. Curated 3-4 letter, common, standard, and literary entries in OfflineLexicon
        OfflineLexicon.allKnownWords().forEach(::addIfClean)

        // 4. Curated multi-length meaningful words (3 to 11 letters)
        extraMeaningfulWords.forEach(::addIfClean)

        // 5. Clean meaningful words extracted from bundled CuratedPassages
        val wordRegex = Regex("""[A-Za-z]{3,}""")
        for (doc in CuratedPassages.all) {
            wordRegex.findAll(doc.cleanedBody).forEach { match ->
                addIfClean(match.value)
            }
        }

        // 6. Include the full bundled Open English WordNet vocabulary (~50k–68k clean words, zero sort)
        OfflineLexicon.wordNetSingleWordsUnordered(limit = 70_000).forEach(::addIfClean)

        return collected.toList()
    }

    private fun tryLoadAssetWords(): List<String> {
        val ctx = context ?: return emptyList()
        val candidates = listOf(
            "word_swarm.txt" to false,
            "word_swarm.txt.gz" to true
        )
        for ((path, isGzip) in candidates) {
            val words = runCatching {
                ctx.assets.open(path).use { rawStream ->
                    val stream = if (isGzip) GZIPInputStream(rawStream) else rawStream
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).useLines { lines ->
                        lines.flatMap { it.split(Regex("""\s+""")) }
                            .filter { it.length >= 3 }
                            .take(60_000)
                            .toList()
                    }
                }
            }.getOrNull()
            if (!words.isNullOrEmpty()) return words
        }
        return emptyList()
    }

    private fun nextCoprimeStride(seed: Int, modulus: Int): Int {
        if (modulus <= 2) return 1
        var candidate = ((seed * 37) + 11) % modulus
        if (candidate <= 1) candidate = 2
        while (candidate < modulus) {
            if (gcd(candidate, modulus) == 1) return candidate
            candidate++
        }
        return 1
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

    companion object {

        /**
         * Grammar/function words (3–5+ letters) excluded from Word Swarm targets so players
         * only hunt and learn meaningful English vocabulary words.
         */
        val swarmStopWords: Set<String> = setOf(
            "the", "and", "for", "are", "but", "not", "you", "all", "any", "can", "had", "her",
            "was", "one", "our", "out", "day", "get", "has", "him", "his", "how", "its", "let",
            "may", "new", "now", "old", "see", "two", "way", "who", "did", "she", "use", "too",
            "yet", "nor", "off", "own", "put", "run", "say", "set", "try", "why", "yes", "far",
            "few", "got", "big", "end", "man", "men", "per", "via",
            "that", "with", "this", "from", "have", "they", "will", "what", "when", "make", "like",
            "time", "just", "know", "take", "into", "year", "your", "good", "some", "them", "than",
            "then", "look", "only", "come", "over", "also", "back", "work", "well", "even", "want",
            "give", "most", "very", "much", "more", "many", "such", "here", "were", "been", "said",
            "each", "does", "done", "down", "find", "five", "four", "goes", "gone", "hers", "high",
            "keep", "kept", "kind", "last", "late", "left", "less", "long", "made", "main", "mine",
            "more", "must", "name", "near", "need", "next", "nine", "none", "once", "open", "ours",
            "part", "past", "plan", "play", "real", "rest", "room", "same", "seen", "self", "sent",
            "show", "side", "soon", "sort", "stay", "step", "stop", "sure", "tell", "term", "test",
            "thus", "told", "took", "true", "turn", "upon", "used", "uses", "walk", "week", "went",
            "whom", "wide", "wife", "wish", "word", "zero"
        )

        private val swarmTitles = listOf(
            "Lexicon Word Swarm",
            "Vocabulary Drift Wall",
            "Thesaurus Grid Edition",
            "Pocket Dictionary Swarm",
            "Curated Lexicon Folio",
            "Polymath Word Matrix"
        )

        private val extraMeaningfulWords = listOf(
            // Vivid 3-letter words
            "ace", "act", "age", "aim", "air", "ale", "alp", "ant", "ape", "apt", "arc", "ark",
            "arm", "art", "ash", "ask", "awe", "axe", "bay", "bed", "bee", "bet", "bib", "bid",
            "bin", "bit", "boa", "bog", "bow", "box", "bud", "bug", "bun", "bus", "cab", "cad",
            "cam", "cap", "car", "cat", "caw", "cob", "cod", "cog", "con", "cop", "cot", "cow",
            "coy", "cry", "cub", "cud", "cue", "cup", "cur", "cut", "dab", "dam", "den", "dew",
            "dig", "dim", "din", "dip", "doe", "dog", "don", "dot", "dry", "dub", "dud", "due",
            "dug", "dun", "duo", "dye", "ear", "eat", "ebb", "eel", "egg", "ego", "elf", "elk",
            "elm", "emu", "eon", "era", "ere", "err", "eve", "ewe", "eye", "fab", "fad", "fan",
            "fat", "fax", "fay", "fed", "fee", "fen", "fib", "fig", "fin", "fir", "fit", "fix",
            "flu", "fly", "fob", "foe", "fog", "fop", "fox", "fry", "fun", "fur", "gab", "gad",
            "gag", "gal", "gam", "gap", "gar", "gas", "gel", "gem", "gig", "gin", "gnu", "gob",
            "god", "goo", "gum", "gun", "gut", "gym", "hag", "ham", "hap", "hat", "haw", "hay",
            "hem", "hen", "hew", "hex", "hey", "hid", "hip", "hit", "hob", "hod", "hoe", "hog",
            "hop", "hot", "hub", "hue", "hug", "hum", "hut", "ice", "icy", "ilk", "ill", "imp",
            "ink", "inn", "ion", "ire", "irk", "ivy", "jab", "jag", "jam", "jar", "jaw", "jay",
            "jet", "jig", "job", "jog", "jot", "joy", "jug", "jut", "keg", "ken", "key", "kid",
            "kin", "kit", "lab", "lac", "lad", "lag", "lap", "law", "lax", "lay", "lea", "led",
            "lee", "leg", "lid", "lie", "lip", "lit", "lob", "log", "lop", "lot", "low", "lug",
            "lye", "mac", "mad", "mag", "map", "mar", "mat", "maw", "max", "mix", "mob", "mod",
            "mom", "mop", "mow", "mud", "mug", "mum", "nab", "nag", "nap", "nay", "net", "nib",
            "nil", "nip", "nit", "nod", "nog", "nth", "nub", "nun", "nut", "oaf", "oak", "oar",
            "oat", "odd", "ode", "ohm", "oil", "orb", "ore", "ova", "owe", "owl", "pad", "pal",
            "pan", "pap", "par", "pat", "paw", "pay", "pea", "peg", "pen", "pep", "pet", "pew",
            "phi", "pie", "pig", "pin", "pip", "pit", "ply", "pod", "poi", "pol", "pop", "pot",
            "pow", "pro", "pry", "pub", "pug", "pun", "pup", "pus", "qua", "rad", "rag", "ram",
            "ran", "rap", "rat", "raw", "ray", "red", "rib", "rid", "rig", "rim", "rip", "rob",
            "rod", "roe", "rot", "row", "rub", "rue", "rug", "rum", "rut", "rye", "sac", "sad",
            "sag", "sap", "sat", "saw", "sax", "sea", "sec", "sew", "shy", "sin", "sip", "sir",
            "sit", "six", "ski", "sky", "sly", "sob", "sod", "sol", "son", "sop", "sot", "sow",
            "soy", "spa", "spy", "sty", "sub", "sue", "sum", "sun", "sup", "tab", "tad", "tag",
            "tan", "tap", "tar", "tat", "tau", "tax", "tea", "tee", "ten", "tic", "tie", "tin",
            "tip", "tit", "toe", "tog", "ton", "top", "tor", "tot", "tow", "toy", "tub", "tug",
            "tun", "tux", "urn", "van", "vat", "vet", "vex", "vie", "vim", "vow", "wad", "wag",
            "wan", "war", "was", "wax", "web", "wed", "wee", "wet", "who", "wig", "win", "wit",
            "woe", "wok", "won", "woo", "wry", "yak", "yam", "yap", "yaw", "yea", "yen", "yew",
            "yin", "yip", "yok", "you", "yow", "zap", "zed", "zen", "zig", "zip", "zoo",
            // Vivid 4-letter words
            "able", "ache", "acid", "acme", "acorn", "acre", "aged", "aids", "ajar", "akin",
            "ally", "aloe", "alto", "amid", "amok", "anew", "ante", "apex", "arch", "area",
            "aria", "arid", "army", "arts", "ashy", "atom", "atop", "aunt", "aura", "auto",
            "avid", "avow", "away", "awed", "axis", "axle", "babe", "baby", "bade", "bail",
            "bait", "bake", "bald", "bale", "ball", "balm", "band", "bane", "bang", "bank",
            "barb", "bard", "bare", "bark", "barn", "base", "bash", "bask", "bass", "bath",
            "bawl", "bead", "beak", "beam", "bean", "bear", "beat", "beck", "beef", "beet",
            "bell", "belt", "bend", "bent", "berg", "berm", "best", "beta", "bias", "bide",
            "bike", "bile", "bill", "bind", "bird", "bite", "blip", "blob", "bloc", "blog",
            "blot", "blow", "blue", "blur", "boar", "boat", "bode", "body", "boggy", "boil",
            "bold", "bolt", "bond", "bone", "bony", "book", "boom", "boon", "boor", "boot",
            "bore", "born", "boss", "bout", "bowl", "brag", "bran", "bray", "bred", "brew",
            "brim", "brow", "buck", "buff", "bulb", "bulk", "bull", "bump", "bunk", "buoy",
            "burn", "burp", "burr", "bury", "bush", "bust", "busy", "buzz", "byte", "cafe",
            "cage", "cake", "calf", "call", "calm", "came", "camp", "cane", "cant", "cape",
            "card", "care", "carp", "cart", "case", "cash", "cask", "cast", "cave", "cede",
            "cell", "cent", "char", "chat", "chef", "chew", "chic", "chin", "chip", "chop",
            "chow", "chug", "chum", "cite", "city", "clad", "clam", "clan", "clap", "claw",
            "clay", "clef", "clip", "clod", "clog", "clot", "club", "clue", "coal", "coat",
            "coax", "coda", "code", "coil", "coin", "coke", "cold", "colt", "coma", "comb",
            "cone", "conk", "cook", "cool", "coop", "cope", "copy", "cord", "core", "cork",
            "corn", "cost", "cosy", "coup", "cove", "cowl", "cozy", "crab", "crag", "cram",
            "crew", "crib", "crop", "crow", "crud", "crux", "cube", "cuff", "cult", "curb",
            "curd", "cure", "curl", "curt", "cusp", "cute", "cyst", "dace", "daft", "dale",
            "dame", "damp", "dare", "dark", "darn", "dart", "dash", "data", "date", "daub",
            "dawn", "daze", "dead", "deaf", "deal", "dean", "dear", "debt", "deck", "deed",
            "deem", "deep", "deer", "deft", "defy", "deli", "dell", "demo", "dent", "deny",
            "desk", "dewy", "dial", "dice", "died", "diet", "dime", "dine", "ding", "dint",
            "dire", "dirk", "dirt", "disc", "dish", "disk", "dive", "dock", "dodo", "doer",
            "dole", "doll", "dolt", "dome", "doom", "door", "dope", "dork", "dorm", "dose",
            "dote", "dour", "dove", "down", "doze", "drab", "drag", "dram", "draw", "dray",
            "drew", "drip", "drop", "drug", "drum", "dual", "dubs", "duck", "duct", "dude",
            "duel", "duet", "duke", "dull", "duly", "dumb", "dump", "dune", "dung", "dunk",
            "dusk", "dust", "duty", "dyad", "dyed", "dyer", "each", "earl", "earn", "ease",
            "east", "easy", "eave", "echo", "eddy", "edge", "edgy", "edit", "eels", "eggs",
            "eked", "elms", "else", "emir", "emit", "envy", "epic", "eras", "ergo", "errs",
            "etch", "euro", "even", "ever", "evil", "ewe", "exam", "exec", "exit", "expo",
            "eyed", "eyes", "face", "fact", "fade", "fail", "fain", "fair", "fake", "fall",
            "fame", "fang", "fare", "farm", "fast", "fate", "faun", "fawn", "faze", "fear",
            "feat", "feed", "feel", "fell", "felt", "fend", "fern", "fest", "feud", "fiat",
            "fibs", "fief", "fife", "figs", "file", "fill", "film", "filo", "fine", "fink",
            "fins", "fire", "firm", "fish", "fist", "fits", "fizz", "flab", "flag", "flak",
            "flam", "flan", "flap", "flat", "flaw", "flax", "flay", "flea", "fled", "flee",
            "flew", "flex", "flip", "flit", "floe", "flog", "flop", "flow", "flub", "flue",
            "flux", "foal", "foam", "fobs", "foci", "foes", "fogs", "foil", "fold", "folk",
            "fond", "font", "food", "fool", "foot", "ford", "fore", "fork", "form", "fort",
            "foul", "fowl", "foxy", "fray", "free", "fret", "frog", "frow", "fuel", "full",
            "fume", "fund", "funk", "furl", "furs", "fury", "fuse", "fuss", "fuzz", "gaff",
            "gage", "gain", "gait", "gala", "gale", "gall", "game", "gamy", "gang", "gape",
            "garb", "gash", "gasp", "gate", "gave", "gawk", "gaze", "gear", "geed", "geek",
            "gems", "gene", "gent", "germ", "ghee", "gift", "gild", "gill", "gilt", "gimp",
            "gist", "give", "glad", "glee", "glen", "glib", "glob", "glom", "glop", "glow",
            "glue", "glug", "glum", "glut", "gnar", "gnat", "gnaw", "goad", "goal", "goat",
            "gold", "golf", "gong", "good", "goof", "gook", "goon", "goop", "gore", "gory",
            "gosh", "gout", "gown", "grab", "grad", "gram", "gran", "gray", "grew", "grey",
            "grid", "grim", "grin", "grip", "grit", "grog", "grow", "grub", "gulf", "gull",
            "gulp", "gunk", "guru", "gush", "gust", "guts", "guys", "gyms", "gyro", "hack",
            "hail", "hair", "hake", "hale", "half", "hall", "halo", "halt", "hams", "hand",
            "hang", "hank", "hard", "hare", "hark", "harm", "harp", "hart", "hash", "hasp",
            "hast", "hate", "hath", "haul", "have", "hawk", "haze", "hazy", "head", "heal",
            "heap", "hear", "heat", "heed", "heel", "heft", "heir", "held", "hell", "helm",
            "help", "hemp", "hens", "herb", "herd", "hero", "hews", "hick", "hide", "hike",
            "hill", "hilt", "hind", "hint", "hire", "hiss", "hive", "hoax", "hobo", "hock",
            "hoed", "hogs", "hold", "hole", "holy", "home", "homo", "hone", "honk", "hood",
            "hoof", "hook", "hoop", "hoot", "hope", "horn", "hose", "host", "hour", "hove",
            "howl", "hubs", "huck", "hued", "hues", "huff", "huge", "hugs", "hula", "hulk",
            "hull", "hump", "hums", "hung", "hunk", "hunt", "hurl", "hurt", "hush", "husk",
            "hymn", "hype", "iced", "ices", "icon", "idea", "idle", "idly", "idol", "iffy",
            "iglu", "ills", "imps", "inch", "info", "inks", "inky", "inns", "ions", "iota",
            "iris", "irks", "iron", "isle", "itch", "item", "jade", "jail", "jamb", "jams",
            "jane", "jars", "jaws", "jazz", "jean", "jeep", "jeer", "jell", "jerk", "jest",
            "jets", "jibe", "jibs", "jigs", "jilt", "jinx", "jive", "jobs", "jock", "joey",
            "jogs", "john", "join", "joke", "jolt", "jots", "jowl", "joys", "judo", "jugs",
            "juke", "jump", "june", "junk", "jury", "just", "jute", "juts", "kale", "keel",
            "keen", "kelp", "kens", "kerb", "keys", "khan", "kick", "kids", "kill", "kiln",
            "kilo", "kilt", "king", "kink", "kiss", "kite", "kith", "kits", "kiwi", "knee",
            "knew", "knit", "knob", "knot", "labs", "lace", "lack", "lacy", "lade", "lads",
            "lady", "lags", "laid", "lain", "lair", "lake", "lama", "lamb", "lame", "lamp",
            "land", "lane", "lank", "laps", "lard", "lark", "lash", "lass", "lava", "lave",
            "lawn", "laws", "lays", "laze", "lazy", "lead", "leaf", "leak", "lean", "leap",
            "leek", "leer", "legs", "lend", "lens", "lent", "lest", "levy", "lewd", "liar",
            "lice", "lick", "lids", "lied", "lien", "lies", "life", "lift", "lily", "limb",
            "lime", "limn", "limo", "limp", "line", "ling", "link", "lint", "lion", "lips",
            "lisp", "list", "lite", "live", "load", "loaf", "loam", "loan", "lobe", "lobs",
            "loch", "lock", "loco", "lode", "loft", "loge", "logo", "logs", "loin", "loll",
            "lone", "loom", "loon", "loop", "loot", "lope", "lord", "lore", "lorn", "lose",
            "loss", "lost", "lots", "loud", "lout", "love", "lows", "luau", "lube", "luck",
            "luff", "luge", "lugs", "lull", "lump", "luna", "lung", "lure", "lurk", "lush",
            "lust", "lute", "luxe", "lynx", "lyre", "mace", "mach", "made", "mage", "magi",
            "maid", "mail", "maim", "make", "male", "mall", "malt", "mama", "mane", "many",
            "maps", "mare", "mark", "marl", "mars", "mart", "mash", "mask", "mass", "mast",
            "mate", "math", "mats", "maul", "maws", "maxi", "mayo", "maze", "mead", "meal",
            "mean", "meat", "meek", "meet", "meld", "melt", "memo", "mend", "menu", "meow",
            "mere", "mesa", "mesh", "mess", "meta", "mete", "mewl", "mica", "mice", "midi",
            "miff", "mild", "mile", "milk", "mill", "mime", "mind", "mink", "mint", "minx",
            "mire", "mirk", "miss", "mist", "mite", "mitt", "moan", "moat", "mobs", "mock",
            "mode", "mods", "moil", "mold", "mole", "moll", "molt", "moms", "monk", "mono",
            "mood", "moon", "moor", "moot", "mope", "mops", "morn", "moss", "mote", "moth",
            "move", "mown", "mows", "much", "muck", "muff", "mugs", "mule", "mull", "mums",
            "murk", "muse", "mush", "musk", "muss", "mute", "mutt", "myth", "nabs", "nags",
            "nail", "nape", "naps", "nark", "nave", "navy", "near", "neat", "neck", "need",
            "neon", "nerd", "nest", "nets", "news", "newt", "next", "nibs", "nice", "nick",
            "nigh", "nips", "nits", "node", "nods", "noel", "noir", "nome", "nook", "noon",
            "norm", "nose", "nosy", "note", "noun", "nova", "nubs", "nude", "nuke", "null",
            "numb", "nuns", "nuts", "oafs", "oaks", "oars", "oath", "oats", "obey", "oboe",
            "odds", "odes", "odor", "ogle", "ogre", "ohms", "oils", "oily", "oink", "okay",
            "okra", "olds", "oleo", "omen", "omit", "once", "ones", "only", "onto", "onus",
            "onyx", "ooze", "oozy", "opal", "opts", "opus", "oral", "orbs", "orcs", "ores",
            "orgy", "oryx", "otto", "ouch", "ours", "oust", "outs", "ouzo", "oval", "oven",
            "over", "ovid", "owed", "owes", "owls", "owns", "oxen", "pace", "pack", "pact",
            "pads", "page", "paid", "pail", "pain", "pair", "pale", "pall", "palm", "pals",
            "pane", "pang", "pans", "pant", "papa", "paps", "para", "pard", "pare", "park",
            "parr", "pars", "pass", "pate", "path", "pats", "pave", "pawl", "pawn", "paws",
            "pays", "peak", "peal", "pear", "peas", "peat", "peck", "peek", "peel", "peep",
            "peer", "pegs", "pelt", "pend", "pens", "pent", "peon", "peps", "perk", "perm",
            "pert", "peso", "pest", "pets", "pews", "phew", "phiz", "pica", "pick", "pied",
            "pier", "pies", "pigs", "pike", "pile", "pill", "pimp", "pine", "ping", "pink",
            "pins", "pint", "pipe", "pips", "pique", "pish", "pita", "pith", "pits", "pity",
            "pixy", "plea", "pled", "plod", "plop", "plot", "plow", "ploy", "plug", "plum",
            "plus", "pock", "pods", "poem", "poet", "poke", "poky", "pole", "poll", "polo",
            "pols", "poly", "pomp", "pond", "pone", "pony", "poof", "pooh", "pool", "poop",
            "poor", "pope", "pops", "pore", "pork", "porn", "port", "pose", "posh", "post",
            "posy", "pots", "pour", "pout", "pram", "pray", "prep", "prey", "prig", "prim",
            "prod", "prof", "prom", "prop", "pros", "prow", "pubs", "puce", "puck", "puds",
            "puff", "pugs", "puke", "pull", "pulp", "puma", "pump", "puna", "punk", "puns",
            "punt", "puny", "pupa", "pups", "pure", "purl", "purr", "push", "puss", "puts",
            "putt", "pyre", "quad", "quag", "quay", "quip", "quit", "quiz", "race", "rack",
            "racy", "rads", "raft", "rage", "rags", "raid", "rail", "rain", "rake", "ramp",
            "rams", "rang", "rank", "rant", "rape", "raps", "rapt", "rare", "rash", "rasp",
            "rate", "rats", "rave", "rays", "raze", "razz", "read", "ream", "reap", "rear",
            "redo", "reds", "reed", "reef", "reek", "reel", "rein", "rely", "rend", "rent",
            "reps", "rhea", "ribs", "rice", "rich", "rick", "ride", "rids", "rife", "riff",
            "rift", "rigs", "rile", "rill", "rime", "rims", "rind", "ring", "rink", "riot",
            "ripe", "rips", "rise", "risk", "rite", "road", "roam", "roan", "roar", "robe",
            "robs", "rock", "rode", "rods", "roes", "roil", "role", "roll", "romp", "rood",
            "roof", "rook", "root", "rope", "ropy", "rose", "rosy", "rote", "rots", "rout",
            "rove", "rows", "rube", "rubs", "ruby", "ruck", "rude", "rued", "rues", "ruff",
            "rugs", "ruin", "rule", "rump", "rums", "rune", "rung", "runs", "runt", "ruse",
            "rush", "rusk", "rust", "ruth", "ruts", "sack", "sacs", "safe", "saga", "sage",
            "sago", "sags", "said", "sail", "sake", "sale", "salt", "sand", "sane", "sang",
            "sank", "sans", "saps", "sari", "sash", "sass", "sate", "save", "sawn", "saws",
            "says", "scab", "scad", "scam", "scan", "scar", "scat", "scot", "scow", "scud",
            "scum", "seal", "seam", "sear", "seas", "seat", "sect", "seed", "seek", "seem",
            "seep", "seer", "sees", "sell", "semi", "send", "sent", "sept", "sera", "serf",
            "sets", "sewn", "sews", "shad", "shag", "shah", "sham", "shat", "shaw", "shays",
            "shed", "shew", "shim", "shin", "ship", "shiv", "shmo", "shod", "shoe", "shoo",
            "shop", "shot", "show", "shuck", "shun", "shut", "sick", "sift", "sigh", "sign",
            "silk", "sill", "silo", "silt", "sine", "sing", "sink", "sins", "sips", "sire",
            "sirs", "site", "sits", "size", "skew", "skid", "skim", "skin", "skip", "skis",
            "skit", "slab", "slag", "slam", "slap", "slat", "slaw", "slay", "sled", "slew",
            "slid", "slim", "slip", "slit", "slob", "sloe", "slog", "slop", "slot", "slow",
            "slue", "slug", "slum", "slur", "slut", "smog", "smug", "smut", "snag", "snap",
            "snip", "snit", "snob", "snog", "snot", "snow", "snub", "snug", "soak", "soap",
            "soar", "sobs", "sock", "soda", "sods", "sofa", "soft", "soil", "sold", "sole",
            "solo", "sols", "soma", "song", "sons", "soot", "soph", "sops", "sore", "soul",
            "soup", "sour", "sown", "sows", "soya", "span", "spar", "spas", "spat", "spay",
            "spec", "sped", "spew", "spin", "spit", "spot", "spry", "spud", "spun", "spur",
            "stab", "stag", "star", "stat", "stem", "stew", "stir", "stoa", "stop", "stow",
            "stub", "stud", "stun", "stye", "subs", "such", "suck", "suds", "sued", "sues",
            "suet", "suit", "sulk", "sumo", "sump", "sums", "sung", "sunk", "suns", "sups",
            "surf", "swab", "swag", "swam", "swan", "swap", "swat", "sway", "swig", "swim",
            "swob", "swop", "swum", "sync", "tabs", "tabu", "tack", "taco", "tact", "tads",
            "tags", "tail", "tale", "talk", "tall", "tame", "tamp", "tams", "tang", "tank",
            "tans", "tapa", "tape", "taps", "tare", "tarn", "taro", "tarp", "tars", "tart",
            "task", "tate", "tats", "taut", "taxi", "teak", "teal", "team", "tear", "teas",
            "teat", "tech", "teds", "teed", "teem", "teen", "tees", "tele", "temp", "tend",
            "tens", "tent", "text", "thaw", "thee", "thin", "thud", "thug", "tick", "tics",
            "tide", "tidy", "tied", "tier", "ties", "tiff", "tike", "tile", "till", "tilt",
            "tine", "ting", "tins", "tint", "tiny", "tips", "tire", "tits", "toad", "toby",
            "tods", "toea", "toed", "toes", "toff", "tofu", "toga", "togs", "toil", "toke",
            "toll", "tomb", "tome", "toms", "tone", "tong", "tons", "tony", "tool", "toot",
            "tops", "tore", "torn", "toro", "tors", "tort", "tory", "toss", "tost", "tote",
            "tots", "tour", "tout", "town", "tows", "toys", "tram", "trap", "tray", "tree",
            "trek", "trey", "trig", "trim", "trio", "trip", "trod", "trot", "trow", "troy",
            "tsar", "tuba", "tube", "tubs", "tuck", "tufa", "tuff", "tuft", "tugs", "tule",
            "tums", "tuna", "tune", "tuns", "turd", "turf", "turk", "tusk", "tuts", "tutu",
            "twas", "twee", "twig", "twin", "twit", "twos", "tyke", "type", "typo", "tyro",
            "tzar", "ugly", "ulna", "undo", "unit", "unto", "upas", "updo", "upon", "urea",
            "urge", "uric", "urns", "used", "user", "vail", "vain", "vale", "vamp", "vane",
            "vans", "vary", "vase", "vast", "vats", "veal", "veep", "veer", "veil", "vein",
            "veld", "vend", "vent", "verb", "very", "vest", "veto", "vets", "vial", "vibe",
            "vice", "vide", "vied", "vies", "view", "vile", "vill", "vine", "vino", "viol",
            "visa", "vise", "viva", "vive", "void", "vole", "volt", "vote", "vows", "wade",
            "wadi", "wads", "waft", "wage", "wags", "waif", "wail", "wait", "wake", "wale",
            "wall", "wand", "wane", "want", "ward", "ware", "warm", "warn", "warp", "wars",
            "wart", "wary", "wash", "wasp", "wast", "watt", "wave", "wavy", "wawl", "waxy",
            "ways", "weak", "weal", "wean", "wear", "webs", "weds", "weed", "weld", "well",
            "welt", "wend", "wens", "wept", "were", "west", "wets", "wham", "whap", "what",
            "whee", "when", "whet", "whew", "whey", "whig", "whim", "whin", "whip", "whir",
            "whit", "whiz", "whoa", "whom", "whop", "whys", "wick", "wide", "wild", "wile",
            "will", "wilt", "wily", "wimp", "wind", "wine", "wing", "wink", "wino", "wins",
            "winy", "wipe", "wire", "wiry", "wise", "wisp", "wist", "wite", "with", "wits",
            "wive", "woad", "woes", "woke", "woks", "wold", "wolf", "womb", "wonk", "wons",
            "wont", "wood", "woof", "wool", "woos", "wops", "wore", "worm", "worn", "wort",
            "wots", "wove", "wows", "wrap", "wren", "writ", "wuss", "xyst", "yack", "yaks",
            "yams", "yank", "yaps", "yard", "yare", "yarn", "yawl", "yawn", "yawp", "yaws",
            "yeah", "year", "yeas", "yegg", "yell", "yelp", "yens", "yeps", "yerk", "yeti",
            "yews", "yids", "yins", "yipe", "yips", "yird", "yobs", "yock", "yodh", "yods",
            "yoga", "yogh", "yogi", "yoke", "yoks", "yolk", "yond", "yoni", "yore", "your",
            "yous", "yowl", "yows", "yuan", "yuca", "yuck", "yuks", "yule", "yups", "yurt",
            "zags", "zany", "zaps", "zeal", "zebu", "zeds", "zees", "zens", "zest", "zeta",
            "zigs", "zinc", "zing", "zips", "ziti", "zits", "zoea", "zone", "zonk", "zoom",
            "zoon", "zoos", "zori", "zouk",
            // Additional crisp 5-10 letter vocabulary words
            "abide", "abyss", "acorn", "adept", "adobe", "aegis", "agate", "agile", "aisle",
            "amber", "amble", "amend", "amity", "ample", "angel", "angle", "angst", "ankle",
            "annex", "anvil", "aorta", "aphid", "apple", "apron", "arbor", "ardor", "arena",
            "argue", "arise", "armor", "aroma", "array", "arrow", "arson", "artsy", "ascot",
            "ashen", "aside", "askew", "aspen", "assay", "asset", "atlas", "atoll", "atone",
            "attic", "audio", "audit", "auger", "aught", "augur", "aural", "avail", "avert",
            "avian", "avoid", "await", "awake", "award", "aware", "awash", "awful", "axial",
            "axiom", "azure", "bacon", "badge", "badly", "bagel", "banjo", "barge", "baron",
            "basalt", "basil", "basin", "basis", "batch", "baton", "bayou", "beach", "beady",
            "beast", "beech", "beget", "begin", "beige", "belch", "belle", "belly", "below",
            "bench", "beret", "berry", "berth", "beset", "bevel", "bezel", "bible", "bicep",
            "biddy", "bilge", "binge", "bingo", "biome", "birch", "birth", "bison", "black",
            "blade", "blame", "bland", "blank", "blare", "blast", "blaze", "bleak", "bleat",
            "bleed", "bleep", "blend", "bless", "blimp", "blind", "blink", "bliss", "blitz",
            "bloat", "block", "bloke", "blond", "blood", "bloom", "blown", "bluff", "blunt",
            "blurb", "blurt", "blush", "board", "boast", "bogey", "bogus", "bongo", "bonus",
            "booth", "boost", "borax", "borne", "bosom", "botch", "bough", "bound", "bowel",
            "bower", "brace", "braid", "brain", "brake", "brand", "brash", "brass", "brave",
            "bravo", "brawl", "brawn", "bread", "break", "breed", "briar", "bribe", "brick",
            "bride", "brief", "brine", "bring", "brink", "briny", "brisk", "broad", "broil",
            "broke", "brood", "brook", "broom", "broth", "brown", "brunt", "brush", "brute",
            "budge", "buggy", "bugle", "build", "bulge", "bulky", "bully", "bunch", "bunny",
            "burly", "burnt", "burst", "buxom", "buyer", "bylaw", "cabal", "cabin", "cable",
            "cacao", "cache", "cacti", "caddy", "cadet", "cadre", "cairn", "camel", "cameo",
            "canal", "candy", "canny", "canoe", "canon", "caper", "carat", "cargo", "carol",
            "carry", "carve", "caste", "catch", "cater", "caulk", "cause", "cavil", "cease",
            "cedar", "chafe", "chaff", "chain", "chair", "chalk", "champ", "chant", "chaos",
            "chard", "charm", "chart", "chase", "chasm", "cheap", "cheat", "check", "cheek",
            "cheer", "chess", "chest", "chick", "chide", "chief", "child", "chili", "chill",
            "chime", "china", "chirp", "chock", "choir", "choke", "chord", "chore", "chose",
            "chuck", "chump", "chunk", "churn", "chute", "cider", "cigar", "cinch", "circa",
            "civic", "civil", "clack", "claim", "clamp", "clang", "clank", "clash", "clasp",
            "class", "clean", "clear", "cleat", "cleft", "clerk", "click", "cliff", "climb",
            "cling", "clink", "cloak", "clock", "clone", "close", "cloth", "cloud", "clout",
            "clove", "clown", "cluck", "clump", "clung", "coach", "coast", "cobra", "cocoa",
            "colon", "comet", "comic", "comma", "conch", "condo", "conic", "coral", "corer",
            "corny", "couch", "cough", "count", "coupe", "court", "coven", "cover", "covet",
            "covey", "cower", "coyly", "crack", "craft", "cramp", "crane", "crank", "crash",
            "crass", "crate", "crave", "crawl", "craze", "crazy", "creak", "cream", "credo",
            "creed", "creek", "creep", "creme", "crepe", "crept", "cress", "crest", "crick",
            "cried", "crier", "crime", "crimp", "crisp", "croak", "crock", "crone", "crony",
            "crook", "cross", "croup", "crowd", "crown", "crude", "cruel", "crumb", "crump",
            "crush", "crust", "crypt", "cubic", "cumin", "curio", "curly", "curry", "curse",
            "curve", "curvy", "cutie", "cyber", "cycle", "cynic", "daddy", "daily", "dairy",
            "daisy", "dally", "dance", "dandy", "datum", "daunt", "dealt", "death", "debar",
            "debit", "debug", "debut", "decal", "decay", "decor", "decoy", "decry", "defer",
            "deign", "deity", "delay", "delta", "delve", "demon", "demur", "denim", "dense",
            "depot", "depth", "derby", "deter", "detox", "deuce", "devil", "diary", "dicey",
            "digit", "dilly", "dimly", "diner", "dingo", "dingy", "diode", "dirge", "dirty",
            "disco", "ditch", "ditto", "ditty", "diver", "dizzy", "dodge", "dodgy", "dogma",
            "doing", "dolly", "donor", "donut", "dopey", "doubt", "dough", "dowdy", "dowel",
            "downy", "dowry", "dozen", "draft", "drain", "drake", "drama", "drank", "drape",
            "drawl", "drawn", "dread", "dream", "dress", "dried", "drier", "drift", "drill",
            "drink", "drive", "droit", "droll", "drone", "drool", "droop", "dross", "drove",
            "drown", "druid", "drunk", "dryer", "dryly", "duchy", "dully", "dummy", "dumpy",
            "dunce", "dusky", "dusty", "dutch", "duvet", "dwarf", "dwell", "dwelt", "dying",
            "eager", "eagle", "early", "earth", "easel", "eaten", "eater", "ebony", "eclat",
            "edict", "edify", "eerie", "egret", "eight", "eject", "eking", "elate", "elbow",
            "elder", "elect", "elegy", "elfin", "elide", "elite", "elope", "elude", "email",
            "embed", "ember", "emcee", "empty", "enact", "endow", "enema", "enemy", "enjoy",
            "ennui", "ensue", "enter", "entry", "envoy", "epoch", "epoxy", "equal", "equip",
            "erase", "erect", "erode", "error", "erupt", "essay", "ester", "ether", "ethic",
            "ethos", "etude", "evade", "event", "every", "evict", "evoke", "exact", "exalt",
            "excel", "exert", "exile", "exist", "expel", "extol", "extra", "exult", "eying",
            "fable", "facet", "faint", "fairy", "faith", "false", "fancy", "fanny", "farce",
            "fatal", "fatty", "fault", "fauna", "favor", "feast", "fecal", "feign", "fella",
            "felon", "femme", "femur", "fence", "feral", "ferry", "fetal", "fetch", "fetid",
            "fetus", "fever", "fewer", "fiber", "fibre", "ficus", "field", "fiend", "fiery",
            "fifth", "fifty", "fight", "filer", "filet", "filly", "filmy", "filth", "final",
            "finch", "finer", "first", "fishy", "fixer", "fizzy", "fjord", "flack", "flail",
            "flair", "flake", "flaky", "flame", "flank", "flare", "flash", "flask", "fleck",
            "fleet", "flesh", "flick", "flier", "fling", "flint", "flirt", "float", "flock",
            "flood", "floor", "flora", "floss", "flour", "flout", "flown", "fluff", "fluid",
            "fluke", "flume", "flung", "flunk", "flush", "flute", "flyer", "foamy", "focal",
            "focus", "foggy", "foist", "folio", "folly", "foray", "force", "forge", "forgo",
            "forte", "forth", "forty", "forum", "found", "foyer", "frail", "frame", "frank",
            "fraud", "freak", "freed", "freer", "fresh", "friar", "fried", "frill", "frisk",
            "fritz", "frock", "frond", "front", "frost", "froth", "frown", "froze", "fruit",
            "fudge", "fugue", "fully", "fungi", "funky", "funny", "furor", "furry", "fussy",
            "fuzzy", "gaffe", "gaily", "gamer", "gamma", "gamut", "gassy", "gaudy", "gauge",
            "gaunt", "gauze", "gavel", "gawky", "gayer", "gayly", "gazer", "gecko", "geeky",
            "geese", "genie", "genre", "ghost", "ghoul", "giant", "giddy", "gipsy", "girly",
            "girth", "given", "giver", "glade", "gland", "glare", "glass", "glaze", "gleam",
            "glean", "glide", "glint", "gloat", "globe", "gloom", "glory", "gloss", "glove",
            "glyph", "gnash", "gnome", "godly", "going", "golem", "golly", "gonad", "goner",
            "goody", "gooey", "goofy", "goose", "gorge", "gouge", "gourd", "grace", "grade",
            "graft", "grail", "grain", "grand", "grant", "grape", "graph", "grasp", "grass",
            "grate", "grave", "gravy", "graze", "great", "greed", "green", "greet", "grief",
            "grill", "grime", "grimy", "grind", "gripe", "groan", "groin", "groom", "grope",
            "gross", "group", "grout", "grove", "growl", "grown", "gruel", "gruff", "grunt",
            "guard", "guava", "guess", "guest", "guide", "guild", "guile", "guilt", "guise",
            "gulch", "gully", "gumbo", "gummy", "guppy", "gusto", "gusty", "gypsy", "habit",
            "hairy", "halve", "handy", "happy", "hardy", "harem", "harpy", "harry", "harsh",
            "haste", "hasty", "hatch", "hater", "haunt", "haute", "haven", "havoc", "hazel",
            "heady", "heard", "heart", "heath", "heave", "heavy", "hedge", "hefty", "heist",
            "helix", "hello", "hence", "heron", "hilly", "hinge", "hippo", "hippy", "hitch",
            "hoard", "hobby", "hoist", "holly", "homer", "honey", "honor", "horde", "horny",
            "horse", "hotel", "hotly", "hound", "house", "hovel", "hover", "howdy", "human",
            "humid", "humor", "humph", "humus", "hunch", "hunky", "hurry", "husky", "hussy",
            "hutch", "hydro", "hyena", "hymen", "hyper", "icily", "icing", "ideal", "idiom",
            "idiot", "idler", "idyll", "igloo", "iliac", "image", "imbue", "impel", "imply",
            "inane", "inbox", "incur", "index", "inept", "inert", "infer", "ingot", "inlay",
            "inlet", "inner", "input", "inter", "intro", "ionic", "irate", "irony", "islet",
            "issue", "itchy", "ivory", "jaunt", "jazzy", "jelly", "jerky", "jetty", "jewel",
            "jiffy", "joint", "joist", "joker", "jolly", "joust", "judge", "juice", "juicy",
            "jumbo", "jumpy", "junta", "junto", "juror", "kappa", "karma", "kayak", "kebab",
            "khaki", "kinky", "kiosk", "kitty", "knack", "knave", "knead", "kneed", "kneel",
            "knelt", "knife", "knock", "knoll", "known", "koala", "krill", "label", "labor",
            "laden", "ladle", "lager", "lance", "lanky", "lapel", "lapse", "large", "larva",
            "lasso", "latch", "later", "lathe", "latte", "laugh", "layer", "leach", "leafy",
            "leaky", "leant", "leapt", "learn", "lease", "leash", "least", "leave", "ledge",
            "leech", "leery", "lefty", "legal", "leggy", "lemon", "lemur", "leper", "level",
            "lever", "libel", "liege", "light", "liken", "lilac", "limbo", "limit", "linen",
            "liner", "lingo", "lipid", "lithe", "liver", "livid", "llama", "loamy", "loath",
            "lobby", "local", "locus", "lodge", "lofty", "logic", "login", "loopy", "loose",
            "lorry", "loser", "louse", "lousy", "lover", "lower", "lowly", "loyal", "lucid",
            "lucky", "lumen", "lumpy", "lunar", "lunch", "lunge", "lupus", "lurch", "lurid",
            "lusty", "lying", "lymph", "lynch", "lyric", "macaw", "macho", "macro", "madam",
            "madly", "mafia", "magic", "magma", "maize", "major", "maker", "mambo", "mamma",
            "mammy", "manga", "mange", "mango", "mangy", "mania", "manic", "manly", "manor",
            "maple", "march", "marry", "marsh", "mason", "masse", "match", "matey", "mauve",
            "maxim", "maybe", "mayor", "mealy", "meant", "meaty", "mecca", "medal", "media",
            "medic", "melee", "melon", "mercy", "merge", "merit", "merry", "metal", "meter",
            "metro", "micro", "midge", "midst", "might", "milky", "mimic", "mince", "miner",
            "minim", "minor", "minty", "minus", "mirth", "miser", "missy", "mocha", "modal",
            "model", "modem", "mogul", "moist", "molar", "moldy", "money", "month", "moody",
            "moose", "moral", "moron", "morph", "mossy", "motel", "motif", "motor", "motto",
            "moult", "mound", "mount", "mourn", "mouse", "mouth", "mover", "movie", "mower",
            "mucky", "mucus", "muddy", "mulch", "mummy", "munch", "mural", "murky", "mushy",
            "music", "musky", "musty", "myrrh", "nadir", "naive", "nanny", "nasal", "nasty",
            "natal", "naval", "navel", "needy", "neigh", "nerdy", "nerve", "never", "newer",
            "newly", "nicer", "niche", "niece", "night", "ninja", "ninny", "ninth", "noble",
            "nobly", "noise", "noisy", "nomad", "noose", "north", "nosey", "notch", "novel",
            "nudge", "nurse", "nutty", "nylon", "nymph", "oaken", "obese", "occur", "ocean",
            "octal", "octet", "odder", "oddly", "offal", "offer", "often", "olden", "older",
            "olive", "ombre", "omega", "onion", "onset", "opera", "opine", "opium", "optic",
            "orbit", "order", "organ", "other", "otter", "ought", "ounce", "outdo", "outer",
            "outgo", "ovary", "ovate", "overt", "ovine", "ovoid", "owing", "owner", "oxide",
            "ozone", "paddy", "pagan", "paint", "paler", "palsy", "panel", "panic", "pansy",
            "papal", "paper", "parer", "parka", "parry", "parse", "party", "pasta", "paste",
            "pasty", "patch", "patio", "patsy", "patty", "pause", "payee", "payer", "peace",
            "peach", "pearl", "pecan", "pedal", "penal", "pence", "penne", "penny", "perch",
            "peril", "perky", "pesky", "pesto", "petal", "petty", "phase", "phone", "phony",
            "photo", "piano", "picky", "piece", "piety", "piggy", "pilot", "pinch", "piney",
            "pinky", "pinto", "piper", "pique", "pitch", "pithy", "pivot", "pixel", "pixie",
            "pizza", "place", "plaid", "plain", "plait", "plane", "plank", "plant", "plate",
            "plaza", "plead", "pleat", "plied", "plier", "pluck", "plumb", "plume", "plump",
            "plunk", "plush", "poesy", "point", "poise", "poker", "polar", "polka", "polyp",
            "pooch", "poppy", "porch", "poser", "posit", "posse", "pouch", "pound", "pouty",
            "power", "prank", "prawn", "preen", "press", "price", "prick", "pride", "pried",
            "prime", "primo", "print", "prior", "prism", "privy", "prize", "probe", "prone",
            "prong", "proof", "prose", "proud", "prove", "prowl", "proxy", "prude", "prune",
            "psalm", "pubic", "pudgy", "puffy", "pulpy", "pulse", "punch", "pupal", "pupil",
            "puppy", "puree", "purer", "purge", "purse", "pushy", "putty", "pygmy", "quack",
            "quail", "quake", "qualm", "quark", "quart", "quash", "quasi", "queen", "queer",
            "quell", "query", "quest", "queue", "quick", "quiet", "quill", "quilt", "quirk",
            "quite", "quota", "quote", "quoth", "rabbi", "rabid", "racer", "radar", "radii",
            "radio", "rainy", "raise", "rajah", "rally", "ralph", "ramen", "ranch", "randy",
            "range", "rapid", "rarer", "raspy", "ratio", "ratty", "raven", "rayon", "razor",
            "reach", "react", "ready", "realm", "rearm", "rebar", "rebel", "rebus", "rebut",
            "recap", "recur", "recut", "reedy", "refer", "refit", "regal", "rehab", "reign",
            "relax", "relay", "relic", "remit", "renal", "renew", "repay", "repel", "reply",
            "rerun", "reset", "resin", "retch", "retro", "retry", "reuse", "revel", "revue",
            "rhino", "rhyme", "rider", "ridge", "rifle", "right", "rigid", "rigor", "rinse",
            "ripen", "riper", "risen", "riser", "risky", "rival", "river", "rivet", "roach",
            "roast", "robin", "robot", "rocky", "rodeo", "roger", "rogue", "roomy", "roost",
            "rotor", "rouge", "rough", "round", "rouse", "route", "rover", "rowdy", "rower",
            "royal", "ruddy", "ruder", "rugby", "ruler", "rumba", "rumor", "rupee", "rural",
            "rusty", "sadly", "safer", "saint", "salad", "sally", "salon", "salsa", "salty",
            "salve", "salvo", "sandy", "saner", "sappy", "sassy", "satin", "satyr", "sauce",
            "saucy", "sauna", "saute", "savor", "savoy", "savvy", "scald", "scale", "scalp",
            "scaly", "scamp", "scant", "scare", "scarf", "scary", "scene", "scent", "scion",
            "scoff", "scold", "scone", "scoop", "scope", "score", "scorn", "scour", "scout",
            "scowl", "scram", "scrap", "scree", "screw", "scrub", "scrum", "scuba", "sedan",
            "seedy", "segue", "seize", "semen", "sense", "sepia", "serif", "serum", "serve",
            "setup", "seven", "sever", "sewer", "shack", "shade", "shady", "shaft", "shake",
            "shaky", "shale", "shall", "shalt", "shame", "shank", "shape", "shard", "share",
            "shark", "sharp", "shave", "shawl", "shear", "sheen", "sheep", "sheer", "sheet",
            "sheik", "shelf", "shell", "shied", "shift", "shine", "shiny", "shire", "shirk",
            "shirt", "shoal", "shock", "shone", "shook", "shoot", "shore", "shorn", "short",
            "shout", "shove", "shown", "showy", "shrew", "shrub", "shrug", "shuck", "shunt",
            "shush", "shyly", "siege", "sieve", "sight", "sigma", "silky", "silly", "since",
            "sinew", "singe", "siren", "sissy", "sixth", "sixty", "skate", "skier", "skiff",
            "skill", "skimp", "skirt", "skulk", "skull", "skunk", "slack", "slain", "slang",
            "slant", "slash", "slate", "sleek", "sleep", "sleet", "slept", "slice", "slick",
            "slide", "slime", "slimy", "sling", "slink", "sloop", "slope", "slosh", "sloth",
            "slump", "slung", "slunk", "slurp", "slush", "slyly", "smack", "small", "smart",
            "smash", "smear", "smell", "smelt", "smile", "smirk", "smite", "smith", "smock",
            "smoke", "smoky", "smote", "snack", "snail", "snake", "snaky", "snare", "snarl",
            "sneak", "sneer", "snide", "sniff", "snipe", "snoop", "snore", "snort", "snout",
            "snowy", "snuck", "snuff", "soapy", "sober", "soggy", "solar", "solid", "solve",
            "sonar", "sonic", "sooth", "sooty", "sorry", "sound", "south", "sower", "space",
            "spade", "spank", "spare", "spark", "spasm", "spawn", "speak", "spear", "speck",
            "speed", "spell", "spelt", "spend", "spent", "sperm", "spice", "spicy", "spied",
            "spiel", "spike", "spiky", "spill", "spilt", "spine", "spiny", "spire", "spite",
            "splat", "split", "spoil", "spoke", "spoof", "spook", "spool", "spoon", "spore",
            "sport", "spout", "spray", "spree", "sprig", "spunk", "spurn", "spurt", "squad",
            "squat", "squib", "stack", "staff", "stage", "staid", "stain", "stair", "stake",
            "stale", "stalk", "stall", "stamp", "stand", "stank", "stare", "stark", "start",
            "stash", "state", "stave", "stead", "steak", "steal", "steam", "steed", "steel",
            "steep", "steer", "stein", "stern", "stick", "stiff", "still", "stilt", "sting",
            "stink", "stint", "stock", "stoic", "stoke", "stole", "stomp", "stone", "stony",
            "stood", "stool", "stoop", "store", "stork", "storm", "story", "stout", "stove",
            "strap", "straw", "stray", "strip", "strut", "stuck", "study", "stuff", "stump",
            "stung", "stunk", "stunt", "style", "suave", "sugar", "suing", "suite", "sulky",
            "sully", "sumac", "sunny", "super", "surer", "surge", "surly", "sushi", "swami",
            "swamp", "swarm", "swash", "swath", "swear", "sweat", "sweep", "sweet", "swell",
            "swept", "swift", "swill", "swine", "swing", "swirl", "swish", "swoon", "swoop",
            "sword", "swore", "sworn", "swung", "synod", "syrup", "tabby", "table", "taboo",
            "tacit", "tacky", "taffy", "taint", "taken", "taker", "tally", "talon", "tamer",
            "tango", "tangy", "taper", "tapir", "tardy", "tarot", "taste", "tasty", "tatty",
            "taunt", "tawny", "teach", "teary", "tease", "teddy", "teeth", "tempo", "tenet",
            "tenor", "tense", "tenth", "tepee", "tepid", "terra", "terse", "testy", "thank",
            "theft", "their", "theme", "there", "these", "theta", "thick", "thief", "thigh",
            "thing", "think", "third", "thong", "thorn", "those", "three", "threw", "throb",
            "throw", "thrum", "thumb", "thump", "thyme", "tiara", "tibia", "tidal", "tiger",
            "tight", "tilde", "timer", "timid", "tipsy", "titan", "tithe", "title", "toast",
            "today", "toddy", "token", "tonal", "tonga", "tonic", "tooth", "topaz", "topic",
            "torch", "torso", "torus", "total", "totem", "touch", "tough", "towel", "tower",
            "toxic", "toxin", "trace", "track", "tract", "trade", "trail", "train", "trait",
            "tramp", "trash", "trawl", "tread", "treat", "trend", "triad", "trial", "tribe",
            "trice", "trick", "tried", "tripe", "trite", "troll", "troop", "trope", "trout",
            "trove", "truce", "truck", "truer", "truly", "trump", "trunk", "truss", "trust",
            "truth", "tryst", "tubal", "tuber", "tulip", "tulle", "tumor", "tunic", "turbo",
            "tutor", "twang", "tweak", "tweed", "tweet", "twice", "twine", "twirl", "twist",
            "twixt", "tying", "udder", "ulcer", "ultra", "umbra", "uncle", "uncut", "under",
            "undid", "undue", "unfed", "unfit", "unify", "union", "unite", "unity", "unlit",
            "unmet", "unset", "untie", "until", "unwed", "unzip", "upper", "upset", "urban",
            "urine", "usage", "usher", "using", "usual", "usurp", "utile", "utter", "vague",
            "valet", "valid", "valor", "value", "valve", "vapid", "vapor", "vault", "vaunt",
            "vegan", "venom", "venue", "verge", "verse", "verso", "verve", "vicar", "video",
            "vigil", "vigor", "villa", "vinyl", "viola", "viper", "viral", "virus", "visit",
            "visor", "vista", "vital", "vivid", "vixen", "vocal", "vodka", "vogue", "voice",
            "voila", "vomit", "voter", "vouch", "vowel", "vying", "wacky", "wafer", "wager",
            "wagon", "waist", "waive", "waltz", "warty", "waste", "watch", "water", "waver",
            "waxen", "weary", "weave", "wedge", "weedy", "weigh", "weird", "welch", "welsh",
            "wench", "whack", "whale", "wharf", "wheat", "wheel", "whelp", "where", "which",
            "whiff", "while", "whine", "whiny", "whirl", "whisk", "white", "whole", "whoop",
            "whose", "widen", "wider", "widow", "width", "wield", "wight", "willy", "wimpy",
            "wince", "winch", "windy", "wiser", "wispy", "witch", "witty", "woken", "woman",
            "women", "woody", "wooer", "wooly", "woozy", "wordy", "world", "worry", "worse",
            "worst", "worth", "would", "wound", "woven", "wrack", "wrath", "wreak", "wreck",
            "wrest", "wring", "wrist", "write", "wrong", "wrote", "wrung", "wryly", "yacht",
            "yearn", "yeast", "yield", "young", "youth", "zebra", "zesty", "zonal"
        )
    }
}
