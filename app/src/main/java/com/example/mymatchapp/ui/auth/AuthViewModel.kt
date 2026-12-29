package com.example.mymatchapp.ui.auth

import com.example.mymatchapp.ui.i18n.AppText
import com.example.mymatchapp.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mymatchapp.MatchoApplication
import com.example.mymatchapp.data.api.ApiException
import com.example.mymatchapp.data.api.MatchoApi
import com.example.mymatchapp.data.api.GoogleOutcome
import com.example.mymatchapp.data.api.GoogleProfileNeeded
import com.example.mymatchapp.data.api.GoogleSignup
import com.example.mymatchapp.data.api.Me
import com.example.mymatchapp.data.api.RegisterRequest
import com.example.mymatchapp.data.auth.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

sealed interface SessionState {
    data object Loading : SessionState
    data object SignedOut : SessionState
    data class SignedIn(val me: Me) : SessionState
    /** Jetons présents mais /api/me injoignable (réseau) : on garde la session et on propose de réessayer. */
    data class Offline(val message: String) : SessionState
}

/** Retour d'une action utilisateur (connexion, inscription, code e-mail...). */
data class ActionState(val busy: Boolean = false, val error: String? = null, val info: String? = null)

/** Nouveau membre Google : profil à compléter. Le jeton reste en mémoire seulement (valable 1 h). */
class GooglePending internal constructor(internal val idToken: String, val needed: GoogleProfileNeeded)

