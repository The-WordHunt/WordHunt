package com.example.domain.engine

import com.example.domain.model.LevelSpec

/**
 * Compact pure-JVM codec for storing up to 10,000 campaign levels, stars, and attempts
 * cleanly inside a single Firestore user document (well under the 1 MiB / rule size limits).
 */
object LevelBitsetCodec {
    private const val BASE64_CHARS =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private val BASE64_DECODE = IntArray(128) { -1 }.apply {
        for (i in BASE64_CHARS.indices) {
            this[BASE64_CHARS[i].code] = i
        }
    }

    /**
     * Encodes a set of 1-based level numbers (1..[maxLevel]) into a trimmed Base64 bitset.
     * For 10,000 levels, maximum encoded size is ~1,668 characters.
     */
    fun encodeLevelSet(
        levels: Set<Int>,
        maxLevel: Int = LevelSpec.MAX_CAMPAIGN_LEVEL
    ): String {
        if (levels.isEmpty()) return ""
        val maxPresent = levels.asSequence()
            .filter { it in 1..maxLevel }
            .maxOrNull() ?: return ""
        val byteCount = ((maxPresent - 1) / 8) + 1
        val bytes = ByteArray(byteCount)
        levels.forEach { lvl ->
            if (lvl in 1..maxPresent) {
                val bitIndex = lvl - 1
                bytes[bitIndex / 8] = (bytes[bitIndex / 8].toInt() or (1 shl (bitIndex % 8))).toByte()
            }
        }
        return encodeBase64(bytes)
    }

    fun decodeLevelSet(
        encoded: String?,
        maxLevel: Int = LevelSpec.MAX_CAMPAIGN_LEVEL
    ): Set<Int> {
        if (encoded.isNullOrBlank()) return emptySet()
        val bytes = decodeBase64(encoded) ?: return emptySet()
        val result = HashSet<Int>()
        for (byteIndex in bytes.indices) {
            val value = bytes[byteIndex].toInt() and 0xFF
            if (value == 0) continue
            for (bit in 0..7) {
                if ((value and (1 shl bit)) != 0) {
                    val level = byteIndex * 8 + bit + 1
                    if (level <= maxLevel) {
                        result.add(level)
                    }
                }
            }
        }
        return result
    }

    /**
     * Packs per-level best star ratings (0..5) at 4 bits (1 nibble) per level into Base64.
     * For all 10,000 levels, maximum encoded size is ~6,668 chars (limit in rules: 20,000).
     */
    fun encodeLevelStars(
        stars: Map<Int, Int>,
        maxLevel: Int = LevelSpec.MAX_CAMPAIGN_LEVEL
    ): String {
        if (stars.isEmpty()) return ""
        val maxPresent = stars.entries.asSequence()
            .filter { it.key in 1..maxLevel && it.value > 0 }
            .maxOfOrNull { it.key } ?: return ""
        val byteCount = ((maxPresent - 1) / 2) + 1
        val bytes = ByteArray(byteCount)
        stars.forEach { (level, rawStars) ->
            if (level in 1..maxPresent && rawStars > 0) {
                val clamped = rawStars.coerceIn(0, LevelStarRating.MAX_STARS)
                val idx = level - 1
                val byteIdx = idx / 2
                val current = bytes[byteIdx].toInt() and 0xFF
                bytes[byteIdx] = if (idx % 2 == 0) {
                    (current or clamped).toByte()
                } else {
                    (current or (clamped shl 4)).toByte()
                }
            }
        }
        return encodeBase64(bytes)
    }

    fun decodeLevelStars(
        encoded: String?,
        maxLevel: Int = LevelSpec.MAX_CAMPAIGN_LEVEL
    ): Map<Int, Int> {
        if (encoded.isNullOrBlank()) return emptyMap()
        val bytes = decodeBase64(encoded) ?: return emptyMap()
        val result = HashMap<Int, Int>()
        for (byteIndex in bytes.indices) {
            val value = bytes[byteIndex].toInt() and 0xFF
            if (value == 0) continue
            val low = value and 0x0F
            val high = (value ushr 4) and 0x0F
            val levelLow = byteIndex * 2 + 1
            val levelHigh = byteIndex * 2 + 2
            if (low in 1..LevelStarRating.MAX_STARS && levelLow <= maxLevel) {
                result[levelLow] = low
            }
            if (high in 1..LevelStarRating.MAX_STARS && levelHigh <= maxLevel) {
                result[levelHigh] = high
            }
        }
        return result
    }

    /**
     * Packs per-level 5★+ mastery sub-tiers (0..4) at 4 bits (1 nibble) per level into Base64.
     * Kept ready for compact Firestore sync alongside [encodeLevelStars].
     */
    fun encodeLevelMasteryTiers(
        tiers: Map<Int, LevelMasteryTier>,
        maxLevel: Int = LevelSpec.MAX_CAMPAIGN_LEVEL
    ): String {
        if (tiers.isEmpty()) return ""
        val maxPresent = tiers.entries.asSequence()
            .filter { it.key in 1..maxLevel && it.value.level > 0 }
            .maxOfOrNull { it.key } ?: return ""
        val byteCount = ((maxPresent - 1) / 2) + 1
        val bytes = ByteArray(byteCount)
        tiers.forEach { (level, tier) ->
            if (level in 1..maxPresent && tier.level > 0) {
                val clamped = tier.level.coerceIn(0, LevelMasteryTier.PERFECT.level)
                val idx = level - 1
                val byteIdx = idx / 2
                val current = bytes[byteIdx].toInt() and 0xFF
                bytes[byteIdx] = if (idx % 2 == 0) {
                    (current or clamped).toByte()
                } else {
                    (current or (clamped shl 4)).toByte()
                }
            }
        }
        return encodeBase64(bytes)
    }

