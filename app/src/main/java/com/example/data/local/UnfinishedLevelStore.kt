package com.example.data.local

import android.content.Context
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.model.GameMode
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import com.example.domain.model.PuzzleSession
import com.example.domain.model.ShrinkLevel
import com.example.domain.model.TargetWord
import com.example.domain.model.WordClueKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SavedLevelSummary(
    val levelNumber: Int,
    val foundCount: Int,
    val totalCount: Int,
    val elapsedSeconds: Int,
    val hintsUsed: Int,
    val shrinkCount: Int
)

data class SavedLevelSnapshot(
    val levelNumber: Int,
    val session: PuzzleSession,
    val score: Int,
    val streak: Int,
    val bestStreak: Int,
    val mistakes: Int,
    val hintsUsed: Int,
    val clueHelperCount: Int = 0,
    val clueHelperRevealedIds: Set<String> = emptySet(),
    val revealerCount: Int = 0,
    val shrinkCount: Int,
    val peakShrinkPct: Int,
    val activeHintZones: Map<String, Set<String>>,
    val elapsedSeconds: Int
) {
    fun toSummary(): SavedLevelSummary = SavedLevelSummary(
        levelNumber = levelNumber,
        foundCount = session.targetWords.count { it.found },
        totalCount = session.targetWords.size,
        elapsedSeconds = elapsedSeconds,
        hintsUsed = hintsUsed,
        shrinkCount = shrinkCount
    )
}

/**
 * Lightweight atomic disk store for unfinished campaign level sessions.
 * Stores document text, target clues/progress, visible sentence indices, and economy counters
 * so resuming restores exact token IDs and spent hints/shrinks without bloating DataStore.
 */
class UnfinishedLevelStore(context: Context) {

    private val rootDir = File(context.filesDir, "saved_levels")

    private fun fileFor(levelNumber: Int): File = File(rootDir, "level_$levelNumber.json")

    suspend fun save(snapshot: SavedLevelSnapshot) = withContext(Dispatchers.IO) {
        runCatching {
            if (!rootDir.exists() && !rootDir.mkdirs() && !rootDir.isDirectory) return@withContext
            val session = snapshot.session
            val doc = session.document

            val root = JSONObject().apply {
                put("version", 1)
                put("levelNumber", snapshot.levelNumber)
                put("score", snapshot.score)
                put("streak", snapshot.streak)
                put("bestStreak", snapshot.bestStreak)
                put("mistakes", snapshot.mistakes)
                put("hintsUsed", snapshot.hintsUsed)
                put("clueHelperCount", snapshot.clueHelperCount)
                put("revealerCount", snapshot.revealerCount)
                put("shrinkCount", snapshot.shrinkCount)
                put("peakShrinkPct", snapshot.peakShrinkPct)
                put("elapsedSeconds", snapshot.elapsedSeconds)
                put("shrinkLevel", session.shrinkLevel.name)

                put("document", JSONObject().apply {
                    put("id", doc.id)
                    put("title", doc.title)
                    put("subtitle", doc.subtitle)
                    put("source", doc.source.name)
                    put("theme", doc.theme.name)
                    put("cleanedBody", doc.cleanedBody)
                    put("wordCount", doc.wordCount)
                    put("sourceUrl", doc.sourceUrl ?: JSONObject.NULL)
                })

                val visibleIdxArray = JSONArray()
                session.visibleSentences.forEach { visibleIdxArray.put(it.index) }
                put("visibleSentenceIndices", visibleIdxArray)

                val targetsArray = JSONArray()
                session.targetWords.forEach { target ->
                    val sentIndices = JSONArray()
                    target.sentenceIndices.forEach { sentIndices.put(it) }
                    targetsArray.put(
                        JSONObject().apply {
                            put("id", target.id)
                            put("word", target.word)
                            put("normalizedWord", target.normalizedWord)
                            put("blankedDisplay", target.blankedDisplay)
                            put("jumbledDisplay", target.jumbledDisplay)
                            put("contextClue", target.contextClue)
                            put("clueKind", target.clueKind.name)
                            put("clueDisplay", target.clueDisplay)
                            put("sentenceIndices", sentIndices)
                            put("found", target.found)
                            put("foundTokenId", target.foundTokenId ?: JSONObject.NULL)
                        }
                    )
                }
                put("targetWords", targetsArray)

                val hintsObj = JSONObject()
                snapshot.activeHintZones.forEach { (targetId, tokenIds) ->
                    val arr = JSONArray()
                    tokenIds.forEach { arr.put(it) }
                    hintsObj.put(targetId, arr)
                }
                put("activeHintZones", hintsObj)

                val clueHelperIdsArray = JSONArray()
                snapshot.clueHelperRevealedIds.forEach { id ->
                    if (id.isNotBlank()) clueHelperIdsArray.put(id)
                }
                put("clueHelperRevealedIds", clueHelperIdsArray)
            }

            val targetFile = fileFor(snapshot.levelNumber)
            val tmpFile = File(rootDir, "level_${snapshot.levelNumber}.tmp")
            tmpFile.writeText(root.toString(), Charsets.UTF_8)
            if (!tmpFile.renameTo(targetFile)) {
                targetFile.writeText(root.toString(), Charsets.UTF_8)
                tmpFile.delete()
            }
        }
    }

