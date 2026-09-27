package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AbacusTest {

    private val dt = 1f / 60f

    private fun Abacus.check() {
        for (i in 0 until count) {
            assertTrue("bead $i left the rod at ${x[i]}", x[i] >= -1e-4f && x[i] <= length - 1f + 1e-4f)
            if (i > 0) assertTrue("beads ${i - 1},$i overlap", x[i] >= x[i - 1] + 1f - 1e-4f)
        }
    }

    private fun Abacus.settle(): Int {
        var clacks = 0
        var t = 0f
        while (!resting && t < 20f) {
            clacks += step(dt)
            check()
            t += dt
        }
        assertTrue("never settled", resting)
        return clacks
    }

    @Test
    fun startsPackedOnTheLeft() {
        val a = Abacus(5, 9f)
        assertEquals(listOf(0f, 1f, 2f, 3f, 4f), a.x.toList())
        a.check()
    }

    @Test
    fun aFlickedBeadSlidesClacksAndSettles() {
        val a = Abacus(5, 9f)
        a.grab(4)
        a.release(12f)
        val clacks = a.settle()
        assertTrue("expected a clack at the end", clacks >= 1)
        assertTrue(a.x[4] > 4f)
    }

    @Test
    fun aFlickPushesTheBeadsInItsWay() {
        val a = Abacus(5, 9f)
        a.grab(0)
        a.release(15f)
        val clacks = a.settle()
        assertTrue(clacks >= 1)
        assertTrue("the far bead should have moved", a.x[4] > 4f)
    }

    @Test
    fun draggingPushesNeighboursButNeverOffTheRod() {
        val a = Abacus(5, 9f)
        a.grab(1)
        a.dragTo(100f)
        a.check()
        assertEquals(8f, a.x[4], 1e-4f)
        assertEquals(5f, a.x[1], 1e-4f) // clamped so beads 2–4 still fit
        a.dragTo(-100f)
        a.check()
        assertEquals(1f, a.x[1], 1e-4f)
        assertEquals(0f, a.x[0], 1e-4f)
    }

    @Test
    fun wildFlicksBackAndForthStayValid() {
        val a = Abacus(5, 9f)
        for ((bead, v) in listOf(2 to 40f, 4 to -60f, 0 to 80f, 3 to -25f)) {
            a.grab(bead)
            a.release(v)
            repeat(30) { a.step(dt); a.check() }
        }
        a.settle()
    }

    @Test
    fun gentleNudgesAreSilent() {
        val a = Abacus(5, 9f)
        a.grab(4)
        a.release(0.3f)
        assertEquals(0, a.settle())
    }

    @Test
    fun beadAtFindsTheNearest() {
        val a = Abacus(5, 9f)
        assertEquals(0, a.beadAt(0.2f))
        assertEquals(2, a.beadAt(2.5f))
        assertEquals(4, a.beadAt(8.9f))
    }
}
