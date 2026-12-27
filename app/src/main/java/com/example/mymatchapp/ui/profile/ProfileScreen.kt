@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.mymatchapp.ui.profile

import com.example.mymatchapp.ui.theme.success
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.School
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.mymatchapp.ui.settings.TRANSLATION_LANGUAGES
import com.example.mymatchapp.ui.settings.languageName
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymatchapp.data.api.Me
import com.example.mymatchapp.data.social.Preferences
import com.example.mymatchapp.data.social.Wallet
import com.example.mymatchapp.data.social.WalletMovement
import com.example.mymatchapp.ui.chat.CoinChip
import com.example.mymatchapp.ui.chat.giftLabel
import com.example.mymatchapp.ui.chat.relativeTime
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.GlassCard
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.components.MessageBanner
import com.example.mymatchapp.ui.components.staggeredEnter
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import com.example.mymatchapp.ui.theme.SuccessGreen
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R

@Composable
fun ProfileScreen(
    me: Me,
    onMeChanged: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAccount: () -> Unit = {},
    onOpenSecurity: () -> Unit = {},
    onOpenBlocked: () -> Unit = {},
    onTutorial: () -> Unit = {},
    onSelfie: () -> Unit = {},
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
        onTutorial = onTutorial,
        onSelfie = onSelfie,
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
    onTutorial: () -> Unit = {},
    onSelfie: () -> Unit = {},
) {
    LaunchedEffect(state.info, state.error) {
        if (state.info != null || state.error != null) {
            delay(3.seconds)
            onClearMessages()
        }
    }
    val scroll = rememberScrollState()
    var stats by remember(me.id) { mutableStateOf<com.example.mymatchapp.data.api.DatingCard?>(null) }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val expanded = (maxHeight * .44f).coerceIn(280.dp, 390.dp)
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProfileHeader(me, state, stats, scroll, expanded, onPickPhoto, onDeletePhoto, onSaveBio)
            com.example.mymatchapp.ui.astral.LocalSky.current?.let { session ->
                TextButton(onClick = { session.panel = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.profile_companion))
                }
            }
            MessageBanner(state.error, state.info)
            val hasPhoto = !me.photoUrl.isNullOrBlank()
            OutlinedButton(onClick = if (hasPhoto) onSelfie else onPickPhoto,
                enabled = !state.uploadingPhoto, modifier = Modifier.fillMaxWidth()) {
                Text(when {
                    !hasPhoto -> stringResource(R.string.profile_add_portrait_verify)
                    me.photoMatched -> stringResource(R.string.profile_photo_verified_manage)
                    me.selfiePassed -> stringResource(R.string.profile_selfie_verified_check)
                    else -> stringResource(R.string.profile_start_selfie)
                })
            }
            com.example.mymatchapp.ui.matching.ProfileGallery(me, state.photoVersion) { stats = it }
            WalletCard(state.wallet, Modifier.staggeredEnter(2))
            state.preferences?.let { PreferencesCard(it, state.saving, onSavePreferences, Modifier.staggeredEnter(3)) }
                ?: Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
            GlassCard(Modifier.fillMaxWidth().staggeredEnter(4), contentPadding = 8.dp) {
                SettingsLink(Icons.Rounded.School, stringResource(R.string.profile_tutorial), stringResource(R.string.profile_tutorial_hint), onTutorial)
                SettingsLink(Icons.Rounded.ManageAccounts, stringResource(R.string.profile_account), stringResource(R.string.profile_account_hint), onOpenAccount)
                SettingsLink(Icons.Rounded.Security, stringResource(R.string.profile_security), stringResource(R.string.profile_security_hint), onOpenSecurity)
                SettingsLink(Icons.Rounded.Block, stringResource(R.string.profile_blocked), stringResource(R.string.profile_blocked_hint), onOpenBlocked)
                com.example.mymatchapp.ui.i18n.LanguageSettingsRow()
            }
            OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Rounded.Logout, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_logout))
            }
            Spacer(Modifier.size(24.dp + com.example.mymatchapp.ui.shell.LocalTabBarInset.current))
        }
    }
}

@Composable
private fun WalletCard(wallet: Wallet?, modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth(), contentPadding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.wallet_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            CoinChip(wallet?.balance)
        }
        val history = wallet?.history.orEmpty().take(5)
        if (history.isEmpty()) {
            Text(
                stringResource(R.string.wallet_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        history.forEach { MovementRow(it) }
    }
}

/**
 * Libellé lisible d'une écriture : le serveur envoie une référence technique (« gift:18:100 »,
 * produit d'achat…) qui ne doit jamais s'afficher telle quelle.
 */
@Composable
private fun movementLabel(product: String?, amount: Int): String = when {
    product == "star" || product == "heart" -> stringResource(R.string.wallet_gift, giftLabel(product))
    product?.startsWith("gift:") == true ->
        stringResource(if (amount < 0) R.string.wallet_gift_sent else R.string.wallet_gift_received)
    amount > 0 -> stringResource(R.string.wallet_credit)
    amount < 0 -> stringResource(R.string.wallet_debit)
    else -> stringResource(R.string.wallet_movement)
}

@Composable
private fun MovementRow(movement: WalletMovement) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                movementLabel(movement.product, movement.amount),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(relativeTime(movement.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            (if (movement.amount > 0) "+" else "") + movement.amount,
            style = MaterialTheme.typography.titleSmall,
            color = if (movement.amount > 0) MaterialTheme.colorScheme.success else MaterialTheme.colorScheme.onSurfaceVariant,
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
        Text(stringResource(R.string.prefs_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.prefs_want_to_meet), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(null to R.string.prefs_everyone, "female" to R.string.prefs_women, "male" to R.string.prefs_men, "other" to R.string.prefs_others).forEach { (value, label) ->
                FilterChip(selected = prefs.gender == value, onClick = { prefs = prefs.copy(gender = value) }, label = { Text(stringResource(label)) })
            }
        }
        Text(
            stringResource(R.string.prefs_age_range, ages.startValue.roundToInt(), ages.endValue.roundToInt(), if (ages.endValue >= 80f) "+" else ""),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RangeSlider(state = ages, onValueChange = { ages.startValue = it.start; ages.endValue = it.endInclusive })
        SwitchRow(stringResource(R.string.prefs_my_country), prefs.country != null) { on ->
            prefs = prefs.copy(country = if (on) Locale.getDefault().country.takeIf { it.length == 2 } ?: "FR" else null)
        }
        HorizontalDivider()
        Text(stringResource(R.string.prefs_privacy), style = MaterialTheme.typography.titleMedium)
        SwitchRow(stringResource(R.string.prefs_show_online), prefs.showPresence) { prefs = prefs.copy(showPresence = it) }
        SwitchRow(stringResource(R.string.prefs_alerts), prefs.notifications) { prefs = prefs.copy(notifications = it) }
        SwitchRow(stringResource(R.string.prefs_translate), prefs.translation) { on ->
            val device = Locale.getDefault().language.lowercase().takeIf { it in TRANSLATION_LANGUAGES } ?: "fr"
            prefs = prefs.copy(translation = on, language = if (on) prefs.language ?: device else prefs.language)
        }
        AnimatedVisibility(prefs.translation) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.prefs_translate_to), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    stringResource(R.string.prefs_translate_note),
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
            stringResource(R.string.prefs_save),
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
