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
import kotlinx.coroutines.flow.collectLatest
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
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

/** Une ligne de la boîte de réception, prête à afficher. */
data class InboxItem(
    val peer: Long,
    val card: MemberCard?,
    val last: DirectMessage?,
    val unread: Long,
    val muted: Boolean = false,
    val lastId: Long = last?.id ?: 0,
)

/** Événements temps réel (SSE) : le serveur envoie seulement le nom, il faut recharger la ressource. */
enum class LiveEvent { Ready, Message, Friend, Match, Call, Translation, Reaction, Capture, History, Typing }

/**
 * Mémoire des alertes déjà montrées, conservée hors du processus : une notification FCM qui relance
 * l'appli fermée affiche ce qui est arrivé depuis, sans répéter ce qui l'a déjà été.
 */
interface AlertLedger {
    /** Plus haut identifiant de message déjà signalé pour ce compte. */
    fun lastMessage(account: Long): Long
    fun setLastMessage(account: Long, id: Long)
    /** Invitations reçues et amis connus lors de la dernière lecture, null si jamais enregistré. */
    fun graph(account: Long): FriendGraph?
    fun setGraph(account: Long, graph: FriendGraph)

    /** Mémoire volatile (tests, aperçus). */
    class InMemory : AlertLedger {
        private val messages = java.util.concurrent.ConcurrentHashMap<Long, Long>()
        private val graphs = java.util.concurrent.ConcurrentHashMap<Long, FriendGraph>()
        override fun lastMessage(account: Long) = messages[account] ?: 0L
        override fun setLastMessage(account: Long, id: Long) { messages.merge(account, id, ::maxOf) }
        override fun graph(account: Long) = graphs[account]
        override fun setGraph(account: Long, graph: FriendGraph) { graphs[account] = graph }
    }
}

/** Alerte système à afficher (réglage « Recevoir les alertes »). */
data class ChatTarget(val account: Long, val peer: Long, val messageId: Long? = null)

