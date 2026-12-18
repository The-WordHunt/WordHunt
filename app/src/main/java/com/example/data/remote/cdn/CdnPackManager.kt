package com.example.data.remote.cdn

import android.content.Context
import com.example.BuildConfig
import com.example.data.local.CdnStateStore
import com.example.data.remote.NetworkClient
import com.example.data.remote.WordMeaningGroup
import com.example.data.remote.WordMeaningSense
import com.example.data.remote.WordMeaningState
import com.example.domain.engine.OfflineLexicon
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.engine.TextCleaner
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    private fun mutexForPack(packId: String): Mutex =
        packMutexes.computeIfAbsent(packId) { Mutex() }

    private suspend fun resolveBaseUrl(): String {
        val override = runCatching { cdnStateStore.getOverrideBaseUrl() }.getOrNull()
        val raw = override?.takeIf { it.isNotBlank() } ?: baseUrlProvider()
        return raw.trim().trimEnd('/')
    }

    suspend fun refreshManifest(force: Boolean = false): CdnManifest? = manifestMutex.withLock {
        val baseUrl = resolveBaseUrl()
        if (baseUrl.isBlank()) {
            return@withLock null
        }

        val cachedJson = runCatching { cdnStateStore.getCachedManifestJson() }.getOrNull()
        val cachedManifest = cachedJson?.let(::parseManifestJson)
        val lastCheckedMs = runCatching { cdnStateStore.getManifestLastCheckedMs() }.getOrDefault(0L)
        val nowMs = clockMs()

        if (!force && cachedManifest != null && lastCheckedMs > 0L && (nowMs - lastCheckedMs) < MANIFEST_TTL_MS) {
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
                    val newEtag = resp.header("ETag") ?: cachedEtag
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
        expectedSha256: String?
    ): CdnLevelBatchPayload? = mutexForPack(packId).withLock {
        val synced = ensureLocalPackFile(
            packId = packId,
            localFile = localFile,
            baseUrl = baseUrl,
            remotePath = remotePath,
            expectedSha256 = expectedSha256,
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

    private suspend fun ensureLocalPackFile(
        packId: String,
        localFile: File,
        baseUrl: String,
        remotePath: String?,
        expectedSha256: String?,
        onUpdated: () -> Unit
    ): Boolean {
        val installedSha = runCatching { cdnStateStore.getInstalledPackSha(packId) }.getOrNull()
        val hasVerifiedDiskFile = localFile.isFile && !installedSha.isNullOrBlank()
        val matchesManifest = expectedSha256.isNullOrBlank() ||
            installedSha.equals(expectedSha256, ignoreCase = true)

        if (hasVerifiedDiskFile && matchesManifest) {
            return true
        }

        if (baseUrl.isBlank() || remotePath.isNullOrBlank() || expectedSha256.isNullOrBlank()) {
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
        if (!parent.exists() && !parent.mkdirs()) return false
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

    private fun resolvePassageTheme(rawTheme: String): PassageTheme {
        val cleaned = rawTheme.trim().uppercase(Locale.ROOT)
        PassageTheme.entries.firstOrNull { it.name == cleaned }?.let { return it }
        return when (cleaned) {
            "SCIENCE" -> PassageTheme.ASTRONOMY
            "NATURE" -> PassageTheme.BIOLOGY
            "TECH" -> PassageTheme.TECHNOLOGY
            "CULTURE" -> PassageTheme.WORLD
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
        private const val MAX_PACK_BYTES = 48L * 1024L * 1024L
        private const val STREAM_BUFFER_BYTES = 16 * 1024
        private const val MAX_CACHED_DICT_BUCKETS = 2
        private const val MAX_CACHED_LEVEL_BATCHES = 1
    }
}
