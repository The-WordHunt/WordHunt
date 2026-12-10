package com.example.domain.engine

import com.example.domain.model.WordClueKind
import java.util.Locale

enum class VocabRarity(val tier: Int, val label: String) {
    COMMON(1, "Common"),
    STANDARD(2, "Standard"),
    RARE_LITERARY(3, "Literary")
}

data class LexiconEntry(
    val word: String,
    val rarity: VocabRarity,
    val synonym: String? = null,
    val antonym: String? = null,
    val definition: String? = null,
    val rhyme: String? = null
)

/**
 * Compact 100% offline thesaurus, dictionary, rhyme, and vocabulary-rarity index.
 * Guarantees SYNONYM, ANTONYM, DEFINITION, and RHYME clues work reliably offline in Levels mode
 * and provides frequency-tier rarity scoring without any network dependency.
 */
object OfflineLexicon {

    private val entries: Map<String, LexiconEntry> by lazy { buildEntries() }
    private val commonWordSet: Set<String> by lazy { buildCommonWordSet() }
    private val literaryWordSet: Set<String> by lazy { buildLiteraryWordSet() }

    fun entryFor(normalizedWord: String): LexiconEntry? {
        return entries[normalizedWord.lowercase(Locale.ROOT)]
    }

    fun rarityOf(normalizedWord: String): VocabRarity {
        val norm = normalizedWord.lowercase(Locale.ROOT)
        entries[norm]?.let { return it.rarity }
        if (norm in commonWordSet) return VocabRarity.COMMON
        if (norm in literaryWordSet) return VocabRarity.RARE_LITERARY
        return when {
            norm.length >= 10 -> VocabRarity.RARE_LITERARY
            norm.length <= 5 -> VocabRarity.COMMON
            else -> VocabRarity.STANDARD
        }
    }

    fun supportsClueKindOffline(normalizedWord: String, kind: WordClueKind): Boolean {
        val entry = entryFor(normalizedWord)
        return when (kind) {
            WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.JUMBLED, WordClueKind.CONTEXT -> true
            WordClueKind.SYNONYM -> entry?.synonym != null
            WordClueKind.ANTONYM -> entry?.antonym != null
            WordClueKind.DEFINITION -> entry?.definition != null
            WordClueKind.RHYME -> entry?.rhyme != null
        }
    }

    fun resolveOfflineClue(normalizedWord: String, kind: WordClueKind): Pair<WordClueKind, String>? {
        val entry = entryFor(normalizedWord) ?: return null
        val len = normalizedWord.length
        return when (kind) {
            WordClueKind.SYNONYM -> entry.synonym?.let {
                WordClueKind.SYNONYM to "Similar to \"${it.replaceFirstChar(Char::uppercaseChar)}\" ($len)"
            } ?: entry.definition?.let {
                WordClueKind.DEFINITION to "$it ($len)"
            }
            WordClueKind.ANTONYM -> entry.antonym?.let {
                WordClueKind.ANTONYM to "Opposite of \"${it.replaceFirstChar(Char::uppercaseChar)}\" ($len)"
            } ?: entry.synonym?.let {
                WordClueKind.SYNONYM to "Similar to \"${it.replaceFirstChar(Char::uppercaseChar)}\" ($len)"
            }
            WordClueKind.DEFINITION -> entry.definition?.let {
                WordClueKind.DEFINITION to "$it ($len)"
            }
            WordClueKind.RHYME -> entry.rhyme?.let {
                WordClueKind.RHYME to "Rhymes with \"${it.replaceFirstChar(Char::uppercaseChar)}\" ($len)"
            } ?: entry.definition?.let {
                WordClueKind.DEFINITION to "$it ($len)"
            }
            else -> null
        }
    }

    private fun e(
        w: String,
        r: VocabRarity,
        syn: String? = null,
        ant: String? = null,
        def: String? = null,
        rhyme: String? = null
    ) = LexiconEntry(w, r, syn, ant, def, rhyme)

