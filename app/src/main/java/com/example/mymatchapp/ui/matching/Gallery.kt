package com.example.mymatchapp.ui.matching

import com.example.mymatchapp.ui.i18n.AppText
import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.ui.components.surfaceEdge
import android.content.Context
import com.example.mymatchapp.ui.astral.PhotoGreeting
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.MatchoApplication
import com.example.mymatchapp.data.api.*
import com.example.mymatchapp.data.media.PhotoCompressor
import com.example.mymatchapp.data.video.FrameSafety
import com.example.mymatchapp.data.video.Verdict
import com.example.mymatchapp.ui.auth.toUserMessage
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.util.UUID

@Composable
internal fun discovery(owner: Long): Discovery {
    val app = LocalContext.current.applicationContext as MatchoApplication
    return remember(owner, app) { Discovery(app.api, owner) }
}

@Composable
internal fun ContactSearch(owner: Long, onSent: () -> Unit) {
    val api = discovery(owner)
    val scope = rememberCoroutineScope()
    var input by rememberSaveable(owner) { mutableStateOf("") }
    var result by remember { mutableStateOf<ContactResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun submit(invite: Boolean) {
        if (busy) return
        val code = contactCode(input)
        if (code == null) {
            error = AppText.get(R.string.contact_code_invalid)
            return
        }
        busy = true
        error = null
        scope.launch {
            try {
                if (invite) {
                    api.invite(code)
                    result = result?.copy(relation = "SENT")
                    onSent()
                } else result = api.find(code)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                result = null
                error = when ((e as? ApiException)?.code) {
                    404 -> AppText.get(R.string.contact_not_found)
                    409 -> AppText.get(R.string.contact_check_requests)
                    else -> e.toUserMessage()
                }
            } finally { busy = false }
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        OutlinedTextField(
            value = input, onValueChange = { input = it.take(18); result = null; error = null },
            modifier = Modifier.fillMaxWidth(), singleLine = true, readOnly = busy,
            shape = RoundedCornerShape(24.dp), placeholder = { Text(stringResource(R.string.contact_search_hint)) },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { submit(false) }),
            trailingIcon = {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp))
                else IconButton(onClick = { submit(false) }) { Icon(Icons.Rounded.Search, stringResource(R.string.action_search)) }
            },
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        result?.let { hit ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(hit.username, Modifier.weight(1f), maxLines = 1)
                when (hit.relation) {
                    "NONE" -> TextButton(enabled = !busy, onClick = { submit(true) }) { Text(stringResource(R.string.contact_invite)) }
                    "FRIEND" -> Text(stringResource(R.string.contact_friends))
                    "INCOMING" -> Text(stringResource(R.string.contact_incoming))
                    else -> Text(stringResource(R.string.contact_sent))
                }
            }
        }
    }
}

private suspend fun allowed(context: Context, bitmap: Bitmap): Boolean = withContext(Dispatchers.Default) {
    try {
        val filter = FrameSafety(context.applicationContext)
        try { filter.checkStill(bitmap) == Verdict.Clear } finally { filter.close() }
    } catch (e: CancellationException) { throw e }
    catch (_: Exception) { false }
    catch (_: LinkageError) { false }
}

@Composable
internal fun GalleryPicture(photo: GalleryImage, modifier: Modifier, fit: Boolean = false, onReady: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val current by rememberUpdatedState(onReady)
    val images = (context.applicationContext as MatchoApplication).images
    var image by remember(photo.id) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(photo.id) { mutableStateOf(false) }
    LaunchedEffect(photo.id) {
        images.invalidate(photo.path)
        val bitmap = images.load(photo.path, 960)
        if (bitmap != null && allowed(context, bitmap)) image = bitmap else failed = true
        current(image != null)
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        image?.let {
            Image(it.asImageBitmap(), stringResource(R.string.gallery_photo), Modifier.fillMaxSize(), contentScale = if (fit) ContentScale.Fit else ContentScale.Crop)
        } ?: if (failed) Text(stringResource(R.string.gallery_photo_unavailable), style = MaterialTheme.typography.labelSmall)
            else CircularProgressIndicator(Modifier.size(24.dp))
    }
}

@Composable
internal fun MatchingVisibility(
    active: Boolean, pending: Boolean?, enabled: Boolean, onChange: (Boolean) -> Unit,
) {
    val accent by animateColorAsState(
        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        tween(320), label = "couleur de visibilité")
    val background by animateColorAsState(
        if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        tween(320), label = "fond de visibilité")
    val label = when (pending) {
        true -> stringResource(R.string.matching_turning_on)
        false -> stringResource(R.string.matching_turning_off)
        null -> if (active) stringResource(R.string.matching_on) else stringResource(R.string.matching_off)
    }
    Surface(color = background, border = surfaceEdge(), shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()
        .semantics { stateDescription = label; liveRegion = LiveRegionMode.Polite }
        .toggleable(active, enabled = enabled && pending == null, role = Role.Switch, onValueChange = onChange)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AnimatedContent(active, label = "visibilité") { shown ->
                Icon(if (shown) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, null, tint = accent)
            }
            Column(Modifier.weight(1f)) {
                AnimatedContent(label, transitionSpec = {
                    (fadeIn() + slideInVertically { it / 2 }) togetherWith
                        (fadeOut() + slideOutVertically { -it / 2 })
                }, label = "état du Matching") { text ->
                    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                }
                Text(if (active) stringResource(R.string.matching_visible_body) else stringResource(R.string.matching_hidden_body),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = active, onCheckedChange = null, enabled = enabled && pending == null,
                thumbContent = {
                    if (pending != null) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Icon(if (active) Icons.Rounded.Check else Icons.Rounded.Close, null, Modifier.size(16.dp))
                })
        }
    }
}

