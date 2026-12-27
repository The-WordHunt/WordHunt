package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.local.CdnStateStore
import com.example.data.remote.cdn.CdnPackManager
import com.example.data.repository.PassageRepository
import com.example.domain.engine.HuntTopicsCatalog
import com.example.domain.model.LevelSpec
import com.example.domain.model.TargetDisplayMode
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPOutputStream

class TopicsPackLoadingTest {

    @Test
    fun verifiedTopicPack_loadsCacheFirstWithZeroManifestHttpCallEvenAfterTtlExpires(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("topics_cache_first_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")
            var nowMs = 1_700_000_000_000L
            val manifestHits = AtomicInteger(0)
            val packHits = AtomicInteger(0)

            val topicId = "astronomy_cosmos"
            val body1 = repeatedSentence("Orbital mechanics govern planetary motion across star systems", 40)
            val body2 = repeatedSentence("Deep space telescopes capture infrared light from distant galaxies", 40)
            val packGz = buildTopicPackGz(
                categoryId = topicId,
                articles = listOf(
                    TestArticle("a1", "Orbital Mechanics", "2026-12-20", body1),
                    TestArticle("a2", "Space Telescopes", "2026-12-21", body2)
                )
            )
            val sha = sha256Hex(packGz)
            val manifest = buildManifestJson(topicId, sha, packGz.size)

            val client = mockCdnClient(manifest, topicId, packGz, manifestHits, packHits)
            val initialManager = CdnPackManager(
                context = null,
                client = client,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.example.invalid" },
                cacheRootDir = cacheDir,
                clockMs = { nowMs }
            )

            // First load downloads manifest + pack once.
            val first = initialManager.getOrFetchTopicPassageSelection(
                topicId = topicId,
                attemptIndex = 0,
                maxWords = 500,
                allowNetwork = true
            )
            assertNotNull(first)
            assertEquals(1, manifestHits.get())
            assertEquals(1, packHits.get())

            // Advance 24h (past the 6h MANIFEST_TTL_MS) and use a fresh manager (cold RAM cache).
            nowMs += 24L * 60L * 60L * 1000L
            manifestHits.set(0)
            packHits.set(0)

            val coldManager = CdnPackManager(
                context = null,
                client = client,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.example.invalid" },
                cacheRootDir = cacheDir,
                clockMs = { nowMs }
            )

            val cached = coldManager.getOrFetchTopicPassageSelection(
                topicId = topicId,
                attemptIndex = 1,
                maxWords = 500,
                allowNetwork = true
            )
            assertNotNull(cached)
            assertEquals("Cache-first topic load must not hit manifest.json", 0, manifestHits.get())
            assertEquals("Cache-first topic load must not re-download verified pack", 0, packHits.get())

            // Optional background refresh helper checks manifest off the Play path.
            assertTrue(coldManager.refreshTopicPackIfStale(topicId))
            assertEquals(1, manifestHits.get())
            assertEquals(0, packHits.get())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun highLevelBudget_prefersCohesiveLongArticleFirst_thenStitchesShortArticlesWithinMaxWords(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("topics_stitching_test").toFile()
        try {
            // Case A: Pack has a newer short article and an older long cohesive article.
            val storeA = createStateStore(File(tempDir, "a"))
            val topicA = "world_history"
            val shortBody = repeatedSentence("Merchants traded spices across busy coastal harbors yesterday", 30) // ~240w
            val longBody = repeatedSentence("Ancient empires built durable stone roads linking inland valleys and ports", 120) // ~1,200w
            val packGzA = buildTopicPackGz(
                categoryId = topicA,
                articles = listOf(
                    TestArticle("short_new", "Coastal Harbor", "2026-12-26", shortBody),
                    TestArticle("long_old", "Ancient Stone Roads", "2026-12-20", longBody)
                )
            )
            val managerA = singlePackManager(
                tempDir = File(tempDir, "a"),
                store = storeA,
                topicId = topicA,
                packGz = packGzA
            )

            val cohesive = managerA.getOrFetchTopicPassageSelection(
                topicId = topicA,
                attemptIndex = 0,
                maxWords = 1_200
            )
            assertNotNull(cohesive)
            assertEquals("cdn_topic_${topicA}_long_old", cohesive!!.document.id)
            assertEquals(listOf("cdn_topic_${topicA}_long_old"), cohesive.includedDocumentIds)
            assertFalse("Cohesive single article should not be stitched", cohesive.document.cleanedBody.contains("———"))
            assertTrue(cohesive.document.wordCount <= 1_200)

            // Case B: Pack has only short articles (+ a duplicate article ID) at maxWords = 1_000.
            val storeB = createStateStore(File(tempDir, "b"))
            val topicB = "marine_life"
            val articlesB = listOf(
                TestArticle("m1", "Coral Reefs", "2026-12-25", repeatedSentence("Coral polyps build bright underwater reefs supporting fish", 34)),
                TestArticle("m1", "Coral Reefs Duplicate", "2026-12-24", repeatedSentence("Duplicate entry must never appear twice in one run", 34)),
                TestArticle("m2", "Kelp Forests", "2026-12-23", repeatedSentence("Tall kelp fronds sway gently in cool coastal currents", 34)),
                TestArticle("m3", "Deep Trenches", "2026-12-22", repeatedSentence("Hydrothermal vents warm dark ocean trenches with mineral plumes", 34)),
                TestArticle("m4", "Migrating Whales", "2026-12-21", repeatedSentence("Humpback whales navigate vast ocean basins every seasonal cycle", 34))
            )
            val packGzB = buildTopicPackGz(topicB, articlesB)
            val managerB = singlePackManager(
                tempDir = File(tempDir, "b"),
                store = storeB,
                topicId = topicB,
                packGz = packGzB
            )

            val stitched = managerB.getOrFetchTopicPassageSelection(
                topicId = topicB,
                attemptIndex = 0,
                maxWords = 1_000
            )
            assertNotNull(stitched)
            assertTrue("Short-article pack should stitch multiple articles", stitched!!.includedDocumentIds.size >= 2)
            assertEquals(
                "Stitched passage must contain zero duplicate IDs",
                stitched.includedDocumentIds.size,
                stitched.includedDocumentIds.toSet().size
            )
            assertTrue("Stitched passage must contain divider", stitched.document.cleanedBody.contains("———"))
            assertFalse("Duplicate body must be skipped", stitched.document.cleanedBody.contains("Duplicate entry must never appear"))
            assertTrue("Stitched passage must stay <= maxWords (got ${stitched.document.wordCount})", stitched.document.wordCount <= 1_000)
            assertTrue(stitched.document.subtitle.contains("Combined"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun stitchedArticleIds_areAllRecordedAndExcludedOnSubsequentRun(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("topics_exclude_stitched_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val topic = HuntTopicsCatalog.all.first { it.id != "surprise_mix" }
            val articles = (1..6).map { idx ->
                TestArticle(
                    id = "s$idx",
                    title = "Topic Article $idx",
                    publishedDate = "2026-12-2$idx",
                    body = repeatedSentence("Researchers documented pattern number $idx across field samples", 32)
                )
            }
            val packGz = buildTopicPackGz(topic.id, articles)
            val manager = singlePackManager(tempDir, store, topic.id, packGz)
            val repo = PassageRepository(cdnPackManager = manager)
            val levelSpec = LevelSpec.forCustomDifficulty(
                customLevel = 3,
                displayMode = TargetDisplayMode.MIXED,
                theme = topic.fallbackTheme,
                isCustomParagraph = false
            ).copy(maxPassageWords = 800)

            val run1 = repo.fetchForHuntTopic(
                topic = topic,
                levelSpec = levelSpec,
                attemptIndex = 0,
                allowNetwork = true
            )
            assertTrue("First run should stitch at least 2 short articles", run1.includedDocumentIds.size >= 2)
            assertTrue(run1.document.wordCount <= 800)

            // Record every included article ID as LexiHuntViewModel does.
            val recordedSeen = run1.includedDocumentIds.toSet()

            val run2 = repo.fetchForHuntTopic(
                topic = topic,
                levelSpec = levelSpec,
                excludeDocumentId = run1.document.id,
                attemptIndex = 1,
                excludeDocumentIds = recordedSeen,
                allowNetwork = true
            )
            val overlap = run2.includedDocumentIds.toSet().intersect(recordedSeen)
            assertTrue(
                "Next run must prefer unseen articles with zero overlap while unseen remain; overlap=$overlap",
                overlap.isEmpty()
            )
            assertTrue(run2.document.wordCount <= 800)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun exhaustedTopicPack_wrapsAroundCleanlyExcludingImmediatePrevious(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("topics_exhaustion_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val topicId = "earth_geology"
            val articles = (1..5).map { idx ->
                TestArticle(
                    id = "g$idx",
                    title = "Geology Study $idx",
                    publishedDate = "2026-12-1$idx",
                    body = repeatedSentence("Tectonic plates reshape mountain ranges over section $idx", 34)
                )
            }
            val packGz = buildTopicPackGz(topicId, articles)
            val manager = singlePackManager(tempDir, store, topicId, packGz)

            val allIds = (1..5).map { "cdn_topic_${topicId}_g$it" }.toSet()
            val lastPlayedId = "cdn_topic_${topicId}_g5"

            val wrapped = manager.getOrFetchTopicPassageSelection(
                topicId = topicId,
                attemptIndex = 4, // would normally land on g5 if not excluded
                maxWords = 800,
                excludeDocumentId = lastPlayedId,
                excludeDocumentIds = allIds
            )
            assertNotNull("Exhausted pack must wrap around instead of returning null", wrapped)
            assertNotEquals(
                "Wrap-around must not repeat the immediately previous lead article",
                lastPlayedId,
                wrapped!!.document.id
            )
            assertEquals(wrapped.includedDocumentIds.size, wrapped.includedDocumentIds.toSet().size)
            assertTrue(wrapped.document.wordCount <= 800)

            // Also verify lead fallback chain when unseen candidates are all too short (< 110w).
            val storeShort = createStateStore(File(tempDir, "short"))
            val shortPackGz = buildTopicPackGz(
                categoryId = topicId,
                articles = listOf(
                    TestArticle("tiny1", "Too Short", "2026-12-26", "Only a few brief words here."),
                    TestArticle("valid1", "Valid Article", "2026-12-20", repeatedSentence("Volcanic basalt forms steep island cliffs above sea level", 28))
                )
            )
            val shortManager = singlePackManager(File(tempDir, "short"), storeShort, topicId, shortPackGz)
            val fallbackPicked = shortManager.getOrFetchTopicPassageSelection(
                topicId = topicId,
                attemptIndex = 0,
                maxWords = 500,
                excludeDocumentId = "cdn_topic_${topicId}_valid1"
            )
            assertNotNull("Fallback chain must still pick a valid article when unseen candidates are < 110w", fallbackPicked)
            assertEquals("cdn_topic_${topicId}_valid1", fallbackPicked!!.document.id)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun corruptCachedTopicPack_recoversViaManifestRefreshAndRedownload(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("topics_corrupt_recovery_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")
            val topicId = "classic_lit"
            val packGz = buildTopicPackGz(
                categoryId = topicId,
                articles = listOf(
                    TestArticle("c1", "Lighthouse Keepers", "2026-12-20", repeatedSentence("Steady lantern beams guided wooden vessels past granite reefs", 32))
                )
            )
            val sha = sha256Hex(packGz)
            val manifest = buildManifestJson(topicId, sha, packGz.size)
            val manifestHits = AtomicInteger(0)
            val packHits = AtomicInteger(0)
            val client = mockCdnClient(manifest, topicId, packGz, manifestHits, packHits)

            val manager = CdnPackManager(
                context = null,
                client = client,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.example.invalid" },
                cacheRootDir = cacheDir
            )

            // Seed cache normally.
            assertNotNull(manager.getOrFetchTopicPassageSelection(topicId, maxWords = 500))

            // Corrupt the local file on disk and start with a fresh manager (cold RAM cache).
            val localPackFile = File(cacheDir, "topics/topic_$topicId.json.gz")
            assertTrue(localPackFile.isFile)
            localPackFile.writeBytes("NOT_GZIP_CORRUPT_DATA".toByteArray(Charsets.UTF_8))

            manifestHits.set(0)
            packHits.set(0)

            val recoveredManager = CdnPackManager(
                context = null,
                client = client,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.example.invalid" },
                cacheRootDir = cacheDir
            )
            val recovered = recoveredManager.getOrFetchTopicPassageSelection(topicId, maxWords = 500, allowNetwork = true)
            assertNotNull("Corrupt local pack should recover via re-download", recovered)
            assertEquals("cdn_topic_${topicId}_c1", recovered!!.document.id)
            assertEquals(1, packHits.get())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private data class TestArticle(
        val id: String,
        val title: String,
        val publishedDate: String,
        val body: String
    )

    private fun repeatedSentence(sentence: String, times: Int): String =
        (1..times).joinToString(" ") { "$sentence $it." }

    private fun buildTopicPackGz(categoryId: String, articles: List<TestArticle>): ByteArray {
        val articlesJson = articles.joinToString(",") { a ->
            val wordCount = a.body.split(Regex("\\s+")).count { it.isNotBlank() }
            """{"id":"${a.id}","title":"${a.title}","subtitle":"Wikipedia","sourceName":"Wikipedia","publishedDate":"${a.publishedDate}","theme":"MIXED","wordCount":$wordCount,"body":"${a.body}"}"""
        }
        val json = """{"categoryId":"$categoryId","updatedAtUtc":"2026-12-26T00:00:00Z","retentionDays":3650,"articles":[$articlesJson]}"""
        return gzipUtf8(json)
    }

    private fun buildManifestJson(topicId: String, sha: String, compressedBytes: Int): String = """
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
            {"id":"topic_$topicId","categoryId":"$topicId","path":"topics/topic_$topicId.json.gz","sha256":"$sha","compressedBytes":$compressedBytes,"entryCount":1}
          ]
        }
    """.trimIndent()

    private fun singlePackManager(
        tempDir: File,
        store: CdnStateStore,
        topicId: String,
        packGz: ByteArray
    ): CdnPackManager {
        tempDir.mkdirs()
        val manifest = buildManifestJson(topicId, sha256Hex(packGz), packGz.size)
        val client = mockCdnClient(manifest, topicId, packGz, AtomicInteger(0), AtomicInteger(0))
        return CdnPackManager(
            context = null,
            client = client,
            cdnStateStore = store,
            baseUrlProvider = { "https://cdn.example.invalid" },
            cacheRootDir = File(tempDir, "cdn_packs")
        )
    }

    private fun mockCdnClient(
        manifest: String,
        topicId: String,
        packGz: ByteArray,
        manifestHits: AtomicInteger,
        packHits: AtomicInteger
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val path = chain.request().url.encodedPath
            val (code, bodyBytes, contentType) = when {
                path.endsWith("/manifest.json") -> {
                    manifestHits.incrementAndGet()
                    Triple(200, manifest.toByteArray(Charsets.UTF_8), "application/json")
                }
                path.endsWith("/topics/topic_$topicId.json.gz") -> {
                    packHits.incrementAndGet()
                    Triple(200, packGz, "application/gzip")
                }
                else -> Triple(404, ByteArray(0), "text/plain")
            }
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code == 200) "OK" else "Not Found")
                .body(bodyBytes.toResponseBody(contentType.toMediaType()))
                .build()
        }
        .build()

    private fun createStateStore(tempDir: File): CdnStateStore {
        tempDir.mkdirs()
        val prefsFile = File(tempDir, "cdn_state_${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(produceFile = { prefsFile })
        return CdnStateStore(dataStore)
    }

    private fun gzipUtf8(value: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(value.toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
