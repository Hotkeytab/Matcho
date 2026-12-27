package com.example.mymatchapp.ui.video

import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.ui.components.ReportDialog

import android.Manifest
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.ui.auth.flag
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.GlassCard
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.components.MessageBanner
import com.example.mymatchapp.ui.home.Avatar
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.MatchoRaspberryDeep
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

private val PERMISSIONS = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
private val VOICE_PERMISSIONS = arrayOf(Manifest.permission.RECORD_AUDIO)

/**
 * Écran de rencontre vidéo. Le ViewModel (caméra, WebRTC, socket) vit exactement le temps de l'écran :
 * il est libéré dès qu'on revient à l'accueil. Passer l'app en arrière-plan termine la session.
 */
@Composable
fun VideoScreen(onExit: () -> Unit, directRoom: String? = null, directPeer: MemberCard? = null, voice: Boolean = false) {
    // Appel vocal : seul le micro est demandé ; la caméra le sera si l'on passe en vidéo.
    val needed = if (voice) VOICE_PERMISSIONS else PERMISSIONS
    val context = LocalContext.current
    val activity = LocalActivity.current

    // Portrait pendant l'appel (comme les apps de rencontre vidéo), restauré en sortie.
    DisposableEffect(activity) {
        val previous = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose { if (previous != null) activity.requestedOrientation = previous }
    }

    var granted by remember {
        mutableStateOf(needed.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED })
    }
    var askedOnce by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        askedOnce = true
        granted = result.values.all { it }
    }

    BackHandler(onBack = onExit)

    if (!granted) {
        Box(Modifier.fillMaxSize()) {
            AuroraBackground()
            PermissionGate(
                permanentlyDenied = askedOnce && activity != null &&
                    needed.none { androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, it) },
                onRequest = { launcher.launch(needed) },
                onOpenSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    )
                },
                onExit = onExit,
            )
        }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            granted = needed.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        }
        return
    }

    // ViewModelStore propre à l'écran : tout est libéré (caméra, PeerConnection, socket) à la sortie.
    val store = remember { ViewModelStore() }
    DisposableEffect(Unit) { onDispose { store.clear() } }
    val owner = remember { object : ViewModelStoreOwner { override val viewModelStore = store } }
    val extras = remember {
        MutableCreationExtras().apply {
            set(ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY, context.applicationContext as android.app.Application)
        }
    }
    val vm: VideoViewModel = viewModel(
        viewModelStoreOwner = owner,
        factory = VideoViewModel.factory(directRoom, directPeer, voice),
        extras = extras,
    )

    LaunchedEffect(Unit) { vm.start() }
    val cameraNeeded = stringResource(R.string.call_camera_needed)
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.toggleCamera() else vm.showNotice(cameraNeeded)
    }
    val toggleCamera = {
        val missing = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        if (!vm.state.value.cameraOn && missing) cameraPermission.launch(Manifest.permission.CAMERA) else vm.toggleCamera()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        vm.leave()
        onExit()
    }

    val state by vm.state.collectAsStateWithLifecycle()
    com.example.mymatchapp.ui.components.CaptureEffect(state.phase == VideoPhase.InCall) {
        state.room?.let(vm::reportCapture)
    }
    val local by vm.localVideo.collectAsStateWithLifecycle()
    val remote by vm.remoteVideo.collectAsStateWithLifecycle()
    // Appel entre amis raccroché (par moi ou par l'autre) : retour.
    LaunchedEffect(state.ended) { if (state.ended) onExit() }

    VideoContent(
        state = state,
        localVideo = { mod, overlay ->
            VideoRenderer(local, vm.eglContext, mod, mirror = state.frontCamera, overlay = overlay)
        },
        remoteVideo = { mod ->
            key(state.room) { VideoRenderer(null, vm.eglContext, mod, feed = remote?.takeIf { it.room == state.room }) }
        },
        onArrival = vm::arrived,
        onShield = vm::shield,
        onBlock = vm::block,
        onSkip = vm::skip,
        onLike = vm::like,
        onReport = vm::report,
        onToggleMic = vm::toggleMic,
        onToggleCamera = toggleCamera,
        onSwitchCamera = vm::switchCamera,
        onToggleSpeaker = vm::toggleSpeaker,
        onRetry = vm::retry,
        onClearNotice = vm::clearNotice,
        onDismissCelebration = vm::dismissCelebration,
        onHangUp = vm::hangUp,
        onExit = {
            vm.leave()
            onExit()
        },
    )
}

