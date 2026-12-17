@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.example.mymatchapp.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymatchapp.data.api.AccountUpdate
import com.example.mymatchapp.data.api.Device
import com.example.mymatchapp.data.api.Me
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.ui.auth.CountrySheet
import com.example.mymatchapp.ui.auth.GENDERS
import com.example.mymatchapp.ui.auth.PHONE
import com.example.mymatchapp.ui.auth.ageFrom
import com.example.mymatchapp.ui.auth.countryName
import com.example.mymatchapp.ui.auth.flag
import com.example.mymatchapp.ui.auth.isoDate
import com.example.mymatchapp.ui.auth.longDate
import com.example.mymatchapp.ui.chat.ConfirmDialog
import com.example.mymatchapp.ui.chat.relativeTime
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.GlassCard
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.components.MatchoPasswordField
import com.example.mymatchapp.ui.components.MatchoTextField
import com.example.mymatchapp.ui.components.MemberAvatar
import com.example.mymatchapp.ui.components.MessageBanner
import com.example.mymatchapp.ui.components.PickerField
import com.example.mymatchapp.ui.components.staggeredEnter
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

// --- Cadre commun -----------------------------------------------------------------------------

@Composable
private fun SettingsScaffold(
    title: String,
    state: SettingsUiState,
    onBack: () -> Unit,
    onClearMessages: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    LaunchedEffect(state.info, state.error) {
        if (state.info != null || state.error != null) {
            delay(4.seconds)
            onClearMessages()
        }
    }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }
            Text(title, style = MaterialTheme.typography.headlineMedium)
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) { MessageBanner(state.error, state.info) }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) { content() }
    }
}

@Composable
private fun ScrollingColumn(content: @Composable () -> Unit) {
    Column(
        Modifier.widthIn(max = 560.dp).fillMaxSize().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        content()
        Spacer(Modifier.size(24.dp))
    }
}

// --- Mon compte -------------------------------------------------------------------------------

@Composable
fun AccountScreen(me: Me, onBack: () -> Unit, onSaved: () -> Unit, modifier: Modifier = Modifier) {
    val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)
    val state by vm.state.collectAsStateWithLifecycle()
    SettingsScaffold("Mon compte", state, onBack, vm::clearMessages, modifier) {
        AccountContent(me, state.busy, onSave = { update -> vm.saveAccount(me.id, update, onSaved) })
    }
}

