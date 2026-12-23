package com.example.data.remote.cdn

import android.content.Context
import com.example.BuildConfig
import com.example.data.local.CdnStateStore
import com.example.data.remote.NetworkClient
import com.example.data.remote.WordMeaningGroup
import com.example.data.remote.WordMeaningSense
import com.example.data.remote.WordMeaningState
import com.example.domain.engine.BuiltMultiplayerPassage
import com.example.domain.engine.MultiplayerPassageBuilder
import com.example.domain.engine.MultiplayerPassageSpec
import com.example.domain.engine.MultiplayerSourceType
import com.example.domain.engine.OfflineLexicon
import com.example.domain.engine.PassageSegmentInput
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.engine.TextCleaner
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.BufferedSource
import okio.buffer
import okio.source
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

/**
 * Layer 2 CDN client backed by static `.json.gz` packs + `manifest.json` on GitHub/jsDelivr.
 *
 * - Thread-safe per-pack [Mutex] prevents duplicate concurrent downloads.
 * - Sends `Accept-Encoding: identity` on `.json.gz` downloads so OkHttp never auto-strips gzip
 *   before SHA-256 verification.
 * - Downloads atomically via `.tmp` -> SHA-256 check -> atomic move -> [CdnStateStore] record.
 */
class CdnPackManager(
    @Suppress("unused")
    private val context: Context?,
    private val client: OkHttpClient = NetworkClient.okHttpClient,
    private val cdnStateStore: CdnStateStore,
    private val baseUrlProvider: () -> String = { BuildConfig.CDN_BASE_URL.trim().trimEnd('/') },
    private val cacheRootDir: File = File(
        requireNotNull(context) { "Either context or cacheRootDir must be provided" }.filesDir,
        "cdn_packs"
    ),
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    constructor(
        context: Context,
        client: OkHttpClient = NetworkClient.okHttpClient,
        cdnStateStore: CdnStateStore,
        baseUrlProvider: () -> String = { BuildConfig.CDN_BASE_URL.trim().trimEnd('/') }
    ) : this(
        context = context,
        client = client,
        cdnStateStore = cdnStateStore,
        baseUrlProvider = baseUrlProvider,
        cacheRootDir = File(context.filesDir, "cdn_packs"),
        clockMs = { System.currentTimeMillis() }
    )

    private val manifestMutex = Mutex()
    private val packMutexes = ConcurrentHashMap<String, Mutex>()

    private val cacheLock = Any()
    private val parsedDictCache = object : LinkedHashMap<String, Map<String, CdnDictionaryEntry>>(3, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Map<String, CdnDictionaryEntry>>?): Boolean {
            return size > MAX_CACHED_DICT_BUCKETS
        }
    }
    private val parsedLevelBatchCache = object : LinkedHashMap<String, CdnLevelBatchPayload>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CdnLevelBatchPayload>?): Boolean {
            return size > MAX_CACHED_LEVEL_BATCHES
        }
    }
    private val parsedFeedPackCache = object : LinkedHashMap<String, CdnFeedPackPayload>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CdnFeedPackPayload>?): Boolean {
            return size > MAX_CACHED_FEED_PACKS
        }
    }

    private fun mutexForPack(packId: String): Mutex =
        packMutexes.computeIfAbsent(packId) { Mutex() }

    private suspend fun resolveBaseUrl(): String {
        val override = runCatching { cdnStateStore.getOverrideBaseUrl() }.getOrNull()
        val raw = override?.takeIf { it.isNotBlank() } ?: baseUrlProvider()
        return raw.trim().trimEnd('/')
    }

    suspend fun refreshManifest(force: Boolean = false): CdnManifest? =
        refreshManifestInternal(force = force, ttlMs = MANIFEST_TTL_MS)

    suspend fun refreshManifestForNews(force: Boolean = false): CdnManifest? =
        refreshManifestInternal(force = force, ttlMs = NEWS_MANIFEST_TTL_MS)

    private suspend fun refreshManifestInternal(
        force: Boolean,
        ttlMs: Long
    ): CdnManifest? = manifestMutex.withLock {
        val baseUrl = resolveBaseUrl()
        if (baseUrl.isBlank()) {
            return@withLock null
        }

        val cachedJson = runCatching { cdnStateStore.getCachedManifestJson() }.getOrNull()
        val cachedManifest = cachedJson?.let(::parseManifestJson)
        val lastCheckedMs = runCatching { cdnStateStore.getManifestLastCheckedMs() }.getOrDefault(0L)
        val nowMs = clockMs()

        if (!force && cachedManifest != null && lastCheckedMs > 0L && (nowMs - lastCheckedMs) < ttlMs) {
            return@withLock cachedManifest
        }

        val cachedEtag = if (cachedManifest != null) {
            runCatching { cdnStateStore.getManifestEtag() }.getOrNull()
        } else {
            null
        }

        return@withLock withContext(Dispatchers.IO) {
            val reqBuilder = Request.Builder()
                .url("$baseUrl/manifest.json")
                .get()
            if (!cachedEtag.isNullOrBlank()) {
                reqBuilder.header("If-None-Match", cachedEtag)
            }

            runCatching {
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.code == 304 && cachedManifest != null) {
                        cdnStateStore.updateManifestLastChecked(nowMs)
                        return@use cachedManifest
                    }
                    if (!resp.isSuccessful) {
                        return@use cachedManifest
                    }
                    val bodyJson = resp.body?.string().orEmpty()
                    val parsed = parseManifestJson(bodyJson) ?: return@use cachedManifest
                    if (parsed.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
                        return@use cachedManifest
                    }
                    val newEtag = resp.header("ETag")
                    cdnStateStore.saveManifest(
                        manifestJson = bodyJson,
                        etag = newEtag,
                        checkedAtMs = nowMs
                    )
                    parsed
                }
            }.getOrElse {
                cachedManifest
            }
        }
    }

    suspend fun getOrFetchDictPackEntry(normalizedWord: String): WordMeaningState.Ready? {
        val norm = PuzzleGenerator.normalizeWord(normalizedWord)
        if (norm.isBlank()) return null

        val bucket = dictBucketFor(norm)
        val packId = "dict_$bucket"
        val baseUrl = resolveBaseUrl()
        val manifest = if (baseUrl.isNotBlank()) {
            refreshManifest(force = false)
        } else {
            runCatching { cdnStateStore.getCachedManifestJson() }.getOrNull()?.let(::parseManifestJson)
        }

        val descriptor = manifest?.dictionaryPacks?.firstOrNull {
            it.id == packId || it.bucket.equals(bucket, ignoreCase = true)
        }
        val relativePath = sanitizeRelativePath(descriptor?.path ?: "dict/$packId.json.gz")
        val localFile = File(cacheRootDir, relativePath)

        val dictMap = ensureAndReadDictPack(
            packId = packId,
            localFile = localFile,
            baseUrl = baseUrl,
            remotePath = descriptor?.path,
            expectedSha256 = descriptor?.sha256
        ) ?: return null

        val candidates = buildList {
            add(norm)
            addAll(OfflineLexicon.candidateLemmas(norm))
        }
        for (candidate in candidates) {
            val entry = dictMap[candidate] ?: continue
            val ready = mapDictionaryEntryToReady(entry, fallbackWord = norm)
            if (ready != null) return ready
        }
        return null
    }

    suspend fun getOrFetchCampaignLevel(level: Int): PassageDocument? {
        if (level !in 1..LevelSpec.MAX_CAMPAIGN_LEVEL) return null

        val batchIndex = (level - 1) / LevelSpec.BATCH_SIZE
        val startLevel = batchIndex * LevelSpec.BATCH_SIZE + 1
        val endLevel = (batchIndex + 1) * LevelSpec.BATCH_SIZE
        val batchId = String.format(Locale.US, "levels_%04d_%04d", startLevel, endLevel)

        val baseUrl = resolveBaseUrl()
        val manifest = if (baseUrl.isNotBlank()) {
            refreshManifest(force = false)
        } else {
            runCatching { cdnStateStore.getCachedManifestJson() }.getOrNull()?.let(::parseManifestJson)
        }

        val descriptor = manifest?.levelBatches?.firstOrNull {
            it.id == batchId || it.batchIndex == batchIndex || level in it.startLevel..it.endLevel
        }
        val relativePath = sanitizeRelativePath(descriptor?.path ?: "levels/$batchId.json.gz")
        val localFile = File(cacheRootDir, relativePath)

        val batchPayload = ensureAndReadLevelBatch(
            packId = batchId,
            localFile = localFile,
            baseUrl = baseUrl,
            remotePath = descriptor?.path,
            expectedSha256 = descriptor?.sha256
        ) ?: return null

        val levelEntry = batchPayload.levels.firstOrNull { it.level == level } ?: return null
        return mapLevelEntryToDocument(levelEntry)
    }

    suspend fun prewarmCampaignBatch(level: Int): Boolean {
        if (level !in 1..LevelSpec.MAX_CAMPAIGN_LEVEL) return false
        return getOrFetchCampaignLevel(level) != null
    }

    /**
     * Downloads and SHA-256 verifies the active campaign batch `.json.gz` to disk
     * without decompressing or parsing all 100 level passages into memory during startup.
     */
    suspend fun prewarmCampaignBatchFileOnly(level: Int): Boolean {
        if (level !in 1..LevelSpec.MAX_CAMPAIGN_LEVEL) return false
        val batchIndex = (level - 1) / LevelSpec.BATCH_SIZE
        val startLevel = batchIndex * LevelSpec.BATCH_SIZE + 1
        val endLevel = (batchIndex + 1) * LevelSpec.BATCH_SIZE
        val batchId = String.format(Locale.US, "levels_%04d_%04d", startLevel, endLevel)

        val baseUrl = resolveBaseUrl()
        if (baseUrl.isBlank()) return false
        val manifest = refreshManifest(force = false) ?: return false
        val descriptor = manifest.levelBatches.firstOrNull {
            it.id == batchId || it.batchIndex == batchIndex || level in it.startLevel..it.endLevel
        } ?: return false
        val relativePath = sanitizeRelativePath(descriptor.path)
        val localFile = File(cacheRootDir, relativePath)

        return mutexForPack(batchId).withLock {
            ensureLocalPackFile(
                packId = batchId,
                localFile = localFile,
                baseUrl = baseUrl,
                remotePath = descriptor.path,
                expectedSha256 = descriptor.sha256,
                onUpdated = {
                    synchronized(cacheLock) { parsedLevelBatchCache.remove(batchId) }
                }
            )
        }
    }

    private suspend fun readCachedManifest(): CdnManifest? =
        runCatching { cdnStateStore.getCachedManifestJson() }.getOrNull()?.let(::parseManifestJson)

    private suspend fun hasVerifiedDiskPack(packId: String, localFile: File): Boolean {
        val installedSha = runCatching { cdnStateStore.getInstalledPackSha(packId) }.getOrNull()
        return localFile.isFile && !installedSha.isNullOrBlank()
    }

    private suspend fun resolveTopicPackInfo(
        topicId: String,
        allowNetwork: Boolean
    ): Triple<String, File, FeedPackDescriptor?>? {
        val cleanId = topicId.trim()
        if (cleanId.isBlank() || cleanId == "surprise_mix") return null

        val baseUrl = resolveBaseUrl()
        val manifest = if (allowNetwork && baseUrl.isNotBlank()) {
            refreshManifest(force = false)
        } else {
            readCachedManifest()
        }

        val defaultPackId = if (cleanId.startsWith("topic_")) cleanId else "topic_$cleanId"
        val descriptor = manifest?.topicPacks?.firstOrNull {
            it.categoryId.equals(cleanId, ignoreCase = true) ||
                it.id.equals(defaultPackId, ignoreCase = true) ||
                it.id.equals(cleanId, ignoreCase = true)
        }
        val packId = descriptor?.id ?: defaultPackId
        val relativePath = sanitizeRelativePath(descriptor?.path ?: "topics/$packId.json.gz")
        val localFile = File(cacheRootDir, relativePath)
        return Triple(packId, localFile, descriptor)
    }

    private suspend fun resolveNewsPackInfo(
        beatId: String,
        allowNetwork: Boolean
    ): Triple<String, File, FeedPackDescriptor?>? {
        val cleanId = beatId.trim()
        if (cleanId.isBlank()) return null

        val baseUrl = resolveBaseUrl()
        val manifest = if (allowNetwork && baseUrl.isNotBlank()) {
            refreshManifestForNews(force = false)
        } else {
            readCachedManifest()
        }

        val defaultPackId = if (cleanId.startsWith("news_")) cleanId else "news_$cleanId"
        val descriptor = manifest?.newsPacks?.firstOrNull {
            it.id.equals(cleanId, ignoreCase = true) ||
                it.categoryId.equals(cleanId, ignoreCase = true) ||
                it.id.equals(defaultPackId, ignoreCase = true)
        }
        val packId = descriptor?.id ?: defaultPackId
        val relativePath = sanitizeRelativePath(descriptor?.path ?: "news/$packId.json.gz")
        val localFile = File(cacheRootDir, relativePath)
        return Triple(packId, localFile, descriptor)
    }

    private suspend fun resolveDailyDeepReadPackInfo(
        allowNetwork: Boolean
    ): Triple<String, File, FeedPackDescriptor?> {
        val baseUrl = resolveBaseUrl()
        val manifest = if (allowNetwork && baseUrl.isNotBlank()) {
            refreshManifestForNews(force = false)
        } else {
            readCachedManifest()
        }

        val descriptor = manifest?.newsPacks?.firstOrNull {
            it.id.equals("daily_deep_read", ignoreCase = true) ||
                it.categoryId.equals("daily_deep_read", ignoreCase = true) ||
                it.path.equals("news/daily_deep_read.json.gz", ignoreCase = true)
        }
        val packId = descriptor?.id ?: "daily_deep_read"
        val relativePath = sanitizeRelativePath(descriptor?.path ?: "news/daily_deep_read.json.gz")
        val localFile = File(cacheRootDir, relativePath)
        return Triple(packId, localFile, descriptor)
    }

    suspend fun hasCachedTopicPack(topicId: String): Boolean {
        val (packId, localFile, _) = resolveTopicPackInfo(topicId, allowNetwork = false) ?: return false
        return hasVerifiedDiskPack(packId, localFile)
    }

    suspend fun hasCachedNewsPack(beatId: String): Boolean {
        val (packId, localFile, _) = resolveNewsPackInfo(beatId, allowNetwork = false) ?: return false
        return hasVerifiedDiskPack(packId, localFile)
    }

    suspend fun hasCachedDailyDeepRead(): Boolean {
        val (packId, localFile, _) = resolveDailyDeepReadPackInfo(allowNetwork = false)
        return hasVerifiedDiskPack(packId, localFile)
    }

    suspend fun hasAnyCachedNewsPack(): Boolean {
        val manifest = readCachedManifest()
        if (manifest != null && manifest.newsPacks.isNotEmpty()) {
            val anyFromManifest = manifest.newsPacks.any { descriptor ->
                val relativePath = sanitizeRelativePath(descriptor.path)
                hasVerifiedDiskPack(descriptor.id, File(cacheRootDir, relativePath))
            }
            if (anyFromManifest) return true
        }
        return hasCachedDailyDeepRead()
    }

    suspend fun hasSyncedNewsToday(todayDateKey: String): Boolean {
        val cleanDate = todayDateKey.trim()
        if (cleanDate.isEmpty()) return false
        val lastSync = runCatching { cdnStateStore.getLastNewsSyncDate() }.getOrNull()
        return lastSync == cleanDate && hasAnyCachedNewsPack()
    }

    /**
     * Downloads all manifest news packs (including Daily Deep Read) to disk only
     * with bounded concurrency so reopening Daily News offline serves every beat
     * without upfront RAM JSON parsing.
     */
    suspend fun prewarmAllNewsPacksFileOnly(
        todayDateKey: String,
        maxConcurrency: Int = 4
    ): Boolean {
        val baseUrl = resolveBaseUrl()
        if (baseUrl.isBlank()) return false
        val manifest = refreshManifestForNews(force = false) ?: return false
        val packs = manifest.newsPacks
        if (packs.isEmpty()) return false

        val semaphore = Semaphore(maxConcurrency.coerceIn(1, 6))
        val results = coroutineScope {
            packs.map { descriptor ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val relativePath = runCatching { sanitizeRelativePath(descriptor.path) }
                            .getOrNull() ?: return@withPermit false
                        val localFile = File(cacheRootDir, relativePath)
                        mutexForPack(descriptor.id).withLock {
                            ensureLocalPackFile(
                                packId = descriptor.id,
                                localFile = localFile,
                                baseUrl = baseUrl,
                                remotePath = descriptor.path,
                                expectedSha256 = descriptor.sha256,
                                allowNetwork = true,
                                onUpdated = {
                                    synchronized(cacheLock) { parsedFeedPackCache.remove(descriptor.id) }
                                }
                            )
                        }
                    }
                }
            }.awaitAll()
        }

        val allSucceeded = results.isNotEmpty() && results.all { it }
        if (allSucceeded && todayDateKey.isNotBlank()) {
            cdnStateStore.setLastNewsSyncDate(todayDateKey.trim())
        }
        return allSucceeded
    }

    suspend fun getOrFetchTopicPassage(
        topicId: String,
        attemptIndex: Int = 0,
        maxWords: Int = 1_400,
        excludeDocumentId: String? = null,
        excludeDocumentIds: Set<String> = emptySet(),
        allowNetwork: Boolean = true
    ): PassageDocument? {
        val cleanId = topicId.trim()
        val baseUrl = resolveBaseUrl()
        val (packId, localFile, descriptor) = resolveTopicPackInfo(cleanId, allowNetwork = allowNetwork)
            ?: return null

        val payload = ensureAndReadFeedPack(
            packId = packId,
            localFile = localFile,
            baseUrl = baseUrl,
            remotePath = descriptor?.path,
            expectedSha256 = descriptor?.sha256,
            allowNetwork = allowNetwork
        ) ?: return null

        return selectFeedArticleDocument(
            articles = payload.articles,
            attemptIndex = attemptIndex,
            maxWords = maxWords,
            excludeDocumentId = excludeDocumentId,
            excludeDocumentIds = excludeDocumentIds,
            docIdPrefix = "cdn_topic_$cleanId",
            isNewsPack = false,
            allowNewsDigest = false
        )
    }

    suspend fun getOrFetchNewsPassage(
        beatId: String,
        attemptIndex: Int = 0,
        maxWords: Int = 1_400,
        excludeDocumentId: String? = null,
        excludeDocumentIds: Set<String> = emptySet(),
        allowNetwork: Boolean = true
    ): PassageDocument? {
        val cleanId = beatId.trim()
        val baseUrl = resolveBaseUrl()
        val (packId, localFile, descriptor) = resolveNewsPackInfo(cleanId, allowNetwork = allowNetwork)
            ?: return null

        val payload = ensureAndReadFeedPack(
            packId = packId,
            localFile = localFile,
            baseUrl = baseUrl,
            remotePath = descriptor?.path,
            expectedSha256 = descriptor?.sha256,
            allowNetwork = allowNetwork
        ) ?: return null

        return selectFeedArticleDocument(
            articles = payload.articles,
            attemptIndex = attemptIndex,
            maxWords = maxWords,
            excludeDocumentId = excludeDocumentId,
            excludeDocumentIds = excludeDocumentIds,
            docIdPrefix = "cdn_news_$cleanId",
            isNewsPack = true,
            allowNewsDigest = true
        )
    }

    suspend fun getOrFetchDailyDeepRead(
        attemptIndex: Int = 0,
        maxWords: Int = 5_000,
        excludeDocumentId: String? = null,
        excludeDocumentIds: Set<String> = emptySet(),
        allowNetwork: Boolean = true
    ): PassageDocument? {
        val baseUrl = resolveBaseUrl()
        val (packId, localFile, descriptor) = resolveDailyDeepReadPackInfo(allowNetwork = allowNetwork)

        val payload = ensureAndReadFeedPack(
            packId = packId,
            localFile = localFile,
            baseUrl = baseUrl,
            remotePath = descriptor?.path,
            expectedSha256 = descriptor?.sha256,
            allowNetwork = allowNetwork
        ) ?: return null

        return selectFeedArticleDocument(
            articles = payload.articles,
            attemptIndex = attemptIndex,
            maxWords = maxWords,
            excludeDocumentId = excludeDocumentId,
            excludeDocumentIds = excludeDocumentIds,
            docIdPrefix = "cdn_deep_read",
            isNewsPack = false,
            allowNewsDigest = false
        )
    }

    suspend fun getOrFetchDailyEdition(
        dateKey: String,
        maxWords: Int = 1_400
    ): PassageDocument? {
        val cleanDate = dateKey.trim()
        if (cleanDate.isBlank()) return null

        val baseUrl = resolveBaseUrl()
        val manifest = if (baseUrl.isNotBlank()) {
            refreshManifestForNews(force = false)
        } else {
            runCatching { cdnStateStore.getCachedManifestJson() }.getOrNull()?.let(::parseManifestJson)
        }

        val descriptor = manifest?.newsPacks?.firstOrNull {
            it.id.equals("daily_edition", ignoreCase = true) ||
                it.categoryId.equals("daily_edition", ignoreCase = true) ||
                it.path.equals("news/daily_edition.json.gz", ignoreCase = true)
        }
        val packId = descriptor?.id ?: "daily_edition"
        val relativePath = sanitizeRelativePath(descriptor?.path ?: "news/daily_edition.json.gz")
        val localFile = File(cacheRootDir, relativePath)

        val payload = ensureAndReadFeedPack(
            packId = packId,
            localFile = localFile,
            baseUrl = baseUrl,
            remotePath = descriptor?.path,
            expectedSha256 = descriptor?.sha256
        ) ?: return null

        val eligible = payload.articles.filter { it.title.isNotBlank() && it.body.isNotBlank() }
        if (eligible.isEmpty()) return null

        val seed = kotlin.math.abs(cleanDate.hashCode())
        val sameDay = eligible.filter { it.publishedDate.trim() == cleanDate }
        val pool = sameDay.ifEmpty { eligible }
        val startIdx = seed % pool.size

        val safeMaxWords = maxWords.coerceIn(250, 5_000)
        for (offset in pool.indices) {
            val article = pool[(startIdx + offset) % pool.size]
            val doc = mapFeedArticleToDocument(
                article = article,
                docId = "daily_${cleanDate}_${article.id}",
                maxWords = safeMaxWords,
                isNewsPack = true,
                customSubtitleOverride = { wc -> "Daily Edition · $cleanDate · $wc words" }
            )
            if (doc != null) return doc
        }
        return null
    }

    /**
     * Fetches all raw segment entries for a specific CDN pack (`TOPIC_PACK`, `NEWS_PACK`,
     * or `LEVEL_BATCH`) using cache-first loading with optional network fallback.
     * Returns a clear failure message if the pack is missing or cannot be downloaded.
     */
    suspend fun loadMultiplayerSegments(
        sourceType: MultiplayerSourceType,
        packId: String,
        allowNetwork: Boolean = true
    ): Result<List<PassageSegmentInput>> {
        val cleanPackId = packId.trim()
        if (cleanPackId.isBlank()) {
            return Result.failure(IllegalArgumentException("Choose a valid CDN pack ID."))
        }
        val baseUrl = resolveBaseUrl()
        val manifest = if (allowNetwork && baseUrl.isNotBlank()) {
            if (sourceType == MultiplayerSourceType.NEWS_PACK) {
                refreshManifestForNews(force = false)
            } else {
                refreshManifest(force = false)
            }
        } else {
            readCachedManifest()
        }

        return when (sourceType) {
            MultiplayerSourceType.LEVEL_BATCH -> {
                val descriptor = manifest?.levelBatches?.firstOrNull {
                    it.id.equals(cleanPackId, ignoreCase = true)
                }
                val resolvedPackId = descriptor?.id ?: cleanPackId
                val relativePath = runCatching {
                    sanitizeRelativePath(descriptor?.path ?: "levels/$resolvedPackId.json.gz")
                }.getOrElse { return Result.failure(it) }
                val localFile = File(cacheRootDir, relativePath)
                val payload = ensureAndReadLevelBatch(
                    packId = resolvedPackId,
                    localFile = localFile,
                    baseUrl = baseUrl,
                    remotePath = descriptor?.path,
                    expectedSha256 = descriptor?.sha256,
                    allowNetwork = allowNetwork
                ) ?: return Result.failure(
                    IllegalStateException("Couldn't load level batch '$resolvedPackId' from CDN. Check your internet connection and retry.")
                )
                val segments = payload.levels
                    .filter { it.body.isNotBlank() }
                    .map { entry ->
                        PassageSegmentInput(
                            id = entry.level.toString(),
                            title = entry.title.trim().ifBlank { "Edition No. ${entry.level}" },
                            body = entry.body,
                            theme = entry.theme,
                            sourceName = "LEVEL_BATCH"
                        )
                    }
                Result.success(segments)
            }

            MultiplayerSourceType.NEWS_PACK -> {
                val descriptor = manifest?.newsPacks?.firstOrNull {
                    it.id.equals(cleanPackId, ignoreCase = true) ||
                        it.categoryId.equals(cleanPackId, ignoreCase = true)
                }
                val resolvedPackId = descriptor?.id ?: cleanPackId
                val relativePath = runCatching {
                    sanitizeRelativePath(descriptor?.path ?: "news/$resolvedPackId.json.gz")
                }.getOrElse { return Result.failure(it) }
                val localFile = File(cacheRootDir, relativePath)
                val payload = ensureAndReadFeedPack(
                    packId = resolvedPackId,
                    localFile = localFile,
                    baseUrl = baseUrl,
                    remotePath = descriptor?.path,
                    expectedSha256 = descriptor?.sha256,
                    allowNetwork = allowNetwork
                ) ?: return Result.failure(
                    IllegalStateException("Couldn't load news pack '$resolvedPackId' from CDN. Check your internet connection and retry.")
                )
                val segments = payload.articles
                    .filter { it.id.isNotBlank() && it.body.isNotBlank() }
                    .map { article ->
                        PassageSegmentInput(
                            id = article.id,
                            title = article.title,
                            body = article.body,
                            theme = article.theme,
                            sourceName = article.sourceName
                        )
                    }
                Result.success(segments)
            }

            MultiplayerSourceType.TOPIC_PACK -> {
                val descriptor = manifest?.topicPacks?.firstOrNull {
                    it.id.equals(cleanPackId, ignoreCase = true) ||
                        it.categoryId.equals(cleanPackId, ignoreCase = true)
                }
                val resolvedPackId = descriptor?.id ?: cleanPackId
                val relativePath = runCatching {
                    sanitizeRelativePath(descriptor?.path ?: "topics/$resolvedPackId.json.gz")
                }.getOrElse { return Result.failure(it) }
                val localFile = File(cacheRootDir, relativePath)
                val payload = ensureAndReadFeedPack(
                    packId = resolvedPackId,
                    localFile = localFile,
                    baseUrl = baseUrl,
                    remotePath = descriptor?.path,
                    expectedSha256 = descriptor?.sha256,
                    allowNetwork = allowNetwork
                ) ?: return Result.failure(
                    IllegalStateException("Couldn't load topic pack '$resolvedPackId' from CDN. Check your internet connection and retry.")
                )
                val segments = payload.articles
                    .filter { it.id.isNotBlank() && it.body.isNotBlank() }
                    .map { article ->
                        PassageSegmentInput(
                            id = article.id,
                            title = article.title,
                            body = article.body,
                            theme = article.theme,
                            sourceName = article.sourceName
                        )
                    }
                Result.success(segments)
            }
        }
    }

    /**
     * Host helper: loads [packId], deterministically picks distinct segment IDs for [targetWordCount]
     * using [seed], computes the SHA-256 `passageHash`, and locks `sharedClues`.
     */
    suspend fun hostPrepareMultiplayerPassage(
        sourceType: MultiplayerSourceType,
        packId: String,
        targetWordCount: Int,
        difficultyLevel: Int,
        displayMode: String = "MIXED",
        seed: Long,
        allowNetwork: Boolean = true,
        requireFullWordCount: Boolean = true
    ): Result<BuiltMultiplayerPassage> {
        val segments = loadMultiplayerSegments(
            sourceType = sourceType,
            packId = packId,
            allowNetwork = allowNetwork
        ).getOrElse { return Result.failure(it) }

        val selectedIds = MultiplayerPassageBuilder.selectSegmentIdsForWordCount(
            segments = segments,
            targetWordCount = targetWordCount,
            seed = seed
        )
        if (selectedIds.isEmpty()) {
            return Result.failure(
                IllegalStateException("No playable passages found in pack '$packId'.")
            )
        }
        val byId = segments.associateBy { it.id }
        val orderedSegments = selectedIds.mapNotNull { byId[it] }

        return MultiplayerPassageBuilder.buildFromOrderedSegments(
            sourceType = sourceType,
            packId = packId,
            orderedSegments = orderedSegments,
            targetWordCount = targetWordCount,
            difficultyLevel = difficultyLevel,
            displayMode = displayMode,
            seed = seed,
            isNewsPack = sourceType == MultiplayerSourceType.NEWS_PACK,
            requireFullWordCount = requireFullWordCount
        )
    }

    /**
     * Participant helper: fetches the exact `(packId, segmentIds)` specified by the host,
     * preserves exact segment order, verifies `passageHash`, and applies locked `sharedClues`.
     */
    suspend fun loadAndBuildMultiplayerPassage(
        spec: MultiplayerPassageSpec,
        expectedPassageHash: String? = spec.sha256Hint.takeIf { it.isNotBlank() },
        allowNetwork: Boolean = true
    ): Result<BuiltMultiplayerPassage> {
        val segments = loadMultiplayerSegments(
            sourceType = spec.sourceType,
            packId = spec.packId,
            allowNetwork = allowNetwork
        ).getOrElse { return Result.failure(it) }

        val byId = segments.associateBy { it.id }
        val missingIds = spec.segmentIds.filter { !byId.containsKey(it) }
        if (missingIds.isNotEmpty()) {
            return Result.failure(
                IllegalStateException(
                    "Pack '${spec.packId}' is missing ${missingIds.size} required passage segment(s). Refresh and retry."
                )
            )
        }
        val orderedSegments = spec.segmentIds.map { id -> byId.getValue(id) }

        return MultiplayerPassageBuilder.buildFromOrderedSegments(
            sourceType = spec.sourceType,
            packId = spec.packId,
            orderedSegments = orderedSegments,
            targetWordCount = spec.targetWordCount,
            difficultyLevel = spec.difficultyLevel,
            displayMode = spec.displayMode,
            seed = spec.seed,
            expectedPassageHash = expectedPassageHash,
            sharedCluesOverride = spec.sharedClues.takeIf { it.isNotEmpty() },
            isNewsPack = spec.sourceType == MultiplayerSourceType.NEWS_PACK,
            requireFullWordCount = false
        )
    }

    private suspend fun ensureAndReadDictPack(
        packId: String,
        localFile: File,
        baseUrl: String,
        remotePath: String?,
        expectedSha256: String?
    ): Map<String, CdnDictionaryEntry>? = mutexForPack(packId).withLock {
        val synced = ensureLocalPackFile(
            packId = packId,
            localFile = localFile,
            baseUrl = baseUrl,
            remotePath = remotePath,
            expectedSha256 = expectedSha256,
            onUpdated = {
                synchronized(cacheLock) { parsedDictCache.remove(packId) }
            }
        )
        if (!synced) return@withLock null

        synchronized(cacheLock) {
            parsedDictCache[packId]?.let { return@withLock it }
        }

        val parsed = withContext(Dispatchers.IO) {
            openPackBufferedSource(localFile)?.use { source ->
                parseDictPackSource(source)
            }
        } ?: return@withLock null
        synchronized(cacheLock) {
            parsedDictCache[packId] = parsed
        }
        parsed
    }

    private suspend fun ensureAndReadLevelBatch(
        packId: String,
        localFile: File,
        baseUrl: String,
        remotePath: String?,
        expectedSha256: String?,
        allowNetwork: Boolean = true
    ): CdnLevelBatchPayload? = mutexForPack(packId).withLock {
        val synced = ensureLocalPackFile(
            packId = packId,
            localFile = localFile,
            baseUrl = baseUrl,
            remotePath = remotePath,
            expectedSha256 = expectedSha256,
            allowNetwork = allowNetwork,
            onUpdated = {
                synchronized(cacheLock) { parsedLevelBatchCache.remove(packId) }
            }
        )
        if (!synced) return@withLock null

        synchronized(cacheLock) {
            parsedLevelBatchCache[packId]?.let { return@withLock it }
        }

        val parsed = withContext(Dispatchers.IO) {
            openPackBufferedSource(localFile)?.use { source ->
                parseLevelBatchSource(source)
            }
        } ?: return@withLock null
        synchronized(cacheLock) {
            parsedLevelBatchCache[packId] = parsed
        }
        parsed
    }

    private suspend fun ensureAndReadFeedPack(
        packId: String,
        localFile: File,
        baseUrl: String,
        remotePath: String?,
        expectedSha256: String?,
        allowNetwork: Boolean = true
    ): CdnFeedPackPayload? = mutexForPack(packId).withLock {
        val synced = ensureLocalPackFile(
            packId = packId,
            localFile = localFile,
            baseUrl = baseUrl,
            remotePath = remotePath,
            expectedSha256 = expectedSha256,
            allowNetwork = allowNetwork,
            onUpdated = {
                synchronized(cacheLock) { parsedFeedPackCache.remove(packId) }
            }
        )
        if (!synced) return@withLock null

        synchronized(cacheLock) {
            parsedFeedPackCache[packId]?.let { return@withLock it }
        }

        val parsed = withContext(Dispatchers.IO) {
            openPackBufferedSource(localFile)?.use { source ->
                parseFeedPackSource(source)
            }
        } ?: return@withLock null
        synchronized(cacheLock) {
            parsedFeedPackCache[packId] = parsed
        }
        parsed
    }

    private suspend fun ensureLocalPackFile(
        packId: String,
        localFile: File,
        baseUrl: String,
        remotePath: String?,
        expectedSha256: String?,
        allowNetwork: Boolean = true,
        onUpdated: () -> Unit
    ): Boolean {
        val installedSha = runCatching { cdnStateStore.getInstalledPackSha(packId) }.getOrNull()
        val hasVerifiedDiskFile = localFile.isFile && !installedSha.isNullOrBlank()
        val matchesManifest = expectedSha256.isNullOrBlank() ||
            installedSha.equals(expectedSha256, ignoreCase = true)

        if (hasVerifiedDiskFile && matchesManifest) {
            return true
        }

        if (!allowNetwork || baseUrl.isBlank() || remotePath.isNullOrBlank() || expectedSha256.isNullOrBlank()) {
            return hasVerifiedDiskFile
        }

        val downloadSucceeded = withContext(Dispatchers.IO) {
            downloadAndVerifyAtomically(
                url = "$baseUrl/${remotePath.trimStart('/')}",
                targetFile = localFile,
                expectedSha256 = expectedSha256
            )
        }

        if (downloadSucceeded) {
            cdnStateStore.setInstalledPackSha(packId, expectedSha256.lowercase(Locale.ROOT))
            onUpdated()
            return true
        }

        return hasVerifiedDiskFile
    }

    private fun downloadAndVerifyAtomically(
        url: String,
        targetFile: File,
        expectedSha256: String
    ): Boolean {
        val parent = targetFile.parentFile ?: return false
        if (!parent.exists() && !parent.mkdirs() && !parent.isDirectory) return false
        val tmpFile = File(parent, "${targetFile.name}.tmp")
        if (tmpFile.exists()) {
            tmpFile.delete()
        }

        return runCatching {
            val req = Request.Builder()
                .url(url)
                // CRITICAL: prevent OkHttp from auto-injecting Accept-Encoding: gzip and gunzipping
                // before we verify the manifest SHA-256 against the raw .json.gz bytes.
                .header("Accept-Encoding", "identity")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    tmpFile.delete()
                    return@use false
                }
                val body = resp.body ?: run {
                    tmpFile.delete()
                    return@use false
                }

                val digest = MessageDigest.getInstance("SHA-256")
                var totalBytes = 0L
                body.byteStream().use { input ->
                    tmpFile.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalBytes += read
                            if (totalBytes > MAX_PACK_BYTES) {
                                tmpFile.delete()
                                return@use false
                            }
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }

                if (totalBytes <= 0L) {
                    tmpFile.delete()
                    return@use false
                }

                val actualSha = digest.digest().toHexLower()
                if (!actualSha.equals(expectedSha256.trim(), ignoreCase = true)) {
                    tmpFile.delete()
                    return@use false
                }

                val headerPrefix = readHeaderPrefix(tmpFile, maxBytes = 64)
                if (!isGzipBytes(headerPrefix) && !looksLikeJsonObject(headerPrefix)) {
                    tmpFile.delete()
                    return@use false
                }

                moveAtomically(tmpFile, targetFile)
                true
            }
        }.getOrElse {
            tmpFile.delete()
            false
        }
    }

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: Exception) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    private fun readHeaderPrefix(file: File, maxBytes: Int = 64): ByteArray {
        val buf = ByteArray(maxBytes)
        val count = FileInputStream(file).use { it.read(buf) }
        return if (count <= 0) ByteArray(0) else buf.copyOf(count)
    }

    private fun openPackBufferedSource(file: File): BufferedSource? {
        if (!file.isFile || file.length() <= 0L) return null
        return runCatching {
            val buffered = BufferedInputStream(FileInputStream(file), STREAM_BUFFER_BYTES)
            buffered.mark(64)
            val header = ByteArray(64)
            val readCount = buffered.read(header)
            if (readCount <= 0) {
                buffered.close()
                return@runCatching null
            }
            val prefix = header.copyOf(readCount)
            buffered.reset()
            when {
                isGzipBytes(prefix) -> GZIPInputStream(buffered, STREAM_BUFFER_BYTES).source().buffer()
                looksLikeJsonObject(prefix) -> buffered.source().buffer()
                else -> {
                    buffered.close()
                    null
                }
            }
        }.getOrNull()
    }

    private fun mapDictionaryEntryToReady(
        entry: CdnDictionaryEntry,
        fallbackWord: String
    ): WordMeaningState.Ready? {
        val groups = entry.meanings.mapNotNull { group ->
            val senses = group.senses.mapNotNull { sense ->
                val cleanDef = sense.definition.trim()
                if (cleanDef.isBlank()) return@mapNotNull null
                WordMeaningSense(
                    definition = cleanDef,
                    example = sense.example?.trim()?.takeIf { it.isNotBlank() },
                    synonyms = sense.synonyms.filter { it.isNotBlank() },
                    antonyms = sense.antonyms.filter { it.isNotBlank() }
                )
            }
            if (senses.isEmpty()) return@mapNotNull null
            WordMeaningGroup(
                partOfSpeech = group.partOfSpeech.trim().ifBlank { "Meaning" },
                senses = senses,
                synonyms = group.synonyms.filter { it.isNotBlank() },
                antonyms = group.antonyms.filter { it.isNotBlank() }
            )
        }

        val firstGroup = groups.firstOrNull() ?: return null
        val firstSense = firstGroup.senses.firstOrNull() ?: return null

        val allSyns = (entry.synonyms + groups.flatMap { it.synonyms })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(8)
        val allAnts = (entry.antonyms + groups.flatMap { it.antonyms })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(8)

        val displayWord = entry.word.trim().ifBlank { fallbackWord }
            .replaceFirstChar { it.uppercaseChar() }

        return WordMeaningState.Ready(
            word = displayWord,
            partOfSpeech = firstGroup.partOfSpeech,
            definition = firstSense.definition,
            synonym = allSyns.firstOrNull(),
            antonym = allAnts.firstOrNull(),
            isOffline = false,
            phonetic = entry.phonetic?.trim()?.takeIf { it.isNotBlank() },
            meanings = groups,
            synonyms = allSyns,
            antonyms = allAnts,
            sourceLabel = "CDN",
            isRefreshingDetails = false
        )
    }

    private fun mapLevelEntryToDocument(entry: CdnLevelEntry): PassageDocument? {
        val body = entry.body.trim()
        if (body.isBlank()) return null
        val actualWords = if (entry.wordCount > 0) entry.wordCount else TextCleaner.countWords(body)
        val resolvedTheme = resolvePassageTheme(entry.theme)
        return PassageDocument(
            id = "cdn_lv_${entry.level}",
            title = entry.title.trim().ifBlank { "Edition No. ${entry.level}" },
            subtitle = "Level ${entry.level} · $actualWords words · CDN Edition",
            source = PassageSource.OFFLINE_LEVEL,
            theme = resolvedTheme,
            cleanedBody = body,
            wordCount = actualWords,
            handcraftedClues = entry.handcraftedClues
        )
    }

    private fun selectFeedArticleDocument(
        articles: List<CdnFeedArticle>,
        attemptIndex: Int,
        maxWords: Int,
        excludeDocumentId: String?,
        docIdPrefix: String,
        isNewsPack: Boolean,
        excludeDocumentIds: Set<String> = emptySet(),
        allowNewsDigest: Boolean = false
    ): PassageDocument? {
        val eligible = articles.filter { it.title.isNotBlank() && it.body.isNotBlank() }
        if (eligible.isEmpty()) return null

        val excludeImmediate = if (!excludeDocumentId.isNullOrBlank()) {
            eligible.filter { article ->
                val fullId = "${docIdPrefix}_${article.id}"
                article.id != excludeDocumentId && fullId != excludeDocumentId
            }.ifEmpty { eligible }
        } else {
            eligible
        }

        val unseenCandidates = if (excludeDocumentIds.isNotEmpty()) {
            excludeImmediate.filter { article ->
                val fullId = "${docIdPrefix}_${article.id}"
                article.id !in excludeDocumentIds && fullId !in excludeDocumentIds
            }.ifEmpty { excludeImmediate }
        } else {
            excludeImmediate
        }

        val safeMaxWords = maxWords.coerceIn(250, 5_000)

        // For medium/high word budgets, prioritize longer cohesive articles while still rotating by attemptIndex.
        val rankedLeadPool = if (safeMaxWords >= 600) {
            unseenCandidates.sortedWith(
                compareByDescending<CdnFeedArticle> { it.publishedDate }
                    .thenByDescending { if (it.wordCount > 0) it.wordCount else TextCleaner.countWords(it.body) }
            )
        } else {
            unseenCandidates
        }

        val startIdx = attemptIndex.coerceAtLeast(0) % rankedLeadPool.size
        var leadArticle: CdnFeedArticle? = null
        var leadDoc: PassageDocument? = null
        for (offset in rankedLeadPool.indices) {
            val candidate = rankedLeadPool[(startIdx + offset) % rankedLeadPool.size]
            val doc = mapFeedArticleToDocument(
                article = candidate,
                docId = "${docIdPrefix}_${candidate.id}",
                maxWords = safeMaxWords,
                isNewsPack = isNewsPack
            )
            if (doc != null) {
                leadArticle = candidate
                leadDoc = doc
                break
            }
        }
        if (leadArticle == null || leadDoc == null) return null
        if (!allowNewsDigest || leadDoc.wordCount >= safeMaxWords - 90 || eligible.size <= 1) {
            return leadDoc
        }

        // News Digest mode: append additional stories from the same beat cleanly with headline dividers.
        val usedIds = HashSet<String>().apply { add(leadArticle.id) }
        val bodyBuilder = StringBuilder(leadDoc.cleanedBody.trim())
        var totalWords = leadDoc.wordCount
        var usedCount = 1

        val orderedExtras = buildList {
            for (article in rankedLeadPool) {
                if (article.id !in usedIds) add(article)
            }
            for (article in eligible) {
                if (article.id !in usedIds && none { it.id == article.id }) add(article)
            }
        }

        for (extra in orderedExtras) {
            val budgetLeft = safeMaxWords - totalWords
            if (budgetLeft < 90) break
            val scrubbedExtra = if (isNewsPack) {
                TextCleaner.stripPhotoCredits(extra.body)
            } else {
                extra.body
            }
            val extraTitle = extra.title.trim()
            val titleWords = TextCleaner.countWords(extraTitle)
            if (budgetLeft - titleWords < 60) continue
            val scaledExtra = TextCleaner.cleanCustomText(scrubbedExtra, maxWords = budgetLeft - titleWords)
            val extraWords = TextCleaner.countWords(scaledExtra)
            if (extraWords < 60 || scaledExtra.isBlank()) continue
            bodyBuilder.append("\n\n———\n\n")
            if (extraTitle.isNotBlank()) {
                bodyBuilder.append(extraTitle).append("\n\n")
            }
            bodyBuilder.append(scaledExtra)
            usedIds.add(extra.id)
            totalWords += titleWords + extraWords
            usedCount += 1
        }

        if (usedCount <= 1) return leadDoc
        val finalBody = bodyBuilder.toString().trim()
        val finalWords = TextCleaner.countWords(finalBody)
        return leadDoc.copy(
            cleanedBody = finalBody,
            wordCount = finalWords,
            subtitle = "Digest ($usedCount stories) · $finalWords words"
        )
    }

    private fun mapFeedArticleToDocument(
        article: CdnFeedArticle,
        docId: String,
        maxWords: Int,
        isNewsPack: Boolean,
        customSubtitleOverride: ((Int) -> String)? = null
    ): PassageDocument? {
        val scrubbedBody = if (isNewsPack) {
            TextCleaner.stripPhotoCredits(article.body)
        } else {
            article.body
        }
        val scaledBody = TextCleaner.cleanCustomText(scrubbedBody, maxWords = maxWords)
        val wordCount = TextCleaner.countWords(scaledBody)
        if (wordCount < 110 || scaledBody.isBlank()) return null

        val resolvedTheme = resolvePassageTheme(article.theme)
        val resolvedSource = if (isNewsPack) {
            PassageSource.NEWS
        } else {
            resolveTopicSource(article.sourceName)
        }
        val subtitle = customSubtitleOverride?.invoke(wordCount) ?: run {
            val base = article.subtitle.trim().ifBlank {
                article.sourceName.trim().ifBlank { resolvedSource.label }
            }
            "$base · $wordCount words"
        }

        return PassageDocument(
            id = docId,
            title = article.title.trim(),
            subtitle = subtitle,
            source = resolvedSource,
            theme = resolvedTheme,
            cleanedBody = scaledBody,
            wordCount = wordCount,
            sourceUrl = article.sourceUrl?.trim()?.takeIf { it.startsWith("http") }
        )
    }

    private fun resolveTopicSource(rawSourceName: String): PassageSource {
        val lower = rawSourceName.trim().lowercase(Locale.ROOT)
        return when {
            lower.contains("arxiv") || lower.contains("openalex") || lower.contains("europepmc") || lower.contains("research") ->
                PassageSource.RESEARCH
            lower.contains("gutenberg") || lower.contains("gutendex") || lower.contains("wikisource") || lower.contains("literature") ->
                PassageSource.LITERATURE
            lower.contains("rss") || lower.contains("news") || lower.contains("guardian") || lower.contains("bbc") || lower.contains("npr") || lower.contains("spaceflight") ->
                PassageSource.NEWS
            else -> PassageSource.WIKIPEDIA
        }
    }

    private fun resolvePassageTheme(rawTheme: String): PassageTheme {
        val cleaned = rawTheme.trim().uppercase(Locale.ROOT)
        PassageTheme.entries.firstOrNull { it.name == cleaned }?.let { return it }
        return when (cleaned) {
            "SCIENCE", "SPACE", "PHYSICS" -> PassageTheme.ASTRONOMY
            "NATURE", "HEALTH", "MEDICINE" -> PassageTheme.BIOLOGY
            "TECH", "AI", "CYBER", "COMPUTING" -> PassageTheme.TECHNOLOGY
            "ECONOMY", "FINANCE", "LAW" -> PassageTheme.HISTORY
            "BOOKS", "ARTS" -> PassageTheme.LITERATURE
            "CULTURE", "NEWS", "INDIA", "ASIA", "SOCIETY", "SPORTS" -> PassageTheme.WORLD
            else -> PassageTheme.MIXED
        }
    }

    private fun dictBucketFor(normalizedWord: String): String {
        val first = normalizedWord.firstOrNull() ?: return "other"
        return if (first in 'a'..'z') first.toString() else "other"
    }

    private fun sanitizeRelativePath(path: String): String {
        val clean = path.trim().trimStart('/').replace('\\', '/')
        require(!clean.contains("..")) { "Invalid relative CDN path: $path" }
        return clean
    }

    private fun isGzipBytes(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()

    private fun looksLikeJsonObject(bytes: ByteArray): Boolean {
        for (b in bytes) {
            val ch = b.toInt().toChar()
            if (ch.isWhitespace()) continue
            return ch == '{'
        }
        return false
    }

    private fun ByteArray.toHexLower(): String = joinToString(separator = "") { b ->
        "%02x".format(Locale.US, b.toInt() and 0xff)
    }

    companion object {
        private const val SUPPORTED_SCHEMA_VERSION = 1
        private const val MANIFEST_TTL_MS = 6L * 60L * 60L * 1000L
        private const val NEWS_MANIFEST_TTL_MS = 15L * 60L * 1000L
        private const val MAX_PACK_BYTES = 48L * 1024L * 1024L
        private const val STREAM_BUFFER_BYTES = 16 * 1024
        private const val MAX_CACHED_DICT_BUCKETS = 2
        private const val MAX_CACHED_LEVEL_BATCHES = 1
        private const val MAX_CACHED_FEED_PACKS = 3
    }
}
