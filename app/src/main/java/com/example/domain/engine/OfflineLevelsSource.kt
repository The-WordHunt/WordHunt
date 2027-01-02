package com.example.domain.engine

import android.content.Context
import com.example.data.remote.cdn.CdnPackManager
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import java.util.Random
import java.util.zip.GZIPInputStream

/**
 * Loader for Campaign Levels (1..10,000).
 *
 * 1) Checks the live CDN batch pack ([CdnPackManager]) first so published data-repo updates
 *    take effect immediately (local SHA-verified `.json.gz` cache or online download).
 *
 * 2) Falls back to bundled `app/src/main/assets/levels/` (v2 Batch 1: Animals) when offline
 *    or if the CDN pack is unavailable:
 *      - `level_0001.txt` (or `level_1.txt`)
 *      - `level_0001.txt.gz` (or `level_1.txt.gz`)
 *    Line 1 is treated as the Headline/Title if it is <= 14 words without terminal punctuation;
 *    all remaining lines form the body paragraphs.
 *
 * 3) Final guaranteed fallback: deterministically generates unique, non-repeating offline dummy
 *    editorial passages matching the exact power-curve word count for that level
 *    (1,000 words at Level 1 -> 20,000 words at Level 10,000).
 */
class OfflineLevelsSource(
    private val context: Context?,
    private val cdnPackManager: CdnPackManager? = null
) {
    constructor(context: Context) : this(context = context, cdnPackManager = null)

    suspend fun loadLevelPassage(level: Int): PassageDocument = withContext(Dispatchers.IO) {
        OfflineLexicon.ensureLoaded(context)
        val safeLevel = level.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
        val targetWordCount = LevelSpec.offlineCampaignWordCount(safeLevel)

        // Layer 1: CDN batch pack (SHA-verified local cache or live download).
        val cdnCandidate = runCatching {
            cdnPackManager?.getOrFetchCampaignLevel(safeLevel)
        }.getOrNull()
        if (cdnCandidate != null) {
            return@withContext cdnCandidate
        }

        // Layer 2: Bundled APK assets/levels/ offline fallback (v2 Batch 1: Animals).
        val assetCandidate = tryReadFromAssetsFolder(safeLevel, targetWordCount)
        if (assetCandidate != null) {
            return@withContext assetCandidate
        }

        // Layer 3: guaranteed deterministic fallback.
        generateDummyOfflinePassage(safeLevel, targetWordCount)
    }

    private fun tryReadFromAssetsFolder(level: Int, targetWordCount: Int): PassageDocument? {
        val assetContext = context ?: return null
        val padded = String.format(Locale.US, "%04d", level)
        val candidates = listOf(
            "levels/level_$padded.txt" to false,
            "levels/level_$level.txt" to false,
            "levels/level_$padded.txt.gz" to true,
            "levels/level_$level.txt.gz" to true
        )

        for ((assetPath, isGzip) in candidates) {
            val rawText = runCatching {
                assetContext.assets.open(assetPath).use { rawStream ->
                    val stream = if (isGzip) GZIPInputStream(rawStream) else rawStream
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                }
            }.getOrNull() ?: continue

            val lines = rawText.replace("\r\n", "\n").lines()
            val firstNonBlankIdx = lines.indexOfFirst { it.isNotBlank() }
            if (firstNonBlankIdx == -1) continue

            val firstLine = lines[firstNonBlankIdx].trim()
            val hasHeadline = firstLine.split(Regex("\\s+")).size <= 14 &&
                !firstLine.endsWith(".") &&
                !firstLine.endsWith("!") &&
                !firstLine.endsWith("?")

            val title = if (hasHeadline) firstLine else "Edition No. $level"
            val bodyRaw = if (hasHeadline) {
                lines.drop(firstNonBlankIdx + 1).joinToString("\n")
            } else {
                rawText
            }

            val cleaned = TextCleaner.cleanLevelPassage(bodyRaw, maxWords = targetWordCount.coerceAtLeast(1000))
            val actualWords = TextCleaner.countWords(cleaned)
            if (actualWords >= 80) {
                return PassageDocument(
                    id = "offline_asset_lv_$level",
                    title = title,
                    subtitle = "Level $level · $actualWords words · Offline File",
                    source = PassageSource.OFFLINE_LEVEL,
                    theme = PassageTheme.MIXED,
                    cleanedBody = cleaned,
                    wordCount = actualWords
                )
            }
        }
        return null
    }

    companion object {

        fun generateDummyOfflinePassage(level: Int, targetWords: Int): PassageDocument {
            val safeLevel = level.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            val seed = safeLevel.toLong() * 2654435761L + 97L
            val rng = Random(seed)

            val track = dummyTracks[safeLevel % dummyTracks.size]
            val headlinePrefix = headlinePrefixes[rng.nextInt(headlinePrefixes.size)]
            val city = dispatchCities[rng.nextInt(dispatchCities.size)]
            val decade = 1860 + rng.nextInt(155)
            val title = "$headlinePrefix ${track.titleNoun} of $city"

            val paragraphBuilders = StringBuilder()
            var generatedWords = 0
            var paragraphIndex = 0

            while (generatedWords < targetWords) {
                if (paragraphIndex > 0) paragraphBuilders.append("\n\n")
                val paraSentencesCount = 4 + rng.nextInt(3)
                val paraBuilder = StringBuilder()

                for (s in 0 until paraSentencesCount) {
                    val sentence = buildUniqueSentence(rng, track, city, decade, paragraphIndex, s)
                    if (paraBuilder.isNotEmpty()) paraBuilder.append(' ')
                    paraBuilder.append(sentence)
                    generatedWords += countApproxWords(sentence)
                    if (generatedWords >= targetWords + 18) break
                }
                paragraphBuilders.append(paraBuilder)
                paragraphIndex++
            }

            val finalBody = paragraphBuilders.toString().trim()
            val exactCount = TextCleaner.countWords(finalBody)

            return PassageDocument(
                id = "offline_dummy_lv_${safeLevel}_${track.theme.name.lowercase()}",
                title = title,
                subtitle = "Level $safeLevel · $exactCount words · Dummy Edition",
                source = PassageSource.OFFLINE_LEVEL,
                theme = track.theme,
                cleanedBody = finalBody,
                wordCount = exactCount
            )
        }

        private fun countApproxWords(text: String): Int {
            var count = 0
            var inWord = false
            for (ch in text) {
                if (ch.isWhitespace()) {
                    inWord = false
                } else if (!inWord) {
                    inWord = true
                    count++
                }
            }
            return count
        }

        private fun buildUniqueSentence(
            rng: Random,
            track: DummyTrack,
            city: String,
            decade: Int,
            paraIdx: Int,
            sentIdx: Int
        ): String {
            val subject = track.subjects[rng.nextInt(track.subjects.size)]
            val verb = verbs[rng.nextInt(verbs.size)]
            val adj1 = adjectives[rng.nextInt(adjectives.size)]
            val adj2 = adjectives[rng.nextInt(adjectives.size)]
            val noun = track.objects[rng.nextInt(track.objects.size)]
            val contextNoun = track.settings[rng.nextInt(track.settings.size)]
            val detail = details[rng.nextInt(details.size)]
            val adverb = adverbs[rng.nextInt(adverbs.size)]

            return when ((paraIdx + sentIdx + rng.nextInt(4)) % 5) {
                0 -> "Across the $adj1 $contextNoun of $city, $subject $adverb $verb a $adj2 $noun $detail."
                1 -> "Since $decade, archival chronicles from $city record how $subject $verb every $adj1 $noun inside the $contextNoun."
                2 -> "Observers near the $contextNoun noticed that a $adj2 $noun often remained $adj1 even when $subject $verb $detail."
                3 -> "By examining each $adj1 $noun carefully, $subject $verb fresh patterns linking $city with the surrounding $contextNoun $detail."
                else -> "Although quiet corridors of the $contextNoun kept older records hidden, $subject $adverb $verb the $adj2 $noun $detail."
            }
        }

        private data class DummyTrack(
            val titleNoun: String,
            val theme: PassageTheme,
            val subjects: List<String>,
            val objects: List<String>,
            val settings: List<String>
        )

        private val dummyTracks = listOf(
            DummyTrack(
                titleNoun = "Observatory Chronicles",
                theme = PassageTheme.ASTRONOMY,
                subjects = listOf("astronomers", "celestial surveyors", "meridian cartographers", "nighttime scholars", "optics engineers"),
                objects = listOf("spectrometer", "parabolic mirror", "nebula filament", "binary starlight", "orbital almanac", "brass astrolabe"),
                settings = listOf("observatory dome", "mountain plateau", "telescopic gallery", "celestial vault", "southern horizon")
            ),
            DummyTrack(
                titleNoun = "Botanical Dispatches",
                theme = PassageTheme.BIOLOGY,
                subjects = listOf("field botanists", "marine biologists", "coastal naturalists", "forest curators", "ecological teams"),
                objects = listOf("phosphorescent algae", "fossilized fern", "nectar specimen", "mangrove lattice", "coral silhouette", "botanical ledger"),
                settings = listOf("glass conservatory", "tidal estuary", "alpine meadow", "rainforest canopy", "tidal sanctuary")
            ),
            DummyTrack(
                titleNoun = "Harbor Manuscripts",
                theme = PassageTheme.HISTORY,
                subjects = listOf("maritime historians", "harbor chroniclers", "archival restorers", "expedition scribes", "museum stewards"),
                objects = listOf("bronze compass", "carved medallion", "nautical parchment", "terracotta amphora", "copper barometer", "chronometer"),
                settings = listOf("stone shipyard", "coastal citadel", "merchants exchange", "harbor lighthouse", "ancient breakwater")
            ),
            DummyTrack(
                titleNoun = "Typography Workshops",
                theme = PassageTheme.TECHNOLOGY,
                subjects = listOf("master punchcutters", "letterpress printers", "editorial typesetters", "digital machinists", "craft engineers"),
                objects = listOf("galley matrix", "broadsheet headline", "cast-iron cylinder", "caliper scale", "inked roller", "engraved plate"),
                settings = listOf("composing room", "printmakers foundry", "editorial pressroom", "drafting studio", "mechanical archive")
            ),
            DummyTrack(
                titleNoun = "Library Notebooks",
                theme = PassageTheme.LITERATURE,
                subjects = listOf("night librarians", "wandering essayists", "bookbinders", "literary detectives", "stationery collectors"),
                objects = listOf("leatherfolio", "amber lantern", "marginalia clue", "telegram envelope", "scarlet ribbon", "watermarked folio"),
                settings = listOf("oak reading room", "arched gallery", "clocktower study", "courtyard pavilion", "bookshop annex")
            ),
            DummyTrack(
                titleNoun = "Highland Surveys",
                theme = PassageTheme.WORLD,
                subjects = listOf("geological teams", "bridge architects", "tunnel surveyors", "highland cartographers", "glacier guides"),
                objects = listOf("brass theodolite", "limestone stratum", "acoustic sensor", "masonry arch", "crystalline ridge", "surveyor tripod"),
                settings = listOf("granite viaduct", "northern fjord", "desert saltflat", "subterranean vault", "limestone canyon")
            )
        )

        private val headlinePrefixes = listOf(
            "Notes on the",
            "Weekend Folio:",
            "Special Report —",
            "Archival Dispatch:",
            "Morning Ledger —",
            "Broadsheet Essay:"
        )

        private val dispatchCities = listOf(
            "Madras", "Calcutta", "Edinburgh", "Lisbon", "Valparaiso",
            "Kyoto", "Alexandria", "Trieste", "Prague", "Montevideo",
            "Reykjavik", "Bombay", "Florence", "Samarkand", "Zurich"
        )

        private val verbs = listOf(
            "documented", "preserved", "measured", "reconstructed", "uncovered",
            "illuminated", "calibrated", "translated", "catalogued", "navigated",
            "examined", "verified", "strengthened", "protected", "charted"
        )

        private val adverbs = listOf(
            "patiently", "quietly", "systematically", "accurately", "carefully",
            "steadily", "deliberately", "methodically", "repeatedly", "precisely"
        )

        private val adjectives = listOf(
            "weathered", "intricate", "luminous", "forgotten", "resilient",
            "elaborate", "fragile", "timeless", "crystalline", "subterranean",
            "radiant", "austere", "handcrafted", "unwavering", "measured",
            "verdant", "solitary", "distinguished", "harmonious", "enduring"
        )

        private val details = listOf(
            "before winter storms arrived",
            "during early morning inspections",
            "with remarkable precision and restraint",
            "across successive generations of readers",
            "despite decades of quiet neglect",
            "beneath shifting seasonal light",
            "according to surviving ledger notes",
            "while mapping long-abandoned routes",
            "for tomorrow's public exhibition",
            "without disturbing fragile foundations"
        )
    }
}
