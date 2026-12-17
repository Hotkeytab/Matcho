@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.mymatchapp.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Security
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.mymatchapp.ui.settings.TRANSLATION_LANGUAGES
import com.example.mymatchapp.ui.settings.languageName
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymatchapp.data.api.Me
import com.example.mymatchapp.data.social.Preferences
import com.example.mymatchapp.data.social.Wallet
import com.example.mymatchapp.data.social.WalletMovement
import com.example.mymatchapp.ui.auth.flag
import com.example.mymatchapp.ui.chat.CoinChip
import com.example.mymatchapp.ui.chat.giftLabel
import com.example.mymatchapp.ui.chat.relativeTime
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.GlassCard
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.components.MatchoTextField
import com.example.mymatchapp.ui.components.MemberAvatar
import com.example.mymatchapp.ui.components.MessageBanner
import com.example.mymatchapp.ui.components.staggeredEnter
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import com.example.mymatchapp.ui.theme.SuccessGreen
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

@Composable
fun ProfileScreen(
    me: Me,
    onMeChanged: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAccount: () -> Unit = {},
    onOpenSecurity: () -> Unit = {},
    onOpenBlocked: () -> Unit = {},
) {
    val vm: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory)
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(me.profileId) { vm.load(me.profileId) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.uploadPhoto(uri, me.id, onMeChanged)
    }
    ProfileContent(
        me = me,
        state = state,
        onPickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onDeletePhoto = { vm.deletePhoto(me.id, onMeChanged) },
        onSaveBio = { bio -> me.profileId?.let { vm.saveBio(it, bio, onMeChanged) } },
        onSavePreferences = vm::savePreferences,
        onClearMessages = vm::clearMessages,
        onLogout = onLogout,
        modifier = modifier,
        onOpenAccount = onOpenAccount,
        onOpenSecurity = onOpenSecurity,
        onOpenBlocked = onOpenBlocked,
    )
}

@Composable
fun ProfileContent(
    me: Me,
    state: ProfileUiState,
    onPickPhoto: () -> Unit,
    onDeletePhoto: () -> Unit,
    onSaveBio: (String) -> Unit,
    onSavePreferences: (Preferences) -> Unit,
    onClearMessages: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAccount: () -> Unit = {},
    onOpenSecurity: () -> Unit = {},
    onOpenBlocked: () -> Unit = {},
) {
    LaunchedEffect(state.info, state.error) {
        if (state.info != null || state.error != null) {
            delay(3.seconds)
            onClearMessages()
        }
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header(me, state, onPickPhoto, onDeletePhoto, Modifier.staggeredEnter(0))
            MessageBanner(state.error, state.info)
            BioCard(me.bio, state.saving, onSaveBio, Modifier.staggeredEnter(1))
            WalletCard(state.wallet, Modifier.staggeredEnter(2))
            state.preferences?.let { PreferencesCard(it, state.saving, onSavePreferences, Modifier.staggeredEnter(3)) }
                ?: Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
            GlassCard(Modifier.fillMaxWidth().staggeredEnter(4), contentPadding = 8.dp) {
                SettingsLink(Icons.Rounded.ManageAccounts, "Mon compte", "Identité, pays, date de naissance", onOpenAccount)
                SettingsLink(Icons.Rounded.Security, "Sécurité", "Mot de passe et appareils connectés", onOpenSecurity)
                SettingsLink(Icons.Rounded.Block, "Membres bloqués", null, onOpenBlocked)
            }
            OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Rounded.Logout, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Se déconnecter")
            }
            Spacer(Modifier.size(24.dp))
        }
    }
}