    suspend fun loadSummary(levelNumber: Int): SavedLevelSummary? = withContext(Dispatchers.IO) {
        val file = fileFor(levelNumber)
        if (!file.exists()) return@withContext null
        runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val targetsArray = root.getJSONArray("targetWords")
            var foundCount = 0
            for (i in 0 until targetsArray.length()) {
                if (targetsArray.getJSONObject(i).optBoolean("found", false)) {
                    foundCount++
                }
            }
            SavedLevelSummary(
                levelNumber = root.getInt("levelNumber"),
                foundCount = foundCount,
                totalCount = targetsArray.length(),
                elapsedSeconds = root.optInt("elapsedSeconds", 0).coerceAtLeast(0),
                hintsUsed = root.optInt("hintsUsed", 0).coerceAtLeast(0),
                shrinkCount = root.optInt("shrinkCount", 0).coerceAtLeast(0)
            )
        }.getOrElse {
            file.delete()
            null
        }
    }

    suspend fun load(levelNumber: Int): SavedLevelSnapshot? = withContext(Dispatchers.IO) {
        val file = fileFor(levelNumber)
        if (!file.exists()) return@withContext null
        runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val savedLevel = root.getInt("levelNumber").coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            val docObj = root.getJSONObject("document")
            val source = runCatching { PassageSource.valueOf(docObj.getString("source")) }
                .getOrDefault(PassageSource.OFFLINE_LEVEL)
            val theme = runCatching { PassageTheme.valueOf(docObj.getString("theme")) }
                .getOrDefault(PassageTheme.MIXED)
            val doc = PassageDocument(
                id = docObj.getString("id"),
                title = docObj.optString("title", "Level $savedLevel"),
                subtitle = docObj.optString("subtitle", ""),
                source = source,
                theme = theme,
                cleanedBody = docObj.getString("cleanedBody"),
                wordCount = docObj.optInt("wordCount", 0),
                sourceUrl = if (docObj.isNull("sourceUrl")) null else docObj.optString("sourceUrl")
            )

            val allSentences = PuzzleGenerator.tokenizePassage(doc.cleanedBody)
            if (allSentences.isEmpty()) {
                file.delete()
                return@withContext null
            }

            val visibleIdxSet = HashSet<Int>()
            val visibleIdxArray = root.getJSONArray("visibleSentenceIndices")
            for (i in 0 until visibleIdxArray.length()) {
                visibleIdxSet.add(visibleIdxArray.getInt(i))
            }
            val visibleSentences = allSentences.filter { it.index in visibleIdxSet }
                .ifEmpty { allSentences }

            val targetsArray = root.getJSONArray("targetWords")
            val targets = ArrayList<TargetWord>(targetsArray.length())
            for (i in 0 until targetsArray.length()) {
                val obj = targetsArray.getJSONObject(i)
                val sentSet = LinkedHashSet<Int>()
                val sentArr = obj.optJSONArray("sentenceIndices")
                if (sentArr != null) {
                    for (j in 0 until sentArr.length()) sentSet.add(sentArr.getInt(j))
                }
                val clueKind = runCatching { WordClueKind.valueOf(obj.optString("clueKind", "DIRECT")) }
                    .getOrDefault(WordClueKind.DIRECT)
                targets.add(
                    TargetWord(
                        id = obj.getString("id"),
                        word = obj.getString("word"),
                        normalizedWord = obj.getString("normalizedWord"),
                        blankedDisplay = obj.optString("blankedDisplay", obj.getString("word")),
                        jumbledDisplay = obj.optString("jumbledDisplay", obj.getString("word")),
                        contextClue = obj.optString("contextClue", ""),
                        clueKind = clueKind,
                        clueDisplay = obj.optString("clueDisplay", obj.getString("word")),
                        sentenceIndices = sentSet,
                        found = obj.optBoolean("found", false),
                        foundTokenId = if (obj.isNull("foundTokenId")) null else obj.optString("foundTokenId")
                    )
                )
            }
            if (targets.isEmpty() || targets.all { it.found }) {
                file.delete()
                return@withContext null
            }

            val activeHintZones = LinkedHashMap<String, Set<String>>()
            val hintsObj = root.optJSONObject("activeHintZones")
            if (hintsObj != null) {
                val keys = hintsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val arr = hintsObj.optJSONArray(key) ?: continue
                    val set = HashSet<String>(arr.length())
                    for (k in 0 until arr.length()) set.add(arr.getString(k))
                    if (set.isNotEmpty()) activeHintZones[key] = set
                }
            }

            val clueHelperRevealedIds = LinkedHashSet<String>()
            val clueIdsArr = root.optJSONArray("clueHelperRevealedIds")
            if (clueIdsArr != null) {
                for (i in 0 until clueIdsArr.length()) {
                    val id = clueIdsArr.optString(i, "")
                    if (id.isNotBlank()) clueHelperRevealedIds.add(id)
                }
            }

            val shrinkLevel = runCatching { ShrinkLevel.valueOf(root.optString("shrinkLevel", "FULL")) }
                .getOrDefault(ShrinkLevel.FULL)
            val fullWords = allSentences.sumOf { it.wordCount }
            val visibleWords = visibleSentences.sumOf { it.wordCount }
            val session = PuzzleSession(
                document = doc,
                allSentences = allSentences,
                visibleSentences = visibleSentences,
                targetWords = targets,
                shrinkLevel = shrinkLevel,
                levelSpec = LevelSpec.forCampaignLevel(savedLevel),
                isJourneyMode = true,
                gameMode = GameMode.LEVELS,
                fullWordCount = fullWords,
                visibleWordCount = visibleWords
            )
            SavedLevelSnapshot(
                levelNumber = savedLevel,
                session = session,
                score = root.optInt("score", 0).coerceAtLeast(0),
                streak = root.optInt("streak", 0).coerceAtLeast(0),
                bestStreak = root.optInt("bestStreak", 0).coerceAtLeast(0),
                mistakes = root.optInt("mistakes", 0).coerceAtLeast(0),
                hintsUsed = root.optInt("hintsUsed", 0).coerceAtLeast(0),
                clueHelperCount = root.optInt("clueHelperCount", 0).coerceAtLeast(0),
                clueHelperRevealedIds = clueHelperRevealedIds,
                revealerCount = root.optInt("revealerCount", 0).coerceAtLeast(0),
                shrinkCount = root.optInt("shrinkCount", 0).coerceAtLeast(0),
                peakShrinkPct = root.optInt("peakShrinkPct", 0).coerceIn(0, 100),
                activeHintZones = activeHintZones,
                elapsedSeconds = root.optInt("elapsedSeconds", 0).coerceAtLeast(0)
            )
        }.getOrElse {
            file.delete()
            null
        }
    }

    suspend fun clear(levelNumber: Int) = withContext(Dispatchers.IO) {
        runCatching {
            fileFor(levelNumber).delete()
        }
    }
}
