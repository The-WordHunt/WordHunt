package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.local.CdnStateStore
import com.example.data.remote.cdn.CdnPackManager
import com.example.domain.engine.InsufficientPassageWordsException
import com.example.domain.engine.MultiplayerPassageBuilder
import com.example.domain.engine.MultiplayerPassageSpec
import com.example.domain.engine.MultiplayerSourceType
import com.example.domain.engine.PassageHashMismatchException
import com.example.domain.engine.PassageSegmentInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
import java.util.zip.GZIPOutputStream

class MultiplayerPassageBuilderTest {

    private fun makeRichParagraph(tag: String, approxWords: Int): String {
        val vocab = listOf(
            "The", "observatory", "recorded", "luminous", "nebulae", "across", "distant",
            "constellations", "while", "engineers", "calibrated", "spectroscopic", "mirrors",
            "beneath", "crystalline", "mountain", "skies", "near", "granite", "ridges.",
            "Cartographers", "compared", "archival", "atlases", "against", "satellite",
            "telemetry", "revealing", "coastal", "estuaries", "shifting", "gradually",
            "throughout", "turbulent", "maritime", "seasons", "along", "harbors.",
            "Botanists", "cataloged", "alpine", "mosses", "thriving", "beside", "glacial",
            "melts", "producing", "resilient", "spores", "capable", "of", "enduring",
            "bitter", "winter", "blizzards", "without", "losing", "cellular", "vitality."
        )
        val sb = StringBuilder(approxWords * 8)
        sb.append("Dispatch ").append(tag).append(" opens with careful field observations. ")
        var words = 8
        var i = 0
        while (words < approxWords) {
            val w = vocab[i % vocab.size]
            sb.append(w)
            if ((i + 1) % 24 == 0 && !w.endsWith('.')) {
                sb.append(".\n\n")
            } else {
                sb.append(' ')
            }
            words++
            i++
        }
        if (!sb.toString().trimEnd().endsWith('.')) {
            sb.append("concluded.")
        }
        return sb.toString().trim()
    }

    private fun makeSegments(count: Int, wordsEach: Int): List<PassageSegmentInput> =
        (1..count).map { idx ->
            PassageSegmentInput(
                id = String.format("seg_%02d", idx),
                title = "Article $idx",
                body = makeRichParagraph("A$idx", wordsEach),
                theme = if (idx % 2 == 0) "ASTRONOMY" else "HISTORY",
                sourceName = "Wikipedia"
            )
        }

    @Test
    fun sameInputsAndSeed_produceIdenticalTextHashAndClues_evenIfInputOrderDiffers() {
        val segmentsA = makeSegments(count = 6, wordsEach = 1_200)
        val segmentsB = segmentsA.reversed()
        val seed = 987654321L

        val idsA = MultiplayerPassageBuilder.selectSegmentIdsForWordCount(segmentsA, 5_000, seed)
        val idsB = MultiplayerPassageBuilder.selectSegmentIdsForWordCount(segmentsB, 5_000, seed)
        assertEquals(idsA, idsB)

        val mapA = segmentsA.associateBy { it.id }
        val mapB = segmentsB.associateBy { it.id }

        val builtA = MultiplayerPassageBuilder.buildFromOrderedSegments(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_astronomy",
            orderedSegments = idsA.map { mapA.getValue(it) },
            targetWordCount = 5_000,
            difficultyLevel = 6,
            displayMode = "MIXED",
            seed = seed
        ).getOrThrow()

        val builtB = MultiplayerPassageBuilder.buildFromOrderedSegments(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_astronomy",
            orderedSegments = idsB.map { mapB.getValue(it) },
            targetWordCount = 5_000,
            difficultyLevel = 6,
            displayMode = "MIXED",
            seed = seed
        ).getOrThrow()

        assertEquals(builtA.document.cleanedBody, builtB.document.cleanedBody)
        assertEquals(builtA.passageHash, builtB.passageHash)
        assertEquals(64, builtA.passageHash.length)
        assertEquals(builtA.wordCount, builtB.wordCount)
        assertEquals(builtA.spec.sharedClues, builtB.spec.sharedClues)
        assertTrue(builtA.spec.sharedClues.isNotEmpty())
        assertTrue(builtA.wordCount in 4_500..5_000)
    }