class AuthViewModel(
    private val api: MatchoApi,
    private val session: SessionManager,
    /** Appelé avant la déconnexion, JWT encore valide (oubli de l'appareil pour les notifications). */
    private val beforeLogout: suspend () -> Unit = {},
) : ViewModel() {

    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _action = MutableStateFlow(ActionState())
    val action: StateFlow<ActionState> = _action.asStateFlow()

    private val _google = MutableStateFlow<GooglePending?>(null)
    val google: StateFlow<GooglePending?> = _google.asStateFlow()

    init {
        // Connexion, déconnexion ou session refusée au renouvellement : l'état suit les jetons.
        viewModelScope.launch {
            session.tokens.distinctUntilChangedBy { it?.sessionId to (it == null) }.collect { tokens ->
                if (tokens == null) _state.value = SessionState.SignedOut else loadMe()
            }
        }
    }

    fun loadMe() {
        viewModelScope.launch {
            if (_state.value !is SessionState.SignedIn) _state.value = SessionState.Loading
            try {
                _state.value = SessionState.SignedIn(api.me())
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                if (e.code == 401) session.close() else _state.value = SessionState.Offline(e.toUserMessage())
            } catch (e: Exception) {
                _state.value = SessionState.Offline(e.toUserMessage())
            }
        }
    }

    fun login(username: String, password: String) = act {
        session.open(api.login(username.trim(), password))
    }

    fun register(request: RegisterRequest) = act {
        api.register(request)
        // L'inscription crée déjà le profil : on enchaîne directement sur la connexion.
        session.open(api.login(request.username, request.password))
    }

    /** Jeton Google obtenu : compte existant ou lié par l'adresse → session ; sinon profil à compléter. */
    fun google(idToken: String) = act {
        when (val outcome = googleCall { api.google(idToken) }) {
            is GoogleOutcome.SignedIn -> session.open(outcome.tokens)
            is GoogleOutcome.NeedsProfile -> _google.value = GooglePending(idToken, outcome.needed)
        }
    }

    fun googleSignup(profile: GoogleSignup) = act {
        val pending = _google.value ?: return@act
        val outcome = try {
            googleCall { api.google(pending.idToken, profile) }
        } catch (e: ApiException) {
            // Jeton expiré (plus d'une heure) : il faut repasser par Google.
            if (e.code == 401) _google.value = null
            throw e
        }
        if (outcome is GoogleOutcome.SignedIn) {
            _google.value = null
            session.open(outcome.tokens)
        }
    }

    fun cancelGoogle() {
        _google.value = null
        clearMessages()
    }

    /** Message d'erreur affiché quand la fenêtre Google échoue avant tout appel au serveur. */
    fun googleFailed(message: String) = _action.update { it.copy(busy = false, error = message, info = null) }

    private suspend fun googleCall(block: suspend () -> GoogleOutcome): GoogleOutcome = try {
        block()
    } catch (e: ApiException) {
        throw when (e.code) {
            400 -> ApiException(400, listOf(AppText.get(R.string.google_error_profile)))
            401 -> ApiException(400, listOf(AppText.get(R.string.google_error_refused)))
            403 -> if (e.restriction == "suspended") e
                else ApiException(400, listOf(AppText.get(R.string.google_error_password_only)))
            409 -> ApiException(400, listOf(if (_google.value != null) AppText.get(R.string.google_error_username_taken)
                else AppText.get(R.string.google_error_linked_elsewhere)))
            503 -> ApiException(400, listOf(AppText.get(R.string.google_error_server_off)))
            else -> e
        }
    }

    fun sendEmailCode() = act {
        api.sendEmailCode()
        _action.update { it.copy(info = AppText.get(R.string.auth_code_sent)) }
    }

    fun confirmEmail(code: String) = act {
        api.confirmEmail(code.trim())
        _state.value = SessionState.SignedIn(api.me())
        _action.update { it.copy(info = AppText.get(R.string.auth_email_confirmed)) }
    }

    /** Toujours 202 (même adresse inconnue) : on passe à la saisie du code sans révéler si le compte existe. */
    fun forgotPassword(email: String, onSent: () -> Unit) = act {
        api.forgotPassword(email.trim())
        _action.update { it.copy(info = AppText.get(R.string.auth_reset_sent)) }
        onSent()
    }

    fun resetPassword(email: String, code: String, newPassword: String, onDone: () -> Unit) = act {
        try {
            api.resetPassword(email.trim(), code.trim(), newPassword)
        } catch (e: ApiException) {
            if (e.code == 401) throw ApiException(400, listOf(AppText.get(R.string.auth_reset_bad_code)))
            if (e.code == 400) throw ApiException(400, listOf(AppText.get(R.string.auth_reset_bad_password)))
            throw e
        }
        onDone()
        _action.update { it.copy(info = AppText.get(R.string.auth_password_changed)) }
    }

    fun logout() = act {
        try {
            runCatching { beforeLogout() }
            api.logout()
        } catch (_: IOException) {
            // Hors ligne ou session déjà expirée : on efface quand même les jetons locaux.
        } finally {
            session.close()
        }
    }

    /** Suppression définitive : oublier l'appareil pour les notifications, supprimer, puis effacer la session locale. */
    fun deleteAccount() = act {
        val me = (_state.value as? SessionState.SignedIn)?.me ?: return@act
        runCatching { beforeLogout() }
        api.deleteAccount(me.id)
        session.close()
    }

    fun clearMessages() = _action.update { it.copy(error = null, info = null) }

    private fun act(block: suspend () -> Unit) {
        if (_action.value.busy) return
        _action.value = ActionState(busy = true)
        viewModelScope.launch {
            try {
                block()
                _action.update { it.copy(busy = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _action.value = ActionState(error = e.toUserMessage())
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MatchoApplication
                AuthViewModel(app.api, app.session) { com.example.mymatchapp.data.push.Push.unregister(app, app.api) }
            }
        }
    }
}

fun Throwable.toUserMessage(): String = when (this) {
    is ApiException -> when (code) {
        400 -> details.takeIf { it.isNotEmpty() }?.joinToString("\n") ?: AppText.get(R.string.error_invalid)
        401 -> AppText.get(R.string.error_credentials)
        403 -> if (restriction == "suspended") AppText.get(R.string.error_suspended) else AppText.get(R.string.error_forbidden)
        404 -> AppText.get(R.string.error_not_found)
        409 -> if (retrySeconds != null) {
            val minutes = (retrySeconds.coerceAtMost(86_400L) + 59) / 60
            val remaining = if (minutes < 60) AppText.get(R.string.error_minutes, minutes) else AppText.get(R.string.error_hours_minutes, minutes / 60, minutes % 60)
            AppText.get(R.string.error_reblock_wait, remaining)
        } else AppText.get(R.string.error_conflict)
        422 -> AppText.get(R.string.error_media_refused)
        507 -> AppText.get(R.string.error_storage_full)
        429 -> AppText.get(R.string.error_too_many)
        503 -> AppText.get(R.string.error_unavailable)
        else -> details.firstOrNull() ?: AppText.get(R.string.error_server, code)
    }
    is IOException -> AppText.get(R.string.error_unreachable)
    else -> AppText.get(R.string.error_unexpected)
}
