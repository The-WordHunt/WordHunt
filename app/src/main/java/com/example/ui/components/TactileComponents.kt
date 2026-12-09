package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.FoundEmeraldContainer
import com.example.ui.theme.HintGoldContainer
import com.example.ui.theme.PlusJakartaFontFamily

/**
 * Curved crimson top canvas matching the playful arc silhouette from the design reference,
 * transitioning smoothly into the warm off-white surface below.
 */
@Composable
fun CurvedCrimsonHeader(
    modifier: Modifier = Modifier,
    curveDepth: Dp = 26.dp,
    headerColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val w = size.width
                val h = size.height
                val curvePx = curveDepth.toPx()
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h - curvePx)
                    quadraticTo(w * 0.5f, h + curvePx * 0.45f, 0f, h - curvePx)
                    close()
                }
                drawPath(path = path, color = headerColor)
            }
            .padding(bottom = curveDepth)
    ) {
        content()
    }
}

/**
 * Tactile outlined squircle button inspired by the double-ring outlined controls in the reference.
 */
@Composable
fun TactileSquircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = EspressoInk,
    borderColor: Color = EspressoInk,
    cornerRadius: Dp = 18.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val alpha = if (enabled) 1f else 0.45f
    Box(
        modifier = modifier
            .padding(end = 3.dp, bottom = 3.dp)
    ) {
        // Subtle tactile double-line offset rim
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 2.5.dp, y = 2.5.dp)
                .clip(RoundedCornerShape(cornerRadius))
                .border(
                    width = 1.5.dp,
                    color = borderColor.copy(alpha = alpha * 0.85f),
                    shape = RoundedCornerShape(cornerRadius)
                )
        )
        Surface(
            shape = RoundedCornerShape(cornerRadius),
            color = containerColor.copy(alpha = alpha),
            contentColor = contentColor.copy(alpha = alpha),
            border = BorderStroke(1.8.dp, borderColor.copy(alpha = alpha)),
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(cornerRadius))
                .clickable(enabled = enabled, onClick = onClick)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                content()
            }
        }
    }
}

/**
 * Floating timer pill straddling the curved crimson-to-off-white seam on the Game screen.
 */
@Composable
fun ArcTimerBadge(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.6.dp, EspressoInk),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Text(
            text = text,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = EspressoInk,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )
    }
}

/**
 * Playful tilted letter tiles spelling WORD HUNT in the curved crimson header.
 */
@Composable
fun WordHuntTileLogo(modifier: Modifier = Modifier) {
    val wordTiles = listOf(
        Triple("W", Color.White, -5f),
        Triple("O", FoundEmeraldContainer, 4f),
        Triple("R", Color.White, -3f),
        Triple("D", HintGoldContainer, 5f)
    )
    val huntTiles = listOf(
        Triple("H", CrimsonContainer, -4f),
        Triple("U", Color.White, 3f),
        Triple("N", HintGoldContainer, -5f),
        Triple("T", Color.White, 4f)
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            wordTiles.forEach { (ch, bg, rot) ->
                LetterTile(letter = ch, background = bg, rotation = rot)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            huntTiles.forEach { (ch, bg, rot) ->
                LetterTile(letter = ch, background = bg, rotation = rot)
            }
        }
    }
}

@Composable
private fun LetterTile(
    letter: String,
    background: Color,
    rotation: Float
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = background,
        border = BorderStroke(1.5.dp, EspressoInk),
        shadowElevation = 2.dp,
        modifier = Modifier
            .size(36.dp)
            .rotate(rotation)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = letter,
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
                color = EspressoInk
            )
        }
    }
}
