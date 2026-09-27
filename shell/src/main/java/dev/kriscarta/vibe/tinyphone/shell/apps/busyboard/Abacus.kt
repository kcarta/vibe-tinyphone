package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign

/**
 * Beads on a rod (SPEC §2): [count] beads on a rod [length] beads long, in order left to
 * right. They slide with friction, bump each other and the ends, and settle. Units are
 * bead widths (and bead widths per second), so the physics is the same at any size.
 * Pure Kotlin, stepped per frame by [AbacusControl] and simulated in JVM tests. Positions
 * are each bead's left edge.
 */
class Abacus(val count: Int, val length: Float) {

    init {
        require(count > 0 && count <= length) { "beads don't fit on the rod" }
    }

    val x = FloatArray(count) { it.toFloat() }
    val v = FloatArray(count)

    /** The bead a finger holds, or -1. */
    var held = -1
        private set

    /** The bead nearest a point on the rod. */
    fun beadAt(pos: Float): Int {
        var best = 0
        var bestD = Float.MAX_VALUE
        for (i in 0 until count) {
            val d = abs(pos - (x[i] + 0.5f))
            if (d < bestD) {
                bestD = d
                best = i
            }
        }
        return best
    }

    fun grab(i: Int) {
        held = i
        v[i] = 0f
    }

    /**
     * Moves the held bead's left edge to [left], pushing neighbours along. It's clamped to
     * where the beads on either side can still fit, so there's always room.
     */
    fun dragTo(left: Float) {
        val i = held
        if (i < 0) return
        x[i] = left.coerceIn(i.toFloat(), length - (count - i))
        for (j in i + 1 until count) if (x[j] < x[j - 1] + 1f) x[j] = x[j - 1] + 1f
        for (j in i - 1 downTo 0) if (x[j] > x[j + 1] - 1f) x[j] = x[j + 1] - 1f
        for (j in 0 until count) if (j != i) v[j] = 0f
    }

    fun release(velocity: Float) {
        if (held >= 0) v[held] = velocity
        held = -1
    }

    val resting: Boolean
        get() {
            if (held >= 0) return false
            for (s in v) if (s != 0f) return false
            return true
        }

    /** Advances [dt] seconds; returns how many clacks (contacts hard enough to hear) happened. */
    fun step(dt: Float): Int {
        var clacks = 0
        for (i in 0 until count) {
            if (i == held) continue
            v[i] *= exp(-DRAG * dt)
            val slow = BRAKE * dt
            v[i] = if (abs(v[i]) <= slow) 0f else v[i] - sign(v[i]) * slow
            x[i] += v[i] * dt
        }
        val last = count - 1
        repeat(PASSES) {
            // The ends of the rod.
            if (x[0] < 0f) {
                x[0] = 0f
                if (v[0] < 0f) {
                    if (-v[0] > CLACK_SPEED) clacks++
                    v[0] = -v[0] * BOUNCE
                }
            }
            if (x[last] > length - 1f) {
                x[last] = length - 1f
                if (v[last] > 0f) {
                    if (v[last] > CLACK_SPEED) clacks++
                    v[last] = -v[last] * BOUNCE
                }
            }
            // Bead against bead: separate them, then trade momentum if they're closing.
            for (i in 0 until last) {
                val overlap = x[i] + 1f - x[i + 1]
                if (overlap <= 0f) continue
                when (held) {
                    i -> x[i + 1] += overlap
                    i + 1 -> x[i] -= overlap
                    else -> {
                        x[i] -= overlap / 2f
                        x[i + 1] += overlap / 2f
                    }
                }
                val closing = v[i] - v[i + 1]
                if (closing > 0f) {
                    if (closing > CLACK_SPEED) clacks++
                    val a = v[i]
                    val b = v[i + 1]
                    if (i != held) v[i] = a * (1 - BOUNCE) / 2f + b * (1 + BOUNCE) / 2f
                    if (i + 1 != held) v[i + 1] = b * (1 - BOUNCE) / 2f + a * (1 + BOUNCE) / 2f
                }
            }
        }
        // Clamp any leftover float error back onto the rod, in order.
        for (i in 0 until count) {
            x[i] = x[i].coerceIn(i.toFloat(), length - (count - i))
            if (i > 0 && x[i] < x[i - 1] + 1f) x[i] = x[i - 1] + 1f
            if (i != held && abs(v[i]) < STOP_SPEED) v[i] = 0f
        }
        return clacks
    }

    private companion object {
        const val DRAG = 1.0f         // 1/s
        const val BRAKE = 1.5f        // beads/s²
        const val BOUNCE = 0.55f      // restitution for bead and end contacts
        const val CLACK_SPEED = 0.6f  // beads/s: slower contacts are silent nudges
        const val STOP_SPEED = 0.05f  // beads/s
        const val PASSES = 4
    }
}
