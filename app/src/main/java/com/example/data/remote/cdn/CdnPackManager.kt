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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.BufferedSource
import okio.buffer
import okio.source
import com.squareup.moshi.JsonReader
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream

data class TopicPassageSelection(
    val document: PassageDocument,
    val includedDocumentIds: List<String>
)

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
    private val dictWordlistMutex = Mutex()
    private val packMutexes = ConcurrentHashMap<String, Mutex>()
    private val dictCancelRequested = AtomicBoolean(false)
    private val activeDictCall = AtomicReference<Call?>(null)

    /** Immediately aborts any in-flight offline dictionary HTTP request and stops remaining packs. */
    fun cancelActiveDictDownload() {
        dictCancelRequested.set(true)
        activeDictCall.getAndSet(null)?.cancel()
    }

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

    /** Clears only parsed in-memory LRU caches; verified `.json.gz` disk files stay intact. */
    fun clearMemoryCaches() {
        synchronized(cacheLock) {
            parsedDictCache.clear()
            parsedLevelBatchCache.clear()
            parsedFeedPackCache.clear()
        }
    }

    internal fun cachedPackCounts(): Triple<Int, Int, Int> = synchronized(cacheLock) {
        Triple(parsedDictCache.size, parsedLevelBatchCache.size, parsedFeedPackCache.size)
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

    suspend fun getCachedManifestVersion(): String? =
        runCatching { cdnStateStore.getCachedManifestJson() }
            .getOrNull()
            ?.let(::parseManifestJson)
            ?.contentVersion
            ?.takeIf { it.isNotBlank() }

    /**
     * Strictly fetches a fresh `manifest.json` from the network (bypassing TTL, ETag, and HTTP
     * caches), clears parsed in-memory pack caches on success, and returns a [Result] so Settings
     * can report success vs. offline/error explicitly instead of silently serving stale cache.
     *
     * For jsDelivr `@branch` URLs, jsDelivr ignores `?t=` query params and caches `manifest.json`
     * until purged, so we query `raw.githubusercontent.com` first and fall back to [baseUrl].
     */
    suspend fun forceRefreshManifestFromNetwork(): Result<CdnManifest> = manifestMutex.withLock {
        val baseUrl = resolveBaseUrl()
        if (baseUrl.isBlank()) {
            return@withLock Result.failure(IllegalStateException("CDN URL is not configured."))
        }

        val nowMs = clockMs()
        val candidateUrls = buildManifestRefreshUrls(baseUrl = baseUrl, nowMs = nowMs, force = true)
        withContext(Dispatchers.IO) {
            var lastError: Throwable? = null
            for (url in candidateUrls) {
                val req = Request.Builder()
                    .url(url)
                    .header("Cache-Control", "no-cache")
                    .get()
                    .build()

                val attempt = runCatching {
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            error("HTTP ${resp.code}")
                        }
                        val bodyJson = resp.body?.string().orEmpty()
                        val parsed = parseManifestJson(bodyJson)
                            ?: error("Invalid manifest response")
                        if (parsed.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
                            error("Unsupported manifest schema v${parsed.schemaVersion}")
                        }
                        val newEtag = resp.header("ETag")
                        cdnStateStore.saveManifest(
                            manifestJson = bodyJson,
                            etag = newEtag,
                            checkedAtMs = nowMs
                        )
                        clearMemoryCaches()
                        parsed
                    }
                }
                if (attempt.isSuccess) {
                    return@withContext attempt
                }
                lastError = attempt.exceptionOrNull()
            }
            Result.failure(lastError ?: IllegalStateException("Failed to refresh manifest."))
        }
    }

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

        val cachedEtag = if (!force && cachedManifest != null) {
            runCatching { cdnStateStore.getManifestEtag() }.getOrNull()
        } else {
            null
        }

        val candidateUrls = buildManifestRefreshUrls(baseUrl = baseUrl, nowMs = nowMs, force = force)
        return@withLock withContext(Dispatchers.IO) {
            for (manifestUrl in candidateUrls) {
                val reqBuilder = Request.Builder()
                    .url(manifestUrl)
                    .get()
                if (force) {
                    reqBuilder.header("Cache-Control", "no-cache")
                } else if (!cachedEtag.isNullOrBlank()) {
                    reqBuilder.header("If-None-Match", cachedEtag)
                }

                val fetched = runCatching {
                    client.newCall(reqBuilder.build()).execute().use { resp ->
                        if (!force && resp.code == 304 && cachedManifest != null) {
                            cdnStateStore.updateManifestLastChecked(nowMs)
                            return@use cachedManifest
                        }
                        if (!resp.isSuccessful) {
                            return@use null
                        }
                        val bodyJson = resp.body?.string().orEmpty()
                        val parsed = parseManifestJson(bodyJson) ?: return@use null
                        if (parsed.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
                            return@use null
                        }
                        val newEtag = resp.header("ETag")
                        cdnStateStore.saveManifest(
                            manifestJson = bodyJson,
                            etag = newEtag,
                            checkedAtMs = nowMs
                        )
                        if (force) {
                            clearMemoryCaches()
                        }
                        parsed
                    }
                }.getOrNull()

                if (fetched != null) {
                    return@withContext fetched
                }
            }
            cachedManifest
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

    private suspend fun resolveLocalDictFile(norm: String): Pair<String, File>? {
        val bucket = dictBucketFor(norm)
        val packId = "dict_$bucket"
        val manifest = readCachedManifest()
        val descriptor = manifest?.dictionaryPacks?.firstOrNull {
            it.id == packId || it.bucket.equals(bucket, ignoreCase = true)
        }
        val relativePath = runCatching {
            sanitizeRelativePath(descriptor?.path ?: "dict/$packId.json.gz")
        }.getOrNull() ?: return null
        return packId to File(cacheRootDir, relativePath)
    }

    /**
     * Checks if the dictionary pack for [normalizedWord]'s starting letter is already present on disk.
     */
    suspend fun hasCachedDictPack(normalizedWord: String): Boolean {
        val norm = PuzzleGenerator.normalizeWord(normalizedWord)
        if (norm.isBlank()) return false
        val (_, localFile) = resolveLocalDictFile(norm) ?: return false
        return localFile.isFile && localFile.length() > 0L
    }

    /**
     * Disk/memory-only dictionary lookup against already-downloaded `dict_*.json.gz` packs.
     * Performs zero network calls and never refreshes `manifest.json`, keeping clue enrichment fast.
     */
    suspend fun getCachedDictPackEntry(normalizedWord: String): WordMeaningState.Ready? {
        val norm = PuzzleGenerator.normalizeWord(normalizedWord)
        if (norm.isBlank()) return null

        val (packId, localFile) = resolveLocalDictFile(norm) ?: return null
        if (!localFile.isFile || localFile.length() <= 0L) return null

        val dictMap = mutexForPack(packId).withLock {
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
        } ?: return null

        val candidates = buildList {
            add(norm)
            addAll(OfflineLexicon.candidateLemmas(norm))
        }
        for (candidate in candidates) {
            val entry = dictMap[candidate] ?: continue
            val ready = mapDictionaryEntryToReady(entry, fallbackWord = norm)
            if (ready != null) return ready.copy(isOffline = true)
        }
        return null
    }

    /**
     * Ensures all CDN dictionary packs (`dict_*.json.gz`) listed in `manifest.json` are downloaded
     * and SHA-256 verified on disk, then streams out only their clean alphabetic keys into a single
     * compact cache file (`word_swarm/cdn_words_cache.txt`) for instant offline Word Swarm play.
     */
    suspend fun ensureAllDictionaryWordsLoaded(
        onProgress: (downloaded: Int, total: Int) -> Unit = { _, _ -> }
    ): List<String> = dictWordlistMutex.withLock {
        val cacheFile = File(cacheRootDir, "word_swarm/cdn_words_cache.txt")
        val baseUrl = resolveBaseUrl()
        val manifest = if (baseUrl.isNotBlank()) {
            refreshManifest(force = false)
        } else {
            readCachedManifest()
        }

        val descriptors = manifest?.dictionaryPacks.orEmpty()
            .filter { it.id.isNotBlank() && it.path.isNotBlank() }
        val manifestSig = if (descriptors.isNotEmpty()) {
            buildDictManifestSignature(manifest?.contentVersion.orEmpty(), descriptors)
        } else {
            null
        }

        val existingCache = withContext(Dispatchers.IO) { readCachedWordlistFile(cacheFile) }
        if (manifestSig != null && existingCache != null && existingCache.first == manifestSig && existingCache.second.isNotEmpty()) {
            onProgress(descriptors.size, descriptors.size)
            return@withLock existingCache.second
        }

        if (descriptors.isEmpty()) {
            // Offline with no manifest: return existing cached wordlist or scan any local dict/*.json.gz packs.
            if (existingCache != null && existingCache.second.isNotEmpty()) {
                return@withLock existingCache.second
            }
            return@withLock withContext(Dispatchers.IO) {
                scanLocalDictFilesForWords(File(cacheRootDir, "dict"))
            }
        }

        val total = descriptors.size
        val completedCount = AtomicInteger(0)
        val semaphore = Semaphore(DICT_DOWNLOAD_CONCURRENCY)

        val readyFiles = coroutineScope {
            descriptors.map { desc ->
                async(Dispatchers.IO) {
                    val relativePath = runCatching { sanitizeRelativePath(desc.path) }.getOrNull()
                        ?: return@async null.also { onProgress(completedCount.incrementAndGet(), total) }
                    val localFile = File(cacheRootDir, relativePath)
                    val available = semaphore.withPermit {
                        mutexForPack(desc.id).withLock {
                            ensureLocalPackFile(
                                packId = desc.id,
                                localFile = localFile,
                                baseUrl = baseUrl,
                                remotePath = desc.path,
                                expectedSha256 = desc.sha256,
                                allowNetwork = baseUrl.isNotBlank(),
                                onUpdated = {
                                    synchronized(cacheLock) { parsedDictCache.remove(desc.id) }
                                }
                            )
                        }
                    }
                    onProgress(completedCount.incrementAndGet(), total)
                    if (available && localFile.isFile) localFile else null
                }
            }.awaitAll().filterNotNull()
        }

        if (readyFiles.isEmpty()) {
            return@withLock existingCache?.second.orEmpty()
        }

        val extracted = withContext(Dispatchers.IO) {
            val collected = LinkedHashSet<String>(65_536)
            existingCache?.second?.forEach { if (isCleanSwarmWord(it)) collected.add(it) }
            for (file in readyFiles) {
                extractDictPackKeys(file, collected)
            }
            val wordList = collected.toList()
            val sigToWrite = if (readyFiles.size == total && manifestSig != null) {
                manifestSig
            } else {
                "partial:${readyFiles.size}/$total"
            }
            if (wordList.isNotEmpty()) {
                writeCachedWordlistFile(cacheFile, sigToWrite, wordList)
            }
            wordList
        }
        extracted
    }

    /**
     * Reads already-cached CDN words from disk without any network calls or gzip parsing.
     * Used by Meaningful Words (`WORD_SWARM`) so opening a game stays instant (<0.5s).
     */
    suspend fun loadCachedWordlistOnly(): List<String> = withContext(Dispatchers.IO) {
        val cacheFile = File(cacheRootDir, "word_swarm/cdn_words_cache.txt")
        readCachedWordlistFile(cacheFile)?.second.orEmpty()
    }

    /**
     * Inspects local disk state against the cached (or optionally refreshed) CDN manifest to
     * report exact offline dictionary pack progress for Settings.
     */
    suspend fun getOfflineDictStatus(allowManifestRefresh: Boolean = false): OfflineDictStatus {
        val baseUrl = resolveBaseUrl()
        val manifest = if (allowManifestRefresh && baseUrl.isNotBlank()) {
            refreshManifest(force = false)
        } else {
            readCachedManifest()
        }

        val descriptors = manifest?.dictionaryPacks.orEmpty()
            .filter { it.id.isNotBlank() && it.path.isNotBlank() }

        if (descriptors.isEmpty()) {
            val dictDir = File(cacheRootDir, "dict")
            val localFiles = withContext(Dispatchers.IO) {
                dictDir.listFiles { f -> f.isFile && (f.name.endsWith(".json.gz") || f.name.endsWith(".json")) }
                    ?.toList()
                    .orEmpty()
            }
            val bytes = localFiles.sumOf { it.length().coerceAtLeast(0L) }
            return OfflineDictStatus(
                downloadedPacks = localFiles.size.coerceAtMost(DEFAULT_DICT_PACK_COUNT),
                totalPacks = DEFAULT_DICT_PACK_COUNT,
                downloadedBytes = bytes,
                totalBytes = 0L,
                isDownloading = false,
                isStatusLoaded = true
            )
        }

        var downloadedPacks = 0
        var downloadedBytes = 0L
        var totalBytes = 0L

        for (desc in descriptors) {
            val expectedBytes = desc.compressedBytes.coerceAtLeast(0L)
            totalBytes += expectedBytes
            val relativePath = runCatching { sanitizeRelativePath(desc.path) }.getOrNull() ?: continue
            val localFile = File(cacheRootDir, relativePath)
            val installedSha = runCatching { cdnStateStore.getInstalledPackSha(desc.id) }.getOrNull()
            val verified = localFile.isFile && !installedSha.isNullOrBlank() &&
                (desc.sha256.isBlank() || installedSha.equals(desc.sha256, ignoreCase = true))
            if (verified) {
                downloadedPacks++
                downloadedBytes += localFile.length().takeIf { it > 0L } ?: expectedBytes
            }
        }

        return OfflineDictStatus(
            downloadedPacks = downloadedPacks,
            totalPacks = descriptors.size,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            isDownloading = false,
            isStatusLoaded = true
        )
    }

    /**
     * Aborts any active download and removes downloaded dictionary packs & SHAs so Cancel returns
     * the Offline Dictionary card cleanly to its natural 0% state.
     */
    suspend fun clearPartialDictionaryPacks(): OfflineDictStatus {
        cancelActiveDictDownload()
        dictWordlistMutex.withLock {
            val manifest = readCachedManifest()
            val packIds = buildSet {
                manifest?.dictionaryPacks?.forEach { if (it.id.isNotBlank()) add(it.id) }
                for (ch in 'a'..'z') add("dict_$ch")
            }
            withContext(Dispatchers.IO) {
                val dictDir = File(cacheRootDir, "dict")
                if (dictDir.isDirectory) {
                    dictDir.listFiles()?.forEach { file ->
                        if (file.isFile) runCatching { file.delete() }
                    }
                }
                val cacheFile = File(cacheRootDir, "word_swarm/cdn_words_cache.txt")
                if (cacheFile.isFile) runCatching { cacheFile.delete() }
            }
            packIds.forEach { id ->
                runCatching { cdnStateStore.clearInstalledPackSha(id) }
            }
            synchronized(cacheLock) {
                parsedDictCache.clear()
            }
        }
        return getOfflineDictStatus(allowManifestRefresh = false).copy(
            isDownloading = false,
            activePackLabel = null,
            errorMessage = null,
            isStatusLoaded = true
        )
    }

    /**
     * Sequentially downloads and SHA-256 verifies all missing `dict_*.json.gz` packs (most-used
     * starting letters first) so the Settings progress bar stays accurate, memory stays tiny,
     * and canceling resumes cleanly from the remaining packs.
     */
    suspend fun downloadAllDictionaryPacks(
        onProgress: (OfflineDictStatus) -> Unit = {}
    ): Result<OfflineDictStatus> = dictWordlistMutex.withLock {
        dictCancelRequested.set(false)
        val baseUrl = resolveBaseUrl()
        val manifest = if (baseUrl.isNotBlank()) {
            refreshManifest(force = false)
        } else {
            readCachedManifest()
        }

        val rawDescriptors = manifest?.dictionaryPacks.orEmpty()
            .filter { it.id.isNotBlank() && it.path.isNotBlank() }

        if (rawDescriptors.isEmpty()) {
            return@withLock Result.failure(
                IllegalStateException("Couldn't reach the dictionary server. Check your internet connection and retry.")
            )
        }

        val descriptors = rawDescriptors.sortedBy { dictPriorityRank(it.bucket, it.id) }
        val totalPacks = descriptors.size
        val totalBytes = descriptors.sumOf { it.compressedBytes.coerceAtLeast(0L) }

        var downloadedPacks = 0
        var downloadedBytes = 0L
        var newlyDownloadedPacks = 0
        val verifiedFiles = ArrayList<File>(totalPacks)
        val pendingDescriptors = ArrayList<DictPackDescriptor>(totalPacks)

        for (desc in descriptors) {
            val relativePath = runCatching { sanitizeRelativePath(desc.path) }.getOrNull() ?: continue
            val localFile = File(cacheRootDir, relativePath)
            val installedSha = runCatching { cdnStateStore.getInstalledPackSha(desc.id) }.getOrNull()
            val verified = localFile.isFile && !installedSha.isNullOrBlank() &&
                (desc.sha256.isBlank() || installedSha.equals(desc.sha256, ignoreCase = true))
            if (verified) {
                downloadedPacks++
                downloadedBytes += localFile.length().takeIf { it > 0L } ?: desc.compressedBytes.coerceAtLeast(0L)
                verifiedFiles.add(localFile)
            } else {
                pendingDescriptors.add(desc)
            }
        }

        var failedCount = 0
        val cacheFile = File(cacheRootDir, "word_swarm/cdn_words_cache.txt")
        val manifestSig = buildDictManifestSignature(manifest?.contentVersion.orEmpty(), descriptors)

        try {
            for (desc in pendingDescriptors) {
                coroutineContext.ensureActive()
                if (dictCancelRequested.get()) {
                    throw kotlinx.coroutines.CancellationException("Offline dictionary download canceled")
                }
                val label = desc.id.replace('_', ' ').uppercase(Locale.US)
                onProgress(
                    OfflineDictStatus(
                        downloadedPacks = downloadedPacks,
                        totalPacks = totalPacks,
                        downloadedBytes = downloadedBytes,
                        totalBytes = totalBytes,
                        isDownloading = true,
                        activePackLabel = label,
                        isStatusLoaded = true
                    )
                )

                val relativePath = runCatching { sanitizeRelativePath(desc.path) }.getOrNull()
                if (relativePath == null) {
                    failedCount++
                    continue
                }
                val localFile = File(cacheRootDir, relativePath)
                val ok = mutexForPack(desc.id).withLock {
                    ensureLocalPackFile(
                        packId = desc.id,
                        localFile = localFile,
                        baseUrl = baseUrl,
                        remotePath = desc.path,
                        expectedSha256 = desc.sha256,
                        allowNetwork = baseUrl.isNotBlank(),
                        trackForDictCancel = true,
                        onUpdated = {
                            synchronized(cacheLock) { parsedDictCache.remove(desc.id) }
                        }
                    )
                }
                if (dictCancelRequested.get()) {
                    throw kotlinx.coroutines.CancellationException("Offline dictionary download canceled")
                }
                if (ok && localFile.isFile) {
                    downloadedPacks++
                    newlyDownloadedPacks++
                    downloadedBytes += localFile.length().takeIf { it > 0L } ?: desc.compressedBytes.coerceAtLeast(0L)
                    verifiedFiles.add(localFile)
                } else {
                    failedCount++
                }
                coroutineContext.ensureActive()
                onProgress(
                    OfflineDictStatus(
                        downloadedPacks = downloadedPacks,
                        totalPacks = totalPacks,
                        downloadedBytes = downloadedBytes,
                        totalBytes = totalBytes,
                        isDownloading = pendingDescriptors.last() != desc,
                        activePackLabel = if (pendingDescriptors.last() != desc) label else null,
                        isStatusLoaded = true
                    )
                )
            }
        } finally {
            activeDictCall.getAndSet(null)
            // Persist extracted words only when at least one new pack finished verifying.
            if (newlyDownloadedPacks > 0 && verifiedFiles.isNotEmpty()) {
                withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
                    val collected = LinkedHashSet<String>(65_536)
                    readCachedWordlistFile(cacheFile)?.second?.forEach { if (isCleanSwarmWord(it)) collected.add(it) }
                    for (file in verifiedFiles) {
                        extractDictPackKeys(file, collected)
                    }
                    if (collected.isNotEmpty()) {
                        val sig = if (verifiedFiles.size >= totalPacks) manifestSig else "partial:${verifiedFiles.size}/$totalPacks"
                        writeCachedWordlistFile(cacheFile, sig, collected.toList())
                    }
                }
            }
        }

        val errorMsg = if (failedCount > 0 && downloadedPacks < totalPacks) {
            "Saved $downloadedPacks/$totalPacks packs. Tap Resume to retry remaining."
        } else {
            null
        }
        val finalStatus = OfflineDictStatus(
            downloadedPacks = downloadedPacks,
            totalPacks = totalPacks,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            isDownloading = false,
            activePackLabel = null,
            errorMessage = errorMsg,
            isStatusLoaded = true
        )
        onProgress(finalStatus)
        Result.success(finalStatus)
    }

    private fun dictPriorityRank(bucket: String, id: String): Int {
        val ch = bucket.lowercase(Locale.ROOT).firstOrNull()
            ?: id.removePrefix("dict_").lowercase(Locale.ROOT).firstOrNull()
            ?: return 99
        val idx = COMMON_LETTER_ORDER.indexOf(ch)
        return if (idx >= 0) idx else 50 + ch.code
    }

    private fun buildDictManifestSignature(
        contentVersion: String,
        descriptors: List<DictPackDescriptor>
    ): String {
        val raw = buildString {
            append(contentVersion.trim())
            append('|')
            descriptors
                .sortedBy { it.id }
                .forEach { d ->
                    append(d.id).append(':').append(d.sha256.trim().lowercase(Locale.ROOT)).append(';')
                }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.toHexLower()
    }

    private fun readCachedWordlistFile(file: File): Pair<String, List<String>>? {
        if (!file.isFile || file.length() <= 0L) return null
        return runCatching {
            file.bufferedReader(Charsets.UTF_8).use { reader ->
                val header = reader.readLine()?.trim().orEmpty()
                if (!header.startsWith("#sig=")) return@use null
                val sig = header.removePrefix("#sig=").trim()
                val words = ArrayList<String>(40_000)
                while (true) {
                    val line = reader.readLine() ?: break
                    val clean = line.trim().lowercase(Locale.ROOT)
                    if (isCleanSwarmWord(clean)) {
                        words.add(clean)
                    }
                }
                if (words.isEmpty()) null else sig to words
            }
        }.getOrNull()
    }

    private fun writeCachedWordlistFile(
        targetFile: File,
        signature: String,
        words: List<String>
    ) {
        val parent = targetFile.parentFile ?: return
        if (!parent.exists() && !parent.mkdirs() && !parent.isDirectory) return
        val tmpFile = File(parent, "${targetFile.name}.tmp")
        runCatching {
            tmpFile.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write("#sig=")
                writer.write(signature)
                writer.newLine()
                for (w in words) {
                    writer.write(w)
                    writer.newLine()
                }
                writer.flush()
            }
            moveAtomically(tmpFile, targetFile)
        }.onFailure {
            tmpFile.delete()
        }
    }

    private fun scanLocalDictFilesForWords(dictDir: File): List<String> {
        if (!dictDir.isDirectory) return emptyList()
        val files = dictDir.listFiles { f -> f.isFile && (f.name.endsWith(".json.gz") || f.name.endsWith(".json")) }
            ?.sortedBy { it.name }
            .orEmpty()
        if (files.isEmpty()) return emptyList()
        val collected = LinkedHashSet<String>(40_000)
        for (file in files) {
            extractDictPackKeys(file, collected)
        }
        return collected.toList()
    }

    private fun extractDictPackKeys(file: File, out: MutableSet<String>) {
        val source = openPackBufferedSource(file) ?: return
        runCatching {
            source.use { buffered ->
                JsonReader.of(buffered).use { reader ->
                    reader.beginObject()
                    while (reader.hasNext()) {
                        val key = reader.nextName().trim().lowercase(Locale.ROOT)
                        reader.skipValue()
                        if (isCleanSwarmWord(key)) {
                            out.add(key)
                        }
                    }
                    reader.endObject()
                }
            }
        }
    }

    private fun isCleanSwarmWord(word: String): Boolean {
        if (word.length !in 3..16) return false
        for (ch in word) {
            if (ch !in 'a'..'z') return false
        }
        return true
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

    private fun resolveTopicDescriptor(
        manifest: CdnManifest?,
        cleanId: String
    ): Triple<String, File, FeedPackDescriptor?> {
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

    private suspend fun resolveTopicPackInfo(
        topicId: String,
        allowNetwork: Boolean,
        preferCacheFirst: Boolean = true
    ): Triple<String, File, FeedPackDescriptor?>? {
        val cleanId = topicId.trim()
        if (cleanId.isBlank() || cleanId == "surprise_mix") return null

        val cachedManifest = readCachedManifest()
        val cachedInfo = resolveTopicDescriptor(cachedManifest, cleanId)
        val (cachedPackId, cachedLocalFile, _) = cachedInfo
        if (preferCacheFirst && hasVerifiedDiskPack(cachedPackId, cachedLocalFile)) {
            return cachedInfo
        }

        if (!allowNetwork) {
            return cachedInfo
        }

        val baseUrl = resolveBaseUrl()
        if (baseUrl.isBlank()) {
            return cachedInfo
        }

        val manifest = refreshManifest(force = false) ?: cachedManifest
        return resolveTopicDescriptor(manifest, cleanId)
    }

    suspend fun hasCachedTopicPack(topicId: String): Boolean {
        val (packId, localFile, _) = resolveTopicPackInfo(
            topicId = topicId,
            allowNetwork = false,
            preferCacheFirst = true
        ) ?: return false
        return hasVerifiedDiskPack(packId, localFile)
    }

    suspend fun refreshTopicPackIfStale(topicId: String): Boolean {
        val cleanId = topicId.trim()
        if (cleanId.isBlank() || cleanId == "surprise_mix") return false
        val baseUrl = resolveBaseUrl()
        if (baseUrl.isBlank()) return false

        val (packId, localFile, descriptor) = resolveTopicPackInfo(
            topicId = cleanId,
            allowNetwork = true,
            preferCacheFirst = false
        ) ?: return false

        return mutexForPack(packId).withLock {
            ensureLocalPackFile(
                packId = packId,
                localFile = localFile,
                baseUrl = baseUrl,
                remotePath = descriptor?.path,
                expectedSha256 = descriptor?.sha256,
                allowNetwork = true,
                skipNetworkIfVerified = false,
                onUpdated = {
                    synchronized(cacheLock) { parsedFeedPackCache.remove(packId) }
                }
            )
        }
    }

    suspend fun getOrFetchTopicPassage(
        topicId: String,
        attemptIndex: Int = 0,
        maxWords: Int = 1_400,
        excludeDocumentId: String? = null,
        excludeDocumentIds: Set<String> = emptySet(),
        allowNetwork: Boolean = true
    ): PassageDocument? = getOrFetchTopicPassageSelection(
        topicId = topicId,
        attemptIndex = attemptIndex,
        maxWords = maxWords,
        excludeDocumentId = excludeDocumentId,
        excludeDocumentIds = excludeDocumentIds,
        allowNetwork = allowNetwork
    )?.document

    suspend fun getOrFetchTopicPassageSelection(
        topicId: String,
        attemptIndex: Int = 0,
        maxWords: Int = 1_400,
        excludeDocumentId: String? = null,
        excludeDocumentIds: Set<String> = emptySet(),
        allowNetwork: Boolean = true,
        allowTopicStitching: Boolean = true
    ): TopicPassageSelection? {
        val cleanId = topicId.trim()
        val baseUrl = resolveBaseUrl()
        val (packId, localFile, descriptor) = resolveTopicPackInfo(
            topicId = cleanId,
            allowNetwork = allowNetwork,
            preferCacheFirst = true
        ) ?: return null

        val hadVerifiedDiskPack = hasVerifiedDiskPack(packId, localFile)
        val payload = ensureAndReadFeedPack(
            packId = packId,
            localFile = localFile,
            baseUrl = baseUrl,
            remotePath = descriptor?.path,
            expectedSha256 = descriptor?.sha256,
            allowNetwork = allowNetwork,
            preferCachedDisk = allowNetwork && hadVerifiedDiskPack
        )

        val selected = payload?.let {
            selectFeedArticleSelection(
                articles = it.articles,
                attemptIndex = attemptIndex,
                maxWords = maxWords,
                excludeDocumentId = excludeDocumentId,
                excludeDocumentIds = excludeDocumentIds,
                docIdPrefix = "cdn_topic_$cleanId",
                isNewsPack = false,
                allowNewsDigest = false,
                allowTopicStitching = allowTopicStitching
            )
        }
        if (selected != null) return selected

        // If a cache-first local pack turned out corrupt/unreadable or lacked eligible articles,
        // retry once via manifest refresh and SHA-256 verification when online.
        if (!allowNetwork || baseUrl.isBlank() || !hadVerifiedDiskPack) {
            return null
        }

        if (payload == null) {
            runCatching { localFile.delete() }
            synchronized(cacheLock) { parsedFeedPackCache.remove(packId) }
        }

        val (refreshedPackId, refreshedFile, refreshedDescriptor) = resolveTopicPackInfo(
            topicId = cleanId,
            allowNetwork = true,
            preferCacheFirst = false
        ) ?: return null

        val refreshedPayload = ensureAndReadFeedPack(
            packId = refreshedPackId,
            localFile = refreshedFile,
            baseUrl = baseUrl,
            remotePath = refreshedDescriptor?.path,
            expectedSha256 = refreshedDescriptor?.sha256,
            allowNetwork = true,
            preferCachedDisk = false
        ) ?: return null

        return selectFeedArticleSelection(
            articles = refreshedPayload.articles,
            attemptIndex = attemptIndex,
            maxWords = maxWords,
            excludeDocumentId = excludeDocumentId,
            excludeDocumentIds = excludeDocumentIds,
            docIdPrefix = "cdn_topic_$cleanId",
            isNewsPack = false,
            allowNewsDigest = false,
            allowTopicStitching = allowTopicStitching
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

        val safeMaxWords = maxWords.coerceIn(250, 20_000)
        val combinedParts = mutableListOf<String>()
        var accumulatedWords = 0
        var leadTitle = "Global WordHunt Challenge"
        var leadUrl: String? = null
        var leadId = "global"
        var pickedAny = false

        for (offset in pool.indices) {
            if (accumulatedWords >= safeMaxWords) break
            val article = pool[(startIdx + offset) % pool.size]
            val bodyTrimmed = article.body.trim()
            if (bodyTrimmed.isBlank()) continue
            if (!pickedAny) {
                pickedAny = true
                leadTitle = article.title.trim().ifBlank { leadTitle }
                leadUrl = article.sourceUrl?.takeIf { it.isNotBlank() }
                leadId = article.id.ifBlank { leadId }
            }
            combinedParts.add(bodyTrimmed)
            accumulatedWords += com.example.domain.engine.TextCleaner.countWords(bodyTrimmed)
        }
        if (!pickedAny || combinedParts.isEmpty()) return null

        val stitchedRaw = combinedParts.joinToString("\n\n")
        val cleaned = com.example.domain.engine.TextCleaner.cleanCustomText(
            rawText = stitchedRaw,
            maxWords = safeMaxWords
        )
        val wordCount = com.example.domain.engine.TextCleaner.countWords(cleaned)
        if (wordCount < 110) return null
        return PassageDocument(
            id = "daily_${cleanDate}_$leadId",
            title = leadTitle,
            subtitle = "Daily Edition · $cleanDate UTC · $wordCount words",
            source = PassageSource.NEWS,
            theme = PassageTheme.MIXED,
            cleanedBody = cleaned,
            wordCount = wordCount,
            sourceUrl = leadUrl
        )
    }

    /**
     * Fetches the dedicated evergreen encyclopedic Daily Challenge pack
     * (`daily/daily_encyclopedia.json.gz` under `manifest.dailyPacks`).
     * Never serves news RSS feeds; falls back cleanly to null if not yet published.
     */
    suspend fun getOrFetchDailyEncyclopedia(
        dateKey: String,
        maxWords: Int = 20_000
    ): PassageDocument? {
        val cleanDate = dateKey.trim()
        if (cleanDate.isBlank()) return null

        val baseUrl = resolveBaseUrl()
        val manifest = if (baseUrl.isNotBlank()) {
            refreshManifestForNews(force = false)
        } else {
            runCatching { cdnStateStore.getCachedManifestJson() }.getOrNull()?.let(::parseManifestJson)
        }

        val descriptor = manifest?.dailyPacks?.firstOrNull {
            it.id.equals("daily_encyclopedia", ignoreCase = true) ||
                it.categoryId.equals("daily_encyclopedia", ignoreCase = true) ||
                it.path.equals("daily/daily_encyclopedia.json.gz", ignoreCase = true)
        }
        val packId = descriptor?.id ?: "daily_encyclopedia"
        val relativePath = sanitizeRelativePath(descriptor?.path ?: "daily/daily_encyclopedia.json.gz")
        val localFile = File(cacheRootDir, relativePath)

        if (descriptor == null && !hasVerifiedDiskPack(packId, localFile)) {
            return null
        }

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
        val pool = sameDay.ifEmpty { eligible }.sortedBy { it.id }
        val startIdx = seed % pool.size

        val safeMaxWords = maxWords.coerceIn(250, 20_000)
        val combinedParts = mutableListOf<String>()
        var accumulatedWords = 0
        var leadTitle = "Daily Encyclopedia"
        var leadUrl: String? = null
        var leadId = "encyclopedia"
        var leadTheme = PassageTheme.MIXED
        var pickedAny = false

        for (offset in pool.indices) {
            if (accumulatedWords >= safeMaxWords) break
            val article = pool[(startIdx + offset) % pool.size]
            val bodyTrimmed = article.body.trim()
            if (bodyTrimmed.isBlank()) continue
            if (!pickedAny) {
                pickedAny = true
                leadTitle = article.title.trim().ifBlank { leadTitle }
                leadUrl = article.sourceUrl?.takeIf { it.isNotBlank() }
                leadId = article.id.ifBlank { leadId }
                leadTheme = runCatching { PassageTheme.valueOf(article.theme.trim().uppercase(Locale.ROOT)) }
                    .getOrDefault(PassageTheme.MIXED)
            }
            combinedParts.add(bodyTrimmed)
            accumulatedWords += com.example.domain.engine.TextCleaner.countWords(bodyTrimmed)
        }
        if (!pickedAny || combinedParts.isEmpty()) return null

        val stitchedRaw = combinedParts.joinToString("\n\n———\n\n")
        val cleaned = com.example.domain.engine.TextCleaner.cleanCustomText(
            rawText = stitchedRaw,
            maxWords = safeMaxWords
        )
        val wordCount = com.example.domain.engine.TextCleaner.countWords(cleaned)
        if (wordCount < 110) return null
        return PassageDocument(
            id = "daily_enc_${cleanDate}_$leadId",
            title = leadTitle,
            subtitle = "Daily Challenge · $cleanDate · $wordCount words",
            source = PassageSource.WIKIPEDIA,
            theme = leadTheme,
            cleanedBody = cleaned,
            wordCount = wordCount,
            sourceUrl = leadUrl
        )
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
                val (resolvedPackId, localFile, descriptor) = resolveTopicDescriptor(
                    manifest = manifest,
                    cleanId = cleanPackId
                )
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
        requireFullWordCount: Boolean = true,
        clueCountOverride: Int? = null,
        clueTypesOverride: List<String>? = null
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
            requireFullWordCount = requireFullWordCount,
            clueCountOverride = clueCountOverride,
            clueTypesOverride = clueTypesOverride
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
        allowNetwork: Boolean = true,
        preferCachedDisk: Boolean = false
    ): CdnFeedPackPayload? = mutexForPack(packId).withLock {
        val synced = ensureLocalPackFile(
            packId = packId,
            localFile = localFile,
            baseUrl = baseUrl,
            remotePath = remotePath,
            expectedSha256 = expectedSha256,
            allowNetwork = allowNetwork,
            skipNetworkIfVerified = preferCachedDisk,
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
        skipNetworkIfVerified: Boolean = false,
        trackForDictCancel: Boolean = false,
        onUpdated: () -> Unit
    ): Boolean {
        val installedSha = runCatching { cdnStateStore.getInstalledPackSha(packId) }.getOrNull()
        val hasVerifiedDiskFile = localFile.isFile && !installedSha.isNullOrBlank()
        val matchesManifest = expectedSha256.isNullOrBlank() ||
            installedSha.equals(expectedSha256, ignoreCase = true)

        if (hasVerifiedDiskFile && (skipNetworkIfVerified || matchesManifest)) {
            return true
        }

        if (!allowNetwork || baseUrl.isBlank() || remotePath.isNullOrBlank() || expectedSha256.isNullOrBlank()) {
            return hasVerifiedDiskFile
        }

        val cleanRemotePath = remotePath.trimStart('/')
        val rawBaseUrl = deriveRawGitHubBaseUrl(baseUrl)
        val downloadSucceeded = withContext(Dispatchers.IO) {
            val primaryOk = downloadAndVerifyAtomically(
                url = "$baseUrl/$cleanRemotePath",
                targetFile = localFile,
                expectedSha256 = expectedSha256,
                trackForDictCancel = trackForDictCancel
            )
            if (primaryOk || rawBaseUrl == null || (trackForDictCancel && dictCancelRequested.get())) {
                primaryOk
            } else {
                // jsDelivr can lag behind GitHub after an Admin edit; retry SHA-verified from raw.
                downloadAndVerifyAtomically(
                    url = "$rawBaseUrl/$cleanRemotePath",
                    targetFile = localFile,
                    expectedSha256 = expectedSha256,
                    trackForDictCancel = trackForDictCancel,
                    noCache = true
                )
            }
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
        expectedSha256: String,
        trackForDictCancel: Boolean = false,
        noCache: Boolean = false
    ): Boolean {
        if (trackForDictCancel && dictCancelRequested.get()) return false
        val parent = targetFile.parentFile ?: return false
        if (!parent.exists() && !parent.mkdirs() && !parent.isDirectory) return false
        val tmpFile = File(parent, "${targetFile.name}.tmp")
        if (tmpFile.exists()) {
            tmpFile.delete()
        }

        var trackedCall: Call? = null
        return runCatching {
            val reqBuilder = Request.Builder()
                .url(url)
                // CRITICAL: prevent OkHttp from auto-injecting Accept-Encoding: gzip and gunzipping
                // before we verify the manifest SHA-256 against the raw .json.gz bytes.
                .header("Accept-Encoding", "identity")
            if (noCache) {
                reqBuilder.header("Cache-Control", "no-cache")
            }
            val req = reqBuilder
                .get()
                .build()

            val call = client.newCall(req)
            if (trackForDictCancel) {
                trackedCall = call
                activeDictCall.set(call)
                if (dictCancelRequested.get()) {
                    call.cancel()
                    return@runCatching false
                }
            }

            call.execute().use { resp ->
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
                            if (trackForDictCancel && dictCancelRequested.get()) {
                                tmpFile.delete()
                                return@use false
                            }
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
        }.also {
            if (trackedCall != null) {
                activeDictCall.compareAndSet(trackedCall, null)
            }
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

    private fun selectFeedArticleSelection(
        articles: List<CdnFeedArticle>,
        attemptIndex: Int,
        maxWords: Int,
        excludeDocumentId: String?,
        docIdPrefix: String,
        isNewsPack: Boolean,
        excludeDocumentIds: Set<String> = emptySet(),
        allowNewsDigest: Boolean = false,
        allowTopicStitching: Boolean = false
    ): TopicPassageSelection? {
        val eligible = articles
            .filter { it.title.isNotBlank() && it.body.isNotBlank() }
            .distinctBy { it.id }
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
        fun estimatedWords(article: CdnFeedArticle): Int =
            if (article.wordCount > 0) article.wordCount else TextCleaner.countWords(article.body)

        // For medium/high Hunt topic budgets, prefer a single cohesive unseen article meeting
        // a sensible word-count floor first; otherwise lead with the longest available article.
        val rankedLeadPool = if (safeMaxWords >= 600 && !isNewsPack) {
            val cohesiveFloor = (safeMaxWords * 7 / 10).coerceAtLeast(450)
            val cohesivePool = unseenCandidates.filter { estimatedWords(it) >= cohesiveFloor }
            if (cohesivePool.isNotEmpty()) {
                cohesivePool.sortedWith(
                    compareByDescending<CdnFeedArticle> { it.publishedDate }
                        .thenByDescending { estimatedWords(it) }
                )
            } else {
                unseenCandidates.sortedWith(
                    compareByDescending<CdnFeedArticle> { estimatedWords(it) }
                        .thenByDescending { it.publishedDate }
                )
            }
        } else if (safeMaxWords >= 600) {
            unseenCandidates.sortedWith(
                compareByDescending<CdnFeedArticle> { it.publishedDate }
                    .thenByDescending { estimatedWords(it) }
            )
        } else {
            unseenCandidates
        }

        fun pickLeadFrom(pool: List<CdnFeedArticle>): Pair<CdnFeedArticle, PassageDocument>? {
            if (pool.isEmpty()) return null
            val start = attemptIndex.coerceAtLeast(0) % pool.size
            for (offset in pool.indices) {
                val candidate = pool[(start + offset) % pool.size]
                val doc = mapFeedArticleToDocument(
                    article = candidate,
                    docId = "${docIdPrefix}_${candidate.id}",
                    maxWords = safeMaxWords,
                    isNewsPack = isNewsPack
                )
                if (doc != null) return candidate to doc
            }
            return null
        }

        val (leadArticle, leadDoc) = pickLeadFrom(rankedLeadPool)
            ?: pickLeadFrom(excludeImmediate)
            ?: pickLeadFrom(eligible)
            ?: return null

        val singleSelection = TopicPassageSelection(
            document = leadDoc,
            includedDocumentIds = listOf(leadDoc.id)
        )
        val shouldStitch = allowNewsDigest || (allowTopicStitching && !isNewsPack && safeMaxWords >= 600)
        if (!shouldStitch || leadDoc.wordCount >= safeMaxWords - 90 || eligible.size <= 1) {
            return singleSelection
        }

        // Append additional unique articles from the same pack cleanly with headline dividers.
        // Order strictly prefers unseen articles (rotated by attemptIndex), then wraps into
        // previously played articles excluding the immediate previous lead, then eligible.
        val usedIds = LinkedHashSet<String>().apply { add(leadArticle.id) }
        val bodyBuilder = StringBuilder(leadDoc.cleanedBody.trim())
        var totalWords = leadDoc.wordCount
        var usedCount = 1

        val orderedExtras = buildList {
            if (unseenCandidates.isNotEmpty()) {
                val start = attemptIndex.coerceAtLeast(0) % unseenCandidates.size
                for (offset in unseenCandidates.indices) {
                    val article = unseenCandidates[(start + offset) % unseenCandidates.size]
                    if (article.id !in usedIds) add(article)
                }
            }
            for (article in excludeImmediate) {
                if (article.id !in usedIds && none { it.id == article.id }) add(article)
            }
            for (article in eligible) {
                if (article.id !in usedIds && none { it.id == article.id }) add(article)
            }
        }

        for (extra in orderedExtras) {
            if (extra.id in usedIds) continue
            val budgetLeft = safeMaxWords - totalWords
            if (budgetLeft < 90) break
            val scrubbedExtra = if (isNewsPack) {
                TextCleaner.stripPhotoCredits(extra.body)
            } else {
                extra.body
            }
            val extraTitle = extra.title.trim()
            val dividerAndTitle = if (extraTitle.isNotBlank()) "———\n\n$extraTitle" else "———"
            val overheadWords = TextCleaner.countWords(dividerAndTitle)
            val availableBodyBudget = budgetLeft - overheadWords
            if (availableBodyBudget < 60) continue
            val scaledExtra = TextCleaner.cleanCustomText(scrubbedExtra, maxWords = availableBodyBudget)
            val extraWords = TextCleaner.countWords(scaledExtra)
            if (extraWords < 60 || scaledExtra.isBlank()) continue
            if (totalWords + overheadWords + extraWords > safeMaxWords) continue
            bodyBuilder.append("\n\n").append(dividerAndTitle).append("\n\n").append(scaledExtra)
            usedIds.add(extra.id)
            totalWords += overheadWords + extraWords
            usedCount += 1
        }

        if (usedCount <= 1) return singleSelection
        val finalBody = bodyBuilder.toString().trim()
        val finalWords = TextCleaner.countWords(finalBody)
        val combinedSubtitle = if (isNewsPack) {
            "Digest ($usedCount stories) · $finalWords words"
        } else {
            "Combined ($usedCount articles) · $finalWords words"
        }
        return TopicPassageSelection(
            document = leadDoc.copy(
                cleanedBody = finalBody,
                wordCount = finalWords,
                subtitle = combinedSubtitle
            ),
            includedDocumentIds = usedIds.map { "${docIdPrefix}_$it" }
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
        private const val DICT_DOWNLOAD_CONCURRENCY = 3
        private const val DEFAULT_DICT_PACK_COUNT = 26
        private const val COMMON_LETTER_ORDER = "scpabmrtdefilghnouwjkqvxyz"
        private val JSDELIVR_GH_REGEX = Regex(
            "^https://cdn\\.jsdelivr\\.net/gh/([^/]+)/([^/@]+)@([^/]+)$",
            RegexOption.IGNORE_CASE
        )

        internal fun deriveRawGitHubBaseUrl(baseUrl: String): String? {
            val match = JSDELIVR_GH_REGEX.matchEntire(baseUrl.trim().trimEnd('/')) ?: return null
            val (owner, repo, branch) = match.destructured
            return "https://raw.githubusercontent.com/$owner/$repo/$branch"
        }

        private fun buildManifestRefreshUrls(
            baseUrl: String,
            nowMs: Long,
            force: Boolean
        ): List<String> {
            val cleanBase = baseUrl.trim().trimEnd('/')
            if (!force) {
                return listOf("$cleanBase/manifest.json")
            }
            val rawBase = deriveRawGitHubBaseUrl(cleanBase)
            return buildList {
                if (rawBase != null) {
                    add("$rawBase/manifest.json?t=$nowMs")
                }
                add("$cleanBase/manifest.json?t=$nowMs")
            }
        }
    }
}
