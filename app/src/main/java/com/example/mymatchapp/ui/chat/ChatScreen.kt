@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.example.mymatchapp.ui.chat

import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.rounded.Call
import com.example.mymatchapp.ui.theme.incomingBubbleBorder
import com.example.mymatchapp.ui.theme.incomingBubble
import com.example.mymatchapp.ui.theme.success
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onLongClick
import com.example.mymatchapp.data.social.effectiveReactions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.repeatOnLifecycle
import com.example.mymatchapp.ui.astral.canPlay
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PhotoCamera
import com.example.mymatchapp.ui.components.AnimatedGif
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Check
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.media.VoiceRecorder
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.data.social.TextPolicy
import com.example.mymatchapp.data.social.parseInstant
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.ProfileAvatar
import com.example.mymatchapp.ui.components.MessageBanner
import com.example.mymatchapp.ui.components.ReportDialog
import com.example.mymatchapp.ui.components.PrivateImage
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.seconds
import androidx.compose.ui.res.pluralStringResource

/** Écran de conversation privée avec un ami. */
@Composable
fun ChatScreen(
    peerId: Long,
    isFriend: Boolean,
    onBack: () -> Unit,
    onVideoCall: (Long) -> Unit,
    onVoiceCall: (Long) -> Unit = {},
    onBlock: (Long) -> Unit,
    onReport: suspend (Long, String) -> Unit,
    onRemoveFriend: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** Message à retrouver (pages précédentes comprises) puis mettre en évidence. */
    focusMessage: Long? = null,
    onSelfie: (() -> Unit)? = null,
) {
    // ViewModelStore propre à l'écran : la conversation est libérée à la sortie. Sinon elle restait
    // vivante en arrière-plan et marquait « Vu » des messages jamais affichés.
    // Discussion protégée : capture et enregistrement d'écran donnent une image noire.
    com.example.mymatchapp.ui.components.SecureWindow()
    val context = LocalContext.current
    val store = remember(peerId) { ViewModelStore() }
    DisposableEffect(store) { onDispose { store.clear() } }
    val owner = remember(store) { object : ViewModelStoreOwner { override val viewModelStore = store } }
    val extras = remember {
        MutableCreationExtras().apply {
            set(ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY, context.applicationContext as android.app.Application)
        }
    }
    val vm: ChatViewModel = viewModel(viewModelStoreOwner = owner, factory = ChatViewModel.factory(peerId), extras = extras)
    // Lecture uniquement quand l'écran est réellement visible (app au premier plan).
    LifecycleResumeEffect(vm) {
        vm.setVisible(true)
        onPauseOrDispose {
            vm.setVisible(false)
            // Photo à vue unique : jamais laissée ouverte derrière l'aperçu des applications récentes.
            vm.closeOnce()
        }
    }
    val onceView by vm.once.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val astral = com.example.mymatchapp.ui.astral.LocalSky.current
    val level by vm.recorder.level.collectAsStateWithLifecycle()
    val elapsed by vm.recorder.elapsedMs.collectAsStateWithLifecycle()

    // Recherche faite une seule fois (conservée après rotation), puis mise en évidence temporaire.
    var pendingFocus by rememberSaveable(peerId, focusMessage) { mutableStateOf(focusMessage) }
    var focused by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(vm, pendingFocus) {
        val id = pendingFocus ?: return@LaunchedEffect
        if (vm.locate(id)) focused = id
        pendingFocus = null
    }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.sendPhoto(uri)
    }
    // Appareil photo : l'appli photo du téléphone écrit dans un fichier du cache privé, supprimé après compression.
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = shot?.let { java.io.File(it) }
        shot = null
        if (file == null) return@rememberLauncherForActivityResult
        if (ok && file.length() > 0) vm.sendCameraPhoto(file, cameraUri(context, file)) else file.delete()
    }
    val noCameraApp = stringResource(R.string.chat_no_camera_app)
    val allowCamera = stringResource(R.string.chat_allow_camera)
    val micAllowed = stringResource(R.string.chat_mic_allowed)
    fun launchCamera() {
        val file = cameraFile(context)
        shot = file.path
        try {
            takePhoto.launch(cameraUri(context, file))
        } catch (_: android.content.ActivityNotFoundException) {
            shot = null
            file.delete()
            android.widget.Toast.makeText(context, noCameraApp, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) launchCamera()
        else android.widget.Toast.makeText(context, allowCamera, android.widget.Toast.LENGTH_SHORT).show()
    }
    val pickOnce = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.sendOncePhoto(uri)
    }
    val activity = androidx.activity.compose.LocalActivity.current
    var failedSend by remember { mutableStateOf<ChatItem?>(null) }
    val mic = Manifest.permission.RECORD_AUDIO
    var micDialog by remember { mutableStateOf<String?>(null) }
    fun explain() = activity?.shouldShowRequestPermissionRationale(mic) == true
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        // Le doigt a quitté le bouton pendant l’autorisation. Ne jamais démarrer en différé.
        if (ok) android.widget.Toast.makeText(context, micAllowed, android.widget.Toast.LENGTH_SHORT).show()
        else micDialog = if (explain()) "why" else "settings"
    }
    micDialog?.let { mode ->
        AlertDialog(onDismissRequest = { micDialog = null },
            title = { Text(stringResource(R.string.chat_mic_title)) },
            text = { Text(stringResource(R.string.chat_mic_body)) },
            dismissButton = { TextButton(onClick = { micDialog = null }) { Text(stringResource(R.string.action_cancel)) } },
            confirmButton = { TextButton(onClick = {
                micDialog = null
                if (mode == "why") micPermission.launch(mic)
                else context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:${context.packageName}")))
            }) { Text(stringResource(if (mode == "why") R.string.action_continue else R.string.action_settings)) } })
    }
    LaunchedEffect(isFriend, state.canWrite, onSelfie != null) {
        if (!isFriend || !state.canWrite || onSelfie != null) vm.cancelRecording()
    }

    failedSend?.let { failed ->
        AlertDialog(onDismissRequest = { failedSend = null },
            title = { Text(stringResource(R.string.chat_not_sent_title)) },
            text = { Text(stringResource(R.string.chat_not_sent_body)) },
            confirmButton = { TextButton(onClick = { failedSend = null; vm.retry(failed) }) { Text(stringResource(R.string.action_retry)) } },
            dismissButton = { TextButton(onClick = { failedSend = null; vm.discard(failed) }) { Text(stringResource(R.string.action_remove)) } })
    }
    BackHandler(onBack = onBack)

    val companion = com.example.mymatchapp.ui.astral.LocalSky.current
    val duo = isFriend && companion?.canPlay == true && companion.sky?.state?.shareWithFriends == true
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var sharedPet by remember(vm, duo) { mutableStateOf<Int?>(null) }
    LaunchedEffect(vm, duo, lifecycle) {
        if (duo) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            try {
                while (true) {
                    sharedPet = vm.sharedPet()
                    delay(30_000)
                }
            } finally { sharedPet = null }
        }
    }
    ChatContent(
        state = state.copy(canWrite = isFriend && state.canWrite, peer = state.peer?.copy(pet = sharedPet)),
        petSignals = vm.petSignals,
        sendGesture = vm::sendGesture,
        myId = vm.myId,
        onSelfie = onSelfie,
        recordingLevel = level,
        recordingMs = elapsed,
        onBack = onBack,
        onSend = vm::sendText,
        onTyping = vm::typed,
        onPickPhoto = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onTakePhoto = {
            // CAMERA est déclarée (selfie) : Android exige alors l'autorisation même pour l'appli photo.
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) launchCamera()
            else cameraPermission.launch(Manifest.permission.CAMERA)
        },
        onReceiveMedia = vm::sendGif,
        onPickOncePhoto = { pickOnce.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onOpenOnce = vm::openOnce,
        onStartRecording = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                vm.startRecording()
            } else {
                if (explain()) micDialog = "why" else micPermission.launch(mic)
            }
        },
        onFinishRecording = vm::finishRecording,
        onPauseVoice = vm::pauseRecording,
        onReply = vm::selectReply,
        onLocateReply = { pendingFocus = it },
        onSpeed = vm::cycleSpeed,
        onSeekVoice = vm::seekVoice,
        onCancelRecording = vm::cancelRecording,
        onSendGift = vm::sendGift,
        onDismissGift = vm::dismissGift,
        onNextReceivedGift = vm::nextCelebration,
        onComplimentSent = vm::refreshCompliments,
        conversationPeer = vm.peerId,
        onRetry = { failedSend = it },
        onReact = { message, code ->
            val removing = vm.myReaction(message.message) == code
            vm.react(message, code)
            if (removing) astral?.react("")
            else if (message.message.canReact && message.message.id > 0) astral?.react(code)
        },
        serverTime = vm::serverTimeMillis,
        onChange = vm::changeMessage,
        onTogglePlayback = vm::togglePlayback,
        onLoadOlder = vm::loadOlder,
        onClearError = vm::clearError,
        onVideoCall = { onVideoCall(peerId) },
        onVoiceCall = { onVoiceCall(peerId) },
        onBlock = { onBlock(peerId); onBack() },
        onReport = { reason -> onReport(peerId, reason) },
        onRemoveFriend = { onRemoveFriend(peerId); onBack() },
        focusedId = focused,
        onFocusDone = { focused = null },
        onLoadNewer = vm::loadNewer,
        onJumpToLatest = vm::jumpToLatest,
        modifier = modifier,
    )
    onceView?.let { view -> key(view.messageId) { OnceViewer(view, onClose = vm::closeOnce) } }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChatContent(
    state: ChatUiState,
    myId: Long,
    recordingLevel: Float,
    recordingMs: Long,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onPickPhoto: () -> Unit,
    /** Image ou GIF inséré depuis le clavier (Gboard…). */
    onReceiveMedia: (android.net.Uri) -> Unit,
    onStartRecording: () -> Unit,
    onFinishRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onSendGift: (com.example.mymatchapp.data.social.GiftOffer) -> Unit,
    onDismissGift: () -> Unit,
    onNextReceivedGift: () -> Unit,
    onRetry: (ChatItem) -> Unit,
    onReact: (ChatItem, String) -> Unit,
    onChange: suspend (Long, MessageChange) -> Unit,
    onTogglePlayback: (ChatItem) -> Unit,
    onLoadOlder: () -> Unit,
    onClearError: () -> Unit,
    onVideoCall: () -> Unit,
    onBlock: () -> Unit,
    onReport: suspend (String) -> Unit,
    onRemoveFriend: () -> Unit,
    modifier: Modifier = Modifier,
    onVoiceCall: () -> Unit = {},
    onComplimentSent: () -> Unit = {},
    conversationPeer: Long? = state.peer?.id,
    petSignals: kotlinx.coroutines.flow.Flow<Pair<Long,String>> = kotlinx.coroutines.flow.emptyFlow(),
    sendGesture: (suspend (String) -> Unit)? = null,
    /** Message ciblé : sa bulle s'assombrit brièvement deux fois (comme Messenger). */
    focusedId: Long? = null,
    onSelfie: (() -> Unit)? = null,
    serverTime: () -> Long? = { null },
    onFocusDone: () -> Unit = {},
    onLoadNewer: () -> Unit = {},
    /** Recharge les derniers messages quand la fenêtre mémoire est remontée dans l'historique. */
    onJumpToLatest: suspend () -> Unit = {},
    onPickOncePhoto: () -> Unit = {},
    /** Ouvre une photo à vue unique reçue (une seule fois). */
    onOpenOnce: (ChatItem) -> Unit = {},
    onPauseVoice: () -> Unit = {},
    onReply: (Long?) -> Unit = {},
    onLocateReply: (Long) -> Unit = {},
    onSpeed: () -> Unit = {},
    onSeekVoice: (Float) -> Unit = {},
    /** Photo prise directement avec l'appareil photo. */
    onTakePhoto: () -> Unit = {},
    /** Frappe dans le champ : seul l'événement est signalé, jamais le texte. */
    onTyping: () -> Unit = {},
) {
    val input = rememberTextFieldState()
    val typing by rememberUpdatedState(onTyping)
    LaunchedEffect(input) {
        var previous = input.text.length
        snapshotFlow { input.text.length }.collect { length ->
            if (length > 0 && length != previous) typing()
            previous = length
        }
    }
    // La mascotte griffonne pendant la saisie : seule la longueur est observée, jamais le texte.
    val sky = com.example.mymatchapp.ui.astral.LocalSky.current
    LaunchedEffect(input, sky) {
        var first = true
        if (sky != null) snapshotFlow { input.text.length }.collect { if (it > 0 && !first) sky.typed(); first = false }
    }
    var rejected by remember { mutableStateOf<String?>(null) }
    val warning = rejected?.takeIf { it == input.text.toString() }?.let(::textWarning)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Fenêtre remontée : les envois en attente appartiennent au bas du fil, pas à cet endroit.
    val shown = remember(state.items, state.hasNewer) {
        if (state.hasNewer) state.items.filter { it.message.id > 0 } else state.items
    }
    val byId = remember(state.items) { state.items.associate { it.message.id to it.message } }
    var giftSheet by rememberSaveable { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<ChatItem?>(null) }
    var selected by remember { mutableStateOf<Pair<Long, MessageChange>?>(null) }
    selected?.let { (id, change) ->
        val message = state.items.firstOrNull { it.message.id == id }?.message
        if (message == null || (message.kind == DirectMessage.WITHDRAWN && change != MessageChange.ForMe)) {
            LaunchedEffect(id) { selected = null }
        } else {
            MessageChangeDialog(message, change, onDismiss = { selected = null }) { action ->
                onChange(id, action)
                selected = null
            }
        }
    }
    LaunchedEffect(state.items) {
        val id = viewer?.message?.id ?: return@LaunchedEffect
        if (id > 0 && state.items.none { it.message.id == id && it.message.kind != DirectMessage.WITHDRAWN }) viewer = null
    }
    val peerName = state.peer?.username ?: "…"

    // Nouveau message en bas : on y reste collé si on y était déjà.
    val newest = shown.firstOrNull()?.message?.id
    val currentFocus by rememberUpdatedState(focusedId)
    val atLiveEdge by rememberUpdatedState(!state.hasNewer)
    LaunchedEffect(newest) {
        if (atLiveEdge && currentFocus == null && listState.firstVisibleItemIndex <= 2) listState.animateScrollToItem(0)
    }
    // Message ciblé : défilement jusqu'à lui (au tiers bas de l'écran), mise en évidence, puis retour normal.
    val items by rememberUpdatedState(shown)
    val haptic = LocalHapticFeedback.current
    val flash = remember { Animatable(0f) }
    LaunchedEffect(focusedId) {
        val id = focusedId ?: return@LaunchedEffect
        val index = items.indexOfFirst { it.message.id == id }
        if (index >= 0) {
            listState.scrollToItem(index)
            listState.animateScrollToItem(index, scrollOffset = -listState.layoutInfo.viewportSize.height / 3)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            repeat(2) {
                flash.animateTo(1f, tween(160))
                flash.animateTo(0f, tween(520, delayMillis = 120))
            }
        }
        flash.snapTo(0f)
        onFocusDone()
    }
    // Pagination dans les deux sens. Valeurs lues à jour (l'ancienne version gardait la taille du premier affichage).
    val count by rememberUpdatedState(shown.size)
    val hasNewer by rememberUpdatedState(state.hasNewer)
    LaunchedEffect(listState) {
        snapshotFlow {
            val visible = listState.layoutInfo.visibleItemsInfo
            (visible.firstOrNull()?.index ?: 0) to (visible.lastOrNull()?.index ?: 0)
        }
            .distinctUntilChanged()
            .collect { (first, last) ->
                if (count > 0 && last >= count - 8) onLoadOlder()
                if (hasNewer && first <= 6) onLoadNewer()
            }
    }
    // Bouton « ↓ » : affiché dès qu'on s'éloigne du bas ou que la fenêtre n'y est plus.
    val showJump by remember { derivedStateOf { listState.firstVisibleItemIndex > 6 } }
    val jumpToBottom: () -> Unit = {
        scope.launch {
            if (hasNewer) onJumpToLatest()
            // Saut direct puis petite glissade : pas de défilement animé sur des centaines de bulles.
            if (listState.firstVisibleItemIndex > 12) listState.scrollToItem(12)
            listState.animateScrollToItem(0)
        }
    }
    LaunchedEffect(state.error) {
        if (state.error != null) {
            delay(4.seconds)
            onClearError()
        }
    }

    // Entaille du panneau calculée d'après les boutons de la barre du haut (tailles fixes, pas de mesure :
    // aucune image sans entaille au premier affichage).
    val buttons = if (state.canWrite && state.peer?.friend == true) 3 else 1
    val density = androidx.compose.ui.platform.LocalDensity.current
    val panelShape = remember(buttons, density) {
        with(density) {
            EncocheShape(
                notchWidth = (notchWidth(buttons) - PanelMargin).toPx(),
                notchDepth = NotchDepth.toPx(),
                radius = 30.dp.toPx(), inner = 16.dp.toPx(), bottomRadius = 30.dp.toPx(),
            )
        }
    }
    Box(modifier.fillMaxSize()) {
        ChatPanel(panelShape, Modifier.matchParentSize().padding(start = PanelMargin, end = PanelMargin, bottom = PanelMargin))
        Column(Modifier.fillMaxSize().padding(bottom = PanelMargin)) {
            ChatTopBar(state.peer, state.canWrite, onBack, onVideoCall, onBlock, onReport, onRemoveFriend, typing = state.peerTyping, onVoiceCall = onVoiceCall)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.loading -> LoadingIndicator(Modifier.align(Alignment.Center))
                    shown.isEmpty() -> EmptyChat(state.peer, Modifier.align(Alignment.Center))
                    else -> LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // Accusé de lecture : affiché sous mon dernier message envoyé uniquement.
                        if (state.loadingNewer) {
                            item(key = "newer") {
                                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                    LoadingIndicator(Modifier.size(32.dp))
                                }
                            }
                        }
                        val lastMineId = if (state.hasNewer) null
                            else shown.firstOrNull { it.message.sender == myId && it.message.id > 0 }?.message?.id
                        itemsIndexed(shown, key = { _, it -> it.message.id }) { index, item ->
                            val mine = item.message.sender == myId
                            // Liste inversée : index - 1 = message suivant (plus récent), index + 1 = précédent.
                            val newer = shown.getOrNull(index - 1)?.message
                            val older = shown.getOrNull(index + 1)?.message
                            val groupedWithNewer = newer != null && grouped(newer, item.message)
                            val groupedWithOlder = grouped(item.message, older)
                            val target = focusedId != null && item.message.id == focusedId
                            val fromNotification = stringResource(R.string.chat_notification_message)
                            Column(
                                Modifier
                                    .animateItem()
                                    .semantics { if (target) stateDescription = fromNotification },
                            ) {
                                DaySeparator(item.message, older)
                                MessageRow(
                                    item = item,
                                    mine = mine,
                                    peer = state.peer,
                                    groupedWithNewer = groupedWithNewer,
                                    groupedWithOlder = groupedWithOlder,
                                    showReceipt = item.message.id == lastMineId,
                                    playback = state.playback?.takeIf { it.messageId == item.message.id },
                                    onRetry = { onRetry(item) },
                                    myId = myId,
                                    serverTime = serverTime,
                                    pendingReaction = state.myPendingReactions[item.message.id],
                                    onReact = { onReact(item, it) },
                                    onChange = { selected = item.message.id to it },
                                    replyTarget = byId[item.message.replyTo],
                                    onReply = if (state.canWrite && onSelfie == null && !state.recording)
                                        ({ onReply(item.message.id) }) else null,
                                    onLocateReply = onLocateReply,
                                    onOpenPhoto = { if (item.message.kind == DirectMessage.ONCE) onOpenOnce(item) else viewer = item },
                                    onTogglePlayback = { onTogglePlayback(item) },
                                    onSpeed = onSpeed, onSeekVoice = onSeekVoice,
                                    // Lu seulement au dessin : l'animation ne recompose pas la liste.
                                    highlight = { if (target) flash.value else 0f },
                                )
                            }
                        }
                        if (state.loadingOlder) {
                            item(key = "older") {
                                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                    LoadingIndicator(Modifier.size(32.dp))
                                }
                            }
                        }
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = !state.loading && (showJump || state.hasNewer),
                    enter = fadeIn() + scaleIn(initialScale = 0.6f),
                    exit = fadeOut() + scaleOut(targetScale = 0.6f),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                ) {
                    Surface(
                        onClick = jumpToBottom,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.incomingBubble,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shadowElevation = 6.dp,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.chat_jump_latest), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            MessageBanner(warning ?: state.error, null, Modifier.padding(horizontal = 12.dp))
            if (state.canWrite && onSelfie != null) {
                TextButton(onClick = onSelfie, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.chat_selfie_required))
                }
            } else if (state.canWrite) {
                val target = state.replyTo
                if (target != null) {
                    ReplyPreview(byId[target], myId, peerName, onJump = { onLocateReply(target) },
                        onCancel = { onReply(null) })
                } else if (!state.recording && shown.any { it.message.expiresAt != null }) {
                    Text(stringResource(R.string.chat_ephemeral), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
                }
                Composer(
                    input = input,
                    recording = state.recording,
                    paused = state.recordingPaused, onPause = onPauseVoice,
                    level = recordingLevel,
                    recordingMs = recordingMs,
                    onSend = send@{
                        val draft = input.text.toString()
                        if (textWarning(draft) != null) {
                            rejected = draft
                            return@send
                        }
                        rejected = null
                        val text = TextPolicy.mask(draft)
                        input.clearText()
                        sky?.sent()
                        // Envoi depuis le haut de l'historique : revenir d'abord au bas du fil.
                        if (state.hasNewer) {
                            scope.launch { onJumpToLatest(); onSend(text); listState.scrollToItem(0) }
                        } else {
                            onSend(text)
                        }
                    },
                    onPickPhoto = onPickPhoto,
                    onPickOncePhoto = onPickOncePhoto,
                    onTakePhoto = onTakePhoto,
                    onReceiveMedia = onReceiveMedia,
                    onGift = { giftSheet = true },
                    onStartRecording = onStartRecording,
                    onFinishRecording = onFinishRecording,
                    onCancelRecording = onCancelRecording,
                )
            } else {
                Text(
                    stringResource(R.string.chat_no_longer_contacts),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                )
            }
        }

        if (sky != null && conversationPeer != null) {
            ChatMoments(sky, state, conversationPeer, giftSheet || viewer != null,
                listState.firstVisibleItemIndex > 0 || listState.isScrollInProgress,
                petSignals, sendGesture, myId)
        }
        if (giftSheet && state.canWrite) {
            GiftSheet(state.gifts, state.balance, peerName, onPick = {
                giftSheet = false
                onSendGift(it)
            }, onDismiss = { giftSheet = false },
                sendCompliment = if (sky != null && conversationPeer != null) {
                    { quality -> sky.compliment(conversationPeer, quality) }
                } else null,
                onComplimentSent = onComplimentSent,
            )
        }
        state.celebratingGift?.let { gift ->
            GiftCelebration(gift, stringResource(R.string.gift_sent_to, giftLabel(gift), peerName), onDismissGift)
        }
        // Cadeaux reçus (pendant l'absence ou à l'instant) : joués un par un, dans l'ordre, après mon propre envoi.
        if (state.celebratingGift == null) {
            state.celebrationQueue.firstOrNull()?.let { received ->
                key(received.messageId) {
                    if (received.compliment) {
                        ComplimentCelebration(received.body, received.mine, peerName, onNextReceivedGift)
                    } else {
                        val more = state.celebrationQueue.size - 1
                        GiftCelebration(
                            received.body,
                            stringResource(R.string.gift_received_from, peerName, giftLabel(received.body)) + if (more > 0) "\n+$more" else "",
                            onNextReceivedGift,
                        )
                    }
                }
            }
        }
        val celebration = state.celebrationQueue.firstOrNull().takeIf { state.celebratingGift == null }
        val own = sky?.sky?.state
        val other = state.peer?.takeIf { it.friend }?.pet
        if ((state.celebratingGift != null || celebration != null) && sky?.canPlay == true &&
            own?.shareWithFriends == true && other != null && other in 0..11 && state.canWrite && !state.recording) {
            key(celebration?.messageId, state.celebratingGift) {
                GiftDelivery(own.sign, other, celebration?.mine ?: true, celebration?.compliment == true,
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp))
            }
        }
        viewer?.let { item ->
            if (item.message.kind == DirectMessage.COMPLIMENT) {
                key(item.message.id) {
                    ComplimentCelebration(item.message.body, item.message.sender == myId, peerName) { viewer = null }
                }
            } else if (item.message.kind == DirectMessage.GIFT) {
                val gift = item.message.body
                val caption = if (item.message.sender == myId) stringResource(R.string.gift_sent_to, giftLabel(gift), peerName) else stringResource(R.string.gift_received_from, peerName, giftLabel(gift))
                key(item.message.id) { GiftCelebration(gift, caption) { viewer = null } }
            } else {
                PhotoViewer(item) { viewer = null }
            }
        }
    }
}

