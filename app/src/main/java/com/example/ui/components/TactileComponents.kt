package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EditorialInk
import com.example.ui.theme.EditorialNavy
import com.example.ui.theme.MutedInk
import com.example.ui.theme.NewsprintBackground
import com.example.ui.theme.PlayfairFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoftTileSurface
import com.example.ui.theme.WarmOutline

/**
 * Editorial Newspaper Masthead inspired by The New York Times & The Hindu.
 */
@Composable
fun NewspaperMasthead(
    editionDateLabel: String,
    sectionSubtitle: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(NewsprintBackground)
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top micro-edition strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = editionDateLabel.uppercase(),
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                letterSpacing = 0.9.sp,
                color = MutedInk
            )

            Surface(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(6.dp),
                color = SoftTileSurface,
                border = BorderStroke(1.dp, WarmOutline),
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .testTag("home_settings_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Aa",
                        fontFamily = PlayfairFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = EditorialInk
                    )
                    Text(
                        text = "TYPE",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 0.7.sp,
                        color = MutedInk
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Main Newspaper Broadsheet Title
        Text(
            text = "THE WORDHUNT",
            fontFamily = PlayfairFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 31.sp,
            letterSpacing = 1.2.sp,
            color = EditorialInk,
            textAlign = TextAlign.Center
        )

        Text(
            text = sectionSubtitle.uppercase(),
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 1.4.sp,
            color = CrimsonPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
        )

        EditorialDoubleRule()
    }
}

/**
 * Classic broadsheet double horizontal rule (thick ink line + thin secondary line).
 */
@Composable
fun EditorialDoubleRule(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.6.dp, color = EditorialInk)
        Spacer(modifier = Modifier.height(2.5.dp))
        HorizontalDivider(thickness = 0.6.dp, color = EditorialInk.copy(alpha = 0.65f))
    }
}

@Composable
fun SectionKicker(
    text: String,
    accentColor: Color = CrimsonPrimary,
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(),
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 10.5.sp,
        letterSpacing = 1.1.sp,
        color = accentColor,
        modifier = modifier
    )
}

data class NewspaperDockItem(
    val index: Int,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

/**
 * Floating 3-button bottom navigation pill dock (Hunt | Levels | Daily).
 */
@Composable
fun FloatingNewspaperDock(
    items: List<NewspaperDockItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.97f),
            border = BorderStroke(1.2.dp, EditorialInk),
            shadowElevation = 10.dp,
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = item.index == selectedIndex
                    val pillBg = if (selected) EditorialInk else Color.Transparent
                    val pillFg = if (selected) Color.White else EditorialInk

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .clickable { onSelect(item.index) }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag(item.testTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = pillFg,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = item.label.uppercase(),
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                letterSpacing = 0.7.sp,
                                color = pillFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean square back button for secondary newspaper pages (e.g., Paste Your Text).
 */
@Composable
fun HeaderBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
        contentColor = EditorialInk,
        border = BorderStroke(1.2.dp, EditorialInk),
        modifier = modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}