/** Contenu sans état (prévisualisable) : les rendus vidéo sont injectés. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VideoContent(
    state: VideoUiState,
    localVideo: @Composable (Modifier, overlay: Boolean) -> Unit,
    remoteVideo: @Composable (Modifier) -> Unit,
    onSkip: () -> Unit,
    onLike: () -> Unit,
    onReport: suspend (String) -> Unit,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onRetry: () -> Unit,
    onClearNotice: () -> Unit,
    onDismissCelebration: () -> Unit,
    onExit: () -> Unit,
    onHangUp: () -> Unit = {},
    onArrival: (String) -> Unit = {},
    onShield: (String) -> Unit = {},
    onBlock: () -> Unit = {},
    onToggleSpeaker: () -> Unit = {},
) {
    var reporting by remember(state.phase, state.memberId) { mutableStateOf(false) }
    val live = state.phase == VideoPhase.InCall
    val inEncounter = state.room != null

    LaunchedEffect(state.notice) {
        if (state.notice != null) {
            delay(3.5.seconds)
            onClearNotice()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // Aucun SurfaceView distant avant la fin du trajet ET la validation du média.
        when {
            // Appel entre amis, caméra de l'ami éteinte (appel vocal ou caméra coupée) : avatar animé.
            live && state.direct && !state.peerCameraOn -> VoiceStage(state.peer, state.room, state.voice)
            live -> key(state.room) {
                SwipeToSkip(enabled = !state.direct, onSkip = onSkip) {
                    if (state.remoteDark) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.video_paused), color = Color.White)
                        }
                    } else {
                        remoteVideo(Modifier.fillMaxSize())
                    }
                }
            }
            state.phase == VideoPhase.Protected || state.phase == VideoPhase.Failed -> AuroraBackground()
            state.direct -> ConnectingVeil(state.peer)
            // Rencontre aléatoire mise de côté (branche `rencontre-video-v1`) : seuls les appels entre amis passent ici.
            else -> AuroraBackground()
        }

        // Dégradés haut/bas pour la lisibilité des contrôles sur la vidéo.
        Box(Modifier.fillMaxWidth().height(180.dp).background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent))))
        Box(
            Modifier.fillMaxWidth().height(260.dp).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000))))
        )

        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            // --- Vignette locale déplaçable ---
            if (live && state.cameraOn) DraggablePip { mod -> localVideo(mod, true) }

            // --- Barre du haut ---
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(Icons.Rounded.Close, stringResource(R.string.video_quit), onExit)
                Spacer(Modifier.width(12.dp))
                Text(
                    "winek",
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    style = MaterialTheme.typography.titleLarge.copy(brush = Brush.linearGradient(MatchoGradients.Match)),
                )
                if (live) key(state.room) { QualityBadge(state.quality) }
            }

            MessageBanner(
                error = null,
                info = state.notice ?: state.cameraHint.takeIf { live && state.cameraOn },
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 84.dp, start = 24.dp, end = 24.dp),
            )

            // --- Contrôles latéraux (en bas à droite, sous la vignette, au-dessus de l'indice de swipe) ---
            if (!live && !state.direct && !state.cameraOn && state.phase != VideoPhase.Protected && state.phase != VideoPhase.Failed) {
                Box(Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                    GlassIconButton(Icons.Rounded.VideocamOff, stringResource(R.string.video_camera_back_on), onToggleCamera)
                }
            }
            if (live || state.direct && inEncounter) Column(
                Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedVisibility(inEncounter && !state.direct, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        // Déjà amis : un nouveau like n'a pas de sens (le match a déjà eu lieu).
                        if (state.peer?.friend == true) {
                            GlassIconButton(Icons.Rounded.Favorite, stringResource(R.string.video_already_friends), {}, active = false)
                        } else {
                            LikeButton(liked = state.liked, onLike = onLike)
                        }
                        GlassIconButton(Icons.Rounded.Shield, stringResource(R.string.video_shield), { state.room?.let(onShield) })
                    }
                }
                if (state.direct) GlassIconButton(
                    Icons.AutoMirrored.Rounded.VolumeUp,
                    stringResource(if (state.speakerOn) R.string.call_speaker_on else R.string.call_speaker_off),
                    onToggleSpeaker, active = state.speakerOn,
                )
                if (state.cameraOn) GlassIconButton(Icons.Rounded.Cameraswitch, stringResource(R.string.video_switch_camera), onSwitchCamera)
                GlassIconButton(
                    if (state.micOn) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                    stringResource(if (state.micOn) R.string.video_mic_off else R.string.video_mic_on),
                    onToggleMic, active = state.micOn,
                )
                GlassIconButton(
                    if (state.cameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                    stringResource(if (state.cameraOn) R.string.video_camera_off else R.string.video_camera_on),
                    onToggleCamera, active = state.cameraOn,
                )
            }

            // --- Bas : fiche du partenaire + indice de swipe ---
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AnimatedContent(
                    targetState = state.peer.takeIf { live },
                    transitionSpec = {
                        (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { it / 2 } + fadeOut())
                    },
                    contentKey = { it?.id },
                    label = "peer",
                ) { peer ->
                    // Marge à droite : ne pas passer sous la colonne de contrôles.
                if (peer != null) Box(Modifier.padding(end = 84.dp)) { PeerCard(peer) } else Spacer(Modifier.height(1.dp))
                }
                if (inEncounter && !state.direct) SwipeHint(onSkip)
                if (state.direct) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        HangUpButton(onHangUp)
                    }
                }
            }

            if (state.phase == VideoPhase.Protected) {
                GlassCard(Modifier.align(Alignment.Center).padding(24.dp)) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.Shield, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
                        Text(state.safetyMessage.orEmpty(), textAlign = TextAlign.Center)
                        if (state.actionPending) {
                            LoadingIndicator()
                        } else {
                            if (state.memberId != null) {
                                if (!state.reportSent) {
                                    GradientButton(stringResource(R.string.action_report), { reporting = true }, Modifier.fillMaxWidth())
                                }
                                TextButton(onClick = onBlock) {
                                    Text(stringResource(if (state.reportSent) R.string.action_block else R.string.video_block_only))
                                }
                            }
                            TextButton(onClick = onRetry) { Text(stringResource(R.string.video_next_encounter)) }
                        }
                    }
                }
            }

            if (state.phase == VideoPhase.Failed) {
                FailedCard(state.error ?: stringResource(R.string.video_unknown_error), onRetry, onExit, Modifier.align(Alignment.Center))
            }
        }

        // --- Célébration de match ---
        AnimatedVisibility(
            visible = state.celebration != null,
            enter = fadeIn() + scaleIn(initialScale = 1.15f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
        ) {
            val last = remember { mutableStateOf<MemberCard?>(null) }
            state.celebration?.let { last.value = it }
            last.value?.let { MatchCelebration(it, onContinue = onDismissCelebration) }
        }
    }

    if (reporting) {
        ReportDialog(
            onDismiss = { reporting = false },
            onBlock = onBlock,
            onConfirm = onReport,
        )
    }
}

// --- Gestes ---------------------------------------------------------------------------------------

/** Glisser horizontalement la vidéo pour passer : la carte s'envole avec une légère rotation. */
@Composable
private fun SwipeToSkip(enabled: Boolean, onSkip: () -> Unit, content: @Composable () -> Unit) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = with(LocalDensity.current) { maxWidth.toPx() }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = offset.value
                    rotationZ = offset.value / width * 10f
                    alpha = 1f - (abs(offset.value) / width).coerceIn(0f, 0.6f)
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (abs(offset.value) > width * 0.28f) {
                                    haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                    offset.animateTo(if (offset.value > 0) width * 1.2f else -width * 1.2f, tween(220))
                                    onSkip()
                                    offset.snapTo(0f)
                                } else {
                                    offset.animateTo(0f, spring)
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f, spring) } },
                        onHorizontalDrag = { change, delta ->
                            change.consume()
                            scope.launch { offset.snapTo(offset.value + delta) }
                        },
                    )
                },
        ) { content() }
    }
}

