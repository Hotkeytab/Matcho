@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.mymatchapp.ui.call

import androidx.compose.material.icons.rounded.Call
import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.social.CallMatch
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.MemberAvatar
import com.example.mymatchapp.ui.theme.MatchoRaspberryDeep
import com.example.mymatchapp.ui.theme.MatchoBlush
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import com.example.mymatchapp.ui.theme.SuccessGreen
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

private val HangUpRed = Color(0xFFE53950)

/** Écran d'appel sortant : sonnerie animée jusqu'à l'acceptation, au refus ou à l'expiration. */
@Composable
fun OutgoingCallScreen(
    peerId: Long,
    peer: MemberCard?,
    onConnected: (CallMatch) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    voice: Boolean = false,
) {
    val vm: CallViewModel = viewModel(key = "call-$peerId-$voice", factory = CallViewModel.factory(peerId, voice))
    val state by vm.state.collectAsStateWithLifecycle()
    val session = androidx.compose.runtime.saveable.rememberSaveable { java.util.UUID.randomUUID().toString() }
    LaunchedEffect(vm, session) { vm.start(session) }
    val hangUp = {
        vm.cancel()
        onClose()
    }
    BackHandler(onBack = hangUp)
    LaunchedEffect(state) {
        if (state != vm.state.value) return@LaunchedEffect
        when (val s = state) {
            is OutgoingCallState.Connected -> onConnected(s.match)
            is OutgoingCallState.Over -> {
                delay(2.seconds)
                onClose()
            }
            else -> Unit
        }
    }
    val status = when (val s = state) {
        OutgoingCallState.Dialing -> stringResource(R.string.call_connecting)
        is OutgoingCallState.Ringing -> stringResource(R.string.call_ringing)
        is OutgoingCallState.Connected -> stringResource(R.string.call_connecting)
        is OutgoingCallState.Over -> s.message
    }
    val kind = stringResource(if (voice) R.string.call_voice else R.string.call_video)
    CallLayout(peer, "$kind · $status", modifier, video = !voice) {
        RoundAction(Icons.Rounded.CallEnd, stringResource(R.string.video_hang_up), HangUpRed, hangUp)
    }
}

/** Sonnerie entrante plein écran, avec la sonnerie du téléphone et des vibrations. */
@Composable
fun IncomingCallOverlay(
    caller: MemberCard?,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
    voice: Boolean = false,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val inspection = LocalInspectionMode.current
    BackHandler(onBack = onDecline)
    DisposableEffect(Unit) {
        val ringtone = if (inspection) null else runCatching {
            RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= 28) isLooping = true
                play()
            }
        }.getOrNull()
        onDispose { ringtone?.stop() }
    }
    LaunchedEffect(Unit) {
        while (!inspection) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(1.2.seconds)
        }
    }
    CallLayout(caller, stringResource(if (voice) R.string.call_incoming_voice else R.string.call_incoming_video), modifier.background(Color.Black.copy(alpha = 0.35f))) {
        RoundAction(Icons.Rounded.CallEnd, stringResource(R.string.action_decline), HangUpRed, onDecline)
        RoundAction(if (voice) Icons.Rounded.Call else Icons.Rounded.Videocam, stringResource(R.string.action_accept), com.example.mymatchapp.ui.theme.SuccessGreenLight, onAccept, pulse = true)
    }
}

@Composable
private fun CallLayout(peer: MemberCard?, status: String, modifier: Modifier, video: Boolean = false, actions: @Composable () -> Unit) {
    Box(modifier.fillMaxSize()) {
        AuroraBackground()
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(vertical = 48.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.6f))
            Box(contentAlignment = Alignment.BottomCenter) {
                RingingAvatar(peer)
                val sky = com.example.mymatchapp.ui.astral.LocalSky.current
                if (video && sky?.moments == true && sky.sky?.state?.let { !it.hidden && it.mode != 2 } == true) {
                    val blink = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(500)
                        blink.animateTo(.12f, tween(120))
                        blink.animateTo(1f, tween(160))
                    }
                    Text("📹", Modifier.graphicsLayer { scaleY = blink.value }, style = MaterialTheme.typography.headlineLarge)
                }
            }
            Spacer(Modifier.size(28.dp))
            Text(peer?.username ?: "…", style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
            Text(status, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { actions() }
        }
    }
}

/** Avatar entouré d'ondes qui se propagent (dessinées en phase de dessin). */
@Composable
private fun RingingAvatar(peer: MemberCard?) {
    val transition = rememberInfiniteTransition(label = "ring")
    val wave = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1_800, easing = LinearEasing)), label = "wave")
    Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            repeat(3) { i ->
                val p = (wave.value + i / 3f) % 1f
                drawCircle(
                    brush = Brush.sweepGradient(listOf(MatchoRaspberryDeep, MatchoBlush, MatchoRaspberryDeep)),
                    radius = size.minDimension / 2f * (0.5f + 0.5f * p),
                    alpha = (1f - p) * 0.6f,
                    style = Stroke(width = 3.dp.toPx()),
                )
            }
        }
        MemberAvatar(peer?.username ?: "?", peer?.photoUrl, 140.dp)
    }
}

@Composable
private fun RoundAction(icon: ImageVector, label: String, color: Color, onClick: () -> Unit, pulse: Boolean = false) {
    val haptics = LocalHapticFeedback.current
    val transition = rememberInfiniteTransition(label = "action")
    val scale = transition.animateFloat(1f, if (pulse) 1.08f else 1f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "scale")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(76.dp)
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
                .clip(CircleShape)
                .background(color)
                .clickable(role = Role.Button) {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onClick()
                },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(34.dp)) }
        Spacer(Modifier.size(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Preview(showSystemUi = true)
@Composable
private fun IncomingCallPreview() {
    MyMatchappTheme(darkTheme = true) {
        IncomingCallOverlay(MemberCard(2, "alice", friend = true), onAccept = {}, onDecline = {})
    }
}