    fun decodeLevelMasteryTiers(
        encoded: String?,
        maxLevel: Int = LevelSpec.MAX_CAMPAIGN_LEVEL
    ): Map<Int, LevelMasteryTier> {
        if (encoded.isNullOrBlank()) return emptyMap()
        val bytes = decodeBase64(encoded) ?: return emptyMap()
        val result = HashMap<Int, LevelMasteryTier>()
        for (byteIndex in bytes.indices) {
            val value = bytes[byteIndex].toInt() and 0xFF
            if (value == 0) continue
            val low = value and 0x0F
            val high = (value ushr 4) and 0x0F
            val levelLow = byteIndex * 2 + 1
            val levelHigh = byteIndex * 2 + 2
            if (low in 1..LevelMasteryTier.PERFECT.level && levelLow <= maxLevel) {
                result[levelLow] = LevelMasteryTier.fromStored(low)
            }
            if (high in 1..LevelMasteryTier.PERFECT.level && levelHigh <= maxLevel) {
                result[levelHigh] = LevelMasteryTier.fromStored(high)
            }
        }
        return result
    }

    /**
     * Compact JSON encoding of level attempt counts (`{"1":2,"4":1}`).
     * Bounds entries to keep well within Firestore rule's 150,000-char ceiling.
     */
    fun encodeLevelAttempts(
        attempts: Map<Int, Int>,
        maxLevel: Int = LevelSpec.MAX_CAMPAIGN_LEVEL
    ): String {
        val entries = attempts.entries
            .asSequence()
            .filter { it.key in 1..maxLevel && it.value > 0 }
            .sortedBy { it.key }
            .toList()
        if (entries.isEmpty()) return ""
        val sb = StringBuilder(entries.size * 8 + 2)
        sb.append('{')
        var written = 0
        for ((level, count) in entries) {
            val chunk = if (written == 0) "\"$level\":$count" else ",\"$level\":$count"
            if (sb.length + chunk.length + 1 > 140_000) break
            sb.append(chunk)
            written++
        }
        sb.append('}')
        return if (written == 0) "" else sb.toString()
    }

    fun decodeLevelAttempts(
        encoded: String?,
        maxLevel: Int = LevelSpec.MAX_CAMPAIGN_LEVEL
    ): Map<Int, Int> {
        if (encoded.isNullOrBlank()) return emptyMap()
        val result = HashMap<Int, Int>()
        val regex = Regex("\"(\\d+)\"\\s*:\\s*(\\d+)")
        regex.findAll(encoded).forEach { match ->
            val level = match.groupValues[1].toIntOrNull()
            val count = match.groupValues[2].toIntOrNull()
            if (level != null && level in 1..maxLevel && count != null && count > 0) {
                result[level] = count
            }
        }
        return result
    }

    internal fun encodeBase64(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val sb = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val hasB1 = i + 1 < data.size
            val hasB2 = i + 2 < data.size
            val b1 = if (hasB1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) data[i + 2].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(BASE64_CHARS[(triple ushr 18) and 0x3F])
            sb.append(BASE64_CHARS[(triple ushr 12) and 0x3F])
            sb.append(if (hasB1) BASE64_CHARS[(triple ushr 6) and 0x3F] else '=')
            sb.append(if (hasB2) BASE64_CHARS[triple and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }

    internal fun decodeBase64(encoded: String): ByteArray? {
        val cleaned = encoded.trim()
        if (cleaned.isEmpty()) return ByteArray(0)
        if (cleaned.length % 4 != 0) return null
        val padding = when {
            cleaned.endsWith("==") -> 2
            cleaned.endsWith("=") -> 1
            else -> 0
        }
        val outLen = (cleaned.length / 4) * 3 - padding
        if (outLen < 0) return null
        val out = ByteArray(outLen)
        var outPos = 0
        var i = 0
        while (i < cleaned.length) {
            val c0 = decodeChar(cleaned[i]) ?: return null
            val c1 = decodeChar(cleaned[i + 1]) ?: return null
            val ch2 = cleaned[i + 2]
            val ch3 = cleaned[i + 3]
            val c2 = if (ch2 == '=') 0 else (decodeChar(ch2) ?: return null)
            val c3 = if (ch3 == '=') 0 else (decodeChar(ch3) ?: return null)

            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            if (outPos < outLen) out[outPos++] = ((triple ushr 16) and 0xFF).toByte()
            if (outPos < outLen && ch2 != '=') out[outPos++] = ((triple ushr 8) and 0xFF).toByte()
            if (outPos < outLen && ch3 != '=') out[outPos++] = (triple and 0xFF).toByte()
            i += 4
        }
        return out
    }

    private fun decodeChar(ch: Char): Int? {
        val code = ch.code
        if (code >= BASE64_DECODE.size) return null
        val v = BASE64_DECODE[code]
        return if (v >= 0) v else null
    }
}
