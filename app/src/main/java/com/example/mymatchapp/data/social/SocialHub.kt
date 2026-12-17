package com.example.mymatchapp.data.social

import com.example.mymatchapp.data.api.ApiException
import com.example.mymatchapp.data.api.MatchoApi
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.auth.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

/** Une ligne de la boîte de réception, prête à afficher. */
data class InboxItem(
    val peer: Long,
    val card: MemberCard?,
    val last: DirectMessage?,
    val unread: Long,
)

/** Événements temps réel (SSE) : le serveur envoie seulement le nom, il faut recharger la ressource. */
enum class LiveEvent { Ready, Message, Friend, Match, Call, Translation }

/** Alerte système à afficher (réglage « Recevoir les alertes »). */
sealed interface Alert {
    val peer: Long
    val name: String
    data class Message(override val peer: Long, override val name: String, val preview: String) : Alert
    data class FriendRequest(override val peer: Long, override val name: String) : Alert
    data class Match(override val peer: Long, override val name: String) : Alert
    data class Call(override val peer: Long, override val name: String) : Alert
}

/**
 * Cœur social de l'application, partagé par tous les écrans :
 * - flux SSE /api/messages/events (reconnexion automatique, 60 s max par connexion) ;
 * - présence (PUT toutes les 20 s au premier plan, DELETE en arrière-plan) ;
 * - caches des fiches membres, de la boîte de réception, des amis, des alertes et de la sonnerie.
 *
 * Mis en pause pendant un appel vidéo : aucun appel HTTP ne doit pouvoir y déclencher
 * un renouvellement du JWT (cela couperait la socket vidéo).
 */
