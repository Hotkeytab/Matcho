package com.example.mymatchapp.data.api

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID

@Serializable internal data class CodeQuery(val code: String)
@Serializable internal data class ContactResult(val username: String, val relation: String)
@Serializable internal data class GalleryImage(val id: String, val likes: Long, val liked: Boolean, val status: String? = null) {
    val path get() = "/api/cards/photos/$id"
}
@Serializable internal data class DatingCard(
    val id: Long, val username: String, val age: Int? = null, val country: String? = null,
    val bio: String? = null, val published: Boolean = false, val photos: List<GalleryImage> = emptyList(),
    val likes: Long = 0, val favorites: Long = 0, val saved: Boolean = false,
    val liked: Boolean = false, val friend: Boolean = false,
    val intent: String = "", val pet: Int? = null, val badge: String = "", val frame: Int? = null,
    /** Distance arrondie en km (2 = « moins de 2 km »), seulement si les deux positions sont connues. */
    val distance: Int? = null,
)
/** Position connue par le serveur (arrondie à 0,01°) et rayon de recherche en km. */
@Serializable internal data class Place(val located: Boolean = false, val radius: Int = 50)
@Serializable internal data class CardPage(val items: List<DatingCard>, val next: Long? = null)
@Serializable internal data class ChoiceResult(val matched: Boolean, val card: DatingCard)
internal enum class Choice { LIKE, PASS, SAVE, PHOTO }

internal class Discovery(private val api: MatchoApi, private val owner: Long) {
    suspend fun find(code: String): ContactResult = ApiJson.decodeFromString(
        api.send("POST", "/api/contact-code", api.json(CodeQuery.serializer(), CodeQuery(code)), owner = owner))
    suspend fun invite(code: String) {
        api.send("POST", "/api/contact-code/invite", api.json(CodeQuery.serializer(), CodeQuery(code)), owner = owner)
    }
    suspend fun mine(): DatingCard = ApiJson.decodeFromString(api.send("GET", "/api/cards/me", owner = owner))
    suspend fun publish(enabled: Boolean): DatingCard = ApiJson.decodeFromString(
        api.send("PUT", "/api/cards/visibility?enabled=$enabled", owner = owner))
    suspend fun upload(bytes: ByteArray, id: UUID): DatingCard {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", "gallery.jpg", bytes.toRequestBody("image/jpeg".toMediaType())).build()
        return ApiJson.decodeFromString(api.send("PUT", "/api/cards/photos/$id", body, owner = owner))
    }
    suspend fun reportPhoto(photo: GalleryImage, reason: String) {
        api.send("POST", "${photo.path}/reports", api.json(ReportReason.serializer(), ReportReason(reason)), owner = owner)
    }
    suspend fun delete(photo: GalleryImage): DatingCard = ApiJson.decodeFromString(
        api.send("DELETE", photo.path, owner = owner))
    suspend fun place(): Place = ApiJson.decodeFromString(api.send("GET", "/api/cards/place", owner = owner))
    /** Arrondi à 0,01° (environ 1 km) dès le téléphone : la position exacte ne part jamais. */
    suspend fun locate(lat: Double, lon: Double): Place {
        fun round(v: Double) = kotlin.math.round(v * 100.0) / 100.0
        return ApiJson.decodeFromString(api.send("PUT",
            "/api/cards/place?lat=${round(lat)}&lon=${round(lon)}", owner = owner))
    }
    suspend fun forgetPlace(): Place = ApiJson.decodeFromString(api.send("DELETE", "/api/cards/place", owner = owner))
    suspend fun radius(km: Int): Place = ApiJson.decodeFromString(api.send("PUT", "/api/cards/radius?km=$km", owner = owner))
    suspend fun page(saved: Boolean, after: Long): CardPage = ApiJson.decodeFromString(
        api.send("GET", "/api/cards?saved=$saved&after=$after", owner = owner))
    suspend fun choose(card: DatingCard, action: Choice, photo: GalleryImage? = null): ChoiceResult {
        val enabled = when (action) {
            Choice.SAVE -> !card.saved
            Choice.PHOTO -> !requireNotNull(photo).liked
            else -> true
        }
        val suffix = photo?.let { "&photo=${it.id}" }.orEmpty()
        return ApiJson.decodeFromString(api.send("PUT",
            "/api/cards/${card.id}/choice?action=$action&enabled=$enabled$suffix", owner = owner))
    }
}

internal fun contactCode(input: String): String? = input.trim().replace("-", "").replace(" ", "")
    .uppercase(java.util.Locale.ROOT).takeIf { it.matches(Regex("[A-HJ-NP-Z2-9]{12}")) }
