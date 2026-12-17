package com.example.mymatchapp.ui.shell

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
import com.example.mymatchapp.ui.chat.InboxScreen
import com.example.mymatchapp.ui.components.LocalPrivateImages
import com.example.mymatchapp.ui.friends.FriendsScreen
import com.example.mymatchapp.ui.home.HomeScreen
import com.example.mymatchapp.ui.notifications.NotificationsScreen
import com.example.mymatchapp.ui.profile.ProfileScreen
import com.example.mymatchapp.ui.settings.AccountScreen
import com.example.mymatchapp.ui.settings.BlockedScreen
import com.example.mymatchapp.ui.settings.SecurityScreen
import com.example.mymatchapp.ui.social.SocialViewModel
import com.example.mymatchapp.ui.video.VideoScreen
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.seconds

/** Destinations empilées au-dessus des onglets. */
@Serializable
sealed interface Route {
    @Serializable data object Tabs : Route
    @Serializable data class Chat(val peer: Long) : Route
    @Serializable data object Notifications : Route
    @Serializable data object RandomVideo : Route
    @Serializable data class OutgoingCall(val peer: Long) : Route
    @Serializable data class DirectVideo(val room: String, val peer: Long) : Route
    @Serializable data object Account : Route
    @Serializable data object Security : Route
    @Serializable data object Blocked : Route
}

private enum class Tab(val label: String) {
    Discover("Rencontrer"),
    Messages("Messages"),
    Friends("Amis"),
    Profile("Profil"),
}

/** Pile de navigation survivant à la recréation (rotation, mort du processus). */
private val RouteStackSaver = listSaver<SnapshotStateList<Route>, String>(
    save = { stack -> stack.map { ApiJson.encodeToString(Route.serializer(), it) } },
    restore = { saved -> mutableStateListOf<Route>().apply { saved.forEach { add(ApiJson.decodeFromString(Route.serializer(), it)) } } },
)

