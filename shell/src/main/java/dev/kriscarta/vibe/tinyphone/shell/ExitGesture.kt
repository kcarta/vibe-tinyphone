package dev.kriscarta.vibe.tinyphone.shell

/**
 * Pure geometry for the parent exit gesture: is a diagonally-opposite pair of screen
 * corners simultaneously held? Extracted from [MainActivity] so the one behavior that must
 * never break (see CLAUDE.md invariants) is testable on the JVM without a device.
 * MainActivity owns everything event-shaped (unpacking pointers, ignoring a lifting
 * finger, the 3-second hold timer); this owns only the geometry.
 */
object ExitGesture {

    /**
     * True when the [count] pointers at (xs[i], ys[i]) cover two diagonally-opposite
     * corners of a [w]×[h] screen. A corner is a [box]×[box] square; one pointer can only
     * cover one corner, so a diagonal pair always takes two fingers.
     */
    fun diagonalCornersHeld(
        w: Float,
        h: Float,
        box: Float,
        xs: FloatArray,
        ys: FloatArray,
        count: Int,
    ): Boolean {
        var tl = false
        var tr = false
        var bl = false
        var br = false
        for (i in 0 until count) {
            val left = xs[i] < box
            val right = xs[i] > w - box
            val top = ys[i] < box
            val bottom = ys[i] > h - box
            if (top && left) tl = true
            if (top && right) tr = true
            if (bottom && left) bl = true
            if (bottom && right) br = true
        }
        return (tl && br) || (tr && bl)
    }
}