/** Ma vignette, déplaçable du doigt, au-dessus de la vidéo du partenaire. */
@Composable
private fun DraggablePip(content: @Composable (Modifier) -> Unit) {
    var dx by remember { mutableFloatStateOf(0f) }
    var dy by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize().padding(top = 80.dp, end = 16.dp), contentAlignment = Alignment.TopEnd) {
        Box(
            Modifier
                .offset { IntOffset(dx.roundToInt(), dy.roundToInt()) }
                .size(width = 112.dp, height = 168.dp)
                .clip(MaterialTheme.shapes.large)
                .border(2.dp, MatchoGradients.brand(), MaterialTheme.shapes.large)
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        dx += drag.x
                        dy += drag.y
                    }
                },
        ) { content(Modifier.fillMaxSize()) }
    }
}

// --- États --------------------------------------------------------------------------------------

/** Voile pendant la négociation WebRTC, avec la fiche déjà connue du partenaire. */
/** Appel sans vidéo de l'ami : avatar entouré d'ondes, nom et durée de l'appel. */
@Composable
private fun VoiceStage(peer: MemberCard?, room: String?, voice: Boolean) {
    var seconds by remember(room) { mutableIntStateOf(0) }
    LaunchedEffect(room) {
        while (true) {
            delay(1.seconds)
            seconds++
        }
    }
    val transition = rememberInfiniteTransition(label = "voice")
    val wave = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2_200, easing = LinearEasing)), label = "wave")
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF2A1433), Color(0xFF1C0F24)))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    repeat(3) { i ->
                        val p = (wave.value + i / 3f) % 1f
                        drawCircle(
                            brush = Brush.sweepGradient(MatchoGradients.Match),
                            radius = size.minDimension / 2f * (0.55f + 0.45f * p),
                            alpha = (1f - p) * 0.5f,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()),
                        )
                    }
                }
                Avatar(peer?.username ?: "?", size = 120.dp)
            }
            Text(peer?.username ?: "…", color = Color.White, style = MaterialTheme.typography.headlineMedium)
            val label = stringResource(if (voice) R.string.call_voice else R.string.call_peer_camera_off)
            Text(
                "$label · ${"%d:%02d".format(seconds / 60, seconds % 60)}",
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectingVeil(peer: MemberCard?) {
    Box(Modifier.fillMaxSize().background(Color(0xCC1C0F24)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (peer != null) Avatar(peer.username, size = 96.dp)
            LoadingIndicator(color = Color.White, modifier = Modifier.size(56.dp))
            Text(stringResource(R.string.video_connecting), color = Color.White, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun PeerCard(peer: MemberCard) {
    Row(
        Modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .background(Color.Black.copy(alpha = 0.35f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(peer.username, size = 44.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            val details = listOfNotNull(peer.age?.toString(), peer.country?.let(::flag)).joinToString("  ")
            Text(
                "${peer.username}  $details",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
            peer.bio?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f), maxLines = 2)
            }
        }
    }
}

@Composable
private fun SwipeHint(onSkip: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "hint")
    val shift = transition.animateFloat(-6f, 6f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "shift")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .clickable(onClick = onSkip, role = Role.Button)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, tint = Color.White,
            modifier = Modifier.graphicsLayer { translationX = -shift.value.dp.toPx() })
        Text(stringResource(R.string.video_swipe_skip), color = Color.White, style = MaterialTheme.typography.labelLarge)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.White,
            modifier = Modifier.graphicsLayer { translationX = shift.value.dp.toPx() })
    }
}

@Composable
private fun FailedCard(message: String, onRetry: () -> Unit, onExit: () -> Unit, modifier: Modifier = Modifier) {
    GlassCard(modifier.padding(24.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(Icons.Rounded.WifiOff, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
            Text(message, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            GradientButton(stringResource(R.string.action_retry), onRetry, Modifier.fillMaxWidth())
            TextButton(onClick = onExit) { Text(stringResource(R.string.video_back_home)) }
        }
    }
}

// --- Boutons ------------------------------------------------------------------------------------

@Composable
private fun GlassIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    active: Boolean = true,
) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (active) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.9f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            .clickable(onClick = onClick, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = if (active) Color.White else Color.Black)
    }
}

