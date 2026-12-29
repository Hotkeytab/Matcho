package com.example.mymatchapp.ui.shell

import com.example.mymatchapp.ui.astral.SocialMoments

import com.example.mymatchapp.ui.i18n.AppText
import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymatchapp.data.api.ApiJson
import com.example.mymatchapp.data.api.Me
import com.example.mymatchapp.ui.auth.ActionState
import com.example.mymatchapp.ui.call.IncomingCallOverlay
import com.example.mymatchapp.ui.call.OutgoingCallScreen
import com.example.mymatchapp.ui.chat.ChatScreen
import com.example.mymatchapp.ui.chat.ChatBackdrop
import com.example.mymatchapp.ui.chat.InboxScreen
import com.example.mymatchapp.ui.components.LocalPrivateImages
import com.example.mymatchapp.ui.friends.FriendsScreen
import com.example.mymatchapp.ui.home.HomeHeader
import com.example.mymatchapp.ui.notifications.NotificationsScreen
import com.example.mymatchapp.ui.profile.ProfileScreen
import com.example.mymatchapp.ui.tutorial.TutorialScreen
import com.example.mymatchapp.ui.settings.AccountScreen
import com.example.mymatchapp.ui.settings.BlockedScreen
import com.example.mymatchapp.ui.settings.SecurityScreen
import com.example.mymatchapp.ui.social.SocialViewModel
import com.example.mymatchapp.ui.video.VideoScreen
import com.example.mymatchapp.ui.astral.dimPetOnScroll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.seconds

/** Destinations empilées au-dessus des onglets. */
@Serializable
sealed interface Route {
    @Serializable data object Tabs : Route
    /** [focus] : message à retrouver et mettre en évidence (alerte touchée). */
    @Serializable data class Chat(val peer: Long, val focus: Long? = null) : Route
    @Serializable data object Notifications : Route
    @Serializable data class OutgoingCall(val peer: Long, val voice: Boolean = false) : Route
    @Serializable data class DirectVideo(val room: String, val peer: Long, val voice: Boolean = false) : Route
    @Serializable data object Account : Route
    @Serializable data object Security : Route
    @Serializable data object Blocked : Route
    @Serializable data object Gallery : Route
    @Serializable data object Selfie : Route
    @Serializable data object Tutorial : Route
}

private enum class Tab(@param:StringRes val label: Int) {
    Matching(R.string.tab_matching),
    Messages(R.string.tab_messages),
    Friends(R.string.tab_friends),
    Profile(R.string.tab_profile),
}

/** Pile de navigation survivant à la recréation (rotation, mort du processus). */
private val RouteStackSaver = listSaver<SnapshotStateList<Route>, String>(
    save = { stack -> stack.map { ApiJson.encodeToString(Route.serializer(), it) } },
    restore = { saved -> mutableStateListOf<Route>().apply { saved.forEach { add(ApiJson.decodeFromString(Route.serializer(), it)) } } },
)

/**
 * Application connectée : 4 onglets (Matching, Messages, Amis, Profil) et une pile d'écrans
 * (conversation, notifications, vidéo aléatoire, appel entre amis). Gère aussi la sonnerie entrante.
 */
