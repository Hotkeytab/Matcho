@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.mymatchapp.ui.shell

import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.example.mymatchapp.ui.components.surfaceEdge
import com.example.mymatchapp.ui.components.highlightEdge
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.example.mymatchapp.ui.astral.canPlay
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
import com.example.mymatchapp.ui.theme.MatchoRaspberryDeep
import com.example.mymatchapp.ui.theme.MatchoApricot
import com.example.mymatchapp.ui.theme.MatchoPeach
import com.example.mymatchapp.ui.theme.isLight
import com.example.mymatchapp.ui.theme.lettering
import com.example.mymatchapp.ui.theme.MatchoEmber
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import com.example.mymatchapp.ui.theme.MyMatchappTheme

/** Une destination de la barre : libellé, pastille de compteur et icône dessinée selon l'état. */
data class NavDestination(
    val label: String,
    val badge: Long = 0,
    val icon: @Composable (selected: Boolean) -> Unit,
)

/**
 * Hauteur occupée par la barre flottante (pilule 68 dp, marges 2 × 10 dp, barre système) : les onglets passent
 * dessous et réservent cet espace en fin de contenu pour que le dernier élément reste accessible.
 */
val LocalTabBarInset = androidx.compose.runtime.staticCompositionLocalOf { 0.dp }

@Composable
internal fun tabBarInset(): androidx.compose.ui.unit.Dp =
    88.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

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
    /** Fraction de glissement de la page en cours (-0,5..0,5) : la pastille active suit le doigt. */
    drift: (() -> Float)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = colors.surfaceContainer.copy(alpha = 0.95f),
            contentColor = colors.onSurface,
            border = surfaceEdge(),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                // Ombre courte et neutre juste sous la pilule : elle flotte, sans halo qui déborde du contour.
                .dropShadow(CircleShape, androidx.compose.ui.graphics.shadow.Shadow(
                    radius = 14.dp,
                    color = com.example.mymatchapp.ui.theme.MatchoPlum.copy(alpha = if (colors.isLight) 0.14f else 0.45f),
                    offset = androidx.compose.ui.unit.DpOffset(0.dp, 6.dp),
                )),
        ) {
            androidx.compose.foundation.layout.BoxWithConstraints {
                val showLabel = destinations.size < 5 ||
                    maxWidth >= 374.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
                Row(
                    Modifier.fillMaxWidth().height(68.dp).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    destinations.forEachIndexed { index, destination ->
                        NavItem(destination, selected = index == selectedIndex,
                            onClick = { onSelect(index) }, showLabel = showLabel,
                            drift = if (index == selectedIndex) drift else null)
                    }
                }
            }
        }
    }
}

@Composable
private fun NavItem(
    destination: NavDestination, selected: Boolean, onClick: () -> Unit, showLabel: Boolean,
    drift: (() -> Float)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val scale by animateFloatAsState(if (selected) 1f else 0.94f, spatial, label = "navScale")
    val idle = MaterialTheme.colorScheme.onSurfaceVariant
    val tint by animateColorAsState(if (selected) Color.White else idle, label = "navTint")
    val unread = if (destination.badge > 0) destination.badge.coerceAtMost(99_999L).toInt()
        .let { pluralStringResource(R.plurals.nav_unread, it, it) } else ""
    Box(
        Modifier
            .graphicsLayer {
                scaleX = scale; scaleY = scale
                // Lu dans la phase de dessin : pas de recomposition pendant le glissement.
                translationX = (drift?.invoke() ?: 0f) * 18.dp.toPx()
            }
            .clip(CircleShape)
            .then(if (selected) Modifier.background(MatchoGradients.brand(), CircleShape)
                .border(1.5.dp, highlightEdge(), CircleShape) else Modifier)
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
                contentDescription = destination.label + unread
            }
            .sizeIn(minWidth = 52.dp, minHeight = 52.dp)
            .padding(horizontal = if (selected && showLabel) 12.dp else 8.dp, vertical = 10.dp),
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
                visible = selected && showLabel,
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
    val bounce = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
    val session = com.example.mymatchapp.ui.astral.LocalSky.current
    androidx.compose.runtime.LaunchedEffect(count) {
        if (session?.canPlay == true) {
            bounce.snapTo(1.35f)
            bounce.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .45f))
        }
    }
    Box(
        modifier.graphicsLayer { scaleX = bounce.value; scaleY = bounce.value }
            .sizeIn(minWidth = 18.dp, minHeight = 18.dp)
            .background(if (onGradient) Color.White else MatchoRaspberryDeep, CircleShape)
            .border(1.5.dp, MaterialTheme.colorScheme.surfaceContainer, CircleShape)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > 99) "99+" else "$count",
            style = MaterialTheme.typography.labelSmall,
            color = if (onGradient) MatchoRaspberryDeep else Color.White,
        )
    }
}

