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
import com.example.mymatchapp.data.social.parseInstant
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeoutOrNull
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

sealed interface OutgoingCallState {
    data object Dialing : OutgoingCallState
    data class Ringing(val ring: Ring) : OutgoingCallState
    data class Connected(val match: CallMatch) : OutgoingCallState
    data class Over(val message: String) : OutgoingCallState
}

internal fun Ring.endMessage(serverNow: Long?): String {
    val end = parseInstant(expiresAt)
    return when {
        !ringing -> AppText.get(R.string.call_unreachable)
        end == null || serverNow == null || serverNow >= end -> AppText.get(R.string.call_no_answer)
        else -> AppText.get(R.string.call_declined)
    }
}

/**
 * Appel sortant vers un ami : POST /api/calls/{peer}, puis attente de l'acceptation en consultant
 * GET /api/calls/active (404 tant que la salle n'existe pas). La sonnerie dure 45 s.
 */
class CallViewModel(
    private val api: MatchoApi,
    private val peer: Long,
    private val appScope: CoroutineScope,
    private val voice: Boolean = false,
) : ViewModel() {

    private val _state = MutableStateFlow<OutgoingCallState>(OutgoingCallState.Dialing)
    val state: StateFlow<OutgoingCallState> = _state.asStateFlow()

    private var ring: Ring? = null

    private var attempt: Job? = null

    private var sessionId: String? = null

    fun start(session: String) {
        if (sessionId == session) return
        sessionId = session
        cancel()
        _state.value = OutgoingCallState.Dialing
        attempt = viewModelScope.launch { dial() }
    }

    private suspend fun dial() {
        val placed = try {
            api.startCall(peer, voice)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = OutgoingCallState.Over(
                when ((e as? ApiException)?.code) {
                    409 -> AppText.get(R.string.call_friend_busy)
                    403 -> AppText.get(R.string.call_video_unavailable)
                    429 -> AppText.get(R.string.call_too_many)
                    else -> if (e is java.io.IOException) AppText.get(R.string.call_unreachable) else e.toUserMessage()
                },
            )
            return
        }
        ring = placed
        val result = withTimeoutOrNull(63_000) {
            var pending = placed
            while (true) {
                delay(1_200)
                try {
                    val current = api.currentRing()
                    if (current?.id != placed.id) {
                        // L’acceptation retire l’invitation juste avant la création de la salle.
                        val active = api.activeCall() ?: run {
                            delay(350)
                            api.activeCall()
                        }
                        if (active?.peer == peer) return@withTimeoutOrNull OutgoingCallState.Connected(active)
                        return@withTimeoutOrNull OutgoingCallState.Over(pending.endMessage(api.serverTimeMillis()))
                    }
                    pending = current
                    if (current.ringing) _state.value = OutgoingCallState.Ringing(current)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (e is ApiException && e.code == 403) break
                    val deadline = parseInstant(pending.expiresAt)
                    if (deadline != null && (api.serverTimeMillis() ?: 0L) >= deadline) break
                    _state.value = OutgoingCallState.Dialing
                }
            }
            null
        }
        if (result == null) releaseRing() else ring = null
        _state.value = result ?: OutgoingCallState.Over(AppText.get(R.string.call_unreachable))
    }

    fun cancel() {
        attempt?.cancel()
        releaseRing()
    }

    private fun releaseRing() {
        val current = ring ?: return
        ring = null
        // Portée de l'application : l'annulation part même si l'écran se ferme.
        appScope.launch { runCatching { api.hangUpRing(current.id) } }
    }

    override fun onCleared() {
        cancel()
    }

    companion object {
        fun factory(peer: Long, voice: Boolean = false) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MatchoApplication
                return CallViewModel(app.api, peer, app.appScope, voice) as T
            }
        }
    }
}
