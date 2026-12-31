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
 * Batch 1 is locked to "Geography". Headings for Batches 2..100 provide clean,
 * extensible naming aligned with the campaign reading themes.
 */
object BatchCatalog {

    const val BATCH_ONE_HEADING = "Geography"

    private val headingsByBatch: List<String> = listOf(
        // Batches 1..20 (Tier 1: Everyday Wonder & Arts)
        "Geography",
        "Festivals & Celebrations",
        "Sports & Athletics",
        "Board Games & Puzzles",
        "Musical Instruments",
        "Dance Forms",
        "Fashion & Textiles",
        "Photography",
        "Handicrafts & Folk Art",
        "Painting & Visual Arts",
        "Sculpture",
        "Animation & Comics",
        "Cinema & Filmmaking",
        "Museums & Libraries",
        "Tourism & Hospitality",
        "Culinary Arts & Cuisines",
        "Culture & Traditions",
        "Architecture & Landmarks",
        "Natural Disasters",
        "Animal Husbandry",

        // Batches 21..40 (Tier 2: Nature, History & Heritage)
        "Forestry & Horticulture",
        "Agriculture & Agronomy",
        "Botany",
        "Zoology",
        "Transportation & Logistics",
        "Mythology & Folklore",
        "World Religions & Beliefs",
        "Indian History",
        "World History",
        "Ancient Civilizations",
        "Medieval History",
        "Modern History",
        "Archaeology",
        "Anthropology",
        "Ecology & Ecosystems",
        "Climate & Meteorology",
        "Oceanography & Marine Life",
        "Geology & Earth Science",
        "Paleontology & Fossils",
        "Nutrition & Food Science",

        // Batches 41..60 (Tier 3: Arts, Media, Society & Space)
        "Drama & Theatre",
        "Poetry & Poetics",
        "World Literature",
        "Music Theory & Genres",
        "Graphic Design & Typography",
        "Journalism & Mass Media",
        "Advertising & Marketing",
        "Education & Pedagogy",
        "Language & Linguistics",
        "History of Art & Aesthetics",
        "Civics & Citizenship",
        "Human Rights",
        "Rural Development",
        "Urban Planning & Cities",
        "Environmental Conservation",
        "Renewable Energy",
        "Demography & Population",
        "Sociology & Social Structures",
        "Psychology & Human Behavior",
        "Astronomy & Space Science",

        // Batches 61..80 (Tier 4: Civics, Economics & Core Sciences)
        "Politics & Government",
        "Public Policy & Administration",
        "International Relations",
        "Military History & Strategy",
        "Law & Legal Systems",
        "Business & Entrepreneurship",
        "Economics",
        "Macroeconomics & Trade",
        "Ethics & Morality",
        "Philosophy",
        "Biology",
        "Chemistry",
        "Physics",
        "Human Anatomy",
        "Human Physiology",
        "Microbiology & Viruses",
        "Medicine & Healthcare",
        "Pharmacology & Medicines",
        "Biochemistry",
        "Genetics & Heredity",

        // Batches 81..100 (Tier 5: Engineering, Tech & Frontier Science)
        "Immunology",
        "Neuroscience & Brain",
        "Manufacturing & Materials Science",
        "Mining & Metallurgy",
        "Telecommunications & Internet",
        "Civil Engineering",
        "Mechanical Engineering",
        "Electrical Engineering",
        "Chemical Engineering",
        "Environmental Engineering",
        "Aerospace & Aviation",
        "Computer Science",
        "Software Engineering",
        "Cybersecurity & Privacy",
        "Robotics & Automation",
        "Data Science & Analytics",
        "Biotechnology",
        "Nanotechnology",
        "Artificial Intelligence",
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
