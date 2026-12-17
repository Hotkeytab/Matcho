package com.example.mymatchapp.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mymatchapp.MatchoApplication
import com.example.mymatchapp.data.api.ApiException
import com.example.mymatchapp.data.api.MatchoApi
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

class AuthViewModel(
    private val api: MatchoApi,
    private val session: SessionManager,
) : ViewModel() {

    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _action = MutableStateFlow(ActionState())
    val action: StateFlow<ActionState> = _action.asStateFlow()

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

    fun sendEmailCode() = act {
        api.sendEmailCode()
        _action.update { it.copy(info = "Code envoyé. Vérifie ta boîte mail (valable 10 minutes).") }
    }

    fun confirmEmail(code: String) = act {
        api.confirmEmail(code.trim())
        _state.value = SessionState.SignedIn(api.me())
        _action.update { it.copy(info = "Adresse e-mail confirmée.") }
    }

    /** Toujours 202 (même adresse inconnue) : on passe à la saisie du code sans révéler si le compte existe. */
    fun forgotPassword(email: String, onSent: () -> Unit) = act {
        api.forgotPassword(email.trim())
        _action.update { it.copy(info = "Si un compte correspond, un code vient d'être envoyé (valable 10 minutes).") }
        onSent()
    }

    fun resetPassword(email: String, code: String, newPassword: String, onDone: () -> Unit) = act {
        try {
            api.resetPassword(email.trim(), code.trim(), newPassword)
        } catch (e: ApiException) {
            if (e.code == 401) throw ApiException(400, listOf("Code invalide, expiré ou déjà utilisé."))
            if (e.code == 400) throw ApiException(400, listOf("Nouveau mot de passe invalide (12 caractères minimum)."))
            throw e
        }
        onDone()
        _action.update { it.copy(info = "Mot de passe changé. Connecte-toi avec le nouveau.") }
    }

    fun logout() = act {
        try {
            api.logout()
        } catch (_: IOException) {
            // Hors ligne ou session déjà expirée : on efface quand même les jetons locaux.
        } finally {
            session.close()
        }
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
                AuthViewModel(app.api, app.session)
            }
        }
    }
}

fun Throwable.toUserMessage(): String = when (this) {
    is ApiException -> when (code) {
        400 -> details.takeIf { it.isNotEmpty() }?.joinToString("\n") ?: "Données invalides."
        401 -> "Identifiant, mot de passe ou code incorrect."
        403 -> "Accès refusé."
        404 -> "Introuvable."
        409 -> "Ce nom d'utilisateur, cet e-mail ou ce téléphone est déjà utilisé."
        429 -> "Trop de tentatives. Réessaie dans un moment."
        503 -> "Service indisponible (l'envoi d'e-mails n'est pas configuré sur le serveur)."
        else -> details.firstOrNull() ?: "Erreur serveur ($code)."
    }
    is IOException -> "Serveur injoignable. Vérifie que le backend tourne et ta connexion."
    else -> "Réponse inattendue du serveur."
}
