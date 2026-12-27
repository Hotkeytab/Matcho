@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.example.mymatchapp.ui.settings

import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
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
import androidx.compose.ui.res.pluralStringResource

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
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) }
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
    SettingsScaffold(stringResource(R.string.profile_account), state, onBack, vm::clearMessages, modifier) {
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
            Text(stringResource(R.string.settings_identity), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_identity_private),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MatchoTextField(firstName, stringResource(R.string.register_first_name), leadingIcon = Icons.Rounded.Badge, capitalization = KeyboardCapitalization.Words)
            MatchoTextField(lastName, stringResource(R.string.register_last_name), leadingIcon = Icons.Rounded.Badge, capitalization = KeyboardCapitalization.Words)
            MatchoTextField(
                phone, stringResource(R.string.register_phone),
                leadingIcon = Icons.Rounded.Phone,
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Done,
                isError = !phoneValid,
                supportingText = if (!phoneValid) stringResource(R.string.settings_phone_invalid) else null,
            )
            Text(stringResource(R.string.register_i_am), style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                GENDERS.forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = gender == value,
                        onClick = { gender = value },
                        shape = SegmentedButtonDefaults.itemShape(index, GENDERS.size),
                    ) { Text(stringResource(label)) }
                }
            }
        }

        GlassCard(Modifier.fillMaxWidth().staggeredEnter(1), contentPadding = 20.dp) {
            Text(stringResource(R.string.settings_video_meetings), style = MaterialTheme.typography.titleMedium)
            PickerField(
                label = stringResource(R.string.register_country),
                value = country?.let { "${flag(it)}  ${countryName(it)}" },
                onClick = { pickingCountry = true },
                leadingIcon = Icons.Rounded.Public,
            )
            val age = birthMillis?.let(::ageFrom)
            if (me.dateOfBirth != null) {
                PickerField(
                    label = stringResource(R.string.register_birth_date),
                    value = me.age?.let { pluralStringResource(R.plurals.register_age, it, it) } ?: me.dateOfBirth,
                    onClick = {},
                    leadingIcon = Icons.Rounded.Cake,
                    supportingText = stringResource(R.string.settings_birth_locked),
                )
            } else {
                PickerField(
                    label = stringResource(R.string.register_birth_date),
                    value = birthMillis?.let(::longDate),
                    onClick = { pickingDate = true },
                    leadingIcon = Icons.Rounded.Cake,
                    isError = age != null && age < 18,
                    supportingText = when {
                        age == null -> stringResource(R.string.settings_birth_needed)
                        age < 18 -> stringResource(R.string.settings_birth_minor)
                        else -> stringResource(R.string.settings_birth_final, pluralStringResource(R.plurals.register_age, age, age))
                    },
                )
            }
        }

        GradientButton(
            stringResource(R.string.action_save),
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
                ) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(picker) }
    }
    if (pickingCountry) {
        CountrySheet(onDismiss = { pickingCountry = false }, onPick = { country = it; pickingCountry = false })
    }
    if (confirmBirth) {
        ConfirmDialog(
            title = stringResource(R.string.settings_confirm_birth_title),
            text = stringResource(R.string.settings_confirm_birth_body, birthMillis?.let(::longDate).orEmpty()),
            action = stringResource(R.string.action_confirm_short),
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
    SettingsScaffold(stringResource(R.string.profile_security), state, onBack, vm::clearMessages, modifier) {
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
            Text(stringResource(R.string.settings_password), style = MaterialTheme.typography.titleMedium)
            MatchoPasswordField(current, stringResource(R.string.settings_current_password), leadingIcon = Icons.Rounded.Lock, imeAction = ImeAction.Next)
            MatchoPasswordField(
                next, stringResource(R.string.forgot_new_password),
                leadingIcon = Icons.Rounded.LockReset,
                imeAction = ImeAction.Next,
                isError = next.text.isNotEmpty() && !nextValid,
                supportingText = stringResource(if (nextBytes > 72) R.string.register_password_max else R.string.register_password_min),
            )
            MatchoPasswordField(
                repeat, stringResource(R.string.settings_confirm_new_password),
                leadingIcon = Icons.Rounded.LockReset,
                isError = repeat.text.isNotEmpty() && !matches,
                supportingText = if (repeat.text.isNotEmpty() && !matches) stringResource(R.string.forgot_passwords_differ) else null,
            )
            Text(
                stringResource(R.string.settings_password_logout_all),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            GradientButton(
                stringResource(R.string.settings_change_password),
                onClick = { onChangePassword(current.text.toString(), next.text.toString()) },
                enabled = current.text.isNotEmpty() && nextValid && matches && !state.busy,
                loading = state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        GlassCard(Modifier.fillMaxWidth().staggeredEnter(1), contentPadding = 20.dp) {
            Text(stringResource(R.string.settings_devices), style = MaterialTheme.typography.titleMedium)
            val devices = state.devices
            when {
                devices == null -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                devices.isEmpty() -> Text(stringResource(R.string.settings_no_devices), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> devices.forEach { device ->
                    DeviceRow(device, isCurrent = device.id == state.currentSessionId, enabled = !state.busy, onRevoke = { onRevoke(device.id) })
                }
            }
            OutlinedButton(onClick = { confirmAll = true }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Devices, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_logout_all))
            }
        }
    }

    if (confirmAll) {
        ConfirmDialog(
            title = stringResource(R.string.settings_logout_all_title),
            text = stringResource(R.string.settings_logout_all_body),
            action = stringResource(R.string.settings_disconnect),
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
                device.device?.takeIf { it.isNotBlank() } ?: stringResource(R.string.settings_unknown_device),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
            )
            Text(
                if (isCurrent) stringResource(R.string.settings_this_device) else stringResource(R.string.settings_connected_at, relativeTime(device.createdAt)),
                style = MaterialTheme.typography.labelSmall,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onRevoke, enabled = enabled) { Text(stringResource(if (isCurrent) R.string.settings_leave else R.string.action_remove)) }
    }
}

// --- Membres bloqués --------------------------------------------------------------------------

@Composable
fun BlockedScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadBlocked() }
    SettingsScaffold(stringResource(R.string.profile_blocked), state, onBack, vm::clearMessages, modifier) {
        if (state.blockedLoadFailed) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text(stringResource(R.string.blocked_load_failed))
                OutlinedButton(onClick = vm::loadBlocked) { Text(stringResource(R.string.action_retry)) }
            }
        } else {
            BlockedContent(state.blocked, state.blockedCards, state.busy, onUnblock = vm::unblock)
        }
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
            Text(stringResource(R.string.blocked_empty_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.blocked_empty_body),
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
                            Text(card?.username ?: stringResource(R.string.blocked_member_number, id), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.blocked_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                        TextButton(onClick = { confirm = id }, enabled = !busy) { Text(stringResource(R.string.action_unblock)) }
                    }
                }
            }
        }
    }
    confirm?.let { id ->
        ConfirmDialog(
            title = stringResource(R.string.unblock_title, cards[id]?.username ?: stringResource(R.string.inbox_this_member)),
            text = stringResource(R.string.unblock_body),
            action = stringResource(R.string.action_unblock),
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
    Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) }