// --- Barre du haut ---------------------------------------------------------------------------------

/** Marge entre le panneau et les bords de l'écran. */
private val PanelMargin = 6.dp
private val NotchButtonSize = 48.dp
private val NotchGap = 8.dp
private val NotchSide = 12.dp
private val NotchTop = 8.dp
private val NotchBottom = 10.dp
/** Profondeur de l'entaille : boutons et leurs marges. */
private val NotchDepth = NotchTop + NotchButtonSize + NotchBottom
private fun notchWidth(buttons: Int) = NotchSide * 2 + NotchButtonSize * buttons + NotchGap * (buttons - 1)

@Composable
internal fun ChatTopBar(
    peer: MemberCard?,
    canWrite: Boolean,
    onBack: () -> Unit,
    onVideoCall: () -> Unit,
    onBlock: () -> Unit,
    onReport: suspend (String) -> Unit,
    onRemoveFriend: () -> Unit,
    /** Le contact écrit : remplace le sous-titre par « écrit… » animé. */
    typing: Boolean = false,
    onVoiceCall: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    var confirm by remember(peer?.id, peer?.friend, canWrite) { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
        ProfileAvatar(peer?.username ?: "?", peer?.photoUrl, 44.dp, online = peer?.online == true)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(peer?.username ?: "…", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            AnimatedContent(typing, label = "typing", transitionSpec = {
                (fadeIn(tween(180)) + androidx.compose.animation.slideInVertically { h -> h / 2 }) togetherWith
                    (fadeOut(tween(120)) + androidx.compose.animation.slideOutVertically { h -> -h / 2 })
            }) { writing ->
                if (writing) TypingLabel()
                else Text(
                    (if (peer?.photoMatched == true) stringResource(R.string.chat_photo_verified) else if (peer?.selfiePassed == true) stringResource(R.string.chat_selfie_verified) else "") + when (peer?.online) {
                        true -> stringResource(R.string.inbox_online)
                        else -> listOfNotNull(peer?.age?.let { pluralStringResource(R.plurals.register_age, it, it) }, peer?.country?.let { com.example.mymatchapp.ui.auth.flag(it) }).joinToString(" · ")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (peer?.online == true) MaterialTheme.colorScheme.success else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val isFriend = canWrite && peer?.friend == true
        // Boutons logés dans l'entaille du panneau, sur le fond blanc de l'écran.
        Row(
            Modifier.padding(start = NotchSide, end = NotchSide, top = NotchTop, bottom = NotchBottom),
            horizontalArrangement = Arrangement.spacedBy(NotchGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        if (isFriend) {
            NotchButton(onClick = onVoiceCall) {
                Icon(Icons.Rounded.Call, contentDescription = stringResource(R.string.call_voice), tint = MaterialTheme.colorScheme.primary)
            }
            NotchButton(onClick = onVideoCall) {
                Icon(Icons.Rounded.Videocam, contentDescription = stringResource(R.string.call_video), tint = MaterialTheme.colorScheme.primary)
            }
        }
        Box {
            NotchButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.chat_more_options), tint = MaterialTheme.colorScheme.primary)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (isFriend) DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_remove_friend)) },
                    leadingIcon = { Icon(Icons.Rounded.PersonRemove, null) },
                    onClick = { menu = false; confirm = "remove" },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_block)) },
                    leadingIcon = { Icon(Icons.Rounded.Block, null) },
                    onClick = { menu = false; confirm = "block" },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_report)) },
                    leadingIcon = { Icon(Icons.Rounded.Flag, null) },
                    onClick = { menu = false; confirm = "report" },
                )
            }
        }
        }
    }
    val name = peer?.username ?: stringResource(R.string.inbox_this_member)
    when (confirm) {
        "remove" -> if (canWrite && peer?.friend == true) ConfirmDialog(stringResource(R.string.chat_remove_friend_title, name), stringResource(R.string.chat_remove_friend_body), stringResource(R.string.action_remove), { confirm = null }) { confirm = null; onRemoveFriend() }
        "block" -> ConfirmDialog(stringResource(R.string.inbox_block_title, name), stringResource(R.string.inbox_block_body), stringResource(R.string.action_block), { confirm = null }) { confirm = null; onBlock() }
        "report" -> ReportDialog(name, onDismiss = { confirm = null }, onBlock = onBlock, onConfirm = onReport)
    }
}

