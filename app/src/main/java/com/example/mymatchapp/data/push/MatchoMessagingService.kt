package com.example.mymatchapp.data.push

import com.example.mymatchapp.MatchoApplication
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Réveil FCM. Android laisse une dizaine de secondes à onMessageReceived (fil d'arrière-plan) : on
 * recharge la ressource indiquée par le type chez Matcho, puis SocialHub affiche l'alerte (sourdine,
 * réglage « Recevoir les alertes » et conversation ouverte respectés). Sans réseau ou session, rien.
 */
// FCM 26 remplace onNewToken (obsolète) par onRegistered, implémenté ci-dessous.
@android.annotation.SuppressLint("MissingFirebaseInstanceTokenRefresh")
class MatchoMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val type = message.data["t"]?.takeIf { it.length <= 16 } ?: return
        val app = application as MatchoApplication
        runBlocking { withTimeoutOrNull(9_000) { runCatching { app.social.wake(type) } } }
    }

    /** Jeton remis par FCM après [com.google.firebase.messaging.FirebaseMessaging.register] ou renouvelé. */
    override fun onRegistered(token: String) {
        val app = application as MatchoApplication
        val account = app.session.tokens.value?.userId
        app.appScope.launch { Push.registered(app, app.api, account, token) }
    }
}
