package com.example.ui.theme

import androidx.annotation.DrawableRes
import com.example.R
import com.example.domain.model.AvatarCatalog

/**
 * Resolves a bundled in-app avatar key (stored in Preferences/Firestore) to its local vector drawable.
 * Zero network or Firebase Storage reads required.
 */
@DrawableRes
fun avatarDrawableRes(avatarId: String?): Int = when (AvatarCatalog.sanitizeId(avatarId)) {
    "avatar_owl" -> R.drawable.ic_avatar_owl
    "avatar_fox" -> R.drawable.ic_avatar_fox
    "avatar_cat" -> R.drawable.ic_avatar_cat
    "avatar_bear" -> R.drawable.ic_avatar_bear
    "avatar_rabbit" -> R.drawable.ic_avatar_rabbit
    "avatar_bird" -> R.drawable.ic_avatar_bird
    "avatar_turtle" -> R.drawable.ic_avatar_turtle
    "avatar_panda" -> R.drawable.ic_avatar_panda
    else -> R.drawable.ic_avatar_owl
}
