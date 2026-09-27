package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.sign

/**
 * A 1-D spinning thing: position and velocity with friction, stepped per frame (SPEC §2
 * roller). Positions are in "segments" — the roller's pictures — so a tick is a
 * whole-number boundary passing the pointer.
 *
 * With [snap] on (the roller), it doesn't just coast to a stop: once slow it eases onto the
 * nearest whole segment and stops exactly there. Without it, it stops wherever friction
 * leaves it — unused since the spinner wheel was cut, kept because it's tested and cheap.
 */
class Flywheel(
    /** Exponential drag, per second. */
    private val drag: Float = 0.9f,
    /** Constant slowdown, in segments per second², so it stops in finite time. */
    private val brake: Float = 1.2f,
    private val snap: Boolean = false,
) {
    var position = 0f
        private set
    var velocity = 0f
        private set

    /** True while it's coasting or settling on its own. */
    var moving = false
        private set

    private var settling = false
    private var target = 0f

    fun fling(v: Float) {
        velocity = v
        settling = false
        moving = v != 0f || (snap && position != round(position))
    }

    /** A finger holds it: no coasting, the finger sets [position] via [drag]. */
    fun hold() {
        velocity = 0f
        moving = false
        settling = false
    }

    /** Moves it by hand by [delta] segments; returns boundaries crossed. */
    fun dragBy(delta: Float): Int {
        val before = position
        position += delta
        return crossings(before, position)
    }

    /** Advances [dt] seconds; returns how many segment boundaries passed the pointer. */
    fun step(dt: Float): Int {
        if (!moving) return 0
        val before = position
        if (settling) {
            val gap = target - position
            position = if (abs(gap) < 0.002f) target else position + gap * (1f - exp(-SETTLE_RATE * dt))
            if (position == target) {
                moving = false
                settling = false
            }
        } else {
            velocity *= exp(-drag * dt)
            val slow = brake * dt
            velocity = if (abs(velocity) <= slow) 0f else velocity - sign(velocity) * slow
            position += velocity * dt
            if (snap && abs(velocity) < SETTLE_SPEED) {
                // Ease onto the next whole segment ahead of the motion.
                settling = true
                target = when {
                    velocity > 0f -> ceil(position)
                    velocity < 0f -> floor(position)
                    else -> round(position)
                }
                velocity = 0f
            } else if (!snap && velocity == 0f) {
                moving = false
            }
        }
        return crossings(before, position)
    }

    private fun crossings(a: Float, b: Float): Int =
        abs(floor(b.toDouble()) - floor(a.toDouble())).toInt()

    private companion object {
        const val SETTLE_SPEED = 1.5f  // segments/s: below this the roller starts easing in
        const val SETTLE_RATE = 14f    // 1/s: how briskly it eases onto the picture
    }
}