sealed interface Alert {
    val peer: Long
    val name: String
    data class Message(override val peer: Long, override val name: String, val preview: String, val messageId: Long, val timeoutMs: Long? = null) : Alert
    data class FriendRequest(override val peer: Long, override val name: String) : Alert
    data class Match(override val peer: Long, override val name: String) : Alert
    data class Call(override val peer: Long, override val name: String, val voice: Boolean = false) : Alert
    data class Capture(override val peer: Long, override val name: String) : Alert
    data class Reaction(override val peer: Long, override val name: String, val emoji: String, val messageId: Long) : Alert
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
    private val ledger: AlertLedger = AlertLedger.InMemory(),
) {
    private val _members = MutableStateFlow<Map<Long, MemberCard>>(emptyMap())
    val members: StateFlow<Map<Long, MemberCard>> = _members.asStateFlow()

    private val _inbox = MutableStateFlow<List<InboxItem>?>(null)
    val inbox: StateFlow<List<InboxItem>?> = _inbox.asStateFlow()

    private val _friendMoments = kotlinx.coroutines.flow.MutableSharedFlow<Pair<Long, Boolean>>(extraBufferCapacity = 8)
    internal val friendMoments = _friendMoments.asSharedFlow()
    private val _friends = MutableStateFlow(FriendGraph())
    val friends: StateFlow<FriendGraph> = _friends.asStateFlow()

    private val _unreadNotices = MutableStateFlow(0L)
    val unreadNotices: StateFlow<Long> = _unreadNotices.asStateFlow()

    /** Sonnerie reçue (je suis le destinataire), null sinon. */
    private val _incomingRing = MutableStateFlow<Ring?>(null)
    val incomingRing: StateFlow<Ring?> = _incomingRing.asStateFlow()

    private val _balance = MutableStateFlow<Int?>(null)
    val balance: StateFlow<Int?> = _balance.asStateFlow()

    private val _captureAlerts = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val captureAlerts = _captureAlerts.asSharedFlow()
    private val _events = MutableSharedFlow<LiveEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<LiveEvent> = _events.asSharedFlow()
    /** Nouveaux matchs pour la mascotte, indépendamment du réglage des alertes système. */
    private val _matches = MutableSharedFlow<Alert.Match>(extraBufferCapacity = 8)
    val matches: SharedFlow<Alert.Match> = _matches.asSharedFlow()

    /**
     * Contacts en train d'écrire, avec l'heure (horloge du téléphone) où l'indicateur s'efface sans
     * nouveau signal. Seule la frappe est connue, jamais le texte.
     */
    private val _petSignals = MutableSharedFlow<Pair<Long, String>>(extraBufferCapacity = 4)
    internal val petSignals = _petSignals.asSharedFlow()
    private val _typing = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val typing: StateFlow<Map<Long, Long>> = _typing.asStateFlow()
    private var typingJob: Job? = null
    private val typingSent = java.util.concurrent.ConcurrentHashMap<Long, Long>()

    /** Réglage « Montrer quand je suis en ligne » : masqué, je ne signale pas non plus ma frappe. */
    @Volatile var showPresence = true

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
    private val _openRequest = MutableStateFlow<ChatTarget?>(null)
    val openRequest = _openRequest.asStateFlow()
    fun requestOpen(target: ChatTarget) {
        if (target.account == myId && target.peer > 0 && target.peer != myId) _openRequest.value = target
    }
    fun consumed(target: ChatTarget) { _openRequest.compareAndSet(target, null) }

    // Pas d'alerte pour ce qui existait déjà au premier chargement.
    @Volatile private var inboxPrimed = false
    @Volatile private var friendsPrimed = false

    private val sseHttp = api.http.newBuilder().readTimeout(90, TimeUnit.SECONDS).build()
    private var liveJob: Job? = null
    private var presenceJob: Job? = null
    private val inboxLock = Mutex()
    private val friendsLock = Mutex()
    private var foreground = false
    @Volatile private var paused = false
    @Volatile private var restricted = false
    internal val videoPaused get() = paused

    val myId: Long get() = session.tokens.value?.userId ?: 0

    /**
     * Dernier message lu par conversation : un rechargement lancé avant la lecture ne remet pas le badge.
     * Déclaré avant `init` : les collecteurs lancés dans `init` peuvent appeler `reset()` immédiatement.
     */
    private val readThrough = java.util.concurrent.ConcurrentHashMap<Long, Long>()

    init {
        // Un aperçu éphémère ne doit pas survivre dans la boîte hors connexion.
        scope.launch {
            _inbox.collectLatest { list ->
                val expiring = list.orEmpty().mapNotNull { item ->
                    parseInstant(item.last?.expiresAt)?.let { time -> item to time }
                }
                val next = expiring.minOfOrNull { it.second } ?: return@collectLatest
                delay((next - (api.serverTimeMillis() ?: System.currentTimeMillis())).coerceAtLeast(1L))
                val expired = expiring.filter { it.second <= next }.map { it.first }.toSet()
                if (_inbox.compareAndSet(list, list?.map { if (it in expired) it.copy(last = null) else it })) {
                    expired.forEach { alertCancel?.invoke(it.peer) }
                }
            }
        }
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

    /** Compte sans majorité déclarée : le serveur refuse le social (403), on n'ouvre ni flux ni présence. */
    fun setRestricted(value: Boolean) {
        restricted = value
        reconcile()
    }

    /** Déconnexion : tout oublier. */
    @Synchronized
    fun reset() {
        paused = false
        restricted = false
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
        chatNoticeOwner = 0
        chatNoticeSeen = 0
        _incomingRing.value = null
        _balance.value = null
        readThrough.clear()
        _openRequest.value = null
        openConversation = null
        _typing.value = emptyMap()
        typingSent.clear()
        showPresence = true
        backlog = false
    }

    /**
     * Flux SSE : actif tant que la session existe, y compris en arrière-plan (tant que le système garde
     * le processus), pour afficher les alertes. Présence : seulement au premier plan.
     * Les deux sont suspendus pendant la vidéo.
     */
    @Synchronized
    private fun reconcile() {
        val signedIn = session.tokens.value != null
        val live = signedIn && !paused && !restricted
        if (live && liveJob?.isActive != true) {
            liveJob = scope.launch { runLive() }
        } else if (!live && liveJob != null) {
            liveJob?.cancel()
            liveJob = null
        }
        val present = signedIn && !paused && !restricted && foreground
        if (present && presenceJob?.isActive != true) {
            presenceJob = scope.launch { presenceLoop() }
        } else if (!present && presenceJob != null) {
            presenceJob?.cancel()
            presenceJob = null
            if (!paused && !restricted && signedIn) scope.launch { runCatching { api.goOffline() } }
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
            if (tick++ % 2 == 1) runCatching { refreshFriends() }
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
                    trySend(type to data)
                }

                override fun onClosed(eventSource: EventSource) {
                    close()
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    close(if (response != null && response.code != 200) ApiException(response.code) else t)
                }
            })
            awaitClose { source.cancel() }
        }.collect { (type, data) ->
            when {
                type == "typing" -> onTyping(data)
                type?.startsWith("pet-") == true -> {
                    val peer = data.toLongOrNull() ?: return@collect
                    if (openConversation == peer && peer in _friends.value.friends &&
                        _inbox.value.orEmpty().none { it.peer == peer && it.muted })
                        _petSignals.tryEmit(peer to type.removePrefix("pet-"))
                }
                else -> onLiveEvent(type)
            }
        }
    }

    // --- « En train d'écrire » ------------------------------------------------------------------

    private fun onTyping(data: String) {
        val peer = data.toLongOrNull()?.takeIf { it > 0 && it != myId } ?: return
        _typing.update { it + (peer to System.currentTimeMillis() + TYPING_MS) }
        _events.tryEmit(LiveEvent.Typing)
        if (typingJob?.isActive != true) typingJob = scope.launch {
            while (_typing.value.isNotEmpty()) {
                delay(500)
                val now = System.currentTimeMillis()
                _typing.update { map -> map.filterValues { it > now } }
            }
        }
    }

    private fun stoppedTyping(peer: Long) {
        if (peer in _typing.value) _typing.update { it - peer }
    }

    /**
     * Signale ma frappe à [peer] (au plus une fois toutes les 3 s). Rien si ma présence est masquée ;
     * une erreur réseau est sans conséquence (l'indicateur est facultatif).
     */
    fun typed(peer: Long) {
        if (!showPresence || paused || peer <= 0 || session.tokens.value == null) return
        val now = System.currentTimeMillis()
        val previous = typingSent[peer]
        if (previous != null && now - previous < TYPING_SEND_MS) return
        typingSent[peer] = now
        scope.launch { runCatching { api.typing(peer) } }
    }

    /** Mon message est parti : le prochain caractère signale à nouveau la frappe. */
    fun typingDone(peer: Long) { typingSent.remove(peer) }

    // --- Réveil par notification (appli fermée) -------------------------------------------------

    /**
     * Vrai après un réveil FCM : la prochaine lecture signale ce qui n'a jamais été montré (mémoire
     * [ledger]), même si c'est le premier chargement du processus.
     */
    @Volatile private var backlog = false

    /**
     * Réveil reçu pendant que l'appli est fermée ou en arrière-plan. Le message FCM ne contient que le
     * type : on recharge la ressource concernée chez Matcho, puis l'alerte habituelle s'affiche.
     */
    suspend fun wake(type: String) {
        if (session.tokens.value == null) return
        backlog = true
        runCatching { alertsEnabled = api.preferences().notifications }
        when (type) {
            "message" -> refreshInbox()
            "friend", "match" -> refreshFriends()
            "call" -> refreshRing()
            "reaction", "capture" -> {
                chatNoticeOwner = myId
                refreshNotices()
            }
            else -> refreshInbox()
        }
    }

    private fun onLiveEvent(type: String?) {
        val event = when (type) {
            "ready" -> LiveEvent.Ready
            "message" -> LiveEvent.Message
            "friend" -> LiveEvent.Friend
            "match" -> LiveEvent.Match
            "call" -> LiveEvent.Call
            "translation" -> LiveEvent.Translation
            "capture" -> LiveEvent.Capture
            "reaction" -> LiveEvent.Reaction
            "history" -> LiveEvent.History
            else -> return
        }
        _events.tryEmit(event)
        scope.launch {
            runCatching {
                when (event) {
                    LiveEvent.Ready, LiveEvent.History -> {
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
                    LiveEvent.Reaction, LiveEvent.Capture -> refreshNotices()
                    else -> Unit
                }
            }
        }
    }

    // --- Chargements ---------------------------------------------------------------------------

    suspend fun refreshAll() = coroutineScope {
        listOf(
            async { runCatching { api.preferences().also { alertsEnabled = it.notifications; showPresence = it.showPresence } } },
            async { refreshFriends() },
            async { refreshInbox() },
            async { refreshNotices() },
            async { refreshRing() },
            async { refreshWallet() },
        ).awaitAll()
    }

    private fun updateGraph(graph: FriendGraph) {
        _friends.value = graph
        val friends = graph.friends.toSet()
        fun MemberCard.current() = if (friend && id !in friends)
            copy(friend = false, online = null, photoUrl = null, pet = null) else this
        _members.update { members -> members.mapValues { it.value.current() } }
        _inbox.update { items -> items?.map { it.copy(card = it.card?.current()) } }
    }

    // Le DELETE confirmé reste acquis même si la lecture suivante échoue.
    suspend fun removeFriend(peer: Long) = friendsLock.withLock {
        val owner = myId
        api.removeFriend(peer)
        if (owner != myId) return@withLock
        val graph = _friends.value
        updateGraph(graph.copy(friends = graph.friends - peer,
            incoming = graph.incoming - peer, outgoing = graph.outgoing - peer))
    }

    suspend fun refreshFriends(refreshCards: Boolean = true) = friendsLock.withLock {
        val owner = myId
        val graph = api.friends()
        if (owner != myId) return@withLock
        // Premier chargement après un réveil FCM : comparer à ce qui était connu avant la fermeture.
        val remembered = if (!friendsPrimed && backlog) ledger.graph(owner) else null
        val before = remembered ?: _friends.value
        updateGraph(graph)
        ledger.setGraph(owner, graph)
        val cards = cards(graph.friends + graph.incoming + graph.outgoing, force = refreshCards || graph != before)
        if (owner != myId) return@withLock
        if (friendsPrimed || remembered != null) {
            (graph.incoming - before.incoming.toSet()).forEach { id ->
                _friendMoments.tryEmit(id to false)
                alert(Alert.FriendRequest(id, cards[id]?.username ?: AppText.get(R.string.someone)))
            }
            graph.friends.filter { it in before.incoming || it in before.outgoing }.forEach {
                _friendMoments.tryEmit(it to true)
            }
            // Nouvel ami sans invitation en cours de ma part ou de la sienne : like réciproque = match.
            (graph.friends - before.friends.toSet())
                .filter { it !in before.outgoing && it !in before.incoming }
                .forEach { id ->
                    val match = Alert.Match(id, cards[id]?.username ?: AppText.get(R.string.someone))
                    _matches.tryEmit(match)
                    alert(match)
                }
        }
        friendsPrimed = true
    }

    private fun alert(alert: Alert) {
        // Noté même si l'alerte est masquée (conversation ouverte, alertes coupées) : déjà vu, jamais répété.
        if (alert is Alert.Message) ledger.setLastMessage(myId, alert.messageId)
        if (!alertsEnabled) return
        if ((alert is Alert.Message || alert is Alert.Capture || alert is Alert.Reaction) &&
            _inbox.value.orEmpty().any { it.peer == alert.peer && it.muted }) return
        // Conversation affichée au premier plan : le message est déjà sous les yeux.
        // Volet messagerie à l'écran (boîte ou une conversation) : rien à signaler par le système.
        if (alert is Alert.Message && foreground && (inboxVisible || openConversation == alert.peer)) return
        // Réaction dans la conversation affichée : la pastille s'anime déjà sous le message.
        if (alert is Alert.Reaction && foreground && openConversation == alert.peer) return
        // Sonnerie au premier plan : l'écran d'appel entrant s'affiche déjà.
        if (alert is Alert.Call && foreground) return
        if (alert is Alert.Capture && foreground && _captureAlerts.subscriptionCount.value > 0) {
            _captureAlerts.tryEmit(AppText.get(R.string.alert_capture_named, alert.name))
            return
        }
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
                        old?.last?.id == ref.lastId && old.last.editedAt == ref.lastEditedAt -> old.last
                        index < 20 -> runCatching { api.history(ref.peer).firstOrNull() }.getOrNull()
                        else -> null
                    }
                    val read = (readThrough[ref.peer] ?: -1) >= ref.lastId
                    InboxItem(ref.peer, _members.value[ref.peer], last, if (read) 0 else ref.unread, ref.muted, ref.lastId)
                }
            }.awaitAll()
        }
        _inbox.value = items
        val updated = items.associateBy { it.peer }
        previous.values.forEach { old ->
            val current = updated[old.peer]
            if (current == null || current.muted || current.lastId < old.lastId ||
                (current.lastId == old.lastId && current.last?.editedAt != old.last?.editedAt)
            ) alertCancel?.invoke(old.peer)
        }
        items.forEach { item ->
            val old = previous[item.peer]
            if (old != null && item.lastId > old.lastId && item.last?.sender == item.peer) stoppedTyping(item.peer)
        }
        // Après un réveil FCM : tout message non lu jamais signalé (le processus vient peut-être de démarrer).
        val shownThrough = if (backlog) ledger.lastMessage(myId) else Long.MAX_VALUE
        backlog = false
        if (inboxPrimed || shownThrough != Long.MAX_VALUE) {
            items.forEach { item ->
                val last = item.last ?: return@forEach
                val fresh = if (inboxPrimed) item.unread > (previous[item.peer]?.unread ?: 0) || last.id > shownThrough && item.unread > 0
                    else item.unread > 0 && last.id > shownThrough
                if (last.kind != DirectMessage.WITHDRAWN && !item.muted && fresh && last.sender == item.peer && last.recipient == myId) {
                    alert(Alert.Message(item.peer, item.card?.username ?: AppText.get(R.string.notice_new_message), alertPreview(last), last.id,
                        parseInstant(last.expiresAt)?.let { (it - (api.serverTimeMillis() ?: System.currentTimeMillis())).coerceAtLeast(1L) }))
                }
            }
        }
        inboxPrimed = true
    }

    private fun alertPreview(message: DirectMessage) = when (message.kind) {
        DirectMessage.PHOTO -> AppText.get(R.string.alert_photo)
        DirectMessage.ONCE -> AppText.get(R.string.alert_once)
        DirectMessage.GIF -> "🎞️ GIF"
        DirectMessage.VOICE -> AppText.get(R.string.alert_voice)
        DirectMessage.COMPLIMENT -> AppText.get(R.string.compliment_title)
        DirectMessage.GIFT -> AppText.get(R.string.alert_gift_sent_you)
        DirectMessage.TEXT -> if (TextPolicy.containsPhone(message.body)) AppText.get(R.string.alert_phone_number) else message.body.take(120)
        else -> message.body.take(120)
    }

    private val noticeLock = Mutex()

    suspend fun refreshNotices() = noticeLock.withLock {
        val owner = myId
        val notices = api.notifications()
        if (owner <= 0 || owner != myId) return@withLock
        _unreadNotices.value = notices.unread
        alertChatNotices(notices.items)
    }

    /** Plus haute alerte REACTION déjà vue (0 = pas encore amorcé, rien d'ancien n'est signalé). */
    @Volatile private var chatNoticeSeen = 0L
    @Volatile private var chatNoticeOwner = 0L

    private suspend fun alertChatNotices(items: List<Notice>) {
        val owner = myId
        val newest = items.maxOfOrNull { it.id } ?: 0L
        if (chatNoticeOwner != owner) {
            chatNoticeOwner = owner
            chatNoticeSeen = newest
            return
        }
        val unread = items.filter { it.id > chatNoticeSeen && it.readAt == null }
        val captures = unread.filter { it.kind == "CAPTURE" }.mapNotNull { it.resourceId?.toLongOrNull() }.distinct()
        val fresh = unread.mapNotNull { it.reaction }
        val cards = cards((captures + fresh.map { it.member }).distinct())
        if (myId != owner) return
        chatNoticeSeen = maxOf(chatNoticeSeen, newest)
        captures.forEach { alert(Alert.Capture(it, cards[it]?.username ?: AppText.get(R.string.chat_your_contact))) }
        // Une seule alerte par ami : la plus récente.
        fresh.distinctBy { it.member }.forEach { r ->
            alert(Alert.Reaction(r.member, cards[r.member]?.username ?: AppText.get(R.string.someone), r.emoji, r.messageId))
        }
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
            alert(Alert.Call(incoming.caller, cards?.get(incoming.caller)?.username ?: AppText.get(R.string.a_friend), incoming.voice))
        }
        if (incoming == null && before != null) alertCancel?.invoke(-before.caller)
    }

    fun expireRing() {
        val current = _incomingRing.value ?: return
        val end = parseInstant(current.expiresAt) ?: return
        if ((api.serverTimeMillis() ?: return) >= end && _incomingRing.compareAndSet(current, null)) {
            alertCancel?.invoke(-current.caller)
        }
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

    /** Marque localement une conversation comme lue (le serveur l'est déjà) jusqu'au message [through]. */
    fun markInboxRead(peer: Long, through: Long = Long.MAX_VALUE) {
        readThrough.merge(peer, through, ::maxOf)
        _inbox.update { list -> list?.map { if (it.peer == peer) it.copy(unread = 0) else it } }
        alertCancel?.invoke(peer)
    }

    /** Invalide les copies locales dès la confirmation, même si la relecture échoue. */
    fun historyChanged(peer: Long, id: Long, replacement: DirectMessage? = null, through: Boolean = false) {
        alertCancel?.invoke(peer)
        _inbox.update { rows ->
            rows?.mapNotNull { row ->
                when {
                    row.peer != peer -> row
                    through && row.lastId <= id -> null
                    row.lastId == id -> row.copy(last = replacement)
                    else -> row
                }
            }
        }
        _events.tryEmit(LiveEvent.History)
        scope.launch { runCatching { refreshInbox() }; runCatching { refreshNotices() } }
    }

    fun setMuted(peer: Long, muted: Boolean) {
        _inbox.update { rows -> rows?.map { if (it.peer == peer) it.copy(muted = muted) else it } }
        if (muted) alertCancel?.invoke(peer)
    }

    /** Met à jour l'aperçu après un envoi, sans attendre le rechargement. */
    fun onSent(message: DirectMessage) {
        _inbox.update { list ->
            val current = list.orEmpty()
            val existing = current.firstOrNull { it.peer == message.recipient }
            val item = (existing ?: InboxItem(message.recipient, _members.value[message.recipient], null, 0)).copy(last = message, lastId = message.id)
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

    companion object {
        /** L'indicateur s'efface 6 s après le dernier signal (l'auteur en envoie un toutes les 3 s). */
        const val TYPING_MS = 6_000L
        const val TYPING_SEND_MS = 3_000L
    }
}
