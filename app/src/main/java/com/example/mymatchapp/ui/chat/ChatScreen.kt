@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.example.mymatchapp.ui.chat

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
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Gif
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
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Videocam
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.mymatchapp.data.social.parseInstant
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.MemberAvatar
import com.example.mymatchapp.ui.components.MessageBanner
import com.example.mymatchapp.ui.components.PrivateImage
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.MatchoPink
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

/** Écran de conversation privée avec un ami. */
@Composable
fun ChatScreen(
    peerId: Long,
    onBack: () -> Unit,
    onVideoCall: (Long) -> Unit,
    onBlock: (Long) -> Unit,
    onReport: (Long, String) -> Unit,
    onRemoveFriend: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    // ViewModelStore propre à l'écran : la conversation est libérée à la sortie. Sinon elle restait
    // vivante en arrière-plan et marquait « Vu » des messages jamais affichés.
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
        onPauseOrDispose { vm.setVisible(false) }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val level by vm.recorder.level.collectAsStateWithLifecycle()
    val elapsed by vm.recorder.elapsedMs.collectAsStateWithLifecycle()

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.sendPhoto(uri)
    }
    val pickGif = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.sendGif(uri)
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.startRecording() else vm.clearError()
    }

    BackHandler(onBack = onBack)

    ChatContent(
        state = state,
        myId = vm.myId,
        recordingLevel = level,
        recordingMs = elapsed,
        onBack = onBack,
        onSend = vm::sendText,
        onPickPhoto = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onPickGif = { pickGif.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.SingleMimeType("image/gif"))) },
        onReceiveMedia = vm::sendGif,
        onStartRecording = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                vm.startRecording()
            } else {
                micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onFinishRecording = vm::finishRecording,
        onCancelRecording = vm::cancelRecording,
        onSendGift = vm::sendGift,
        onDismissGift = vm::dismissGift,
        onNextReceivedGift = vm::nextReceivedGift,
        onRetry = vm::retry,
        onTogglePlayback = vm::togglePlayback,
        onLoadOlder = vm::loadOlder,
        onClearError = vm::clearError,
        onVideoCall = { onVideoCall(peerId) },
        onBlock = { onBlock(peerId); onBack() },
        onReport = { reason -> onReport(peerId, reason); onBack() },
        onRemoveFriend = { onRemoveFriend(peerId); onBack() },
        modifier = modifier,
    )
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
    onPickGif: () -> Unit,
    /** Image ou GIF inséré depuis le clavier (Gboard…). */
    onReceiveMedia: (android.net.Uri) -> Unit,
    onStartRecording: () -> Unit,
    onFinishRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onSendGift: (com.example.mymatchapp.data.social.GiftOffer) -> Unit,
    onDismissGift: () -> Unit,
    onNextReceivedGift: () -> Unit,
    onRetry: (ChatItem) -> Unit,
    onTogglePlayback: (ChatItem) -> Unit,
    onLoadOlder: () -> Unit,
    onClearError: () -> Unit,
    onVideoCall: () -> Unit,
    onBlock: () -> Unit,
    onReport: (String) -> Unit,
    onRemoveFriend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val input = rememberTextFieldState()
    val listState = rememberLazyListState()
    var giftSheet by rememberSaveable { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<ChatItem?>(null) }
    val peerName = state.peer?.username ?: "…"

    // Nouveau message en bas : on y reste collé si on y était déjà.
    val newest = state.items.firstOrNull()?.message?.id
    LaunchedEffect(newest) {
        if (listState.firstVisibleItemIndex <= 2) listState.animateScrollToItem(0)
    }
    // Pagination : approche du plus ancien message chargé.
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { last -> if (last >= state.items.size - 5) onLoadOlder() }
    }
    LaunchedEffect(state.error) {
        if (state.error != null) {
            delay(4.seconds)
            onClearError()
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ChatTopBar(state.peer, onBack, onVideoCall, onBlock, onReport, onRemoveFriend)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.loading -> LoadingIndicator(Modifier.align(Alignment.Center))
                    state.items.isEmpty() -> EmptyChat(state.peer, Modifier.align(Alignment.Center))
                    else -> LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // Accusé de lecture : affiché sous mon dernier message envoyé uniquement.
        val lastMineId = state.items.firstOrNull { it.message.sender == myId && it.message.id > 0 }?.message?.id
        itemsIndexed(state.items, key = { _, it -> it.message.id }) { index, item ->
                            val mine = item.message.sender == myId
                            // Liste inversée : index - 1 = message suivant (plus récent), index + 1 = précédent.
                            val newer = state.items.getOrNull(index - 1)?.message
                            val older = state.items.getOrNull(index + 1)?.message
                            val groupedWithNewer = newer != null && newer.sender == item.message.sender
                            val groupedWithOlder = older != null && older.sender == item.message.sender
                            Column(Modifier.animateItem()) {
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
                                    onOpenPhoto = { viewer = item },
                                    onTogglePlayback = { onTogglePlayback(item) },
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
            }
            MessageBanner(state.error, null, Modifier.padding(horizontal = 12.dp))
            if (state.canWrite) {
                Composer(
                    input = input,
                    recording = state.recording,
                    level = recordingLevel,
                    recordingMs = recordingMs,
                    onSend = {
                        onSend(input.text.toString())
                        input.clearText()
                    },
                    onPickPhoto = onPickPhoto,
                    onPickGif = onPickGif,
                    onReceiveMedia = onReceiveMedia,
                    onGift = { giftSheet = true },
                    onStartRecording = onStartRecording,
                    onFinishRecording = onFinishRecording,
                    onCancelRecording = onCancelRecording,
                )
            } else {
                Text(
                    "Vous n'êtes plus en contact.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                )
            }
        }

        if (giftSheet) {
            GiftSheet(state.gifts, state.balance, peerName, onPick = {
                giftSheet = false
                onSendGift(it)
            }, onDismiss = { giftSheet = false })
        }
        state.celebratingGift?.let { gift ->
            GiftCelebration(gift, "${giftLabel(gift)} offert à $peerName !", onDismissGift)
        }
        // Cadeaux reçus (pendant l'absence ou à l'instant) : joués un par un, dans l'ordre, après mon propre envoi.
        if (state.celebratingGift == null) {
            state.receivedGifts.firstOrNull()?.let { received ->
                key(received.messageId) {
                    val more = state.receivedGifts.size - 1
                    GiftCelebration(
                        received.gift,
                        "$peerName t'offre : ${giftLabel(received.gift)} !" + if (more > 0) "\n+$more" else "",
                        onNextReceivedGift,
                    )
                }
            }
        }
        viewer?.let { item ->
            if (item.message.kind == DirectMessage.GIFT) {
                val gift = item.message.body
                val caption = if (item.message.sender == myId) "${giftLabel(gift)} offert à $peerName !" else "$peerName t'offre : ${giftLabel(gift)} !"
                key(item.message.id) { GiftCelebration(gift, caption) { viewer = null } }
            } else {
                PhotoViewer(item) { viewer = null }
            }
        }
    }
}

// --- Barre du haut ---------------------------------------------------------------------------------

@Composable
private fun ChatTopBar(
    peer: MemberCard?,
    onBack: () -> Unit,
    onVideoCall: () -> Unit,
    onBlock: () -> Unit,
    onReport: (String) -> Unit,
    onRemoveFriend: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour") }
        MemberAvatar(peer?.username ?: "?", peer?.photoUrl, 44.dp, online = peer?.online == true)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(peer?.username ?: "…", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when (peer?.online) {
                    true -> "En ligne"
                    else -> listOfNotNull(peer?.age?.let { "$it ans" }, peer?.country?.let { com.example.mymatchapp.ui.auth.flag(it) }).joinToString(" · ")
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (peer?.online == true) com.example.mymatchapp.ui.theme.SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (peer?.friend == true) {
            IconButton(onClick = onVideoCall) {
                Icon(Icons.Rounded.Videocam, contentDescription = "Appel vidéo", tint = MatchoPink)
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Plus d'options") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Retirer des amis") },
                    leadingIcon = { Icon(Icons.Rounded.PersonRemove, null) },
                    onClick = { menu = false; confirm = "remove" },
                )
                DropdownMenuItem(
                    text = { Text("Bloquer") },
                    leadingIcon = { Icon(Icons.Rounded.Block, null) },
                    onClick = { menu = false; confirm = "block" },
                )
                DropdownMenuItem(
                    text = { Text("Signaler") },
                    leadingIcon = { Icon(Icons.Rounded.Flag, null) },
                    onClick = { menu = false; confirm = "report" },
                )
            }
        }
    }
    val name = peer?.username ?: "ce membre"
    when (confirm) {
        "remove" -> ConfirmDialog("Retirer $name de tes amis ?", "Vous ne pourrez plus vous écrire.", "Retirer", { confirm = null }) { confirm = null; onRemoveFriend() }
        "block" -> ConfirmDialog("Bloquer $name ?", "Vous ne pourrez plus vous voir, vous écrire ni vous croiser en vidéo.", "Bloquer", { confirm = null }) { confirm = null; onBlock() }
        "report" -> ConfirmDialog("Signaler $name ?", "Notre équipe examinera la conversation. Vous ne vous recroiserez plus.", "Signaler", { confirm = null }) {
            confirm = null
            onReport("Signalement depuis la messagerie")
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(action, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun EmptyChat(peer: MemberCard?, modifier: Modifier = Modifier) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MemberAvatar(peer?.username ?: "?", peer?.photoUrl, 96.dp)
        Text("Dis bonjour à ${peer?.username ?: "ton match"} 👋", style = MaterialTheme.typography.titleLarge)
        Text(
            "Envoie un message, une photo, un vocal… ou un cadeau pour briser la glace.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// --- Bulles ------------------------------------------------------------------------------------------

private val timeFormat get() = SimpleDateFormat("HH:mm", Locale.getDefault())
private val dayFormat get() = SimpleDateFormat("EEEE d MMMM", Locale.FRENCH)

@Composable
private fun DaySeparator(message: DirectMessage, older: DirectMessage?) {
    val at = parseInstant(message.sentAt) ?: return
    val previous = older?.let { parseInstant(it.sentAt) }
    val day = at / 86_400_000
    if (previous != null && previous / 86_400_000 == day) return
    val today = System.currentTimeMillis() / 86_400_000
    val label = when (day) {
        today -> "Aujourd'hui"
        today - 1 -> "Hier"
        else -> dayFormat.format(Date(at)).replaceFirstChar { it.uppercase() }
    }
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
    )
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
    onTogglePlayback: () -> Unit,
    showReceipt: Boolean = false,
) {
    val message = item.message
    val big = 22.dp
    val small = 6.dp
    val shape = if (mine) {
        RoundedCornerShape(big, if (groupedWithOlder) small else big, if (groupedWithNewer) small else big, big)
    } else {
        RoundedCornerShape(if (groupedWithOlder) small else big, big, big, if (groupedWithNewer) small else big)
    }
    Row(
        Modifier.fillMaxWidth().padding(top = if (groupedWithOlder) 0.dp else 6.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!mine) {
            Box(Modifier.size(28.dp)) {
                if (!groupedWithNewer) MemberAvatar(peer?.username ?: "?", peer?.photoUrl, 28.dp, ring = false)
            }
            Spacer(Modifier.width(8.dp))
        }
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start, modifier = Modifier.widthIn(max = 290.dp)) {
            when (message.kind) {
                DirectMessage.PHOTO -> PhotoBubble(item, shape, onOpenPhoto)
                DirectMessage.GIF -> GifBubble(item, shape, onOpenPhoto)
                DirectMessage.VOICE -> VoiceBubble(item, mine, shape, playback, onTogglePlayback)
                DirectMessage.GIFT -> GiftBubble(message, mine, peer, onOpenPhoto)
                else -> TextBubble(message, mine, shape)
            }
            // L'heure reste visible sous chaque message, même dans une suite.
            StatusLine(item, mine, showReceipt, onRetry)
        }
    }
}

@Composable
private fun TextBubble(message: DirectMessage, mine: Boolean, shape: RoundedCornerShape) {
    val background = if (mine) Modifier.background(MatchoGradients.brand(), shape) else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
    Column(background.padding(horizontal = 14.dp, vertical = 10.dp).animateContentSize()) {
        // Texte brut uniquement (aucune interprétation de liens ou de balises).
        Text(message.body, color = if (mine) Color.White else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
        message.translation?.let { translated ->
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Translate, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(4.dp))
                Text("Traduit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            Text(translated, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PhotoBubble(item: ChatItem, shape: RoundedCornerShape, onOpen: () -> Unit) {
    Box(
        Modifier
            .width(220.dp)
            .aspectRatio(3f / 4f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = !item.pending, onClick = onOpen),
        contentAlignment = Alignment.Center,
    ) {
        val local = item.localBytes
        if (local != null) {
            val bitmap = remember(local) { BitmapFactory.decodeByteArray(local, 0, local.size)?.asImageBitmap() }
            bitmap?.let { Image(it, "Photo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        } else {
            PrivateImage(item.message.body, "Photo", Modifier.fillMaxSize(), maxSide = 720) {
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
private fun GifBubble(item: ChatItem, shape: RoundedCornerShape, onOpen: () -> Unit) {
    Box(
        Modifier
            .width(220.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = !item.pending, onClick = onOpen),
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
private fun VoiceBubble(item: ChatItem, mine: Boolean, shape: RoundedCornerShape, playback: VoicePlayback?, onToggle: () -> Unit) {
    val bars = remember(item.message.id, item.localBytes) {
        item.localBytes?.let { VoiceRecorder.waveform(it, 28) }
            ?: kotlin.random.Random(item.message.id).let { r -> List(28) { 0.2f + r.nextFloat() * 0.8f } }
    }
    val progress by animateFloatAsState(playback?.progress ?: 0f, label = "voiceProgress")
    val content = if (mine) Color.White else MaterialTheme.colorScheme.onSurface
    val dim = content.copy(alpha = 0.35f)
    val background = if (mine) Modifier.background(MatchoGradients.brand(), shape) else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
    Row(background.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(onClick = onToggle, enabled = !item.pending, shape = CircleShape, color = content.copy(alpha = 0.18f), modifier = Modifier.size(40.dp)) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedContent(playback != null, transitionSpec = { scaleIn() togetherWith scaleOut() }, label = "play") { playing ->
                    if (playing && playback?.loading == true) {
                        LoadingIndicator(Modifier.size(24.dp), color = content)
                    } else {
                        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Écouter", tint = content)
                    }
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Canvas(Modifier.width(150.dp).height(32.dp)) {
            val gap = 2.dp.toPx()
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
        item.localBytes?.let {
            Spacer(Modifier.width(8.dp))
            Text("${VoiceRecorder.durationSeconds(it)}″", color = content, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun GiftBubble(message: DirectMessage, mine: Boolean, peer: MemberCard?, onReplay: () -> Unit) {
    // Appui : rejoue l'animation plein écran du cadeau.
    Surface(onClick = onReplay, shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            GiftVisual(message.body, 96.dp)
            Text(
                if (mine) "Tu as offert : ${giftLabel(message.body)}" else "${peer?.username ?: "On"} t'offre : ${giftLabel(message.body)}",
                style = MaterialTheme.typography.labelLarge,
            )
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
                Text("Échec · Réessayer", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
            item.pending -> Icon(Icons.Rounded.Schedule, "Envoi en cours", Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                val time = parseInstant(item.message.sentAt)?.let { timeFormat.format(Date(it)) }.orEmpty()
                val seen = when {
                    !mine || !showReceipt -> ""
                    item.message.readAt != null -> " · Vu"
                    else -> " · Envoyé"
                }
                Text(time + seen, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// --- Zone de saisie ------------------------------------------------------------------------------------

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Composer(
    input: TextFieldState,
    recording: Boolean,
    level: Float,
    recordingMs: Long,
    onSend: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickGif: () -> Unit,
    onReceiveMedia: (android.net.Uri) -> Unit,
    onGift: () -> Unit,
    onStartRecording: () -> Unit,
    onFinishRecording: () -> Unit,
    onCancelRecording: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val hasText = input.text.isNotBlank()
    AnimatedContent(
        recording,
        transitionSpec = { (fadeIn() + slideInHorizontally { it / 4 }) togetherWith fadeOut() },
        label = "composer",
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
    ) { isRecording ->
        if (isRecording) {
            RecordingBar(level, recordingMs, onCancel = onCancelRecording, onSend = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onFinishRecording()
            })
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                IconButton(onClick = onPickPhoto) { Icon(Icons.Rounded.Image, "Envoyer une photo", tint = MaterialTheme.colorScheme.primary) }
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp)) {
                        Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                            if (input.text.isEmpty()) {
                                Text("Message…", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                            }
                            BasicTextField(
                                state = input,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(MatchoPink),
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
                        IconButton(onClick = onPickGif) { Icon(Icons.Rounded.Gif, "Envoyer un GIF", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp)) }
                        IconButton(onClick = onGift) { GiftIcon(Modifier.size(22.dp)) }
                    }
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MatchoGradients.brand())
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            if (hasText) onSend() else onStartRecording()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(hasText, transitionSpec = { scaleIn() + fadeIn() togetherWith scaleOut() + fadeOut() }, label = "sendMic") { text ->
                        Icon(
                            if (text) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Mic,
                            contentDescription = if (text) "Envoyer" else "Enregistrer un vocal",
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingBar(level: Float, elapsedMs: Long, onCancel: () -> Unit, onSend: () -> Unit) {
    val animatedLevel by animateFloatAsState(level, label = "level")
    val history = remember { ArrayDeque<Float>() }
    if (history.size >= 40) history.removeFirst()
    history.addLast(animatedLevel)
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel) { Icon(Icons.Rounded.Delete, "Annuler l'enregistrement", tint = MaterialTheme.colorScheme.error) }
            Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error.copy(alpha = 0.4f + animatedLevel * 0.6f)))
            Spacer(Modifier.width(8.dp))
            val seconds = elapsedMs / 1000
            Text("%d:%02d".format(seconds / 60, seconds % 60), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.width(12.dp))
            val color = MatchoPink
            Canvas(Modifier.weight(1f).height(32.dp)) {
                val bars = history.toList()
                val w = size.width / 40f
                bars.forEachIndexed { i, amp ->
                    val h = size.height * (0.12f + amp * 0.88f)
                    drawRoundRect(color, Offset(i * w, (size.height - h) / 2), Size(w * 0.6f, h), CornerRadius(w))
                }
            }
            Text(
                "${VoiceRecorder.MAX_SECONDS - seconds}s",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(MatchoGradients.brand()).clickable(onClick = onSend),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.Send, "Envoyer le vocal", tint = Color.White) }
        }
    }
}

// --- Visionneuse plein écran -------------------------------------------------------------------------

@Composable
private fun PhotoViewer(item: ChatItem, onDismiss: () -> Unit) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onDismiss)) {
            val local = item.localBytes
            if (item.message.kind == DirectMessage.GIF) {
                AnimatedGif(item.message.body.takeIf { it.isNotEmpty() }, local, "GIF", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) {
                    LoadingIndicator(color = Color.White)
                }
            } else if (local != null) {
                val bitmap = remember(local) { BitmapFactory.decodeByteArray(local, 0, local.size)?.asImageBitmap() }
                bitmap?.let { Image(it, "Photo", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            } else {
                PrivateImage(item.message.body, "Photo", Modifier.fillMaxSize(), maxSide = 1600, contentScale = ContentScale.Fit) {
                    LoadingIndicator(color = Color.White)
                }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(24.dp)) {
                Icon(Icons.Rounded.Close, "Fermer", tint = Color.White)
            }
        }
    }
}

// --- Preview ------------------------------------------------------------------------------------------

@Preview(showSystemUi = true)
@Composable
private fun ChatPreview() {
    val me = 1L
    val peer = MemberCard(2, "alice", age = 25, country = "FR", friend = true, online = true)
    fun msg(id: Long, from: Long, body: String, kind: String = DirectMessage.TEXT) =
        ChatItem(DirectMessage(id, from, if (from == me) 2 else 1, body, sentAt = "2026-12-16T20:${10 + id}:00Z", kind = kind))
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground(intensity = 0.6f)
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
                onBack = {}, onSend = {}, onPickPhoto = {}, onPickGif = {}, onReceiveMedia = {}, onStartRecording = {}, onFinishRecording = {}, onCancelRecording = {},
                onSendGift = {}, onDismissGift = {}, onNextReceivedGift = {}, onRetry = {}, onTogglePlayback = {}, onLoadOlder = {}, onClearError = {},
                onVideoCall = {}, onBlock = {}, onReport = {}, onRemoveFriend = {},
            )
        }
    }
}