@Composable
internal fun ProfileGallery(me: Me, photoVersion: Int, onCard: (DatingCard) -> Unit) {
    if (androidx.compose.ui.platform.LocalInspectionMode.current) {
        MatchingVisibility(active = false, pending = null, enabled = false) {}
        return
    }
    val api = discovery(me.id)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var card by remember(me.id) { mutableStateOf<DatingCard?>(null) }
    var pending by remember { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var viewing by remember(me.id) { mutableStateOf<GalleryImage?>(null) }
    viewing?.let { selected ->
        Dialog(onDismissRequest = { viewing = null }, properties = DialogProperties(usePlatformDefaultWidth = false, securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn)) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                var ready by remember(selected.id) { mutableStateOf(false) }
                GalleryPicture(selected,Modifier.fillMaxSize(),fit=true) { ready = it }
                if (ready) PhotoGreeting()
                FilledTonalIconButton(onClick = { viewing = null },
                    modifier = Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(16.dp)) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.gallery_close_photo))
                }
            }
        }
    }
    var remove by remember { mutableStateOf<GalleryImage?>(null) }
    fun update(action: suspend () -> DatingCard) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try { card = action().also(onCard) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (pending == null) error = if (e is ApiException && e.code == 422)
                    AppText.get(R.string.gallery_refused)
                else e.toUserMessage()
                else {
                    // La requête a pu aboutir même si la réponse a été perdue.
                    val requested = pending
                    try {
                        val latest = api.mine()
                        card = latest.also(onCard)
                        if (latest.published != requested) error = e.toUserMessage()
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) {
                        card = null
                        error = AppText.get(R.string.gallery_visibility_unknown)
                    }
                }
            } finally { busy = false; pending = null }
        }
    }
    LaunchedEffect(me.id, photoVersion, me.selfiePassed, me.photoUrl) {
        snapshotFlow { busy }.first { !it }
        update { api.mine() }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) update {
            val bytes = PhotoCompressor.jpeg(context, uri)
            val photo = bytes?.let { withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(it, 0, it.size) } }
            if (photo == null || !allowed(context, photo)) {
                error = AppText.get(R.string.gallery_photo_rejected_local)
                checkNotNull(card)
            } else {
                val id = UUID.nameUUIDFromBytes(bytes + me.id.toString().toByteArray())
                api.upload(bytes, id)
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (busy && pending == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { update { api.mine() } }) { Text(stringResource(R.string.action_refresh)) }
        }
        card?.let { mine ->
            val hasPhoto = !me.photoUrl.isNullOrBlank()
            val approved = mine.photos.any { it.status == null || it.status == "APPROVED" }
            MatchingVisibility(mine.published, pending,
                enabled = !busy && (mine.published || (hasPhoto && me.videoAllowed && approved)),
            ) { desired ->
                pending = desired
                update { api.publish(desired) }
            }
            Text(when {
                !approved && mine.photos.isNotEmpty() -> stringResource(R.string.gallery_none_approved)
                mine.published -> stringResource(R.string.gallery_only_approved)
                !hasPhoto -> stringResource(R.string.gallery_need_portrait)
                !me.videoAllowed -> stringResource(R.string.gallery_need_checks)
                mine.photos.isEmpty() -> stringResource(R.string.gallery_need_photo)
                else -> stringResource(R.string.gallery_sharing_notice)
            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.gallery_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Text("${mine.photos.size} / 6", style = MaterialTheme.typography.labelLarge)
            }
            if (mine.photos.any { it.status == "PENDING" || it.status == "HIDDEN" }) {
                TextButton(enabled = !busy, onClick = { update { api.mine() } }) { Text(stringResource(R.string.gallery_refresh_check)) }
            }
            Text(stringResource(R.string.gallery_cover_notice),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            repeat(2) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { col ->
                        val index = row * 3 + col
                        val photo = mine.photos.getOrNull(index)
                        Box(Modifier.weight(1f).aspectRatio(.76f)
                            .border(surfaceEdge(), RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center) {
                            if (photo != null) {
                                GalleryPicture(photo, Modifier.fillMaxSize().clickable(onClickLabel = stringResource(R.string.gallery_enlarge)) { viewing = photo })
                                Surface(Modifier.align(Alignment.BottomStart), color = Color.Black.copy(alpha = .7f)) {
                                    val label = when (photo.status) {
                                        "PENDING" -> stringResource(R.string.gallery_pending)
                                        "REJECTED" -> stringResource(R.string.gallery_rejected)
                                        "HIDDEN" -> stringResource(R.string.gallery_hidden)
                                        else -> "♥ ${photo.likes}"
                                    }
                                    Text(label, Modifier.padding(6.dp), color = Color.White)
                                }
                                FilledTonalIconButton(enabled = !busy, modifier = Modifier.align(Alignment.TopEnd),
                                    onClick = { remove = photo }) { Icon(Icons.Rounded.Close, stringResource(R.string.gallery_remove_n, index + 1)) }
                            } else if (index == mine.photos.size) {
                                FilledIconButton(enabled = !busy, onClick = {
                                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }) { Icon(Icons.Rounded.Add, stringResource(R.string.gallery_add)) }
                            } else Text("${index+1}", color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        }
    }
    remove?.let { photo ->
        AlertDialog(onDismissRequest = { remove = null }, title = { Text(stringResource(R.string.gallery_remove_title)) },
            text = { Text(stringResource(R.string.gallery_remove_body)) },
            confirmButton = { TextButton(onClick = { remove = null; update { api.delete(photo) } }) { Text(stringResource(R.string.action_remove)) } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text(stringResource(R.string.action_cancel)) } })
    }
}