/** Bouton rond cerclé de framboise, placé dans l'entaille du panneau. */
@Composable
private fun NotchButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(1.6.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier.size(NotchButtonSize),
    ) { Box(contentAlignment = Alignment.Center) { content() } }
}

@Composable
fun ConfirmDialog(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(action, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun EmptyChat(peer: MemberCard?, modifier: Modifier = Modifier) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ProfileAvatar(peer?.username ?: "?", peer?.photoUrl, 96.dp)
        Text(stringResource(R.string.chat_say_hello, peer?.username ?: stringResource(R.string.chat_your_match)), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.chat_break_ice),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// --- Bulles ------------------------------------------------------------------------------------------

private fun grouped(a: DirectMessage, b: DirectMessage?): Boolean {
    if (b == null || a.sender != b.sender || b.kind == DirectMessage.WITHDRAWN || a.replyTo != null) return false
    val first = parseInstant(a.sentAt) ?: return false
    val second = parseInstant(b.sentAt) ?: return false
    return localDay(first) == localDay(second) && kotlin.math.abs(first - second) < 300_000L
}

private val timeFormat get() = SimpleDateFormat("HH:mm", Locale.getDefault())
private val dayFormat get() = SimpleDateFormat("EEEE d MMMM", Locale.getDefault())

@Composable
private fun DaySeparator(message: DirectMessage, older: DirectMessage?) {
    val at = parseInstant(message.sentAt) ?: return
    val previous = older?.let { parseInstant(it.sentAt) }
    val day = localDay(at)
    if (previous != null && localDay(previous) == day) return
    val today = localDay(System.currentTimeMillis())
    val label = when (day) {
        today -> stringResource(R.string.time_today)
        today - 1 -> stringResource(R.string.time_yesterday)
        else -> dayFormat.format(Date(at)).replaceFirstChar { it.uppercase() }
    }
    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(.72f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 5.dp))
    }
}

