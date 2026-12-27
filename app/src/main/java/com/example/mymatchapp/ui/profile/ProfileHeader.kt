package com.example.mymatchapp.ui.profile

import com.example.mymatchapp.ui.components.surfaceEdge
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextAlign
import com.example.mymatchapp.ui.components.PortraitDialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.api.DatingCard
import com.example.mymatchapp.data.api.Me
import com.example.mymatchapp.ui.auth.flag
import com.example.mymatchapp.ui.components.MemberAvatar
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R
import androidx.compose.ui.res.pluralStringResource
import androidx.annotation.StringRes

internal enum class Tier(@param:StringRes val since: Int, @param:StringRes val title: Int, val base: Color, val shine: Color) {
    Bronze(R.string.tier_since_signup, R.string.tier_bronze, Color(0xFF582E25), Color(0xFFFFBE89)),
    Silver(R.string.tier_since_1m, R.string.tier_silver, Color(0xFF35465D), Color(0xFFE0EEFF)),
    Gold(R.string.tier_since_3m, R.string.tier_gold, Color(0xFF523711), Color(0xFFFFDA68)),
    Diamond(R.string.tier_since_6m, R.string.tier_diamond, Color(0xFF284765), Color(0xFFA8EEFF)),
    Emerald(R.string.tier_since_1y, R.string.tier_emerald, Color(0xFF064B43), Color(0xFF79FFCD)),
    Amethyst(R.string.tier_since_2y, R.string.tier_amethyst, Color(0xFF382461), Color(0xFFD8B8FF)),
    Cosmic(R.string.tier_since_3y, R.string.tier_cosmic, Color(0xFF292658), Color(0xFFACA8FF)),
    Legend(R.string.tier_since_5y, R.string.tier_legend, Color(0xFF5A2742), Color(0xFFFFC591)),
}

