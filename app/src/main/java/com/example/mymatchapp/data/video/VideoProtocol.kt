package com.example.mymatchapp.data.video

import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.api.Tokens
import kotlinx.serialization.Serializable

/** Trames de /ws/video (WebSocket native, un objet JSON par trame texte). Voir MATCHO-API.md. */

@Serializable
data class Signal(val kind: String, val data: String) {
    companion object {
        const val OFFER = "OFFER"
        const val ANSWER = "ANSWER"
        const val CAPTURE = "CAPTURE"
        const val ICE = "ICE"
        /** Caméra « on » / « off » pendant un appel entre amis. */
        const val CAMERA = "CAMERA"
    }
}

/** Commande envoyée au serveur. Les champs nuls ne sont pas sérialisés. */
@Serializable
data class VideoCommand(
    val type: String,
    val room: String? = null,
    val signal: Signal? = null,
    val reason: String? = null,
    val refreshToken: String? = null,
) {
    companion object {
        val Join = VideoCommand("JOIN")
        val Ping = VideoCommand("PING")
        val Leave = VideoCommand("LEAVE")
        fun next(room: String) = VideoCommand("NEXT", room = room)
        /** Appel entre amis : rattache la socket à la salle retournée par accept ou /api/calls/active. */
        fun attach(room: String) = VideoCommand("ATTACH", room = room)
        fun signal(room: String, signal: Signal) = VideoCommand("SIGNAL", room = room, signal = signal)
        fun report(room: String, reason: String) = VideoCommand("REPORT", room = room, reason = reason)
        fun refresh(refreshToken: String) = VideoCommand("REFRESH", refreshToken = refreshToken)
    }
}

@Serializable
data class MatchInfo(val room: String, val peer: Long, val initiator: Boolean)

/**
 * Événement reçu : WAITING, MATCHED (match + peer), SIGNAL, ENDED, PONG, REFRESHED (tokens)
 * ou ERROR_400 / ERROR_401 / ERROR_409 / ERROR_429.
 */
@Serializable
data class VideoEvent(
    val type: String,
    val room: String? = null,
    val match: MatchInfo? = null,
    val signal: Signal? = null,
    val peer: MemberCard? = null,
    val tokens: Tokens? = null,
)

/** Candidat ICE transporté dans Signal.data (format propre au client Matcho, identique des deux côtés). */
@Serializable
data class IceCandidateDto(val sdpMid: String?, val sdpMLineIndex: Int, val candidate: String)

/** GET /api/matches/ice */
@Serializable
data class IceConfiguration(val iceServers: List<IceServerDto> = emptyList(), val expiresAt: Long? = null)

@Serializable
data class IceServerDto(val urls: List<String>, val username: String? = null, val credential: String? = null)

/** PATCH /api/encounters/{room} : seuls les champs présents sont modifiés. */
@Serializable
data class EncounterUpdate(val liked: Boolean? = null, val favorite: Boolean? = null)

@Serializable
data class Encounter(
    val room: String,
    val peer: Long,
    val liked: Boolean = false,
    val favorite: Boolean = false,
    /** Vrai si l'amitié est réciproque : like mutuel = match. */
    val friend: Boolean = false,
)
