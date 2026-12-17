package com.example.mymatchapp.data.auth

import com.example.mymatchapp.data.api.ApiException
import com.example.mymatchapp.data.api.Tokens
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Source unique des jetons de la session.
 *
 * Le refresh token est à usage unique côté serveur : toute rotation (HTTP ou trame WebSocket
 * REFRESH) passe par [rotate], protégée par un seul verrou, et la nouvelle paire remplace
 * l'ancienne d'un coup.
 */
class SessionManager(private val store: TokenStore) {
    private val _tokens = MutableStateFlow(store.load())
    val tokens: StateFlow<Tokens?> = _tokens.asStateFlow()

    private val rotation = Mutex()

    fun open(tokens: Tokens) {
        store.save(tokens)
        _tokens.value = tokens
    }

    fun close() {
        store.clear()
        _tokens.value = null
    }

    /**
     * Renouvelle la paire après un 401 obtenu avec [failedJwt].
     * Si une autre coroutine a déjà renouvelé entre-temps, renvoie simplement la paire courante.
     * Un refus du serveur (401/403) ferme la session ; une erreur réseau est propagée sans déconnecter.
     *
     * @param exchange appel qui échange le refresh token contre une nouvelle paire
     * @return la nouvelle paire, ou null si la session est terminée
     */
    suspend fun refreshAfterUnauthorized(failedJwt: String, exchange: suspend (String) -> Tokens): Tokens? =
        rotate { current ->
            if (current.jwt != failedJwt) current else exchange(current.refreshToken)
        }

    /**
     * Exécute une rotation exclusive. [block] reçoit la paire courante et renvoie la nouvelle.
     * Sert aussi à la trame WebSocket REFRESH pendant un appel, pour ne jamais lancer
     * deux renouvellements en parallèle.
     */
    suspend fun rotate(block: suspend (Tokens) -> Tokens): Tokens? = rotation.withLock {
        val current = _tokens.value ?: return@withLock null
        try {
            val next = block(current)
            if (next !== current) open(next)
            next
        } catch (e: ApiException) {
            if (e.code == 401 || e.code == 403) {
                close()
                null
            } else {
                throw e
            }
        }
    }
}
