package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.local.CdnStateStore
import com.example.data.remote.WordMeaningState
import com.example.data.remote.cdn.CdnPackManager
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
