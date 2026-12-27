package com.example.mymatchapp.ui.home

import com.example.mymatchapp.ui.theme.coinContainer
import com.example.mymatchapp.ui.theme.coin
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.api.Me
import com.example.mymatchapp.ui.auth.ActionState
import com.example.mymatchapp.ui.auth.flag
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.GlassCard
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.components.MatchoTextField
import com.example.mymatchapp.ui.components.MemberAvatar
import com.example.mymatchapp.ui.components.MatchoWordmark
import com.example.mymatchapp.ui.components.MessageBanner
import com.example.mymatchapp.ui.components.staggeredEnter
import com.example.mymatchapp.ui.theme.MatchoApricot
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.foundation.layout.offset
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.lettering
import com.example.mymatchapp.ui.theme.MatchoRaspberryDeep
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import androidx.compose.material.icons.rounded.Cake
import com.example.mymatchapp.ui.theme.SuccessGreen
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R

/**
 * En-tête des onglets (Matching) : salutation, solde, notifications et, tant que le compte n'est pas
 * prêt, la liste des étapes (e-mail, 18 ans, selfie). La rencontre vidéo aléatoire et son accueil
 * sont mis de côté sur la branche `rencontre-video-v1`.
 */
@Composable
fun HomeHeader(
    me: Me,
    action: ActionState,
    onSendCode: () -> Unit,
    onConfirmCode: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenNotifications: () -> Unit,
    onSelfie: () -> Unit,
    modifier: Modifier = Modifier,
    unreadNotices: Long = 0,
    balance: Int? = null,
    onOpenAccount: () -> Unit = {},
) {
    val ready = me.emailVerified && (me.age ?: 0) >= 18 && me.selfiePassed
    Column(modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TopBar(me, balance ?: me.coins, unreadNotices, onOpenNotifications, Modifier.staggeredEnter(0))
        MessageBanner(action.error, action.info)
        AnimatedVisibility(!ready, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Box(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                UnlockCard(me, action, onSendCode, onConfirmCode, onRefresh, onOpenAccount, onSelfie)
            }
        }
    }
}

// --- Barre du haut ------------------------------------------------------------------------------

@Composable
private fun TopBar(me: Me, coins: Int, unreadNotices: Long, onOpenNotifications: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        MemberAvatar(me.username, me.photoUrl, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.home_hello, me.username, me.country?.let(::flag).orEmpty()), style = MaterialTheme.typography.titleLarge, maxLines = 1)
            MatchoWordmark(style = MaterialTheme.typography.labelLarge)
        }
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.coinContainer) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Toll, contentDescription = null, tint = MaterialTheme.colorScheme.coin, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("$coins", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.coin)
            }
        }
        IconButton(onClick = onOpenNotifications) {
            BadgedBox(badge = {
                if (unreadNotices > 0) Badge { Text(if (unreadNotices > 99) "99+" else unreadNotices.toString()) }
            }) {
                Icon(Icons.Rounded.Notifications, contentDescription = stringResource(R.string.notifications_title))
            }
        }
    }
}

/** Avatar à initiale entouré d'un anneau dégradé. */
@Composable
fun Avatar(name: String, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .border(2.5.dp, MatchoGradients.brand(), CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.take(1).uppercase(),
            style = MaterialTheme.typography.titleLarge.copy(brush = MaterialTheme.colorScheme.lettering),
        )
    }
}

// --- Carte de déblocage ---------------------------------------------------------------------------

@Composable
private fun UnlockCard(
    me: Me,
    action: ActionState,
    onSendCode: () -> Unit,
    onConfirmCode: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenAccount: () -> Unit,
    onSelfie: () -> Unit,
) {
    val code = rememberTextFieldState()
    val adult = (me.age ?: 0) >= 18
    GlassCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.home_activate), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.home_activate_body), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        CheckRow(done = me.emailVerified, label = stringResource(R.string.home_email_confirmed))
        AnimatedVisibility(!me.emailVerified, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.home_code_sent_to, me.email ?: stringResource(R.string.home_your_address)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(onClick = onSendCode, enabled = !action.busy) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.home_send_code))
                }
                MatchoTextField(
                    code, stringResource(R.string.home_code_label), leadingIcon = Icons.Rounded.Key, imeAction = ImeAction.Done,
                    supportingText = stringResource(R.string.home_code_hint),
                    onImeAction = { if (code.text.isNotBlank()) onConfirmCode(code.text.toString().trim()) },
                )
                GradientButton(
                    text = stringResource(R.string.home_confirm_address),
                    icon = Icons.Rounded.MarkEmailRead,
                    onClick = { onConfirmCode(code.text.toString().trim()) },
                    enabled = code.text.isNotBlank(),
                    loading = action.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        CheckRow(
            done = adult,
            label = stringResource(if (adult) R.string.home_adult_declared else R.string.home_adult_required),
        )
        if (me.dateOfBirth == null) {
            FilledTonalButton(onClick = onOpenAccount) {
                Icon(Icons.Rounded.Cake, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.home_declare_birth))
            }
        }
        CheckRow(done = me.selfiePassed,
            label = stringResource(if (me.selfiePassed) R.string.home_selfie_verified else R.string.home_selfie_required))
        if (!me.selfiePassed) {
            FilledTonalButton(onClick = onSelfie) {
                Text(stringResource(if (me.photoUrl.isNullOrBlank()) R.string.home_add_profile_photo else R.string.profile_start_selfie))
            }
        }
        TextButton(onClick = onRefresh, enabled = !action.busy, modifier = Modifier.align(Alignment.End)) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.home_refresh_status))
        }
    }
}

@Composable
private fun CheckRow(done: Boolean, label: String) {
    val pop = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    Row(verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            targetState = done,
            transitionSpec = { scaleIn(pop) togetherWith scaleOut() },
            label = "check",
        ) { ok ->
            Icon(
                if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (ok) SuccessGreen else MaterialTheme.colorScheme.outline,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeHeaderPreview() {
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground()
            HomeHeader(
                me = Me(id = 1, username = "maher", email = "maher@example.org", age = 25, coins = 40, country = "TN"),
                action = ActionState(), onSendCode = {}, onConfirmCode = {}, onRefresh = {}, onOpenNotifications = {},
                onSelfie = {}, unreadNotices = 3,
            )
        }
    }
}
