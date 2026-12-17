package com.example.mymatchapp.ui.video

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
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.mymatchapp.ui.theme.MatchoPink
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

private val PERMISSIONS = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

/**
 * Écran de rencontre vidéo. Le ViewModel (caméra, WebRTC, socket) vit exactement le temps de l'écran :
 * il est libéré dès qu'on revient à l'accueil. Passer l'app en arrière-plan termine la session.
 */
@Composable
fun VideoScreen(onExit: () -> Unit, directRoom: String? = null, directPeer: MemberCard? = null) {
    val context = LocalContext.current
    val activity = LocalActivity.current

    // Portrait pendant l'appel (comme les apps de rencontre vidéo), restauré en sortie.
    DisposableEffect(activity) {
        val previous = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose { if (previous != null) activity.requestedOrientation = previous }
    }

    var granted by remember {
        mutableStateOf(PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED })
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
                    PERMISSIONS.none { androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, it) },
                onRequest = { launcher.launch(PERMISSIONS) },
                onOpenSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    )
                },
                onExit = onExit,
            )
        }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            granted = PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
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
        factory = VideoViewModel.factory(directRoom, directPeer),
        extras = extras,
    )

    LaunchedEffect(Unit) { vm.start() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        vm.leave()
        onExit()
    }

    val state by vm.state.collectAsStateWithLifecycle()
    val local by vm.localVideo.collectAsStateWithLifecycle()
    val remote by vm.remoteVideo.collectAsStateWithLifecycle()
    // Appel entre amis raccroché (par moi ou par l'autre) : retour.
    LaunchedEffect(state.ended) { if (state.ended) onExit() }

    VideoContent(
        state = state,
        localVideo = { mod, overlay ->
            VideoRenderer(local, vm.eglContext, mod, mirror = state.frontCamera, overlay = overlay)
        },
        remoteVideo = { mod -> VideoRenderer(remote, vm.eglContext, mod) },
        onSkip = vm::skip,
        onLike = vm::like,
        onReport = vm::report,
        onToggleMic = vm::toggleMic,
        onToggleCamera = vm::toggleCamera,
        onSwitchCamera = vm::switchCamera,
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
    onReport: (String) -> Unit,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onRetry: () -> Unit,
    onClearNotice: () -> Unit,
    onDismissCelebration: () -> Unit,
    onExit: () -> Unit,
    onHangUp: () -> Unit = {},
) {
    var reporting by remember { mutableStateOf(false) }
    val inEncounter = state.room != null

    LaunchedEffect(state.notice) {
        if (state.notice != null) {
            delay(3.5.seconds)
            onClearNotice()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // --- Couche vidéo principale ---
        if (inEncounter) {
            SwipeToSkip(enabled = !state.direct && (state.phase == VideoPhase.InCall || state.phase == VideoPhase.Matched), onSkip = onSkip) {
                Box(Modifier.fillMaxSize()) {
                    remoteVideo(Modifier.fillMaxSize())
                    AnimatedVisibility(state.phase == VideoPhase.Matched, enter = fadeIn(), exit = fadeOut()) {
                        ConnectingVeil(state.peer)
                    }
                }
            }
        } else {
            // En recherche : ma caméra en plein écran, voilée, avec un radar.
            localVideo(Modifier.fillMaxSize(), false)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xAA0B0812), Color(0xDD0B0812)))))
            if (state.direct && state.phase != VideoPhase.Failed) {
                ConnectingVeil(state.peer)
            } else if (state.phase == VideoPhase.Searching || state.phase == VideoPhase.Connecting) {
                SearchingRadar(connecting = state.phase == VideoPhase.Connecting)
            }
        }

        // Dégradés haut/bas pour la lisibilité des contrôles sur la vidéo.
        Box(Modifier.fillMaxWidth().height(180.dp).background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent))))
        Box(
            Modifier.fillMaxWidth().height(260.dp).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000))))
        )

        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            // --- Vignette locale déplaçable ---
            if (inEncounter) DraggablePip { mod -> localVideo(mod, true) }

            // --- Barre du haut ---
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(Icons.Rounded.Close, "Quitter", onExit)
                Spacer(Modifier.width(12.dp))
                Text("matcho", style = MaterialTheme.typography.titleLarge.copy(brush = MatchoGradients.brand()))
            }

            MessageBanner(
                error = null,
                info = state.notice,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 84.dp, start = 24.dp, end = 24.dp),
            )

            // --- Contrôles latéraux (en bas à droite, sous la vignette, au-dessus de l'indice de swipe) ---
            Column(
                Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedVisibility(inEncounter && !state.direct, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        // Déjà amis : un nouveau like n'a pas de sens (le match a déjà eu lieu).
                        if (state.peer?.friend == true) {
                            GlassIconButton(Icons.Rounded.Favorite, "Déjà amis", {}, active = false)
                        } else {
                            LikeButton(liked = state.liked, onLike = onLike)
                        }
                        GlassIconButton(Icons.Rounded.Flag, "Signaler", { reporting = true })
                    }
                }
                GlassIconButton(Icons.Rounded.Cameraswitch, "Changer de caméra", onSwitchCamera)
                GlassIconButton(
                    if (state.micOn) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                    if (state.micOn) "Couper le micro" else "Activer le micro",
                    onToggleMic, active = state.micOn,
                )
                GlassIconButton(
                    if (state.cameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                    if (state.cameraOn) "Couper la caméra" else "Activer la caméra",
                    onToggleCamera, active = state.cameraOn,
                )
            }

            // --- Bas : fiche du partenaire + indice de swipe ---
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AnimatedContent(
                    targetState = state.peer,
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

            if (state.phase == VideoPhase.Failed) {
                FailedCard(state.error ?: "Erreur inconnue.", onRetry, onExit, Modifier.align(Alignment.Center))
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
            last.value?.let { MatchCelebration(it, onDismissCelebration) }
        }
    }

    if (reporting) {
        ReportDialog(
            onDismiss = { reporting = false },
            onConfirm = { reason ->
                reporting = false
                onReport(reason)
            },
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

/** Radar : ondes concentriques autour de la pastille Matcho pendant la recherche. */
@Composable
private fun SearchingRadar(connecting: Boolean) {
    val transition = rememberInfiniteTransition(label = "radar")
    val wave = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2_000, easing = LinearEasing)), label = "wave")
    val dots = transition.animateFloat(0f, 3.99f, infiniteRepeatable(tween(1_600, easing = LinearEasing)), label = "dots")
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(320.dp)) {
            repeat(4) { i ->
                val p = (wave.value + i / 4f) % 1f
                drawCircle(
                    brush = Brush.radialGradient(listOf(MatchoPink.copy(alpha = 0f), MatchoPink.copy(alpha = (1f - p) * 0.35f))),
                    radius = size.minDimension / 2f * p,
                )
                drawCircle(
                    color = MatchoPink.copy(alpha = (1f - p) * 0.6f),
                    radius = size.minDimension / 2f * p,
                    style = Stroke(2.dp.toPx()),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(84.dp).clip(CircleShape).background(MatchoGradients.brand()),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Videocam, null, tint = Color.White, modifier = Modifier.size(40.dp)) }
        }
        Text(
            (if (connecting) "Connexion" else "On te trouve quelqu'un") + ".".repeat(dots.value.toInt()),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.align(Alignment.Center).padding(top = 260.dp),
        )
    }
}

