package com.example.mymatchapp.ui.matching

import com.example.mymatchapp.ui.astral.canPlay


import com.example.mymatchapp.ui.i18n.AppText
import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mymatchapp.data.api.*
import com.example.mymatchapp.ui.auth.toUserMessage
import com.example.mymatchapp.ui.components.ReportDialog
import com.example.mymatchapp.ui.theme.*
import com.example.mymatchapp.ui.video.MatchCelebration
import kotlinx.coroutines.*
import kotlin.math.abs

internal fun swipeChoice(distance: Float, width: Int): Choice? = when {
    width <= 0 || !distance.isFinite() || abs(distance) < width * .28f -> null
    distance > 0 -> Choice.LIKE
    else -> Choice.PASS
}

@Composable
internal fun MatchingScreen(
    me: Me, onGallery: () -> Unit, onChat: (Long) -> Unit, refresh: () -> Unit,
    report: suspend (Long, String) -> Unit, block: suspend (Long) -> Unit,
    /** Carte affichée qui ressemble à la personne (signes, bio, âge et pays, intention) : réaction de la mascotte. */
    onKindred: (card: Long, name: String) -> Unit = { _, _ -> },
) {
    val api = discovery(me.id)
    val context = androidx.compose.ui.platform.LocalContext.current
    val proximity = rememberProximity(api)
    var saved by rememberSaveable(me.id) { mutableStateOf(false) }
    var cards by remember { mutableStateOf(emptyList<DatingCard>()) }
    var next by remember { mutableStateOf<Long?>(null) }
    var published by remember { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var match by remember { mutableStateOf<DatingCard?>(null) }
    var myCard by remember { mutableStateOf<DatingCard?>(null) }
    // Ressemblance calculée sur le téléphone avec ce que la carte montre déjà ; rien n'est envoyé.
    val mySign = com.example.mymatchapp.ui.astral.LocalSky.current?.sky?.state?.sign
    val top = cards.firstOrNull()
    LaunchedEffect(top?.id, myCard) {
        val other = top ?: return@LaunchedEffect
        val mine = myCard ?: return@LaunchedEffect
        kotlinx.coroutines.delay(1200)
        val score = com.example.mymatchapp.ui.astral.Kinship.score(
            com.example.mymatchapp.ui.astral.Kinship.Side(mySign, me.bio ?: mine.bio, me.age, me.country, mine.intent),
            com.example.mymatchapp.ui.astral.Kinship.Side(other.pet, other.bio, other.age, other.country, other.intent))
        if (score >= com.example.mymatchapp.ui.astral.Kinship.THRESHOLD) onKindred(other.id, other.username)
    }
    var flagged by remember(me.id) { mutableStateOf<GalleryImage?>(null) }
    var incident by remember { mutableStateOf<DatingCard?>(null) }
    var blocked by remember { mutableStateOf<DatingCard?>(null) }
    val scope = rememberCoroutineScope()
    suspend fun load(cursor: Long = 0) {
        busy = true
        error = null
        try {
            val mine = api.mine()
            myCard = mine
            published = mine.published && me.videoAllowed
            if (published == true) {
                // Position approximative avant la première page : le rayon s'applique dès l'ouverture.
                if (cursor == 0L) proximity.sync(context)
                val page = api.page(saved, cursor)
                cards = page.items
                next = page.next
            } else cards = emptyList()
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = e.toUserMessage() }
        finally { busy = false }
    }
    LaunchedEffect(me.id, saved, me.videoAllowed) {
        cards = emptyList()
        next = null
        load()
    }
    fun drop(id: Long) { cards = cards.filterNot { it.id == id } }
    val companion = com.example.mymatchapp.ui.astral.LocalSky.current
    var flying by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(flying) {
        if (flying != null) { kotlinx.coroutines.delay(1050); flying = null }
    }
    suspend fun decide(card: DatingCard, action: Choice, photo: GalleryImage?): Boolean {
        if (busy) return false
        busy = true
        error = null
        try {
            val result = api.choose(card, action, photo)
            if (action == Choice.LIKE && companion?.canPlay == true) {
                companion.react("love")
                if (!result.matched) flying = card.id
            }
            if (action == Choice.PASS || action == Choice.LIKE || (saved && !result.card.saved)) {
                drop(card.id)
                if (result.matched) {
                    match = result.card
                    refresh()
                }
            } else cards = cards.map { if (it.id == card.id) result.card else it }
            return true
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (e is ApiException && e.code in listOf(403,404,409)) {
                drop(card.id)
                error = AppText.get(R.string.matching_card_gone)
            } else error = e.toUserMessage()
            return false
        } finally { busy = false }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.tab_matching), style = MaterialTheme.typography.headlineMedium.copy(
                        brush = MaterialTheme.colorScheme.lettering), maxLines = 1)
                    published?.let { visible ->
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(if (visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                null, Modifier.size(16.dp),
                                tint = if (visible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(if (visible) stringResource(R.string.matching_card_visible) else stringResource(R.string.matching_card_hidden),
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                // Alignée sur les boutons de la barre (même ligne, centrée verticalement).
                if (published == true && !saved) DistanceChip(proximity.place, enabled = !busy,
                    onRadius = { km ->
                        scope.launch {
                            if (proximity.radius(km)) { cards = emptyList(); next = null; load() }
                            else error = AppText.get(R.string.matching_radius_failed)
                        }
                    },
                    onPermission = { granted ->
                        if (granted) scope.launch { cards = emptyList(); next = null; load() }
                    })
                IconToggleButton(checked = saved, onCheckedChange = { saved = it }, enabled = !busy) {
                    Icon(if (saved) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        if (saved) stringResource(R.string.matching_back_to_suggestions) else stringResource(R.string.matching_my_favorites),
                        tint = if (saved) MatchoAmber else MaterialTheme.colorScheme.onSurface)
                }
                FilledTonalIconButton(onClick = onGallery) { Icon(Icons.Rounded.Collections, stringResource(R.string.gallery_title)) }
            }
            if (saved) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.matching_private_favorites), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                if (cards.size > 1 || next != null) TextButton(enabled = !busy, onClick = {
                    if (next != null) scope.launch {
                        busy = true
                        try {
                            val page = api.page(true, next!!)
                            cards = cards + page.items
                            next = page.next
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { error = e.toUserMessage() }
                        finally { busy = false }
                    }
                    if (cards.size > 1) cards = cards.drop(1) + cards.first()
                }) { Text(stringResource(R.string.matching_next_arrow)) }
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
                TextButton(enabled = !busy, onClick = { scope.launch { load() } }) { Text(stringResource(R.string.action_refresh)) }
            }
            when {
                cards.isNotEmpty() -> SwipeDeck(cards, busy, saved, ::decide,
                    onReport = { incident = it }, onReportPhoto = { flagged = it }, onBlock = { blocked = it }, onChat = onChat,
                    modifier = Modifier.weight(1f))
                busy -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                error == null -> Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                ) {
                    Box(Modifier.size(104.dp).background(MatchoGradients.brand(), RoundedCornerShape(34.dp)),
                        contentAlignment = Alignment.Center) {
                        Icon(if (saved) Icons.Rounded.Star else Icons.Rounded.Favorite, null,
                            Modifier.size(52.dp), tint = if (saved) MatchoAmber else Color.White)
                    }
                    val setup = published != true
                    Text(when {
                        setup -> stringResource(R.string.matching_off)
                        saved -> stringResource(R.string.matching_no_favorites)
                        else -> stringResource(R.string.matching_all_seen)
                    }, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Text(when {
                        setup -> stringResource(R.string.matching_setup_body)
                        saved -> stringResource(R.string.matching_favorites_body)
                        proximity.place?.located == true ->
                            stringResource(R.string.matching_nobody_near, proximity.place?.radius ?: 0)
                        else -> stringResource(R.string.matching_empty_body)
                    }, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = {
                        if (setup) onGallery() else scope.launch { load(next ?: 0) }
                    }) { Text(if (setup) stringResource(R.string.matching_manage) else if (next != null) stringResource(R.string.matching_see_more) else stringResource(R.string.action_refresh)) }
                }
            }
        }
        flying?.let { id ->
            androidx.compose.runtime.key(id) {
                val t = remember { androidx.compose.animation.core.Animatable(0f) }
                LaunchedEffect(Unit) { t.animateTo(1f, androidx.compose.animation.core.tween(1000)) }
                Text("💗",Modifier.align(Alignment.Center).graphicsLayer {
                    translationY = (0.32f - t.value * .66f) * 650.dp.toPx()
                    translationX = 56.dp.toPx() * kotlin.math.sin(t.value * 5)
                    alpha = 1 - t.value
                    scaleX = 1 + t.value
                    scaleY = scaleX
                }, style = MaterialTheme.typography.displaySmall)
            }
        }
        match?.let { peer ->
            MatchCelebration(MemberCard(peer.id, peer.username, country = peer.country, friend = true, pet = peer.pet), me) { match = null }
            TextButton(onClick = { match = null; onChat(peer.id) }, modifier = Modifier.align(Alignment.TopEnd)) {
                Text(stringResource(R.string.matching_write_to, peer.username), color = Color.White)
            }
        }
    }
    flagged?.let { photo ->
        var failure by remember(photo.id) { mutableStateOf<String?>(null) }
        AlertDialog(onDismissRequest = { if (!busy) flagged = null },
            title = { Text(stringResource(R.string.report_photo)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (busy) LinearProgressIndicator()
                    listOf("NUDITY" to stringResource(R.string.report_nudity), "VIOLENCE" to stringResource(R.string.report_violence),
                        "HATE" to stringResource(R.string.report_hate), "SHOCKING" to stringResource(R.string.report_shocking), "OTHER" to stringResource(R.string.gender_other))
                        .forEach { (reason, label) ->
                            TextButton(enabled = !busy, onClick = {
                                busy = true
                                failure = null
                                cards = cards.filterNot { card -> card.photos.any { it.id == photo.id } }
                                scope.launch {
                                    try {
                                        api.reportPhoto(photo, reason)
                                        flagged = null
                                    } catch (e: CancellationException) { throw e }
                                    catch (e: Exception) { failure = AppText.get(R.string.report_not_confirmed) }
                                    finally { busy = false }
                                }
                            }) { Text(label) }
                        }
                }
            },
            confirmButton = { TextButton(enabled = !busy, onClick = { flagged = null }) { Text(stringResource(R.string.action_close)) } })
    }
    incident?.let { card ->
        ReportDialog(card.username, onDismiss = { incident = null }, onBlock = {
            incident = null
            blocked = card
        }) { reason ->
            report(card.id, reason)
            drop(card.id)
        }
    }
    blocked?.let { card ->
        AlertDialog(onDismissRequest = { blocked = null }, title = { Text(stringResource(R.string.block_title, card.username)) },
            text = { Text(stringResource(R.string.block_body)) },
            confirmButton = { TextButton(onClick = {
                blocked = null
                scope.launch {
                    busy = true
                    try { block(card.id); drop(card.id); refresh() }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { error = e.toUserMessage() }
                    finally { busy = false }
                }
            }) { Text(stringResource(R.string.action_block)) } },
            dismissButton = { TextButton(onClick = { blocked = null }) { Text(stringResource(R.string.action_cancel)) } })
    }
}

@Composable
internal fun SwipeDeck(
    cards: List<DatingCard>, busy: Boolean, saved: Boolean,
    choose: suspend (DatingCard, Choice, GalleryImage?) -> Boolean,
    onReport: (DatingCard) -> Unit, onBlock: (DatingCard) -> Unit, onChat: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onReportPhoto: (GalleryImage) -> Unit = {},
    picture: @Composable (GalleryImage, Modifier, (Boolean) -> Unit) -> Unit = { photo, mod, ready ->
        GalleryPicture(photo, mod, onReady = ready)
    },
) {
    val card = cards.first()
    val frame = card.frame?.let { com.example.mymatchapp.ui.profile.Tier.entries.getOrNull(it) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val current by rememberUpdatedState(choose)
    val offset = remember(card.id) { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    var drag by remember(card.id) { mutableFloatStateOf(0f) }
    var moving by remember(card.id) { mutableStateOf(false) }
    var ready by remember(card.id) { mutableStateOf(false) }
    var photoIndex by rememberSaveable(card.id) { mutableIntStateOf(0) }
    val photo = card.photos.getOrNull(photoIndex) ?: card.photos.first()
    var stamp by remember(card.id,photo.id) { mutableIntStateOf(0) }
    val enabled = !busy && !moving
    val travel = if (moving) offset.value else drag
    val progress = (abs(travel) / (width * .5f)).coerceIn(0f,1f)
    val canSwipe = enabled && !card.friend && !card.liked && !saved
    fun animate(choice: Choice?) {
        if (!enabled) return
        val from = drag
        moving = true
        scope.launch {
            try {
                offset.snapTo(from)
                if (choice != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    offset.animateTo(width * if (choice == Choice.LIKE) 1.36f else -1.36f,
                        tween(245, easing = FastOutLinearInEasing))
                    if (current(card, choice, null)) return@launch
                }
                offset.animateTo(0f, spring(dampingRatio = .66f, stiffness = 420f))
            } finally { drag = 0f; moving = false }
        }
    }
    Column(modifier.widthIn(max = 520.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 14.dp).onSizeChanged { width = it.width }) {
            val behind = cards.getOrNull(1)
            Box(Modifier.fillMaxSize().graphicsLayer {
                scaleX = .92f + .08f * progress
                scaleY = .94f + .06f * progress
                translationY = 22.dp.toPx() * (1f - progress)
                rotationZ = 2.2f * (1f - progress)
            }.clip(RoundedCornerShape(32.dp)).background(MatchoGradients.brand())) {
                if (behind != null) key(behind.id) { picture(behind.photos.first(), Modifier.fillMaxSize()) {} }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .32f * (1-progress))))
            }
            key(card.id) {
                var menu by remember { mutableStateOf(false) }
                Box(Modifier.fillMaxSize().testTag("matching-card").graphicsLayer {
                    translationX = travel
                    translationY = -progress * 12.dp.toPx()
                    rotationZ = (travel / width).coerceIn(-1f,1f) * 13f
                }.clip(RoundedCornerShape(32.dp)).background(NightSurface)
                    .then(if (frame == null) Modifier else Modifier.border(
                        3.dp, Brush.linearGradient(listOf(frame.shine,frame.base,frame.shine)), RoundedCornerShape(32.dp)))
                    .pointerInput(canSwipe, ready, photo.id) {
                        if (canSwipe) detectHorizontalDragGestures(
                            onDragCancel = { animate(null) },
                            onDragEnd = {
                                val result = swipeChoice(drag, width)
                                animate(result.takeUnless { it == Choice.LIKE && !ready })
                            }
                        ) { change, dx ->
                            change.consume()
                            val previous = swipeChoice(drag, width)
                            drag += dx
                            if (previous == null && swipeChoice(drag, width) != null)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                    }) {
                    val activePhoto by rememberUpdatedState(photo)
                    Crossfade(photo.id, label = "gallery", modifier = Modifier.fillMaxSize()) { id ->
                        val image = card.photos.first { it.id == id }
                        picture(image, Modifier.fillMaxSize()) { if (id == activePhoto.id) ready = it }
                    }
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                        Color.Black.copy(alpha = .42f), Color.Transparent, Color.Transparent, Color(0xF51C0F24)))))
                    if (card.photos.size > 1) Row(Modifier.fillMaxSize()) {
                        for (delta in listOf(-1,1)) Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled = enabled,
                            onClickLabel = if (delta < 0) stringResource(R.string.photo_previous) else stringResource(R.string.photo_next)) {
                            ready = false
                            photoIndex = (photoIndex + delta + card.photos.size) % card.photos.size
                        })
                    }
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            card.photos.forEach { item ->
                                Box(Modifier.weight(1f).height(4.dp).background(
                                    Color.White.copy(alpha = if (photo.id == item.id) 1f else .38f), CircleShape))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${photoIndex+1} / ${card.photos.size}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.weight(1f))
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.menu_safety), tint = Color.White) }
                                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.report_photo)) }, enabled = !busy,
                                        onClick = { menu = false; onReportPhoto(photo) })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.report_profile)) }, onClick = { menu = false; onReport(card) })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.action_block)) }, onClick = { menu = false; onBlock(card) })
                                }
                            }
                        }
                    }
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(listOfNotNull(card.username, card.age?.toString()).joinToString(", "),
                                Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Surface(shape = CircleShape, color = Color.Black.copy(alpha = .52f)) {
                                Row(Modifier.clickable(enabled = enabled && ready, onClickLabel = stringResource(R.string.photo_like)) {
                                    scope.launch {
                                        if (current(card, Choice.PHOTO, photo)) {
                                            stamp = if (photo.liked) 0 else stamp+1
                                        }
                                    }
                                }.padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(if (photo.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        stringResource(R.string.photo_like), tint = if (photo.liked) MatchoApricot else Color.White)
                                    Text(" ${photo.likes}", color = Color.White)
                                }
                            }
                        }
                        val popularity = listOf(100L,50L,25L,10L).firstOrNull { card.likes >= it }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(listOfNotNull(distanceLabel(card.distance), card.country, card.intent.takeIf { it.isNotBlank() }?.let { com.example.mymatchapp.ui.astral.intentLabel(it) },
                                com.example.mymatchapp.ui.astral.compliments[card.badge]?.let { stringResource(it) },
                                popularity?.let { "♥ $it+" }).joinToString("   ·   "),
                                color = MatchoPeach, style = MaterialTheme.typography.labelLarge)
                        }
                        card.bio?.takeIf { it.isNotBlank() && it != "New user profile" }?.let {
                            Text(it, Modifier.padding(top = 8.dp), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (progress > .04f) {
                        val yes = travel > 0 && ready
                        val color = if (yes) MatchoBlush else MatchoApricot
                        Text(if (yes) stringResource(R.string.stamp_like) else if (travel > 0) stringResource(R.string.stamp_wait) else stringResource(R.string.stamp_pass), modifier = Modifier
                            .align(if (yes) Alignment.TopStart else Alignment.TopEnd)
                            .padding(horizontal = 26.dp, vertical = 84.dp)
                            .graphicsLayer { alpha = (progress*2).coerceAtMost(1f); rotationZ = if (yes) -12f else 12f }
                            .background(Night.copy(alpha = .7f), RoundedCornerShape(12.dp))
                            .border(3.dp,color,RoundedCornerShape(12.dp)).padding(12.dp),
                            color = color, fontSize = 25.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.BottomCenter))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically) {
            if (!saved) FilledTonalIconButton(onClick = { animate(Choice.PASS) }, enabled = enabled,
                modifier = Modifier.size(60.dp)) { Icon(Icons.Rounded.Close, stringResource(R.string.action_skip), Modifier.size(32.dp)) }
            IconToggleButton(checked = card.saved, enabled = enabled, onCheckedChange = {
                scope.launch { current(card, Choice.SAVE, null) }
            }, modifier = Modifier.size(54.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh,CircleShape)) {
                Icon(if (card.saved) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    if (card.saved) stringResource(R.string.favorite_remove) else stringResource(R.string.favorite_add),
                    tint = if (card.saved) MatchoAmber else MaterialTheme.colorScheme.primary)
            }
            if (card.friend) FilledTonalButton(onClick = { onChat(card.id) }) { Text(stringResource(R.string.action_write)) }
            else FilledIconButton(onClick = { animate(Choice.LIKE) }, enabled = enabled && ready && !card.liked,
                modifier = Modifier.size(66.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = MatchoRaspberryDeep, contentColor = Color.White)) {
                Icon(Icons.Rounded.Favorite, if (card.liked) stringResource(R.string.profile_already_liked) else stringResource(R.string.profile_like),
                    Modifier.size(34.dp))
            }
        }
    }
}