@Composable
private fun MessageRow(
    item: ChatItem,
    mine: Boolean,
    peer: MemberCard?,
    groupedWithNewer: Boolean,
    groupedWithOlder: Boolean,
    playback: VoicePlayback?,
    onRetry: () -> Unit,
    onOpenPhoto: () -> Unit,
    myId: Long,
    pendingReaction: String?,
    serverTime: () -> Long?,
    onReact: (String) -> Unit,
    onChange: (MessageChange) -> Unit,
    replyTarget: DirectMessage?,
    onReply: (() -> Unit)?,
    onLocateReply: (Long) -> Unit,
    onTogglePlayback: () -> Unit,
    onSpeed: () -> Unit, onSeekVoice: (Float) -> Unit,
    showReceipt: Boolean = false,
    highlight: () -> Float = { 0f },
) {
    val message = item.message
    if (message.kind == DirectMessage.WITHDRAWN) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
            androidx.compose.material3.TextButton(onClick = { onChange(MessageChange.ForMe) }) {
                Text(stringResource(if (mine) R.string.chat_you_deleted else R.string.preview_deleted),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
            }
        }
        return
    }
    val reactions = effectiveReactions(message.reactions, myId, pendingReaction)
    val current = reactions.firstOrNull { it.member == myId }?.emoji
    val peerName = peer?.username ?: stringResource(R.string.chat_your_contact)
    val actionsLabel = stringResource(R.string.chat_message_actions)
    var choosing by remember(message.id) { mutableStateOf(false) }
    var details by remember(message.id) { mutableStateOf(false) }
    var burst by remember(message.id) { mutableStateOf<String?>(null) }
    var nonce by remember(message.id) { androidx.compose.runtime.mutableIntStateOf(0) }
    val feedback = LocalHapticFeedback.current
    val openBar = {
        feedback.performHapticFeedback(HapticFeedbackType.LongPress)
        choosing = true
    }
    val pick: (String) -> Unit = { code ->
        choosing = false
        details = false
        feedback.performHapticFeedback(HapticFeedbackType.Confirm)
        nonce++
        burst = code.takeUnless { it == current }
        onReact(code)
    }
    val doubleTap by rememberUpdatedState { if (message.canReact) pick("love") else openBar() }
    val open: (() -> Unit)? = when (message.kind) {
        DirectMessage.PHOTO, DirectMessage.GIF, DirectMessage.GIFT, DirectMessage.COMPLIMENT -> onOpenPhoto
        // Vue unique : seul le destinataire peut l'ouvrir, et tant qu'elle est encore disponible.
        DirectMessage.ONCE -> onOpenPhoto.takeIf { !mine && message.onceReady }
        DirectMessage.VOICE -> onTogglePlayback
        else -> null
    }
    val gestures = when {
        message.id <= 0 -> if (!item.pending && open != null) Modifier.clickable(onClick = open) else Modifier
        open != null -> Modifier.combinedClickable(
            onClick = open, onLongClickLabel = actionsLabel, onLongClick = openBar,
            hapticFeedbackEnabled = false, onDoubleClick = { doubleTap() },
        )
        else -> Modifier.semantics { onLongClick(actionsLabel) { openBar(); true } }
            .pointerInput(message.id) {
                detectTapGestures(onLongPress = { openBar() }, onDoubleTap = { doubleTap() })
            }
    }
    val big = 19.dp
    val small = 7.dp
    val shape = if (mine) {
        RoundedCornerShape(big, if (groupedWithOlder) small else big, if (groupedWithNewer) small else big, big)
    } else {
        RoundedCornerShape(if (groupedWithOlder) small else big, big, big, if (groupedWithNewer) small else big)
    }
    Row(
        Modifier.fillMaxWidth().padding(top = if (groupedWithOlder) 0.dp else 8.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!mine) {
            Box(Modifier.size(28.dp)) {
                if (!groupedWithNewer) ProfileAvatar(peer?.username ?: "?", peer?.photoUrl, 28.dp, ring = false)
            }
            Spacer(Modifier.width(8.dp))
        }
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start, modifier = Modifier.widthIn(max = 290.dp)) {
            message.replyTo?.let { id ->
                ReplyPreview(replyTarget, myId, peerName, onJump = { onLocateReply(id) })
            }
            Box(
                gestures.drawWithContent {
                    drawContent()
                    val a = highlight()
                    if (a > 0f) {
                        drawOutline(shape.createOutline(size, layoutDirection, this), Color.Black.copy(alpha = 0.28f * a))
                    }
                },
            ) {
                when (message.kind) {
                    DirectMessage.PHOTO -> PhotoBubble(item, shape)
                    DirectMessage.GIF -> GifBubble(item, shape)
                    DirectMessage.VOICE -> VoiceBubble(item, mine, shape, playback, onSpeed, onSeekVoice)
                    DirectMessage.COMPLIMENT, DirectMessage.GIFT -> GiftBubble(message, mine, peer)
                    DirectMessage.ONCE -> OnceBubble(item, mine, shape)
                    else -> TextBubble(message, mine, shape, showReceipt, !item.pending && !item.failed)
                }
                if (choosing) ReactionBar(mine, current, pick, onDismiss = { choosing = false }, canReact = message.canReact) {
                    if (onReply != null && message.id > 0) {
                        ActionRow(stringResource(R.string.action_reply), Icons.AutoMirrored.Rounded.Reply) {
                            choosing = false
                            onReply()
                        }
                    }
                    MessageOptions(message, myId, serverTime) {
                        choosing = false
                        onChange(it)
                    }
                }
                burst?.let { code ->
                    ReactionBurst(code, nonce, Modifier.align(Alignment.Center)) { burst = null }
                }
            }
            ReactionPill(reactions, myId, peerName, pendingReaction != null, modifier = Modifier.overlapAbove(12.dp), onClick = {
                if (reactions.isNotEmpty()) details = true
            })
            if (details && reactions.isNotEmpty()) {
                ReactionsSheet(reactions, myId, peerName,
                    onRemoveMine = { current?.let(pick) }, onDismiss = { details = false })
            }
            if (!mine && message.kind == DirectMessage.TEXT && remember(message.body) { TextPolicy.containsPhone(message.body) }) {
                Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.medium) {
                    Text(stringResource(R.string.chat_phone_warning),
                        modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (message.kind != DirectMessage.TEXT || item.pending || item.failed) {
                StatusLine(item, mine, showReceipt, onRetry)
            }
        }
    }
}

