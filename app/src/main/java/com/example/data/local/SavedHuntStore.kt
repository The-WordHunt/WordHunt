package com.example.data.local

import android.content.Context
import com.example.domain.engine.HuntAdaptiveEngine
import com.example.domain.engine.HuntMood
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
import java.util.UUID

@androidx.compose.runtime.Immutable
data class SavedHuntSummary(
    val id: String,
    val title: String,
    val subtitle: String,
    val topicKey: String,
    val mood: HuntMood,
    val foundCount: Int,
    val totalCount: Int,
    val elapsedSeconds: Int,
    val hintsUsed: Int,
    val mistakes: Int,
    val savedAtMs: Long
)

data class SavedHuntSnapshot(
    val id: String = "hunt_${UUID.randomUUID()}",
    val session: PuzzleSession,
    val topicKey: String,
    val hiddenTier: Int,
    val mood: HuntMood,
    val score: Int,
    val streak: Int,
    val bestStreak: Int,
    val mistakes: Int,
    val hintsUsed: Int,
    val revealerCount: Int,
    val shrinkCount: Int,
    val peakShrinkPct: Int,
    val activeHintZones: Map<String, Set<String>>,
    val elapsedSeconds: Int,
    val savedAtMs: Long = System.currentTimeMillis(),
    val freeHintsUsed: Int = 0,
    val freeClueHelpersUsed: Int = 0,
    val freeRevealersUsed: Int = 0,
    val adAssistsUsed: Int = 0,
    val clueHelperRevealedIds: Set<String> = emptySet()
) {
    fun toSummary(): SavedHuntSummary = SavedHuntSummary(
        id = id,
        title = session.document.title,
        subtitle = session.document.subtitle,
        topicKey = topicKey,
        mood = mood,
        foundCount = session.targetWords.count { it.found },
        totalCount = session.targetWords.size,
        elapsedSeconds = elapsedSeconds,
        hintsUsed = hintsUsed,
        mistakes = mistakes,
        savedAtMs = savedAtMs
    )
}

/**
 * Lightweight atomic disk store for up to 10 unfinished Hunt runs.
 * Mirrors UnfinishedLevelStore so DataStore stays lean and mid-run checkpoints
 * survive process death with exact token IDs, mistakes, assists, and level context.
 */
class SavedHuntStore(context: Context) {

    private val rootDir = File(context.filesDir, "saved_hunts")