@Composable
fun MainShell(
    me: Me,
    action: ActionState,
    onSendCode: () -> Unit,
    onConfirmCode: (String) -> Unit,
    onRefreshMe: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    finishTutorial: (() -> Unit)? = null,
) {
    val social: SocialViewModel = viewModel(factory = SocialViewModel.Factory)
    val hub = social.hub
    val images = LocalPrivateImages.current

    val stack = rememberSaveable(saver = RouteStackSaver) { mutableStateListOf<Route>(Route.Tabs) }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = tabIndex) { Tab.entries.size }
    // Barre ou code qui change d'onglet : la page glisse jusqu'à lui (en poussant les autres).
    LaunchedEffect(tabIndex) {
        if (pager.settledPage != tabIndex || pager.currentPage != tabIndex) {
            pager.animateScrollToPage(tabIndex,
                animationSpec = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.86f, stiffness = 380f))
        }
    }
    // Glissement du doigt terminé : l'onglet suit la page posée.
    LaunchedEffect(pager) {
        androidx.compose.runtime.snapshotFlow { pager.isScrollInProgress to pager.settledPage }
            .collect { (moving, page) -> if (!moving) tabIndex = page }
    }
    val top = stack.last()
    val push: (Route) -> Unit = { stack.add(it) }
    val pop: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    val inbox by hub.inbox.collectAsStateWithLifecycle()
    val graph by hub.friends.collectAsStateWithLifecycle()
    val typing by hub.typing.collectAsStateWithLifecycle()
    val members by hub.members.collectAsStateWithLifecycle()
    val unreadNotices by hub.unreadNotices.collectAsStateWithLifecycle()
    val ring by hub.incomingRing.collectAsStateWithLifecycle()
    if (top is Route.Chat) {
        com.example.mymatchapp.ui.components.CaptureEffect(ring == null) { social.reportCapture(top.peer) }
    }
    val balance by hub.balance.collectAsStateWithLifecycle()
    val encounters by social.encounters.collectAsStateWithLifecycle()
    val notices by social.notices.collectAsStateWithLifecycle()
    val busy by social.busy.collectAsStateWithLifecycle()

    // Temps réel en pause pendant la vidéo (aucun refresh HTTP parallèle). Le premier plan est
    // piloté par MainActivity (onStart/onStop), indépendamment des recompositions.
    val inVideo = top is Route.DirectVideo
    LaunchedEffect(inVideo) { hub.setPaused(inVideo) }
    val astral = com.example.mymatchapp.ui.astral.rememberSky(me.id, inVideo || top is Route.OutgoingCall)

    // Onglet Messages à l'écran : pas d'alerte système pour les nouveaux messages.
    DisposableEffect(top == Route.Notifications) {
        social.noticesVisible = top == Route.Notifications
        onDispose { social.noticesVisible = false }
    }
    val inboxShown = top == Route.Tabs && tabIndex == Tab.Messages.ordinal
    DisposableEffect(inboxShown) {
        hub.inboxVisible = inboxShown
        onDispose { hub.inboxVisible = false }
    }

    // Sonnerie affichée : on vérifie régulièrement qu'elle n'a pas été annulée par l'appelant.
    LaunchedEffect(ring?.id) {
        while (ring != null) {
            delay(3.seconds)
            runCatching { hub.refreshRing() }.onFailure { hub.expireRing() }
        }
    }

    // Alerte touchée : ouvrir la conversation au message visé (au-dessus des onglets, sans doublon).
    // Pendant une vidéo, la demande attend la fin de l'appel au lieu d'être perdue.
    val openRequest by hub.openRequest.collectAsStateWithLifecycle()
    LaunchedEffect(openRequest, inVideo) {
        val target = openRequest ?: return@LaunchedEffect
        if (inVideo) return@LaunchedEffect
        astral.panel = false
        hub.consumed(target)
        if (target.account != me.id) return@LaunchedEffect
        val route = Route.Chat(target.peer, target.messageId)
        if (top != route) {
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
            stack.add(route)
        }
    }

    // Android 13+ : les alertes système nécessitent l'autorisation, demandée une fois connecté.
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(finishTutorial == null) {
        if (finishTutorial == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val scope = rememberCoroutineScope()
    var resolvingNotice by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(astral,hub) {
        hub.events.collect { event ->
            when (event) {
                com.example.mymatchapp.data.social.LiveEvent.Message -> astral.react("mail")
                else -> Unit
            }
        }
    }
    LaunchedEffect(astral,hub) {
        hub.matches.collect { astral.queued = astral.queued + com.example.mymatchapp.ui.astral.Tips.match(it.peer, it.name) }
    }
    LaunchedEffect(hub) { hub.captureAlerts.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) { social.toasts.collect { snackbar.showSnackbar(it) } }

    BackHandler(enabled = stack.size > 1, onBack = pop)
    BackHandler(enabled = stack.size == 1 && tabIndex != 0) { tabIndex = 0 }

    val unreadMessages = inbox.orEmpty().sumOf { it.unread }
    val friendCards = graph.friends.mapNotNull(members::get)
    var depth by remember { mutableIntStateOf(stack.size) }

    Box(modifier.fillMaxSize().dimPetOnScroll(astral)) {
        androidx.compose.runtime.CompositionLocalProvider(com.example.mymatchapp.ui.astral.LocalSky provides astral) {
        AnimatedContent(
            targetState = top,
            transitionSpec = {
                val forward = stack.size >= depth
                depth = stack.size
                val dir = if (forward) 1 else -1
                (slideInHorizontally { it / 3 * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 * dir } + fadeOut())
            },
            contentKey = { it.toString() },
            label = "route",
        ) { route ->
            val safe = Modifier.fillMaxSize().safeDrawingPadding()
            when (route) {
                Route.Gallery -> LaunchedEffect(Unit) { tabIndex = Tab.Profile.ordinal; pop() }
                Route.Selfie -> if (top == Route.Selfie) {
                    com.example.mymatchapp.ui.selfie.SelfieScreen(
                        me.id, pop, onRefreshMe, safe, !me.photoUrl.isNullOrBlank(), me.photoMatched,
                        onAddPhoto = {
                            tabIndex = Tab.Profile.ordinal
                            while (stack.size > 1) stack.removeAt(stack.lastIndex)
                        },
                    )
                }
                Route.Tutorial -> TutorialScreen(onFinish = pop, modifier = safe, replay = true)
                Route.Tabs -> if (finishTutorial != null) {
                    TutorialScreen(finishTutorial, safe)
                } else Box(Modifier.fillMaxSize()) {
                    // La barre flotte au-dessus des onglets : le contenu défile dessous, sans ligne de coupe.
                    val barInset = com.example.mymatchapp.ui.shell.tabBarInset()
                    // Anti-capture de Messages : actif dès que la page est visible ou qu'un glissement peut la révéler,
                    // mais pas quand le pager la prépare hors écran (Matching, Amis et Profil restent capturables).
                    val inboxSecure by remember {
                        androidx.compose.runtime.derivedStateOf {
                            val messages = Tab.Messages.ordinal
                            val settled = pager.settledPage
                            val target = pager.targetPage
                            // Depuis Matching, Messages ou Amis, tout glissement peut montrer Messages dès le premier pixel ;
                            // depuis Profil, seulement un saut vers Matching ou Messages (il traverse la page).
                            settled == messages ||
                                pager.layoutInfo.visiblePagesInfo.any { it.index == messages } ||
                                pager.isScrollInProgress && (settled <= Tab.Friends.ordinal || minOf(target, pager.currentPage) <= messages)
                        }
                    }
                    Box(
                        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                    ) { androidx.compose.runtime.CompositionLocalProvider(LocalTabBarInset provides barInset) {
                        // Onglets côte à côte : la nouvelle page pousse l'ancienne et suit le doigt. Pas de glissement
                        // depuis Matching (les cartes s'y balaient déjà) ; on y revient en glissant depuis Messages.
                        androidx.compose.foundation.pager.HorizontalPager(
                            state = pager,
                            userScrollEnabled = pager.settledPage != Tab.Matching.ordinal,
                            flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(
                                pager, snapAnimationSpec = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.82f, stiffness = 420f),
                            ),
                            key = { it },
                            modifier = Modifier.fillMaxSize().edgeBump(pager, androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) { if (pager.settledPage != Tab.Matching.ordinal) astral.bump() },
                        ) { page ->
                            when (Tab.entries[page]) {
                                Tab.Matching -> Column(Modifier.fillMaxSize().padding(bottom = barInset), horizontalAlignment = Alignment.CenterHorizontally) {
                                    HomeHeader(
                                        me = me,
                                        action = action,
                                        onSendCode = onSendCode,
                                        onConfirmCode = onConfirmCode,
                                        onRefresh = onRefreshMe,
                                        onOpenNotifications = { push(Route.Notifications) },
                                        onSelfie = {
                                            if (me.photoUrl.isNullOrBlank()) tabIndex = Tab.Profile.ordinal
                                            else push(Route.Selfie)
                                        },
                                        onOpenAccount = { push(Route.Account) },
                                        unreadNotices = unreadNotices,
                                        balance = balance,
                                    )
                                    Box(Modifier.weight(1f)) {
                                        com.example.mymatchapp.ui.matching.MatchingScreen(
                                            me = me,
                                            onGallery = { tabIndex = Tab.Profile.ordinal },
                                            onChat = { push(Route.Chat(it)) },
                                            refresh = social::refreshFriends,
                                            report = social::report,
                                            block = { social.blockFromMatching(it) },
                                            onKindred = { card, name -> astral.kindred(card, name) },
                                        )
                                    }
                                }
                                Tab.Messages -> InboxScreen(
                                    inbox = inbox,
                                    friends = friendCards,
                                    myId = me.id,
                                    onRefresh = { hub.refreshFriends(); hub.refreshInbox() },
                                    onOpen = { push(Route.Chat(it)) },
                                    onClear = social::clearConversation,
                                    onMute = social::muteConversation,
                                    onBlock = social::block,
                                    onReport = social::report,
                                    busy = busy,
                                    secure = inboxSecure,
                                    typing = typing.keys,
                                )
                                Tab.Friends -> FriendsScreen(
                                    graph = graph,
                                    members = members,
                                    encounters = encounters,
                                    busy = busy,
                                    search = { com.example.mymatchapp.ui.matching.ContactSearch(me.id, social::refreshFriends) },
                                    onLoadEncounters = social::loadEncounters,
                                    onMessage = { push(Route.Chat(it)) },
                                    onCall = { push(if (me.selfiePassed) Route.OutgoingCall(it) else Route.Selfie) },
                                    onVoiceCall = { push(if (me.selfiePassed) Route.OutgoingCall(it, voice = true) else Route.Selfie) },
                                    onAnswer = { peer, accept ->
                                        social.answer(peer, accept) {
                                            if (!astral.paused && astral.sky?.state?.hidden == false)
                                                astral.invitation(accept, members[peer]?.username)
                                        }
                                    },
                                    onCancel = social::remove,
                                    onFavorite = social::toggleFavorite,
                                    onFilterEncounters = social::setEncounterFilter,
                                    onMoreEncounters = social::loadMoreEncounters,
                                )
                                Tab.Profile -> ProfileScreen(
                                    me = me,
                                    onMeChanged = onRefreshMe,
                                    onLogout = {
                                        images?.clear()
                                        onLogout()
                                    },
                                    onOpenAccount = { push(Route.Account) },
                                    onOpenSecurity = { push(Route.Security) },
                                    onOpenBlocked = { push(Route.Blocked) },
                                    onTutorial = { push(Route.Tutorial) },
                                    onSelfie = { push(Route.Selfie) },
                                )
                            }
                        }
                    } }
                    MatchoNavBar(
                        destinations = listOf(
                            NavDestination(stringResource(Tab.Matching.label)) {
                                Icon(if (it) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null)
                            },
                            NavDestination(stringResource(Tab.Messages.label), badge = unreadMessages) { MessagesNavIcon(it) },
                            NavDestination(stringResource(Tab.Friends.label), badge = graph.incoming.size.toLong()) { FriendsNavIcon(it) },
                            NavDestination(stringResource(Tab.Profile.label)) { ProfileNavIcon(me.username, me.photoUrl, it) },
                        ),
                        selectedIndex = pager.currentPage,
                        onSelect = { tabIndex = it },
                        // Pastille entraînée par le doigt pendant le glissement.
                        drift = { pager.currentPageOffsetFraction },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }

                // Fond à motifs sur tout l'écran, barres système comprises.
                is Route.Chat -> Box(Modifier.fillMaxSize()) {
                    ChatBackdrop()
                    ChatScreen(
                        peerId = route.peer,
                        isFriend = route.peer in graph.friends,
                        focusMessage = route.focus,
                        onSelfie = if (me.selfiePassed) null else ({ push(Route.Selfie) }),
                        onBack = pop,
                        onVideoCall = { push(if (me.selfiePassed) Route.OutgoingCall(it) else Route.Selfie) },
                        onVoiceCall = { push(if (me.selfiePassed) Route.OutgoingCall(it, voice = true) else Route.Selfie) },
                        onBlock = social::block,
                        onReport = social::report,
                        onRemoveFriend = social::remove,
                        modifier = safe,
                    )
                }

                Route.Notifications -> NotificationsScreen(
                    state = notices,
                    members = members,
                    onLoad = social::loadNotices,
                    onLoadOlder = social::loadOlderNotices,
                    onBack = pop,
                    onOpen = { notice ->
                        when (notice.kind) {
                            "MATCH", "CAPTURE" -> notice.resourceId?.toLongOrNull()?.let { stack[stack.lastIndex] = Route.Chat(it) }
                            "REACTION" -> notice.reaction?.let {
                                stack[stack.lastIndex] = Route.Chat(it.member, it.messageId)
                            } ?: social.toast(AppText.get(R.string.notice_reaction_gone))
                            "FRIEND" -> { tabIndex = Tab.Friends.ordinal; pop() }
                            // Message précis : retrouver l'expéditeur, puis ouvrir la conversation sur ce message.
                            "MESSAGE" -> {
                                val id = notice.resourceId?.toLongOrNull()
                                if (id == null) {
                                    tabIndex = Tab.Messages.ordinal; pop()
                                } else if (!resolvingNotice) {
                                    resolvingNotice = true
                                    scope.launch {
                                        try {
                                            val peer = social.senderOf(id)
                                            if (peer != null && stack.lastOrNull() == Route.Notifications) {
                                                stack[stack.lastIndex] = Route.Chat(peer, id)
                                            }
                                        } finally {
                                            resolvingNotice = false
                                        }
                                    }
                                }
                            }
                            "CALL" -> social.toast(AppText.get(R.string.notice_call_ended))
                        }
                    },
                    modifier = safe,
                )

                is Route.OutgoingCall -> OutgoingCallScreen(
                    peerId = route.peer,
                    peer = members[route.peer],
                    onConnected = { match -> stack[stack.lastIndex] = Route.DirectVideo(match.room, route.peer, route.voice || match.voice) },
                    onClose = pop,
                    voice = route.voice,
                )

                is Route.DirectVideo -> VideoScreen(
                    onExit = pop,
                    directRoom = route.room,
                    directPeer = members[route.peer],
                    voice = route.voice,
                )

                Route.Account -> AccountScreen(me = me, onBack = pop, onSaved = onRefreshMe, modifier = safe)
                Route.Security -> SecurityScreen(onBack = pop, modifier = safe)
                Route.Blocked -> BlockedScreen(onBack = pop, modifier = safe)
            }
        }

        }
        // Glissement entre onglets transmis à la mascotte (regard et tangage), 0 au repos.
        LaunchedEffect(pager) {
            androidx.compose.runtime.snapshotFlow {
                if (pager.isScrollInProgress) (pager.currentPage - pager.settledPage + pager.currentPageOffsetFraction).coerceIn(-1f, 1f) else 0f
            }.collect { astral.swipe = it }
        }
        if (ring == null && finishTutorial == null && (top == Route.Tabs || top is Route.Chat || top == Route.Notifications)) {
            com.example.mymatchapp.ui.astral.AstralDock(astral, me.id, inbox.orEmpty().filterNot { it.muted }.sumOf { it.unread }.toInt(),
                if (top == Route.Tabs) tabIndex else if (top is Route.Chat) -1 else -2,
                inbox = inbox.orEmpty(), openPeer = (top as? Route.Chat)?.peer,
                friendsOnline = friendCards.count { it.online == true },
                name = me.firstName?.takeIf { it.isNotBlank() } ?: me.username,
                ideas = remember(me.bio, me.photoUrl, friendCards, inbox, graph.friends) {
                    val today = java.util.Calendar.getInstance().let { it.get(java.util.Calendar.YEAR) * 1000L + it.get(java.util.Calendar.DAY_OF_YEAR) }
                    com.example.mymatchapp.ui.astral.Tips.ideas(today,
                        bioMissing = me.bio.isNullOrBlank(), photoMissing = me.photoUrl.isNullOrBlank(),
                        online = friendCards.filter { it.online == true }.map { it.username },
                        gift = inbox.orEmpty().firstOrNull { it.peer in graph.friends && !it.muted }
                            ?.let { item -> item.card?.username?.let { item.peer to it } })
                },
                onTip = { target ->
                    if (target is com.example.mymatchapp.ui.astral.TipTarget.Chat) push(Route.Chat(target.peer))
                    if (target is com.example.mymatchapp.ui.astral.TipTarget.Tab) {
                        while (stack.size > 1) stack.removeAt(stack.lastIndex)
                        tabIndex = target.index.coerceIn(0, Tab.entries.lastIndex)
                    }
                })
        }
        // Sonnerie entrante par-dessus tout (sauf pendant une vidéo ou un appel sortant).
        SocialMoments(astral, me, graph, hub.friendMoments, members,
            top == Route.Tabs && ring == null && finishTutorial == null, inVideo) { peer ->
            if (peer == null) tabIndex = Tab.Friends.ordinal else push(Route.Chat(peer))
        }
        if (top == Route.Tabs && ring == null && finishTutorial == null && astral.sky?.state?.explainSharing == true) {
            com.example.mymatchapp.ui.astral.SharingNotice(astral)
        }
        val incoming = ring
        AnimatedVisibility(
            visible = incoming != null && !inVideo && top !is Route.OutgoingCall,
            enter = fadeIn() + scaleIn(initialScale = 1.08f),
            exit = fadeOut() + scaleOut(targetScale = 0.95f),
        ) {
            val last = remember { mutableListOf(incoming) }
            if (incoming != null) last[0] = incoming
            if (incoming != null && !incoming.ringing) {
                val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
                LaunchedEffect(incoming.id, lifecycle) {
                    lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                        while (true) {
                            try {
                                social.confirmRinging(incoming.id)
                                break
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                delay(2.seconds)
                            }
                        }
                    }
                }
            }
            last[0]?.let { current ->
                IncomingCallOverlay(
                    caller = members[current.caller],
                    onAccept = { social.acceptRing(current) { match -> push(Route.DirectVideo(match.room, match.peer, current.voice || match.voice)) } },
                    onDecline = { social.declineRing(current) },
                    voice = current.voice,
                )
            }
        }

        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().windowInsetsPadding(WindowInsets(bottom = 80.dp)),
        )
    }
}

/**
 * Signale un glissement qui pousse au-delà du premier ou du dernier onglet (~48 dp), une fois par geste.
 * Observe les pointeurs sans les consommer : le pager garde la main sur le défilement.
 */
private fun Modifier.edgeBump(pager: androidx.compose.foundation.pager.PagerState, rtl: Boolean, onBump: () -> Unit): Modifier =
    pointerInput(pager, rtl) {
        val threshold = 48.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var travel = 0f
            var climb = 0f
            var fired = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                travel += change.position.x - change.previousPosition.x
                climb += kotlin.math.abs(change.position.y - change.previousPosition.y)
                val forward = if (rtl) travel > 0 else travel < 0
                val atEnd = if (forward) !pager.canScrollForward else !pager.canScrollBackward
                if (!fired && atEnd && kotlin.math.abs(travel) > threshold && kotlin.math.abs(travel) > climb * 1.5f) { fired = true; onBump() }
            }
        }
    }