/** Voile pendant la négociation WebRTC, avec la fiche déjà connue du partenaire. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectingVeil(peer: MemberCard?) {
    Box(Modifier.fillMaxSize().background(Color(0xCC0B0812)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (peer != null) Avatar(peer.username, size = 96.dp)
            LoadingIndicator(color = MatchoPink, modifier = Modifier.size(56.dp))
            Text("Connexion en cours…", color = Color.White, style = MaterialTheme.typography.titleMedium)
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
        Text("Glisse pour passer", color = Color.White, style = MaterialTheme.typography.labelLarge)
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
            GradientButton("Réessayer", onRetry, Modifier.fillMaxWidth())
            TextButton(onClick = onExit) { Text("Retour à l'accueil") }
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
        Icon(Icons.Rounded.CallEnd, "Raccrocher", tint = Color.White, modifier = Modifier.size(34.dp))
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
                        color = MatchoPink.copy(alpha = 1f - p),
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
                contentDescription = if (liked) "Tu as aimé cette personne" else "J'aime",
                tint = Color.White,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

// --- Dialogues ----------------------------------------------------------------------------------

private val REPORT_REASONS = listOf(
    "Nudité ou contenu sexuel",
    "Harcèlement ou insultes",
    "Personne mineure",
    "Spam ou arnaque",
    "Violence",
    "Autre",
)

@Composable
private fun ReportDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var choice by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Flag, null) },
        title = { Text("Signaler cette personne") },
        text = {
            Column {
                Text("La rencontre s'arrête et vous ne serez plus mis en relation.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                REPORT_REASONS.forEach { reason ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .selectable(selected = choice == reason, onClick = { choice = reason }, role = Role.RadioButton)
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = choice == reason, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(reason)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { choice?.let(onConfirm) }, enabled = choice != null) { Text("Signaler") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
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
                Text("Caméra et micro", style = MaterialTheme.typography.headlineSmall)
                Text(
                    if (permanentlyDenied) "L'accès a été refusé. Active la caméra et le micro dans les réglages de l'application."
                    else "Matcho a besoin de ta caméra et de ton micro pour les rencontres vidéo. Rien n'est enregistré.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                GradientButton(
                    if (permanentlyDenied) "Ouvrir les réglages" else "Autoriser",
                    if (permanentlyDenied) onOpenSettings else onRequest,
                    Modifier.fillMaxWidth(),
                )
                TextButton(onClick = onExit) { Text("Plus tard") }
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