@Composable
private fun PortraitCanopy(tier: Tier?, portrait: Dp, modifier: Modifier) {
    val glow = tier?.shine ?: Color.LightGray
    val base = tier?.base ?: Color(0xFF4A2347)
    Canvas(modifier) {
        val w = size.width
        val h = portrait.toPx()
        val edge = h * .70f
        val bottom = h + 79.dp.toPx()
        val curve = Path().apply {
            lineTo(w, 0f)
            lineTo(w, edge)
            cubicTo(w * .68f, edge, w * .73f, bottom, w / 2, bottom)
            cubicTo(w * .27f, bottom, w * .32f, edge, 0f, edge)
            close()
        }
        drawPath(curve, Brush.linearGradient(listOf(base, Color(0xFF1C0F24), base),
            Offset.Zero, Offset(w, bottom)))
        clipPath(curve) {
            val center = Offset(w / 2, bottom - h / 2)
            drawCircle(Brush.radialGradient(listOf(glow.copy(.55f), Color.Transparent),
                center, h * 1.1f), h * 1.1f, center)
            repeat(5) { line ->
                drawCircle(glow.copy(.23f - .035f * line), h * (.57f + .115f * line), center,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            }
        }
        drawPath(curve, glow.copy(.55f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
    }
}

@Composable
private fun Counter(value: Long?, label: String, heart: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(if (heart) Icons.Rounded.Favorite else Icons.Rounded.Star, null,
            tint = if (heart) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary)
        Text(value?.toString() ?: "—", style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun ProfileHeader(
    me: Me, state: ProfileUiState, stats: DatingCard?, scroll: ScrollState, expanded: Dp,
    onPickPhoto: () -> Unit, onDeletePhoto: () -> Unit, onSaveBio: (String) -> Unit,
    grade: Int? = com.example.mymatchapp.ui.astral.LocalSky.current?.sky?.grade,
) {
    val tier = grade?.let { Tier.entries.getOrNull(it) }
    val frame = com.example.mymatchapp.ui.astral.LocalSky.current?.sky?.state?.frame
        ?.let { Tier.entries.getOrNull(it) } ?: tier
    val shine = frame?.shine ?: Color.LightGray
    val context = LocalContext.current
    var deleting by remember(me.photoUrl) { mutableStateOf(false) }
    var actions by remember(me.photoUrl) { mutableStateOf(false) }
    var viewing by remember(me.photoUrl) { mutableStateOf(false) }
    val photo = me.photoUrl?.takeIf { it.isNotBlank() }?.let { "$it?v=${state.photoVersion}" }
    var levels by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().graphicsLayer {
        val progress = (scroll.value / size.height).coerceIn(0f, 1f)
        transformOrigin = TransformOrigin(.5f, 0f)
        scaleX = 1f - .26f * progress
        scaleY = scaleX
        translationY = progress * size.height * .26f
        alpha = 1f - progress * progress
    }.border(surfaceEdge(), RoundedCornerShape(32.dp)).clip(RoundedCornerShape(32.dp))) {
        val portrait = (expanded * .41f).coerceAtMost(146.dp)
        Surface(Modifier.matchParentSize(), color = MaterialTheme.colorScheme.surfaceContainerLow) {}
        PortraitCanopy(frame, portrait, Modifier.matchParentSize())
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(Modifier.fillMaxWidth().heightIn(min = expanded).padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(64.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Counter(stats?.likes, stringResource(R.string.profile_likes), true, Modifier.weight(1f).padding(top = 56.dp))
                    Box(Modifier.background(MaterialTheme.colorScheme.surface, CircleShape)
                        .border(3.dp, Brush.linearGradient(listOf(shine, Color.White, shine)), CircleShape)
                        .clip(CircleShape).clickable(enabled = !state.uploadingPhoto) {
                            if (photo == null) onPickPhoto() else actions = true
                        }
                        .padding(6.dp)) {
                        MemberAvatar(me.username, photo, portrait, ring = false)
                        Box(Modifier.align(Alignment.BottomCenter).background(Color.Black.copy(.76f), CircleShape)
                            .padding(7.dp)) {
                            if (state.uploadingPhoto) CircularProgressIndicator(Modifier.size(20.dp), color = shine)
                            else Icon(Icons.Rounded.CameraAlt, stringResource(if (photo == null) R.string.profile_add_portrait else R.string.profile_portrait_options), Modifier.size(20.dp), tint = Color.White)
                        }
                    }
                    Counter(stats?.favorites, stringResource(R.string.profile_favorites), false, Modifier.weight(1f).padding(top = 56.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text(listOfNotNull(me.username, me.age?.let { pluralStringResource(R.plurals.register_age, it, it) }, me.country?.let { flag(it) })
                    .joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge)
                ProfileBio(me, state, onSaveBio)
            }
        }
        val idLabel = stringResource(R.string.profile_id_label)
        me.matchoCode?.let { code ->
            TextButton(
                onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText(idLabel, code))
                },
                modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 7.dp, end = 112.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = Color.White, containerColor = Color.Black.copy(.24f)),
                border = BorderStroke(1.dp, shine.copy(.52f)),
            ) {
                Text(stringResource(R.string.profile_id, code), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Rounded.ContentCopy, stringResource(R.string.profile_copy_id), Modifier.size(14.dp))
            }
        }
        if (tier != null) TierPennant(tier, Modifier.align(Alignment.TopEnd).padding(end = 14.dp)) {
            levels = true
        }
    }
    if (viewing && photo != null) PortraitDialog(me.username, photo, own = true) { viewing = false }
    if (actions && photo != null) AlertDialog(
        onDismissRequest = { actions = false },
        title = { Text(stringResource(R.string.profile_photo_title)) },
        text = {
            Column {
                if (me.selfiePassed) Text(stringResource(R.string.profile_photo_change_warning))
                TextButton({ actions = false; viewing = true }) {
                    Icon(Icons.Rounded.Visibility, null)
                    Text(stringResource(R.string.profile_photo_show), Modifier.padding(start = 12.dp))
                }
                TextButton({ actions = false; onPickPhoto() }) {
                    Icon(Icons.Rounded.CameraAlt, null)
                    Text(stringResource(R.string.profile_photo_change), Modifier.padding(start = 12.dp))
                }
                TextButton({ actions = false; deleting = true }) {
                    Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error)
                    Text(stringResource(R.string.profile_photo_remove), Modifier.padding(start = 12.dp), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton({ actions = false }) { Text(stringResource(R.string.action_close)) } },
    )
    if (levels) AlertDialog(onDismissRequest = { levels = false }, title = { Text(stringResource(R.string.profile_shine_title)) },
        text = { Text(stringResource(R.string.profile_shine_body) + "\n\n" +
            Tier.entries.map { stringResource(it.title) + " · " + stringResource(it.since) }.joinToString("\n")) },
        confirmButton = { TextButton({ levels = false }) { Text(stringResource(R.string.action_close)) } })
    if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text(stringResource(R.string.profile_remove_portrait_title)) },
        text = { Text(stringResource(R.string.profile_remove_portrait_body)) },
        confirmButton = { TextButton({ deleting = false; onDeletePhoto() }) { Text(stringResource(R.string.action_remove)) } },
        dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.action_cancel)) } })
}