@Composable
private fun Header(me: Me, state: ProfileUiState, onPickPhoto: () -> Unit, onDeletePhoto: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            // ?v= : contourne le cache mémoire après un changement de photo (paramètre ignoré par le serveur).
            MemberAvatar(
                me.username,
                me.photoUrl?.let { "$it?v=${state.photoVersion}" },
                128.dp,
                modifier = Modifier.clickable(onClick = onPickPhoto),
            )
            Box(
                Modifier.align(Alignment.BottomEnd).size(40.dp).background(MatchoGradients.brand(), CircleShape).clickable(onClick = onPickPhoto),
                contentAlignment = Alignment.Center,
            ) {
                if (state.uploadingPhoto) {
                    LoadingIndicator(Modifier.size(28.dp), color = Color.White)
                } else {
                    Icon(Icons.Rounded.CameraAlt, "Changer de photo", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.size(12.dp))
        Text(me.username, style = MaterialTheme.typography.headlineMedium)
        Text(
            listOfNotNull(me.age?.let { "$it ans" }, me.country?.let { flag(it) }).joinToString(" · "),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (me.photoUrl != null) {
            TextButton(onClick = onDeletePhoto) {
                Icon(Icons.Rounded.Delete, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Retirer la photo")
            }
        } else {
            Text(
                "Ajoute une photo : seuls tes amis et ton partenaire d'appel la verront.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun BioCard(bio: String?, saving: Boolean, onSave: (String) -> Unit, modifier: Modifier = Modifier) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val field = rememberTextFieldState(bio.orEmpty())
    LaunchedEffect(bio) { if (!editing) field.setTextAndPlaceCursorAtEnd(bio.orEmpty()) }
    GlassCard(modifier.fillMaxWidth(), contentPadding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Bio", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (!editing) {
                TextButton(onClick = { editing = true }) {
                    Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Modifier")
                }
            }
        }
        if (editing) {
            MatchoTextField(
                field, "Quelques mots sur toi",
                inputTransformation = { if (length > 255) revertAllChanges() },
                supportingText = "${field.text.length}/255",
            )
            GradientButton(
                "Enregistrer",
                onClick = { onSave(field.text.toString()); editing = false },
                loading = saving,
                icon = Icons.Rounded.Save,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Text(
                bio?.takeIf { it.isNotBlank() && it != "New user profile" } ?: "Présente-toi en quelques mots.",
                style = MaterialTheme.typography.bodyLarge,
                color = if (bio.isNullOrBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun WalletCard(wallet: Wallet?, modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth(), contentPadding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mes jetons", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            CoinChip(wallet?.balance)
        }
        val history = wallet?.history.orEmpty().take(5)
        if (history.isEmpty()) {
            Text(
                "Les jetons servent à offrir des cadeaux à tes amis.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        history.forEach { MovementRow(it) }
    }
}

@Composable
private fun MovementRow(movement: WalletMovement) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                movement.product?.let { if (it == "star" || it == "heart") "Cadeau : ${giftLabel(it)}" else it } ?: "Mouvement",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(relativeTime(movement.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            (if (movement.amount > 0) "+" else "") + movement.amount,
            style = MaterialTheme.typography.titleSmall,
            color = if (movement.amount > 0) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PreferencesCard(initial: Preferences, saving: Boolean, onSave: (Preferences) -> Unit, modifier: Modifier = Modifier) {
    var prefs by remember(initial) { mutableStateOf(initial) }
    val ages = remember(initial) {
        RangeSliderState(
            startValue = (initial.minAge ?: 18).toFloat(),
            endValue = (initial.maxAge ?: 80).toFloat(),
            steps = 61,
            trackRange = 18f..80f,
        )
    }
    GlassCard(modifier.fillMaxWidth(), contentPadding = 20.dp) {
        Text("Rencontres vidéo", style = MaterialTheme.typography.titleMedium)
        Text("Je veux rencontrer", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(null to "Tout le monde", "female" to "Des femmes", "male" to "Des hommes", "other" to "Autres").forEach { (value, label) ->
                FilterChip(selected = prefs.gender == value, onClick = { prefs = prefs.copy(gender = value) }, label = { Text(label) })
            }
        }
        Text(
            "Âge : ${ages.startValue.roundToInt()} – ${ages.endValue.roundToInt()}${if (ages.endValue >= 80f) "+" else ""} ans",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RangeSlider(state = ages, onValueChange = { ages.startValue = it.start; ages.endValue = it.endInclusive })
        SwitchRow("Seulement mon pays", prefs.country != null) { on ->
            prefs = prefs.copy(country = if (on) Locale.getDefault().country.takeIf { it.length == 2 } ?: "FR" else null)
        }
        HorizontalDivider()
        Text("Confidentialité", style = MaterialTheme.typography.titleMedium)
        SwitchRow("Montrer quand je suis en ligne", prefs.showPresence) { prefs = prefs.copy(showPresence = it) }
        SwitchRow("Recevoir les alertes", prefs.notifications) { prefs = prefs.copy(notifications = it) }
        SwitchRow("Traduire les messages reçus", prefs.translation) { on ->
            val device = Locale.getDefault().language.lowercase().takeIf { it in TRANSLATION_LANGUAGES } ?: "fr"
            prefs = prefs.copy(translation = on, language = if (on) prefs.language ?: device else prefs.language)
        }
        AnimatedVisibility(prefs.translation) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Traduire vers", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TRANSLATION_LANGUAGES.forEach { code ->
                        FilterChip(
                            selected = prefs.language == code,
                            onClick = { prefs = prefs.copy(language = code) },
                            label = { Text(languageName(code)) },
                        )
                    }
                }
                Text(
                    "La traduction s'applique aux nouveaux messages, si ton ami l'active aussi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val edited = prefs.copy(
            minAge = ages.startValue.roundToInt().takeIf { it > 18 },
            maxAge = ages.endValue.roundToInt().takeIf { it < 80 },
        )
        GradientButton(
            "Enregistrer mes préférences",
            onClick = { onSave(edited) },
            enabled = edited != initial,
            loading = saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SettingsLink(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Preview(showSystemUi = true)
@Composable
private fun ProfilePreview() {
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground(intensity = 0.6f)
            ProfileContent(
                me = Me(1, "maher", age = 27, country = "TN", bio = "Fan de voyages et de cinéma 🎬", coins = 40),
                state = ProfileUiState(
                    preferences = Preferences(minAge = 21, maxAge = 35),
                    wallet = Wallet(40, listOf(WalletMovement(-10, "2026-12-16T10:00:00Z", "star"))),
                ),
                onPickPhoto = {}, onDeletePhoto = {}, onSaveBio = {}, onSavePreferences = {}, onClearMessages = {}, onLogout = {},
            )
        }
    }
}
