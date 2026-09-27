package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import kotlin.math.PI
import kotlin.math.atan2

/**
 * Turns a finger circling a centre into an unwrapped rotation in degrees: going round
 * twice gives 720, not a jump back from 180 to −180 (SPEC §2 knob).
 */
class Rotation {

    private var lastAngle = 0f

    /** Total rotation since [start], in degrees; clockwise on screen is positive. */
    var total = 0f
        private set

    fun start(x: Float, y: Float, cx: Float, cy: Float) {
        lastAngle = angle(x, y, cx, cy)
        total = 0f
    }

    /** Follows the finger and returns the change since the last call, in degrees. */
    fun move(x: Float, y: Float, cx: Float, cy: Float): Float {
        val a = angle(x, y, cx, cy)
        var d = a - lastAngle
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        lastAngle = a
        total += d
        return d
    }

    companion object {
        /** Screen angle of a point around a centre, in degrees; y grows downward. */
        fun angle(x: Float, y: Float, cx: Float, cy: Float): Float =
            (atan2((y - cy).toDouble(), (x - cx).toDouble()) * 180.0 / PI).toFloat()
    }
}
