package com.example.mymatchapp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mymatchapp.data.video.*
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import com.example.mymatchapp.ui.video.QualityBadge
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.webrtc.*
import java.util.concurrent.ConcurrentLinkedQueue

class CallQualityTest {
    @get:Rule val compose = createComposeRule()

    @Test fun badgeKeepsDirectionsSeparate() {
        val state = mutableStateOf(CallQuality(StreamQuality.Good, StreamQuality.Poor, 720, 240, 450))
        compose.setContent { MyMatchappTheme { QualityBadge(state.value) } }
        compose.onNodeWithText("Moi").assertIsDisplayed()
        compose.onNodeWithText("En face").assertIsDisplayed()
        compose.onNodeWithText("720p").assertIsDisplayed()
        compose.onNodeWithText("240p").performClick()
        compose.onNodeWithText("La vidéo reçue est dégradée.").assertIsDisplayed()
        compose.onNodeWithText("450 ms", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Fermer").performClick()
        compose.runOnIdle { state.value = CallQuality(reconnecting = true) }
        compose.onNodeWithText("Reconnexion…").assertIsDisplayed()
        compose.onNodeWithText("720p").assertDoesNotExist()
    }

    /** Deux pairs sur le même appareil, sans micro, caméra, serveur ou compte. */
    @Test fun localWebRtcPeersShareOnlyQuality() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
        val factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(SoftwareVideoEncoderFactory())
            .setVideoDecoderFactory(SoftwareVideoDecoderFactory())
            .createPeerConnectionFactory()
        val a = Endpoint(factory, "one")
        val b = Endpoint(factory, "two")
        try {
            withTimeout(20_000) {
                val offer = a.pc.awaitCreate(true)
                a.pc.awaitSetLocal(offer)
                b.pc.awaitSetRemote(offer)
                val answer = b.pc.awaitCreate(false)
                b.pc.awaitSetLocal(answer)
                a.pc.awaitSetRemote(answer)
                while (true) {
                    a.forwardTo(b)
                    b.forwardTo(a)
                    a.monitor.measure(cameraOn = false)
                    val quality = b.monitor.measure(cameraOn = true)
                    if (quality.incoming == StreamQuality.Paused) break
                    delay(150)
                }
                assertEquals(StreamQuality.Paused, a.monitor.measure(false).outgoing)
                for (limit in VideoLimit.entries.reversed()) {
                    assertTrue("Palier refusé : $limit", a.sender.applyLimit(limit))
                    val encoding = a.sender.parameters.encodings.first()
                    assertEquals(limit.fps, encoding.maxFramerate?.toInt())
                    assertEquals(limit.bitrate, encoding.maxBitrateBps)
                    assertEquals(limit.divisor, encoding.scaleResolutionDownBy!!, 0.001)
                }
            }
        } finally {
            a.close()
            b.close()
            factory.dispose()
        }
    }

    private class Endpoint(factory: PeerConnectionFactory, id: String) : PeerConnection.Observer {
        private val ice = ConcurrentLinkedQueue<IceCandidate>()
        private val source = factory.createVideoSource(false)
        private val track = factory.createVideoTrack(id, source)
        val pc = checkNotNull(factory.createPeerConnection(PeerConnection.RTCConfiguration(emptyList()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }, this))
        val sender = pc.addTrack(track, listOf("quality-test"))
        val monitor = QualityMonitor(pc, sender)

        fun forwardTo(other: Endpoint) {
            while (true) other.pc.addIceCandidate(ice.poll() ?: break)
        }

        fun close() {
            monitor.close()
            pc.dispose()
            track.dispose()
            source.dispose()
        }

        override fun onIceCandidate(candidate: IceCandidate) { ice.add(candidate) }
        override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) = Unit
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit
        override fun onAddStream(stream: MediaStream) = Unit
        override fun onRemoveStream(stream: MediaStream) = Unit
        override fun onDataChannel(channel: DataChannel) = Unit
        override fun onRenegotiationNeeded() = Unit
    }
}
