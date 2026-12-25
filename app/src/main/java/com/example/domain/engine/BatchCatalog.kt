package com.example.domain.engine

import com.example.domain.model.LevelSpec

/**
 * Metadata for a single 100-level campaign batch (Batches 1..100 covering Levels 1..10,000).
 */
@androidx.compose.runtime.Immutable
data class CampaignBatchInfo(
    val batchNumber: Int,
    val heading: String,
    val startLevel: Int,
    val endLevel: Int
)

/**
 * Pure-Kotlin unlock and star-progress snapshot for a campaign batch.
 */
@androidx.compose.runtime.Immutable
data class BatchUnlockStatus(
    val info: CampaignBatchInfo,
    val isUnlocked: Boolean,
    val starsInBatch: Int,
    val clearedInBatch: Int,
    val pureReadsInBatch: Int,
    val prevBatchNumber: Int?,
    val prevBatchHeading: String?,
    val prevBatchStars: Int,
    val requiredPrevStars: Int,
    val starsNeeded: Int
)

/**
 * Pure-Kotlin catalog of campaign batch headings and boundary helpers.
 *
 * Batch 1 is locked to "Geography". Headings for Batches 2..100 provide clean,
 * extensible naming aligned with the campaign reading themes.
 */
object BatchCatalog {

    const val BATCH_ONE_HEADING = "Geography"

    private val headingsByBatch: List<String> = listOf(
        // Batches 1..20 (Tier 1: Accessible Everyday Wonder)
        "Geography",
        "Birds & Pollinators",
        "Folk Tales & Fables",
        "Solar System",
        "Tea, Spice & Bread",
        "Simple Machines",
        "Ocean Giants",
        "Clouds & Weather",
        "Ancient Monuments",
        "Human Senses",
        "Musical Instruments",
        "Rivers & Waterfalls",
        "Forests & Flora",
        "Gems & Metals",
        "Trains & Voyages",
        "Stars & Night Sky",
        "Savanna & Wildlife",
        "World Games",
        "Classic Myths",
        "Maps & Explorers",

        // Batches 21..40 (Tier 2: Curious Explorer)
        "Volcanoes & Caves",
        "Space Telescopes",
        "Memory & Brain",
        "Silk Road Cities",
        "Sea Adventures",
        "Electricity & Light",
        "Rainforests",
        "Indian Heritage",
        "Bridges & Canals",
        "Glaciers & Poles",
        "Photography",
        "Medical Milestones",
        "History of Writing",
        "Animal Migration",
        "Great Architecture",
        "Storms & Quakes",
        "Sound & Radio",
        "Seeds & Fungi",
        "Clocks & Calendars",
        "Pioneers of Flight",

        // Batches 41..60 (Tier 3: Deep Storytelling & Discovery)
        "Detective Lore",
        "Codebreakers",
        "Galapagos & Evolution",
        "Bronze Age Cities",
        "Early Sci-Fi",
        "Exoplanets & Pulsars",
        "Renaissance Art",
        "Ocean Currents",
        "Steam & Engines",
        "Global Botany",
        "Guilds & Libraries",
        "Symphony & Opera",
        "Light & Gravity",
        "World Empires",
        "Deep Sea Life",
        "Gothic Mystery",
        "Alpine Cultures",
        "Laws & Treaties",
        "Cells & Genetics",
        "Languages & Scripts",

        // Batches 61..80 (Tier 4: Analytical Prose & Foundations)
        "Ancient Epics",
        "Quantum Pioneers",
        "Victorian Classics",
        "Deep Time & Strata",
        "Neuroscience",
        "Maritime Empires",
        "Black Holes",
        "Classical Philosophy",
        "Information Theory",
        "Forest Ecology",
        "Romantic Classics",
        "Monetary History",
        "Megastructures",
        "Immunology",
        "Great Naturalists",
        "Lost Archives",
        "Electromagnetism",
        "Classic Essays",
        "Sacred Urbanism",
        "Decision Theory",

        // Batches 81..100 (Tier 5: Grand Treatises & Classics)
        "Origin of Species",
        "Mediterranean Epics",
        "Statecraft",
        "Naturalist Journeys",
        "Maritime Chronicles",
        "World Chroniclers",
        "Celestial Mechanics",
        "Social Panoramas",
        "Earth Systems",
        "Aesthetics & Form",
        "World Law",
        "Scientific Revolution",
        "Utopian Worlds",
        "Asian Science",
        "Global Biospheres",
        "Dictionaries & Lore",
        "Memoirs & Journals",
        "Industrial Systems",
        "Classical Antiquity",
        "Grand Anthology"
    )

