package com.example.mymatchapp.ui.profile

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mymatchapp.MatchoApplication
import com.example.mymatchapp.data.api.MatchoApi
import com.example.mymatchapp.data.media.PhotoCompressor
import com.example.mymatchapp.data.media.PrivateImages
import com.example.mymatchapp.data.social.Preferences
import com.example.mymatchapp.data.social.ProfileDto
import com.example.mymatchapp.data.social.ProfileUpdate
import com.example.mymatchapp.data.social.SocialHub
import com.example.mymatchapp.data.social.Wallet
import com.example.mymatchapp.ui.auth.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    val preferences: Preferences? = null,
    val profile: ProfileDto? = null,
    val wallet: Wallet? = null,
    val uploadingPhoto: Boolean = false,
    val saving: Boolean = false,
    /** Incrémenté après un changement de photo pour forcer le rechargement de l'avatar. */
    val photoVersion: Int = 0,
    val info: String? = null,
    val error: String? = null,
)

class ProfileViewModel(
    private val app: Application,
    private val api: MatchoApi,
    private val hub: SocialHub,
    private val images: PrivateImages,
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    fun load(profileId: Long?) {
        viewModelScope.launch {
            runCatching { api.preferences() }.onSuccess { p -> _state.update { it.copy(preferences = p) } }
        }
        viewModelScope.launch {
            runCatching { api.wallet() }.onSuccess { w ->
                _state.update { it.copy(wallet = w) }
                hub.setBalance(w.balance)
            }
        }
        if (profileId != null) {
            viewModelScope.launch {
                runCatching { api.profile(profileId) }.onSuccess { p -> _state.update { it.copy(profile = p) } }
            }
        }
    }

    fun savePreferences(preferences: Preferences) = act("Préférences enregistrées") {
        val saved = api.savePreferences(preferences)
        _state.update { it.copy(preferences = saved) }
        // Effet immédiat sur les alertes système, sans attendre une reconnexion.
        hub.alertsEnabled = saved.notifications
    }

    /** PUT /api/profiles/{id} remplace tout : on renvoie les autres champs inchangés. */
    fun saveBio(profileId: Long, bio: String, onSaved: () -> Unit) = act("Bio mise à jour") {
        val current = _state.value.profile
        api.updateProfile(
            profileId,
            ProfileUpdate(
                bio = bio.trim().take(255).ifEmpty { null },
                location = current?.location,
                website = current?.website,
                socialLinks = current?.socialLinks,
            ),
        )
        _state.update { it.copy(profile = (current ?: ProfileDto(profileId)).copy(bio = bio.trim())) }
        onSaved()
    }

    fun uploadPhoto(uri: Uri, myId: Long, onDone: () -> Unit) {
        _state.update { it.copy(uploadingPhoto = true, error = null) }
        viewModelScope.launch {
            try {
                val jpeg = PhotoCompressor.jpeg(app, uri) ?: error("illisible")
                api.uploadPhoto(jpeg, "image/jpeg")
                images.invalidate("/api/photo/$myId")
                _state.update { it.copy(uploadingPhoto = false, photoVersion = it.photoVersion + 1, info = "Photo mise à jour") }
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                _state.update { it.copy(uploadingPhoto = false, error = "Impossible de lire cette photo.") }
            } catch (e: Exception) {
                _state.update { it.copy(uploadingPhoto = false, error = e.toUserMessage()) }
            }
        }
    }

    fun deletePhoto(myId: Long, onDone: () -> Unit) = act("Photo supprimée") {
        api.deletePhoto()
        images.invalidate("/api/photo/$myId")
        _state.update { it.copy(photoVersion = it.photoVersion + 1) }
        onDone()
    }

    fun clearMessages() = _state.update { it.copy(info = null, error = null) }

    private fun act(success: String, block: suspend () -> Unit) {
        _state.update { it.copy(saving = true, error = null, info = null) }
        viewModelScope.launch {
            try {
                block()
                _state.update { it.copy(saving = false, info = success) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, error = e.toUserMessage()) }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MatchoApplication
                ProfileViewModel(app, app.api, app.social, app.images)
            }
        }
    }
}
