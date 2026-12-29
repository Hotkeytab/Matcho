package com.example.mymatchapp.data.social

import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Formats JSON du backend (voir MATCHO-API.md). Les Instant arrivent en chaînes ISO-8601 UTC. */

@Serializable
data class DirectMessage(
    val id: Long,
    val sender: Long,
    val recipient: Long,
    /** Texte ; chemin /api/media/{uuid} pour PHOTO/GIF/VOICE ; identifiant du cadeau pour GIFT. */
    val body: String,
    val sentAt: String? = null,
    val readAt: String? = null,
    val kind: String = TEXT,
    /** Traduction côté destinataire (si activée des deux côtés). */
    val clientId: String? = null,
    val translation: String? = null,
    val language: String? = null,
    /** Une réaction par membre (codes de [Reactions]). */
    val reactions: List<Reaction> = emptyList(),
    val editedAt: String? = null,
    val canReact: Boolean = true,
    /** État d'une photo à vue unique : READY, OPENED ou EXPIRED (null hors ONCE ou envoi local). */
    val once: String? = null,
    val replyTo: Long? = null,
    val expiresAt: String? = null,
    val moment: Int? = null,
) {
    /** Photo à vue unique encore ouvrable (un envoi local sans état compte comme prêt). */
    val onceReady: Boolean get() = kind == ONCE && (once == null || once == ONCE_READY)
    companion object {
        const val WITHDRAWN = "WITHDRAWN"
        const val TEXT = "TEXT"
        const val PHOTO = "PHOTO"
        /** GIF animé conservé tel quel par le serveur (image/gif). */
        const val GIF = "GIF"
        const val VOICE = "VOICE"
        const val COMPLIMENT = "COMPLIMENT"
        const val GIFT = "GIFT"
        /** Photo à vue unique : jamais affichée en miniature, ouverte une seule fois puis effacée. */
        const val ONCE = "ONCE"
        const val ONCE_READY = "READY"
        const val ONCE_OPENED = "OPENED"
        const val ONCE_EXPIRED = "EXPIRED"
    }
}

@Serializable
data class Reaction(val member: Long, val emoji: String)

/** Codes acceptés par le serveur, dans l'ordre de la barre de réactions. */
object Reactions {
    val codes = listOf("love", "haha", "wow", "sad", "angry", "like")
    private val glyphs = mapOf(
        "love" to "❤️", "haha" to "😂", "wow" to "😮", "sad" to "😢", "angry" to "😡", "like" to "👍",
    )
    private val labels = mapOf(
        "love" to com.example.mymatchapp.R.string.reaction_love, "haha" to com.example.mymatchapp.R.string.reaction_haha,
        "wow" to com.example.mymatchapp.R.string.reaction_wow, "sad" to com.example.mymatchapp.R.string.reaction_sad,
        "angry" to com.example.mymatchapp.R.string.reaction_angry, "like" to com.example.mymatchapp.R.string.reaction_like,
    )
    fun glyph(code: String) = glyphs[code] ?: "❤️"
    fun label(code: String) = labels[code]?.let { com.example.mymatchapp.ui.i18n.AppText.get(it) } ?: code
}

/**
 * Réactions affichées : celles du serveur, la mienne remplacée par [mine] si un changement local
 * est en attente (`""` = retirée, null = aucun changement local).
 */
fun effectiveReactions(server: List<Reaction>, me: Long, mine: String?): List<Reaction> {
    if (mine == null) return server
    val others = server.filter { it.member != me }
    return if (mine.isEmpty()) others else others + Reaction(me, mine)
}

@Serializable
data class OutgoingMessage(val body: String)

/** GET /api/messages : une conversation (sans texte, à compléter par l'historique). */
@Serializable
data class ConversationRef(
    val peer: Long,
    val lastId: Long,
    val unread: Long = 0,
    val muted: Boolean = false,
    val lastEditedAt: String? = null,
)