    private fun buildEntries(): Map<String, LexiconEntry> {
        val list = listOf(
            // Common / Everyday Vocabulary (Tier 1)
            e("ancient", VocabRarity.COMMON, "archaic", "modern", "belonging to the very distant past"),
            e("bright", VocabRarity.COMMON, "radiant", "dim", "giving out or reflecting strong light", "flight"),
            e("careful", VocabRarity.COMMON, "cautious", "reckless", "making sure to avoid danger or error"),
            e("carefully", VocabRarity.COMMON, "cautiously", "carelessly", "in a deliberate way that avoids mistakes"),
            e("changed", VocabRarity.COMMON, "altered", "preserved", "made or became different over time", "arranged"),
            e("coastal", VocabRarity.COMMON, "littoral", "inland", "located along or near a sea shore"),
            e("compass", VocabRarity.COMMON, "guide", null, "magnetized needle device used for navigation"),
            e("created", VocabRarity.COMMON, "crafted", "destroyed", "brought something new into existence", "stated"),
            e("crystal", VocabRarity.COMMON, "quartz", null, "clear mineral solid with symmetrical faces"),
            e("darkness", VocabRarity.COMMON, "gloom", "brightness", "the partial or total absence of light"),
            e("decades", VocabRarity.COMMON, "eras", null, "periods lasting ten consecutive years"),
            e("desert", VocabRarity.COMMON, "wasteland", "oasis", "arid region receiving very little rainfall"),
            e("distant", VocabRarity.COMMON, "remote", "nearby", "far away in space or time"),
            e("hidden", VocabRarity.COMMON, "concealed", "visible", "kept out of sight or hard to notice"),
            e("garden", VocabRarity.COMMON, "orchard", null, "cultivated plot used to grow flowers or plants"),
            e("gentle", VocabRarity.COMMON, "mild", "harsh", "having a soft, calm, or tender quality"),
            e("glacier", VocabRarity.COMMON, "icefield", null, "slowly moving river of dense compressed ice"),
            e("golden", VocabRarity.COMMON, "gilded", null, "shining with the warm color of gold"),
            e("granite", VocabRarity.COMMON, "stone", null, "very hard speckled igneous rock"),
            e("harbor", VocabRarity.COMMON, "haven", null, "sheltered coastal waters where ships anchor"),
            e("harvest", VocabRarity.COMMON, "yield", "famine", "season or act of gathering ripe crops"),
            e("history", VocabRarity.COMMON, "chronicle", null, "record and study of past human events"),
            e("island", VocabRarity.COMMON, "atoll", "mainland", "tract of land surrounded completely by water"),
            e("journey", VocabRarity.COMMON, "voyage", null, "act of traveling from one place to another"),
            e("lantern", VocabRarity.COMMON, "beacon", null, "portable lamp inside a protective glass case"),
            e("library", VocabRarity.COMMON, "archive", null, "room or building holding books for reading"),
            e("machine", VocabRarity.COMMON, "engine", null, "apparatus using power to perform mechanical work"),
            e("meadow", VocabRarity.COMMON, "pasture", null, "open field covered chiefly in grass and wildflowers"),
            e("mirror", VocabRarity.COMMON, "glass", null, "polished surface reflecting a clear image"),
            e("mountain", VocabRarity.COMMON, "peak", "valley", "large natural elevation rising sharply above land"),
            e("mystery", VocabRarity.COMMON, "enigma", "clarity", "something puzzling that resists easy explanation"),
            e("narrow", VocabRarity.COMMON, "slender", "broad", "having small width compared to length", "arrow"),
            e("native", VocabRarity.COMMON, "indigenous", "foreign", "associated with a place by birth or origin"),
            e("natural", VocabRarity.COMMON, "organic", "artificial", "existing in nature rather than made by craft"),
            e("needle", VocabRarity.COMMON, "pointer", null, "slender pointed metal pin or indicator"),
            e("ocean", VocabRarity.COMMON, "sea", null, "vast expanse of salt water covering Earth"),
            e("palace", VocabRarity.COMMON, "citadel", "cottage", "grand official residence of a ruler"),
            e("patient", VocabRarity.COMMON, "tolerant", "impatient", "able to wait calmly without annoyance"),
            e("patiently", VocabRarity.COMMON, "calmly", "hastily", "enduring delay without losing composure"),
            e("pattern", VocabRarity.COMMON, "motif", "chaos", "repeated decorative or logical arrangement"),
            e("planet", VocabRarity.COMMON, "world", null, "large celestial body orbiting around a star"),
            e("protected", VocabRarity.COMMON, "guarded", "exposed", "kept safe from harm or damage"),
            e("quietly", VocabRarity.COMMON, "silently", "loudly", "making very little or no audible sound"),
            e("records", VocabRarity.COMMON, "archives", null, "written accounts preserved as evidence"),
            e("remain", VocabRarity.COMMON, "endure", "vanish", "continue to exist in the same state"),
            e("remained", VocabRarity.COMMON, "stayed", "departed", "continued to stay behind after change"),
            e("remote", VocabRarity.COMMON, "isolated", "central", "far removed from populated centers"),
            e("river", VocabRarity.COMMON, "stream", null, "large natural flowing watercourse", "shiver"),
            e("seasons", VocabRarity.COMMON, "quarters", null, "four yearly divisions marked by weather"),
            e("secret", VocabRarity.COMMON, "covert", "public", "kept deliberately hidden from others"),
            e("shadow", VocabRarity.COMMON, "shade", "glare", "dark area cast when light is blocked"),
            e("shelter", VocabRarity.COMMON, "refuge", "exposure", "structure giving protection from weather"),
            e("silent", VocabRarity.COMMON, "mute", "noisy", "free from any sound or noise"),
            e("silver", VocabRarity.COMMON, "argent", null, "shiny gray-white precious metal"),
            e("simple", VocabRarity.COMMON, "plain", "complex", "easily understood without difficulty"),
            e("steady", VocabRarity.COMMON, "constant", "erratic", "firmly fixed and not shaking or wavering", "ready"),
            e("steadily", VocabRarity.COMMON, "evenly", "fitfully", "in a regular and continuous manner"),
            e("stones", VocabRarity.COMMON, "boulders", null, "hard solid nonmetallic mineral matter", "bones"),
            e("storms", VocabRarity.COMMON, "tempests", "calms", "violent weather with strong wind and rain"),
            e("stream", VocabRarity.COMMON, "brook", null, "small narrow river flowing steadily", "dream"),
            e("summer", VocabRarity.COMMON, "midyear", "winter", "warmest season between spring and autumn"),
            e("surface", VocabRarity.COMMON, "exterior", "interior", "outermost or uppermost boundary layer"),
            e("temple", VocabRarity.COMMON, "shrine", null, "building devoted to sacred worship"),
            e("timber", VocabRarity.COMMON, "lumber", null, "wood prepared for building and carpentry"),
            e("tunnel", VocabRarity.COMMON, "passage", null, "underground passageway dug through earth"),
            e("valley", VocabRarity.COMMON, "basin", "ridge", "low land nestled between hills or mountains"),
            e("vessel", VocabRarity.COMMON, "craft", null, "large boat or hollow container"),
            e("village", VocabRarity.COMMON, "hamlet", "metropolis", "small rural settlement smaller than a town"),
            e("winter", VocabRarity.COMMON, "frosttime", "summer", "coldest season of the year"),
            e("wooden", VocabRarity.COMMON, "timbered", "metallic", "made wholly or partly from wood"),

            // Standard / Editorial Vocabulary (Tier 2)
            e("accurately", VocabRarity.STANDARD, "precisely", "falsely", "in an exact way free from error"),
            e("acoustic", VocabRarity.STANDARD, "auditory", "silent", "relating to sound or the sense of hearing"),
            e("almanac", VocabRarity.STANDARD, "calendar", null, "annual book listing tides, stars, and events"),
            e("alpine", VocabRarity.STANDARD, "montane", "lowland", "relating to high snow-capped mountains"),
            e("amber", VocabRarity.STANDARD, "ochre", null, "warm honey-colored fossilized tree resin"),
            e("archive", VocabRarity.STANDARD, "repository", null, "collection of historical documents or records"),
            e("archival", VocabRarity.STANDARD, "recorded", "ephemeral", "preserved as historical documentation"),
            e("arched", VocabRarity.STANDARD, "vaulted", "flat", "curved overhead like a bridge span"),
            e("arrived", VocabRarity.STANDARD, "reached", "departed", "came to the end of a journey"),
            e("austere", VocabRarity.STANDARD, "spartan", "ornate", "severe, plain, and free of luxury"),
            e("barometer", VocabRarity.STANDARD, "gauge", null, "instrument measuring atmospheric pressure"),
            e("beacon", VocabRarity.STANDARD, "lighthouse", null, "guiding signal fire or flashing coastal light"),
            e("botanical", VocabRarity.STANDARD, "floral", null, "relating to plants and plant science"),
            e("broadsheet", VocabRarity.STANDARD, "gazette", "tabloid", "large-format printed newspaper sheet"),
            e("calibrated", VocabRarity.STANDARD, "adjusted", "skewed", "measured and tuned against a standard scale"),
            e("caliper", VocabRarity.STANDARD, "divider", null, "hinged tool measuring narrow thickness or gap"),
            e("canopy", VocabRarity.STANDARD, "awning", null, "high leafy roof formed by forest treetops"),
            e("canyon", VocabRarity.STANDARD, "gorge", "plateau", "deep gorge carved by water between cliffs"),
            e("captured", VocabRarity.STANDARD, "seized", "released", "recorded or caught firmly"),
            e("carved", VocabRarity.STANDARD, "sculpted", null, "cut carefully to shape wood or stone"),
            e("catalogued", VocabRarity.STANDARD, "indexed", "scattered", "listed systematically in an ordered register"),
            e("celestial", VocabRarity.STANDARD, "astral", "terrestrial", "belonging to the sky or outer space"),
            e("charted", VocabRarity.STANDARD, "mapped", "unexplored", "plotted carefully onto a map or diagram"),
            e("chronicle", VocabRarity.STANDARD, "annal", null, "factual written account arranged in time order"),
            e("chronicles", VocabRarity.STANDARD, "annals", null, "historical records listed year by year"),
            e("citadel", VocabRarity.STANDARD, "fortress", "ruin", "elevated stronghold protecting a city"),
            e("collapse", VocabRarity.STANDARD, "caving", "ascent", "sudden falling inward or breaking down"),
            e("composed", VocabRarity.STANDARD, "crafted", "disordered", "calmly assembled or written"),
            e("confirm", VocabRarity.STANDARD, "verify", "disprove", "establish the truth or certainty of"),
            e("conserved", VocabRarity.STANDARD, "preserved", "wasted", "protected carefully from loss or decay"),
            e("constant", VocabRarity.STANDARD, "steady", "variable", "occurring continuously over a span of time"),
            e("corridors", VocabRarity.STANDARD, "hallways", null, "long narrow passages inside a building"),
            e("courtyard", VocabRarity.STANDARD, "quadrangle", null, "unroofed area enclosed by walls or wings"),
            e("curators", VocabRarity.STANDARD, "keepers", null, "custodians overseeing museum collections"),
            e("cylinder", VocabRarity.STANDARD, "drum", null, "solid figure with straight parallel sides and circular ends"),
            e("decipher", VocabRarity.STANDARD, "decode", "obscure", "succeed in interpreting unclear writing"),
            e("deliberately", VocabRarity.STANDARD, "intentionally", "accidentally", "done consciously and without haste"),
            e("detective", VocabRarity.STANDARD, "sleuth", null, "investigator who solves mysteries from clues"),
            e("discoveries", VocabRarity.STANDARD, "findings", null, "things learned or observed for the first time"),
            e("distinguished", VocabRarity.STANDARD, "eminent", "obscure", "commanding respect through excellence"),
            e("disturbing", VocabRarity.STANDARD, "unsettling", "soothing", "interfering with calm or orderly arrangement"),
            e("documented", VocabRarity.STANDARD, "recorded", "omitted", "supported and logged with written evidence"),
            e("drafting", VocabRarity.STANDARD, "sketching", null, "preparing detailed technical drawings"),
            e("ecological", VocabRarity.STANDARD, "environmental", null, "concerning relations between organisms and habitat"),
            e("editorial", VocabRarity.STANDARD, "journalistic", null, "relating to preparation of written publications"),
            e("elaborate", VocabRarity.STANDARD, "ornate", "simple", "involving many carefully arranged parts"),
            e("emerging", VocabRarity.STANDARD, "rising", "fading", "becoming visible or coming into prominence"),
            e("enduring", VocabRarity.STANDARD, "lasting", "fleeting", "continuing or surviving over a long period"),
            e("engraved", VocabRarity.STANDARD, "etched", null, "cut or carved neatly into a hard surface"),
            e("envelope", VocabRarity.STANDARD, "sleeve", null, "folded paper cover used to seal a letter"),
            e("examined", VocabRarity.STANDARD, "inspected", "ignored", "studied closely to inspect details"),
            e("exhibition", VocabRarity.STANDARD, "showcase", null, "public display of curated works or artifacts"),
            e("expedition", VocabRarity.STANDARD, "quest", null, "organized journey undertaken for exploration"),
            e("faint", VocabRarity.STANDARD, "dim", "vivid", "barely perceptible to sight or hearing", "paint"),
            e("filament", VocabRarity.STANDARD, "thread", null, "slender threadlike fiber or glowing strand"),
            e("fjord", VocabRarity.STANDARD, "inlet", null, "long narrow deep sea inlet bordered by steep cliffs"),
            e("forgotten", VocabRarity.STANDARD, "overlooked", "remembered", "no longer kept in memory or attention"),
            e("fossilized", VocabRarity.STANDARD, "petrified", "living", "turned into stone impressions over ages"),
            e("foundry", VocabRarity.STANDARD, "smeltery", null, "workshop where metal is melted and cast"),
            e("fragile", VocabRarity.STANDARD, "delicate", "sturdy", "easily broken, snapped, or damaged"),
            e("gallery", VocabRarity.STANDARD, "corridor", null, "long balcony or room exhibiting artworks"),
            e("generations", VocabRarity.STANDARD, "lineages", null, "successive waves of people born around the same era"),
            e("geological", VocabRarity.STANDARD, "earthbound", null, "relating to the structure and rocks of Earth"),
            e("handcrafted", VocabRarity.STANDARD, "artisan", "mass-made", "shaped skillfully by hand rather than factory"),
            e("harmonious", VocabRarity.STANDARD, "balanced", "discordant", "forming a pleasing and consistent whole"),
            e("horizon", VocabRarity.STANDARD, "skyline", null, "distant line where earth seems to meet the sky"),
            e("illuminated", VocabRarity.STANDARD, "lit", "darkened", "brightened with light or clear explanation"),
            e("infrared", VocabRarity.STANDARD, "thermal", null, "invisible heat radiation beyond red light"),
            e("inspections", VocabRarity.STANDARD, "audits", null, "careful checks of condition or quality"),
            e("instruments", VocabRarity.STANDARD, "devices", null, "precision tools used for scientific work"),
            e("intricate", VocabRarity.STANDARD, "complex", "plain", "very detailed with closely interwoven parts"),
            e("landscape", VocabRarity.STANDARD, "terrain", null, "visible features across an expanse of land"),
            e("lattice", VocabRarity.STANDARD, "grid", null, "crossed wooden or metal framework pattern"),
            e("ledger", VocabRarity.STANDARD, "register", null, "bound book of financial or archival entries"),
            e("lighthouse", VocabRarity.STANDARD, "beacon", null, "coastal tower guiding ships with a rotating beam"),
            e("limestone", VocabRarity.STANDARD, "chalkstone", null, "pale sedimentary rock rich in calcium"),
            e("luminous", VocabRarity.STANDARD, "glowing", "murky", "emitting steady soft light even in darkness"),
            e("mangrove", VocabRarity.STANDARD, "wetland", null, "tropical coastal tree rooted in salty tides"),
            e("manuscript", VocabRarity.STANDARD, "scroll", "print", "document written by hand before printing"),
            e("maritime", VocabRarity.STANDARD, "naval", "inland", "connected with seafaring and ocean trade"),
            e("masonry", VocabRarity.STANDARD, "brickwork", null, "stonework built carefully by skilled builders"),
            e("measured", VocabRarity.STANDARD, "steady", "hasty", "marked by careful restraint and exactness"),
            e("mechanical", VocabRarity.STANDARD, "geared", "manual", "operated by moving gears and linkages"),
            e("medallion", VocabRarity.STANDARD, "emblem", null, "round decorative metal plaque or pendant"),
            e("meridian", VocabRarity.STANDARD, "longitude", null, "imaginary north-south line across the globe"),
            e("methodically", VocabRarity.STANDARD, "orderly", "chaotically", "following a systematic step-by-step plan"),
            e("molecular", VocabRarity.STANDARD, "atomic", null, "relating to tiny bonded groups of atoms"),
            e("nautical", VocabRarity.STANDARD, "seafaring", "landlocked", "pertaining to sailors, ships, or navigation"),
            e("navigated", VocabRarity.STANDARD, "steered", "drifted", "planned and directed a safe course"),
            e("nebula", VocabRarity.STANDARD, "starcloud", null, "vast interstellar cloud of glowing dust and gas"),
            e("nectar", VocabRarity.STANDARD, "sap", null, "sweet liquid produced inside blossoms"),
            e("neglect", VocabRarity.STANDARD, "abandonment", "care", "state of being left uncared for"),
            e("notebook", VocabRarity.STANDARD, "journal", null, "bound pad of paper for jotting observations"),
            e("observatory", VocabRarity.STANDARD, "lookout", null, "domed building housing astronomical telescopes"),
            e("observers", VocabRarity.STANDARD, "watchers", null, "people watching and noting events carefully"),
            e("orbital", VocabRarity.STANDARD, "revolving", null, "following a curved path around a body"),
            e("parabolic", VocabRarity.STANDARD, "curved", "straight", "shaped like a symmetrical bowl focusing light"),
            e("parchment", VocabRarity.STANDARD, "vellum", null, "stiff prepared writing sheet used in antiquity"),
            e("pavilion", VocabRarity.STANDARD, "gazebo", null, "open airy building set in a courtyard or park"),
            e("planetary", VocabRarity.STANDARD, "cosmic", null, "pertaining to worlds orbiting a sun"),
            e("plateau", VocabRarity.STANDARD, "mesa", "trench", "broad flat area of elevated high ground"),
            e("precisely", VocabRarity.STANDARD, "exactly", "vaguely", "with exact accuracy and sharp attention"),
            e("precision", VocabRarity.STANDARD, "exactness", "sloppiness", "quality of being exact and repeatable"),
            e("preserved", VocabRarity.STANDARD, "kept", "ruined", "maintained intact in original condition"),
            e("radiant", VocabRarity.STANDARD, "shining", "dull", "sending out bright warmth or clear light"),
            e("rainforest", VocabRarity.STANDARD, "jungle", "tundra", "dense evergreen forest watered by heavy rain"),
            e("reconstructed", VocabRarity.STANDARD, "restored", "demolished", "built again from surviving clues and fragments"),
            e("remarkably", VocabRarity.STANDARD, "notably", "ordinarily", "in a striking way worthy of special notice"),
            e("resilient", VocabRarity.STANDARD, "tough", "brittle", "able to recover quickly from hardship or strain"),
            e("restraint", VocabRarity.STANDARD, "control", "excess", "calm self-control avoiding extremes"),
            e("ribbon", VocabRarity.STANDARD, "sash", null, "narrow woven strip used for binding or tying"),
            e("routes", VocabRarity.STANDARD, "paths", null, "established courses taken between destinations"),
            e("sanctuary", VocabRarity.STANDARD, "haven", "hazard", "protected place offering peace and safety"),
            e("scarlet", VocabRarity.STANDARD, "crimson", null, "brilliant bright red color"),
            e("scholars", VocabRarity.STANDARD, "academics", null, "specialists devoted to deep study"),
            e("seasonal", VocabRarity.STANDARD, "periodic", "perpetual", "varying regularly with times of the year"),
            e("sensitive", VocabRarity.STANDARD, "receptive", "numb", "capable of detecting subtle small changes"),
            e("shipyard", VocabRarity.STANDARD, "dockyard", null, "waterside yard where vessels are built or repaired"),
            e("solitary", VocabRarity.STANDARD, "lone", "crowded", "existing alone without companions"),
            e("specimen", VocabRarity.STANDARD, "sample", null, "individual example collected for scientific study"),
            e("spectra", VocabRarity.STANDARD, "rainbows", null, "bands of separated colors emitted by light"),
            e("starlight", VocabRarity.STANDARD, "gleam", null, "faint cool glow reaching Earth from distant stars"),
            e("stationery", VocabRarity.STANDARD, "paperware", null, "fine writing paper, ink, and envelopes"),
            e("stewards", VocabRarity.STANDARD, "wardens", null, "caretakers responsible for protecting property"),
            e("strengthened", VocabRarity.STANDARD, "fortified", "weakened", "made stronger and more durable"),
            e("successive", VocabRarity.STANDARD, "consecutive", "isolated", "following immediately one after another"),
            e("surviving", VocabRarity.STANDARD, "remaining", "extinct", "continuing to endure through long change"),
            e("systematically", VocabRarity.STANDARD, "orderly", "randomly", "done according to an organized method"),
            e("telescope", VocabRarity.STANDARD, "spyglass", null, "optical instrument magnifying distant celestial objects"),
            e("telescopic", VocabRarity.STANDARD, "zoomed", null, "able to reveal distant objects in fine detail"),
            e("telegram", VocabRarity.STANDARD, "cable", null, "urgent message sent rapidly over telegraph wire"),
            e("timeless", VocabRarity.STANDARD, "eternal", "dated", "unaffected by the passage of years"),
            e("transits", VocabRarity.STANDARD, "passages", null, "crossings of one body across another's face"),
            e("translated", VocabRarity.STANDARD, "rendered", null, "expressed the meaning of text in another tongue"),
            e("tripod", VocabRarity.STANDARD, "stand", null, "three-legged frame supporting a camera or scope"),
            e("uncovered", VocabRarity.STANDARD, "revealed", "buried", "brought hidden facts or artifacts to light"),
            e("unwavering", VocabRarity.STANDARD, "steadfast", "fickle", "steady, resolute, and never faltering"),
            e("verified", VocabRarity.STANDARD, "confirmed", "refuted", "checked and proven to be accurate"),
            e("verdant", VocabRarity.STANDARD, "lush", "barren", "green and rich with thriving vegetation"),
            e("voyage", VocabRarity.STANDARD, "crossing", null, "long journey made by sea or space"),
            e("weathered", VocabRarity.STANDARD, "worn", "pristine", "textured or faded by long exposure to air and rain"),

            // Rare & Literary Vocabulary (Tier 3)
            e("ambiguous", VocabRarity.RARE_LITERARY, "unclear", "explicit", "open to more than one possible interpretation"),
            e("amphora", VocabRarity.RARE_LITERARY, "urn", null, "tall two-handled ancient storage jar"),
            e("annex", VocabRarity.RARE_LITERARY, "wing", null, "smaller structure joined onto a main building"),
            e("astrolabe", VocabRarity.RARE_LITERARY, "sextant", null, "ancient brass disc used to measure star altitude"),
            e("bioluminescence", VocabRarity.RARE_LITERARY, "glow", null, "natural cold light produced by living organisms"),
            e("breakwater", VocabRarity.RARE_LITERARY, "seawall", null, "stone barrier sheltering a harbor from heavy waves"),
            e("cartographer", VocabRarity.RARE_LITERARY, "mapmaker", null, "specialist who draws accurate geographical charts"),
            e("cartographers", VocabRarity.RARE_LITERARY, "mapmakers", null, "craftspeople who survey and draw detailed maps"),
            e("cartography", VocabRarity.RARE_LITERARY, "mapping", null, "art and science of creating maps"),
            e("chronometer", VocabRarity.RARE_LITERARY, "timepiece", null, "precision clock built to keep time at sea"),
            e("clandestine", VocabRarity.RARE_LITERARY, "secretive", "open", "kept strictly secret or done covertly"),
            e("conservatory", VocabRarity.RARE_LITERARY, "greenhouse", null, "glass-roofed room sheltering delicate plants"),
            e("cryptography", VocabRarity.RARE_LITERARY, "ciphers", null, "art of writing and solving secret codes"),
            e("crystalline", VocabRarity.RARE_LITERARY, "glassy", "cloudy", "clear, faceted, and structured like quartz"),
            e("ephemeral", VocabRarity.RARE_LITERARY, "fleeting", "eternal", "lasting for only a very brief moment"),
            e("estuary", VocabRarity.RARE_LITERARY, "mouth", null, "tidal mouth where a freshwater river meets the sea"),
            e("exoplanet", VocabRarity.RARE_LITERARY, "world", null, "planet orbiting a star outside our solar system"),
            e("folio", VocabRarity.RARE_LITERARY, "volume", null, "large folded sheet or stately bound book"),
            e("galley", VocabRarity.RARE_LITERARY, "tray", null, "metal tray holding lines of handset printing type"),
            e("marginalia", VocabRarity.RARE_LITERARY, "annotations", null, "handwritten notes scribbled along book margins"),
            e("metropolis", VocabRarity.RARE_LITERARY, "city", "hamlet", "chief bustling capital city of a region"),
            e("optics", VocabRarity.RARE_LITERARY, "lenses", null, "branch of physics studying light and lenses"),
            e("phosphorescent", VocabRarity.RARE_LITERARY, "glowing", "dark", "emitting lingering light after absorbing energy"),
            e("photosynthesis", VocabRarity.RARE_LITERARY, "synthesis", null, "process by which plants turn sunlight into food"),
            e("punchcutters", VocabRarity.RARE_LITERARY, "engravers", null, "artisans carving steel letter dies for type"),
            e("quantum", VocabRarity.RARE_LITERARY, "discrete", null, "smallest indivisible packet of physical energy"),
            e("saltflat", VocabRarity.RARE_LITERARY, "playa", null, "level desert expanse crusted in evaporated salt"),
            e("silhouette", VocabRarity.RARE_LITERARY, "outline", null, "dark solid profile seen against bright light"),
            e("spectrometer", VocabRarity.RARE_LITERARY, "analyzer", null, "instrument measuring wavelengths across a spectrum"),
            e("stratum", VocabRarity.RARE_LITERARY, "layer", null, "horizontal band of sedimentary rock or soil"),
            e("subterranean", VocabRarity.RARE_LITERARY, "underground", "aerial", "existing or built beneath the earth's surface"),
            e("supernova", VocabRarity.RARE_LITERARY, "starburst", null, "cataclysmic bright explosion ending a massive star"),
            e("theodolite", VocabRarity.RARE_LITERARY, "transit", null, "precision surveying instrument for measuring angles"),
            e("typesetters", VocabRarity.RARE_LITERARY, "compositors", null, "specialists arranging metal or digital type on pages"),
            e("typography", VocabRarity.RARE_LITERARY, "lettering", null, "craft of arranging typefaces cleanly on a page"),
            e("vault", VocabRarity.RARE_LITERARY, "chamber", null, "arched stone ceiling or secure underground room"),
            e("viaduct", VocabRarity.RARE_LITERARY, "aqueduct", null, "long multi-arched bridge crossing a deep valley"),
            e("watermarked", VocabRarity.RARE_LITERARY, "stamped", "blank", "marked with a faint translucent pattern inside paper")
        )
        return list.associateBy { it.word }
    }

