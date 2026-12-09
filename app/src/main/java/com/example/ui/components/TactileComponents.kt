package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.InkDark
import com.example.ui.theme.SoftTileSurface
import com.example.ui.theme.TealAccent
import com.example.ui.theme.WarmGoldAccent

/**
 * Matches the HTML `.head` + `.head::after` arch:
 * Crimson header background with a smooth white/off-white upward-arching curve at the bottom.
 */
@Composable
fun CurvedCrimsonHeader(
    modifier: Modifier = Modifier,
    archHeight: Dp = 30.dp,
    headerColor: Color = MaterialTheme.colorScheme.primary,
    sheetColor: Color = MaterialTheme.colorScheme.background,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val w = size.width
                val h = size.height
                val archPx = archHeight.toPx()

                // Fill crimson header rectangle
                drawRect(color = headerColor)

                // Draw upward-rising sheet arch at the bottom (matching CSS border-radius: 50% 50% 0 0)
                val archPath = Path().apply {
                    moveTo(-w * 0.1f, h + 2f)
                    lineTo(-w * 0.1f, h)
                    quadraticTo(w * 0.5f, h - archPx * 1.9f, w * 1.1f, h)
                    lineTo(w * 1.1f, h + 2f)
                    close()
                }
                drawPath(path = archPath, color = sheetColor)
            }
            .padding(bottom = archHeight + 6.dp)
    ) {
        content()
    }
}

/**
 * Matches `.big` from the HTML:
 * 84x84 chunky rounded squircle with 3dp ink border and crisp solid offset bottom lip.
 */
@Composable
fun ChunkyCenterButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 84.dp,
    cornerRadius: Dp = 30.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val alpha = if (enabled) 1f else 0.45f
    Box(
        modifier = modifier
            .size(size)
            .padding(bottom = 5.dp)
    ) {
        // Bottom offset ink lip
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 5.dp)
                .clip(RoundedCornerShape(cornerRadius))
                .background(InkDark.copy(alpha = alpha))
        )
        Surface(
            shape = RoundedCornerShape(cornerRadius),
            color = Color.White,
            contentColor = InkDark.copy(alpha = alpha),
            border = BorderStroke(2.8.dp, InkDark.copy(alpha = alpha)),
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(cornerRadius))
                .clickable(enabled = enabled, onClick = onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                content()
            }
        }
    }
}

/**
 * Matches `.sq` from the HTML:
 * 52x52 rounded-18dp soft side dock button (crimson active state or soft off-white inactive state).
 */
@Composable
fun SoftSideDockButton(
    onClick: () -> Unit,
    isActive: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val bg = if (isActive) MaterialTheme.colorScheme.primary else SoftTileSurface
    val fg = if (isActive) Color.White else InkDark

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        color = bg,
        contentColor = fg,
        modifier = modifier.size(52.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/**
 * Matches `.back` from the HTML: 44x44 rounded-14dp button with 2dp ink border.
 */
@Composable
fun HeaderBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.22f),
        contentColor = Color.White,
        border = BorderStroke(1.8.dp, Color.White.copy(alpha = 0.85f)),
        modifier = modifier.size(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/**
 * Matches `.tm` from the HTML: outlined pill timer badge sitting on the curved arch seam.
 */
@Composable
fun ArcTimerBadge(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White,
        border = BorderStroke(2.dp, InkDark),
        modifier = modifier
    ) {
        Text(
            text = text,
            fontFamily = FredokaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = InkDark,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
        )
    }
}

private data class TileSpec(
    val ch: String,
    val bg: Color,
    val fg: Color,
    val rot: Float,
    val yOffset: Dp
)

/**
 * Matches `.logo` from the HTML: single row of playful tilted rounded letter tiles.
 */
@Composable
fun WordHuntTileLogo(modifier: Modifier = Modifier) {
    val tiles = listOf(
        TileSpec("W", Color.White, InkDark, -6f, 0.dp),
        TileSpec("O", TealAccent, InkDark, 3f, 2.dp),
        TileSpec("R", Color.White, InkDark, -3f, 0.dp),
        TileSpec("D", CoralAccent, Color.White, 5f, (-2).dp),
        TileSpec("H", Color.White, InkDark, -4f, 1.dp),
        TileSpec("U", WarmGoldAccent, InkDark, 4f, (-1).dp),
        TileSpec("N", TealAccent, InkDark, -3f, 2.dp),
        TileSpec("T", Color.White, InkDark, 5f, 0.dp)
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tiles.forEach { spec ->
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = spec.bg,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .size(width = 34.dp, height = 38.dp)
                    .offset(y = spec.yOffset)
                    .rotate(spec.rot)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = spec.ch,
                        fontFamily = FredokaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = spec.fg
                    )
                }
            }
        }
    }
}
