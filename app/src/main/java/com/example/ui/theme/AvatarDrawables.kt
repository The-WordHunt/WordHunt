package com.example.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.domain.model.AvatarCatalog

/**
 * Resolves a bundled in-app avatar key (stored in Preferences/Firestore) to its local XML vector drawable.
 * Zero network or Firebase Storage reads required, crisp at every DPI.
 */
@DrawableRes
fun avatarDrawableRes(avatarId: String?): Int = when (AvatarCatalog.sanitizeId(avatarId)) {
    "avatar_cat_neutral" -> R.drawable.ic_avatar_cat_neutral
    // 10 core showcase Scottish Fold profession avatars
    "avatar_consultant" -> R.drawable.ic_avatar_consultant
    "avatar_doctor" -> R.drawable.ic_avatar_doctor
    "avatar_gamer" -> R.drawable.ic_avatar_gamer
    "avatar_chef" -> R.drawable.ic_avatar_chef
    "avatar_teacher" -> R.drawable.ic_avatar_teacher
    "avatar_scientist" -> R.drawable.ic_avatar_scientist
    "avatar_civil_engineer" -> R.drawable.ic_avatar_civil_engineer
    "avatar_animator" -> R.drawable.ic_avatar_animator
    "avatar_astronaut" -> R.drawable.ic_avatar_astronaut
    "avatar_customer_support" -> R.drawable.ic_avatar_customer_support
    // Remaining 45 Scottish Fold profession avatars
    "avatar_software_engineer" -> R.drawable.ic_avatar_software_engineer
    "avatar_data_scientist" -> R.drawable.ic_avatar_data_scientist
    "avatar_product_manager" -> R.drawable.ic_avatar_product_manager
    "avatar_ui_ux_designer" -> R.drawable.ic_avatar_ui_ux_designer
    "avatar_accountant" -> R.drawable.ic_avatar_accountant
    "avatar_lawyer" -> R.drawable.ic_avatar_lawyer
    "avatar_hr_manager" -> R.drawable.ic_avatar_hr_manager
    "avatar_entrepreneur" -> R.drawable.ic_avatar_entrepreneur
    "avatar_banker" -> R.drawable.ic_avatar_banker
    "avatar_surgeon" -> R.drawable.ic_avatar_surgeon
    "avatar_nurse" -> R.drawable.ic_avatar_nurse
    "avatar_pharmacist" -> R.drawable.ic_avatar_pharmacist
    "avatar_dentist" -> R.drawable.ic_avatar_dentist
    "avatar_lab_technician" -> R.drawable.ic_avatar_lab_technician
    "avatar_psychologist" -> R.drawable.ic_avatar_psychologist
    "avatar_veterinarian" -> R.drawable.ic_avatar_veterinarian
    "avatar_nutritionist" -> R.drawable.ic_avatar_nutritionist
    "avatar_electrician" -> R.drawable.ic_avatar_electrician
    "avatar_mechanic" -> R.drawable.ic_avatar_mechanic
    "avatar_architect" -> R.drawable.ic_avatar_architect
    "avatar_construction_worker" -> R.drawable.ic_avatar_construction_worker
    "avatar_pilot" -> R.drawable.ic_avatar_pilot
    "avatar_train_driver" -> R.drawable.ic_avatar_train_driver
    "avatar_firefighter" -> R.drawable.ic_avatar_firefighter
    "avatar_police_officer" -> R.drawable.ic_avatar_police_officer
    "avatar_farmer" -> R.drawable.ic_avatar_farmer
    "avatar_student" -> R.drawable.ic_avatar_student
    "avatar_journalist" -> R.drawable.ic_avatar_journalist
    "avatar_writer" -> R.drawable.ic_avatar_writer
    "avatar_graphic_designer" -> R.drawable.ic_avatar_graphic_designer
    "avatar_photographer" -> R.drawable.ic_avatar_photographer
    "avatar_filmmaker" -> R.drawable.ic_avatar_filmmaker
    "avatar_musician" -> R.drawable.ic_avatar_musician
    "avatar_delivery_partner" -> R.drawable.ic_avatar_delivery_partner
    "avatar_shopkeeper" -> R.drawable.ic_avatar_shopkeeper
    "avatar_librarian" -> R.drawable.ic_avatar_librarian
    "avatar_event_planner" -> R.drawable.ic_avatar_event_planner
    "avatar_athlete" -> R.drawable.ic_avatar_athlete
    "avatar_fitness_coach" -> R.drawable.ic_avatar_fitness_coach
    "avatar_tour_guide" -> R.drawable.ic_avatar_tour_guide
    "avatar_social_worker" -> R.drawable.ic_avatar_social_worker
    "avatar_gardener" -> R.drawable.ic_avatar_gardener
    "avatar_reader" -> R.drawable.ic_avatar_reader
    "avatar_traveler" -> R.drawable.ic_avatar_traveler
    "avatar_diy_maker" -> R.drawable.ic_avatar_diy_maker
    // Legacy vector avatars preserved for pre-existing Firestore accounts & tests
    "avatar_owl" -> R.drawable.ic_avatar_owl
    "avatar_fox" -> R.drawable.ic_avatar_fox
    "avatar_cat" -> R.drawable.ic_avatar_cat
    "avatar_bear" -> R.drawable.ic_avatar_bear
    "avatar_rabbit" -> R.drawable.ic_avatar_rabbit
    "avatar_bird" -> R.drawable.ic_avatar_bird
    "avatar_turtle" -> R.drawable.ic_avatar_turtle
    "avatar_panda" -> R.drawable.ic_avatar_panda
    else -> R.drawable.ic_avatar_cat_neutral
}

/**
 * Shared avatar renderer for bundled XML vector drawables.
 * Renders instantaneously via painterResource() with crisp scaling at any size.
 */
@Composable
fun AvatarArtwork(
    avatarId: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    Image(
        painter = painterResource(id = avatarDrawableRes(avatarId)),
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier
    )
}