// --- Icônes de marque ---------------------------------------------------------------------------

/**
 * « Messages » : deux bulles dodues façon sticker (turquoise derrière, dégradé Matcho devant).
 * Actif : les bulles passent en blanc, celle de devant rebondit et ses trois points « écrivent ».
 */
@Composable
fun MessagesNavIcon(selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    val frontColors = if (colors.isLight) listOf(MatchoRaspberryDeep, MatchoEmber) else MatchoGradients.Match
    val detail = if (selected) MatchoRaspberryDeep else colors.onPrimary
    val pop by animateFloatAsState(if (selected) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "msgPop")
    val typing = if (selected) typingPhase() else null
    Canvas(Modifier.size(28.dp)) {
        val u = size.minDimension / 28f
        // Bulle arrière (queue en bas à droite), légèrement inclinée.
        rotate(8f * pop, pivot = Offset(17.5f * u, 9f * u)) {
            val back = bubblePath(u, left = 9f, top = 2.5f, width = 17f, height = 12.5f, tailRight = true)
            if (selected) drawPath(back, Color.White.copy(alpha = 0.55f))
            else drawPath(back, Brush.linearGradient(listOf(MatchoEmber, MatchoPeach), Offset(9f * u, 2f * u), Offset(26f * u, 16f * u)))
        }
        // Bulle avant qui « saute » à la sélection.
        translate(top = -1.5f * u * pop) {
            val front = bubblePath(u, left = 1.5f, top = 9f, width = 19.5f, height = 14f, tailRight = false)
            if (selected) drawPath(front, Color.White)
            else drawPath(front, Brush.linearGradient(frontColors, Offset(1.5f * u, 9f * u), Offset(21f * u, 25f * u)))
            val dot = detail
            for (i in 0..2) {
                val bounce = typing?.let { kotlin.math.sin((it.value + i * 0.22f) * 2f * PI.toFloat()).coerceAtLeast(0f) } ?: 0f
                drawCircle(dot, 1.7f * u, Offset((6.4f + i * 4.8f) * u, (16f - 2.2f * bounce) * u))
            }
        }
    }
}

/**
 * « Amis » : deux potes en pastille souriante (bleu et abricot). Actif : ils se penchent l'un vers l'autre
 * et un petit cœur apparaît au-dessus d'eux.
 */
