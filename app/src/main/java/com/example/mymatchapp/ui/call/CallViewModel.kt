package com.example.mymatchapp.ui.call

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.mymatchapp.MatchoApplication
import com.example.mymatchapp.data.api.ApiException
import com.example.mymatchapp.data.api.MatchoApi
import com.example.mymatchapp.data.social.CallMatch
import com.example.mymatchapp.data.social.Ring
import com.example.mymatchapp.ui.auth.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

sealed interface OutgoingCallState {
    data object Dialing : OutgoingCallState
    data class Ringing(val ring: Ring) : OutgoingCallState
    data class Connected(val match: CallMatch) : OutgoingCallState
    data class Over(val message: String) : OutgoingCallState
}

/**
 * Appel sortant vers un ami : POST /api/calls/{peer}, puis attente de l'acceptation en consultant
 * GET /api/calls/active (404 tant que la salle n'existe pas). La sonnerie dure 45 s.
 */
class CallViewModel(
    private val api: MatchoApi,
    private val peer: Long,
    private val appScope: CoroutineScope,
) : ViewModel() {

    private val _state = MutableStateFlow<OutgoingCallState>(OutgoingCallState.Dialing)
    val state: StateFlow<OutgoingCallState> = _state.asStateFlow()

    private var ring: Ring? = null

    init {
        viewModelScope.launch { dial() }
    }

    private suspend fun dial() {
        val placed = try {
            api.startCall(peer)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = OutgoingCallState.Over(
                when ((e as? ApiException)?.code) {
                    409 -> "Ton ami est déjà en appel."
                    403 -> "Appel impossible : la vidéo n'est pas disponible entre vous."
                    429 -> "Trop d'appels en peu de temps, réessaie dans un instant."
                    else -> e.toUserMessage()
                },
            )
            return
        }
        ring = placed
        _state.value = OutgoingCallState.Ringing(placed)
        val deadline = System.currentTimeMillis() + 46_000
        while (System.currentTimeMillis() < deadline) {
            delay(1_200.milliseconds)
            val active = runCatching { api.activeCall() }.getOrNull()
            if (active != null) {
                ring = null
                _state.value = OutgoingCallState.Connected(active)
                return
            }
            // Plus de sonnerie ni de salle : refusé (ou annulé ailleurs).
            val stillRinging = runCatching { api.currentRing() }.getOrElse { placed }
            if (stillRinging == null && runCatching { api.activeCall() }.getOrNull() == null) {
                ring = null
                _state.value = OutgoingCallState.Over("Appel refusé.")
                return
            }
        }
        cancel()
        _state.value = OutgoingCallState.Over("Pas de réponse.")
    }

    fun cancel() {
        val current = ring ?: return
        ring = null
        // Portée de l'application : l'annulation part même si l'écran se ferme.
        appScope.launch { runCatching { api.hangUpRing(current.id) } }
    }

    override fun onCleared() {
        cancel()
    }

    companion object {
        fun factory(peer: Long) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MatchoApplication
                return CallViewModel(app.api, peer, app.appScope) as T
            }
        }
    }
}
