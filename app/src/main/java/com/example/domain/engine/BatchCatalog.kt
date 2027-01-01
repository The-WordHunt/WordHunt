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
    val prevBatchNumber: Int?,
    val prevBatchHeading: String?,
    val prevBatchStars: Int,
    val requiredPrevStars: Int,
    val starsNeeded: Int
)

/**
 * Pure-Kotlin catalog of campaign batch headings and boundary helpers.
 *
 * Batch 1 is no longer hardcoded to a locked asset bundle; offline bundling decisions
 * are deferred until all v2 CDN batches are published and reviewed.
 */
object BatchCatalog {

    private val headingsByBatch: List<String> = listOf(
        // Batches 1..20 (Tier 1: Everyday Nature, Food & Fun)
        "Animals",
        "Birds",
        "Insects",
        "Marine Life",
        "Trees",
        "Flowers",
        "Fruits and Vegetables",
        "Gardens",
        "Forests",
        "Mountains",
        "Rivers",
        "Lakes",
        "Oceans",
        "Islands",
        "Deserts",
        "Volcanoes",
        "Weather",
        "Natural Disasters",
        "Everyday Tools",
        "Sports and Athletics",

        // Batches 21..40 (Tier 2: Stories, Arts, People & Places)
        "Books",
        "Music",
        "Dance Forms",
        "Musical Instruments",
        "Painting and Visual Arts",
        "Sculptures",
        "Cinema and Filmmaking",
        "Animation and Comics",
        "Festivals and Celebrations",
        "Culture and Traditions",
        "Handicrafts and Folk Art",
        "Biographies",
        "Exploration",
        "Inventions",
        "Journalism and Mass Media",
        "Advertising and Marketing",
        "Libraries",
        "Museums",
        "National Parks",
        "Cities",

        // Batches 41..60 (Tier 3: World, Heritage, Society & Body)
        "Railways",
        "Tourism and Hospitality",
        "Space",
        "Architecture and Landmarks",
        "Castles and Fortifications",
        "Prehistory and Stone Age",
        "Education and Pedagogy",
        "Civics and Citizenship",
        "Human Rights",
        "Ecosystems",
        "Environmental Conservation",
        "Agriculture and Agronomy",
        "Geography",
        "Geology and Earth Science",
        "Human Anatomy",
        "Medicine and Healthcare",
        "Neuroscience",
        "Psychology and Human Behavior",
        "Sociology and Social Structures",
        "Indian History",

        // Batches 61..80 (Tier 4: History, Law, Economy & Engineering)
        "World History",
        "Ancient Civilizations",
        "Medieval History",
        "Modern History",
        "Industrial Revolution and Modernization",
        "Cold War and Geopolitics",
        "Military History and Strategy",
        "Politics and Government",
        "Law and Legal Systems",
        "Economics",
        "Manufacturing and Materials Science",
        "Mining and Metallurgy",
        "History of Technology and Engineering",
        "Telecommunications and Internet",
        "Renewable Energy",
        "Civil Engineering",
        "Mechanical Engineering",
        "Electrical Engineering",
        "Chemical Engineering",
        "Aerospace and Aviation",

        // Batches 81..100 (Tier 5: Tech, Humanities, Bio, Physics & Math)
        "Robotics and Automation",
        "Computer Science",
        "Software Engineering",
        "Cybersecurity and Privacy",
        "Data Science and Analytics",
        "Artificial Intelligence",
        "World Literature",
        "Poetry and Poetics",
        "Mythology",
        "World Religions and Beliefs",
        "Philosophy",
        "Cell Biology and Histology",
        "Microbiology and Viruses",
        "Genetics and Heredity",
        "Biotechnology",
        "Fluid Mechanics and Hydraulics",
        "Physics",
        "Chemistry",
        "Calculus",
        "Quantum Mechanics"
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
        completedLevels: Set<Int>
    ): BatchUnlockStatus {
        val info = infoForBatch(batchNumber)
        val safeBatch = info.batchNumber
        val required = LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD
        val starsInBatch = LevelStarRating.starsInBatch(
            batchNumber = safeBatch,
            storedStars = storedStars,
            completedLevels = completedLevels
        )
        var clearedInBatch = 0
        for (lvl in info.startLevel..info.endLevel) {
            if (lvl in completedLevels) clearedInBatch++
        }

        if (safeBatch == 1) {
            return BatchUnlockStatus(
                info = info,
                isUnlocked = true,
                starsInBatch = starsInBatch,
                clearedInBatch = clearedInBatch,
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
            completedLevels = completedLevels
        )
        val starsNeeded = (required - prevStars).coerceAtLeast(0)
        val isUnlocked = safeBatch <= unlockedCampaignBatches || prevStars >= required

        return BatchUnlockStatus(
            info = info,
            isUnlocked = isUnlocked,
            starsInBatch = starsInBatch,
            clearedInBatch = clearedInBatch,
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
        completedLevels: Set<Int>
    ): List<BatchUnlockStatus> {
        val totalBatches = LevelSpec.MAX_CAMPAIGN_BATCHES
        val starsPerBatch = IntArray(totalBatches + 1)
        val clearedPerBatch = IntArray(totalBatches + 1)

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
                    starsPerBatch[batch] += 4
                }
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
