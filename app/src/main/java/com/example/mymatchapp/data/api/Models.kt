package com.example.mymatchapp.data.api

import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Configuration JSON partagée : tolère les champs ajoutés côté serveur. */
val ApiJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

/** Paire de jetons renvoyée par POST /api/authenticate, /api/auth/refresh et la trame WebSocket REFRESHED. */
@Serializable
data class Tokens(
    val jwt: String,
    val refreshToken: String,
    val sessionId: String? = null,
    /** Instant Jackson : chaîne ISO-8601 ou nombre selon la config serveur. */
    val expiresAt: JsonElement? = null,
    val userName: String? = null,
    val rolename: String? = null,
    val userId: Long = 0,
) {
    /**
     * Expiration du JWT en millisecondes Unix, lue dans la revendication `exp` du jeton
     * (indépendant du format de expiresAt et sans java.time, indisponible avant l'API 26).
     */
    fun expiresAtMillis(): Long? = runCatching {
        val payload = jwt.split('.')[1]
        val bytes = Base64.decode(payload, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val claims = ApiJson.parseToJsonElement(String(bytes, Charsets.UTF_8)).jsonObject
        claims["exp"]?.jsonPrimitive?.longOrNull?.times(1000)
    }.getOrNull()
}

@Serializable
data class LoginRequest(val username: String, val password: String)

@Serializable
data class RefreshRequest(val refreshToken: String)

@Serializable
data class RegisterRequest(
    val username: String,
    val password: String,
    val email: String,
    /** "male", "female" ou "other". */
    val gender: String,
    val firstName: String,
    val lastName: String,
    val phoneNumber: String,
    /** Date ISO yyyy-MM-dd. */
    val dateOfBirth: String? = null,
    /** Code pays ISO sur 2 lettres. */
    val country: String? = null,
)

@Serializable
data class EmailConfirmation(val code: String)

@Serializable
data class ReportReason(val reason: String)

/** Corps de PUT /api/users/{id} : les champs absents restent inchangés. */
@Serializable
data class AccountUpdate(
    val firstName: String? = null,
    val lastName: String? = null,
    val gender: String? = null,
    val phoneNumber: String? = null,
    /** ISO 3166 sur 2 lettres. */
    val country: String? = null,
    /** yyyy-MM-dd, accepté une seule fois. */
    val dateOfBirth: String? = null,
)

/** Secrets : ne jamais journaliser. */
@Serializable
data class PasswordChange(val currentPassword: String, val newPassword: String)

@Serializable
data class ForgotPassword(val email: String)

/** Secrets : ne jamais journaliser. */
@Serializable
data class ResetPassword(val email: String, val code: String, val newPassword: String)

/** Appareil connecté (GET /api/auth/sessions). */
@Serializable
data class Device(
    val id: String,
    val device: String? = null,
    val createdAt: String? = null,
    val expiresAt: String? = null,
)

/** GET /api/me */
@Serializable
data class Me(
    val id: Long,
    val username: String,
    val email: String? = null,
    val emailVerified: Boolean = false,
    val firstName: String? = null,
    val lastName: String? = null,
    val gender: String? = null,
    val country: String? = null,
    val dateOfBirth: String? = null,
    val age: Int? = null,
    val phoneNumber: String? = null,
    val coins: Int = 0,
    val role: String? = null,
    val videoAllowed: Boolean = false,
    val profileId: Long? = null,
    val bio: String? = null,
    val photoUrl: String? = null,
)

/** Fiche publique d'un membre (GET /api/members/{id}, champ peer de MATCHED). */
@Serializable
data class MemberCard(
    val id: Long,
    val username: String,
    val age: Int? = null,
    val gender: String? = null,
    val country: String? = null,
    val bio: String? = null,
    val photoUrl: String? = null,
    val friend: Boolean = false,
    val online: Boolean? = null,
)

/** Corps d'erreur : {"errors":[...]} pour l'inscription, format Spring par défaut sinon. */
@Serializable
internal data class ErrorBody(
    val errors: List<String>? = null,
    val message: String? = null,
    val error: String? = null,
)
