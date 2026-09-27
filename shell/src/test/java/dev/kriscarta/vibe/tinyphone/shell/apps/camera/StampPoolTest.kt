package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StampPoolTest {

    @Test
    fun aStickerFadesFiveSecondsAfterItLands() {
        val p = StampPool(lifeMs = 5_000L, fadeMs = 400L)
        val s = p.add(100f, 100f, 0, now = 1_000L)
        assertTrue(p.isLive(s, now = 5_999L))
        assertEquals(6_000L, p.nextFade(now = 2_000L))
        assertTrue(p.isFading(s, now = 6_000L))
        assertTrue(p.isUsed(s, now = 6_399L))
        assertFalse(p.isUsed(s, now = 6_400L))
        assertEquals(StampPool.NONE, p.nextFade(now = 6_500L))
    }

    @Test
    fun theSoonestFadeIsReported() {
        val p = StampPool(lifeMs = 5_000L)
        p.add(0f, 0f, 0, now = 3_000L)
        p.add(0f, 0f, 0, now = 1_000L)
        assertEquals(6_000L, p.nextFade(now = 3_500L))
    }

    @Test
    fun atMostTwelveShowAndTheOldestFadesEarly() {
        val p = StampPool(visible = 12, fadeMs = 400L)
        val slots = (0 until 12).map { p.add(it * 10f, 0f, 0, now = it.toLong()) }
        assertEquals(12, p.liveCount(now = 100L))
        p.add(500f, 0f, 1, now = 100L)
        assertEquals(12, p.liveCount(now = 100L))
        assertTrue("the first sticker should be fading", p.isFading(slots[0], now = 100L))
        assertTrue(p.isUsed(slots[0], now = 200L))
        assertFalse(p.isUsed(slots[0], now = 600L))
    }

    @Test
    fun aStormOfTapsNeverOverflows() {
        val p = StampPool(visible = 12, fadeMs = 400L)
        for (i in 0 until 500) {
            val now = 1_000L + i // all within one fade time
            val slot = p.add(i.toFloat(), 0f, 0, now)
            assertTrue(slot in 0 until p.capacity)
            assertTrue(p.liveCount(now) <= 12)
        }
    }

    @Test
    fun hitFindsTheNewestNearbySticker() {
        val p = StampPool()
        val a = p.add(100f, 100f, 0, now = 1L)
        val b = p.add(110f, 100f, 0, now = 2L)
        assertEquals(b, p.hit(105f, 100f, 30f, now = 10L))
        assertEquals(-1, p.hit(400f, 400f, 30f, now = 10L))
        assertTrue(a != b)
    }

    @Test
    fun fadingStickersAreNotHit() {
        val p = StampPool(visible = 1)
        p.add(100f, 100f, 0, now = 1L)
        p.add(300f, 300f, 0, now = 2L)
        assertEquals(-1, p.hit(100f, 100f, 30f, now = 3L))
        // Nor are ones whose five seconds are up.
        assertEquals(-1, p.hit(300f, 300f, 30f, now = 6_000L))
    }
}
