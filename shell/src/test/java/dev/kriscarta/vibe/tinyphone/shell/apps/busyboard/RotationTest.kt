package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class RotationTest {

    private fun at(deg: Float) = Pair(100f * cos(Math.toRadians(deg.toDouble())).toFloat(), 100f * sin(Math.toRadians(deg.toDouble())).toFloat())

    @Test
    fun clockwiseOnScreenIsPositive() {
        val r = Rotation()
        val (x0, y0) = at(0f)
        r.start(x0, y0, 0f, 0f)
        val (x1, y1) = at(30f) // y grows downward, so +30° is clockwise on screen
        assertEquals(30f, r.move(x1, y1, 0f, 0f), 0.01f)
    }

    @Test
    fun wrappingPast180IsUnwrapped() {
        val r = Rotation()
        val (x0, y0) = at(0f)
        r.start(x0, y0, 0f, 0f)
        var deg = 0f
        repeat(72) { // two full turns in 10° steps
            deg += 10f
            val (x, y) = at(deg)
            r.move(x, y, 0f, 0f)
        }
        assertEquals(720f, r.total, 0.1f)
    }

    @Test
    fun turningBackUnwindsIt() {
        val r = Rotation()
        val (x0, y0) = at(170f)
        r.start(x0, y0, 0f, 0f)
        val (x1, y1) = at(-170f) // across the ±180 seam: +20°
        assertEquals(20f, r.move(x1, y1, 0f, 0f), 0.01f)
        val (x2, y2) = at(150f)  // back across: −40°
        assertEquals(-40f, r.move(x2, y2, 0f, 0f), 0.01f)
        assertEquals(-20f, r.total, 0.01f)
    }
}
