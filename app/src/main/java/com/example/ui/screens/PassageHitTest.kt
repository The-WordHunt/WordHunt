package com.example.ui.screens

import androidx.compose.ui.text.TextLayoutResult
import kotlin.math.abs
import kotlin.math.hypot

internal data class TokenCharSpan(
    val tokenId: String,
    val start: Int,
    val end: Int
)

internal data class WordHitBox(
    val tokenId: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

internal fun buildWordHitBoxes(
    layout: TextLayoutResult,
    tokenSpans: List<TokenCharSpan>
): List<WordHitBox> {
    val textLength = layout.layoutInput.text.length
    if (textLength == 0 || tokenSpans.isEmpty()) return emptyList()

    val boxes = ArrayList<WordHitBox>(tokenSpans.size)
    for (span in tokenSpans) {
        val safeStart = span.start.coerceIn(0, textLength)
        val safeEnd = span.end.coerceIn(safeStart, textLength)
        if (safeStart >= safeEnd) continue

        var currentLine = -1
        var minLeft = Float.POSITIVE_INFINITY
        var minTop = Float.POSITIVE_INFINITY
        var maxRight = Float.NEGATIVE_INFINITY
        var maxBottom = Float.NEGATIVE_INFINITY
        var hasLineBox = false

        for (charIdx in safeStart until safeEnd) {
            val line = layout.getLineForOffset(charIdx)
            val charBox = layout.getBoundingBox(charIdx)
            if (charBox.right <= charBox.left && charBox.bottom <= charBox.top) continue

            if (hasLineBox && line != currentLine) {
                boxes.add(
                    WordHitBox(
                        tokenId = span.tokenId,
                        left = minLeft,
                        top = minTop,
                        right = maxRight,
                        bottom = maxBottom
                    )
                )
                minLeft = Float.POSITIVE_INFINITY
                minTop = Float.POSITIVE_INFINITY
                maxRight = Float.NEGATIVE_INFINITY
                maxBottom = Float.NEGATIVE_INFINITY
            }

            currentLine = line
            minLeft = minOf(minLeft, charBox.left)
            minTop = minOf(minTop, charBox.top)
            maxRight = maxOf(maxRight, charBox.right)
            maxBottom = maxOf(maxBottom, charBox.bottom)
            hasLineBox = true
        }

        if (hasLineBox) {
            boxes.add(
                WordHitBox(
                    tokenId = span.tokenId,
                    left = minLeft,
                    top = minTop,
                    right = maxRight,
                    bottom = maxBottom
                )
            )
        }
    }
    return boxes
}

internal fun resolveTappedTokenId(
    tapX: Float,
    tapY: Float,
    hitBoxes: List<WordHitBox>,
    maxTolerancePx: Float
): String? {
    if (hitBoxes.isEmpty()) return null

    // 1. Direct containment inside a word's exact glyph/line box wins unconditionally.
    var directMatchId: String? = null
    var bestDirectCenterDist = Float.POSITIVE_INFINITY
    for (box in hitBoxes) {
        if (tapX >= box.left && tapX <= box.right && tapY >= box.top && tapY <= box.bottom) {
            val centerX = (box.left + box.right) * 0.5f
            val centerDist = abs(tapX - centerX)
            if (centerDist < bestDirectCenterDist) {
                bestDirectCenterDist = centerDist
                directMatchId = box.tokenId
            }
        }
    }
    if (directMatchId != null) return directMatchId

    // 2. Near-miss fallback (handles trailing punctuation, narrow words, and thin inter-word edges).
    var bestTokenId: String? = null
    var bestDistance = maxTolerancePx
    var bestCenterDist = Float.POSITIVE_INFINITY

    for (box in hitBoxes) {
        val dx = when {
            tapX < box.left -> box.left - tapX
            tapX > box.right -> tapX - box.right
            else -> 0f
        }
        val dy = when {
            tapY < box.top -> box.top - tapY
            tapY > box.bottom -> tapY - box.bottom
            else -> 0f
        }
        if (dx > maxTolerancePx || dy > maxTolerancePx) continue

        val dist = hypot(dx, dy)
        if (dist > maxTolerancePx) continue

        val centerDist = abs(tapX - (box.left + box.right) * 0.5f)
        if (dist < bestDistance - 0.5f || (abs(dist - bestDistance) <= 0.5f && centerDist < bestCenterDist)) {
            bestDistance = dist
            bestCenterDist = centerDist
            bestTokenId = box.tokenId
        }
    }
    return bestTokenId
}
