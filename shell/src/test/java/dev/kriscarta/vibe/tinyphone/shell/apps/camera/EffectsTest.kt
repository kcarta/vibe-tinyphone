package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectsTest {

    private fun rgb(e: Effect, r: Float, g: Float, b: Float) = Effect.apply(e.colour!!, r, g, b)

    @Test
    fun eightEffectsStartingWithNormal() {
        assertEquals(8, Effect.entries.size)
        assertEquals(Effect.NORMAL, Effect.entries[0])
        assertNull(Effect.NORMAL.colour)
        assertEquals(1f, Effect.NORMAL.stretchX, 0f)
    }

    @Test
    fun colourMatricesAreFourByFive() {
        for (e in Effect.entries) e.colour?.let { assertEquals(20, it.size) }
    }

    @Test
    fun negativeSwapsBlackAndWhite() {
        assertArrayEquals(floatArrayOf(255f, 255f, 255f), rgb(Effect.NEGATIVE, 0f, 0f, 0f), 0.01f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f), rgb(Effect.NEGATIVE, 255f, 255f, 255f), 0.01f)
        assertArrayEquals(floatArrayOf(155f, 55f, 225f), rgb(Effect.NEGATIVE, 100f, 200f, 30f), 0.01f)
    }

    @Test
    fun blackAndWhiteGivesEqualChannelsAndKeepsWhite() {
        val out = rgb(Effect.BLACK_AND_WHITE, 200f, 40f, 90f)
        assertEquals(out[0], out[1], 0.01f)
        assertEquals(out[1], out[2], 0.01f)
        assertArrayEquals(floatArrayOf(255f, 255f, 255f), rgb(Effect.BLACK_AND_WHITE, 255f, 255f, 255f), 0.5f)
    }

    @Test
    fun sepiaIsWarm() {
        val out = rgb(Effect.SEPIA, 128f, 128f, 128f)
        assertTrue(out[0] > out[1] && out[1] > out[2])
    }

    @Test
    fun pinkLeansPink() {
        val out = rgb(Effect.PINK, 128f, 128f, 128f)
        assertTrue(out[0] > out[1] && out[2] > out[1])
    }

    @Test
    fun alphaIsNeverTouched() {
        for (e in Effect.entries) {
            val m = e.colour ?: continue
            assertArrayEquals(floatArrayOf(0f, 0f, 0f, 1f, 0f), m.copyOfRange(15, 20), 0f)
        }
    }

    @Test
    fun shapeEffects() {
        assertTrue(Effect.UPSIDE_DOWN.upsideDown)
        assertTrue(Effect.TALL.stretchY > 1f && Effect.TALL.stretchX == 1f)
        assertTrue(Effect.WIDE.stretchX > 1f && Effect.WIDE.stretchY == 1f)
    }
}