@Composable
private fun ReplyPreview(target: DirectMessage?, myId: Long, peer: String, onJump: () -> Unit,
                         onCancel: (() -> Unit)? = null) {
    val preview = when (target?.kind) {
        DirectMessage.TEXT -> target.body.replace('\n', ' ')
        DirectMessage.VOICE -> stringResource(R.string.preview_voice)
        DirectMessage.PHOTO -> stringResource(R.string.preview_photo)
        DirectMessage.GIF -> "GIF"
        DirectMessage.ONCE -> stringResource(R.string.preview_once)
        DirectMessage.COMPLIMENT -> complimentLabel(target.body)
        DirectMessage.GIFT -> stringResource(R.string.preview_gift)
        DirectMessage.WITHDRAWN -> stringResource(R.string.preview_deleted)
        else -> stringResource(R.string.chat_reply_unavailable)
    }
    val author = when (target?.sender) { null -> stringResource(R.string.chat_reply); myId -> stringResource(R.string.chat_me); else -> peer }
    Surface(shape = RoundedCornerShape(13.dp), color = MaterialTheme.colorScheme.primary.copy(.12f),
        modifier = Modifier.padding(horizontal = if (onCancel == null) 0.dp else 12.dp, vertical = 3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable(onClickLabel = stringResource(R.string.chat_find_message), onClick = onJump)
                .padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.Reply, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(author, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                    Text(preview, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
            if (onCancel != null) IconButton(onClick = onCancel) {
                Icon(Icons.Rounded.Close, stringResource(R.string.chat_cancel_reply))
            }
        }
    }
}

@Composable
private fun Receipt(message: DirectMessage, mine: Boolean, showReceipt: Boolean, color: Color) {
    val time = remember(message.sentAt) { parseInstant(message.sentAt)?.let { timeFormat.format(Date(it)) }.orEmpty() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        val edited = if (message.editedAt != null) stringResource(R.string.chat_edited) else ""
        Text(edited + time, style = MaterialTheme.typography.labelSmall, fontSize = 11.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Normal, color = color)
        if (mine && showReceipt) {
            val read = message.readAt != null
            Icon(if (read) Icons.Rounded.DoneAll else Icons.Rounded.Check, stringResource(if (read) R.string.msg_seen else R.string.msg_sent),
                tint = color, modifier = Modifier.size(16.dp))
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TextBubble(message: DirectMessage, mine: Boolean, shape: RoundedCornerShape,
                       showReceipt: Boolean, confirmed: Boolean) {
    val palette = MaterialTheme.colorScheme
    val background = if (mine) Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(
        listOf(com.example.mymatchapp.ui.theme.MatchoRaspberry, com.example.mymatchapp.ui.theme.MatchoRaspberryDeep)), shape)
        else Modifier.background(palette.incomingBubble, shape)
    val color = if (mine) Color.White else palette.onSurface
    val meta = if (mine) Color.White.copy(alpha = .85f) else palette.onSurfaceVariant
    androidx.compose.foundation.layout.FlowRow(
        modifier = background.padding(start = 14.dp, end = 12.dp, top = 9.dp, bottom = 8.dp).animateContentSize(),
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Column {
            Text(message.body, color = color, style = MaterialTheme.typography.bodyLarge, lineHeight = 21.sp)
            message.translation?.let { translated ->
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Translate, null, Modifier.size(14.dp), tint = palette.primary)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.chat_translated), style = MaterialTheme.typography.labelSmall, color = palette.primary)
                }
                Text(translated, style = MaterialTheme.typography.bodyMedium, color = meta)
            }
        }
        if (confirmed) Box(Modifier.align(Alignment.Bottom)) {
            Receipt(message, mine, showReceipt, meta)
        }
    }
}

