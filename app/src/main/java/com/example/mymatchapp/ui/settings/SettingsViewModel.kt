package com.example.mymatchapp.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mymatchapp.MatchoApplication
import com.example.mymatchapp.data.api.AccountUpdate
import com.example.mymatchapp.data.api.ApiException
import com.example.mymatchapp.data.api.Device
import com.example.mymatchapp.data.api.MatchoApi
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.auth.SessionManager
import com.example.mymatchapp.data.media.PrivateImages
import com.example.mymatchapp.data.social.SocialHub
import com.example.mymatchapp.ui.auth.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val busy: Boolean = false,
    val devices: List<Device>? = null,
    val currentSessionId: String? = null,
    /** Identifiants bloqués et fiches encore visibles (un blocage masque souvent la fiche). */
    val blocked: List<Long>? = null,
    val blockedCards: Map<Long, MemberCard> = emptyMap(),
    val info: String? = null,
    val error: String? = null,
)

/** Compte (PUT /api/users/{id}), sécurité (mot de passe, appareils) et membres bloqués. */
class SettingsViewModel(
    private val api: MatchoApi,
    private val session: SessionManager,
    private val hub: SocialHub,
    private val images: PrivateImages,
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    fun saveAccount(userId: Long, update: AccountUpdate, onSaved: () -> Unit) = act("Compte mis à jour") {
        try {
            api.updateAccount(userId, update)
        } catch (e: ApiException) {
            if (e.code == 409) throw ApiException(400, listOf("Ce numéro de téléphone est déjà utilisé par un autre compte."))
            throw e
        }
        onSaved()
    }

    /** Le serveur révoque toutes les sessions après le changement : on ferme la session locale. */
    fun changePassword(current: String, next: String) = act(null) {
        try {
            api.changePassword(current, next)
        } catch (e: ApiException) {
            if (e.code == 400) throw ApiException(400, listOf("Mot de passe actuel incorrect ou nouveau mot de passe invalide (12 caractères minimum)."))
            throw e
        }
        signOutLocally()
    }

    fun loadDevices() {
        _state.update { it.copy(currentSessionId = session.tokens.value?.sessionId) }
        viewModelScope.launch {
            runCatching { api.devices() }
                .onSuccess { list -> _state.update { it.copy(devices = list.sortedByDescending { d -> d.createdAt }) } }
                .onFailure { e -> if (e !is CancellationException) _state.update { it.copy(devices = emptyList(), error = e.toUserMessage()) } }
        }
    }

    fun revokeDevice(id: String) = act("Appareil déconnecté") {
        api.revokeDevice(id)
        if (id == _state.value.currentSessionId) {
            signOutLocally()
        } else {
            _state.update { s -> s.copy(devices = s.devices?.filterNot { it.id == id }) }
        }
    }

    fun revokeAllDevices() = act(null) {
        api.revokeAllDevices()
        signOutLocally()
    }

    fun loadBlocked() {
        viewModelScope.launch {
            try {
                val ids = api.blocks()
                _state.update { it.copy(blocked = ids) }
                val cards = ids.chunked(50).flatMap { chunk -> runCatching { api.members(chunk) }.getOrDefault(emptyList()) }
                _state.update { it.copy(blockedCards = cards.associateBy(MemberCard::id)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(blocked = emptyList(), error = e.toUserMessage()) }
            }
        }
    }

    fun unblock(peer: Long) = act("Membre débloqué. Une nouvelle invitation sera nécessaire pour vous écrire.") {
        api.unblock(peer)
        _state.update { s -> s.copy(blocked = s.blocked?.minus(peer)) }
        hub.refreshFriends()
    }

    fun clearMessages() = _state.update { it.copy(info = null, error = null) }

    private fun signOutLocally() {
        images.clear()
        session.close()
    }

    private fun act(success: String?, block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            try {
                block()
                _state.update { it.copy(busy = false, info = success) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = e.toUserMessage()) }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MatchoApplication
                SettingsViewModel(app.api, app.session, app.social, app.images)
            }
        }
    }
}
