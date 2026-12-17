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
    val translation: String? = null,
    val language: String? = null,
) {
    companion object {
        const val TEXT = "TEXT"
        const val PHOTO = "PHOTO"
        /** GIF animé conservé tel quel par le serveur (image/gif). */
        const val GIF = "GIF"
        const val VOICE = "VOICE"
        const val GIFT = "GIFT"
    }
}

@Serializable
data class OutgoingMessage(val body: String)

/** GET /api/messages : une conversation (sans texte, à compléter par l'historique). */
@Serializable
data class ConversationRef(val peer: Long, val lastId: Long, val unread: Long = 0)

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
    /** MESSAGE, FRIEND, MATCH (resourceId = membre) ou CALL (resourceId = invitation). */
    val kind: String,
    val resourceId: String? = null,
    val createdAt: String? = null,
    val readAt: String? = null,
)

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
data class Ring(val id: String, val caller: Long, val recipient: Long, val expiresAt: String? = null)

/** Salle d'appel nominatif (POST accept, GET /api/calls/active). */
@Serializable
data class CallMatch(val room: String, val peer: Long, val initiator: Boolean)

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