@Composable
private fun PhotoBubble(item: ChatItem, shape: RoundedCornerShape) {
    Box(
        Modifier
            .width(220.dp)
            .aspectRatio(3f / 4f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val local = item.localBytes
        if (local != null) {
            val bitmap = remember(local) { BitmapFactory.decodeByteArray(local, 0, local.size)?.asImageBitmap() }
            bitmap?.let { Image(it, stringResource(R.string.preview_photo), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        } else {
            PrivateImage(item.message.body, stringResource(R.string.preview_photo), Modifier.fillMaxSize(), maxSide = 720) {
                LoadingIndicator(Modifier.size(36.dp))
            }
        }
        if (item.pending) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                LoadingIndicator(Modifier.size(40.dp), color = Color.White)
            }
        }
    }
}

@Composable
private fun GifBubble(item: ChatItem, shape: RoundedCornerShape) {
    Box(
        Modifier
            .width(220.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedGif(
            path = item.message.body.takeIf { it.isNotEmpty() },
            localBytes = item.localBytes,
            contentDescription = "GIF",
            modifier = Modifier.fillMaxWidth(),
            matchAspect = true,
        ) { LoadingIndicator(Modifier.size(36.dp)) }
        // Pastille « GIF » aux couleurs de la marque.
        Text(
            "GIF",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .background(MatchoGradients.brand(), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
        if (item.pending) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                LoadingIndicator(Modifier.size(40.dp), color = Color.White)
            }
        }
    }
}

@Composable
private fun VoiceBubble(item: ChatItem, mine: Boolean, shape: RoundedCornerShape, playback: VoicePlayback?,
                        onSpeed: () -> Unit, onSeek: (Float) -> Unit) {
    val bars = playback?.bars?.takeIf { it.isNotEmpty() } ?: remember(item.message.id, item.localBytes) {
        item.localBytes?.let { VoiceRecorder.waveform(it, 28) }
            ?: emptyList()
    }
    val progress by animateFloatAsState(playback?.progress ?: 0f, label = "voiceProgress")
    val content = if (mine) Color.White else MaterialTheme.colorScheme.onSurface
    val dim = content.copy(alpha = 0.35f)
    val background = if (mine) Modifier.background(MatchoGradients.brand(), shape)
        else Modifier.background(MaterialTheme.colorScheme.incomingBubble, shape)
    Row(background.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        // Reçu : bouton en dégradé de marque (pictogramme blanc) ; envoyé : voile blanc sur le dégradé de la bulle.
        val button = if (mine) Modifier.background(content.copy(alpha = 0.18f), CircleShape)
            else Modifier.background(MatchoGradients.brand(), CircleShape)
        val glyph = if (mine) content else Color.White
        Box(button.size(40.dp)) {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                AnimatedContent(playback != null && !playback.paused, transitionSpec = { scaleIn() togetherWith scaleOut() }, label = "play") { playing ->
                    if (playing && playback?.loading == true) {
                        LoadingIndicator(Modifier.size(24.dp), color = glyph)
                    } else {
                        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, stringResource(if (playing) R.string.voice_pause else R.string.voice_listen), tint = glyph)
                    }
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        val seekable = playback != null && !playback.loading
        val seek = if (seekable) Modifier.pointerInput(item.message.id) {
            detectTapGestures { point -> onSeek(point.x / size.width.coerceAtLeast(1)) }
        } else Modifier
        if (bars.isEmpty()) {
            Text(stringResource(if (playback?.loading == true) R.string.action_loading else R.string.preview_voice),
                style = MaterialTheme.typography.bodyMedium, color = content,
                modifier = Modifier.padding(end = 4.dp))
        } else Canvas(Modifier.weight(1f, fill = false).width(138.dp).height(44.dp).then(seek)) {
            val gap = minOf(2.dp.toPx(), size.width / (2 * bars.size))
            val w = (size.width - gap * (bars.size - 1)) / bars.size
            bars.forEachIndexed { i, amp ->
                val h = size.height * amp
                val played = (i + 0.5f) / bars.size <= progress
                drawRoundRect(
                    color = if (played) content else dim,
                    topLeft = Offset(i * (w + gap), (size.height - h) / 2),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(w / 2),
                )
            }
        }
        if (playback != null && !playback.loading) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable(onClickLabel = stringResource(R.string.voice_change_speed), onClick = onSpeed).padding(5.dp)) {
                Text(when (playback.speed) { 1.5f -> stringResource(R.string.voice_speed_15); 2f -> "2×"; else -> "1×" },
                    color = content, style = MaterialTheme.typography.labelLarge)
                val seconds = ((playback.durationMs * (1f - playback.progress) + 999) / 1000).toInt()
                Text("%d:%02d".format(seconds / 60, seconds % 60), color = content, style = MaterialTheme.typography.labelSmall)
            }
        } else item.localBytes?.let {
            Text("${VoiceRecorder.durationSeconds(it)}″", color = content, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun GiftBubble(message: DirectMessage, mine: Boolean, peer: MemberCard?) {
    // Appui : rejoue l'animation plein écran du cadeau.
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.incomingBubble) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (message.kind == DirectMessage.COMPLIMENT) {
                Medallion(emblem(message.body), Modifier.size(86.dp))
                Text(complimentCaption(message.body, mine, peer?.username ?: stringResource(R.string.gift_someone)),
                    style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            } else {
                GiftVisual(message.body, 74.dp)
                Text(
                    if (mine) stringResource(R.string.gift_you_sent, giftLabel(message.body)) else stringResource(R.string.gift_offers_you, peer?.username ?: stringResource(R.string.gift_someone), giftLabel(message.body)),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun StatusLine(item: ChatItem, mine: Boolean, showReceipt: Boolean, onRetry: () -> Unit) {
    Row(Modifier.padding(top = 3.dp, start = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            item.failed -> TextButton(onClick = onRetry, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(4.dp))
                Text(when (item.failureCode) {
                    422 -> stringResource(R.string.chat_quota)
                    507 -> stringResource(R.string.chat_storage_full)
                    404 -> stringResource(if (item.message.replyTo != null) R.string.chat_quoted_unavailable else R.string.chat_failed_retry)
                    else -> stringResource(R.string.chat_failed_retry)
                }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
            item.pending -> Icon(Icons.Rounded.Schedule, stringResource(R.string.chat_sending), Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> Receipt(item.message, mine, showReceipt, MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// --- Zone de saisie ------------------------------------------------------------------------------------

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Composer(
    input: TextFieldState,
    recording: Boolean,
    paused: Boolean, onPause: () -> Unit,
    level: Float,
    recordingMs: Long,
    onSend: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickOncePhoto: () -> Unit,
    onTakePhoto: () -> Unit,
    onReceiveMedia: (android.net.Uri) -> Unit,
    onGift: () -> Unit,
    onStartRecording: () -> Unit,
    onFinishRecording: () -> Unit,
    onCancelRecording: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val hasText = input.text.isNotBlank()
    var holding by remember { mutableStateOf(false) }
    var emojis by rememberSaveable { mutableStateOf(false) }
    if (recording && emojis) emojis = false
    Column(Modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            recording,
            transitionSpec = { (fadeIn() + slideInHorizontally { it / 4 }) togetherWith fadeOut() },
            label = "composer", modifier = Modifier.weight(1f),
        ) { isRecording ->
            if (isRecording) {
                RecordingBar(level, recordingMs, holding, paused, onCancelRecording, onPause)
            } else Row(verticalAlignment = Alignment.Bottom) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.incomingBubble,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(.55f)),
                    shadowElevation = 2.dp,
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PhotoMenu(onTakePhoto, onPickPhoto, onPickOncePhoto)
                        Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                            if (input.text.isEmpty()) {
                                Text(stringResource(R.string.chat_message_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                            }
                            BasicTextField(
                                state = input,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
                                inputTransformation = { if (length > 2_000) revertAllChanges() },
                                // GIF et images insérés depuis le clavier (Gboard, Samsung…).
                                modifier = Modifier.fillMaxWidth().contentReceiver { content ->
                                    if (!content.hasMediaType(MediaType.Image)) return@contentReceiver content
                                    content.consume { clip ->
                                        clip.uri?.let { onReceiveMedia(it); true } ?: false
                                    }
                                },
                            )
                        }
                        // Les GIF viennent du clavier du téléphone (contentReceiver ci-dessus) : pas de bouton dédié.
                        IconButton(onClick = { emojis = !emojis }) {
                            Icon(if (emojis) Icons.Rounded.Keyboard else Icons.Rounded.EmojiEmotions,
                                stringResource(if (emojis) R.string.chat_close_emojis else R.string.chat_emojis), tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = onGift) { GiftIcon(Modifier.size(22.dp)) }
                    }
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        if (hasText && !recording) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(MatchoGradients.brand()).clickable {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                onSend()
            }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.chat_send), tint = Color.White)
            }
        } else VoiceAction(recording, onStartRecording, onFinishRecording, onCancelRecording) { holding = it }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = emojis && !recording,
        enter = androidx.compose.animation.expandVertically() + fadeIn(),
        exit = androidx.compose.animation.shrinkVertically() + fadeOut(),
    ) {
        EmojiPanel { emoji ->
            input.edit { replace(selection.min, selection.max, emoji) }
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    }
}

/** Émojis courants, insérés à l'emplacement du curseur. Le clavier du téléphone garde la liste complète. */
private val QuickEmojis = listOf(
    "😀", "😂", "🥰", "😍", "😘", "😊", "😉", "😎", "🤩", "🥳",
    "😇", "🤗", "🤭", "😏", "😳", "🥺", "😢", "😭", "😅", "😴",
    "❤️", "🩷", "💖", "💕", "💋", "🌹", "🔥", "✨", "🌟", "🎉",
    "👋", "👍", "👏", "🙏", "🤞", "💪", "🙈", "☕", "🍕", "🎈",
)

@Composable
private fun EmojiPanel(onPick: (String) -> Unit) {
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(46.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        modifier = Modifier.fillMaxWidth().heightIn(max = 210.dp).testTag("emojiPanel"),
    ) {
        items(QuickEmojis.size) { i ->
            val emoji = QuickEmojis[i]
            Box(
                Modifier.size(46.dp).clip(CircleShape).clickable(onClickLabel = stringResource(R.string.chat_insert)) { onPick(emoji) },
                contentAlignment = Alignment.Center,
            ) { Text(emoji, fontSize = 26.sp) }
        }
    }
}

@Composable
private fun RecordingBar(level: Float, elapsedMs: Long, holding: Boolean, paused: Boolean,
                         onCancel: () -> Unit, onPause: () -> Unit) {
    val animatedLevel by animateFloatAsState(level, label = "level")
    val history = remember { ArrayDeque<Float>() }
    if (history.size >= 40) history.removeFirst()
    history.addLast(animatedLevel)
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.incomingBubble, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel) { Icon(Icons.Rounded.Delete, stringResource(R.string.voice_cancel_recording), tint = MaterialTheme.colorScheme.error) }
            Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error.copy(alpha = 0.4f + animatedLevel * 0.6f)))
            Spacer(Modifier.width(8.dp))
            val seconds = elapsedMs / 1000
            Text("%d:%02d".format(seconds / 60, seconds % 60), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.width(12.dp))
            val color = MaterialTheme.colorScheme.primary
            Canvas(Modifier.weight(1f).height(32.dp)) {
                val bars = history.toList()
                val w = size.width / 40f
                bars.forEachIndexed { i, amp ->
                    val h = size.height * (0.12f + amp * 0.88f)
                    drawRoundRect(color, Offset(i * w, (size.height - h) / 2), Size(w * 0.6f, h), CornerRadius(w))
                }
            }
            if (holding) {
                Text(stringResource(R.string.voice_slide_hint), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp))
            } else {
                Text("${VoiceRecorder.MAX_SECONDS - seconds}s", style = MaterialTheme.typography.labelSmall)
                IconButton(onClick = onPause) {
                    Icon(if (paused) Icons.Rounded.Mic else Icons.Rounded.Pause,
                        stringResource(if (paused) R.string.voice_resume else R.string.voice_suspend), tint = color)
                }
            }
        }
    }
}

// --- Visionneuse plein écran -------------------------------------------------------------------------

@Composable
private fun PhotoViewer(item: ChatItem, onDismiss: () -> Unit) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onDismiss)) {
            val local = item.localBytes
            if (item.message.kind == DirectMessage.GIF) {
                AnimatedGif(item.message.body.takeIf { it.isNotEmpty() }, local, "GIF", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) {
                    LoadingIndicator(color = Color.White)
                }
            } else if (local != null) {
                val bitmap = remember(local) { BitmapFactory.decodeByteArray(local, 0, local.size)?.asImageBitmap() }
                bitmap?.let { Image(it, stringResource(R.string.preview_photo), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            } else {
                PrivateImage(item.message.body, stringResource(R.string.preview_photo), Modifier.fillMaxSize(), maxSide = 1600, contentScale = ContentScale.Fit) {
                    LoadingIndicator(color = Color.White)
                }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(24.dp)) {
                Icon(Icons.Rounded.Close, stringResource(R.string.action_close), tint = Color.White)
            }
        }
    }
}

// --- Photo à vue unique ----------------------------------------------------------------------------

/** Fichier temporaire de l'appareil photo, dans le cache privé (jamais dans la galerie du téléphone). */
private fun cameraFile(context: android.content.Context): java.io.File {
    val dir = java.io.File(context.cacheDir, "camera").apply { mkdirs() }
    // Restes d'une prise interrompue (appli fermée pendant la photo).
    dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 3_600_000 }?.forEach { it.delete() }
    return java.io.File(dir, "shot-${System.currentTimeMillis()}.jpg")
}

private fun cameraUri(context: android.content.Context, file: java.io.File): android.net.Uri =
    androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.camera", file)

/** Bouton « + » du composeur : appareil photo, galerie ou photo à vue unique. Pas de vidéo pour l'instant. */
@Composable
private fun PhotoMenu(onTakePhoto: () -> Unit, onPickPhoto: () -> Unit, onPickOncePhoto: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.Add, stringResource(R.string.chat_send_photo), tint = MaterialTheme.colorScheme.primary) }
        androidx.compose.material3.DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(20.dp),
        ) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(stringResource(R.string.chat_camera)) },
                leadingIcon = { Icon(Icons.Rounded.PhotoCamera, null, tint = MaterialTheme.colorScheme.primary) },
                onClick = { open = false; onTakePhoto() },
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(stringResource(R.string.chat_gallery)) },
                leadingIcon = { Icon(Icons.Rounded.Image, null, tint = MaterialTheme.colorScheme.primary) },
                onClick = { open = false; onPickPhoto() },
            )
            androidx.compose.material3.DropdownMenuItem(
                text = {
                    Column {
                        Text(stringResource(R.string.preview_once))
                        Text(stringResource(R.string.once_menu_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                leadingIcon = { Icon(Icons.Rounded.LooksOne, null, tint = MaterialTheme.colorScheme.primary) },
                onClick = { open = false; onPickOncePhoto() },
            )
        }
    }
}

/** Bulle sans aucune image : ni miniature, ni flou décodable. Seul l'état est affiché. */
@Composable
private fun OnceBubble(item: ChatItem, mine: Boolean, shape: RoundedCornerShape) {
    val message = item.message
    val ready = message.onceReady
    val (title, detail) = when {
        item.pending -> R.string.preview_once to R.string.once_sending
        mine && ready -> R.string.preview_once to R.string.once_sent_unopened
        mine && message.once == DirectMessage.ONCE_OPENED -> R.string.once_opened to R.string.once_deleted_after_view
        mine -> R.string.once_expired to R.string.once_never_opened
        ready -> R.string.preview_once to R.string.once_tap_to_open
        message.once == DirectMessage.ONCE_OPENED -> R.string.once_opened to R.string.once_gone
        else -> R.string.once_expired to R.string.once_gone
    }.let { (t, d) -> stringResource(t) to stringResource(d) }
    val active = ready && !item.pending
    val content = if (mine) Color.White else MaterialTheme.colorScheme.onSurface
    val accent = if (mine) Color.White else MaterialTheme.colorScheme.primary
    val background = if (mine) Modifier.background(MatchoGradients.brand(), shape)
        else Modifier.background(MaterialTheme.colorScheme.incomingBubble, shape).border(1.dp, MaterialTheme.colorScheme.incomingBubbleBorder, shape)
    // Anneau qui respire tant que la photo attend d'être ouverte.
    val breath = if (active && !mine) {
        val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "once")
        transition.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1400), androidx.compose.animation.core.RepeatMode.Reverse), label = "breath")
    } else null
    Row(
        background.padding(start = 10.dp, end = 16.dp, top = 10.dp, bottom = 10.dp)
            .alpha(if (active || item.pending) 1f else 0.72f)
            .semantics(mergeDescendants = true) { contentDescription = "$title. $detail" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).drawBehind {
                val b = breath?.value ?: 0f
                drawCircle(accent.copy(alpha = if (active) 0.18f + 0.12f * b else 0.12f), radius = size.minDimension / 2 * (0.9f + 0.1f * b))
            },
            contentAlignment = Alignment.Center,
        ) {
            if (item.pending) LoadingIndicator(Modifier.size(28.dp), color = accent)
            else Icon(if (active) Icons.Rounded.LooksOne else Icons.Rounded.VisibilityOff, null, tint = accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = content, style = MaterialTheme.typography.titleSmall)
            Text(detail, color = content.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/**
 * Visionneuse de photo à vue unique. FLAG_SECURE : captures et enregistrements d'écran donnent un écran noir
 * et l'aperçu des applications récentes est masqué. Aucun bouton d'enregistrement ni de partage.
 */
@Composable
internal fun OnceViewer(view: OnceView, onClose: () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onClose).testTag("onceViewer")) {
            val bytes = view.bytes
            val bitmap by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, bytes) {
                value = bytes?.let { b -> withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() } }
            }
            when {
                view.failure != null -> Column(
                    Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.VisibilityOff, null, tint = Color.White, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(view.failure, color = Color.White, style = MaterialTheme.typography.bodyLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
                bitmap != null -> androidx.compose.animation.AnimatedVisibility(
                    visible = true,
                    enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.96f),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Image(bitmap!!, stringResource(R.string.preview_once), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
                else -> LoadingIndicator(Modifier.align(Alignment.Center), color = Color.White)
            }
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(50),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp, start = 24.dp, end = 24.dp),
            ) {
                Text(
                    stringResource(R.string.once_viewer_hint),
                    color = Color.White, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(24.dp)) {
                Icon(Icons.Rounded.Close, stringResource(R.string.action_close), tint = Color.White)
            }
        }
    }
}