@Composable
private fun TierPennant(tier: Tier, modifier: Modifier, onClick: () -> Unit) {
    val reveal = remember(tier) { Animatable(0f) }
    LaunchedEffect(tier) {
        reveal.animateTo(1f, tween(1050, easing = LinearEasing))
    }
    val fabric = remember(tier) {
        Brush.horizontalGradient(listOf(tier.shine, lerp(tier.shine, Color.White, .46f), tier.shine))
    }
    Box(modifier.widthIn(min = 84.dp).heightIn(min = 74.dp)
        .clickable(onClickLabel = stringResource(R.string.profile_see_levels), onClick = onClick),
        contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.matchParentSize()) {
            val t = (reveal.value / .72f).coerceIn(0f, 1f)
            val w = size.width
            val h = size.height
            val hem = h * (.09f + .91f * t)
            val notch = 12.dp.toPx() * t
            val path = Path().apply {
                lineTo(w, 0f)
                lineTo(w, hem)
                lineTo(w / 2, hem - notch)
                lineTo(0f, hem)
                close()
            }
            drawPath(path, fabric)
            clipPath(path) {
                repeat(4) { i ->
                    val fold = ((t * 4f) - i).coerceIn(0f, 1f)
                    val y = i * h / 4f
                    val shadow = .45f * (1f - fold) + .05f
                    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(shadow), Color.Transparent,
                        Color.White.copy(shadow)), y, y + h / 4f), Offset(0f, y),
                        androidx.compose.ui.geometry.Size(w, h / 4f))
                }
                val x = w * ((reveal.value - .65f) * 5f - .4f)
                drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(.65f), Color.Transparent),
                    Offset(x, 0f), Offset(x + .24f * w, h * .1f)))
                for (line in listOf(4.dp.toPx(), w - 4.dp.toPx())) {
                    drawLine(tier.base.copy(.38f), Offset(line, 0f), Offset(line, h))
                }
            }
        }
        Column(Modifier.padding(start = 9.dp, end = 9.dp, top = 9.dp, bottom = 17.dp)
            .graphicsLayer {
                val open = ((reveal.value - .38f) / .34f).coerceIn(0f, 1f)
                alpha = open
                rotationX = -80f * (1f - open)
                transformOrigin = TransformOrigin(.5f, 0f)
                cameraDistance = 12f * density
            }, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Diamond, null, Modifier.size(22.dp), tint = tier.base)
            Text(stringResource(tier.title), color = Color(0xFF211829), style = MaterialTheme.typography.labelLarge)
        }
    }
}

internal const val BIO_LIMIT = 80

@Composable
private fun ProfileBio(me: Me, state: ProfileUiState, onSave: (String) -> Unit) {
    val bio = me.bio?.takeUnless { it.isBlank() || it == "New user profile" }.orEmpty()
    var editing by rememberSaveable(me.id) { mutableStateOf(false) }
    Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp))
        .clickable(onClickLabel = stringResource(R.string.bio_edit)) { editing = true }
        .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(bio.ifEmpty { stringResource(R.string.bio_add) }, Modifier.weight(1f, fill = false),
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Icon(Icons.Rounded.Edit, stringResource(R.string.bio_edit), Modifier.padding(start = 8.dp).size(16.dp),
            tint = MaterialTheme.colorScheme.primary)
    }
    if (!editing) return
    var draft by rememberSaveable(me.id) { mutableStateOf(bio) }
    var submitted by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(state.bioRevision, state.error, submitted) {
        if (submitted != null && state.bioRevision != submitted) editing = false
        if (state.error != null) submitted = null
    }
    val count = draft.codePointCount(0, draft.length)
    AlertDialog(
        onDismissRequest = { if (!state.saving) editing = false },
        title = { Text(stringResource(R.string.bio_title)) },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { value ->
                    val length = value.codePointCount(0, value.length)
                    if (length <= BIO_LIMIT || length < count) draft = value
                },
                enabled = !state.saving, minLines = 2, maxLines = 4,
                isError = count > BIO_LIMIT || state.error != null,
                placeholder = { Text(stringResource(R.string.bio_hint)) },
                supportingText = {
                    Text(stringResource(R.string.bio_counter, count, BIO_LIMIT))
                    if (count > BIO_LIMIT) Text(stringResource(R.string.bio_too_long))
                    state.error?.let { Text(it) }
                },
            )
        },
        confirmButton = {
            TextButton(enabled = !state.saving && count <= BIO_LIMIT, onClick = {
                submitted = state.bioRevision
                onSave(draft.trim())
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(enabled = !state.saving, onClick = { editing = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
}
