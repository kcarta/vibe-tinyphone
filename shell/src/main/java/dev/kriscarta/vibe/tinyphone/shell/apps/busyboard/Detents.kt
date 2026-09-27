package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import kotlin.math.floor

/**
 * Which detent a continuous position sits in, with hysteresis so a finger resting on a
 * boundary doesn't tick back and forth (SPEC §2). Positions are in detent units: detent i
 * spans i − ½ … i + ½. Used by the knob (unbounded), the slider, the zipper and the bolt.
 */
class Detents(private val hysteresis: Float = 0.15f, start: Int = 0) {

    var index: Int = start
        private set

    /**
     * Moves to [position] and returns how many detents were crossed (negative when moving
     * down). The caller walks `old + 1 .. new` (or down) to replay each crossing in order.
     */
    fun update(position: Float): Int {
        val old = index
        while (position > index + 0.5f + hysteresis) index++
        while (position < index - 0.5f - hysteresis) index--
        return index - old
    }

    /** Jumps straight to the detent nearest [position], without reporting crossings. */
    fun reset(position: Float) {
        index = floor(position + 0.5f).toInt()
    }
}