    private fun buildCommonWordSet(): Set<String> = setOf(
        "across", "after", "again", "against", "always", "animal", "answer", "around", "arrive",
        "autumn", "balance", "basket", "beauty", "become", "before", "behind", "believe", "beside",
        "beyond", "bigger", "border", "bottom", "branch", "breath", "bridge", "bright", "broken",
        "brother", "building", "button", "camera", "candle", "carpet", "castle", "center", "change",
        "circle", "clever", "climate", "coffee", "collect", "colors", "coming", "common", "compare",
        "control", "corner", "correct", "cotton", "country", "couple", "course", "create", "credit",
        "current", "custom", "danger", "decade", "decide", "deeply", "degree", "design", "detail",
        "direct", "doctor", "dollar", "double", "driver", "during", "earth", "easily", "eastern",
        "effect", "effort", "energy", "engine", "enough", "entire", "escape", "events", "every",
        "family", "famous", "father", "figure", "finger", "finish", "flight", "flower", "follow",
        "forest", "forget", "former", "friend", "future", "garden", "gather", "gentle", "glance",
        "global", "golden", "ground", "growth", "handle", "happen", "health", "height", "hidden",
        "higher", "honest", "horror", "hungry", "impact", "import", "income", "inside", "intend",
        "invent", "invest", "island", "jacket", "joined", "journal", "keeper", "kitchen", "knight",
        "ladder", "leader", "length", "lesson", "letter", "listen", "little", "living", "locked",
        "lonely", "lovely", "market", "master", "matter", "member", "memory", "mental", "method",
        "middle", "mirror", "mobile", "modern", "moment", "monkey", "mother", "motion", "moving",
        "museum", "narrow", "nation", "nature", "nearly", "needle", "normal", "notice", "number",
        "object", "office", "opened", "orange", "orders", "origin", "others", "output", "palace",
        "parent", "passed", "people", "period", "person", "phrase", "picked", "planet", "player",
        "please", "plenty", "pocket", "policy", "polite", "portal", "poster", "powder", "prefer",
        "pretty", "prince", "prison", "profit", "proper", "public", "purple", "puzzle", "quietly",
        "rather", "reader", "really", "reason", "record", "reduce", "reform", "regard", "region",
        "remain", "remove", "repair", "repeat", "report", "rescue", "result", "return", "reveal",
        "review", "reward", "rhythm", "ribbon", "rocket", "runner", "safety", "sample", "school",
        "screen", "search", "season", "second", "secret", "select", "senior", "series", "settle",
        "severe", "shadow", "shared", "sheets", "shield", "shining", "shower", "signal", "silent",
        "silver", "simple", "simply", "single", "sister", "sketch", "sleepy", "slowly", "smooth",
        "social", "source", "speech", "spirit", "spoken", "spread", "spring", "square", "stable",
        "stages", "stairs", "static", "status", "steady", "stolen", "stores", "stream", "street",
        "stress", "strict", "strike", "string", "strong", "struck", "studio", "submit", "sudden",
        "suffer", "summer", "supply", "surely", "survey", "switch", "symbol", "system", "tables",
        "talent", "target", "taught", "temple", "tender", "thanks", "theory", "things", "thread",
        "thrown", "ticket", "timber", "timing", "tissue", "toward", "tracks", "travel", "treaty",
        "trends", "trials", "tribes", "turned", "twelve", "unique", "united", "unless", "unlike",
        "update", "useful", "valley", "values", "varied", "vessel", "victim", "vision", "visits",
        "visual", "voices", "volume", "voters", "wander", "wanted", "warmth", "wealth", "weapon",
        "weekly", "weight", "whilst", "widely", "window", "winner", "winter", "within", "wonder",
        "wooden", "worker", "worthy", "writer", "yellow", "younger"
    )

