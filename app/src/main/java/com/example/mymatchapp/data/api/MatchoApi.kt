package com.example.mymatchapp.data.api

import com.example.mymatchapp.data.auth.SessionManager
import com.example.mymatchapp.data.social.CallMatch
import com.example.mymatchapp.data.social.ConversationRef
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.data.social.EncounterEntry
import com.example.mymatchapp.data.social.FriendGraph
import com.example.mymatchapp.data.social.GiftOffer
import com.example.mymatchapp.data.social.Notices
import com.example.mymatchapp.data.social.OutgoingMessage
import com.example.mymatchapp.data.social.PhotoUrl
import com.example.mymatchapp.data.social.Preferences
import com.example.mymatchapp.data.social.ProfileDto
import com.example.mymatchapp.data.social.ProfileUpdate
import com.example.mymatchapp.data.social.Ring
import com.example.mymatchapp.data.social.Wallet
import com.example.mymatchapp.data.video.Encounter
import com.example.mymatchapp.data.video.EncounterUpdate
import com.example.mymatchapp.data.video.IceConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Response
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Erreur HTTP du backend, avec son vrai code (400, 401, 404, 409, 429, 503...). [restriction] reprend
 * l'en-tête X-Matcho-Restriction d'un 403 (« adult », « suspended »).
 */
class ApiException(
    val code: Int,
    val details: List<String> = emptyList(),
    val retrySeconds: Long? = null,
    val restriction: String? = null,
) :
    IOException("HTTP $code${if (details.isEmpty()) "" else ": " + details.joinToString()}")

/**
 * Client REST Matcho. Ajoute le Bearer, et seul un 401 déclenche un renouvellement
 * (unique, sérialisé par [SessionManager]) suivi d'une seule nouvelle tentative.
 */