/**
 * Application connectée : 4 onglets (Rencontrer, Messages, Amis, Profil) et une pile d'écrans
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
) {
    val social: SocialViewModel = viewModel(factory = SocialViewModel.Factory)
    val hub = social.hub
    val images = LocalPrivateImages.current

    val stack = rememberSaveable(saver = RouteStackSaver) { mutableStateListOf<Route>(Route.Tabs) }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val top = stack.last()
    val push: (Route) -> Unit = { stack.add(it) }
    val pop: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    val inbox by hub.inbox.collectAsStateWithLifecycle()
    val graph by hub.friends.collectAsStateWithLifecycle()
    val members by hub.members.collectAsStateWithLifecycle()
    val unreadNotices by hub.unreadNotices.collectAsStateWithLifecycle()
    val ring by hub.incomingRing.collectAsStateWithLifecycle()
    val balance by hub.balance.collectAsStateWithLifecycle()
    val encounters by social.encounters.collectAsStateWithLifecycle()
    val notices by social.notices.collectAsStateWithLifecycle()
    val busy by social.busy.collectAsStateWithLifecycle()

    // Temps réel en pause pendant la vidéo (aucun refresh HTTP parallèle). Le premier plan est
    // piloté par MainActivity (onStart/onStop), indépendamment des recompositions.
    val inVideo = top is Route.RandomVideo || top is Route.DirectVideo
    LaunchedEffect(inVideo) { hub.setPaused(inVideo) }

    // Onglet Messages à l'écran : pas d'alerte système pour les nouveaux messages.
    val inboxShown = top == Route.Tabs && tabIndex == Tab.Messages.ordinal
    DisposableEffect(inboxShown) {
        hub.inboxVisible = inboxShown
        onDispose { hub.inboxVisible = false }
    }

    // Sonnerie affichée : on vérifie régulièrement qu'elle n'a pas été annulée par l'appelant.
    LaunchedEffect(ring?.id) {
        while (ring != null) {
            delay(3.seconds)
            runCatching { hub.refreshRing() }
        }
    }

    // Alerte touchée : ouvrir la conversation (au-dessus des onglets, sans doublon).
    val openRequest by hub.openRequest.collectAsStateWithLifecycle()
    LaunchedEffect(openRequest) {
        val peer = openRequest ?: return@LaunchedEffect
        hub.requestOpen(null)
        if (!inVideo && top != Route.Chat(peer)) {
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
            stack.add(Route.Chat(peer))
        }
    }

    // Android 13+ : les alertes système nécessitent l'autorisation, demandée une fois connecté.
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { social.toasts.collect { snackbar.showSnackbar(it) } }

    BackHandler(enabled = stack.size > 1, onBack = pop)
    BackHandler(enabled = stack.size == 1 && tabIndex != 0) { tabIndex = 0 }

    val unreadMessages = inbox.orEmpty().sumOf { it.unread }
    val friendCards = graph.friends.mapNotNull(members::get)
    var depth by remember { mutableIntStateOf(stack.size) }

    Box(modifier.fillMaxSize()) {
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
                Route.Tabs -> Column(Modifier.fillMaxSize()) {
                    Box(
                        Modifier.weight(1f).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                    ) {
                        AnimatedContent(
                            targetState = Tab.entries[tabIndex],
                            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith fadeOut() },
                            label = "tab",
                        ) { tab ->
                            when (tab) {
                                Tab.Discover -> HomeScreen(
                                    me = me,
                                    action = action,
                                    onSendCode = onSendCode,
                                    onConfirmCode = onConfirmCode,
                                    onRefresh = onRefreshMe,
                                    onStartVideo = { push(Route.RandomVideo) },
                                    onOpenAccount = { push(Route.Account) },
                                    onOpenNotifications = { push(Route.Notifications) },
                                    unreadNotices = unreadNotices,
                                    balance = balance,
                                )
                                Tab.Messages -> InboxScreen(
                                    inbox = inbox,
                                    friends = friendCards,
                                    myId = me.id,
                                    onRefresh = { hub.refreshFriends(); hub.refreshInbox() },
                                    onOpen = { push(Route.Chat(it)) },
                                )
                                Tab.Friends -> FriendsScreen(
                                    graph = graph,
                                    members = members,
                                    encounters = encounters,
                                    busy = busy,
                                    onLoadEncounters = social::loadEncounters,
                                    onMessage = { push(Route.Chat(it)) },
                                    onCall = { push(Route.OutgoingCall(it)) },
                                    onAnswer = social::answer,
                                    onCancel = social::remove,
                                    onInvite = social::invite,
                                    onLike = social::likeEncounter,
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
                                )
                            }
                        }
                    }
                    MatchoNavBar(
                        destinations = listOf(
                            NavDestination(Tab.Discover.label) { DiscoverNavIcon(it) },
                            NavDestination(Tab.Messages.label, badge = unreadMessages) { MessagesNavIcon(it) },
                            NavDestination(Tab.Friends.label, badge = graph.incoming.size.toLong()) { FriendsNavIcon(it) },
                            NavDestination(Tab.Profile.label) { ProfileNavIcon(me.username, me.photoUrl, it) },
                        ),
                        selectedIndex = tabIndex,
                        onSelect = { tabIndex = it },
                    )
                }

                is Route.Chat -> ChatScreen(
                    peerId = route.peer,
                    onBack = pop,
                    onVideoCall = { push(Route.OutgoingCall(it)) },
                    onBlock = social::block,
                    onReport = social::report,
                    onRemoveFriend = social::remove,
                    modifier = safe,
                )

                Route.Notifications -> NotificationsScreen(
                    state = notices,
                    members = members,
                    onLoad = social::loadNotices,
                    onLoadOlder = social::loadOlderNotices,
                    onBack = pop,
                    onOpen = { notice ->
                        when (notice.kind) {
                            "MATCH" -> notice.resourceId?.toLongOrNull()?.let { stack[stack.lastIndex] = Route.Chat(it) }
                            "FRIEND" -> { tabIndex = Tab.Friends.ordinal; pop() }
                            "MESSAGE" -> { tabIndex = Tab.Messages.ordinal; pop() }
                            "CALL" -> social.toast("Cet appel est terminé.")
                        }
                    },
                    modifier = safe,
                )

                Route.RandomVideo -> {
                    if (!me.videoAllowed) {
                        LaunchedEffect(Unit) { pop() }
                    } else {
                        VideoScreen(onExit = {
                            pop()
                            onRefreshMe()
                        })
                    }
                }

                is Route.OutgoingCall -> OutgoingCallScreen(
                    peerId = route.peer,
                    peer = members[route.peer],
                    onConnected = { match -> stack[stack.lastIndex] = Route.DirectVideo(match.room, route.peer) },
                    onClose = pop,
                )

                is Route.DirectVideo -> VideoScreen(
                    onExit = pop,
                    directRoom = route.room,
                    directPeer = members[route.peer],
                )

                Route.Account -> AccountScreen(me = me, onBack = pop, onSaved = onRefreshMe, modifier = safe)
                Route.Security -> SecurityScreen(onBack = pop, modifier = safe)
                Route.Blocked -> BlockedScreen(onBack = pop, modifier = safe)
            }
        }

        // Sonnerie entrante par-dessus tout (sauf pendant une vidéo ou un appel sortant).
        val incoming = ring
        AnimatedVisibility(
            visible = incoming != null && !inVideo && top !is Route.OutgoingCall,
            enter = fadeIn() + scaleIn(initialScale = 1.08f),
            exit = fadeOut() + scaleOut(targetScale = 0.95f),
        ) {
            val last = remember { mutableListOf(incoming) }
            if (incoming != null) last[0] = incoming
            last[0]?.let { current ->
                IncomingCallOverlay(
                    caller = members[current.caller],
                    onAccept = { social.acceptRing(current) { match -> push(Route.DirectVideo(match.room, match.peer)) } },
                    onDecline = { social.declineRing(current) },
                )
            }
        }

        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().windowInsetsPadding(WindowInsets(bottom = 80.dp)),
        )
    }
}