    @Test
    fun thirtyThousandWordPassage_buildsIdenticallyWithMatchingHashAndClues() {
        val segments = makeSegments(count = 18, wordsEach = 2_000) // ~36,000 raw words
        val seed = 42424242L
        val selectedIds = MultiplayerPassageBuilder.selectSegmentIdsForWordCount(
            segments = segments,
            targetWordCount = 30_000,
            seed = seed
        )
        assertTrue(selectedIds.size in 14..18)

        val byId = segments.associateBy { it.id }
        val ordered = selectedIds.map { byId.getValue(it) }

        val hostBuild = MultiplayerPassageBuilder.buildFromOrderedSegments(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_history",
            orderedSegments = ordered,
            targetWordCount = 30_000,
            difficultyLevel = 8,
            displayMode = "MIXED",
            seed = seed,
            requireFullWordCount = false
        ).getOrThrow()

        val guestBuild = MultiplayerPassageBuilder.buildFromOrderedSegments(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_history",
            orderedSegments = ordered,
            targetWordCount = 30_000,
            difficultyLevel = 8,
            displayMode = "MIXED",
            seed = seed,
            expectedPassageHash = hostBuild.passageHash,
            sharedCluesOverride = hostBuild.spec.sharedClues,
            requireFullWordCount = false
        ).getOrThrow()

        assertEquals(hostBuild.passageHash, guestBuild.passageHash)
        assertEquals(hostBuild.document.cleanedBody, guestBuild.document.cleanedBody)
        assertEquals(hostBuild.wordCount, guestBuild.wordCount)
        assertTrue("Expected near 30k words, got ${hostBuild.wordCount}", hostBuild.wordCount in 29_500..30_000)
        assertEquals(
            hostBuild.session.targetWords.map { it.id to it.clueDisplay },
            guestBuild.session.targetWords.map { it.id to it.clueDisplay }
        )
    }

    @Test
    fun hashVerification_normalizesLineEndings_andRejectsMismatch() {
        val textLf = "Alpha beta gamma.\n\nDelta epsilon zeta."
        val textCrLf = "Alpha beta gamma.\r\n\r\nDelta epsilon zeta.  "
        assertEquals(
            MultiplayerPassageBuilder.computeSha256Hex(textLf),
            MultiplayerPassageBuilder.computeSha256Hex(textCrLf)
        )

        val segments = makeSegments(count = 2, wordsEach = 1_500)
        val result = MultiplayerPassageBuilder.buildFromOrderedSegments(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_test",
            orderedSegments = segments,
            targetWordCount = 2_000,
            difficultyLevel = 4,
            seed = 7L,
            expectedPassageHash = "0000000000000000000000000000000000000000000000000000000000000000"
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is PassageHashMismatchException)
    }

    @Test
    fun firestoreMapRoundTrip_preservesAllFieldsAndSharedClues() {
        val segments = makeSegments(count = 3, wordsEach = 1_000)
        val built = MultiplayerPassageBuilder.buildFromOrderedSegments(
            sourceType = MultiplayerSourceType.NEWS_PACK,
            packId = "news_world",
            orderedSegments = segments,
            targetWordCount = 2_000,
            difficultyLevel = 5,
            displayMode = "DEFINITION",
            seed = 12345L
        ).getOrThrow()

        val firestoreMap = built.spec.toFirestoreMap()
        val parsed = MultiplayerPassageSpec.fromFirestoreMap(firestoreMap)
        assertNotNull(parsed)
        assertEquals(built.spec, parsed)
        assertEquals(built.passageHash, parsed?.sha256Hint)
        assertEquals(built.spec.sharedClues.size, parsed?.sharedClues?.size)
    }

    @Test
    fun insufficientWords_returnsClearFailureWhenStrict() {
        val tiny = listOf(
            PassageSegmentInput(id = "tiny", title = "Short", body = makeRichParagraph("T", 200))
        )
        val result = MultiplayerPassageBuilder.buildFromOrderedSegments(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_tiny",
            orderedSegments = tiny,
            targetWordCount = 2_000,
            difficultyLevel = 3,
            seed = 1L,
            requireFullWordCount = true
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is InsufficientPassageWordsException)
    }

    @Test
    fun singleSharedParagraph_supportsTopicAndLv0To10_deterministicClueOrderAndSha256() {
        val segment = PassageSegmentInput(
            id = "topic_para_01",
            title = "Observatory Notes",
            body = makeRichParagraph("P1", 500),
            theme = "ASTRONOMY",
            sourceName = "Wikipedia"
        )
        val builtA = MultiplayerPassageBuilder.buildFromSingleParagraph(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_astronomy",
            segment = segment,
            difficultyLevel = 0,
            displayMode = "MIXED",
            seed = 1337L
        ).getOrThrow()

        val builtB = MultiplayerPassageBuilder.buildFromSingleParagraph(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_astronomy",
            segment = segment,
            difficultyLevel = 0,
            displayMode = "MIXED",
            seed = 1337L,
            expectedPassageHash = builtA.passageHash,
            sharedCluesOverride = builtA.spec.sharedClues
        ).getOrThrow()

        // LV 0 single paragraph stays <= 350w target (not forced up to legacy 2,000w floor)
        assertTrue("Expected single paragraph <= 350w, got ${builtA.wordCount}", builtA.wordCount in 1..350)
        assertEquals(builtA.spec.targetWordCount, 350)
        assertEquals(builtA.passageHash, builtB.passageHash)
        assertEquals(builtA.spec.sharedClues, builtB.spec.sharedClues)
        assertTrue(builtA.spec.sharedClues.isNotEmpty())
        assertEquals(listOf("topic_para_01"), builtA.spec.segmentIds)

        // Firestore map round-trip preserves targetWordCount < 2,000
        val parsed = MultiplayerPassageSpec.fromFirestoreMap(builtA.spec.toFirestoreMap())
        assertNotNull(parsed)
        assertEquals(350, parsed?.targetWordCount)
        assertEquals(builtA.spec.sharedClues.map { it.id }, parsed?.sharedClues?.map { it.id })

        // Mismatched hash fails cleanly
        val badHash = MultiplayerPassageBuilder.buildFromSingleParagraph(
            sourceType = MultiplayerSourceType.TOPIC_PACK,
            packId = "topic_astronomy",
            segment = segment,
            difficultyLevel = 0,
            seed = 1337L,
            expectedPassageHash = "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
        )
        assertTrue(badHash.isFailure)
        assertTrue(badHash.exceptionOrNull() is PassageHashMismatchException)
    }