@Composable
fun AccountContent(me: Me, busy: Boolean, onSave: (AccountUpdate) -> Unit) {
    val firstName = rememberTextFieldState(me.firstName.orEmpty())
    val lastName = rememberTextFieldState(me.lastName.orEmpty())
    val phone = rememberTextFieldState(me.phoneNumber.orEmpty())
    var gender by rememberSaveable { mutableStateOf(me.gender.orEmpty()) }
    var country by rememberSaveable { mutableStateOf(me.country) }
    var birthMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var pickingDate by remember { mutableStateOf(false) }
    var pickingCountry by remember { mutableStateOf(false) }
    var confirmBirth by remember { mutableStateOf(false) }

    val phoneValid = phone.text.isBlank() || PHONE.matches(phone.text.trim())
    val update = AccountUpdate(
        firstName = firstName.text.trim().toString().takeIf { it.isNotEmpty() && it != me.firstName },
        lastName = lastName.text.trim().toString().takeIf { it.isNotEmpty() && it != me.lastName },
        gender = gender.takeIf { it.isNotEmpty() && it != me.gender },
        phoneNumber = phone.text.trim().toString().takeIf { it.isNotEmpty() && it != me.phoneNumber },
        country = country?.takeIf { it != me.country },
        dateOfBirth = birthMillis?.takeIf { me.dateOfBirth == null }?.let(::isoDate),
    )
    val changed = update != AccountUpdate()

    ScrollingColumn {
        GlassCard(Modifier.fillMaxWidth().staggeredEnter(0), contentPadding = 20.dp) {
            Text("Identité", style = MaterialTheme.typography.titleMedium)
            Text(
                "Privé : jamais affiché aux autres membres.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MatchoTextField(firstName, "Prénom", leadingIcon = Icons.Rounded.Badge, capitalization = KeyboardCapitalization.Words)
            MatchoTextField(lastName, "Nom", leadingIcon = Icons.Rounded.Badge, capitalization = KeyboardCapitalization.Words)
            MatchoTextField(
                phone, "Téléphone",
                leadingIcon = Icons.Rounded.Phone,
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Done,
                isError = !phoneValid,
                supportingText = if (!phoneValid) "Numéro invalide" else null,
            )
            Text("Je suis", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                GENDERS.forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = gender == value,
                        onClick = { gender = value },
                        shape = SegmentedButtonDefaults.itemShape(index, GENDERS.size),
                    ) { Text(label) }
                }
            }
        }

        GlassCard(Modifier.fillMaxWidth().staggeredEnter(1), contentPadding = 20.dp) {
            Text("Vidéo et rencontres", style = MaterialTheme.typography.titleMedium)
            PickerField(
                label = "Pays",
                value = country?.let { "${flag(it)}  ${countryName(it)}" },
                onClick = { pickingCountry = true },
                leadingIcon = Icons.Rounded.Public,
            )
            val age = birthMillis?.let(::ageFrom)
            if (me.dateOfBirth != null) {
                PickerField(
                    label = "Date de naissance",
                    value = me.age?.let { "$it ans" } ?: me.dateOfBirth,
                    onClick = {},
                    leadingIcon = Icons.Rounded.Cake,
                    supportingText = "Déjà déclarée : elle ne peut plus être modifiée.",
                )
            } else {
                PickerField(
                    label = "Date de naissance",
                    value = birthMillis?.let(::longDate),
                    onClick = { pickingDate = true },
                    leadingIcon = Icons.Rounded.Cake,
                    isError = age != null && age < 18,
                    supportingText = when {
                        age == null -> "Nécessaire pour débloquer la vidéo (18 ans révolus). Définitive une fois enregistrée."
                        age < 18 -> "La vidéo n'ouvrira qu'à 18 ans."
                        else -> "$age ans · définitive une fois enregistrée"
                    },
                )
            }
        }

        GradientButton(
            "Enregistrer",
            onClick = { if (update.dateOfBirth != null) confirmBirth = true else onSave(update) },
            enabled = changed && phoneValid && !busy,
            loading = busy,
            icon = Icons.Rounded.Save,
            modifier = Modifier.fillMaxWidth().staggeredEnter(2),
        )
    }

    if (pickingDate) {
        val now = remember { System.currentTimeMillis() }
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = birthMillis,
            initialDisplayedMonthMillis = birthMillis ?: (now - 25L * 365 * 24 * 3600 * 1000),
            yearRange = 1920..Calendar.getInstance().get(Calendar.YEAR),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= now
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(
                    onClick = { birthMillis = picker.selectedDateMillis; pickingDate = false },
                    enabled = picker.selectedDateMillis != null,
                ) { Text("Valider") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("Annuler") } },
        ) { DatePicker(picker) }
    }
    if (pickingCountry) {
        CountrySheet(onDismiss = { pickingCountry = false }, onPick = { country = it; pickingCountry = false })
    }
    if (confirmBirth) {
        ConfirmDialog(
            title = "Confirmer ta date de naissance ?",
            text = "${birthMillis?.let(::longDate)} — elle ne pourra plus être modifiée ensuite.",
            action = "Confirmer",
            onDismiss = { confirmBirth = false },
            onConfirm = { confirmBirth = false; onSave(update) },
        )
    }
}

// --- Sécurité ---------------------------------------------------------------------------------

@Composable
fun SecurityScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadDevices() }
    SettingsScaffold("Sécurité", state, onBack, vm::clearMessages, modifier) {
        SecurityContent(state, onChangePassword = vm::changePassword, onRevoke = vm::revokeDevice, onRevokeAll = vm::revokeAllDevices)
    }
}

