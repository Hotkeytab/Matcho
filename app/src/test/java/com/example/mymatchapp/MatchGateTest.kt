package com.example.mymatchapp

import com.example.mymatchapp.data.video.FrameGate
import com.example.mymatchapp.data.video.RemoteCheck
import com.example.mymatchapp.data.video.Verdict
import com.example.mymatchapp.data.video.classify
import com.example.mymatchapp.ui.video.VideoPhase
import com.example.mymatchapp.ui.video.VideoUiState
import com.example.mymatchapp.ui.video.canReveal
import org.junit.Assert.*
import org.junit.Test

class MatchGateTest {
    private val match = VideoUiState(room = "B", phase = VideoPhase.Matched)
    private val clear = RemoteCheck("B", Verdict.Clear)

    @Test fun neverOpenOnPreviousRoomOrBeforeArrival() {
        assertFalse(match.canReveal("A", "B", Verdict.Clear, clear))
        assertFalse(match.canReveal("B", null, Verdict.Clear, clear))
        assertFalse(match.canReveal("B", "A", Verdict.Clear, clear))
        assertFalse(match.canReveal("B", "B", Verdict.Clear, clear.copy(room = "A")))
        assertFalse(match.canReveal("B", "B", Verdict.Clear, null))
        assertTrue(match.canReveal("B", "B", Verdict.Clear, clear))
    }

    @Test fun bothStreamsMustPass() {
        for (verdict in Verdict.entries - Verdict.Clear) {
            assertFalse(match.canReveal("B", "B", verdict, clear))
            assertFalse(match.canReveal("B", "B", Verdict.Clear, clear.copy(verdict = verdict)))
        }
        assertFalse(match.copy(cameraOn = false).canReveal("B", "B", Verdict.Clear, clear))
        assertFalse(match.copy(phase = VideoPhase.Protected).canReveal("B", "B", Verdict.Clear, clear))
    }

    @Test fun directCallsStillRequireConnection() {
        val friend = match.copy(direct = true)
        assertFalse(friend.canReveal(null, null, Verdict.Checking, null))
        assertTrue(friend.canReveal("B", null, Verdict.Checking, null))
    }

    @Test fun localAlertNeverSendsSuspiciousFramesAndRecoversAutomatically() {
        val gate = FrameGate(local = true)
        repeat(2) { assertFalse(gate.accept(Verdict.Clear)) }
        assertTrue(gate.accept(Verdict.Clear))
        repeat(5) { assertFalse(gate.accept(Verdict.Sensitive)) }
        assertEquals(Verdict.Sensitive, gate.status)
        assertFalse(gate.terminal)
        repeat(2) { assertFalse(gate.accept(Verdict.Clear)) }
        assertFalse(gate.accept(Verdict.FaceMissing))
        repeat(2) { assertFalse(gate.accept(Verdict.Clear)) }
        assertTrue(gate.accept(Verdict.Clear))
        assertEquals(Verdict.Clear, gate.status)
    }

    @Test fun remoteAlertAndAnalysisFailureRemainTerminal() {
        for (local in listOf(false, true)) {
            val gate = FrameGate(local)
            assertFalse(gate.accept(if (local) Verdict.Unavailable else Verdict.Sensitive))
            assertTrue(gate.terminal)
            repeat(5) { assertFalse(gate.accept(Verdict.Clear)) }
        }
    }

    @Test fun darkStartupFrameIsHiddenWithoutTriggeringSensitiveAlert() {
        val gate = FrameGate(local = true)
        assertFalse(gate.accept(classify(floatArrayOf(0f, 0f, 0f, 1f, 0f), 16)))
        assertEquals(Verdict.Dark, gate.status)
    }

    @Test fun rejectExplicitOrInvalidOutputs() {
        val neutral = floatArrayOf(0f, 0f, 1f, 0f, 0f)
        assertEquals(Verdict.Clear, classify(neutral, 100))
        assertEquals(Verdict.Dark, classify(neutral, 20))
        assertEquals(Verdict.Sensitive, classify(floatArrayOf(0f, .1f, .25f, .6f, .05f), 120))
        assertEquals(Verdict.Unavailable, classify(floatArrayOf(Float.NaN, 0f, 1f, 0f, 0f), 90))
        assertEquals(Verdict.Unavailable, classify(FloatArray(5), 120))
        assertEquals(Verdict.Unavailable, classify(FloatArray(4), 120))
    }
}