// --- Preview ------------------------------------------------------------------------------------------

@Preview(showSystemUi = true, name = "Clair")
@Composable
private fun ChatPreviewLight() = ChatPreview(dark = false)

@Preview(showSystemUi = true, name = "Sombre")
@Composable
private fun ChatPreviewDark() = ChatPreview(dark = true)

@Composable
private fun ChatPreview(dark: Boolean) {
    val me = 1L
    val peer = MemberCard(2, "alice", age = 25, country = "FR", friend = true, online = true)
    fun msg(id: Long, from: Long, body: String, kind: String = DirectMessage.TEXT) =
        ChatItem(DirectMessage(id, from, if (from == me) 2 else 1, body, sentAt = "2026-12-16T20:${10 + id}:00Z", kind = kind))
    MyMatchappTheme(darkTheme = dark) {
        Box {
            ChatBackdrop()
            ChatContent(
                state = ChatUiState(
                    peer = peer,
                    loading = false,
                    items = listOf(
                        msg(9, 2, "star", DirectMessage.GIFT),
                        msg(8, me, "Avec plaisir 😄 Samedi ?"),
                        msg(7, me, "On se refait un appel ce soir ?"),
                        msg(6, 2, "", DirectMessage.VOICE),
                        msg(5, 2, "Trop sympa notre rencontre hier !"),
                        msg(4, me, "Salut Alice 👋"),
                    ),
                    balance = 40,
                ),
                myId = me, recordingLevel = 0f, recordingMs = 0,
                onBack = {}, onSend = {}, onPickPhoto = {}, onReceiveMedia = {}, onStartRecording = {}, onFinishRecording = {}, onCancelRecording = {},
                onSendGift = {}, onDismissGift = {}, onNextReceivedGift = {}, onRetry = {}, onReact = { _, _ -> }, onChange = { _, _ -> }, onTogglePlayback = {}, onLoadOlder = {}, onClearError = {},
                onVideoCall = {}, onBlock = {}, onReport = {}, onRemoveFriend = {},
            )
        }
    }
}
