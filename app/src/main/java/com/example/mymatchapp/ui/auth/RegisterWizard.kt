package com.example.mymatchapp.ui.auth

import androidx.annotation.StringRes
import androidx.compose.ui.res.pluralStringResource
import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.ui.theme.success
import com.example.mymatchapp.ui.theme.coin
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.api.RegisterRequest
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.GlassCard
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.components.MatchoPasswordField
import com.example.mymatchapp.ui.components.MatchoTextField
import com.example.mymatchapp.ui.components.MessageBanner
import com.example.mymatchapp.ui.components.PickerField
import com.example.mymatchapp.ui.theme.MatchoAmber
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import com.example.mymatchapp.ui.theme.SuccessGreen
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal val USERNAME = Regex("[a-zA-Z0-9_.-]{3,48}")
private val EMAIL = Regex("[^@ ]+@[^@ ]+[.][^@ ]+")
internal val PHONE = Regex("[+0-9 ().-]{6,24}")
internal val GENDERS = listOf("female" to R.string.gender_female, "male" to R.string.gender_male, "other" to R.string.gender_other)

private data class StepInfo(@param:StringRes val title: Int, @param:StringRes val subtitle: Int)

private val STEPS = listOf(
    StepInfo(R.string.register_step_account, R.string.register_step_account_hint),
    StepInfo(R.string.register_step_identity, R.string.register_step_identity_hint),
    StepInfo(R.string.register_step_details, R.string.register_step_details_hint),
)

