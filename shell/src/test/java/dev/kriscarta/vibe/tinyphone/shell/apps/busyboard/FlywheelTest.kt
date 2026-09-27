package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.floor

class FlywheelTest {

    private val dt = 1f / 60f

    /** Steps until it stops; returns (seconds, ticks). */
    private fun run(f: Flywheel, maxSeconds: Float = 30f): Pair<Float, Int> {
        var t = 0f
        var ticks = 0
        while (f.moving && t < maxSeconds) {
            ticks += f.step(dt)
            t += dt
        }
        return t to ticks
    }

    @Test
    fun aFlickCoastsToAStopWithinAFewSeconds() {
        val f = Flywheel(drag = 0.35f, brake = 0.6f)
        f.fling(20f)
        val (seconds, ticks) = run(f)
        assertFalse(f.moving)
        assertTrue("took $seconds s", seconds in 2f..10f)
        assertEquals(floor(f.position).toInt(), ticks)
    }

    @Test
    fun ticksAreCountedEvenAtHighSpeed() {
        val f = Flywheel(drag = 0.35f, brake = 0.6f)
        f.fling(200f) // several segments per frame
        val (_, ticks) = run(f)
        assertEquals(floor(f.position).toInt(), ticks)
    }

    @Test
    fun spinningBackwardsTicksToo() {
        val f = Flywheel(drag = 0.35f, brake = 0.6f)
        f.fling(-15f)
        val (_, ticks) = run(f)
        assertTrue(f.position < 0f)
        assertEquals(-floor(f.position).toInt(), ticks)
    }

    @Test
    fun holdingStopsIt() {
        val f = Flywheel()
        f.fling(10f)
        f.step(dt)
        f.hold()
        assertFalse(f.moving)
        assertEquals(0, f.step(dt))
    }

    @Test
    fun theRollerAlwaysLandsOnAPicture() {
        for (v in listOf(0.3f, 2f, 7.5f, 25f, -4f, -18f)) {
            val f = Flywheel(drag = 1.2f, brake = 1.5f, snap = true)
            f.dragBy(0.37f)
            f.fling(v)
            val (seconds, _) = run(f)
            assertFalse(f.moving)
            assertTrue("fling $v took $seconds s", seconds < 10f)
            assertEquals("fling $v", f.position, Math.round(f.position).toFloat(), 0f)
        }
    }

    @Test
    fun aReleasedRollerBetweenPicturesSettlesOntoTheNearest() {
        val f = Flywheel(snap = true)
        f.dragBy(2.3f)
        f.fling(0f)
        run(f)
        assertEquals(2f, f.position, 0f)
    }

    @Test
    fun dragCountsBoundaries() {
        val f = Flywheel()
        assertEquals(0, f.dragBy(0.5f))
        assertEquals(3, f.dragBy(3f))
        assertEquals(2, f.dragBy(-1.8f))
    }
}
