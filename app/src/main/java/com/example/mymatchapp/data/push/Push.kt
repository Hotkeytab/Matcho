package com.example.mymatchapp.data.push

import android.content.Context
import android.content.SharedPreferences
import com.example.mymatchapp.BuildConfig
import com.example.mymatchapp.data.api.ApiJson
import com.example.mymatchapp.data.api.MatchoApi
import com.example.mymatchapp.data.social.AlertLedger
import com.example.mymatchapp.data.social.FriendGraph
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Notifications appli fermée par Firebase Cloud Messaging. Le serveur Matcho n'envoie que le type
 * d'événement ; l'appli recharge ensuite le contenu avec son JWT et affiche l'alerte habituelle.
 * Sans app/google-services.json au moment de la compilation, tout est désactivé (alertes seulement
 * quand l'appli tourne, comme avant). Le jeton d'appareil n'est jamais journalisé.
 */
object Push {
    private const val PREFS = "matcho_push"
    private const val SENT = "sent"
    private const val SENT_AT = "sent_at"
    /** Dernier jeton remis par FCM (onRegistered). */
    private const val TOKEN = "token"
    /** Le jeton est renvoyé au serveur au moins une fois par jour (comptes réattribués, base restaurée). */
    private const val RESEND_MS = 24 * 3600_000L

    val configured: Boolean get() = BuildConfig.FCM_APP_ID.isNotEmpty() && BuildConfig.FCM_API_KEY.isNotEmpty()

    /** Initialise Firebase à la main (sans plugin google-services). Retourne faux si non configuré. */
    fun init(context: Context): Boolean {
        if (!configured) return false
        return runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context, FirebaseOptions.Builder()
                    .setApplicationId(BuildConfig.FCM_APP_ID)
                    .setApiKey(BuildConfig.FCM_API_KEY)
                    .setProjectId(BuildConfig.FCM_PROJECT_ID)
                    .setGcmSenderId(BuildConfig.FCM_SENDER_ID)
                    .build())
            }
            true
        }.getOrDefault(false)
    }

    private fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Demande l'inscription FCM (API 26 : le jeton arrive dans [MatchoMessagingService.onRegistered]).
     * Un jeton déjà connu est renvoyé tout de suite au serveur pour [account].
     */
    suspend fun register(context: Context, api: MatchoApi, account: Long) {
        if (account <= 0 || !init(context)) return
        prefs(context).getString(TOKEN, null)?.let { send(context, api, account, it) }
        runCatching { FirebaseMessaging.getInstance().register() }
    }

    /** Jeton remis par FCM : mémorisé, puis envoyé au serveur pour le compte connecté. */
    suspend fun registered(context: Context, api: MatchoApi, account: Long?, token: String) {
        prefs(context).edit().putString(TOKEN, token).apply()
        if (account != null && account > 0) send(context, api, account, token)
    }

    /**
     * Envoie le jeton au serveur sans répéter un envoi récent. Erreur réseau : nouvelle tentative au
     * prochain démarrage ou changement de session.
     */
    private suspend fun send(context: Context, api: MatchoApi, account: Long, token: String) {
        val prefs = prefs(context)
        val key = "$account|$token"
        if (prefs.getString(SENT, null) == key &&
            System.currentTimeMillis() - prefs.getLong(SENT_AT, 0) < RESEND_MS) return
        runCatching { api.registerPush(token) }.onSuccess {
            prefs.edit().putString(SENT, key).putLong(SENT_AT, System.currentTimeMillis()).apply()
        }
    }

    /** Avant la déconnexion (JWT encore valide) : le serveur oublie cet appareil. */
    suspend fun unregister(context: Context, api: MatchoApi) {
        if (!configured) return
        val token = prefs(context).getString(SENT, null)?.substringAfter('|') ?: return
        withTimeoutOrNull(5_000) { runCatching { api.unregisterPush(token) } }
    }

    /**
     * Session fermée : le jeton local est détruit, un ancien envoi en attente ne réveillera plus
     * l'appareil (le serveur l'oublie à la première réponse UNREGISTERED).
     */
    fun forget(context: Context) {
        prefs(context).edit().clear().apply()
        if (!init(context)) return
        runCatching { FirebaseMessaging.getInstance().unregister() }
    }
}

/** Mémoire des alertes déjà montrées, conservée entre deux lancements (aucun contenu de message). */
class PrefsAlertLedger(context: Context) : AlertLedger {
    private val prefs = context.getSharedPreferences("matcho_alert_ledger", Context.MODE_PRIVATE)

    override fun lastMessage(account: Long) = prefs.getLong("m$account", 0L)

    @Synchronized
    override fun setLastMessage(account: Long, id: Long) {
        if (account > 0 && id > lastMessage(account)) prefs.edit().putLong("m$account", id).apply()
    }

    override fun graph(account: Long): FriendGraph? = prefs.getString("g$account", null)?.let {
        runCatching { ApiJson.decodeFromString(FriendGraph.serializer(), it) }.getOrNull()
    }

    override fun setGraph(account: Long, graph: FriendGraph) {
        if (account > 0) prefs.edit().putString("g$account", ApiJson.encodeToString(FriendGraph.serializer(), graph)).apply()
    }

    fun clear() = prefs.edit().clear().apply()
}
