package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val CherryBombOneFontFamily = FontFamily(
    Font(R.font.cherry_bomb_one, FontWeight.Normal),
    Font(R.font.cherry_bomb_one, FontWeight.Medium),
    Font(R.font.cherry_bomb_one, FontWeight.SemiBold),
    Font(R.font.cherry_bomb_one, FontWeight.Bold)
)

val NerkoOneFontFamily = FontFamily(
    Font(R.font.nerko_one, FontWeight.Normal),
    Font(R.font.nerko_one, FontWeight.Medium),
    Font(R.font.nerko_one, FontWeight.SemiBold),
    Font(R.font.nerko_one, FontWeight.Bold)
)

val NixieOneFontFamily = FontFamily(
    Font(R.font.nixie_one, FontWeight.Normal),
    Font(R.font.nixie_one, FontWeight.Medium),
    Font(R.font.nixie_one, FontWeight.SemiBold),
    Font(R.font.nixie_one, FontWeight.Bold)
)

val LexiHuntTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = CherryBombOneFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 32.sp,
        lineHeight = 38.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = NerkoOneFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 25.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = NerkoOneFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 27.sp
    ),
    titleMedium = TextStyle(
        fontFamily = NerkoOneFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
        lineHeight = 23.sp
    ),
    titleSmall = TextStyle(
        fontFamily = NerkoOneFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = NixieOneFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
        lineHeight = 29.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = NerkoOneFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = NerkoOneFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = NerkoOneFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 21.sp
    ),
    labelMedium = TextStyle(
        fontFamily = NerkoOneFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 17.sp
    ),
    labelSmall = TextStyle(
        fontFamily = NerkoOneFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.4.sp
    )
)