    private fun safeFileName(id: String): String {
        val cleaned = id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64).ifEmpty { "hunt" }
        return "$cleaned.json"
    }

    private fun fileFor(id: String): File = File(rootDir, safeFileName(id))

    suspend fun save(snapshot: SavedHuntSnapshot) = withContext(Dispatchers.IO) {
        runCatching {
            if (!rootDir.exists() && !rootDir.mkdirs() && !rootDir.isDirectory) return@withContext
            val session = snapshot.session
            val doc = session.document

            val root = JSONObject().apply {
                put("version", 2)
                put("id", snapshot.id)
                put("topicKey", snapshot.topicKey)
                put("hiddenTier", HuntAdaptiveEngine.clampTier(snapshot.hiddenTier))
                put("mood", snapshot.mood.name)
                put("score", snapshot.score)
                put("streak", snapshot.streak)
                put("bestStreak", snapshot.bestStreak)
                put("mistakes", snapshot.mistakes)
                put("hintsUsed", snapshot.hintsUsed)
                put("revealerCount", snapshot.revealerCount)
                put("shrinkCount", snapshot.shrinkCount)
                put("peakShrinkPct", snapshot.peakShrinkPct)
                put("elapsedSeconds", snapshot.elapsedSeconds)
                put("savedAtMs", snapshot.savedAtMs)
                put("shrinkLevel", session.shrinkLevel.name)
                put("levelNumber", session.levelSpec.levelNumber)
                put("freeHintsUsed", snapshot.freeHintsUsed.coerceAtLeast(0))
                put("freeClueHelpersUsed", snapshot.freeClueHelpersUsed.coerceAtLeast(0))
                put("freeRevealersUsed", snapshot.freeRevealersUsed.coerceAtLeast(0))
                put("adAssistsUsed", snapshot.adAssistsUsed.coerceAtLeast(0))
                val clueIdsArray = JSONArray()
                snapshot.clueHelperRevealedIds.forEach { clueIdsArray.put(it) }
                put("clueHelperRevealedIds", clueIdsArray)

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
            }

            val targetFile = fileFor(snapshot.id)
            val tmpFile = File(rootDir, "${safeFileName(snapshot.id)}.tmp")
            tmpFile.writeText(root.toString(), Charsets.UTF_8)
            if (!tmpFile.renameTo(targetFile)) {
                targetFile.writeText(root.toString(), Charsets.UTF_8)
                tmpFile.delete()
            }

            enforceMaxSavedLimitLocked()
        }
    }

    private fun enforceMaxSavedLimitLocked() {
        val files = rootDir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return
        if (files.size <= HuntAdaptiveEngine.MAX_SAVED_HUNTS) return
        val summaries = files.mapNotNull { file ->
            runCatching {
                val root = JSONObject(file.readText(Charsets.UTF_8))
                file to root.optLong("savedAtMs", file.lastModified())
            }.getOrNull()
        }
        val keepFiles = HuntAdaptiveEngine.pruneSavedHunts(
            items = summaries,
            savedAtMs = { it.second },
            maxSaved = HuntAdaptiveEngine.MAX_SAVED_HUNTS
        ).map { it.first }.toSet()
        files.forEach { file ->
            if (file !in keepFiles) {
                file.delete()
            }
        }
    }

    suspend fun loadAllSummaries(): List<SavedHuntSummary> = withContext(Dispatchers.IO) {
        if (!rootDir.exists() || !rootDir.isDirectory) return@withContext emptyList()
        val files = rootDir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return@withContext emptyList()
        val parsed = files.mapNotNull { file ->
            runCatching {
                val root = JSONObject(file.readText(Charsets.UTF_8))
                val targetsArray = root.getJSONArray("targetWords")
                var foundCount = 0
                for (i in 0 until targetsArray.length()) {
                    if (targetsArray.getJSONObject(i).optBoolean("found", false)) {
                        foundCount++
                    }
                }
                val docObj = root.getJSONObject("document")
                SavedHuntSummary(
                    id = root.getString("id"),
                    title = docObj.optString("title", "Saved Hunt"),
                    subtitle = docObj.optString("subtitle", ""),
                    topicKey = root.optString("topicKey", "hunt_mixed"),
                    mood = HuntMood.fromStored(root.optString("mood", HuntMood.AUTO.name)),
                    foundCount = foundCount,
                    totalCount = targetsArray.length(),
                    elapsedSeconds = root.optInt("elapsedSeconds", 0).coerceAtLeast(0),
                    hintsUsed = root.optInt("hintsUsed", 0).coerceAtLeast(0),
                    mistakes = root.optInt("mistakes", 0).coerceAtLeast(0),
                    savedAtMs = root.optLong("savedAtMs", file.lastModified())
                )
            }.getOrElse {
                file.delete()
                null
            }
        }
        HuntAdaptiveEngine.pruneSavedHunts(
            items = parsed,
            savedAtMs = { it.savedAtMs },
            maxSaved = HuntAdaptiveEngine.MAX_SAVED_HUNTS
        )
    }

    suspend fun load(id: String): SavedHuntSnapshot? = withContext(Dispatchers.IO) {
        val file = fileFor(id)
        if (!file.exists()) return@withContext null
        runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val docObj = root.getJSONObject("document")
            val source = runCatching { PassageSource.valueOf(docObj.getString("source")) }
                .getOrDefault(PassageSource.CURATED)
            val theme = runCatching { PassageTheme.valueOf(docObj.getString("theme")) }
                .getOrDefault(PassageTheme.MIXED)
            val doc = PassageDocument(
                id = docObj.getString("id"),
                title = docObj.optString("title", "Saved Hunt"),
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

            val shrinkLevel = runCatching { ShrinkLevel.valueOf(root.optString("shrinkLevel", "FULL")) }
                .getOrDefault(ShrinkLevel.FULL)
            val savedEngineLevel = root.optInt("levelNumber", HuntAdaptiveEngine.DEFAULT_HIDDEN_TIER)
                .coerceIn(0, HuntAdaptiveEngine.MAX_ENGINE_LEVEL)
            val fullWords = allSentences.sumOf { it.wordCount }
            val visibleWords = visibleSentences.sumOf { it.wordCount }
            val session = PuzzleSession(
                document = doc,
                allSentences = allSentences,
                visibleSentences = visibleSentences,
                targetWords = targets,
                shrinkLevel = shrinkLevel,
                levelSpec = LevelSpec.forCustomDifficulty(
                    customLevel = savedEngineLevel,
                    theme = theme,
                    isCustomParagraph = source == PassageSource.CUSTOM
                ),
                isJourneyMode = false,
                gameMode = GameMode.HUNT,
                fullWordCount = fullWords,
                visibleWordCount = visibleWords
            )

            val clueHelperRevealedIds = LinkedHashSet<String>()
            val clueIdsArr = root.optJSONArray("clueHelperRevealedIds")
            if (clueIdsArr != null) {
                for (i in 0 until clueIdsArr.length()) {
                    val idStr = clueIdsArr.optString(i, "")
                    if (idStr.isNotEmpty()) clueHelperRevealedIds.add(idStr)
                }
            }

            SavedHuntSnapshot(
                id = root.getString("id"),
                session = session,
                topicKey = root.optString("topicKey", "hunt_mixed"),
                hiddenTier = HuntAdaptiveEngine.clampTier(root.optInt("hiddenTier", savedEngineLevel)),
                mood = HuntMood.fromStored(root.optString("mood", HuntMood.AUTO.name)),
                score = root.optInt("score", 0).coerceAtLeast(0),
                streak = root.optInt("streak", 0).coerceAtLeast(0),
                bestStreak = root.optInt("bestStreak", 0).coerceAtLeast(0),
                mistakes = root.optInt("mistakes", 0).coerceAtLeast(0),
                hintsUsed = root.optInt("hintsUsed", 0).coerceAtLeast(0),
                revealerCount = root.optInt("revealerCount", 0).coerceAtLeast(0),
                shrinkCount = root.optInt("shrinkCount", 0).coerceAtLeast(0),
                peakShrinkPct = root.optInt("peakShrinkPct", 0).coerceIn(0, 100),
                activeHintZones = activeHintZones,
                elapsedSeconds = root.optInt("elapsedSeconds", 0).coerceAtLeast(0),
                savedAtMs = root.optLong("savedAtMs", file.lastModified()),
                freeHintsUsed = root.optInt("freeHintsUsed", 0).coerceAtLeast(0),
                freeClueHelpersUsed = root.optInt("freeClueHelpersUsed", 0).coerceAtLeast(0),
                freeRevealersUsed = root.optInt("freeRevealersUsed", 0).coerceAtLeast(0),
                adAssistsUsed = root.optInt("adAssistsUsed", 0).coerceAtLeast(0),
                clueHelperRevealedIds = clueHelperRevealedIds
            )
        }.getOrElse {
            file.delete()
            null
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        runCatching {
            fileFor(id).delete()
        }
    }
}
