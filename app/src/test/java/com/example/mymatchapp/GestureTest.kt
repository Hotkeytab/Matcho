package com.example.mymatchapp

import com.example.mymatchapp.ui.selfie.*
import org.junit.Assert.*
import org.junit.Test

class GestureTest {
    @Test fun photoScoreRejectsInvalidOrUnrelatedVectors() {
        val a = FloatArray(256).apply { this[0] = 1f }
        val b = FloatArray(256).apply { this[1] = 1f }
        assertFalse(similar(a, b))
        assertFalse(similar(a, FloatArray(256)))
        assertFalse(similar(a, FloatArray(255)))
        assertFalse(similar(a, FloatArray(256) { Float.NaN }))
        assertTrue(similar(a, a))
        b[0] = .45f
        assertFalse(similar(a, b))
        b[0] = .55f
        assertTrue(similar(a, b))
    }

    private val neutral = Pose(7, 0f, .9f, .1f)

    @Test fun gesturesNeedNeutralAndMultipleFrames() {
        for ((gesture, pose) in listOf(
            Gesture.LEFT to neutral.copy(yaw = 28f),
            Gesture.RIGHT to neutral.copy(yaw = -28f),
            Gesture.SMILE to neutral.copy(smile = .95f)
        )) {
            val check = GestureCheck(gesture)
            repeat(8) { assertFalse(check.observe(pose)) }
            repeat(3) { assertFalse(check.observe(neutral)) }
            assertFalse(check.observe(pose))
            assertTrue(check.observe(pose))
        }
    }

    @Test fun blinkNeedsBothPhasesAndSamePerson() {
        val check = GestureCheck(Gesture.BLINK)
        repeat(5) { assertFalse(check.observe(neutral)) }
        assertFalse(check.observe(neutral.copy(eyes = .1f)))
        repeat(5) { assertFalse(check.observe(neutral.copy(track = 8))) }
        assertFalse(check.observe(null))
        repeat(5) { assertFalse(check.observe(neutral)) }
        assertFalse(check.observe(neutral.copy(eyes = .1f)))
        assertFalse(check.observe(neutral))
        assertTrue(check.observe(neutral))
    }

    @Test fun missingClassificationsAndLostFaceFailClosed() {
        val check = GestureCheck(Gesture.SMILE)
        repeat(4) { assertFalse(check.observe(neutral)) }
        assertFalse(check.observe(null))
        repeat(8) { assertFalse(check.observe(neutral.copy(smile = -1f))) }
        repeat(8) { assertFalse(check.observe(neutral.copy(smile = 1f))) }
    }
}