class SocialHub(
    private val api: MatchoApi,
    private val session: SessionManager,
    private val scope: CoroutineScope,
) {
    private val _members = MutableStateFlow<Map<Long, MemberCard>>(emptyMap())
    val members: StateFlow<Map<Long, MemberCard>> = _members.asStateFlow()

    private val _inbox = MutableStateFlow<List<InboxItem>?>(null)
    val inbox: StateFlow<List<InboxItem>?> = _inbox.asStateFlow()

    private val _friends = MutableStateFlow(FriendGraph())
    val friends: StateFlow<FriendGraph> = _friends.asStateFlow()

    private val _unreadNotices = MutableStateFlow(0L)
    val unreadNotices: StateFlow<Long> = _unreadNotices.asStateFlow()

    /** Sonnerie reçue (je suis le destinataire), null sinon. */
    private val _incomingRing = MutableStateFlow<Ring?>(null)
    val incomingRing: StateFlow<Ring?> = _incomingRing.asStateFlow()

    private val _balance = MutableStateFlow<Int?>(null)
    val balance: StateFlow<Int?> = _balance.asStateFlow()

    private val _events = MutableSharedFlow<LiveEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<LiveEvent> = _events.asSharedFlow()

    /** Pair dont la conversation est affichée à l'écran (pas d'alerte pour ses messages). */
    @Volatile var openConversation: Long? = null

    /** Onglet « Messages » affiché : la boîte se met à jour sous les yeux, pas d'alerte message. */
    @Volatile var inboxVisible = false

    /** Affichage des alertes système (branché par l'application), et retrait quand c'est lu. */
    @Volatile var alertSink: ((Alert) -> Unit)? = null
    @Volatile var alertCancel: ((Long) -> Unit)? = null

    /** Réglage « Recevoir les alertes » (chargé depuis /api/preferences). */
    @Volatile var alertsEnabled = true

    /** Ouverture demandée depuis une alerte touchée : conversation à afficher. */
    private val _openRequest = MutableStateFlow<Long?>(null)
    val openRequest: StateFlow<Long?> = _openRequest.asStateFlow()
    fun requestOpen(peer: Long?) { _openRequest.value = peer }

    // Pas d'alerte pour ce qui existait déjà au premier chargement.
    @Volatile private var inboxPrimed = false
    @Volatile private var friendsPrimed = false

    private val sseHttp = api.http.newBuilder().readTimeout(90, TimeUnit.SECONDS).build()
    private var liveJob: Job? = null
    private var presenceJob: Job? = null
    private val inboxLock = Mutex()
    private var foreground = false
    private var paused = false

    val myId: Long get() = session.tokens.value?.userId ?: 0

    init {
        // Déconnexion (ou session révoquée) : on coupe tout.
        scope.launch {
            session.tokens.collect { tokens ->
                if (tokens == null) reset() else reconcile()
            }
        }
    }

    // --- Cycle de vie --------------------------------------------------------------------------

    fun setForeground(value: Boolean) {
        foreground = value
        reconcile()
    }

    fun setPaused(value: Boolean) {
        paused = value
        reconcile()
    }

    /** Déconnexion : tout oublier. */
    @Synchronized
    fun reset() {
        paused = false
        liveJob?.cancel()
        liveJob = null
        presenceJob?.cancel()
        presenceJob = null
        inboxPrimed = false
        friendsPrimed = false
        alertsEnabled = true
        _members.value = emptyMap()
        _inbox.value = null
        _friends.value = FriendGraph()
        _unreadNotices.value = 0
        _incomingRing.value = null
        _balance.value = null
        readThrough.clear()
    }

    /**
     * Flux SSE : actif tant que la session existe, y compris en arrière-plan (tant que le système garde
     * le processus), pour afficher les alertes. Présence : seulement au premier plan.
     * Les deux sont suspendus pendant la vidéo.
     */
    @Synchronized
    private fun reconcile() {
        val signedIn = session.tokens.value != null
        val live = signedIn && !paused
        if (live && liveJob?.isActive != true) {
            liveJob = scope.launch { runLive() }
        } else if (!live && liveJob != null) {
            liveJob?.cancel()
            liveJob = null
        }
        val present = signedIn && !paused && foreground
        if (present && presenceJob?.isActive != true) {
            presenceJob = scope.launch { presenceLoop() }
        } else if (!present && presenceJob != null) {
            presenceJob?.cancel()
            presenceJob = null
            if (!paused && signedIn) scope.launch { runCatching { api.goOffline() } }
        }
    }

    private suspend fun runLive() = coroutineScope {
        var backoff = 0
        var first = true
        while (isActive && session.tokens.value != null) {
            try {
                // Premier passage : tout charger (et rafraîchir le JWT par HTTP s'il a expiré).
                if (first) refreshAll()
                first = false
                listen()
                backoff = 0 // fermeture normale (60 s max) : reconnexion immédiate
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // JWT périmé : un appel HTTP le renouvelle (SessionManager), puis on rouvre le flux.
                if (e.code == 401) runCatching { api.heartbeat() }
                backoff = (backoff + 2).coerceAtMost(15)
            } catch (_: Exception) {
                // Réseau coupé ou serveur redémarré : nouvelle tentative avec attente croissante.
                backoff = (backoff + 2).coerceAtMost(15)
            }
            delay((backoff.coerceAtLeast(1)).seconds)
        }
    }

    /**
     * Ma présence (PUT toutes les 20 s) et celle de mes amis : le serveur ne pousse aucun changement
     * de présence, on relit donc leurs fiches toutes les 40 s (point vert à jour).
     */
    private suspend fun presenceLoop() {
        var tick = 0
        while (true) {
            runCatching { api.heartbeat() }
            if (tick++ % 2 == 1) runCatching { cards(_friends.value.friends, force = true) }
            delay(20.seconds)
        }
    }

    /** Écoute une connexion SSE jusqu'à sa fermeture par le serveur (60 s max). */
    private suspend fun listen() {
        val jwt = api.currentJwt() ?: throw ApiException(401)
        val request = Request.Builder()
            .url(api.url("/api/messages/events"))
            .header("Authorization", "Bearer $jwt")
            .header("Accept", "text/event-stream")
            .build()
        callbackFlow {
            val source = EventSources.createFactory(sseHttp).newEventSource(request, object : EventSourceListener() {
                override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                    trySend(type)
                }

                override fun onClosed(eventSource: EventSource) {
                    close()
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    close(if (response != null && response.code != 200) ApiException(response.code) else t)
                }
            })
            awaitClose { source.cancel() }
        }.collect { type -> onLiveEvent(type) }
    }

    private fun onLiveEvent(type: String?) {
        val event = when (type) {
            "ready" -> LiveEvent.Ready
            "message" -> LiveEvent.Message
            "friend" -> LiveEvent.Friend
            "match" -> LiveEvent.Match
            "call" -> LiveEvent.Call
            "translation" -> LiveEvent.Translation
            else -> return
        }
        _events.tryEmit(event)
        scope.launch {
            runCatching {
                when (event) {
                    LiveEvent.Ready -> {
                        refreshInbox(); refreshNotices()
                    }
                    LiveEvent.Message, LiveEvent.Translation -> {
                        refreshInbox(); refreshNotices()
                    }
                    LiveEvent.Friend, LiveEvent.Match -> {
                        refreshFriends(); refreshNotices()
                    }
                    LiveEvent.Call -> {
                        refreshRing(); refreshNotices()
                    }
                }
            }
        }
    }

    // --- Chargements ---------------------------------------------------------------------------

    suspend fun refreshAll() = coroutineScope {
        listOf(
            async { runCatching { alertsEnabled = api.preferences().notifications } },
            async { refreshFriends() },
            async { refreshInbox() },
            async { refreshNotices() },
            async { refreshRing() },
            async { refreshWallet() },
        ).awaitAll()
    }

    suspend fun refreshFriends() {
        val graph = api.friends()
        val before = _friends.value
        _friends.value = graph
        val cards = cards(graph.friends + graph.incoming + graph.outgoing, force = true)
        if (friendsPrimed) {
            (graph.incoming - before.incoming.toSet()).forEach { id ->
                alert(Alert.FriendRequest(id, cards[id]?.username ?: "Quelqu'un"))
            }
            // Nouvel ami sans invitation en cours de ma part ou de la sienne : like réciproque = match.
            (graph.friends - before.friends.toSet())
                .filter { it !in before.outgoing && it !in before.incoming }
                .forEach { id -> alert(Alert.Match(id, cards[id]?.username ?: "Quelqu'un")) }
        }
        friendsPrimed = true
    }

    private fun alert(alert: Alert) {
        if (!alertsEnabled) return
        // Conversation affichée au premier plan : le message est déjà sous les yeux.
        // Volet messagerie à l'écran (boîte ou une conversation) : rien à signaler par le système.
        if (alert is Alert.Message && foreground && (inboxVisible || openConversation != null)) return
        // Sonnerie au premier plan : l'écran d'appel entrant s'affiche déjà.
        if (alert is Alert.Call && foreground) return
        alertSink?.invoke(alert)
    }

    suspend fun refreshInbox() = inboxLock.withLock {
        val refs = api.conversations()
        cards(refs.map { it.peer })
        val previous = _inbox.value.orEmpty().associateBy { it.peer }
        val items = coroutineScope {
            refs.mapIndexed { index, ref ->
                async {
                    val old = previous[ref.peer]
                    // Aperçu du dernier message, rechargé seulement s'il a changé (20 premières lignes).
                    val last = when {
                        old?.last?.id == ref.lastId -> old.last
                        index < 20 -> runCatching { api.history(ref.peer).firstOrNull() }.getOrNull()
                        else -> null
                    }
                    val read = (readThrough[ref.peer] ?: -1) >= ref.lastId
                    InboxItem(ref.peer, _members.value[ref.peer], last, if (read) 0 else ref.unread)
                }
            }.awaitAll()
        }
        _inbox.value = items
        if (inboxPrimed) {
            items.forEach { item ->
                val last = item.last ?: return@forEach
                if (item.unread > (previous[item.peer]?.unread ?: 0) && last.sender != myId) {
                    alert(Alert.Message(item.peer, item.card?.username ?: "Nouveau message", alertPreview(last)))
                }
            }
        }
        inboxPrimed = true
    }

    private fun alertPreview(message: DirectMessage) = when (message.kind) {
        DirectMessage.PHOTO -> "📷 Photo"
        DirectMessage.GIF -> "🎞️ GIF"
        DirectMessage.VOICE -> "🎤 Message vocal"
        DirectMessage.GIFT -> "🎁 T'a envoyé un cadeau"
        else -> message.body.take(120)
    }

    suspend fun refreshNotices() {
        _unreadNotices.value = api.notifications().unread
    }

    fun setUnreadNotices(value: Long) {
        _unreadNotices.value = value
    }

    suspend fun refreshRing() {
        val ring = api.currentRing()
        val before = _incomingRing.value
        val incoming = ring?.takeIf { it.recipient == myId }
        _incomingRing.value = incoming
        val cards = ring?.let { cards(listOf(it.caller, it.recipient).filter { id -> id != myId }) }
        if (incoming != null && incoming.id != before?.id) {
            alert(Alert.Call(incoming.caller, cards?.get(incoming.caller)?.username ?: "Un ami"))
        }
        if (incoming == null && before != null) alertCancel?.invoke(-before.caller)
    }

    fun dismissRing() {
        _incomingRing.value = null
    }

    suspend fun refreshWallet() {
        _balance.value = api.wallet().balance
    }

    fun setBalance(value: Int) {
        _balance.value = value
    }

    /** Dernier message lu par conversation : un rechargement lancé avant la lecture ne remet pas le badge. */
    private val readThrough = java.util.concurrent.ConcurrentHashMap<Long, Long>()

    /** Marque localement une conversation comme lue (le serveur l'est déjà) jusqu'au message [through]. */
    fun markInboxRead(peer: Long, through: Long = Long.MAX_VALUE) {
        readThrough.merge(peer, through, ::maxOf)
        _inbox.update { list -> list?.map { if (it.peer == peer) it.copy(unread = 0) else it } }
        alertCancel?.invoke(peer)
    }

    /** Met à jour l'aperçu après un envoi, sans attendre le rechargement. */
    fun onSent(message: DirectMessage) {
        _inbox.update { list ->
            val current = list.orEmpty()
            val existing = current.firstOrNull { it.peer == message.recipient }
            val item = (existing ?: InboxItem(message.recipient, _members.value[message.recipient], null, 0)).copy(last = message)
            listOf(item) + current.filter { it.peer != message.recipient }
        }
    }

    /** Charge les fiches manquantes (par lots de 50). */
    suspend fun cards(ids: Collection<Long>, force: Boolean = false): Map<Long, MemberCard> {
        val known = _members.value
        val missing = ids.distinct().filter { force || it !in known }
        missing.chunked(50).forEach { chunk ->
            runCatching { api.members(chunk) }.onSuccess { cards ->
                _members.update { map -> map + cards.associateBy { it.id } }
            }
        }
        _inbox.update { list -> list?.map { it.copy(card = _members.value[it.peer] ?: it.card) } }
        return _members.value
    }

    fun putCard(card: MemberCard) = _members.update { it + (card.id to card) }
}
