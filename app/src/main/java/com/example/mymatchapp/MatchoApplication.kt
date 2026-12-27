package com.example.mymatchapp

import android.app.Application
import com.example.mymatchapp.data.api.MatchoApi
import com.example.mymatchapp.data.auth.SessionManager
import com.example.mymatchapp.data.auth.TokenStore
import com.example.mymatchapp.data.media.PrivateImages
import com.example.mymatchapp.data.social.AlertNotifier
import com.example.mymatchapp.data.social.MessageOutbox
import com.example.mymatchapp.data.social.SocialHub
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Conteneur de dépendances manuel : une seule instance de session, de client HTTP et de hub social. */
class MatchoApplication : Application() {
    lateinit var session: SessionManager
        private set
    lateinit var api: MatchoApi
        private set
    lateinit var social: SocialHub
        private set
    internal lateinit var outbox: MessageOutbox
        private set
    lateinit var images: PrivateImages
        private set

    /** Portée de l'application (survit aux écrans, jamais annulée). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        com.example.mymatchapp.ui.i18n.AppText.init(this)
        session = SessionManager(TokenStore(this))
        val http = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            // Libellé de l'appareil dans GET /api/auth/sessions (aucune donnée personnelle).
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
            }
            .build()
        api = MatchoApi(BuildConfig.API_BASE_URL, http, session)
        val ledger = com.example.mymatchapp.data.push.PrefsAlertLedger(this)
        social = SocialHub(api, session, appScope, ledger)
        images = PrivateImages(api)
        outbox = MessageOutbox(this)
        // Alertes système (réglage « Recevoir les alertes »), retirées à la lecture et à la déconnexion.
        val notifier = AlertNotifier(this)
        social.alertSink = { alert -> notifier.show(alert, social.myId) }
        social.alertCancel = notifier::cancel
        // Notifications appli fermée : appareil enregistré à la connexion, jeton détruit à la déconnexion.
        appScope.launch {
            var signedIn = false
            session.tokens.collect { tokens ->
                if (tokens == null) {
                    notifier.cancelAll()
                    if (signedIn) {
                        com.example.mymatchapp.data.push.Push.forget(this@MatchoApplication)
                        ledger.clear()
                    }
                    signedIn = false
                } else {
                    signedIn = true
                    // Jamais pendant un appel vidéo : un appel HTTP pourrait renouveler le JWT et couper la socket.
                    if (!social.videoPaused) com.example.mymatchapp.data.push.Push.register(this@MatchoApplication, api, tokens.userId)
                }
            }
        }
    }

    private companion object {
        // En-tête HTTP : ASCII imprimable uniquement.
        val USER_AGENT = "Winek Android ${BuildConfig.VERSION_NAME} - ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"
            .filter { it.code in 0x20..0x7E }
    }
}