class MatchoApi(
    private val baseUrl: String,
    val http: OkHttpClient,
    private val session: SessionManager,
) {
    private val clock = ServerClock()
    fun serverTimeMillis(): Long? = clock.now()

    // --- Authentification -------------------------------------------------------------------

    suspend fun register(request: RegisterRequest) {
        send("POST", "/api/users/register", body = json(RegisterRequest.serializer(), request), auth = false)
    }

    suspend fun login(username: String, password: String): Tokens {
        val raw = send("POST", "/api/authenticate", json(LoginRequest.serializer(), LoginRequest(username, password)), auth = false)
        // 202 sans corps = seconde étape administrateur, non prise en charge dans l'app membre.
        if (raw.isBlank()) throw ApiException(202, listOf("Compte administrateur : connexion non prise en charge"))
        return ApiJson.decodeFromString(Tokens.serializer(), raw)
    }

    /**
     * Connexion avec Google : jeton d'identité vérifié par le serveur. Sans [profile], un nouveau membre
     * reçoit [GoogleOutcome.NeedsProfile] ; avec, le compte est créé et la session ouverte.
     */
    suspend fun google(idToken: String, profile: GoogleSignup? = null): GoogleOutcome {
        val raw = send("POST", "/api/auth/google", json(GoogleLoginRequest.serializer(), GoogleLoginRequest(idToken, profile)), auth = false)
        val body = ApiJson.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonObject ?: throw ApiException(502)
        return if ("jwt" in body) GoogleOutcome.SignedIn(ApiJson.decodeFromJsonElement(Tokens.serializer(), body))
        else GoogleOutcome.NeedsProfile(ApiJson.decodeFromJsonElement(GoogleProfileNeeded.serializer(), body))
    }

    /** Échange HTTP du refresh token. À n'appeler que via [SessionManager] (jamais pendant un appel vidéo). */
    private suspend fun exchange(refreshToken: String): Tokens {
        val raw = send("POST", "/api/auth/refresh", json(RefreshRequest.serializer(), RefreshRequest(refreshToken)), auth = false)
        return ApiJson.decodeFromString(Tokens.serializer(), raw)
    }

    suspend fun logout() {
        send("POST", "/api/auth/logout")
    }

    suspend fun me(): Me = get("/api/me", Me.serializer())

    /** Supprime définitivement son propre compte (204). Le serveur révoque aussi toutes ses sessions. */
    suspend fun deleteAccount(owner: Long) {
        send("DELETE", "/api/users/$owner", owner = owner)
    }

    internal suspend fun profileForComparison(owner: Long): ByteArray = authorized(owner) { jwt ->
        execute("GET", "/api/photo/$owner", null, jwt, emptyMap()) { it.body.bytes() }
    }

    internal suspend fun removePhotoBadge(owner: Long) {
        send("DELETE", "/api/selfie/photo", owner = owner)
    }

    internal suspend fun selfie(owner: Long, step: SelfieStep?, compare: Boolean = false): SelfieStep {
        val path = if (step == null) "/api/selfie?compare=$compare" else "/api/selfie/step"
        val body = step?.let { json(SelfieStep.serializer(), it) }
        return ApiJson.decodeFromString(SelfieStep.serializer(), send("POST", path, body, owner = owner))
    }

    suspend fun sendEmailCode() {
        send("POST", "/api/auth/email/send")
    }

    suspend fun confirmEmail(code: String) {
        send("POST", "/api/auth/email/confirm", json(EmailConfirmation.serializer(), EmailConfirmation(code)))
    }

    // --- Compte et sécurité ---------------------------------------------------------------

    /** PUT /api/users/{id} : seuls les champs non nuls changent ; la date de naissance ne se fixe qu'une fois. */
    suspend fun updateAccount(userId: Long, update: AccountUpdate) {
        send("PUT", "/api/users/$userId", json(AccountUpdate.serializer(), update))
    }

    /** Change le mot de passe ; le serveur révoque ensuite toutes les sessions (400 si l'actuel est faux). */
    suspend fun changePassword(current: String, next: String) {
        send("POST", "/api/auth/password", json(PasswordChange.serializer(), PasswordChange(current, next)))
    }

    suspend fun devices(): List<Device> = get("/api/auth/sessions", ListSerializer(Device.serializer()))

    suspend fun revokeDevice(id: String) {
        send("DELETE", "/api/auth/sessions/$id")
    }

    suspend fun revokeAllDevices() {
        send("DELETE", "/api/auth/sessions")
    }

    /** Public : 202 même pour une adresse inconnue. */
    suspend fun forgotPassword(email: String) {
        send("POST", "/api/auth/password/forgot", json(ForgotPassword.serializer(), ForgotPassword(email)), auth = false)
    }

    /** Public : 204, 401 si le code est invalide ou déjà utilisé. */
    suspend fun resetPassword(email: String, code: String, newPassword: String) {
        send("POST", "/api/auth/password/reset", json(ResetPassword.serializer(), ResetPassword(email, code, newPassword)), auth = false)
    }

    // --- Membres ----------------------------------------------------------------------------

    suspend fun member(id: Long): MemberCard = get("/api/members/$id", MemberCard.serializer())

    suspend fun members(ids: List<Long>): List<MemberCard> {
        if (ids.isEmpty()) return emptyList()
        require(ids.size <= 50) { "50 fiches au maximum" }
        return get("/api/members?ids=${ids.joinToString(",")}", ListSerializer(MemberCard.serializer()))
    }

    // --- Vidéo ------------------------------------------------------------------------------

    /** Serveurs STUN/TURN pour la PeerConnection (liste vide en local, suffisant sur émulateur/Wi-Fi). */
    suspend fun iceServers(): IceConfiguration = get("/api/matches/ice", IceConfiguration.serializer())

    /** Météo de la zone arrondie : le serveur interroge MET Norway une seule fois pour tous ses membres. */
    suspend fun weather(lat: Double, lon: Double): ZoneWeather =
        get("/api/weather?lat=$lat&lon=$lon", ZoneWeather.serializer())

    /** Like secret après une rencontre. friend=true dans la réponse = like réciproque = match. */
    suspend fun likeEncounter(room: String, liked: Boolean = true): Encounter {
        val raw = send("PATCH", "/api/encounters/$room", json(EncounterUpdate.serializer(), EncounterUpdate(liked = liked)))
        return ApiJson.decodeFromString(Encounter.serializer(), raw)
    }

    /** Jeton d'accès courant, pour l'en-tête Authorization de la WebSocket et du flux SSE. */
    fun currentJwt(): String? = session.tokens.value?.jwt

    /** Rencontres passées (50 par page, plus récentes d'abord). */
    suspend fun encounters(page: Int = 0, favorites: Boolean = false, likes: Boolean = false): List<EncounterEntry> =
        get("/api/encounters?page=$page&favorites=$favorites&likes=$likes", ListSerializer(EncounterEntry.serializer()))

    suspend fun updateEncounter(room: String, liked: Boolean? = null, favorite: Boolean? = null): EncounterEntry {
        val raw = send("PATCH", "/api/encounters/$room", json(EncounterUpdate.serializer(), EncounterUpdate(liked, favorite)))
        return ApiJson.decodeFromString(EncounterEntry.serializer(), raw)
    }

    // --- Messagerie privée ------------------------------------------------------------------

    suspend fun conversations(page: Int = 0): List<ConversationRef> =
        get("/api/messages?page=$page", ListSerializer(ConversationRef.serializer()))

    /** 50 messages, du plus récent au plus ancien ; [before] exclusif pour remonter. */
    suspend fun history(peer: Long, before: Long? = null): List<DirectMessage> =
        get("/api/messages/$peer${before?.let { "?before=$it" }.orEmpty()}", ListSerializer(DirectMessage.serializer()))

    suspend fun visibleMessages(peer: Long, ids: List<Long>, owner: Long): List<DirectMessage> {
        require(ids.size in 1..300)
        val raw = send("GET", "/api/messages/$peer/visible?ids=${ids.joinToString(",")}", owner = owner)
        return ApiJson.decodeFromString(ListSerializer(DirectMessage.serializer()), raw)
    }

    suspend fun editMessage(peer: Long, id: Long, text: String, owner: Long): DirectMessage {
        val raw = send("PUT", "/api/messages/$peer/$id",
            json(OutgoingMessage.serializer(), OutgoingMessage(text)), owner = owner)
        return ApiJson.decodeFromString(DirectMessage.serializer(), raw)
    }

    suspend fun deleteMessage(peer: Long, id: Long, everyone: Boolean, owner: Long) {
        send("DELETE", "/api/messages/$peer/$id?everyone=$everyone", owner = owner)
    }

    suspend fun clearConversation(peer: Long, through: Long, owner: Long) {
        send("DELETE", "/api/messages/$peer?through=$through", owner = owner)
    }

    suspend fun muteConversation(peer: Long, muted: Boolean, owner: Long) {
        send("PUT", "/api/messages/$peer/mute?muted=$muted", owner = owner)
    }

    suspend fun incomingMessage(id: Long): DirectMessage =
        get("/api/messages/incoming/$id", DirectMessage.serializer())

    suspend fun notifyCapture(peer: Long, owner: Long) {
        send("POST", "/api/messages/$peer/capture", owner = owner)
    }

    private fun messageHeaders(key: String, replyTo: Long?) = buildMap {
        put("Idempotency-Key", key)
        if (replyTo != null) put("Reply-To", replyTo.toString())
    }

    suspend fun sendText(peer: Long, body: String, key: String, owner: Long, replyTo: Long? = null): DirectMessage {
        val raw = send("POST", "/api/messages/$peer", json(OutgoingMessage.serializer(), OutgoingMessage(body)),
            headers = messageHeaders(key, replyTo), owner = owner)
        return ApiJson.decodeFromString(DirectMessage.serializer(), raw)
    }

    /** Photo (JPEG/PNG) ou vocal (WAV PCM mono 16 bits), 6 Mio maximum. */
    suspend fun sendMedia(peer: Long, kind: String, bytes: ByteArray, mime: String, fileName: String, key: String, owner: Long, replyTo: Long? = null): DirectMessage {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("kind", kind)
            .addFormDataPart("file", fileName, bytes.toRequestBody(mime.toMediaType()))
            .build()
        return ApiJson.decodeFromString(DirectMessage.serializer(), send("POST", "/api/messages/$peer/media", body,
            headers = messageHeaders(key, replyTo), owner = owner))
    }

    /** Cadeau : la même [idempotencyKey] doit être réutilisée pour toute reprise du même envoi. */
    suspend fun sendGift(peer: Long, gift: String, idempotencyKey: String, owner: Long): DirectMessage {
        val raw = send("POST", "/api/messages/$peer/gifts?gift=$gift", headers = mapOf("Idempotency-Key" to idempotencyKey), owner = owner)
        return ApiJson.decodeFromString(DirectMessage.serializer(), raw)
    }

    /** Pose ou remplace ma réaction ; [emoji] vide = la retirer. Idempotent dans les deux cas. */
    suspend fun react(peer: Long, messageId: Long, emoji: String, owner: Long) {
        if (emoji.isEmpty()) send("DELETE", "/api/messages/$peer/$messageId/reaction", owner = owner)
        else send("PUT", "/api/messages/$peer/$messageId/reaction?emoji=$emoji", owner = owner)
    }

    suspend fun markRead(peer: Long, through: Long) {
        send("PUT", "/api/messages/$peer/read?through=$through")
    }

    /** Signal éphémère « en train d'écrire » : aucun texte transmis. */
    suspend fun typing(peer: Long) {
        send("POST", "/api/messages/$peer/typing")
    }

    // --- Notifications appli fermée (FCM) -----------------------------------------------------

    /** Le jeton d'appareil n'est jamais journalisé. */
    suspend fun registerPush(token: String) {
        send("PUT", "/api/push/token", json(PushDevice.serializer(), PushDevice(token)))
    }

    suspend fun unregisterPush(token: String) {
        send("DELETE", "/api/push/token", json(PushDevice.serializer(), PushDevice(token)))
    }

    suspend fun gifts(): List<GiftOffer> = get("/api/gifts", ListSerializer(GiftOffer.serializer()))

    suspend fun wallet(): Wallet = get("/api/wallet", Wallet.serializer())

    // --- Amis et blocages ---------------------------------------------------------------------

    suspend fun friends(): FriendGraph = get("/api/friends", FriendGraph.serializer())

    suspend fun inviteFriend(peer: Long) {
        send("POST", "/api/friends/$peer")
    }

    suspend fun answerFriend(peer: Long, accept: Boolean) {
        send("PUT", "/api/friends/$peer?accept=$accept")
    }

    suspend fun removeFriend(peer: Long) {
        send("DELETE", "/api/friends/$peer")
    }

    suspend fun block(peer: Long) {
        send("PUT", "/api/blocks/$peer")
    }

    suspend fun blockedProfiles(): List<BlockedProfile> =
        get("/api/blocks/profiles", ListSerializer(BlockedProfile.serializer()))

    suspend fun unblock(peer: Long) {
        send("DELETE", "/api/blocks/$peer")
    }

    suspend fun reportMember(peer: Long, reason: String) {
        send("POST", "/api/moderation/$peer/reports", json(ReportReason.serializer(), ReportReason(reason.take(255))))
    }

    // --- Profil, photo, préférences, présence -------------------------------------------------

    suspend fun profile(profileId: Long): ProfileDto = get("/api/profiles/$profileId", ProfileDto.serializer())

    /** Remplacement complet : tout champ absent est effacé côté serveur. */
    suspend fun updateProfile(profileId: Long, update: ProfileUpdate) {
        send("PUT", "/api/profiles/$profileId", json(ProfileUpdate.serializer(), update))
    }

    suspend fun uploadPhoto(bytes: ByteArray, mime: String): String {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", if (mime == "image/png") "photo.png" else "photo.jpg", bytes.toRequestBody(mime.toMediaType()))
            .build()
        return ApiJson.decodeFromString(PhotoUrl.serializer(), send("PUT", "/api/photo", body)).url
    }

    suspend fun deletePhoto() {
        send("DELETE", "/api/photo")
    }

    suspend fun preferences(): Preferences = get("/api/preferences", Preferences.serializer())

    suspend fun savePreferences(preferences: Preferences): Preferences {
        // Tous les champs sont envoyés, y compris les null (remplacement complet).
        val raw = send("PUT", "/api/preferences", FullJson.encodeToString(Preferences.serializer(), preferences).toRequestBody(JSON))
        return ApiJson.decodeFromString(Preferences.serializer(), raw)
    }

    suspend fun heartbeat() {
        send("PUT", "/api/presence")
    }

    suspend fun goOffline() {
        send("DELETE", "/api/presence")
    }

    // --- Notifications ------------------------------------------------------------------------

    suspend fun notifications(before: Long? = null): Notices =
        get("/api/notifications${before?.let { "?before=$it" }.orEmpty()}", Notices.serializer())

    suspend fun markNotificationsRead(through: Long) {
        send("PUT", "/api/notifications/read?through=$through")
    }

    // --- Appels entre amis --------------------------------------------------------------------

    /** @param voice appel vocal (vrai) ou vidéo (faux) */
    suspend fun startCall(peer: Long, voice: Boolean = false): Ring =
        ApiJson.decodeFromString(Ring.serializer(), send("POST", if (voice) "/api/calls/$peer?voice=true" else "/api/calls/$peer"))

    /** Sonnerie en cours (appelant ou destinataire), null si aucune (404). */
    suspend fun currentRing(): Ring? = orNullOn404 { get("/api/calls", Ring.serializer()) }

    suspend fun confirmRinging(invitation: String) {
        send("PUT", "/api/calls/$invitation/ringing")
    }

    suspend fun acceptCall(invitation: String): CallMatch =
        ApiJson.decodeFromString(CallMatch.serializer(), send("POST", "/api/calls/$invitation/accept"))

    suspend fun hangUpRing(invitation: String) {
        orNullOn404 { send("DELETE", "/api/calls/$invitation") }
    }

    /** Salle de l'appel accepté, null tant qu'elle n'existe pas (404). */
    suspend fun activeCall(): CallMatch? = orNullOn404 { get("/api/calls/active", CallMatch.serializer()) }

    // --- Plomberie --------------------------------------------------------------------------

    private suspend fun <T> orNullOn404(block: suspend () -> T): T? = try {
        block()
    } catch (e: ApiException) {
        if (e.code == 404) null else throw e
    }

    private suspend fun <T> get(path: String, serializer: KSerializer<T>): T =
        ApiJson.decodeFromString(serializer, send("GET", path))

    /** Octets bruts d'une ressource privée (photo, média de conversation). */
    suspend fun bytes(path: String): ByteArray = authorized { jwt -> execute("GET", path, null, jwt, emptyMap()) { it.body.bytes() } }

    /**
     * Ouvre une photo à vue unique (destinataire seulement). Les octets ne doivent rester qu'en mémoire.
     * @throws ApiException 410 si elle a déjà été vue ou a expiré
     */
    suspend fun openOnce(peer: Long, id: Long, owner: Long? = null): ByteArray = authorized(owner) { jwt ->
        execute("POST", "/api/messages/$peer/$id/open", null, jwt, mapOf("Accept" to "image/jpeg, */*")) { it.body.bytes() }
    }

    /**
     * Exécute la requête et renvoie le corps texte (vide pour 202/204).
     * @throws ApiException pour tout statut non 2xx
     */
    suspend fun send(
        method: String,
        path: String,
        body: RequestBody? = null,
        auth: Boolean = true,
        headers: Map<String, String> = emptyMap(),
        owner: Long? = null,
    ): String {
        if (!auth) return execute(method, path, body, null, headers) { it.body.string() }
        return authorized(owner) { jwt -> execute(method, path, body, jwt, headers) { it.body.string() } }
    }

    /** Ajoute le JWT courant ; un 401 déclenche un seul renouvellement puis une seule nouvelle tentative. */
    private suspend fun <T> authorized(owner: Long? = null, block: suspend (jwt: String) -> T): T {
        val tokens = session.tokens.value ?: throw ApiException(401)
        if (owner != null && tokens.userId != owner) throw ApiException(401)
        return try {
            block(tokens.jwt)
        } catch (e: ApiException) {
            if (e.code != 401) throw e
            val renewed = session.refreshAfterUnauthorized(tokens.jwt, ::exchange) ?: throw e
            if (owner != null && renewed.userId != owner) throw ApiException(401)
            block(renewed.jwt)
        }
    }

    private suspend fun <T> execute(
        method: String,
        path: String,
        body: RequestBody?,
        jwt: String?,
        headers: Map<String, String>,
        read: (Response) -> T,
    ): T = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(baseUrl + path)
            .method(method, body ?: if (method == "POST" || method == "PUT" || method == "PATCH") EMPTY else null)
            .header("Accept", "application/json")
            .apply {
                if (jwt != null) header("Authorization", "Bearer $jwt")
                headers.forEach { (k, v) -> header(k, v) }
            }
            .build()
        http.newCall(request).execute().use { response ->
            response.header("X-Matcho-Time")?.toLongOrNull()?.let(clock::update)
            if (!response.isSuccessful) throw ApiException(
                response.code, parseErrors(response.body.string()),
                response.header("Retry-After")?.toLongOrNull()?.takeIf { it > 0 },
                response.header("X-Matcho-Restriction"),
            )
            read(response)
        }
    }

    private fun parseErrors(text: String): List<String> = runCatching {
        val body = ApiJson.decodeFromString(ErrorBody.serializer(), text)
        body.errors ?: listOfNotNull(body.message?.takeIf { it.isNotBlank() } ?: body.error)
    }.getOrDefault(emptyList())

    fun <T> json(serializer: KSerializer<T>, value: T): RequestBody =
        ApiJson.encodeToString(serializer, value).toRequestBody(JSON)

    /** URL WebSocket correspondant à l'URL HTTP de base (http→ws, https→wss). */
    fun webSocketUrl(path: String): String = baseUrl.replaceFirst("http", "ws") + path

    fun url(path: String): String = baseUrl + path

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        val FullJson = kotlinx.serialization.json.Json { explicitNulls = true; encodeDefaults = true }
        val EMPTY = ByteArray(0).toRequestBody(null)
    }
}