/** Cœur : rebond à ressort + gerbe de petits cœurs au moment du like. */
/** Bouton rouge pour raccrocher un appel entre amis. */
@Composable
private fun HangUpButton(onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(Color(0xFFE53950))
            .clickable(role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.CallEnd, stringResource(R.string.video_hang_up), tint = Color.White, modifier = Modifier.size(34.dp))
    }
}

@Composable
private fun LikeButton(liked: Boolean, onLike: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        if (liked) 1.18f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "likeScale",
    )
    val burst = remember { Animatable(1f) }
    LaunchedEffect(liked) {
        if (liked) {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(900))
        }
    }
    val seeds = remember { List(10) { Random.nextFloat() to Random.nextFloat() } }
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(64.dp)) {
            val p = burst.value
            if (p < 1f) {
                seeds.forEachIndexed { i, (a, b) ->
                    val angle = (i / seeds.size.toFloat()) * 2 * Math.PI + a
                    val distance = size.minDimension * (0.4f + 1.4f * p) * (0.7f + 0.3f * b)
                    drawCircle(
                        color = MatchoRaspberryDeep.copy(alpha = 1f - p),
                        radius = 5.dp.toPx() * (1f - p * 0.5f),
                        center = center + Offset(
                            (kotlin.math.cos(angle) * distance).toFloat(),
                            (kotlin.math.sin(angle) * distance).toFloat(),
                        ),
                    )
                }
            }
        }
        Box(
            Modifier
                .size(64.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(CircleShape)
                .background(if (liked) MatchoGradients.brand() else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.16f))))
                .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                .clickable(enabled = !liked, role = Role.Button) {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onLike()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = stringResource(if (liked) R.string.video_liked else R.string.video_like),
                tint = Color.White,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

// --- Permissions --------------------------------------------------------------------------------

@Composable
private fun PermissionGate(
    permanentlyDenied: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    onExit: () -> Unit,
) {
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center) {
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(72.dp).clip(CircleShape).background(MatchoGradients.brand()), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Videocam, null, tint = Color.White, modifier = Modifier.size(36.dp))
                }
                Text(stringResource(R.string.video_permission_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(if (permanentlyDenied) R.string.video_permission_denied else R.string.video_permission_body),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                GradientButton(
                    stringResource(if (permanentlyDenied) R.string.video_open_settings else R.string.video_allow),
                    if (permanentlyDenied) onOpenSettings else onRequest,
                    Modifier.fillMaxWidth(),
                )
                TextButton(onClick = onExit) { Text(stringResource(R.string.video_later)) }
            }
        }
    }
}