/** Inscription en trois étapes, avec progression ondulée et transitions directionnelles. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RegisterWizard(
    action: ActionState,
    onRegister: (RegisterRequest) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val username = rememberTextFieldState()
    val email = rememberTextFieldState()
    val password = remember { TextFieldState() }
    val firstName = rememberTextFieldState()
    val lastName = rememberTextFieldState()
    val phone = rememberTextFieldState()
    var gender by rememberSaveable { mutableStateOf("") }
    var birthMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var country by rememberSaveable { mutableStateOf(Locale.getDefault().country.takeIf { it.length == 2 } ?: "FR") }

    val passwordBytes = password.text.toString().toByteArray(Charsets.UTF_8).size
    val stepValid = when (step) {
        0 -> USERNAME.matches(username.text) && EMAIL.matches(email.text.trim()) &&
            password.text.length >= 12 && passwordBytes <= 72
        1 -> firstName.text.isNotBlank() && lastName.text.isNotBlank() && PHONE.matches(phone.text.trim()) && gender.isNotEmpty()
        else -> birthMillis?.let(::isAdult) == true && country.length == 2
    }
    val back: () -> Unit = { if (step == 0) onExit() else step -= 1 }
    BackHandler(enabled = !action.busy, onBack = back)

    val progress by animateFloatAsState(
        (step + 1f) / STEPS.size,
        MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "progress",
    )

    AuthColumn(modifier) {
        SmallBrandHeader()
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = back, enabled = !action.busy) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
                Spacer(Modifier.width(12.dp))
                LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.register_step_count, step + 1, STEPS.size), style = MaterialTheme.typography.labelLarge)
            }
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally { if (forward) it else -it } + fadeIn()) togetherWith
                        (slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
                },
                label = "step",
            ) { current ->
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(stringResource(STEPS[current].title), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        stringResource(STEPS[current].subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    when (current) {
                        0 -> AccountStep(username, email, password, passwordBytes)
                        1 -> IdentityStep(firstName, lastName, phone, gender) { gender = it }
                        else -> DetailsStep(birthMillis, { birthMillis = it }, country) { country = it }
                    }
                }
            }
            MessageBanner(action.error, action.info)
            val last = step == STEPS.lastIndex
            GradientButton(
                text = if (last) stringResource(R.string.register_create) else stringResource(R.string.action_continue),
                icon = if (last) Icons.Rounded.Celebration else Icons.AutoMirrored.Rounded.ArrowForward,
                enabled = stepValid,
                loading = action.busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (!last) {
                        step++
                    } else {
                        onRegister(
                            RegisterRequest(
                                username = username.text.trim().toString(),
                                password = password.text.toString(),
                                email = email.text.trim().toString(),
                                gender = gender,
                                firstName = firstName.text.trim().toString(),
                                lastName = lastName.text.trim().toString(),
                                phoneNumber = phone.text.trim().toString(),
                                dateOfBirth = birthMillis?.let(::isoDate),
                                country = country,
                            )
                        )
                    }
                },
            )
        }
        TextButton(onClick = onExit, enabled = !action.busy) { Text(stringResource(R.string.register_have_account)) }
    }
}

// --- Étape 1 : compte -------------------------------------------------------------------------

@Composable
private fun AccountStep(username: TextFieldState, email: TextFieldState, password: TextFieldState, passwordBytes: Int) {
    val badUsername = username.text.isNotEmpty() && !USERNAME.matches(username.text)
    val badEmail = email.text.isNotEmpty() && !EMAIL.matches(email.text.trim())
    MatchoTextField(
        username, stringResource(R.string.register_username), leadingIcon = Icons.Rounded.Person, isError = badUsername,
        supportingText = if (badUsername) stringResource(R.string.register_username_rule) else null,
    )
    MatchoTextField(
        email, stringResource(R.string.register_email), leadingIcon = Icons.Rounded.AlternateEmail, keyboardType = KeyboardType.Email,
        isError = badEmail, supportingText = if (badEmail) stringResource(R.string.register_email_invalid) else null,
    )
    MatchoPasswordField(
        password, stringResource(R.string.login_password), leadingIcon = Icons.Rounded.Lock, imeAction = ImeAction.Done,
        isError = passwordBytes > 72,
        supportingText = if (passwordBytes > 72) stringResource(R.string.register_password_max) else stringResource(R.string.register_password_min),
    )
    PasswordStrength(password.text.toString())
}

@Composable
private fun PasswordStrength(password: String) {
    val score = remember(password) {
        if (password.isEmpty()) 0 else listOf(
            password.length >= 12,
            password.length >= 16,
            password.any { it.isUpperCase() } && password.any { it.isLowerCase() },
            password.any { it.isDigit() },
            password.any { !it.isLetterOrDigit() },
        ).count { it }
    }
    val (label, color) = when {
        password.isEmpty() -> "" to MaterialTheme.colorScheme.outline
        password.length < 12 -> stringResource(R.string.register_strength_short) to MaterialTheme.colorScheme.error
        score <= 2 -> stringResource(R.string.register_strength_fair) to MaterialTheme.colorScheme.coin
        score <= 3 -> stringResource(R.string.register_strength_good) to MaterialTheme.colorScheme.secondary
        else -> stringResource(R.string.register_strength_great) to MaterialTheme.colorScheme.success
    }
    val animatedColor by animateColorAsState(color, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "strengthColor")
    val fraction by animateFloatAsState(score / 5f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "strength")
    Row(verticalAlignment = Alignment.CenterVertically) {
        LinearProgressIndicator(
            progress = { fraction },
            color = animatedColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.weight(1f).height(6.dp).clip(MaterialTheme.shapes.small),
        )
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = animatedColor, modifier = Modifier.width(72.dp))
    }
}

// --- Étape 2 : identité -----------------------------------------------------------------------

@Composable
private fun IdentityStep(
    firstName: TextFieldState,
    lastName: TextFieldState,
    phone: TextFieldState,
    gender: String,
    onGender: (String) -> Unit,
) {
    MatchoTextField(firstName, stringResource(R.string.register_first_name), leadingIcon = Icons.Rounded.Badge, capitalization = KeyboardCapitalization.Words)
    MatchoTextField(lastName, stringResource(R.string.register_last_name), leadingIcon = Icons.Rounded.Badge, capitalization = KeyboardCapitalization.Words)
    MatchoTextField(phone, stringResource(R.string.register_phone), leadingIcon = Icons.Rounded.Phone, keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done)
    GenderPicker(gender, onGender)
}

/** Choix du genre (boutons segmentés), partagé avec l'inscription Google. */
@Composable
internal fun GenderPicker(gender: String, onGender: (String) -> Unit) {
    Text(stringResource(R.string.register_i_am), style = MaterialTheme.typography.titleSmall)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        GENDERS.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = gender == value,
                onClick = { onGender(value) },
                shape = SegmentedButtonDefaults.itemShape(index, GENDERS.size),
            ) { Text(stringResource(label)) }
        }
    }
}