@Serializable
data class FriendGraph(
    val incoming: List<Long> = emptyList(),
    val outgoing: List<Long> = emptyList(),
    val friends: List<Long> = emptyList(),
)

@Serializable
data class EncounterEntry(
    val room: String,
    val peer: Long,
    val startedAt: String? = null,
    val direct: Boolean = false,
    val liked: Boolean = false,
    val favorite: Boolean = false,
    val friend: Boolean = false,
    val matched: Boolean = false,
)

@Serializable
data class GiftOffer(val id: String, val coins: Int, val url: String? = null)

@Serializable
data class Wallet(val balance: Int = 0, val history: List<WalletMovement> = emptyList())

@Serializable
data class WalletMovement(val amount: Int, val createdAt: String? = null, val product: String? = null)

@Serializable
data class Notices(val unread: Long = 0, val items: List<Notice> = emptyList())

@Serializable
data class Notice(
    val id: Long,
    /**
     * MESSAGE (resourceId = message), FRIEND, MATCH (resourceId = membre), CALL (resourceId = invitation)
     * ou REACTION (resourceId = `membre:message:code`).
     */
    val kind: String,
    val resourceId: String? = null,
    val createdAt: String? = null,
    val readAt: String? = null,
) {
    /** Réaction à l'un de mes messages, ou null si l'alerte n'en est pas une valide. */
    val reaction: ReactionNotice? get() {
        if (kind != "REACTION") return null
        val parts = resourceId?.split(':') ?: return null
        if (parts.size != 3 || parts[2] !in Reactions.codes) return null
        val member = parts[0].toLongOrNull()?.takeIf { it > 0 } ?: return null
        val message = parts[1].toLongOrNull()?.takeIf { it > 0 } ?: return null
        return ReactionNotice(member, message, parts[2])
    }
}

data class ReactionNotice(val member: Long, val messageId: Long, val emoji: String)

@Serializable
data class Preferences(
    val country: String? = null,
    val gender: String? = null,
    val minAge: Int? = null,
    val maxAge: Int? = null,
    val language: String? = null,
    val translation: Boolean = false,
    val notifications: Boolean = true,
    val showPresence: Boolean = true,
)

/** PUT /api/profiles/{profileId} : remplacement complet des champs texte du profil. */
@Serializable
data class ProfileUpdate(
    val bio: String? = null,
    val location: String? = null,
    val website: String? = null,
    val socialLinks: String? = null,
)

@Serializable
data class ProfileDto(
    val id: Long,
    val photo: String? = null,
    val bio: String? = null,
    val location: String? = null,
    val website: String? = null,
    val socialLinks: String? = null,
)

@Serializable
data class PhotoUrl(val url: String)

/** Sonnerie d'un appel entre amis (45 s). */
@Serializable
data class Ring(val id: String, val caller: Long, val recipient: Long, val expiresAt: String? = null, val ringing: Boolean = false,
    /** Appel vocal (caméras éteintes au départ) ; faux pour un appel vidéo ou un ancien serveur. */
    val voice: Boolean = false)

/** Salle d'appel nominatif (POST accept, GET /api/calls/active). */
@Serializable
data class CallMatch(val room: String, val peer: Long, val initiator: Boolean, val voice: Boolean = false)

// --- Dates --------------------------------------------------------------------------------------

/** Instant ISO-8601 (fraction de 0 à 9 chiffres, suffixe Z) → millisecondes Unix, sans java.time (API 24). */
fun parseInstant(value: String?): Long? {
    if (value.isNullOrBlank()) return null
    return runCatching {
        val trimmed = value.removeSuffix("Z")
        val dot = trimmed.indexOf('.')
        val base = if (dot >= 0) trimmed.substring(0, dot) else trimmed
        val fraction = if (dot >= 0) trimmed.substring(dot + 1).padEnd(3, '0').take(3).toLong() else 0L
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
        format.parse(base)!!.time + fraction
    }.getOrNull()
}
