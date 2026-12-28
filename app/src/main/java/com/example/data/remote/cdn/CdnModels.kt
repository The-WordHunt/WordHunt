package com.example.data.remote.cdn

import androidx.compose.runtime.Immutable
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonReader
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import okio.BufferedSource
import java.util.Locale

@Immutable
@JsonClass(generateAdapter = true)
data class CdnManifest(
    val schemaVersion: Int = 1,
    val contentVersion: String = "",
    val generatedAtUtc: String = "",
    val newsUpdatedAtUtc: String = "",
    val newsRetentionDays: Int = 15,
    val dictionaryPacks: List<DictPackDescriptor> = emptyList(),
    val newsPacks: List<FeedPackDescriptor> = emptyList(),
    val topicPacks: List<FeedPackDescriptor> = emptyList(),
    val dailyPacks: List<FeedPackDescriptor> = emptyList(),
    val levelBatches: List<LevelBatchDescriptor> = emptyList()
)

@Immutable
data class OfflineDictStatus(
    val downloadedPacks: Int = 0,
    val totalPacks: Int = 26,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val isDownloading: Boolean = false,
    val activePackLabel: String? = null,
    val errorMessage: String? = null,
    val isStatusLoaded: Boolean = false
) {
    val isComplete: Boolean
        get() = totalPacks > 0 && downloadedPacks >= totalPacks

    val progressFraction: Float
        get() = when {
            isComplete -> 1f
            totalBytes > 0L && downloadedBytes > 0L ->
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            totalPacks > 0 ->
                (downloadedPacks.toFloat() / totalPacks.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

@Immutable
@JsonClass(generateAdapter = true)
data class DictPackDescriptor(
    val id: String,
    val bucket: String,
    val path: String,
    val sha256: String,
    val compressedBytes: Long = 0L,
    val entryCount: Int = 0
)

@Immutable
@JsonClass(generateAdapter = true)
data class FeedPackDescriptor(
    val id: String,
    val categoryId: String = "",
    val path: String,
    val sha256: String,
    val compressedBytes: Long = 0L,
    val articleCount: Int = 0,
    val latestPublishedDate: String = ""
)

@Immutable
@JsonClass(generateAdapter = true)
data class LevelBatchDescriptor(
    val id: String,
    val batchIndex: Int,
    val startLevel: Int,
    val endLevel: Int,
    val path: String,
    val sha256: String,
    val compressedBytes: Long = 0L,
    val levelCount: Int = 0
)

@Immutable
@JsonClass(generateAdapter = true)
data class CdnDictionaryEntry(
    val word: String = "",
    val phonetic: String? = null,
    val meanings: List<CdnMeaningGroup> = emptyList(),
    val synonyms: List<String> = emptyList(),
    val antonyms: List<String> = emptyList()
)

@Immutable
@JsonClass(generateAdapter = true)
data class CdnMeaningGroup(
    val partOfSpeech: String = "Meaning",
    val synonyms: List<String> = emptyList(),
    val antonyms: List<String> = emptyList(),
    val senses: List<CdnMeaningSense> = emptyList()
)

@Immutable
@JsonClass(generateAdapter = true)
data class CdnMeaningSense(
    val definition: String,
    val example: String? = null,
    val synonyms: List<String> = emptyList(),
    val antonyms: List<String> = emptyList()
)

@Immutable
@JsonClass(generateAdapter = true)
data class CdnLevelBatchPayload(
    val batchIndex: Int = 0,
    val startLevel: Int = 1,
    val endLevel: Int = 100,
    val levels: List<CdnLevelEntry> = emptyList()
)

@Immutable
@JsonClass(generateAdapter = true)
data class CdnLevelEntry(
    val level: Int,
    val title: String,
    val theme: String = "MIXED",
    val wordCount: Int = 0,
    val body: String,
    val handcraftedClues: Map<String, String> = emptyMap()
)

@Immutable
@JsonClass(generateAdapter = true)
data class CdnFeedPackPayload(
    val categoryId: String = "",
    val updatedAtUtc: String = "",
    val retentionDays: Int = 15,
    val articles: List<CdnFeedArticle> = emptyList()
)

@Immutable
@JsonClass(generateAdapter = true)
data class CdnFeedArticle(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val sourceName: String = "",
    val publishedDate: String = "",
    val theme: String = "MIXED",
    val wordCount: Int = 0,
    val body: String,
    val sourceUrl: String? = null
)

private object CdnMoshi {
    val instance: Moshi = Moshi.Builder().build()

    val manifestAdapter = instance.adapter(CdnManifest::class.java)

    private val dictPackType = Types.newParameterizedType(
        Map::class.java,
        String::class.java,
        CdnDictionaryEntry::class.java
    )
    val dictPackAdapter = instance.adapter<Map<String, CdnDictionaryEntry>>(dictPackType)
    val dictEntryAdapter = instance.adapter(CdnDictionaryEntry::class.java)

    val levelBatchAdapter = instance.adapter(CdnLevelBatchPayload::class.java)
    val feedPackAdapter = instance.adapter(CdnFeedPackPayload::class.java)
}

fun parseManifestJson(rawJson: String): CdnManifest? {
    if (rawJson.isBlank()) return null
    return runCatching {
        CdnMoshi.manifestAdapter.fromJson(rawJson)
    }.getOrNull()
}

fun serializeManifestJson(manifest: CdnManifest): String {
    return CdnMoshi.manifestAdapter.toJson(manifest)
}

fun parseDictPackJson(rawJson: String): Map<String, CdnDictionaryEntry>? {
    if (rawJson.isBlank()) return null
    return runCatching {
        val parsed = CdnMoshi.dictPackAdapter.fromJson(rawJson) ?: return null
        buildMap(parsed.size) {
            for ((key, entry) in parsed) {
                val normalizedKey = key.trim().lowercase(Locale.ROOT)
                if (normalizedKey.isNotEmpty()) {
                    put(normalizedKey, entry)
                }
            }
        }
    }.getOrNull()
}

fun parseDictPackSource(source: BufferedSource): Map<String, CdnDictionaryEntry>? {
    return runCatching {
        val reader = JsonReader.of(source)
        val result = LinkedHashMap<String, CdnDictionaryEntry>(1024)
        reader.beginObject()
        while (reader.hasNext()) {
            val normalizedKey = reader.nextName().trim().lowercase(Locale.ROOT)
            val entry = CdnMoshi.dictEntryAdapter.fromJson(reader)
            if (normalizedKey.isNotEmpty() && entry != null) {
                result[normalizedKey] = entry
            }
        }
        reader.endObject()
        result
    }.getOrNull()
}

fun parseLevelBatchJson(rawJson: String): CdnLevelBatchPayload? {
    if (rawJson.isBlank()) return null
    return runCatching {
        CdnMoshi.levelBatchAdapter.fromJson(rawJson)
    }.getOrNull()
}

fun parseLevelBatchSource(source: BufferedSource): CdnLevelBatchPayload? {
    return runCatching {
        CdnMoshi.levelBatchAdapter.fromJson(source)
    }.getOrNull()
}

fun parseFeedPackJson(rawJson: String): CdnFeedPackPayload? {
    if (rawJson.isBlank()) return null
    return runCatching {
        CdnMoshi.feedPackAdapter.fromJson(rawJson)
    }.getOrNull()
}

fun parseFeedPackSource(source: BufferedSource): CdnFeedPackPayload? {
    return runCatching {
        JsonReader.of(source).use { reader ->
            CdnMoshi.feedPackAdapter.fromJson(reader)
        }
    }.getOrNull()
}
