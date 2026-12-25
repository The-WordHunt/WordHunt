package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

@Immutable
data class ClayPalette(
    val isDark: Boolean,
    val ink: Color,
    val mutedInk: Color,
    val subtleInk: Color,
    val canvas: Color,
    val white: Color,
    val cardBottom: Color,
    val softTray: Color,
    val surfaceHigh: Color,
    val border: Color,
    val whiteLip: Color,
    val outlineSubtle: Color,
    val readingPaperWarm: Color,
    val readingPaperEdge: Color,
    val readingCharcoalInk: Color,
    val blueContainer: Color,
    val onBlueContainer: Color,
    val redContainer: Color,
    val onRedContainer: Color,
    val yellowContainer: Color,
    val onYellowContainer: Color,
    val greenContainer: Color,
    val onGreenContainer: Color,
    val defaultShadowTint: Color,
    val cardBorder: Color,
    val highlightAlphaScale: Float,
    val yellowTileBottom: Color,
    val yellowTileLip: Color,
    val blueTileBottom: Color,
    val blueTileLip: Color,
    val greenTileBottom: Color,
    val greenTileLip: Color,
    val coinPillTop: Color,
    val diamondPillTop: Color,
    val dialCardSurface: Color,
    val dialPointerBody: Color
)

val LightClayPalette = ClayPalette(
    isDark = false,
    ink = Color(0xFF1E293B),
    mutedInk = Color(0xFF5A677D),
    subtleInk = Color(0xFF8C97AB),
    canvas = Color(0xFFF3F7FF),
    white = Color(0xFFFFFFFF),
    cardBottom = Color(0xFFF6F9FF),
    softTray = Color(0xFFE8EFFC),
    surfaceHigh = Color(0xFFDCE6F9),
    border = Color(0xFFD2DDF3),
    whiteLip = Color(0xFFC5D3EC),
    outlineSubtle = Color(0xFFE3EBF8),
    readingPaperWarm = Color(0xFFFFFDF8),
    readingPaperEdge = Color(0xFFE6DFD1),
    readingCharcoalInk = Color(0xFF111827),
    blueContainer = Color(0xFFE6F0FE),
    onBlueContainer = Color(0xFF174EA6),
    redContainer = Color(0xFFFCE8E6),
    onRedContainer = Color(0xFFA50E0E),
    yellowContainer = Color(0xFFFEF7E0),
    onYellowContainer = Color(0xFF7A4B00),
    greenContainer = Color(0xFFE6F4EA),
    onGreenContainer = Color(0xFF0D652D),
    defaultShadowTint = Color(0xFF91C0FF),
    cardBorder = Color(0xEBFFFFFF),
    highlightAlphaScale = 1.0f,
    yellowTileBottom = Color(0xFFFFF0C2),
    yellowTileLip = Color(0xFFEBD07A),
    blueTileBottom = Color(0xFFD5E5FE),
    blueTileLip = Color(0xFFA7C5F5),
    greenTileBottom = Color(0xFFD2EEDB),
    greenTileLip = Color(0xFFA4D8B4),
    coinPillTop = Color(0xFFFFFBF0),
    diamondPillTop = Color(0xFFF0F6FF),
    dialCardSurface = Color(0xFFFFFDF9),
    dialPointerBody = Color(0xFF4A342A)
)

val DarkClayPalette = ClayPalette(
    isDark = true,
    ink = Color(0xFFF1F5FF),
    mutedInk = Color(0xFFA6B4CC),
    subtleInk = Color(0xFF7B8CA8),
    canvas = Color(0xFF0E1420),
    white = Color(0xFF1A2333),
    cardBottom = Color(0xFF151D2B),
    softTray = Color(0xFF202B3E),
    surfaceHigh = Color(0xFF28354C),
    border = Color(0xFF2F3E58),
    whiteLip = Color(0xFF090D16),
    outlineSubtle = Color(0xFF253249),
    readingPaperWarm = Color(0xFF161E2D),
    readingPaperEdge = Color(0xFF2A364C),
    readingCharcoalInk = Color(0xFFEAEFF8),
    blueContainer = Color(0xFF172D52),
    onBlueContainer = Color(0xFF8AB8FF),
    redContainer = Color(0xFF3E1C21),
    onRedContainer = Color(0xFFFF968E),
    yellowContainer = Color(0xFF382D14),
    onYellowContainer = Color(0xFFFFD866),
    greenContainer = Color(0xFF153425),
    onGreenContainer = Color(0xFF78E096),
    defaultShadowTint = Color(0xFF04070D),
    cardBorder = Color(0xFF324360),
    highlightAlphaScale = 0.16f,
    yellowTileBottom = Color(0xFF2C230F),
    yellowTileLip = Color(0xFF5D4614),
    blueTileBottom = Color(0xFF122340),
    blueTileLip = Color(0xFF1F4278),
    greenTileBottom = Color(0xFF10281C),
    greenTileLip = Color(0xFF1A5233),
    coinPillTop = Color(0xFF423415),
    diamondPillTop = Color(0xFF1E3762),
    dialCardSurface = Color(0xFF1A2333),
    dialPointerBody = Color(0xFFEAEFF8)
)

var activeClayPalette: ClayPalette by mutableStateOf(LightClayPalette)
    private set

