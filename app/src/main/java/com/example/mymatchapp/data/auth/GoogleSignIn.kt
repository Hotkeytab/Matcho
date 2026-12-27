package com.example.mymatchapp.data.auth

import com.example.mymatchapp.ui.i18n.AppText
import com.example.mymatchapp.R
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.mymatchapp.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * « Continuer avec Google » via Credential Manager. Ne renvoie que le jeton d'identité, envoyé au
 * serveur Matcho qui le vérifie ; aucun SDK Firebase Auth, aucune donnée gardée sur le téléphone.
 */
object GoogleSignIn {
    /** Résultat de la fenêtre Google. */
    sealed interface Result {
        data class Token(val idToken: String) : Result
        data object Cancelled : Result
        data class Failed(val message: String) : Result
    }

    /** Faux tant que Google n'est pas activé dans Firebase Authentication (client Web absent). */
    val available: Boolean get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotEmpty()

    /** @param context contexte d'activité (la fenêtre Google s'y affiche) */
    suspend fun request(context: Context): Result {
        if (!available) return Result.Failed(AppText.get(R.string.google_unavailable))
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        return try {
            // Délai borné : sans réponse des services Google, on rend la main au formulaire classique.
            val response = withTimeoutOrNull(60_000) { CredentialManager.create(context).getCredential(context, request) }
                ?: return Result.Failed(AppText.get(R.string.google_timeout))
            val credential = response.credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                Result.Token(GoogleIdTokenCredential.createFrom(credential.data).idToken)
            } else Result.Failed(AppText.get(R.string.google_unexpected))
        } catch (_: GetCredentialCancellationException) {
            Result.Cancelled
        } catch (_: NoCredentialException) {
            Result.Failed(AppText.get(R.string.google_no_account))
        } catch (_: GoogleIdTokenParsingException) {
            Result.Failed(AppText.get(R.string.google_unreadable))
        } catch (_: GetCredentialException) {
            Result.Failed(AppText.get(R.string.google_failed))
        }
    }
}
