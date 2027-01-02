package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.local.CdnStateStore
import com.example.data.remote.WordMeaningState
import com.example.data.remote.cdn.CdnPackManager
import com.example.data.remote.cdn.parseManifestJson
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPOutputStream

class CdnPackManagerTest {

    @Test
    fun blankBaseUrl_returnsNullWithZeroNetworkCalls() = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_blank_url_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val requestCount = AtomicInteger(0)
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    requestCount.incrementAndGet()
                    throw AssertionError("Network should not be called when CDN_BASE_URL is blank: ${chain.request().url}")
                }
                .build()

            val manager = CdnPackManager(
                context = null,
                client = client,
                cdnStateStore = store,
                baseUrlProvider = { "   " },
                cacheRootDir = File(tempDir, "cdn_packs")
            )

            assertNull(manager.refreshManifest(force = false))
            assertNull(manager.getOrFetchDictPackEntry("aurora"))
            assertNull(manager.getOrFetchCampaignLevel(1))
            assertEquals(0, requestCount.get())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun refreshManifest_throttlesWithin6HoursAndRespectsEtag304() = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_manifest_etag_test").toFile()
        try {
            val store = createStateStore(tempDir)
            var nowMs = 1_700_000_000_000L
            val callCount = AtomicInteger(0)
            val capturedIfNoneMatch = mutableListOf<String?>()

            val manifestJsonV1 = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.17.1",
                  "generatedAtUtc": "2026-12-17T08:00:00Z",
                  "dictionaryPacks": [],
                  "levelBatches": []
                }
            """.trimIndent()

            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val count = callCount.incrementAndGet()
                    capturedIfNoneMatch.add(chain.request().header("If-None-Match"))
                    when (count) {
                        1 -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .header("ETag", "\"manifest-v1\"")
                            .body(manifestJsonV1.toResponseBody("application/json".toMediaType()))
                            .build()
                        else -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(304)
                            .message("Not Modified")
                            .body(ByteArray(0).toResponseBody(null))
                            .build()
                    }
                }
                .build()

            val manager = CdnPackManager(
                context = null,
                client = client,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/user/wordhunt-cdn-data@main" },
                cacheRootDir = File(tempDir, "cdn_packs"),
                clockMs = { nowMs }
            )

            // 1. Initial fetch -> 200 OK with ETag saved
            val first = manager.refreshManifest(force = false)
            assertNotNull(first)
            assertEquals("2026.12.17.1", first!!.contentVersion)
            assertEquals(1, callCount.get())
            assertEquals(null, capturedIfNoneMatch[0])
            assertEquals("\"manifest-v1\"", store.getManifestEtag())

            // 2. Within 6 hours -> throttled, zero network calls
            nowMs += 2L * 60L * 60L * 1000L
            val throttled = manager.refreshManifest(force = false)
            assertEquals(first, throttled)
            assertEquals(1, callCount.get())

            // 3. After 6 hours -> sends If-None-Match and handles 304 Not Modified
            nowMs += 5L * 60L * 60L * 1000L
            val revalidated = manager.refreshManifest(force = false)
            assertEquals(first, revalidated)
            assertEquals(2, callCount.get())
            assertEquals("\"manifest-v1\"", capturedIfNoneMatch[1])
            assertEquals(nowMs, store.getManifestLastCheckedMs())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun download_sendsIdentityAcceptEncoding_rejectsShaMismatchAndDiscardsTmp() = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_sha_reject_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")
            val validBytes = gzipUtf8("""{"aurora":{"word":"Aurora","meanings":[{"partOfSpeech":"Noun","senses":[{"definition":"Polar dawn light."}]}]}}""")
            val expectedSha = sha256Hex(validBytes)
            val corruptedBytes = gzipUtf8("""{"aurora":{"word":"Tampered"}}""")

            val manifestJson = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.17.1",
                  "generatedAtUtc": "2026-12-17T08:00:00Z",
                  "dictionaryPacks": [
                    {
                      "id": "dict_a",
                      "bucket": "a",
                      "path": "dict/dict_a.json.gz",
                      "sha256": "$expectedSha",
                      "compressedBytes": ${validBytes.size},
                      "entryCount": 1
                    }
                  ],
                  "levelBatches": []
                }
            """.trimIndent()

            var sawIdentityHeader = false
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val path = chain.request().url.encodedPath
                    if (path.endsWith("/manifest.json")) {
                        Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(manifestJson.toResponseBody("application/json".toMediaType()))
                            .build()
                    } else {
                        sawIdentityHeader = chain.request().header("Accept-Encoding") == "identity"
                        Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(corruptedBytes.toResponseBody("application/gzip".toMediaType()))
                            .build()
                    }
                }
                .build()

            val manager = CdnPackManager(
                context = null,
                client = client,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/user/wordhunt-cdn-data@main" },
                cacheRootDir = cacheDir
            )

            val result = manager.getOrFetchDictPackEntry("aurora")
            assertNull("Expected corrupted download to be rejected", result)
            assertTrue("Expected Accept-Encoding: identity header on .json.gz request", sawIdentityHeader)
            assertFalse("Target file must not exist after SHA mismatch", File(cacheDir, "dict/dict_a.json.gz").exists())
            assertFalse("Temp file must be cleaned up after SHA mismatch", File(cacheDir, "dict/dict_a.json.gz.tmp").exists())
            assertNull("Installed SHA must not be recorded on mismatch", store.getInstalledPackSha("dict_a"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun verifiedPacks_cacheAtomically_dedupeConcurrentRequests_andReadOffline() = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_atomic_offline_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")

            val dictJson = """
                {
                  "aurora": {
                    "word": "Aurora",
                    "phonetic": "/ɔːˈɹɔːɹə/",
                    "meanings": [
                      {
                        "partOfSpeech": "Noun",
                        "synonyms": ["Polar lights"],
                        "antonyms": ["Darkness"],
                        "senses": [
                          {
                            "definition": "A natural electrical phenomenon creating streamers of light in polar skies.",
                            "example": "The green aurora rippled above the ridge."
                          }
                        ]
                      }
                    ],
                    "synonyms": ["Polar lights"],
                    "antonyms": ["Darkness"]
                  }
                }
            """.trimIndent()
            val dictGz = gzipUtf8(dictJson)
            val dictSha = sha256Hex(dictGz)

            val batchJson = """
                {
                  "batchIndex": 0,
                  "startLevel": 1,
                  "endLevel": 100,
                  "levels": [
                    {
                      "level": 1,
                      "title": "Observatory on the Ridge",
                      "theme": "ASTRONOMY",
                      "wordCount": 1012,
                      "body": "Astronomers calibrated the brass telescope beneath clear mountain skies.",
                      "handcraftedClues": {}
                    }
                  ]
                }
            """.trimIndent()
            val batchGz = gzipUtf8(batchJson)
            val batchSha = sha256Hex(batchGz)

            val manifestJson = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.17.1",
                  "generatedAtUtc": "2026-12-17T08:00:00Z",
                  "dictionaryPacks": [
                    {
                      "id": "dict_a",
                      "bucket": "a",
                      "path": "dict/dict_a.json.gz",
                      "sha256": "$dictSha",
                      "compressedBytes": ${dictGz.size},
                      "entryCount": 1
                    }
                  ],
                  "levelBatches": [
                    {
                      "id": "levels_0001_0100",
                      "batchIndex": 0,
                      "startLevel": 1,
                      "endLevel": 100,
                      "path": "levels/levels_0001_0100.json.gz",
                      "sha256": "$batchSha",
                      "compressedBytes": ${batchGz.size},
                      "levelCount": 1
                    }
                  ]
                }
            """.trimIndent()

            val dictDownloads = AtomicInteger(0)
            val levelDownloads = AtomicInteger(0)
            val acceptHeaders = mutableListOf<String?>()

            val onlineClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val path = chain.request().url.encodedPath
                    when {
                        path.endsWith("/manifest.json") -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .header("ETag", "\"v1\"")
                            .body(manifestJson.toResponseBody("application/json".toMediaType()))
                            .build()
                        path.endsWith("/dict/dict_a.json.gz") -> {
                            dictDownloads.incrementAndGet()
                            acceptHeaders.add(chain.request().header("Accept-Encoding"))
                            Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(dictGz.toResponseBody("application/gzip".toMediaType()))
                                .build()
                        }
                        path.endsWith("/levels/levels_0001_0100.json.gz") -> {
                            levelDownloads.incrementAndGet()
                            acceptHeaders.add(chain.request().header("Accept-Encoding"))
                            Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(batchGz.toResponseBody("application/gzip".toMediaType()))
                                .build()
                        }
                        else -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(404)
                            .message("Not Found")
                            .body(ByteArray(0).toResponseBody(null))
                            .build()
                    }
                }
                .build()

            val onlineManager = CdnPackManager(
                context = null,
                client = onlineClient,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/user/wordhunt-cdn-data@main" },
                cacheRootDir = cacheDir
            )

            // Concurrent taps in same bucket should only download dict_a.json.gz once
            val concurrentEntries = listOf("aurora", "auroras").map { w ->
                async { onlineManager.getOrFetchDictPackEntry(w) }
            }.awaitAll()

            assertEquals(1, dictDownloads.get())
            assertTrue(acceptHeaders.all { it == "identity" })
            val firstEntry = concurrentEntries[0] as WordMeaningState.Ready
            val lemmaEntry = concurrentEntries[1] as WordMeaningState.Ready
            assertEquals("CDN", firstEntry.sourceLabel)
            assertFalse(firstEntry.isOffline)
            assertEquals("/ɔːˈɹɔːɹə/", firstEntry.phonetic)
            assertEquals("Aurora", lemmaEntry.word)
            assertEquals(dictSha, store.getInstalledPackSha("dict_a"))

            val levelDoc = onlineManager.getOrFetchCampaignLevel(1)
            assertNotNull(levelDoc)
            assertEquals("cdn_lv_1", levelDoc!!.id)
            assertEquals(PassageSource.OFFLINE_LEVEL, levelDoc.source)
            assertEquals(PassageTheme.ASTRONOMY, levelDoc.theme)
            assertEquals("Observatory on the Ridge", levelDoc.title)
            assertEquals(1, levelDownloads.get())
            assertEquals(batchSha, store.getInstalledPackSha("levels_0001_0100"))

            // Now simulate 100% offline with a fresh CdnPackManager instance (empty in-memory cache)
            val failingOfflineClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    throw IOException("Offline simulated for ${chain.request().url}")
                }
                .build()

            val offlineManager = CdnPackManager(
                context = null,
                client = failingOfflineClient,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/user/wordhunt-cdn-data@main" },
                cacheRootDir = cacheDir
            )

            val offlineDict = offlineManager.getOrFetchDictPackEntry("aurora")
            assertNotNull("Already-downloaded dict pack must work offline", offlineDict)
            assertEquals("CDN", offlineDict!!.sourceLabel)

            val offlineLevel = offlineManager.getOrFetchCampaignLevel(1)
            assertNotNull("Already-downloaded level batch must work offline", offlineLevel)
            assertEquals("cdn_lv_1", offlineLevel!!.id)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun streamingParser_handlesLargeDictBucketsAndEvictsOldBucketsSafely() = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_streaming_lru_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")

            fun letterSuffix(i: Int): String = "${'a' + (i / 26)}${'a' + (i % 26)}"

            fun buildBucketJson(prefix: String, count: Int): String = buildString {
                append('{')
                for (i in 0 until count) {
                    if (i > 0) append(',')
                    val key = "${prefix}word${letterSuffix(i)}"
                    append('"').append(key).append('"').append(':')
                    append("""{"word":"$key","phonetic":"/tɛst/","meanings":[{"partOfSpeech":"Noun","senses":[{"definition":"Streaming sense number $i for memory safety verification.","example":"Sample sentence $i."}]}]}""")
                }
                append('}')
            }

            val packA = gzipUtf8(buildBucketJson("a", 400))
            val packB = gzipUtf8(buildBucketJson("b", 400))
            val packC = gzipUtf8(buildBucketJson("c", 400))
            val shaA = sha256Hex(packA)
            val shaB = sha256Hex(packB)
            val shaC = sha256Hex(packC)

            val manifestJson = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.17.2",
                  "generatedAtUtc": "2026-12-17T08:00:00Z",
                  "dictionaryPacks": [
                    {"id":"dict_a","bucket":"a","path":"dict/dict_a.json.gz","sha256":"$shaA","compressedBytes":${packA.size},"entryCount":400},
                    {"id":"dict_b","bucket":"b","path":"dict/dict_b.json.gz","sha256":"$shaB","compressedBytes":${packB.size},"entryCount":400},
                    {"id":"dict_c","bucket":"c","path":"dict/dict_c.json.gz","sha256":"$shaC","compressedBytes":${packC.size},"entryCount":400}
                  ],
                  "levelBatches": []
                }
            """.trimIndent()

            val packDownloads = mutableMapOf<String, Int>()
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val path = chain.request().url.encodedPath
                    when {
                        path.endsWith("/manifest.json") -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(manifestJson.toResponseBody("application/json".toMediaType()))
                            .build()
                        path.endsWith("/dict/dict_a.json.gz") -> {
                            packDownloads["a"] = (packDownloads["a"] ?: 0) + 1
                            Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(packA.toResponseBody("application/gzip".toMediaType()))
                                .build()
                        }
                        path.endsWith("/dict/dict_b.json.gz") -> {
                            packDownloads["b"] = (packDownloads["b"] ?: 0) + 1
                            Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(packB.toResponseBody("application/gzip".toMediaType()))
                                .build()
                        }
                        path.endsWith("/dict/dict_c.json.gz") -> {
                            packDownloads["c"] = (packDownloads["c"] ?: 0) + 1
                            Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(packC.toResponseBody("application/gzip".toMediaType()))
                                .build()
                        }
                        else -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(404)
                            .message("Not Found")
                            .body(ByteArray(0).toResponseBody(null))
                            .build()
                    }
                }
                .build()

            val manager = CdnPackManager(
                context = null,
                client = client,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/user/wordhunt-cdn-data@main" },
                cacheRootDir = cacheDir
            )

            // Fetch across 3 distinct buckets (> MAX_CACHED_DICT_BUCKETS = 2) -> LRU evicts dict_a from RAM,
            // then re-tapping dict_a re-streams smoothly from disk without re-downloading from network.
            val hitA1 = manager.getOrFetchDictPackEntry("aword${letterSuffix(399)}")
            val hitB = manager.getOrFetchDictPackEntry("bword${letterSuffix(250)}")
            val hitC = manager.getOrFetchDictPackEntry("cword${letterSuffix(123)}")
            val hitA2 = manager.getOrFetchDictPackEntry("aword${letterSuffix(0)}")

            assertNotNull(hitA1)
            assertNotNull(hitB)
            assertNotNull(hitC)
            assertNotNull(hitA2)
            assertEquals("CDN", hitA2!!.sourceLabel)
            assertEquals(1, packDownloads["a"])
            assertEquals(1, packDownloads["b"])
            assertEquals(1, packDownloads["c"])
        } finally {
            tempDir.deleteRecursively()
        }
    }


    @Test
    fun parseManifest_isBackwardCompatibleWithoutNewsOrTopicsFields() {
        val legacyManifestJson = """
            {
              "schemaVersion": 1,
              "contentVersion": "2026.12.17.1",
              "generatedAtUtc": "2026-12-17T08:00:00Z",
              "dictionaryPacks": [
                {
                  "id": "dict_a",
                  "bucket": "a",
                  "path": "dict/dict_a.json.gz",
                  "sha256": "abc123",
                  "compressedBytes": 1024,
                  "entryCount": 10
                }
              ],
              "levelBatches": []
            }
        """.trimIndent()

        val parsed = parseManifestJson(legacyManifestJson)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.schemaVersion)
        assertEquals("", parsed.newsUpdatedAtUtc)
        assertEquals(15, parsed.newsRetentionDays)
        assertTrue(parsed.newsPacks.isEmpty())
        assertTrue(parsed.topicPacks.isEmpty())
        assertEquals(1, parsed.dictionaryPacks.size)
    }

    @Test
    fun feedPacks_verifySha256_respect15MinuteNewsManifestTtl_andRejectTamperedPacks() = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_feed_packs_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")
            var nowMs = 1_700_000_000_000L

            val longAstronomyBody = (1..160).joinToString(" ") { idx ->
                "Astrophysics sentence $idx describes exoplanet atmospheres and orbital spectrographs."
            }
            val longNewsBody = (1..150).joinToString(" ") { idx ->
                "International marine conservation dispatch $idx tracks ocean treaties across regions."
            }
            val longDailyBody = (1..145).joinToString(" ") { idx ->
                "Editorial daily dispatch $idx examines solar observatories and mountain weather."
            }

            val topicJson = """
                {
                  "categoryId": "astronomy_cosmos",
                  "updatedAtUtc": "2026-12-17T08:00:00Z",
                  "retentionDays": 365,
                  "articles": [
                    {
                      "id": "t_art_1",
                      "title": "Deep Space Spectrographs",
                      "subtitle": "Wikipedia",
                      "sourceName": "Wikipedia",
                      "publishedDate": "2026-12-17",
                      "theme": "SPACE",
                      "wordCount": 160,
                      "body": "$longAstronomyBody",
                      "sourceUrl": "https://en.wikipedia.org/wiki/Exoplanet"
                    }
                  ]
                }
            """.trimIndent()
            val newsJson = """
                {
                  "categoryId": "news_top_headlines",
                  "updatedAtUtc": "2026-12-17T08:00:00Z",
                  "retentionDays": 15,
                  "articles": [
                    {
                      "id": "n_art_1",
                      "title": "Global Ocean Conservation Accord",
                      "subtitle": "The Guardian · 2026-12-17",
                      "sourceName": "The Guardian",
                      "publishedDate": "2026-12-17",
                      "theme": "WORLD",
                      "wordCount": 150,
                      "body": "$longNewsBody",
                      "sourceUrl": "https://www.theguardian.com/environment"
                    }
                  ]
                }
            """.trimIndent()
            val dailyJson = """
                {
                  "categoryId": "daily_edition",
                  "updatedAtUtc": "2026-12-17T08:00:00Z",
                  "retentionDays": 15,
                  "articles": [
                    {
                      "id": "d_art_1",
                      "title": "Mountain Ridge Solar Watch",
                      "subtitle": "Daily Edition",
                      "sourceName": "BBC World",
                      "publishedDate": "2026-12-17",
                      "theme": "SCIENCE",
                      "wordCount": 145,
                      "body": "$longDailyBody",
                      "sourceUrl": "https://www.bbc.com/news"
                    }
                  ]
                }
            """.trimIndent()

            val topicGz = gzipUtf8(topicJson)
            val newsGz = gzipUtf8(newsJson)
            val dailyGz = gzipUtf8(dailyJson)
            val tamperedNewsGz = gzipUtf8("""{"categoryId":"news_tampered","articles":[]}""")

            val topicSha = sha256Hex(topicGz)
            val newsSha = sha256Hex(newsGz)
            val dailySha = sha256Hex(dailyGz)

            val manifestJson = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.17.5",
                  "generatedAtUtc": "2026-12-17T08:00:00Z",
                  "newsUpdatedAtUtc": "2026-12-17T08:00:00Z",
                  "newsRetentionDays": 15,
                  "dictionaryPacks": [],
                  "topicPacks": [
                    {
                      "id": "topic_astronomy_cosmos",
                      "categoryId": "astronomy_cosmos",
                      "path": "topics/topic_astronomy_cosmos.json.gz",
                      "sha256": "$topicSha",
                      "compressedBytes": ${topicGz.size},
                      "articleCount": 1,
                      "latestPublishedDate": "2026-12-17"
                    },
                    {
                      "id": "topic_tampered_test",
                      "categoryId": "tampered_test",
                      "path": "topics/topic_tampered_test.json.gz",
                      "sha256": "$topicSha",
                      "compressedBytes": ${tamperedNewsGz.size},
                      "articleCount": 1
                    }
                  ],
                  "newsPacks": [
                    {
                      "id": "news_top_headlines",
                      "categoryId": "news_top_headlines",
                      "path": "news/news_top_headlines.json.gz",
                      "sha256": "$newsSha",
                      "compressedBytes": ${newsGz.size},
                      "articleCount": 1,
                      "latestPublishedDate": "2026-12-17"
                    },
                    {
                      "id": "daily_edition",
                      "categoryId": "daily_edition",
                      "path": "news/daily_edition.json.gz",
                      "sha256": "$dailySha",
                      "compressedBytes": ${dailyGz.size},
                      "articleCount": 1,
                      "latestPublishedDate": "2026-12-17"
                    }
                  ],
                  "levelBatches": []
                }
            """.trimIndent()

            val manifestCalls = AtomicInteger(0)
            val manifestIfNoneMatch = mutableListOf<String?>()
            val packIdentityHeaders = mutableListOf<String?>()

            val onlineClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val path = chain.request().url.encodedPath
                    when {
                        path.endsWith("/manifest.json") -> {
                            val idx = manifestCalls.incrementAndGet()
                            manifestIfNoneMatch.add(chain.request().header("If-None-Match"))
                            if (idx == 1) {
                                Response.Builder()
                                    .request(chain.request())
                                    .protocol(Protocol.HTTP_1_1)
                                    .code(200)
                                    .message("OK")
                                    .header("ETag", "\"news-etag-1\"")
                                    .body(manifestJson.toResponseBody("application/json".toMediaType()))
                                    .build()
                            } else {
                                Response.Builder()
                                    .request(chain.request())
                                    .protocol(Protocol.HTTP_1_1)
                                    .code(304)
                                    .message("Not Modified")
                                    .body(ByteArray(0).toResponseBody(null))
                                    .build()
                            }
                        }
                        path.endsWith("/topics/topic_astronomy_cosmos.json.gz") -> {
                            packIdentityHeaders.add(chain.request().header("Accept-Encoding"))
                            Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(topicGz.toResponseBody("application/gzip".toMediaType()))
                                .build()
                        }
                        path.endsWith("/topics/topic_tampered_test.json.gz") -> {
                            packIdentityHeaders.add(chain.request().header("Accept-Encoding"))
                            Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(tamperedNewsGz.toResponseBody("application/gzip".toMediaType()))
                                .build()
                        }
                        path.endsWith("/news/news_top_headlines.json.gz") -> {
                            packIdentityHeaders.add(chain.request().header("Accept-Encoding"))
                            Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(newsGz.toResponseBody("application/gzip".toMediaType()))
                                .build()
                        }
                        path.endsWith("/news/daily_edition.json.gz") -> {
                            packIdentityHeaders.add(chain.request().header("Accept-Encoding"))
                            Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(dailyGz.toResponseBody("application/gzip".toMediaType()))
                                .build()
                        }
                        else -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(404)
                            .message("Not Found")
                            .body(ByteArray(0).toResponseBody(null))
                            .build()
                    }
                }
                .build()

            val manager = CdnPackManager(
                context = null,
                client = onlineClient,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/user/wordhunt-cdn-data@main" },
                cacheRootDir = cacheDir,
                clockMs = { nowMs }
            )

            // 1. Topic pack fetch + manifest check
            val topicDoc = manager.getOrFetchTopicPassage("astronomy_cosmos", maxWords = 1_400)
            assertNotNull(topicDoc)
            assertEquals("Deep Space Spectrographs", topicDoc!!.title)
            assertEquals(PassageSource.WIKIPEDIA, topicDoc.source)
            assertEquals(PassageTheme.ASTRONOMY, topicDoc.theme)
            assertEquals(1, manifestCalls.get())

            // 2. Within 15 min -> refreshManifestForNews is throttled (no extra network call)
            nowMs += 5L * 60L * 1000L
            val dailyDocInitial = manager.getOrFetchDailyEdition("2026-12-17", maxWords = 1_400)
            assertNotNull(dailyDocInitial)
            assertEquals("Mountain Ridge Solar Watch", dailyDocInitial!!.title)
            assertEquals(PassageSource.NEWS, dailyDocInitial.source)
            assertTrue(dailyDocInitial.subtitle.startsWith("Daily Edition · 2026-12-17"))
            assertEquals(1, manifestCalls.get())

            // 3. Past 15 min TTL -> refreshManifestForNews sends If-None-Match and honors 304 Not Modified
            nowMs += 15L * 60L * 1000L
            val dailyDoc = manager.getOrFetchDailyEdition("2026-12-17", maxWords = 1_400)
            assertNotNull(dailyDoc)
            assertEquals("Mountain Ridge Solar Watch", dailyDoc!!.title)
            assertEquals(PassageSource.NEWS, dailyDoc.source)
            assertTrue(dailyDoc.subtitle.startsWith("Daily Edition · 2026-12-17"))
            assertEquals(2, manifestCalls.get())
            assertEquals("\"news-etag-1\"", manifestIfNoneMatch[1])
            assertEquals(nowMs, store.getManifestLastCheckedMs())

            // 4. Tampered feed pack is rejected on SHA-256 mismatch and discarded
            val tampered = manager.getOrFetchTopicPassage("tampered_test", maxWords = 1_400)
            assertNull(tampered)
            assertFalse(File(cacheDir, "topics/topic_tampered_test.json.gz").exists())
            assertFalse(File(cacheDir, "topics/topic_tampered_test.json.gz.tmp").exists())
            assertTrue(packIdentityHeaders.all { it == "identity" })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun rollingMain_manifestUpdate_redownloadsChangedNewsSha_keepsUnchangedDictAndLevelsCached_andClearsRemovedEtag() = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_step13_rollover_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")
            var nowMs = 1_700_000_000_000L

            val dictGz = gzipUtf8("""{"beacon":{"word":"Beacon","meanings":[{"partOfSpeech":"Noun","senses":[{"definition":"A guiding signal light."}]}]}}""")
            val dictSha = sha256Hex(dictGz)
            val levelGz = gzipUtf8("""{"batchIndex":0,"startLevel":1,"endLevel":100,"levels":[{"level":1,"title":"Harbor Lantern","theme":"HISTORY","wordCount":1000,"body":"Keepers tended the bright harbor lantern through stormy nights.","handcraftedClues":{}}]}""")
            val levelSha = sha256Hex(levelGz)

            val newsBodyV1 = (1..140).joinToString(" ") { "Day one maritime weather report $it tracks calm coastal currents." }
            val newsBodyV2 = (1..140).joinToString(" ") { "Day two alpine astronomy dispatch $it tracks clear winter skies." }
            val newsGzV1 = gzipUtf8("""{"categoryId":"daily_edition","updatedAtUtc":"2026-12-18T01:30:00Z","retentionDays":15,"articles":[{"id":"d1","title":"Day One Coast","subtitle":"BBC","sourceName":"BBC","publishedDate":"2026-12-18","theme":"WORLD","wordCount":140,"body":"$newsBodyV1"}]}""")
            val newsGzV2 = gzipUtf8("""{"categoryId":"daily_edition","updatedAtUtc":"2026-12-19T01:30:00Z","retentionDays":15,"articles":[{"id":"d2","title":"Day Two Skies","subtitle":"NASA","sourceName":"NASA","publishedDate":"2026-12-19","theme":"SPACE","wordCount":140,"body":"$newsBodyV2"}]}""")
            val newsShaV1 = sha256Hex(newsGzV1)
            val newsShaV2 = sha256Hex(newsGzV2)

            fun manifestJson(version: String, newsSha: String, newsBytes: Int, date: String) = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "$version",
                  "generatedAtUtc": "${date}T01:30:00Z",
                  "newsUpdatedAtUtc": "${date}T01:30:00Z",
                  "newsRetentionDays": 15,
                  "dictionaryPacks": [
                    {"id":"dict_b","bucket":"b","path":"dict/dict_b.json.gz","sha256":"$dictSha","compressedBytes":${dictGz.size},"entryCount":1}
                  ],
                  "levelBatches": [
                    {"id":"levels_0001_0100","batchIndex":0,"startLevel":1,"endLevel":100,"path":"levels/levels_0001_0100.json.gz","sha256":"$levelSha","compressedBytes":${levelGz.size},"levelCount":1}
                  ],
                  "newsPacks": [
                    {"id":"daily_edition","categoryId":"daily_edition","path":"news/daily_edition.json.gz","sha256":"$newsSha","compressedBytes":$newsBytes,"articleCount":1,"latestPublishedDate":"$date"}
                  ],
                  "topicPacks": []
                }
            """.trimIndent()

            var servingV2 = false
            val dictHits = AtomicInteger(0)
            val levelHits = AtomicInteger(0)
            val newsHits = AtomicInteger(0)

            val onlineClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val path = chain.request().url.encodedPath
                    when {
                        path.endsWith("/manifest.json") -> {
                            val builder = Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                            if (!servingV2) {
                                builder.header("ETag", "\"manifest-v1\"")
                                    .body(manifestJson("2026.12.18.1", newsShaV1, newsGzV1.size, "2026-12-18").toResponseBody("application/json".toMediaType()))
                            } else {
                                // Intentionally omit ETag to confirm stale ETag is cleared on 200 OK
                                builder.body(manifestJson("2026.12.19.1", newsShaV2, newsGzV2.size, "2026-12-19").toResponseBody("application/json".toMediaType()))
                            }
                            builder.build()
                        }
                        path.endsWith("/dict/dict_b.json.gz") -> {
                            dictHits.incrementAndGet()
                            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                                .body(dictGz.toResponseBody("application/gzip".toMediaType())).build()
                        }
                        path.endsWith("/levels/levels_0001_0100.json.gz") -> {
                            levelHits.incrementAndGet()
                            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                                .body(levelGz.toResponseBody("application/gzip".toMediaType())).build()
                        }
                        path.endsWith("/news/daily_edition.json.gz") -> {
                            newsHits.incrementAndGet()
                            val bytes = if (servingV2) newsGzV2 else newsGzV1
                            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                                .body(bytes.toResponseBody("application/gzip".toMediaType())).build()
                        }
                        else -> Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                            .body(ByteArray(0).toResponseBody(null)).build()
                    }
                }
                .build()

            val manager = CdnPackManager(
                context = null,
                client = onlineClient,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/The-WordHunt/wordhunt-cdn-data@main" },
                cacheRootDir = cacheDir,
                clockMs = { nowMs }
            )

            // Initial sync downloads dict_b, levels_0001_0100, and daily_edition v1
            assertEquals("Beacon", manager.getOrFetchDictPackEntry("beacon")!!.word)
            assertEquals("Harbor Lantern", manager.getOrFetchCampaignLevel(1)!!.title)
            assertEquals("Day One Coast", manager.getOrFetchDailyEdition("2026-12-18")!!.title)
            assertEquals("\"manifest-v1\"", store.getManifestEtag())
            assertEquals(1, dictHits.get())
            assertEquals(1, levelHits.get())
            assertEquals(1, newsHits.get())

            // Next day rolling @main update: only daily_edition SHA changes; ETag omitted
            servingV2 = true
            nowMs += 20L * 60L * 1000L
            assertEquals("Day Two Skies", manager.getOrFetchDailyEdition("2026-12-19")!!.title)
            assertEquals("Beacon", manager.getOrFetchDictPackEntry("beacon")!!.word)
            assertEquals("Harbor Lantern", manager.getOrFetchCampaignLevel(1)!!.title)

            assertNull("Stale ETag must be cleared when 200 OK omits ETag", store.getManifestEtag())
            assertEquals(1, dictHits.get())
            assertEquals(1, levelHits.get())
            assertEquals(2, newsHits.get())
            assertEquals(newsShaV2, store.getInstalledPackSha("daily_edition"))

            // Offline fallback serves latest verified cache for all three domains
            val offlineClient = OkHttpClient.Builder()
                .addInterceptor { throw IOException("Offline") }
                .build()
            val offlineManager = CdnPackManager(
                context = null,
                client = offlineClient,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/The-WordHunt/wordhunt-cdn-data@main" },
                cacheRootDir = cacheDir,
                clockMs = { nowMs + 60L * 60L * 1000L }
            )
            assertEquals("Beacon", offlineManager.getOrFetchDictPackEntry("beacon")!!.word)
            assertEquals("Harbor Lantern", offlineManager.getOrFetchCampaignLevel(1)!!.title)
            assertEquals("Day Two Skies", offlineManager.getOrFetchDailyEdition("2026-12-19")!!.title)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun topicPack_excludesSeenIdsLevelIndependently_withoutDigest(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_topic_seen_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")
            val body1 = (1..36).joinToString(" ") { "Chemical genetics uses small molecules in cells $it." }
            val body2 = (1..36).joinToString(" ") { "Epigenetics alters gene expression without DNA edits $it." }
            val body3 = (1..36).joinToString(" ") { "Protein folding shapes cellular enzyme activity clearly $it." }
            val topicGz = gzipUtf8(
                """{"categoryId":"biology_genetics","updatedAtUtc":"2026-12-19T01:30:00Z","retentionDays":3650,"articles":[""" +
                    """{"id":"t1","title":"Chemical Genetics","subtitle":"Wikipedia","sourceName":"Wikipedia","publishedDate":"2026-12-19","theme":"BIOLOGY","wordCount":288,"body":"$body1"},""" +
                    """{"id":"t2","title":"Epigenetics","subtitle":"Wikipedia","sourceName":"Wikipedia","publishedDate":"2026-12-19","theme":"BIOLOGY","wordCount":288,"body":"$body2"},""" +
                    """{"id":"t3","title":"Protein Folding","subtitle":"Wikipedia","sourceName":"Wikipedia","publishedDate":"2026-12-19","theme":"BIOLOGY","wordCount":288,"body":"$body3"}""" +
                    """]}"""
            )
            val sha = sha256Hex(topicGz)
            val manifest = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.19.4",
                  "generatedAtUtc": "2026-12-19T01:30:00Z",
                  "newsUpdatedAtUtc": "2026-12-19T01:30:00Z",
                  "newsRetentionDays": 15,
                  "dictionaryPacks": [],
                  "levelBatches": [],
                  "newsPacks": [],
                  "topicPacks": [
                    {"id":"topic_biology_genetics","categoryId":"biology_genetics","path":"topics/topic_biology_genetics.json.gz","sha256":"$sha","compressedBytes":${topicGz.size},"entryCount":3}
                  ]
                }
            """.trimIndent()

            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val path = chain.request().url.encodedPath
                    val (code, bodyBytes, ct) = when {
                        path.endsWith("/manifest.json") -> Triple(200, manifest.toByteArray(Charsets.UTF_8), "application/json")
                        path.endsWith("/topics/topic_biology_genetics.json.gz") -> Triple(200, topicGz, "application/gzip")
                        else -> Triple(404, ByteArray(0), "text/plain")
                    }
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("OK")
                        .body(bodyBytes.toResponseBody(ct.toMediaType()))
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

            // Excluding t1 & t2 even with attemptIndex=0 must pick unseen t3 as the lead article.
            val singlePicked = manager.getOrFetchTopicPassageSelection(
                topicId = "biology_genetics",
                attemptIndex = 0,
                maxWords = 1_500,
                excludeDocumentIds = setOf("cdn_topic_biology_genetics_t1", "cdn_topic_biology_genetics_t2"),
                allowTopicStitching = false
            )
            assertNotNull(singlePicked)
            assertEquals("cdn_topic_biology_genetics_t3", singlePicked!!.document.id)
            assertEquals(listOf("cdn_topic_biology_genetics_t3"), singlePicked.includedDocumentIds)
            assertFalse("Single-article mode must not add ——— divider", singlePicked.document.cleanedBody.contains("———"))
            assertFalse("Topic subtitle must not say Digest", singlePicked.document.subtitle.contains("Digest"))

            val stitchedPicked = manager.getOrFetchTopicPassageSelection(
                topicId = "biology_genetics",
                attemptIndex = 0,
                maxWords = 1_500,
                excludeDocumentIds = setOf("cdn_topic_biology_genetics_t1", "cdn_topic_biology_genetics_t2")
            )
            assertNotNull(stitchedPicked)
            assertEquals("cdn_topic_biology_genetics_t3", stitchedPicked!!.document.id)
            assertTrue("High-level topic budget should stitch short articles cleanly", stitchedPicked.document.cleanedBody.contains("———"))
            assertTrue("Stitched passage must not exceed maxWords", stitchedPicked.document.wordCount <= 1_500)
            assertEquals(stitchedPicked.includedDocumentIds.size, stitchedPicked.includedDocumentIds.toSet().size)
            assertFalse("Topic subtitle must not say Digest", stitchedPicked.document.subtitle.contains("Digest"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun cachedPacks_workOfflineWithZeroNetworkCalls() = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_offline_cached_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")
            val bodyText = (1..140).joinToString(" ") { "word$it" }
            val topicJson = """{"articles":[{"id":"t1","title":"Cached Genetics","body":"$bodyText","wordCount":140,"source":"WIKIPEDIA"}]}"""
            val newsJson = """{"articles":[{"id":"n1","title":"Cached World News","body":"$bodyText","wordCount":140,"source":"NEWS"}]}"""
            val deepJson = """{"articles":[{"id":"d1","title":"Cached Deep Read","body":"$bodyText","wordCount":140,"source":"WIKIPEDIA"}]}"""
            val topicGz = gzipUtf8(topicJson)
            val newsGz = gzipUtf8(newsJson)
            val deepGz = gzipUtf8(deepJson)
            val topicSha = sha256Hex(topicGz)
            val newsSha = sha256Hex(newsGz)
            val deepSha = sha256Hex(deepGz)

            val manifest = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.19.1",
                  "generatedAtUtc": "2026-12-19T05:00:00Z",
                  "dictionaryPacks": [],
                  "levelBatches": [],
                  "newsPacks": [
                    {"id":"news_world","categoryId":"world","path":"news/news_world.json.gz","sha256":"$newsSha","compressedBytes":${newsGz.size},"entryCount":1},
                    {"id":"daily_deep_read","categoryId":"daily_deep_read","path":"news/daily_deep_read.json.gz","sha256":"$deepSha","compressedBytes":${deepGz.size},"entryCount":1}
                  ],
                  "topicPacks": [
                    {"id":"topic_biology_genetics","categoryId":"biology_genetics","path":"topics/topic_biology_genetics.json.gz","sha256":"$topicSha","compressedBytes":${topicGz.size},"entryCount":1}
                  ]
                }
            """.trimIndent()

            val networkCalls = AtomicInteger(0)
            var allowHttp = true
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    networkCalls.incrementAndGet()
                    if (!allowHttp) {
                        throw IOException("Offline")
                    }
                    val path = chain.request().url.encodedPath
                    val (code, bytes, ct) = when {
                        path.endsWith("/manifest.json") -> Triple(200, manifest.toByteArray(Charsets.UTF_8), "application/json")
                        path.endsWith("/topics/topic_biology_genetics.json.gz") -> Triple(200, topicGz, "application/gzip")
                        path.endsWith("/news/news_world.json.gz") -> Triple(200, newsGz, "application/gzip")
                        path.endsWith("/news/daily_deep_read.json.gz") -> Triple(200, deepGz, "application/gzip")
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

            assertFalse(manager.hasCachedTopicPack("biology_genetics"))

            // Populate cache while online
            assertNotNull(manager.getOrFetchTopicPassage("biology_genetics", allowNetwork = true))
            assertTrue(manager.hasCachedTopicPack("biology_genetics"))

            // Go completely offline and verify zero network attempts
            allowHttp = false
            val callsBeforeOffline = networkCalls.get()

            assertEquals("cdn_topic_biology_genetics_t1", manager.getOrFetchTopicPassage("biology_genetics", allowNetwork = false)?.id)
            assertFalse(manager.hasCachedTopicPack("uncached_topic"))
            assertNull(manager.getOrFetchTopicPassage("uncached_topic", allowNetwork = false))
            assertEquals(callsBeforeOffline, networkCalls.get())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun forceRefreshManifestFromNetwork_bypassesEtagAndCacheAndReportsErrors() = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_force_refresh_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")
            val bodyText = (1..140).joinToString(" ") { "word$it" }
            val topicJson = """{"articles":[{"id":"t1","title":"Cached Topic","body":"$bodyText","wordCount":140,"source":"WIKIPEDIA"}]}"""
            val topicGz = gzipUtf8(topicJson)
            val topicSha = sha256Hex(topicGz)

            fun manifestJson(version: String) = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "$version",
                  "generatedAtUtc": "2027-01-01T12:00:00Z",
                  "dictionaryPacks": [],
                  "levelBatches": [],
                  "newsPacks": [],
                  "topicPacks": [
                    {"id":"topic_animals","categoryId":"animals","path":"topics/topic_animals.json.gz","sha256":"$topicSha","compressedBytes":${topicGz.size},"entryCount":1}
                  ]
                }
            """.trimIndent()

            var serverVersion = "2027.01.01.1000"
            var serverStatus = 200
            val capturedIfNoneMatch = mutableListOf<String?>()
            val capturedCacheControl = mutableListOf<String?>()
            val capturedHasTimestamp = mutableListOf<Boolean>()

            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val path = req.url.encodedPath
                    if (path.endsWith("/manifest.json")) {
                        capturedIfNoneMatch.add(req.header("If-None-Match"))
                        capturedCacheControl.add(req.header("Cache-Control"))
                        capturedHasTimestamp.add(!req.url.queryParameter("t").isNullOrBlank())
                        val body = if (serverStatus == 200) {
                            manifestJson(serverVersion).toByteArray(Charsets.UTF_8)
                        } else {
                            ByteArray(0)
                        }
                        return@addInterceptor Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(serverStatus)
                            .message(if (serverStatus == 200) "OK" else "Server Error")
                            .header("ETag", "\"etag-$serverVersion\"")
                            .body(body.toResponseBody("application/json".toMediaType()))
                            .build()
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(topicGz.toResponseBody("application/gzip".toMediaType()))
                        .build()
                }
                .build()

            var now = 1_700_000_000_000L
            val manager = CdnPackManager(
                context = null,
                client = client,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.example.invalid" },
                cacheRootDir = cacheDir,
                clockMs = { now }
            )

            // Warm manifest cache and parsed in-memory topic cache
            assertEquals("2027.01.01.1000", manager.refreshManifest(force = false)?.contentVersion)
            assertNotNull(manager.getOrFetchTopicPassage("animals", allowNetwork = true))
            assertEquals(1, manager.cachedPackCounts().third)

            // Simulate remote repo update within TTL window
            now += 5_000L
            serverVersion = "2027.01.01.2000"
            val forced = manager.forceRefreshManifestFromNetwork()
            assertTrue(forced.isSuccess)
            assertEquals("2027.01.01.2000", forced.getOrNull()?.contentVersion)
            assertEquals("2027.01.01.2000", manager.getCachedManifestVersion())
            assertNull(capturedIfNoneMatch.last())
            assertEquals("no-cache", capturedCacheControl.last())
            assertTrue(capturedHasTimestamp.last())
            // Memory caches cleared on forced refresh
            assertEquals(Triple(0, 0, 0), manager.cachedPackCounts())

            // HTTP error fails explicitly instead of silently returning stale cached manifest
            now += 5_000L
            serverStatus = 503
            val failed = manager.forceRefreshManifestFromNetwork()
            assertTrue(failed.isFailure)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun jsDelivrStaleCache_forceRefreshAndPackFallbackUseRawGitHub() = runBlocking {
        assertEquals(
            "https://raw.githubusercontent.com/The-WordHunt/wordhunt-cdn-data/main",
            CdnPackManager.deriveRawGitHubBaseUrl("https://cdn.jsdelivr.net/gh/The-WordHunt/wordhunt-cdn-data@main")
        )
        assertNull(CdnPackManager.deriveRawGitHubBaseUrl("https://example.invalid/cdn"))

        val tempDir = Files.createTempDirectory("cdn_jsdelivr_raw_fallback_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")
            val bodyText = (1..120).joinToString(" ") { "word$it" }
            val oldBatchGz = gzipUtf8("""{"batchIndex":0,"levels":[{"level":1,"title":"Wolf","theme":"BIOLOGY","body":"$bodyText","wordCount":120}]}""")
            val newBatchGz = gzipUtf8("""{"batchIndex":0,"levels":[{"level":1,"title":"Dog","theme":"BIOLOGY","body":"$bodyText","wordCount":120}]}""")
            val oldSha = sha256Hex(oldBatchGz)
            val newSha = sha256Hex(newBatchGz)

            fun manifestJson(version: String, sha: String, size: Int) = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "$version",
                  "generatedAtUtc": "2027-01-02T03:47:00Z",
                  "dictionaryPacks": [],
                  "levelBatches": [
                    {"id":"levels_0001_0100","batchIndex":0,"startLevel":1,"endLevel":100,"path":"levels/levels_0001_0100.json.gz","sha256":"$sha","compressedBytes":$size,"levelCount":100}
                  ],
                  "newsPacks": [],
                  "topicPacks": []
                }
            """.trimIndent()

            val requestedUrls = mutableListOf<String>()
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val urlStr = req.url.toString()
                    requestedUrls.add(urlStr)
                    val host = req.url.host
                    val path = req.url.encodedPath
                    val (code, bytes, ct) = when {
                        host == "cdn.jsdelivr.net" && path.endsWith("/manifest.json") ->
                            Triple(200, manifestJson("2027.01.02.1", oldSha, oldBatchGz.size).toByteArray(Charsets.UTF_8), "application/json")
                        host == "raw.githubusercontent.com" && path.endsWith("/manifest.json") ->
                            Triple(200, manifestJson("2027.01.02.0347", newSha, newBatchGz.size).toByteArray(Charsets.UTF_8), "application/json")
                        host == "cdn.jsdelivr.net" && path.endsWith("/levels/levels_0001_0100.json.gz") ->
                            Triple(200, oldBatchGz, "application/gzip") // stale edge cache -> SHA mismatch
                        host == "raw.githubusercontent.com" && path.endsWith("/levels/levels_0001_0100.json.gz") ->
                            Triple(200, newBatchGz, "application/gzip") // fresh pack matches new SHA
                        else -> Triple(404, ByteArray(0), "text/plain")
                    }
                    Response.Builder()
                        .request(req)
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
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/The-WordHunt/wordhunt-cdn-data@main" },
                cacheRootDir = cacheDir
            )

            // 1. Forced refresh hits raw.githubusercontent.com first and bypasses stale jsDelivr manifest
            val refreshed = manager.forceRefreshManifestFromNetwork()
            assertTrue(refreshed.isSuccess)
            assertEquals("2027.01.02.0347", refreshed.getOrNull()?.contentVersion)
            assertTrue(requestedUrls.first().startsWith("https://raw.githubusercontent.com/The-WordHunt/wordhunt-cdn-data/main/manifest.json?t="))

            // 2. Pack download sees SHA mismatch on stale jsDelivr, retries from raw, and returns Dog
            val lv1 = manager.getOrFetchCampaignLevel(1)
            assertNotNull(lv1)
            assertEquals("Dog", lv1!!.title)
            assertTrue(requestedUrls.any { it == "https://cdn.jsdelivr.net/gh/The-WordHunt/wordhunt-cdn-data@main/levels/levels_0001_0100.json.gz" })
            assertTrue(requestedUrls.any { it == "https://raw.githubusercontent.com/The-WordHunt/wordhunt-cdn-data/main/levels/levels_0001_0100.json.gz" })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun createStateStore(dir: File): CdnStateStore {
        val ds = PreferenceDataStoreFactory.create(
            produceFile = { File(dir, "wordhunt_cdn_prefs.preferences_pb") }
        )
        return CdnStateStore(ds)
    }

    private fun gzipUtf8(text: String): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return bos.toByteArray()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