    fun batchNumberForLevel(level: Int): Int {
        val safeLevel = level.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
        return ((safeLevel - 1) / LevelSpec.BATCH_SIZE) + 1
    }

    fun isFirstLevelOfBatch(level: Int): Boolean {
        if (level < 1 || level > LevelSpec.MAX_CAMPAIGN_LEVEL) return false
        return (level - 1) % LevelSpec.BATCH_SIZE == 0
    }

    fun batchHeadingForNumber(batchNumber: Int): String {
        val safeBatch = batchNumber.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)
        return headingsByBatch.getOrElse(safeBatch - 1) { "Collection $safeBatch" }
    }

    fun batchHeadingForLevel(level: Int): String {
        return batchHeadingForNumber(batchNumberForLevel(level))
    }

    fun infoForBatch(batchNumber: Int): CampaignBatchInfo {
        val safeBatch = batchNumber.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)
        val start = ((safeBatch - 1) * LevelSpec.BATCH_SIZE) + 1
        val end = (safeBatch * LevelSpec.BATCH_SIZE).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
        return CampaignBatchInfo(
            batchNumber = safeBatch,
            heading = batchHeadingForNumber(safeBatch),
            startLevel = start,
            endLevel = end
        )
    }

    fun infoForLevel(level: Int): CampaignBatchInfo {
        return infoForBatch(batchNumberForLevel(level))
    }

    fun allBatches(): List<CampaignBatchInfo> {
        return (1..LevelSpec.MAX_CAMPAIGN_BATCHES).map { infoForBatch(it) }
    }

    fun unlockStatus(
        batchNumber: Int,
        unlockedCampaignBatches: Int,
        storedStars: Map<Int, Int>,
        completedLevels: Set<Int>,
        pureReadLevels: Set<Int>
    ): BatchUnlockStatus {
        val info = infoForBatch(batchNumber)
        val safeBatch = info.batchNumber
        val required = LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD
        val starsInBatch = LevelStarRating.starsInBatch(
            batchNumber = safeBatch,
            storedStars = storedStars,
            completedLevels = completedLevels,
            pureReadLevels = pureReadLevels
        )
        var clearedInBatch = 0
        var pureInBatch = 0
        for (lvl in info.startLevel..info.endLevel) {
            if (lvl in completedLevels) clearedInBatch++
            if (lvl in pureReadLevels) pureInBatch++
        }

        if (safeBatch == 1) {
            return BatchUnlockStatus(
                info = info,
                isUnlocked = true,
                starsInBatch = starsInBatch,
                clearedInBatch = clearedInBatch,
                pureReadsInBatch = pureInBatch,
                prevBatchNumber = null,
                prevBatchHeading = null,
                prevBatchStars = 0,
                requiredPrevStars = 0,
                starsNeeded = 0
            )
        }

        val prevNumber = safeBatch - 1
        val prevHeading = batchHeadingForNumber(prevNumber)
        val prevStars = LevelStarRating.starsInBatch(
            batchNumber = prevNumber,
            storedStars = storedStars,
            completedLevels = completedLevels,
            pureReadLevels = pureReadLevels
        )
        val starsNeeded = (required - prevStars).coerceAtLeast(0)
        val isUnlocked = safeBatch <= unlockedCampaignBatches || prevStars >= required

        return BatchUnlockStatus(
            info = info,
            isUnlocked = isUnlocked,
            starsInBatch = starsInBatch,
            clearedInBatch = clearedInBatch,
            pureReadsInBatch = pureInBatch,
            prevBatchNumber = prevNumber,
            prevBatchHeading = prevHeading,
            prevBatchStars = prevStars,
            requiredPrevStars = required,
            starsNeeded = starsNeeded
        )
    }

    /**
     * Single-pass O(progress) computation of all batch unlock statuses.
     * Avoids scanning all 10,000 campaign levels repeatedly on the UI thread.
     */
    fun allUnlockStatuses(
        unlockedCampaignBatches: Int,
        storedStars: Map<Int, Int>,
        completedLevels: Set<Int>,
        pureReadLevels: Set<Int>
    ): List<BatchUnlockStatus> {
        val totalBatches = LevelSpec.MAX_CAMPAIGN_BATCHES
        val starsPerBatch = IntArray(totalBatches + 1)
        val clearedPerBatch = IntArray(totalBatches + 1)
        val purePerBatch = IntArray(totalBatches + 1)

        // Track levels that already had explicit star entries so we never double-count.
        storedStars.forEach { (level, rawStars) ->
            if (level in 1..LevelSpec.MAX_CAMPAIGN_LEVEL) {
                val batch = batchNumberForLevel(level)
                starsPerBatch[batch] += rawStars.coerceIn(LevelStarRating.MIN_STARS, LevelStarRating.MAX_STARS)
            }
        }
        completedLevels.forEach { level ->
            if (level in 1..LevelSpec.MAX_CAMPAIGN_LEVEL) {
                val batch = batchNumberForLevel(level)
                clearedPerBatch[batch]++
                if (!storedStars.containsKey(level)) {
                    starsPerBatch[batch] += if (level in pureReadLevels) {
                        LevelStarRating.MAX_STARS
                    } else {
                        4
                    }
                }
            }
        }
        pureReadLevels.forEach { level ->
            if (level in 1..LevelSpec.MAX_CAMPAIGN_LEVEL) {
                purePerBatch[batchNumberForLevel(level)]++
            }
        }

        val required = LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD
        val result = ArrayList<BatchUnlockStatus>(totalBatches)
        for (batch in 1..totalBatches) {
            val info = infoForBatch(batch)
            if (batch == 1) {
                result.add(
                    BatchUnlockStatus(
                        info = info,
                        isUnlocked = true,
                        starsInBatch = starsPerBatch[1],
                        clearedInBatch = clearedPerBatch[1],
                        pureReadsInBatch = purePerBatch[1],
                        prevBatchNumber = null,
                        prevBatchHeading = null,
                        prevBatchStars = 0,
                        requiredPrevStars = 0,
                        starsNeeded = 0
                    )
                )
            } else {
                val prevNum = batch - 1
                val prevStars = starsPerBatch[prevNum]
                result.add(
                    BatchUnlockStatus(
                        info = info,
                        isUnlocked = batch <= unlockedCampaignBatches || prevStars >= required,
                        starsInBatch = starsPerBatch[batch],
                        clearedInBatch = clearedPerBatch[batch],
                        pureReadsInBatch = purePerBatch[batch],
                        prevBatchNumber = prevNum,
                        prevBatchHeading = batchHeadingForNumber(prevNum),
                        prevBatchStars = prevStars,
                        requiredPrevStars = required,
                        starsNeeded = (required - prevStars).coerceAtLeast(0)
                    )
                )
            }
        }
        return result
    }

    fun focusLevelForBatch(
        batchNumber: Int,
        completedLevels: Set<Int>,
        globalNextLevel: Int
    ): Int {
        val info = infoForBatch(batchNumber)
        if (globalNextLevel in info.startLevel..info.endLevel) return globalNextLevel
        for (lvl in info.startLevel..info.endLevel) {
            if (lvl !in completedLevels) return lvl
        }
        return info.startLevel
    }
}