@Composable
fun SecurityContent(
    state: SettingsUiState,
    onChangePassword: (String, String) -> Unit,
    onRevoke: (String) -> Unit,
    onRevokeAll: () -> Unit,
) {
    // Secrets : remember (jamais rememberSaveable) pour ne pas les écrire dans l'état sauvegardé.
    val current = remember { TextFieldState() }
    val next = remember { TextFieldState() }
    val repeat = remember { TextFieldState() }
    var confirmAll by remember { mutableStateOf(false) }
    val nextBytes = next.text.toString().toByteArray(Charsets.UTF_8).size
    val nextValid = next.text.length >= 12 && nextBytes <= 72
    val matches = next.text.toString() == repeat.text.toString()

    ScrollingColumn {
        GlassCard(Modifier.fillMaxWidth().staggeredEnter(0), contentPadding = 20.dp) {
            Text("Mot de passe", style = MaterialTheme.typography.titleMedium)
            MatchoPasswordField(current, "Mot de passe actuel", leadingIcon = Icons.Rounded.Lock, imeAction = ImeAction.Next)
            MatchoPasswordField(
                next, "Nouveau mot de passe",
                leadingIcon = Icons.Rounded.LockReset,
                imeAction = ImeAction.Next,
                isError = next.text.isNotEmpty() && !nextValid,
                supportingText = if (nextBytes > 72) "72 octets maximum" else "12 caractères minimum",
            )
            MatchoPasswordField(
                repeat, "Confirmer le nouveau mot de passe",
                leadingIcon = Icons.Rounded.LockReset,
                isError = repeat.text.isNotEmpty() && !matches,
                supportingText = if (repeat.text.isNotEmpty() && !matches) "Les mots de passe diffèrent" else null,
            )
            Text(
                "Tous tes appareils seront déconnectés : reconnecte-toi ensuite avec le nouveau mot de passe.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            GradientButton(
                "Changer le mot de passe",
                onClick = { onChangePassword(current.text.toString(), next.text.toString()) },
                enabled = current.text.isNotEmpty() && nextValid && matches && !state.busy,
                loading = state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        GlassCard(Modifier.fillMaxWidth().staggeredEnter(1), contentPadding = 20.dp) {
            Text("Appareils connectés", style = MaterialTheme.typography.titleMedium)
            val devices = state.devices
            when {
                devices == null -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                devices.isEmpty() -> Text("Aucun appareil.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> devices.forEach { device ->
                    DeviceRow(device, isCurrent = device.id == state.currentSessionId, enabled = !state.busy, onRevoke = { onRevoke(device.id) })
                }
            }
            OutlinedButton(onClick = { confirmAll = true }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Devices, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Déconnecter tous les appareils")
            }
        }
    }

    if (confirmAll) {
        ConfirmDialog(
            title = "Tout déconnecter ?",
            text = "Cet appareil sera aussi déconnecté.",
            action = "Déconnecter",
            onDismiss = { confirmAll = false },
            onConfirm = { confirmAll = false; onRevokeAll() },
        )
    }
}

@Composable
private fun DeviceRow(device: Device, isCurrent: Boolean, enabled: Boolean, onRevoke: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.PhoneAndroid, null, tint = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                device.device?.takeIf { it.isNotBlank() } ?: "Appareil inconnu",
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
            )
            Text(
                if (isCurrent) "Cet appareil" else "Connecté ${relativeTime(device.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onRevoke, enabled = enabled) { Text(if (isCurrent) "Quitter" else "Retirer") }
    }
}

// --- Membres bloqués --------------------------------------------------------------------------

@Composable
fun BlockedScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadBlocked() }
    SettingsScaffold("Membres bloqués", state, onBack, vm::clearMessages, modifier) {
        BlockedContent(state.blocked, state.blockedCards, state.busy, onUnblock = vm::unblock)
    }
}

@Composable
fun BlockedContent(blocked: List<Long>?, cards: Map<Long, MemberCard>, busy: Boolean, onUnblock: (Long) -> Unit) {
    var confirm by remember { mutableStateOf<Long?>(null) }
    when {
        blocked == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        blocked.isEmpty() -> Column(
            Modifier.fillMaxSize().padding(40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Block, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Personne n'est bloqué", style = MaterialTheme.typography.titleLarge)
            Text(
                "Bloque un membre depuis une conversation : il ne pourra plus te contacter.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        else -> LazyColumn(
            Modifier.widthIn(max = 560.dp).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(blocked, key = { it }) { id ->
                val card = cards[id]
                GlassCard(Modifier.fillMaxWidth().animateItem(), contentPadding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MemberAvatar(card?.username ?: "?", card?.photoUrl, 48.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(card?.username ?: "Membre n°$id", style = MaterialTheme.typography.titleMedium)
                            Text("Bloqué", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                        TextButton(onClick = { confirm = id }, enabled = !busy) { Text("Débloquer") }
                    }
                }
            }
        }
    }
    confirm?.let { id ->
        ConfirmDialog(
            title = "Débloquer ${cards[id]?.username ?: "ce membre"} ?",
            text = "Vous ne redevenez pas amis automatiquement : une nouvelle invitation sera nécessaire.",
            action = "Débloquer",
            onDismiss = { confirm = null },
            onConfirm = { confirm = null; onUnblock(id) },
        )
    }
}

// --- Aperçus ----------------------------------------------------------------------------------

@Preview(showSystemUi = true)
@Composable
private fun AccountPreview() {
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground(intensity = 0.6f)
            SettingsScaffold("Mon compte", SettingsUiState(), {}, {}) {
                AccountContent(Me(1, "maher", firstName = "Maher", lastName = "K", gender = "male", country = "TN", phoneNumber = "+21620000000"), false) {}
            }
        }
    }
}

@Preview(showSystemUi = true)
@Composable
private fun SecurityPreview() {
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground(intensity = 0.6f)
            val state = SettingsUiState(
                devices = listOf(
                    Device("a", "Matcho Android 1.0 - Google Pixel 9", "2026-12-16T10:00:00Z"),
                    Device("b", "Matcho Android 1.0 - Samsung SM-S928B", "2026-12-10T10:00:00Z"),
                ),
                currentSessionId = "a",
            )
            SettingsScaffold("Sécurité", state, {}, {}) { SecurityContent(state, { _, _ -> }, {}, {}) }
        }
    }
}

/** Langues proposées pour la traduction (codes ISO 639-1 pris en charge par LibreTranslate). */
internal val TRANSLATION_LANGUAGES = listOf("fr", "en", "ar", "es", "de", "it", "pt", "tr", "ru", "zh", "ja", "nl", "pl")

internal fun languageName(code: String): String =
    Locale.forLanguageTag(code).getDisplayLanguage(Locale.FRENCH).replaceFirstChar { it.titlecase(Locale.FRENCH) }
