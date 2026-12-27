package com.example.mymatchapp.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.ui.theme.MatchoGradients
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R

/** Reste dans la composition pendant le remplacement de la zone de saisie par le chronomètre. */
@Composable
internal fun VoiceAction(
    recording: Boolean, start: () -> Unit, send: () -> Unit, cancel: () -> Unit,
    holding: (Boolean) -> Unit,
) {
    val active by rememberUpdatedState(recording)
    val begin by rememberUpdatedState(start)
    val finish by rememberUpdatedState(send)
    val discard by rememberUpdatedState(cancel)
    val held by rememberUpdatedState(holding)
    val haptic = LocalHapticFeedback.current
    val label = stringResource(if (recording) R.string.voice_send else R.string.voice_record)
    Box(
        Modifier.size(48.dp).background(MatchoGradients.brand(), CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick(label) { if (active) finish() else begin(); true }
            }
            .pointerInput(Unit) {
                val cancelDistance = 72.dp.toPx()
                val lockDistance = 56.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val wasRecording = active
                    var handled = false
                    try {
                        if (!wasRecording) {
                            held(true)
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            begin()
                        }
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed || event.changes.size > 1) break
                            val delta = change.position - down.position
                            change.consume()
                            when {
                                wasRecording -> {
                                    if (!change.pressed) {
                                        if (change.position.x in 0f..size.width.toFloat() &&
                                            change.position.y in 0f..size.height.toFloat() && active) finish()
                                        break
                                    }
                                }
                                delta.x <= -cancelDistance -> {
                                    discard()
                                    handled = true
                                    break
                                }
                                delta.y <= -lockDistance -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                    handled = true
                                    break
                                }
                                !change.pressed -> {
                                    // Un appui bref conserve le mode mains libres accessible.
                                    if (change.uptimeMillis - down.uptimeMillis >= 300) finish()
                                    handled = true
                                    break
                                }
                            }
                        }
                    } finally {
                        held(false)
                        if (!wasRecording && !handled) discard()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (recording) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Mic, null, tint = Color.White)
    }
}