// --- Étape 3 : date de naissance et pays ------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailsStep(
    birthMillis: Long?,
    onBirth: (Long) -> Unit,
    country: String,
    onCountry: (String) -> Unit,
) {
    var pickingDate by remember { mutableStateOf(false) }
    var pickingCountry by remember { mutableStateOf(false) }
    val age = birthMillis?.let(::ageFrom)

    PickerField(
        label = stringResource(R.string.register_birth_date),
        value = birthMillis?.let(::longDate),
        onClick = { pickingDate = true },
        leadingIcon = Icons.Rounded.Cake,
        isError = age != null && age < 18,
        supportingText = when {
            age == null -> null
            age < 18 -> stringResource(R.string.register_under_18)
            else -> pluralStringResource(R.plurals.register_age, age, age)
        },
    )
    PickerField(
        label = stringResource(R.string.register_country),
        value = "${flag(country)}  ${countryName(country)}",
        onClick = { pickingCountry = true },
        leadingIcon = Icons.Rounded.Public,
    )

    if (pickingDate) {
        val now = remember { System.currentTimeMillis() }
        val state = rememberDatePickerState(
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
                    onClick = { state.selectedDateMillis?.let(onBirth); pickingDate = false },
                    enabled = state.selectedDateMillis != null,
                ) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state) }
    }

    if (pickingCountry) {
        CountrySheet(onDismiss = { pickingCountry = false }, onPick = { onCountry(it); pickingCountry = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CountrySheet(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val query = rememberTextFieldState()
    val all = remember {
        Locale.getISOCountries().map { it to countryName(it) }.sortedBy { it.second }
    }
    val q = query.text.toString().trim()
    val filtered = if (q.isEmpty()) all else all.filter { (code, name) ->
        name.contains(q, ignoreCase = true) || code.equals(q, ignoreCase = true)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text(stringResource(R.string.register_country_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
            MatchoTextField(query, stringResource(R.string.action_search), leadingIcon = Icons.Rounded.Search, imeAction = ImeAction.Search)
            Spacer(Modifier.height(8.dp))
            LazyColumn {
                items(filtered, key = { it.first }) { (code, name) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onPick(code) }
                            .padding(vertical = 14.dp, horizontal = 8.dp)
                            .animateItem(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(flag(code), style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.width(16.dp))
                        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(code, style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                    }
                }
            }
        }
    }
}

// --- Utilitaires (sans java.time, indisponible avant l'API 26) --------------------------------

/** Le DatePicker renvoie minuit UTC : on formate en UTC pour ne pas décaler d'un jour. */
internal fun isoDate(utcMillis: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(utcMillis)

internal fun longDate(utcMillis: Long): String =
    DateFormat.getDateInstance(DateFormat.LONG, Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(utcMillis)

internal fun ageFrom(utcMillis: Long): Int {
    val birth = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    val today = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    var age = today.get(Calendar.YEAR) - birth.get(Calendar.YEAR)
    val month = today.get(Calendar.MONTH) - birth.get(Calendar.MONTH)
    if (month < 0 || (month == 0 && today.get(Calendar.DAY_OF_MONTH) < birth.get(Calendar.DAY_OF_MONTH))) age--
    return age
}

/** Même règle que le serveur : 18 ans révolus et date plausible (moins de 120 ans). */
internal fun isAdult(utcMillis: Long): Boolean = ageFrom(utcMillis) in 18..120

internal fun countryName(code: String): String =
    Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.getDefault()).ifBlank { code }

/** Drapeau emoji à partir des « regional indicator symbols ». */
internal fun flag(code: String): String {
    if (code.length != 2 || !code.all { it in 'A'..'Z' }) return "🏳️"
    return code.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
}

@Preview(showSystemUi = true)
@Composable
private fun RegisterPreview() {
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground()
            RegisterWizard(ActionState(), {}, {})
        }
    }
}
