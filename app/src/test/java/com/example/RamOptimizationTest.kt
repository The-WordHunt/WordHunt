package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.local.CdnStateStore
import com.example.data.remote.WordClueEnricher
import com.example.data.remote.cdn.CdnPackManager
import com.example.domain.engine.OfflineLexicon
import com.example.domain.engine.VocabRarity
import com.example.domain.engine.WordSwarmGenerator
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageTheme
import com.example.domain.model.TargetDisplayMode
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPOutputStream

class RamOptimizationTest {

    @Test
    fun meaningCache_respectsLruCapAndClearsCleanly(): Unit = runBlocking {
        val enricher = WordClueEnricher(
            client = OkHttpClient(),
            wordMeaningCacheDao = null,
            cdnPackManager = null
        )
        val offlineWords = OfflineLexicon.sampleWordNetSingleWords(limit = WordClueEnricher.MAX_MEANING_CACHE_ENTRIES + 40)
        assertTrue(
            "Expected enough bundled WordNet entries to exercise LRU eviction",
            offlineWords.size > WordClueEnricher.MAX_MEANING_CACHE_ENTRIES
        )

        for (word in offlineWords) {
            enricher.lookupWordMeaning(word)
        }
        assertTrue(
            "meaningCache must not exceed MAX_MEANING_CACHE_ENTRIES (${WordClueEnricher.MAX_MEANING_CACHE_ENTRIES})",
            enricher.cachedMeaningCount() <= WordClueEnricher.MAX_MEANING_CACHE_ENTRIES
        )
        assertTrue(enricher.cachedMeaningCount() > 0)

        enricher.clearMemoryCache()
        assertEquals(0, enricher.cachedMeaningCount())
    }

    @Test
    fun wordSwarmGenerator_dropsRawCdnListAfterBuildAndResetsOnClear() {
        val generator = WordSwarmGenerator(context = null)
        val sampleCdnWords = listOf("zephyr", "astrolabe", "alabaster", "chronicle", "labyrinth")

        generator.setCdnWords(sampleCdnWords)
        assertTrue(generator.hasCdnWords)
        assertTrue(generator.hasRetainedRawCdnWords())
        assertFalse(generator.isFullPoolCached())

        val spec = LevelSpec.forCustomDifficulty(
            customLevel = 2,
            displayMode = TargetDisplayMode.MIXED,
            theme = PassageTheme.WORD_SWARM,
            isCustomParagraph = false
        )
        val doc = generator.generateDocument(levelSpec = spec, attemptIndex = 0)
        assertTrue(doc.wordCount >= 300)
        assertTrue(generator.isFullPoolCached())
        assertFalse("Raw pending CDN list must be released after cachedFullPool build", generator.hasRetainedRawCdnWords())
        assertTrue("hasCdnWords should remain true via compact signature", generator.hasCdnWords)

        // Calling setCdnWords with identical list must not re-stage raw words or invalidate pool.
        generator.setCdnWords(sampleCdnWords)
        assertFalse(generator.hasRetainedRawCdnWords())
        assertTrue(generator.isFullPoolCached())

        // clearMemoryCache releases pool and resets signature so repository reloads from disk next time.
        generator.clearMemoryCache()
        assertFalse(generator.hasCdnWords)
        assertFalse(generator.hasRetainedRawCdnWords())
        assertFalse(generator.isFullPoolCached())
    }

    @Test
    fun cdnPackManager_clearMemoryCachesReleasesParsedPacksAndReloadsFromDiskOffline(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_trim_memory_test").toFile()
        try {
            val prefsFile = File(tempDir, "cdn_state.preferences_pb")
            val store = CdnStateStore(PreferenceDataStoreFactory.create(produceFile = { prefsFile }))
            val cacheDir = File(tempDir, "cdn_packs")
            val topicId = "science_space"
            val body = (1..36).joinToString(" ") { "Deep space probes analyze distant icy moons $it." }
            val packGz = gzipUtf8(
                """{"categoryId":"$topicId","updatedAtUtc":"2026-12-26T00:00:00Z","retentionDays":3650,"articles":[""" +
                    """{"id":"p1","title":"Icy Moons","subtitle":"Wikipedia","sourceName":"Wikipedia","publishedDate":"2026-12-26","theme":"ASTRONOMY","wordCount":288,"body":"$body"}""" +
                    """]}"""
            )
            val sha = sha256Hex(packGz)
            val manifest = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.26.1",
                  "generatedAtUtc": "2026-12-26T00:00:00Z",
                  "newsUpdatedAtUtc": "2026-12-26T00:00:00Z",
                  "newsRetentionDays": 15,
                  "dictionaryPacks": [],
                  "levelBatches": [],
                  "newsPacks": [],
                  "topicPacks": [
                    {"id":"topic_$topicId","categoryId":"$topicId","path":"topics/topic_$topicId.json.gz","sha256":"$sha","compressedBytes":${packGz.size},"entryCount":1}
                  ]
                }
            """.trimIndent()

            val networkHits = AtomicInteger(0)
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    networkHits.incrementAndGet()
                    val path = chain.request().url.encodedPath
                    val (code, bytes, ct) = when {
                        path.endsWith("/manifest.json") -> Triple(200, manifest.toByteArray(Charsets.UTF_8), "application/json")
                        path.endsWith("/topics/topic_$topicId.json.gz") -> Triple(200, packGz, "application/gzip")
                        else -> Triple(404, ByteArray(0), "text/plain")
                    }
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("OK")
                        .body(bytes.toResponseBody(ct.toMediaType()))
                        .build()
                }
                .build()

            val manager = CdnPackManager(
                context = null,
                client = client,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.example.invalid" },
                cacheRootDir = cacheDir
            )

            assertNotNull(manager.getOrFetchTopicPassageSelection(topicId, maxWords = 500, allowNetwork = true))
            assertEquals(Triple(0, 0, 1), manager.cachedPackCounts())

            networkHits.set(0)
            manager.clearMemoryCaches()
            assertEquals(Triple(0, 0, 0), manager.cachedPackCounts())

            // Must reload cleanly from verified disk file with zero network calls.
            val reloaded = manager.getOrFetchTopicPassageSelection(topicId, maxWords = 500, allowNetwork = true)
            assertNotNull(reloaded)
            assertEquals("cdn_topic_${topicId}_p1", reloaded!!.document.id)
            assertEquals(0, networkHits.get())
            assertEquals(Triple(0, 0, 1), manager.cachedPackCounts())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun offlineLexicon_compactedFrequencyIndexPreservesParity() {
        val size = OfflineLexicon.frequencyIndexSize()
        assertTrue("Expected full bundled frequency index (~80k words), got $size", size >= 50_000)

        assertEquals(VocabRarity.COMMON, OfflineLexicon.rarityOf("water"))
        assertEquals(VocabRarity.COMMON, OfflineLexicon.rarityOf("house"))
        assertEquals(VocabRarity.RARE_LITERARY, OfflineLexicon.rarityOf("xyzzynonexistentword"))

        val sampled = OfflineLexicon.sampleWordNetSingleWords(limit = 50)
        assertEquals(50, sampled.size)
        assertEquals(sampled.size, sampled.toSet().size)
    }

    private fun gzipUtf8(value: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(value.toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
