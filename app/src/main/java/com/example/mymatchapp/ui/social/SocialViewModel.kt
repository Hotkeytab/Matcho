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

data class EncountersState(
    val items: List<EncounterEntry> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    /** Filtres cumulatifs du serveur. */
    val favoritesOnly: Boolean = false,
    val likesOnly: Boolean = false,
    val nextPage: Int = 0,
    val endReached: Boolean = false,
)

data class NoticesState(
    val items: List<Notice> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val endReached: Boolean = false,
)

/**
 * Actions sociales partagées par les onglets (amis, invitations, rencontres passées, alertes).
 * Les données vivantes viennent de [SocialHub] ; ce ViewModel orchestre et remonte les messages.
 */
class SocialViewModel(private val api: MatchoApi, val hub: SocialHub) : ViewModel() {

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    private val _encounters = MutableStateFlow(EncountersState())
    val encounters: StateFlow<EncountersState> = _encounters.asStateFlow()

    private val _notices = MutableStateFlow(NoticesState())
    val notices: StateFlow<NoticesState> = _notices.asStateFlow()

    /** Identifiants avec une action en cours (boutons désactivés + indicateur). */
    private val _busy = MutableStateFlow<Set<Long>>(emptySet())
    val busy: StateFlow<Set<Long>> = _busy.asStateFlow()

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

    fun likeEncounter(entry: EncounterEntry) = act(entry.peer) {
        val updated = api.updateEncounter(entry.room, liked = true)
        replaceEncounter(updated)
        if (updated.friend) {
            _toasts.trySend("C'est un match ! Vous pouvez maintenant discuter.")
            hub.refreshFriends()
        }
    }

    private fun replaceEncounter(updated: EncounterEntry) =
        _encounters.update { s -> s.copy(items = s.items.map { if (it.room == updated.room) updated else it }) }

    fun invite(peer: Long) = act(peer, "Invitation envoyée") {
        try {
            api.inviteFriend(peer)
        } catch (e: ApiException) {
            // Une demande inverse est en attente : on l'accepte directement.
            if (e.code == 409) api.answerFriend(peer, accept = true) else throw e
        }
        hub.refreshFriends()
    }

    fun answer(peer: Long, accept: Boolean) = act(peer, if (accept) "Vous êtes maintenant amis" else null) {
        api.answerFriend(peer, accept)
        hub.refreshFriends()
    }

    fun remove(peer: Long) = act(peer) {
        api.removeFriend(peer)
        hub.refreshFriends()
    }

    fun block(peer: Long) = act(peer, "Membre bloqué") {
        api.block(peer)
        hub.refreshFriends()
        hub.refreshInbox()
    }

    fun report(peer: Long, reason: String) = act(peer, "Signalement envoyé") {
        api.reportMember(peer, reason)
        hub.refreshFriends()
        hub.refreshInbox()
    }

    fun loadNotices() {
        _notices.update { it.copy(loading = true) }
        viewModelScope.launch {
            try {
                val page = api.notifications()
                hub.cards(page.items.filter { it.kind == "MATCH" }.mapNotNull { it.resourceId?.toLongOrNull() })
                _notices.value = NoticesState(page.items, loading = false, endReached = page.items.isEmpty())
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
                hub.cards(page.items.filter { it.kind == "MATCH" }.mapNotNull { it.resourceId?.toLongOrNull() })
                _notices.update {
                    it.copy(
                        items = (it.items + page.items).distinctBy(Notice::id),
                        loadingMore = false,
                        endReached = page.items.isEmpty(),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _notices.update { it.copy(loadingMore = false) }
                _toasts.trySend(e.toUserMessage())
            }
        }
    }

    fun member(id: Long): MemberCard? = hub.members.value[id]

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
                        404 -> "L'appel n'est plus disponible."
                        409 -> "Un appel est déjà en cours."
                        else -> e.toUserMessage()
                    },
                )
            }
        }
    }

    fun declineRing(ring: Ring) {
        hub.dismissRing()
        viewModelScope.launch { runCatching { api.hangUpRing(ring.id) } }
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
                SocialViewModel(app.api, app.social)
            }
        }
    }
}
