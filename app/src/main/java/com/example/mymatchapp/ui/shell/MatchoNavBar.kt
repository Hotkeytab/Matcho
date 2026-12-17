@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.mymatchapp.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.MemberAvatar
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.MatchoPink
import com.example.mymatchapp.ui.theme.MyMatchappTheme

/** Une destination de la barre : libellé, pastille de compteur et icône dessinée selon l'état. */
data class NavDestination(
    val label: String,
    val badge: Long = 0,
    val icon: @Composable (selected: Boolean) -> Unit,
)

/**
 * Barre de navigation Matcho : pilule de verre flottante (même matière que les cartes), l'onglet actif
 * s'élargit dans le dégradé de marque avec son libellé, les autres restent en icône seule.
 * Ressorts du motionScheme Expressive et retour haptique à chaque changement.
 */
@Composable
fun MatchoNavBar(
    destinations: List<NavDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = colors.surfaceContainer.copy(alpha = 0.88f),
            contentColor = colors.onSurface,
            border = BorderStroke(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f)))),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .shadow(24.dp, CircleShape, ambientColor = MatchoPink.copy(alpha = 0.35f), spotColor = MatchoPink.copy(alpha = 0.35f)),
        ) {
            Row(
                Modifier.height(68.dp).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                destinations.forEachIndexed { index, destination ->
                    NavItem(destination, selected = index == selectedIndex, onClick = { onSelect(index) })
                }
            }
        }
    }
}

@Composable
private fun NavItem(destination: NavDestination, selected: Boolean, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val scale by animateFloatAsState(if (selected) 1f else 0.94f, spatial, label = "navScale")
    val idle = MaterialTheme.colorScheme.onSurfaceVariant
    val tint by animateColorAsState(if (selected) Color.White else idle, label = "navTint")
    Box(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .then(if (selected) Modifier.background(MatchoGradients.brand(), CircleShape) else Modifier)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = androidx.compose.material3.ripple(bounded = true),
                role = Role.Tab,
            ) {
                if (!selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }
            .semantics {
                this.selected = selected
                contentDescription = destination.label + if (destination.badge > 0) ", ${destination.badge} non lus" else ""
            }
            .sizeIn(minWidth = 52.dp, minHeight = 52.dp)
            .padding(horizontal = if (selected) 16.dp else 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides tint) {
                    destination.icon(selected)
                }
                if (destination.badge > 0) CountBadge(destination.badge, selected, Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-6).dp))
            }
            AnimatedVisibility(
                visible = selected,
                enter = expandHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeIn(),
                exit = shrinkHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(),
            ) {
                Row {
                    Spacer(Modifier.width(8.dp))
                    Text(destination.label, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Clip)
                }
            }
        }
    }
}

@Composable
private fun CountBadge(count: Long, onGradient: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .sizeIn(minWidth = 18.dp, minHeight = 18.dp)
            .background(if (onGradient) Color.White else MatchoPink, CircleShape)
            .border(1.5.dp, MaterialTheme.colorScheme.surfaceContainer, CircleShape)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > 99) "99+" else "$count",
            style = MaterialTheme.typography.labelSmall,
            color = if (onGradient) MatchoPink else Color.White,
        )
    }
}

// --- Icônes de marque ---------------------------------------------------------------------------

/** « Rencontrer » : le logo Matcho (cookie Expressive + caméra), plein quand l'onglet est actif. */
@Composable
fun DiscoverNavIcon(selected: Boolean) {
    val shape = MaterialShapes.Cookie9Sided.toShape()
    val rotation by animateFloatAsState(if (selected) 40f else 0f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "cookieSpin")
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(28.dp)
                .graphicsLayer { rotationZ = rotation }
                .clip(shape)
                .background(
                    if (selected) Brush.linearGradient(listOf(Color.White, Color.White))
                    else MatchoGradients.brand(),
                ),
        )
        Icon(Icons.Rounded.Videocam, null, Modifier.size(16.dp), tint = if (selected) MatchoPink else Color.White)
    }
}

@Composable
fun MessagesNavIcon(@Suppress("UNUSED_PARAMETER") selected: Boolean) {
    Icon(Icons.AutoMirrored.Rounded.Chat, null, Modifier.size(26.dp))
}

@Composable
fun FriendsNavIcon(@Suppress("UNUSED_PARAMETER") selected: Boolean) {
    Icon(Icons.Rounded.Group, null, Modifier.size(26.dp))
}

/** « Profil » : ma propre photo (ou mon initiale), cerclée de blanc quand l'onglet est actif. */
@Composable
fun ProfileNavIcon(name: String, photoUrl: String?, selected: Boolean) {
    MemberAvatar(
        name, photoUrl, 28.dp, ring = false,
        modifier = if (selected) Modifier.border(2.dp, Color.White, CircleShape) else Modifier,
    )
}

@Preview(widthDp = 400, heightDp = 160)
@Composable
private fun NavBarPreview() {
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground(intensity = 0.7f)
            MatchoNavBar(
                destinations = listOf(
                    NavDestination("Rencontrer") { DiscoverNavIcon(it) },
                    NavDestination("Messages", badge = 3) { MessagesNavIcon(it) },
                    NavDestination("Amis", badge = 1) { FriendsNavIcon(it) },
                    NavDestination("Profil") { ProfileNavIcon("Maher", null, it) },
                ),
                selectedIndex = 1,
                onSelect = {},
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
