package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class DetentsTest {

    @Test
    fun countsCrossingsBothWays() {
        val d = Detents(hysteresis = 0.1f)
        assertEquals(0, d.update(0.4f))
        assertEquals(1, d.update(0.7f))
        assertEquals(3, d.update(3.9f))
        assertEquals(4, d.index)
        assertEquals(-5, d.update(-1.2f))
        assertEquals(-1, d.index)
    }

    @Test
    fun jitterOnABoundaryDoesNotDoubleTick() {
        val d = Detents(hysteresis = 0.15f)
        assertEquals(1, d.update(0.7f))
        var total = 0
        for (p in listOf(0.52f, 0.49f, 0.55f, 0.45f, 0.5f, 0.4f)) total += d.update(p)
        assertEquals(0, total)
        assertEquals(1, d.index)
        assertEquals(-1, d.update(0.3f))
    }

    @Test
    fun resetJumpsWithoutCrossings() {
        val d = Detents()
        d.reset(3.4f)
        assertEquals(3, d.index)
        assertEquals(0, d.update(3.3f))
    }

    @Test
    fun aKnobTurnsForever() {
        val d = Detents()
        val twelvePerTurn = 360f / 12
        assertEquals(24, d.update(720f / twelvePerTurn))
        assertEquals(0, Math.floorMod(d.index, 12))
    }
}