// --- Previews -----------------------------------------------------------------------------------

@Composable
private fun FakeVideo(colors: List<Color>, modifier: Modifier) {
    Box(modifier.background(Brush.linearGradient(colors)))
}

private val previewPeer = MemberCard(id = 2, username = "lina", age = 24, country = "FR", bio = "Café, voyages et mauvaise musique 🎶")

@Preview(showSystemUi = true)
@Composable
private fun InCallPreview() {
    MyMatchappTheme(darkTheme = true) {
        VideoContent(
            state = VideoUiState(phase = VideoPhase.InCall, room = "r", peer = previewPeer),
            localVideo = { m, _ -> FakeVideo(listOf(Color(0xFF334455), Color(0xFF112233)), m) },
            remoteVideo = { m -> FakeVideo(listOf(Color(0xFF5B3A6E), Color(0xFFB0605A)), m) },
            onSkip = {}, onLike = {}, onReport = {}, onToggleMic = {}, onToggleCamera = {}, onSwitchCamera = {},
            onRetry = {}, onClearNotice = {}, onDismissCelebration = {}, onExit = {},
        )
    }
}

@Preview(showSystemUi = true)
@Composable
private fun SearchingPreview() {
    MyMatchappTheme(darkTheme = true) {
        VideoContent(
            state = VideoUiState(phase = VideoPhase.Searching),
            localVideo = { m, _ -> FakeVideo(listOf(Color(0xFF334455), Color(0xFF112233)), m) },
            remoteVideo = { m -> FakeVideo(listOf(Color.Black, Color.Black), m) },
            onSkip = {}, onLike = {}, onReport = {}, onToggleMic = {}, onToggleCamera = {}, onSwitchCamera = {},
            onRetry = {}, onClearNotice = {}, onDismissCelebration = {}, onExit = {},
        )
    }
}
