package com.example.mymatchapp.ui.selfie

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.mymatchapp.MatchoApplication
import com.example.mymatchapp.data.api.ApiException
import com.example.mymatchapp.data.api.SelfieStep
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.webrtc.SurfaceViewRenderer
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

@Composable
internal fun SelfieScreen(owner: Long, onBack: () -> Unit, onPassed: () -> Unit, modifier: Modifier,
    hasPhoto: Boolean = false, photoMatched: Boolean = false, onAddPhoto: () -> Unit = onBack,
) {
    val context = LocalContext.current
    val api = (context.applicationContext as MatchoApplication).api
    val scope = rememberCoroutineScope()
    var consent by remember(owner, hasPhoto) { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var running by remember(owner) { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var success by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) running = true else error = AppText.get(R.string.selfie_allow_camera)
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.selfie_title), style = MaterialTheme.typography.headlineMedium)
        if (!hasPhoto) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.selfie_photo_required), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.selfie_photo_required_body))
                    Button(onClick = onAddPhoto, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.selfie_open_profile)) }
                }
            }
        } else if (running) {
            val signals = remember { Channel<Unit>(Channel.CONFLATED) }
            var check by remember { mutableStateOf<GestureCheck?>(null) }
            var hint by remember { mutableStateOf(AppText.get(R.string.selfie_preparing)) }
            var participant by remember { mutableStateOf<Int?>(null) }
            var index by remember { mutableIntStateOf(0) }
            val portraits = remember { Channel<LivePortrait>(Channel.RENDEZVOUS) }
            var waiting by remember { mutableStateOf(false) }
            val view = remember { SurfaceViewRenderer(context) }
            fun stop(reason: String) {
                running = false
                error = reason
            }
            AndroidView(factory = { view }, modifier = Modifier.fillMaxWidth().height(300.dp))
            if (index > 0) Text(stringResource(R.string.selfie_gesture_n, index), color = MaterialTheme.colorScheme.primary)
            Text(hint, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            LifecycleResumeEffect(view) {
                val camera = SelfieCamera(view, { pose, message ->
                    if (participant != null && pose != null && participant != pose.track) {
                        stop(AppText.get(R.string.selfie_tracking_changed))
                    } else check?.let { current ->
                        if (current.observe(pose)) {
                            participant = pose?.track
                            check = null
                            hint = AppText.get(R.string.selfie_gesture_detected)
                            signals.trySend(Unit)
                        } else hint = message ?: current.hint
                    }
                }, { stop(AppText.get(R.string.selfie_camera_unavailable)) },
                    portrait = { pose, raw ->
                        if (pose.track == participant && portraits.trySend(raw).isSuccess) waiting = false
                    },
                    wantsPortrait = { consent && waiting && running },
                )
                try { camera.start() } catch (_: Exception) { stop(AppText.get(R.string.selfie_front_unavailable)) }
                onPauseOrDispose {
                    if (running) stop(AppText.get(R.string.selfie_interrupted))
                    camera.close()
                }
            }
            LaunchedEffect(owner) {
                var matcher: PhotoMatch? = null
                try {
                    withTimeout(90_000) {
                        var step: SelfieStep = api.selfie(owner, null, consent)
                        if (consent) {
                            if (!step.compare) throw PhotoProblem(AppText.get(R.string.selfie_server_incompatible))
                            hint = AppText.get(R.string.selfie_analyzing_photo)
                            val photo = api.profileForComparison(owner)
                            try {
                                withContext(Dispatchers.Default) {
                                    try {
                                        matcher = PhotoMatch(context.applicationContext)
                                        matcher!!.prepare(photo)
                                    } catch (e: PhotoProblem) { throw e }
                                    catch (_: Exception) { throw PhotoProblem(AppText.get(R.string.selfie_local_analysis_unavailable)) }
                                }
                            } finally { photo.fill(0) }
                        }
                        for (number in 1..4) {
                            require(!step.done && step.index == number && step.nonce != null)
                            index = number
                            check = GestureCheck(Gesture.valueOf(requireNotNull(step.gesture)))
                            hint = check!!.hint
                            signals.receive()
                            if (number == 4 && consent) {
                                val engine = checkNotNull(matcher)
                                repeat(2) {
                                    hint = AppText.get(R.string.selfie_look_neutral)
                                    waiting = true
                                    val portrait = portraits.receive()
                                    hint = AppText.get(R.string.selfie_comparing)
                                    val match = try {
                                        withContext(Dispatchers.Default) { engine.matches(portrait) }
                                    } catch (e: CancellationException) { throw e }
                                    catch (e: PhotoProblem) { throw e }
                                    catch (_: Exception) { throw PhotoProblem(AppText.get(R.string.selfie_compare_unavailable)) }
                                    finally { portrait.pixels.fill(0) }
                                    if (!match) throw PhotoProblem(AppText.get(R.string.selfie_no_match))
                                    delay(200)
                                }
                                step = step.copy(matched = true)
                            }
                            ensureActive()
                            step = api.selfie(owner, step)
                        }
                        require(step.done && (!consent || step.matched))
                        running = false
                        success = true
                        onPassed()
                    }
                } catch (e: PhotoProblem) {
                    stop(e.explanation)
                } catch (_: TimeoutCancellationException) {
                    stop(AppText.get(R.string.selfie_timeout))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiException) {
                    stop(when (e.code) {
                        404, 412 -> AppText.get(R.string.selfie_add_photo_first)
                        429 -> AppText.get(R.string.selfie_too_many)
                        409, 410 -> AppText.get(R.string.selfie_expired)
                        else -> AppText.get(R.string.selfie_server_failed)
                    })
                } catch (_: Exception) {
                    stop(AppText.get(R.string.selfie_connection_lost))
                } finally {
                    portraits.cancel()
                    matcher?.close()
                }
            }
        } else if (success) {
            Text(stringResource(if (consent) R.string.selfie_photo_verified else R.string.selfie_verified), style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.selfie_success_body))
        } else if (photoMatched) {
            Text(stringResource(R.string.selfie_photo_verified), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.selfie_badge_body))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            OutlinedButton(enabled = !removing, onClick = {
                removing = true
                scope.launch {
                    try {
                        api.removePhotoBadge(owner)
                        onPassed()
                        onBack()
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = AppText.get(R.string.selfie_remove_failed) }
                    finally { removing = false }
                }
            }) { Text(stringResource(R.string.selfie_remove_badge)) }
        } else {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.selfie_4_gestures), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.selfie_setup))
                    Text(stringResource(R.string.selfie_local_only))
                    Text(stringResource(R.string.selfie_server_steps))
                    HorizontalDivider()
                    Text(stringResource(R.string.selfie_optional_photo), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.selfie_compare_body))
                    Text(stringResource(R.string.selfie_error_possible))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = consent, onCheckedChange = { consent = it })
                        Text(stringResource(R.string.selfie_consent))
                    }
                    Text(stringResource(R.string.selfie_redo_if_change))
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = {
                error = null
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
                    running = true else permission.launch(Manifest.permission.CAMERA)
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(if (consent) R.string.selfie_start_compare else if (error == null) R.string.selfie_start else R.string.action_retry)) }
        }
        TextButton(onClick = onBack) { Text(stringResource(if (running) R.string.action_cancel else R.string.action_back)) }
    }
}
