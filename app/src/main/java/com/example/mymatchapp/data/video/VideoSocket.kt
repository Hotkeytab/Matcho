package com.example.mymatchapp.data.video

import com.example.mymatchapp.data.api.ApiJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import kotlin.time.Duration.Companion.seconds

/** Ce qui sort de la socket : ouverture, trame décodée, ou fermeture (code + éventuelle erreur). */
sealed interface SocketEvent {
    data object Opened : SocketEvent
    data class Frame(val event: VideoEvent) : SocketEvent
    data class Closed(val code: Int, val error: Throwable?) : SocketEvent
}

/**
 * Canal de signalisation /ws/video. Une seule connexion par compte : ouvrir une nouvelle instance
 * après fermeture. Le JWT part dans l'en-tête Authorization de la requête initiale.
 * Ne jamais journaliser les trames (elles peuvent contenir le refresh token).
 */
class VideoSocket(
    private val http: OkHttpClient,
    private val url: String,
    private val scope: CoroutineScope,
) {
    private val events = Channel<SocketEvent>(Channel.UNLIMITED)
    val incoming: Flow<SocketEvent> = events.receiveAsFlow()

    private var socket: WebSocket? = null
    private var heartbeat: Job? = null

    fun connect(jwt: String) {
        check(socket == null) { "Socket déjà ouverte" }
        val request = Request.Builder().url(url).header("Authorization", "Bearer $jwt").build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                events.trySend(SocketEvent.Opened)
                heartbeat = scope.launch {
                    // PING toutes les 20 s, en recherche comme en appel.
                    while (isActive) {
                        delay(20.seconds)
                        send(VideoCommand.Ping)
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { ApiJson.decodeFromString(VideoEvent.serializer(), text) }
                    .onSuccess { events.trySend(SocketEvent.Frame(it)) }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                finish(code, null)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                finish(response?.code ?: -1, t)
            }
        })
    }

    fun send(command: VideoCommand): Boolean =
        socket?.send(ApiJson.encodeToString(VideoCommand.serializer(), command)) ?: false

    fun close() {
        heartbeat?.cancel()
        socket?.close(1000, null)
    }

    private fun finish(code: Int, error: Throwable?) {
        heartbeat?.cancel()
        socket = null
        events.trySend(SocketEvent.Closed(code, error))
    }
}