fun updateClayPalette(isDark: Boolean) {
    val target = if (isDark) DarkClayPalette else LightClayPalette
    if (activeClayPalette !== target) {
        activeClayPalette = target
    }
}

// Dynamic Claymorphism Ink Tokens
val ClayInk: Color get() = activeClayPalette.ink
val ClayMutedInk: Color get() = activeClayPalette.mutedInk
val ClaySubtleInk: Color get() = activeClayPalette.subtleInk

// Dynamic Clay Surfaces
val ClayCanvas: Color get() = activeClayPalette.canvas
val ClayWhite: Color get() = activeClayPalette.white
val ClayCardBottom: Color get() = activeClayPalette.cardBottom
val ClaySoftTray: Color get() = activeClayPalette.softTray
val ClaySurfaceHigh: Color get() = activeClayPalette.surfaceHigh
val ClayBorder: Color get() = activeClayPalette.border
val ClayWhiteLip: Color get() = activeClayPalette.whiteLip
val ClayDefaultShadowTint: Color get() = activeClayPalette.defaultShadowTint
val ClayCardBorder: Color get() = activeClayPalette.cardBorder

// Dynamic Reading Sheet Surface & Ink
val ReadingPaperWarm: Color get() = activeClayPalette.readingPaperWarm
val ReadingPaperEdge: Color get() = activeClayPalette.readingPaperEdge
val ReadingCharcoalInk: Color get() = activeClayPalette.readingCharcoalInk

// Google Blue Clay
val ClayBlue = Color(0xFF4285F4)
val ClayBlueTop = Color(0xFF6DA3FF)
val ClayBlueLip = Color(0xFF235DC7)
val ClayBlueContainer: Color get() = activeClayPalette.blueContainer
val OnClayBlueContainer: Color get() = activeClayPalette.onBlueContainer

// Google Red Clay
val ClayRed = Color(0xFFEA4335)
val ClayRedTop = Color(0xFFFF6E61)
val ClayRedLip = Color(0xFFB92519)
val ClayRedContainer: Color get() = activeClayPalette.redContainer
val OnClayRedContainer: Color get() = activeClayPalette.onRedContainer

// Google Yellow Clay
val ClayYellow = Color(0xFFFBBC05)
val ClayYellowTop = Color(0xFFFFD54F)
val ClayYellowLip = Color(0xFFCC8D00)
val ClayYellowContainer: Color get() = activeClayPalette.yellowContainer
val OnClayYellowContainer: Color get() = activeClayPalette.onYellowContainer

// Google Green Clay
val ClayGreen = Color(0xFF34A853)
val ClayGreenTop = Color(0xFF58C776)
val ClayGreenLip = Color(0xFF1E8439)
val ClayGreenContainer: Color get() = activeClayPalette.greenContainer
val OnClayGreenContainer: Color get() = activeClayPalette.onGreenContainer

// Tonal Tile & Component Surface Tokens
val ClayYellowTileBottom: Color get() = activeClayPalette.yellowTileBottom
val ClayYellowTileLip: Color get() = activeClayPalette.yellowTileLip
val ClayBlueTileBottom: Color get() = activeClayPalette.blueTileBottom
val ClayBlueTileLip: Color get() = activeClayPalette.blueTileLip
val ClayGreenTileBottom: Color get() = activeClayPalette.greenTileBottom
val ClayGreenTileLip: Color get() = activeClayPalette.greenTileLip
val ClayCoinPillTop: Color get() = activeClayPalette.coinPillTop
val ClayDiamondPillTop: Color get() = activeClayPalette.diamondPillTop
val ClayDialCardSurface: Color get() = activeClayPalette.dialCardSurface
val ClayDialPointerBody: Color get() = activeClayPalette.dialPointerBody

// Semantic & Compatibility Tokens
val EditorialInk: Color get() = ClayInk
val InkDark: Color get() = ClayInk
val MutedInk: Color get() = ClayMutedInk
val SubtleInk: Color get() = ClaySubtleInk

val NewsprintBackground: Color get() = ClayCanvas
val PaperSurface: Color get() = ClayWhite
val SoftTileSurface: Color get() = ClaySoftTray
val ParchmentHigh: Color get() = ClaySurfaceHigh
val WarmOutline: Color get() = ClayBorder
val WarmOutlineSubtle: Color get() = activeClayPalette.outlineSubtle

val EditorialNavy = ClayBlue
val EditorialNavyContainer: Color get() = ClayBlueContainer
val OnEditorialNavyContainer: Color get() = OnClayBlueContainer

val CrimsonPrimary = ClayRed
val CrimsonContainer: Color get() = ClayRedContainer
val OnCrimsonContainer: Color get() = OnClayRedContainer

val AntiqueGold = ClayYellow
val HintGoldContainer: Color get() = ClayYellowContainer
val OnHintGoldContainer: Color get() = OnClayYellowContainer

val FoundEmerald = ClayGreen
val FoundEmeraldContainer: Color get() = ClayGreenContainer
val OnFoundEmeraldContainer: Color get() = OnClayGreenContainer

val ErrorCrimson = ClayRed
val ErrorCrimsonContainer: Color get() = ClayRedContainer
val OnErrorCrimsonContainer: Color get() = OnClayRedContainer