    @Test
    fun maxSegmentIds_matchesFirestoreRulesLimitOf50() {
        assertEquals(50, MultiplayerPassageBuilder.MAX_SEGMENT_IDS)
        assertEquals(60, MultiplayerPassageBuilder.MAX_SHARED_CLUES)
    }

    @Test
    fun cdnPackManager_hostPrepareAndGuestLoad_verifyExactPackHashAndMissingSegmentError() = runBlocking {
        val tempDir = Files.createTempDirectory("mp_cdn_test").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempDir, "cdn_state.preferences_pb") }
            )
            val store = CdnStateStore(dataStore)

            val body1 = makeRichParagraph("G1", 1_400).replace("\"", "\\\"").replace("\n", "\\n")
            val body2 = makeRichParagraph("G2", 1_400).replace("\"", "\\\"").replace("\n", "\\n")
            val topicJson = """
                {
                  "categoryId": "science",
                  "updatedAtUtc": "2026-12-22T00:00:00Z",
                  "retentionDays": 15,
                  "articles": [
                    {"id": "art_1", "title": "First Dispatch", "theme": "ASTRONOMY", "body": "$body1"},
                    {"id": "art_2", "title": "Second Dispatch", "theme": "BIOLOGY", "body": "$body2"}
                  ]
                }
            """.trimIndent()
            val gzBytes = gzipBytes(topicJson)
            val packSha = sha256Hex(gzBytes)
            val manifestJson = """
                {
                  "schemaVersion": 1,
                  "contentVersion": "2026.12.22.1",
                  "topicPacks": [
                    {
                      "id": "topic_science",
                      "categoryId": "science",
                      "path": "topics/topic_science.json.gz",
                      "sha256": "$packSha",
                      "articleCount": 2
                    }
                  ]
                }
            """.trimIndent()

            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val url = chain.request().url.toString()
                    when {
                        url.endsWith("/manifest.json") -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(manifestJson.toResponseBody("application/json".toMediaType()))
                            .build()
                        url.endsWith("/topics/topic_science.json.gz") -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(gzBytes.toResponseBody("application/gzip".toMediaType()))
                            .build()
                        else -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(404)
                            .message("Not Found")
                            .body("".toResponseBody(null))
                            .build()
                    }
                }
                .build()

            val manager = CdnPackManager(
                context = null,
                client = client,
                cdnStateStore = store,
                baseUrlProvider = { "https://cdn.example.invalid" },
                cacheRootDir = File(tempDir, "cdn_packs")
            )

            val hostBuilt = manager.hostPrepareMultiplayerPassage(
                sourceType = MultiplayerSourceType.TOPIC_PACK,
                packId = "topic_science",
                targetWordCount = 2_000,
                difficultyLevel = 5,
                displayMode = "MIXED",
                seed = 777L
            ).getOrThrow()

            // Guest loads strictly from local cache (allowNetwork = false) using host's spec
            val guestBuilt = manager.loadAndBuildMultiplayerPassage(
                spec = hostBuilt.spec,
                expectedPassageHash = hostBuilt.passageHash,
                allowNetwork = false
            ).getOrThrow()

            assertEquals(hostBuilt.passageHash, guestBuilt.passageHash)
            assertEquals(hostBuilt.document.cleanedBody, guestBuilt.document.cleanedBody)
            assertEquals(hostBuilt.spec.sharedClues, guestBuilt.spec.sharedClues)

            // Missing segment ID fails cleanly with clear error
            val badSpec = hostBuilt.spec.copy(segmentIds = listOf("does_not_exist"))
            val missingResult = manager.loadAndBuildMultiplayerPassage(badSpec, allowNetwork = false)
            assertFalse(missingResult.isSuccess)
            assertTrue(missingResult.exceptionOrNull()?.message?.contains("missing", ignoreCase = true) == true)
        } finally {
            scope.cancel()
            tempDir.deleteRecursively()
        }
    }

    private fun gzipBytes(raw: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(raw.toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
