package dev.kriscarta.vibe.tinyphone.shell

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The exit gesture is the only way off the pinned phone (CLAUDE.md invariant), so its
 * geometry gets the most paranoid tests in the repo. Screen: a 1080×1920 px portrait
 * phone, corner boxes 252 px (96dp at 2.625x density).
 */
class ExitGestureTest {

    private val w = 1080f
    private val h = 1920f
    private val box = 252f

    private fun held(vararg points: Pair<Float, Float>): Boolean {
        val xs = FloatArray(points.size) { points[it].first }
        val ys = FloatArray(points.size) { points[it].second }
        return ExitGesture.diagonalCornersHeld(w, h, box, xs, ys, points.size)
    }

    // ---- The two gestures that must work ----

    @Test
    fun topLeftPlusBottomRightTriggers() {
        assertTrue(held(10f to 10f, 1070f to 1910f))
    }

    @Test
    fun topRightPlusBottomLeftTriggers() {
        assertTrue(held(1070f to 10f, 10f to 1910f))
    }

    @Test
    fun anywhereInsideTheCornerBoxesCounts() {
        // Deep in the box, not just the extreme pixel.
        assertTrue(held(240f to 240f, 840f to 1680f))
    }

    @Test
    fun extraTouchesElsewhereDoNotBlockTheGesture() {
        // A child's fingers in the middle while the parent holds two corners.
        assertTrue(held(10f to 10f, 1070f to 1910f, 540f to 960f, 400f to 700f))
    }

    // ---- Everything that must NOT quit the shell ----

    @Test
    fun oneCornerAloneDoesNotTrigger() {
        assertFalse(held(10f to 10f))
        assertFalse(held(1070f to 1910f))
    }

    @Test
    fun sameEdgePairsDoNotTrigger() {
        assertFalse(held(10f to 10f, 1070f to 10f))     // both top
        assertFalse(held(10f to 1910f, 1070f to 1910f)) // both bottom — the two-thumb grip
        assertFalse(held(10f to 10f, 10f to 1910f))     // both left
        assertFalse(held(1070f to 10f, 1070f to 1910f)) // both right
    }

    @Test
    fun randomMashingAcrossTheMiddleDoesNotTrigger() {
        assertFalse(held(300f to 500f, 540f to 960f, 800f to 1400f, 400f to 1600f, 700f to 300f))
    }

    @Test
    fun edgeMidpointsAreNotCorners() {
        // On an edge but outside any corner box (both coordinates must be cornered).
        assertFalse(held(10f to 960f, 1070f to 960f))  // left+right edge midpoints
        assertFalse(held(540f to 10f, 540f to 1910f))  // top+bottom edge midpoints
    }

    @Test
    fun justOutsideTheBoxDoesNotCount() {
        // One coordinate a hair past the box boundary breaks the pair.
        assertFalse(held(box + 1f to 10f, 1070f to 1910f))
        assertFalse(held(10f to box + 1f, 1070f to 1910f))
    }

    @Test
    fun boxBoundaryIsExclusive() {
        // Exactly ON the boundary is out (strict comparison) — pins down the current
        // contract so a change here is a deliberate one.
        assertFalse(held(box to 10f, 1070f to 1910f))
    }

    @Test
    fun noPointersMeansNotHeld() {
        assertFalse(ExitGesture.diagonalCornersHeld(w, h, box, FloatArray(0), FloatArray(0), 0))
    }

    @Test
    fun countLimitsWhichPointersAreConsidered() {
        // The arrays may be larger than count (MainActivity reuses buffers): a corner
        // coordinate beyond count must be ignored.
        val xs = floatArrayOf(10f, 1070f)
        val ys = floatArrayOf(10f, 1910f)
        assertFalse(ExitGesture.diagonalCornersHeld(w, h, box, xs, ys, 1))
    }
}
