package com.example.ui.screens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextLayoutResult
import kotlin.math.abs
import kotlin.math.hypot

@Immutable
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
    maxTolerancePx: Float,
    verticalTolerancePx: Float = maxTolerancePx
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
        if (dx > maxTolerancePx || dy > verticalTolerancePx) continue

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

/**
 * Zero-allocation O(log N) word hit-testing executed strictly on tap / long-press.
 * Avoids precomputing per-character bounding boxes during LazyColumn scrolling.
 */
internal fun resolveTappedTokenIdFromLayout(
    layout: TextLayoutResult,
    tapX: Float,
    tapY: Float,
    tokenSpans: List<TokenCharSpan>,
    maxTolerancePx: Float,
    verticalTolerancePx: Float = maxTolerancePx
): String? {
    if (tokenSpans.isEmpty()) return null
    val textLength = layout.layoutInput.text.length
    if (textLength == 0) return null

    val layoutHeight = layout.size.height.toFloat()
    if (layoutHeight <= 0f) return null
    if (tapY < -verticalTolerancePx || tapY > layoutHeight + verticalTolerancePx) return null

    val clampedY = tapY.coerceIn(0f, (layoutHeight - 1f).coerceAtLeast(0f))
    val line = layout.getLineForVerticalPosition(clampedY)
    val lineTop = layout.getLineTop(line)
    val lineBottom = layout.getLineBottom(line)
    if (tapY < lineTop - verticalTolerancePx || tapY > lineBottom + verticalTolerancePx) return null

    val lineLeft = layout.getLineLeft(line)
    val lineRight = layout.getLineRight(line)
    if (tapX < lineLeft - maxTolerancePx || tapX > lineRight + maxTolerancePx) return null

    val clampedX = tapX.coerceIn(lineLeft, lineRight.coerceAtLeast(lineLeft))
    val offset = layout.getOffsetForPosition(androidx.compose.ui.geometry.Offset(clampedX, clampedY))
        .coerceIn(0, textLength)

    // Binary search for the rightmost span with start <= offset
    var low = 0
    var high = tokenSpans.lastIndex
    var candidateIdx = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (tokenSpans[mid].start <= offset) {
            candidateIdx = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }

    // Evaluate at most 3 adjacent spans (candidate, candidate - 1, candidate + 1)
    val indicesToCheck = listOfNotNull(
        candidateIdx.takeIf { it >= 0 },
        (candidateIdx - 1).takeIf { it >= 0 },
        (candidateIdx + 1).takeIf { candidateIdx + 1 in tokenSpans.indices }
    )

    var bestId: String? = null
    var bestDist = maxTolerancePx
    var bestCenterDist = Float.POSITIVE_INFINITY

    for (idx in indicesToCheck) {
        val span = tokenSpans[idx]
        val safeStart = span.start.coerceIn(0, textLength)
        val safeEnd = span.end.coerceIn(safeStart, textLength)
        if (safeStart >= safeEnd) continue

        var minLeft = Float.POSITIVE_INFINITY
        var minTop = Float.POSITIVE_INFINITY
        var maxRight = Float.NEGATIVE_INFINITY
        var maxBottom = Float.NEGATIVE_INFINITY
        var foundOnLine = false

        for (charIdx in safeStart until safeEnd) {
            if (layout.getLineForOffset(charIdx) != line) continue
            val box = layout.getBoundingBox(charIdx)
            if (box.right <= box.left && box.bottom <= box.top) continue
            minLeft = minOf(minLeft, box.left)
            minTop = minOf(minTop, box.top)
            maxRight = maxOf(maxRight, box.right)
            maxBottom = maxOf(maxBottom, box.bottom)
            foundOnLine = true
        }

        if (!foundOnLine) continue

        val dx = when {
            tapX < minLeft -> minLeft - tapX
            tapX > maxRight -> tapX - maxRight
            else -> 0f
        }
        val dy = when {
            tapY < minTop -> minTop - tapY
            tapY > maxBottom -> tapY - maxBottom
            else -> 0f
        }
        if (dx == 0f && dy == 0f) {
            return span.tokenId
        }
        if (dx > maxTolerancePx || dy > verticalTolerancePx) continue

        val dist = hypot(dx, dy)
        if (dist > maxTolerancePx) continue

        val centerDist = abs(tapX - (minLeft + maxRight) * 0.5f)
        if (dist < bestDist - 0.5f || (abs(dist - bestDist) <= 0.5f && centerDist < bestCenterDist)) {
            bestDist = dist
            bestCenterDist = centerDist
            bestId = span.tokenId
        }
    }

    return bestId
}

/**
 * Zero-allocation O(log N) word hit-testing against Android framework StaticLayout / Layout.
 */
