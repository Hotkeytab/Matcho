package com.example.mymatchapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.ui.call.IncomingCallOverlay
import com.example.mymatchapp.ui.chat.ChatTopBar
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import com.example.mymatchapp.ui.video.VideoContent
import com.example.mymatchapp.ui.video.VideoPhase
import com.example.mymatchapp.ui.video.VideoUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Appel vocal entre amis : écrans seuls, sans serveur, micro ni caméra (test synthétique). */
class VoiceCallTest {
    @get:Rule val compose = createComposeRule()

    private val friend = MemberCard(7, "lina", friend = true, online = true)

    @Test fun chatOffersVoiceAndVideoCalls() {
        var voice = 0
        var video = 0
        compose.setContent {
            MyMatchappTheme {
                ChatTopBar(friend, canWrite = true, onBack = {}, onVideoCall = { video++ }, onBlock = {}, onReport = {},
                    onRemoveFriend = {}, onVoiceCall = { voice++ })
            }
        }
        compose.onNodeWithContentDescription("Appel vocal").performClick()
        compose.onNodeWithContentDescription("Appel vidéo").performClick()
        compose.runOnIdle {
            assertEquals(1, voice)
            assertEquals(1, video)
        }
    }

    @Test fun incomingVoiceCallSaysSo() {
        compose.setContent {
            MyMatchappTheme { IncomingCallOverlay(friend, onAccept = {}, onDecline = {}, voice = true) }
        }
        compose.onNodeWithText("t'appelle (appel vocal)").assertIsDisplayed()
    }

    @Test fun voiceCallShowsAvatarSpeakerAndNoSelfPreview() {
        val state = mutableStateOf(
            VideoUiState(phase = VideoPhase.InCall, room = "r", peer = friend, memberId = 7, direct = true,
                voice = true, cameraOn = false, speakerOn = false, peerCameraOn = false),
        )
        var speaker = 0
        var camera = 0
        compose.setContent {
            MyMatchappTheme {
                VideoContent(
                    state = state.value,
                    localVideo = { mod, _ -> Box(mod.background(Color.Red).testTag("self")) },
                    remoteVideo = { mod -> Box(mod.fillMaxSize().testTag("remote")) },
                    onSkip = {}, onLike = {}, onReport = {}, onToggleMic = {},
                    onToggleCamera = { camera++ }, onSwitchCamera = {}, onRetry = {}, onClearNotice = {},
                    onDismissCelebration = {}, onExit = {}, onToggleSpeaker = { speaker++ },
                )
            }
        }
        compose.onNodeWithText("Appel vocal", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("self").assertDoesNotExist()
        compose.onNodeWithTag("remote").assertDoesNotExist()
        compose.onNodeWithContentDescription("Changer de caméra").assertDoesNotExist()
        compose.onNodeWithContentDescription("Activer le haut-parleur").performClick()
        compose.onNodeWithContentDescription("Activer la caméra").performClick()
        compose.runOnIdle {
            assertEquals(1, speaker)
            assertEquals(1, camera)
            // L'ami allume sa caméra et moi aussi : vidéo plein écran et vignette.
            state.value = state.value.copy(peerCameraOn = true, cameraOn = true, speakerOn = true)
        }
        compose.onNodeWithTag("remote").assertExists()
        compose.onNodeWithTag("self").assertExists()
        compose.onNodeWithContentDescription("Haut-parleur activé").assertExists()
    }
}
