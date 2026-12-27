package com.example.mymatchapp.ui.selfie

import kotlin.math.abs
import androidx.annotation.StringRes
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

internal enum class Gesture(@param:StringRes private val text: Int) {
    LEFT(R.string.gesture_left),
    RIGHT(R.string.gesture_right),
    SMILE(R.string.gesture_smile),
    BLINK(R.string.gesture_blink);

    val instruction: String get() = AppText.get(text)
}

internal data class Pose(val track: Int, val yaw: Float, val eyes: Float, val smile: Float)

/** Chaque geste part d'une position neutre et demande plusieurs observations. */
internal class GestureCheck(val gesture: Gesture) {
    private var track: Int? = null
    private var neutral = 0
    private var held = 0
    private var closed = false
    val hint get() = when {
        neutral < 3 -> AppText.get(R.string.selfie_look_neutral)
        closed -> AppText.get(R.string.gesture_reopen)
        else -> gesture.instruction
    }

    fun observe(face: Pose?): Boolean {
        if (face == null || face.track != track) {
            neutral = 0
            held = 0
            closed = false
            track = face?.track
        }
        face ?: return false
        val front = abs(face.yaw) < 12f
        if (neutral < 3) {
            neutral = if (front && face.eyes > .65f && face.smile in 0f..0.55f) neutral + 1 else 0
            return false
        }
        val matches = when (gesture) {
            Gesture.LEFT -> face.yaw > 21f
            Gesture.RIGHT -> face.yaw < -21f
            Gesture.SMILE -> front && face.smile > .8f
            Gesture.BLINK -> {
                if (front && face.eyes in 0f..0.25f) closed = true
                closed && front && face.eyes > .65f
            }
        }
        held = if (matches) held + 1 else 0
        return held >= 2
    }
}