@Composable
fun FriendsNavIcon(selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    val frontColors = if (colors.isLight) listOf(MatchoRaspberryDeep, MatchoEmber) else MatchoGradients.Match
    val detail = if (selected) MatchoRaspberryDeep else colors.onPrimary
    val pop by animateFloatAsState(if (selected) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "friendsPop")
    Canvas(Modifier.size(28.dp)) {
        val u = size.minDimension / 28f
        // Pote de derrière.
        rotate(10f * pop, pivot = Offset(19f * u, 27f * u)) {
            val fill: Brush = if (selected) SolidColor(Color.White.copy(alpha = 0.6f))
            else Brush.linearGradient(listOf(MatchoApricot, Color(0xFFE85C30)), Offset(12f * u, 4f * u), Offset(27f * u, 27f * u))
            drawCircle(fill, 4.8f * u, Offset(19.5f * u, 9.5f * u))
            drawRoundRect(fill, Offset(12.5f * u, 16f * u), Size(14f * u, 11f * u), CornerRadius(7f * u, 7f * u))
        }
        // Pote de devant, visage souriant.
        rotate(-8f * pop, pivot = Offset(10f * u, 27f * u)) {
            val fill: Brush = if (selected) SolidColor(Color.White)
            else Brush.linearGradient(frontColors, Offset(2f * u, 6f * u), Offset(18f * u, 28f * u))
            drawRoundRect(fill, Offset(1.5f * u, 18f * u), Size(16f * u, 10f * u), CornerRadius(8f * u, 8f * u))
            drawCircle(fill, 6f * u, Offset(9.5f * u, 11.5f * u))
            val face = detail
            drawCircle(face, 0.95f * u, Offset(7.4f * u, 10.6f * u))
            drawCircle(face, 0.95f * u, Offset(11.6f * u, 10.6f * u))
            drawArc(face, 20f, 140f, false, Offset(6.9f * u, 10.9f * u), Size(5.2f * u, 3.6f * u),
                style = Stroke(1.3f * u, cap = StrokeCap.Round))
        }
        // Petit cœur qui pousse à la sélection.
        if (pop > 0.01f) {
            scale(pop, pivot = Offset(16f * u, 3.5f * u)) {
                drawPath(heartPath(Offset(16f * u, 3.5f * u), 3.2f * u), if (selected) Color.White else colors.primary)
            }
        }
    }
}

/** Phase 0..1 en boucle pour les points d'écriture (seulement quand l'onglet est actif). */
@Composable
private fun typingPhase(): androidx.compose.runtime.State<Float> =
    androidx.compose.animation.core.rememberInfiniteTransition(label = "typing").animateFloat(
        0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1100, easing = androidx.compose.animation.core.LinearEasing)),
        label = "typingPhase",
    )

private fun bubblePath(u: Float, left: Float, top: Float, width: Float, height: Float, tailRight: Boolean) = Path().apply {
    val r = height / 2f * u
    addRoundRect(RoundRect(left * u, top * u, (left + width) * u, (top + height) * u, CornerRadius(r, r)))
    // Petite queue arrondie sous la bulle.
    val tx = if (tailRight) (left + width - 4.5f) * u else (left + 4.5f) * u
    val dir = if (tailRight) 1f else -1f
    moveTo(tx - 2.5f * u * dir, (top + height - 1.5f) * u)
    quadraticTo(tx + 1.5f * u * dir, (top + height + 1.2f) * u, tx + 3.2f * u * dir, (top + height + 2.6f) * u)
    quadraticTo(tx + 1.8f * u * dir, (top + height - 0.5f) * u, tx + 2f * u * dir, (top + height - 3f) * u)
    close()
}

private fun heartPath(c: Offset, r: Float) = Path().apply {
    moveTo(c.x, c.y + r)
    cubicTo(c.x - 1.4f * r, c.y, c.x - 0.8f * r, c.y - 1.2f * r, c.x, c.y - 0.4f * r)
    cubicTo(c.x + 0.8f * r, c.y - 1.2f * r, c.x + 1.4f * r, c.y, c.x, c.y + r)
    close()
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
private fun NavBarPreview() = NavBarSample(dark = true)

@Preview(widthDp = 400, heightDp = 160)
@Composable
private fun NavBarPreviewLight() = NavBarSample(dark = false)

@Composable
private fun NavBarSample(dark: Boolean) {
    MyMatchappTheme(darkTheme = dark) {
        Box {
            AuroraBackground(intensity = 0.7f)
            MatchoNavBar(
                destinations = listOf(
                    NavDestination("Matching") { Icon(if (it) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null) },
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
