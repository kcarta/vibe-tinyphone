package dev.kriscarta.vibe.tinyphone.shell.apps.keyboard

/**
 * Tap-vs-drag decisions for the emoji strip (SPEC §1, the constraint 3 exception). Pure
 * state, fed pointer events by [KeyboardView] and simulated in JVM tests.
 *
 * - A finger going down highlights its emoji ([Action.PRESS]); it types on release
 *   ([Action.COMMIT]) unless it moved first.
 * - The first finger to move past [slop] becomes the scroll ([Action.START_SCROLL]); every
 *   other finger still waiting to type is cancelled and stays dead until it lifts.
 * - A finger landing while the strip is still flinging only stops the fling
 *   ([Action.STOP_FLING]) — it never types.
 * - Lifting the scrolling finger hands its velocity to a fling ([Action.FLING]).
 */
class StripTouch(private val slop: Float) {

    enum class Action { NONE, PRESS, STOP_FLING, START_SCROLL, SCROLL, COMMIT, FLING }

    private val state = IntArray(MAX_POINTERS) // IDLE / PENDING / DEAD
    private val downX = FloatArray(MAX_POINTERS)
    private val downY = FloatArray(MAX_POINTERS)

    /** The pointer id driving a scroll, or -1. */
    var scrollPointer = -1
        private set

    val scrolling: Boolean get() = scrollPointer >= 0

    fun isPending(id: Int): Boolean = id in 0 until MAX_POINTERS && state[id] == PENDING

    fun down(id: Int, x: Float, y: Float, flinging: Boolean): Action {
        if (id !in 0 until MAX_POINTERS) return Action.NONE
        downX[id] = x
        downY[id] = y
        return when {
            flinging -> {
                state[id] = DEAD
                Action.STOP_FLING
            }
            scrolling -> {
                state[id] = DEAD
                Action.NONE
            }
            else -> {
                state[id] = PENDING
                Action.PRESS
            }
        }
    }

    fun move(id: Int, x: Float, y: Float): Action {
        if (id !in 0 until MAX_POINTERS) return Action.NONE
        if (id == scrollPointer) return Action.SCROLL
        if (state[id] != PENDING || scrolling) return Action.NONE
        val dx = x - downX[id]
        val dy = y - downY[id]
        if (dx * dx + dy * dy <= slop * slop) return Action.NONE
        for (i in 0 until MAX_POINTERS) if (state[i] == PENDING) state[i] = DEAD
        scrollPointer = id
        return Action.START_SCROLL
    }

    fun up(id: Int): Action {
        if (id !in 0 until MAX_POINTERS) return Action.NONE
        val was = state[id]
        state[id] = IDLE
        if (id == scrollPointer) {
            scrollPointer = -1
            return Action.FLING
        }
        return if (was == PENDING) Action.COMMIT else Action.NONE
    }

    /** The whole gesture was cancelled: forget every finger, type nothing. */
    fun cancel() {
        state.fill(IDLE)
        scrollPointer = -1
    }

    private companion object {
        // Pointer ids are small integers reused by the framework; ten fingers is the most
        // a screen reports, so ids past this are ignored rather than tracked.
        const val MAX_POINTERS = 16
        const val IDLE = 0
        const val PENDING = 1
        const val DEAD = 2
    }
}
