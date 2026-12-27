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
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

data class SettingsUiState(
    val busy: Boolean = false,
    val devices: List<Device>? = null,
    val currentSessionId: String? = null,
    /** Liste privée du titulaire, limitée aux identifiants et pseudonymes. */
    val blockedLoadFailed: Boolean = false,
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

    fun saveAccount(userId: Long, update: AccountUpdate, onSaved: () -> Unit) = act(AppText.get(R.string.toast_account_updated)) {
        try {
            api.updateAccount(userId, update)
        } catch (e: ApiException) {
            if (e.code == 409) throw ApiException(400, listOf(AppText.get(R.string.error_phone_taken)))
            throw e
        }
        onSaved()
    }

    /** Le serveur révoque toutes les sessions après le changement : on ferme la session locale. */
    fun changePassword(current: String, next: String) = act(null) {
        try {
            api.changePassword(current, next)
        } catch (e: ApiException) {
            if (e.code == 400) throw ApiException(400, listOf(AppText.get(R.string.error_password_change)))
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

    fun revokeDevice(id: String) = act(AppText.get(R.string.toast_device_signed_out)) {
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
        _state.update { it.copy(blocked = null, blockedCards = emptyMap(), blockedLoadFailed = false, error = null) }
        viewModelScope.launch {
            try {
                val profiles = api.blockedProfiles()
                val cards = profiles.associate { profile ->
                    profile.id to MemberCard(profile.id, profile.username ?: AppText.get(R.string.account_unavailable))
                }
                _state.update { it.copy(blocked = profiles.map { profile -> profile.id }, blockedCards = cards) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(blockedLoadFailed = true, error = e.toUserMessage()) }
            }
        }
    }

    fun unblock(peer: Long) = act(AppText.get(R.string.toast_unblocked)) {
        api.unblock(peer)
        _state.update { s -> s.copy(blocked = s.blocked?.minus(peer), blockedCards = s.blockedCards - peer) }
        runCatching { hub.refreshFriends() }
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
