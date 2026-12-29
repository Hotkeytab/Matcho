package com.example.mymatchapp.ui.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mymatchapp.MatchoApplication
import com.example.mymatchapp.data.api.ApiException
import com.example.mymatchapp.data.api.MatchoApi
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.social.CallMatch
import com.example.mymatchapp.data.social.EncounterEntry
import com.example.mymatchapp.data.social.Ring
import com.example.mymatchapp.data.social.Notice
import com.example.mymatchapp.data.social.SocialHub
import com.example.mymatchapp.ui.auth.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.withPermit
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

data class EncountersState(
    val items: List<EncounterEntry> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    /** Filtres cumulatifs du serveur. */
    val favoritesOnly: Boolean = false,
    val likesOnly: Boolean = false,
    val nextPage: Int = 0,
    val endReached: Boolean = false,
    /** Messages des alertes MESSAGE (clé = identifiant du message) : expéditeur et aperçu affichés. */
    val messages: Map<Long, com.example.mymatchapp.data.social.DirectMessage> = emptyMap(),
)

data class NoticesState(
    val items: List<Notice> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val endReached: Boolean = false,
    /** Messages des alertes MESSAGE (clé = identifiant du message) : expéditeur et aperçu affichés. */
    val messages: Map<Long, com.example.mymatchapp.data.social.DirectMessage> = emptyMap(),
)

/**
 * Actions sociales partagées par les onglets (amis, invitations, rencontres passées, alertes).
 * Les données vivantes viennent de [SocialHub] ; ce ViewModel orchestre et remonte les messages.
 */
