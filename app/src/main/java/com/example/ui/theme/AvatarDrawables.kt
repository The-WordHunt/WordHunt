package com.example.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.model.AvatarCatalog

private val LEGACY_VECTOR_IDS = setOf(
    "avatar_owl",
    "avatar_fox",
    "avatar_cat",
    "avatar_bear",
    "avatar_rabbit",
    "avatar_bird",
    "avatar_turtle",
    "avatar_panda"
)

/**
 * Resolves a bundled in-app avatar key (stored in Preferences/Firestore) to its local drawable.
 * Zero network or Firebase Storage reads required.
 */
@DrawableRes
fun avatarDrawableRes(avatarId: String?): Int = when (AvatarCatalog.sanitizeId(avatarId)) {
    "avatar_cat_neutral" -> R.drawable.img_avatar_neutral
    "avatar_doctor" -> R.drawable.img_avatar_doctor
    "avatar_chef" -> R.drawable.img_avatar_chef
    "avatar_astronaut" -> R.drawable.img_avatar_astronaut
    "avatar_pilot" -> R.drawable.img_avatar_pilot
    "avatar_scientist" -> R.drawable.img_avatar_scientist
    "avatar_teacher" -> R.drawable.img_avatar_teacher
    "avatar_artist" -> R.drawable.img_avatar_artist
    "avatar_musician" -> R.drawable.img_avatar_musician
    "avatar_firefighter" -> R.drawable.img_avatar_firefighter
    "avatar_police" -> R.drawable.img_avatar_police
    "avatar_explorer" -> R.drawable.img_avatar_explorer
    "avatar_engineer" -> R.drawable.img_avatar_engineer
    "avatar_baker" -> R.drawable.img_avatar_baker
    "avatar_gardener" -> R.drawable.img_avatar_gardener
    "avatar_programmer" -> R.drawable.img_avatar_programmer
    "avatar_athlete" -> R.drawable.img_avatar_athlete
    "avatar_magician" -> R.drawable.img_avatar_magician
    "avatar_photographer" -> R.drawable.img_avatar_photographer
    "avatar_sailor" -> R.drawable.img_avatar_sailor
    "avatar_detective" -> R.drawable.img_avatar_detective
    // Legacy vector avatars for pre-existing Firestore accounts
    "avatar_owl" -> R.drawable.ic_avatar_owl
    "avatar_fox" -> R.drawable.ic_avatar_fox
    "avatar_cat" -> R.drawable.ic_avatar_cat
    "avatar_bear" -> R.drawable.ic_avatar_bear
    "avatar_rabbit" -> R.drawable.ic_avatar_rabbit
    "avatar_bird" -> R.drawable.ic_avatar_bird
    "avatar_turtle" -> R.drawable.ic_avatar_turtle
    "avatar_panda" -> R.drawable.ic_avatar_panda
    else -> R.drawable.img_avatar_neutral
}

/**
 * Shared avatar renderer that decodes raster cat avatars asynchronously with Coil
 * and keeps painterResource() for legacy XML vector drawables.
 */
@Composable
fun AvatarArtwork(
    avatarId: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val sanitized = AvatarCatalog.sanitizeId(avatarId)
    val resId = avatarDrawableRes(sanitized)
    if (sanitized in LEGACY_VECTOR_IDS) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        val previewPainter = if (LocalInspectionMode.current) {
            painterResource(id = resId)
        } else {
            null
        }
        AsyncImage(
            model = resId,
            contentDescription = contentDescription,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = contentScale,
            modifier = modifier
        )
    }
}