    private fun buildLiteraryWordSet(): Set<String> = setOf(
        "aberration", "abyssal", "accolade", "acrimony", "admonish", "aesthetic", "alchemy",
        "allegory", "altruism", "amalgam", "ambergris", "ameliorate", "anachronism", "anomalous",
        "antiquity", "aperture", "aphelion", "apocrypha", "arcane", "archipelago", "arduous",
        "artifact", "ascetic", "asymmetry", "atrophy", "auspicious", "avarice", "azimuth",
        "bastion", "behemoth", "bellwether", "benevolent", "bifurcate", "blanching", "brevity",
        "bucolic", "burnished", "cadence", "calamity", "calligraphy", "candor", "capricious",
        "cascade", "cataclysm", "catalyst", "catharsis", "cavalcade", "celerity", "centrifugal",
        "chasm", "chiaroscuro", "chimera", "chivalry", "chromatic", "cipher", "circadian",
        "citadel", "clandestine", "clemency", "coalesce", "cogent", "colloquial", "compendium",
        "concentric", "conduit", "conjecture", "connoisseur", "constellation", "contemplation",
        "contraband", "convergence", "convoluted", "corollary", "corroborate", "cosmology",
        "covenant", "crepuscular", "cryptic", "culminate", "curvilinear", "cynicism", "dearth",
        "deciduous", "decorum", "deferential", "delineate", "demarcation", "denouement",
        "deposition", "desolation", "despotism", "detritus", "diaphanous", "dichotomy", "didactic",
        "diffident", "diligence", "diminutive", "disparate", "disseminate", "dissonance",
        "diurnal", "divergent", "dogmatic", "dormant", "dystopian", "ebullient", "eccentric",
        "eclectic", "edifice", "effervescent", "effigy", "egalitarian", "egregious", "elegiac",
        "elicit", "eloquence", "elucidate", "emanate", "embargo", "embroider", "eminent",
        "empirical", "emulate", "enclave", "encomium", "encroach", "endemic", "enervate",
        "engender", "enigma", "enmity", "ensemble", "entomology", "ephemeral", "epicurean",
        "epilogue", "epiphany", "equanimity", "equinox", "equivocal", "eradicate", "erudite",
        "esoteric", "ethereal", "etymology", "euphemism", "evanescent", "exacerbate", "excavate",
        "exemplar", "exhort", "exodus", "expedient", "explicit", "extant", "extrapolate",
        "facetious", "fallacy", "fastidious", "fathom", "fatuous", "feasible", "feigned",
        "felicity", "fervent", "fissure", "flamboyant", "fluctuate", "forbearance", "formidable",
        "fortuitous", "fractious", "frivolous", "frugality", "fulcrum", "furtive", "galleon",
        "garrulous", "genesis", "geomancy", "glacial", "grandeur", "gregarious", "halcyon",
        "harbinger", "haughty", "hegemony", "heraldic", "hermetic", "heterogeneous", "hierarchy",
        "hinterland", "homogeneous", "hyperbole", "iconoclast", "idiosyncrasy", "ignominious",
        "illicit", "immutable", "impartial", "impeccable", "impecunious", "impetuous",
        "implacable", "implicit", "impromptu", "impunity", "inadvertent", "incandescent",
        "incessant", "incipient", "incisive", "incongruous", "incorrigible", "incredulous",
        "indefatigable", "indigenous", "indigent", "indolent", "ineffable", "inevitable",
        "inexorable", "infallible", "ingenuous", "inherent", "inimical", "iniquity", "innocuous",
        "inscrutable", "insidious", "insipid", "insolent", "insular", "intangible", "interloper",
        "interminable", "intractable", "intransigent", "intrepid", "intrinsic", "inundate",
        "invective", "inveterate", "irascible", "iridescent", "irrefutable", "itinerant",
        "juxtapose", "kinetic", "labyrinth", "laconic", "lamentation", "languid", "latent",
        "laudable", "lethargy", "levity", "lexicon", "liminal", "loquacious", "lucid", "lugubrious",
        "luminary", "magnanimous", "malevolent", "malleable", "manifesto", "maritime", "mawkish",
        "melancholy", "mendacious", "mercurial", "meticulous", "miasma", "microcosm", "mirthful",
        "misanthrope", "mitigate", "mollify", "monolith", "moribund", "multifarious", "mundane",
        "munificent", "myriad", "nadir", "nascent", "nebulous", "nefarious", "neologism",
        "nocturnal", "nomadic", "nominal", "nonchalant", "nostalgia", "notorious", "nuance",
        "obdurate", "obfuscate", "oblique", "oblivion", "obscure", "obsequious", "obsolete",
        "obstinate", "obtuse", "odyssey", "olfactory", "ominous", "omnipotent", "onerous",
        "opaque", "opulent", "oracular", "ornate", "orthodox", "oscillate", "ostentatious",
        "palimpsest", "palliate", "palpable", "panacea", "paradigm", "paradox", "paragon",
        "pariah", "parsimony", "parochial", "partisan", "paucity", "pedantic", "pellucid",
        "penchant", "penultimate", "perennial", "perfidious", "perfunctory", "perimeter",
        "peripheral", "permeate", "pernicious", "perpetual", "perspicacious", "pertinent",
        "pervasive", "petulant", "philanthropy", "phlegmatic", "piety", "pinnacle", "piquant",
        "placate", "placid", "plaintive", "platitude", "plausible", "plethora", "poignant",
        "polemic", "polymath", "ponderous", "portent", "pragmatic", "precarious", "preclude",
        "precocious", "precursor", "predilection", "preeminent", "prescient", "presumptuous",
        "prevalent", "pristine", "proclivity", "prodigal", "prodigious", "profane", "profligate",
        "profuse", "proliferate", "prolific", "promulgate", "propensity", "propitious", "prosaic",
        "protagonist", "protean", "provincial", "provisional", "prudence", "pugnacious",
        "pulchritude", "punctilious", "pungent", "purport", "quagmire", "quandary", "quell",
        "querulous", "quiescent", "quintessential", "quixotic", "ramification", "rancor",
        "rapacious", "recalcitrant", "recant", "reclusive", "reconcile", "recondite", "rectitude",
        "redoubtable", "redundant", "refractory", "refulgent", "relegate", "relentless",
        "reminisce", "remonstrate", "renaissance", "repertoire", "replete", "reprehensible",
        "reprieve", "reproach", "repudiate", "rescind", "resilient", "resolute", "resonant",
        "resplendent", "reticent", "reverence", "rhetoric", "rigorous", "rudimentary", "ruminate",
        "rustic", "sacrosanct", "sagacious", "salient", "salubrious", "sanctimonious", "sanguine",
        "sardonic", "scintillating", "scrupulous", "scrutinize", "sedentary", "sempiternal",
        "serendipity", "serene", "servile", "sinuous", "skeptical", "soliloquy", "solstice",
        "somber", "somnolent", "sonorous", "sophistry", "soporific", "spurious", "squalid",
        "stagnant", "staid", "steadfast", "stoic", "strident", "stringent", "stymie", "subjugate",
        "sublime", "subterfuge", "succinct", "supercilious", "superfluous", "supplant",
        "surreptitious", "sycophant", "symmetry", "synthesis", "taciturn", "tangential",
        "tantamount", "tautology", "temerity", "temperance", "tenacious", "tenuous", "terse",
        "timorous", "tirade", "torpor", "tortuous", "tractable", "tranquil", "transcendent",
        "transient", "transmute", "trepidation", "trite", "truculent", "tumultuous", "turgid",
        "ubiquitous", "umbrage", "unanimous", "unbridled", "uncanny", "unctuous", "undulate",
        "unfettered", "unprecedented", "untenable", "urbane", "usurp", "utilitarian", "utopian",
        "vacillate", "vacuous", "vanguard", "vapid", "variegated", "vehement", "venal",
        "venerable", "veracity", "verbose", "verdant", "verisimilitude", "vernacular", "vestige",
        "vexation", "vicarious", "vicissitude", "vigilant", "vilify", "vindicate", "virulent",
        "visceral", "vitiate", "vitriol", "vivacious", "vociferous", "volatile", "volition",
        "voracious", "warranted", "whimsical", "wistful", "zealous", "zenith", "zephyr"
    )
}