class SocialViewModel internal constructor(
    private val api: MatchoApi,
    val hub: SocialHub,
    private val outbox: com.example.mymatchapp.data.social.MessageOutbox,
) : ViewModel() {

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    private val _encounters = MutableStateFlow(EncountersState())
    val encounters: StateFlow<EncountersState> = _encounters.asStateFlow()

    private val _notices = MutableStateFlow(NoticesState())
    val notices: StateFlow<NoticesState> = _notices.asStateFlow()

    /** Identifiants avec une action en cours (boutons désactivés + indicateur). */
    private val _busy = MutableStateFlow<Set<Long>>(emptySet())
    val busy: StateFlow<Set<Long>> = _busy.asStateFlow()

    var noticesVisible = false

    init {
        viewModelScope.launch {
            hub.events.collect { event ->
                if (event == com.example.mymatchapp.data.social.LiveEvent.History) {
                    _notices.value = NoticesState()
                    if (noticesVisible) loadNotices()
                }
            }
        }
    }

    fun refreshFriends() = launchQuiet { hub.refreshFriends() }

    /** Recharge la première page (50 rencontres). */
    fun loadEncounters() = fetchEncounters(reset = true)

    /** Page suivante, appelée en bas de liste. */
    fun loadMoreEncounters() {
        val s = _encounters.value
        if (s.loaded && !s.endReached) fetchEncounters(reset = false)
    }

    fun setEncounterFilter(favoritesOnly: Boolean, likesOnly: Boolean) {
        _encounters.update { it.copy(favoritesOnly = favoritesOnly, likesOnly = likesOnly, items = emptyList(), loaded = false) }
        fetchEncounters(reset = true, force = true)
    }

    private var encountersJob: kotlinx.coroutines.Job? = null

    private fun fetchEncounters(reset: Boolean, force: Boolean = false) {
        if (_encounters.value.loading && !force) return
        encountersJob?.cancel()
        _encounters.update { it.copy(loading = true) }
        encountersJob = viewModelScope.launch {
            try {
                val s = _encounters.value
                val page = if (reset) 0 else s.nextPage
                val items = api.encounters(page, favorites = s.favoritesOnly, likes = s.likesOnly)
                hub.cards(items.map { it.peer })
                _encounters.update {
                    it.copy(
                        items = if (reset) items else (it.items + items).distinctBy(EncounterEntry::room),
                        loading = false,
                        loaded = true,
                        nextPage = page + 1,
                        endReached = items.size < 50,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _encounters.update { it.copy(loading = false, loaded = true) }
                _toasts.trySend(e.toUserMessage())
            }
        }
    }

    fun toggleFavorite(entry: EncounterEntry) = act(entry.peer) {
        val updated = api.updateEncounter(entry.room, favorite = !entry.favorite)
        replaceEncounter(updated)
    }

    private fun replaceEncounter(updated: EncounterEntry) =
        _encounters.update { s -> s.copy(items = s.items.map { if (it.room == updated.room) updated else it }) }

    fun invite(peer: Long) = act(peer, AppText.get(R.string.toast_invite_sent)) {
        try {
            api.inviteFriend(peer)
        } catch (e: ApiException) {
            // Une demande inverse est en attente : on l'accepte directement.
            if (e.code == 409) api.answerFriend(peer, accept = true) else throw e
        }
        hub.refreshFriends()
    }

    fun answer(peer: Long, accept: Boolean, confirmed: () -> Unit = {}) = act(peer, if (accept) AppText.get(R.string.toast_now_friends) else null) {
        api.answerFriend(peer, accept)
        confirmed()
        hub.refreshFriends()
    }

    fun remove(peer: Long) = act(peer) {
        hub.removeFriend(peer)
    }

    fun clearConversation(peer: Long, through: Long) = act(peer) {
        val owner = hub.myId
        val cleared = outbox.clearConversation(owner, peer, through)
        if (owner == hub.myId) {
            toast(AppText.get(if (cleared) R.string.toast_chat_cleared else R.string.toast_chat_cleared_partial))
        }
    }

    fun muteConversation(peer: Long, muted: Boolean) =
        act(peer, AppText.get(if (muted) R.string.inbox_muted else R.string.toast_notifications_back)) {
            val owner = hub.myId
            api.muteConversation(peer, muted, owner)
            if (owner == hub.myId) hub.setMuted(peer, muted)
        }

    fun block(peer: Long) = act(peer, AppText.get(R.string.toast_member_blocked)) {
        api.block(peer)
        hub.refreshFriends()
        hub.refreshInbox()
    }

    suspend fun blockFromMatching(peer: Long) {
        api.block(peer)
        launchQuiet { hub.refreshInbox() }
        toast(AppText.get(R.string.toast_member_blocked))
    }

    suspend fun report(peer: Long, reason: String) = api.reportMember(peer, reason)

    suspend fun senderOf(id: Long): Long? {
        val owner = hub.myId
        hub.inbox.value?.firstOrNull { it.last?.id == id && it.last.recipient == owner }?.let { return it.peer }
        return try {
            val message = api.incomingMessage(id)
            message.sender.takeIf { it > 0 && message.id == id && message.recipient == owner && hub.myId == owner }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast(if ((e as? ApiException)?.code == 404) AppText.get(R.string.toast_message_not_found) else e.toUserMessage())
            null
        }
    }

    fun loadNotices() {
        _notices.update { it.copy(loading = true) }
        viewModelScope.launch {
            try {
                val page = api.notifications()
                hub.cards(page.items.mapNotNull {
                    if (it.kind == "MATCH" || it.kind == "CAPTURE") it.resourceId?.toLongOrNull() else it.reaction?.member
                })
                _notices.value = NoticesState(page.items, loading = false, endReached = page.items.isEmpty(),
                    messages = emptyMap())
                describeMessages(page.items)
                hub.setUnreadNotices(page.unread)
                // Tout ce qui est affiché est considéré comme lu.
                page.items.maxOfOrNull { it.id }?.let { through ->
                    if (page.unread > 0) {
                        api.markNotificationsRead(through)
                        hub.setUnreadNotices(0)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _notices.update { it.copy(loading = false) }
                _toasts.trySend(e.toUserMessage())
            }
        }
    }

    /** Alertes plus anciennes (?before= plus petit identifiant affiché). */
    fun loadOlderNotices() {
        val s = _notices.value
        val oldest = s.items.minOfOrNull { it.id } ?: return
        if (s.loadingMore || s.endReached) return
        _notices.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            try {
                val page = api.notifications(before = oldest)
                hub.cards(page.items.mapNotNull {
                    if (it.kind == "MATCH" || it.kind == "CAPTURE") it.resourceId?.toLongOrNull() else it.reaction?.member
                })
                _notices.update {
                    it.copy(
                        items = (it.items + page.items).distinctBy(Notice::id),
                        loadingMore = false,
                        endReached = page.items.isEmpty(),
                    )
                }
                describeMessages(page.items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _notices.update { it.copy(loadingMore = false) }
                _toasts.trySend(e.toUserMessage())
            }
        }
    }

    fun member(id: Long): MemberCard? = hub.members.value[id]

    /**
     * L'alerte MESSAGE ne contient que l'identifiant du message : on relit chaque message reçu
     * (4 requêtes à la fois au plus) pour afficher qui l'a envoyé et un aperçu. Un échec laisse l'alerte générique.
     */
    private fun describeMessages(items: List<Notice>) {
        val known = _notices.value.messages
        val ids = items.asSequence().filter { it.kind == "MESSAGE" }
            .mapNotNull { it.resourceId?.toLongOrNull() }.filter { it !in known }.distinct().take(50).toList()
        if (ids.isEmpty()) return
        val owner = hub.myId
        viewModelScope.launch {
            val gate = kotlinx.coroutines.sync.Semaphore(4)
            val found = kotlinx.coroutines.coroutineScope {
                ids.map { id ->
                    async {
                        gate.withPermit {
                            try {
                                api.incomingMessage(id).takeIf { it.id == id && it.recipient == owner }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            if (found.isEmpty() || hub.myId != owner) return@launch
            runCatching { hub.cards(found.map { it.sender }.distinct()) }
            _notices.update { s -> s.copy(messages = s.messages + found.associateBy { it.id }) }
        }
    }

    /** Sonnerie entrante acceptée : renvoie la salle à rejoindre par ATTACH. */
    fun acceptRing(ring: Ring, onRoom: (CallMatch) -> Unit) {
        hub.dismissRing()
        viewModelScope.launch {
            try {
                onRoom(api.acceptCall(ring.id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toasts.trySend(
                    when ((e as? ApiException)?.code) {
                        404 -> AppText.get(R.string.call_no_longer_available)
                        409 -> AppText.get(R.string.call_already_in_progress)
                        else -> e.toUserMessage()
                    },
                )
            }
        }
    }

    suspend fun confirmRinging(id: String) = api.confirmRinging(id)

    fun declineRing(ring: Ring) {
        hub.dismissRing()
        viewModelScope.launch { runCatching { api.hangUpRing(ring.id) } }
    }

    fun reportCapture(peer: Long) {
        val owner = hub.myId
        viewModelScope.launch {
            try {
                api.notifyCapture(peer, owner)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (owner == hub.myId) toast(AppText.get(R.string.capture_report_failed))
            }
        }
    }

    fun toast(message: String) {
        _toasts.trySend(message)
    }

    private fun act(peer: Long, success: String? = null, block: suspend () -> Unit) {
        if (peer in _busy.value) return
        _busy.update { it + peer }
        viewModelScope.launch {
            try {
                block()
                success?.let { _toasts.trySend(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toasts.trySend(e.toUserMessage())
            } finally {
                _busy.update { it - peer }
            }
        }
    }

    private fun launchQuiet(block: suspend () -> Unit) {
        viewModelScope.launch { runCatching { block() } }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MatchoApplication
                SocialViewModel(app.api, app.social, app.outbox)
            }
        }
    }
}
