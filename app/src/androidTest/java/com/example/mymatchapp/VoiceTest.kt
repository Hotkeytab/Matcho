package com.example.mymatchapp

import android.media.MediaPlayer
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.example.mymatchapp.data.media.VoiceRecorder
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.ui.chat.*
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class VoiceTest {
    @get:Rule val compose = createComposeRule()
    private var sent = 0
    private var cancelled = 0

    private fun chat() {
        compose.setContent {
            var recording by remember { mutableStateOf(false) }
            var reply by remember { mutableStateOf<Long?>(null) }
            var paused by remember { mutableStateOf(false) }
            MyMatchappTheme {
                ChatContent(
                    state = ChatUiState(loading = false, recording = recording, recordingPaused = paused, replyTo = reply,
                        items = listOf(ChatItem(DirectMessage(7, 2, 1, "Bonjour")))),
                    onReply = { reply = it },
                    myId = 1, recordingLevel = .5f, recordingMs = 2500,
                    onStartRecording = { recording = true },
                    onPauseVoice = { paused = !paused },
                    onFinishRecording = { sent++; recording = false },
                    onCancelRecording = { cancelled++; recording = false },
                    onChange = { _, _ -> }, onReact = { _, _ -> }, onBack = {}, onSend = {},
                    onPickPhoto = {}, onReceiveMedia = {}, onSendGift = {},
                    onDismissGift = {}, onNextReceivedGift = {}, onRetry = {}, onTogglePlayback = {},
                    onLoadOlder = {}, onClearError = {}, onVideoCall = {}, onBlock = {},
                    onReport = {}, onRemoveFriend = {},
                )
            }
        }
    }

    private fun mic() = compose.onNodeWithContentDescription("Enregistrer un vocal")

    @Test fun releaseAfterRecompositionSendsOnce() {
        chat()
        mic().performTouchInput { down(center) }
        compose.onNodeWithContentDescription("Envoyer le vocal").performTouchInput { advanceEventTime(900); up() }
        compose.runOnIdle { assertEquals(1, sent); assertEquals(0, cancelled) }
    }

    @Test fun cancelLeftAndLockUp() {
        chat()
        mic().performTouchInput { swipe(center,center - Offset(width * 2f,0f),700) }
        compose.runOnIdle { assertEquals(1, cancelled); assertEquals(0, sent) }
        mic().performTouchInput { swipe(center,center - Offset(0f,height * 2f),700) }
        compose.onNodeWithContentDescription("Suspendre l’enregistrement").performClick()
        compose.onNodeWithContentDescription("Reprendre l’enregistrement").performClick()
        compose.runOnIdle { assertEquals(0, sent) }
        compose.onNodeWithContentDescription("Envoyer le vocal").performClick()
        compose.runOnIdle { assertEquals(1, sent) }
    }

    @Test fun tapThenDiscard() {
        chat()
        mic().performTouchInput { click() }
        compose.onNodeWithContentDescription("Annuler l'enregistrement").performClick()
        compose.runOnIdle { assertEquals(1, cancelled); assertEquals(0, sent) }
    }

    @Test fun replyFromLongPressAndCancel() {
        chat()
        compose.onNodeWithText("Bonjour").performTouchInput { longClick() }
        compose.onNodeWithText("Répondre").performClick()
        compose.onNodeWithContentDescription("Annuler la réponse").performClick()
        compose.onNodeWithContentDescription("Annuler la réponse").assertDoesNotExist()
    }

    @Test fun memorySourcePlaysSyntheticPcm() {
        val wav = VoiceRecorder.wav(ByteArray(VoiceRecorder.SAMPLE_RATE * 6))
        val player = MediaPlayer()
        try {
            player.setDataSource(VoiceSource(wav))
            player.prepare()
            assertEquals(3000, player.duration)
            player.start()
            player.pause()
            assertFalse(player.isPlaying)
            player.seekTo(500)
            player.playbackParams = player.playbackParams.setSpeed(1.5f)
            player.start()
            assertEquals(1.5f, player.playbackParams.speed, .01f)
            player.playbackParams = player.playbackParams.setSpeed(2f)
            assertEquals(2f, player.playbackParams.speed, .01f)
        } finally { player.release() }
    }
}
