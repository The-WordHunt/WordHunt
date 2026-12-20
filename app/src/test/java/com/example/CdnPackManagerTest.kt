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
            val newsDoc = manager.getOrFetchNewsPassage("news_top_headlines", maxWords = 1_400)
            assertNotNull(newsDoc)
            assertEquals("Global Ocean Conservation Accord", newsDoc!!.title)
            assertEquals(PassageSource.NEWS, newsDoc.source)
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
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/abracadabluu/wordhunt-cdn-data@main" },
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
                baseUrlProvider = { "https://cdn.jsdelivr.net/gh/abracadabluu/wordhunt-cdn-data@main" },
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
    fun newsPack_excludesRecentIdsAcrossPlays_andScrubsPhotoCredits(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_news_exclude_credits_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")
            val bodyA = "Photograph/CNN. " + (1..130).joinToString(" ") { "Engineers checked ridge turbine $it." }
            val bodyB = (1..130).joinToString(" ") { "Astronomers mapped faint nebula arc $it." }
            val bodyC = (1..130).joinToString(" ") { "Botanists catalogued alpine moss colony $it." }
            val newsGz = gzipUtf8(
                """{"categoryId":"news_top_headlines","updatedAtUtc":"2026-12-19T01:30:00Z","retentionDays":15,"articles":[""" +
                    """{"id":"a1","title":"Ridge Turbine","subtitle":"BBC","sourceName":"BBC","publishedDate":"2026-12-19","theme":"WORLD","wordCount":132,"body":"$bodyA"},""" +
                    """{"id":"b2","title":"Nebula Arc","subtitle":"NASA","sourceName":"NASA","publishedDate":"2026-12-19","theme":"ASTRONOMY","wordCount":130,"body":"$bodyB"},""" +
                    """{"id":"c3","title":"Alpine Moss","subtitle":"Guardian","sourceName":"The Guardian","publishedDate":"2026-12-19","theme":"BIOLOGY","wordCount":130,"body":"$bodyC"}""" +
                    """]}"""
            )
            val sha = sha256Hex(newsGz)
            val manifest = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.19.1",
                  "generatedAtUtc": "2026-12-19T01:30:00Z",
                  "newsUpdatedAtUtc": "2026-12-19T01:30:00Z",
                  "newsRetentionDays": 15,
                  "dictionaryPacks": [],
                  "levelBatches": [],
                  "newsPacks": [
                    {"id":"news_top_headlines","categoryId":"news_top_headlines","path":"news/news_top_headlines.json.gz","sha256":"$sha","compressedBytes":${newsGz.size},"entryCount":3}
                  ],
                  "topicPacks": []
                }
            """.trimIndent()

            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val path = chain.request().url.encodedPath
                    val (code, bodyBytes, ct) = when {
                        path.endsWith("/manifest.json") -> Triple(200, manifest.toByteArray(Charsets.UTF_8), "application/json")
                        path.endsWith("/news/news_top_headlines.json.gz") -> Triple(200, newsGz, "application/gzip")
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

            // First fetch returns a1 with Photograph/CNN scrubbed
            val first = manager.getOrFetchNewsPassage("news_top_headlines", attemptIndex = 0, maxWords = 1_400)
            assertNotNull(first)
            assertEquals("cdn_news_news_top_headlines_a1", first!!.id)
            assertFalse("Expected Photograph/CNN scrubbed on cached pack", first.cleanedBody.contains("Photograph/CNN", ignoreCase = true))
            assertFalse("Expected no stray leading dot", first.cleanedBody.startsWith("."))

            // Excluding a1 & b2 even with attemptIndex=0 must pick c3 instead of repeating
            val unseen = manager.getOrFetchNewsPassage(
                beatId = "news_top_headlines",
                attemptIndex = 0,
                maxWords = 1_400,
                excludeDocumentIds = setOf("cdn_news_news_top_headlines_a1", "cdn_news_news_top_headlines_b2")
            )
            assertNotNull(unseen)
            assertEquals("cdn_news_news_top_headlines_c3", unseen!!.id)

            // When all 3 are in excludeDocumentIds, fall back gracefully while still skipping current doc c3
            val wrapped = manager.getOrFetchNewsPassage(
                beatId = "news_top_headlines",
                attemptIndex = 0,
                maxWords = 1_400,
                excludeDocumentId = "cdn_news_news_top_headlines_c3",
                excludeDocumentIds = setOf(
                    "cdn_news_news_top_headlines_a1",
                    "cdn_news_news_top_headlines_b2",
                    "cdn_news_news_top_headlines_c3"
                )
            )
            assertNotNull(wrapped)
            assertTrue("Expected wrap-around to still skip current doc c3", wrapped!!.id != "cdn_news_news_top_headlines_c3")
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun newsDigest_combinesShortSameBeatStoriesWithDividerAndHeadline(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_news_digest_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")
            val body1 = (1..36).joinToString(" ") { "Engineers checked ridge turbine $it." }
            val body2 = (1..36).joinToString(" ") { "Astronomers mapped faint nebula $it." }
            val body3 = (1..36).joinToString(" ") { "Botanists catalogued alpine moss $it." }
            val newsGz = gzipUtf8(
                """{"categoryId":"news_science","updatedAtUtc":"2026-12-19T01:30:00Z","retentionDays":15,"articles":[""" +
                    """{"id":"s1","title":"Ridge Turbine Update","subtitle":"BBC","sourceName":"BBC","publishedDate":"2026-12-19","theme":"SCIENCE","wordCount":180,"body":"$body1"},""" +
                    """{"id":"s2","title":"Nebula Arc Mapped","subtitle":"NASA","sourceName":"NASA","publishedDate":"2026-12-19","theme":"ASTRONOMY","wordCount":180,"body":"$body2"},""" +
                    """{"id":"s3","title":"Alpine Moss Survey","subtitle":"Guardian","sourceName":"The Guardian","publishedDate":"2026-12-19","theme":"BIOLOGY","wordCount":180,"body":"$body3"}""" +
                    """]}"""
            )
            val sha = sha256Hex(newsGz)
            val manifest = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.19.2",
                  "generatedAtUtc": "2026-12-19T01:30:00Z",
                  "newsUpdatedAtUtc": "2026-12-19T01:30:00Z",
                  "newsRetentionDays": 15,
                  "dictionaryPacks": [],
                  "levelBatches": [],
                  "newsPacks": [
                    {"id":"news_science","categoryId":"news_science","path":"news/news_science.json.gz","sha256":"$sha","compressedBytes":${newsGz.size},"entryCount":3}
                  ],
                  "topicPacks": []
                }
            """.trimIndent()

            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val path = chain.request().url.encodedPath
                    val (code, bodyBytes, ct) = when {
                        path.endsWith("/manifest.json") -> Triple(200, manifest.toByteArray(Charsets.UTF_8), "application/json")
                        path.endsWith("/news/news_science.json.gz") -> Triple(200, newsGz, "application/gzip")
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

            val doc = manager.getOrFetchNewsPassage("news_science", attemptIndex = 0, maxWords = 1_000)
            assertNotNull(doc)
            assertTrue("Expected digest wordCount >= 500, got ${doc!!.wordCount}", doc.wordCount >= 500)
            assertTrue("Expected divider between stories", doc.cleanedBody.contains("———"))
            assertTrue("Expected appended story headline", doc.cleanedBody.contains("Nebula Arc Mapped"))
            assertTrue("Expected Digest label in subtitle, got ${doc.subtitle}", doc.subtitle.contains("Digest (3 stories)"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun dailyDeepRead_fetchesSingleTopicLongReadWithoutDigest(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_deep_read_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")
            val longBody1 = (1..140).joinToString(" ") { "Curators documented ancient harbor trade routes carefully $it." }
            val longBody2 = (1..120).joinToString(" ") { "Geologists traced volcanic basalt ridges across islands $it." }
            val gz = gzipUtf8(
                """{"categoryId":"daily_deep_read","updatedAtUtc":"2026-12-19T01:30:00Z","retentionDays":30,"articles":[""" +
                    """{"id":"deep_1","title":"Harbor Trade Routes","subtitle":"Wikipedia Featured Article","sourceName":"Wikipedia Featured Article","publishedDate":"2026-12-19","theme":"HISTORY","wordCount":980,"body":"$longBody1"},""" +
                    """{"id":"deep_2","title":"Basalt Ridges","subtitle":"Wikipedia On This Day","sourceName":"Wikipedia On This Day","publishedDate":"2026-12-19","theme":"SCIENCE","wordCount":840,"body":"$longBody2"}""" +
                    """]}"""
            )
            val sha = sha256Hex(gz)
            val manifest = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.19.3",
                  "generatedAtUtc": "2026-12-19T01:30:00Z",
                  "newsUpdatedAtUtc": "2026-12-19T01:30:00Z",
                  "newsRetentionDays": 15,
                  "dictionaryPacks": [],
                  "levelBatches": [],
                  "newsPacks": [
                    {"id":"daily_deep_read","categoryId":"daily_deep_read","path":"news/daily_deep_read.json.gz","sha256":"$sha","compressedBytes":${gz.size},"entryCount":2}
                  ],
                  "topicPacks": []
                }
            """.trimIndent()

            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val path = chain.request().url.encodedPath
                    val (code, bodyBytes, ct) = when {
                        path.endsWith("/manifest.json") -> Triple(200, manifest.toByteArray(Charsets.UTF_8), "application/json")
                        path.endsWith("/news/daily_deep_read.json.gz") -> Triple(200, gz, "application/gzip")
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

            val doc = manager.getOrFetchDailyDeepRead(attemptIndex = 0, maxWords = 5_000)
            assertNotNull(doc)
            assertEquals("cdn_deep_read_deep_1", doc!!.id)
            assertFalse("Deep read must stay single-topic (no ——— digest divider)", doc.cleanedBody.contains("———"))
            assertFalse("Deep read subtitle must not say Digest", doc.subtitle.contains("Digest"))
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

            // Excluding t1 & t2 even with attemptIndex=0 must pick unseen t3, single-topic only (no digest)
            val picked = manager.getOrFetchTopicPassage(
                topicId = "biology_genetics",
                attemptIndex = 0,
                maxWords = 1_500,
                excludeDocumentIds = setOf("cdn_topic_biology_genetics_t1", "cdn_topic_biology_genetics_t2")
            )
            assertNotNull(picked)
            assertEquals("cdn_topic_biology_genetics_t3", picked!!.id)
            assertFalse("Topic pack must remain single-article (no ——— digest divider)", picked.cleanedBody.contains("———"))
            assertFalse("Topic subtitle must not say Digest", picked.subtitle.contains("Digest"))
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
            assertFalse(manager.hasCachedNewsPack("world"))
            assertFalse(manager.hasCachedDailyDeepRead())

            // Populate cache while online
            assertNotNull(manager.getOrFetchTopicPassage("biology_genetics", allowNetwork = true))
            assertNotNull(manager.getOrFetchNewsPassage("world", allowNetwork = true))
            assertNotNull(manager.getOrFetchDailyDeepRead(allowNetwork = true))

            assertTrue(manager.hasCachedTopicPack("biology_genetics"))
            assertTrue(manager.hasCachedNewsPack("world"))
            assertTrue(manager.hasCachedDailyDeepRead())

            // Go completely offline and verify zero network attempts
            allowHttp = false
            val callsBeforeOffline = networkCalls.get()

            assertEquals("cdn_topic_biology_genetics_t1", manager.getOrFetchTopicPassage("biology_genetics", allowNetwork = false)?.id)
            assertEquals("cdn_news_world_n1", manager.getOrFetchNewsPassage("world", allowNetwork = false)?.id)
            assertEquals("cdn_deep_read_d1", manager.getOrFetchDailyDeepRead(allowNetwork = false)?.id)
            assertFalse(manager.hasCachedNewsPack("uncached_beat"))
            assertNull(manager.getOrFetchNewsPassage("uncached_beat", allowNetwork = false))
            assertEquals(callsBeforeOffline, networkCalls.get())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun prewarmAllNewsPacksFileOnly_marksTodaySyncedAndSkipsSecondDownload() = runBlocking {
        val tempDir = Files.createTempDirectory("cdn_news_prewarm_test").toFile()
        try {
            val store = createStateStore(tempDir)
            val cacheDir = File(tempDir, "cdn_packs")
            val bodyText = (1..140).joinToString(" ") { "story$it" }
            val worldGz = gzipUtf8("""{"articles":[{"id":"w1","title":"World","body":"$bodyText","wordCount":140,"source":"NEWS"}]}""")
            val techGz = gzipUtf8("""{"articles":[{"id":"t1","title":"Tech","body":"$bodyText","wordCount":140,"source":"NEWS"}]}""")
            val worldSha = sha256Hex(worldGz)
            val techSha = sha256Hex(techGz)

            val manifest = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.19.1",
                  "generatedAtUtc": "2026-12-19T05:00:00Z",
                  "dictionaryPacks": [],
                  "levelBatches": [],
                  "newsPacks": [
                    {"id":"news_world","categoryId":"world","path":"news/news_world.json.gz","sha256":"$worldSha","compressedBytes":${worldGz.size},"entryCount":1},
                    {"id":"news_tech","categoryId":"tech","path":"news/news_tech.json.gz","sha256":"$techSha","compressedBytes":${techGz.size},"entryCount":1}
                  ],
                  "topicPacks": []
                }
            """.trimIndent()

            val packDownloads = AtomicInteger(0)
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val path = chain.request().url.encodedPath
                    val (code, bytes, ct) = when {
                        path.endsWith("/manifest.json") -> Triple(200, manifest.toByteArray(Charsets.UTF_8), "application/json")
                        path.endsWith("/news/news_world.json.gz") -> {
                            packDownloads.incrementAndGet()
                            Triple(200, worldGz, "application/gzip")
                        }
                        path.endsWith("/news/news_tech.json.gz") -> {
                            packDownloads.incrementAndGet()
                            Triple(200, techGz, "application/gzip")
                        }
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

            assertFalse(manager.hasAnyCachedNewsPack())
            assertFalse(manager.hasSyncedNewsToday("2026-12-19"))

            // First prewarm downloads both news packs and records today's sync date
            assertTrue(manager.prewarmAllNewsPacksFileOnly(todayDateKey = "2026-12-19", maxConcurrency = 2))
            assertEquals(2, packDownloads.get())
            assertTrue(manager.hasAnyCachedNewsPack())
            assertTrue(manager.hasSyncedNewsToday("2026-12-19"))
            assertFalse(manager.hasSyncedNewsToday("2026-12-20"))

            // Second prewarm with unchanged SHA skips all pack downloads
            assertTrue(manager.prewarmAllNewsPacksFileOnly(todayDateKey = "2026-12-19", maxConcurrency = 2))
            assertEquals(2, packDownloads.get())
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