internal fun resolveTappedTokenIdFromStaticLayout(
    layout: android.text.Layout,
    tapX: Float,
    tapY: Float,
    tokenSpans: List<TokenCharSpan>,
    maxTolerancePx: Float,
    verticalTolerancePx: Float = maxTolerancePx
): String? {
    if (tokenSpans.isEmpty() || layout.lineCount == 0) return null
    val textLength = layout.text.length
    if (textLength == 0) return null

    val layoutHeight = layout.height.toFloat()
    if (layoutHeight <= 0f) return null
    if (tapY < -verticalTolerancePx || tapY > layoutHeight + verticalTolerancePx) return null

    val clampedY = tapY.coerceIn(0f, (layoutHeight - 1f).coerceAtLeast(0f))
    val primaryLine = layout.getLineForVertical(clampedY.toInt()).coerceIn(0, layout.lineCount - 1)
    var line = primaryLine
    var bestInkDist = Float.POSITIVE_INFINITY
    for (candidateLine in maxOf(0, primaryLine - 1)..minOf(layout.lineCount - 1, primaryLine + 1)) {
        val base = layout.getLineBaseline(candidateLine).toFloat()
        val inkTop = base + layout.getLineAscent(candidateLine)
        val inkBottom = base + layout.getLineDescent(candidateLine)
        val dy = when {
            tapY < inkTop -> inkTop - tapY
            tapY > inkBottom -> tapY - inkBottom
            else -> 0f
        }
        if (dy < bestInkDist) {
            bestInkDist = dy
            line = candidateLine
        }
    }

    val lineBase = layout.getLineBaseline(line).toFloat()
    val lineTop = lineBase + layout.getLineAscent(line)
    val lineBottom = lineBase + layout.getLineDescent(line)
    if (tapY < lineTop - verticalTolerancePx || tapY > lineBottom + verticalTolerancePx) return null

    val lineLeft = layout.getLineLeft(line)
    val lineRight = layout.getLineRight(line)
    if (tapX < lineLeft - maxTolerancePx || tapX > lineRight + maxTolerancePx) return null

    val clampedX = tapX.coerceIn(lineLeft, lineRight.coerceAtLeast(lineLeft))
    val offset = layout.getOffsetForHorizontal(line, clampedX).coerceIn(0, textLength)

    var low = 0
    var high = tokenSpans.lastIndex
    var candidateIdx = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (tokenSpans[mid].start <= offset) {
            candidateIdx = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }

    val indicesToCheck = listOfNotNull(
        candidateIdx.takeIf { it >= 0 },
        (candidateIdx - 1).takeIf { it >= 0 },
        (candidateIdx + 1).takeIf { candidateIdx + 1 in tokenSpans.indices }
    )

    val lineStart = layout.getLineStart(line)
    val lineEnd = layout.getLineEnd(line)

    var bestId: String? = null
    var bestDist = maxTolerancePx
    var bestCenterDist = Float.POSITIVE_INFINITY

    for (idx in indicesToCheck) {
        val span = tokenSpans[idx]
        val safeStart = span.start.coerceIn(0, textLength)
        val safeEnd = span.end.coerceIn(safeStart, textLength)
        if (safeStart >= safeEnd) continue

        val spanOnLineStart = maxOf(safeStart, lineStart)
        val spanOnLineEnd = minOf(safeEnd, lineEnd)
        if (spanOnLineStart >= spanOnLineEnd) continue

        val x0 = layout.getPrimaryHorizontal(spanOnLineStart)
        val x1 = if (spanOnLineEnd < lineEnd) {
            layout.getPrimaryHorizontal(spanOnLineEnd)
        } else {
            lineRight
        }
        val minLeft = minOf(x0, x1)
        val maxRight = maxOf(x0, x1)

        val dx = when {
            tapX < minLeft -> minLeft - tapX
            tapX > maxRight -> tapX - maxRight
            else -> 0f
        }
        val dy = when {
            tapY < lineTop -> lineTop - tapY
            tapY > lineBottom -> tapY - lineBottom
            else -> 0f
        }
        if (dx == 0f && dy == 0f) {
            return span.tokenId
        }
        if (dx > maxTolerancePx || dy > verticalTolerancePx) continue

        val dist = hypot(dx, dy)
        if (dist > maxTolerancePx) continue

        val centerDist = abs(tapX - (minLeft + maxRight) * 0.5f)
        if (dist < bestDist - 0.5f || (abs(dist - bestDist) <= 0.5f && centerDist < bestCenterDist)) {
            bestDist = dist
            bestCenterDist = centerDist
            bestId = span.tokenId
        }
    }

    return bestId
}

