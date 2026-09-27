package dev.kriscarta.vibe.tinyphone.shell.apps.keyboard

import dev.kriscarta.vibe.tinyphone.shell.apps.keyboard.StripTouch.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tap vs. drag on the emoji strip (SPEC §1), fed synthetic pointer sequences. */
class StripTouchTest {

    private val slop = 10f

    @Test
    fun aTapTypesOnRelease() {
        val t = StripTouch(slop)
        assertEquals(Action.PRESS, t.down(0, 100f, 50f, flinging = false))
        assertEquals(Action.COMMIT, t.up(0))
    }

    @Test
    fun aWobbleWithinSlopStillTypes() {
        val t = StripTouch(slop)
        t.down(0, 100f, 50f, flinging = false)
        assertEquals(Action.NONE, t.move(0, 106f, 56f))
        assertEquals(Action.COMMIT, t.up(0))
    }

    @Test
    fun aDragScrollsAndTypesNothing() {
        val t = StripTouch(slop)
        t.down(0, 100f, 50f, flinging = false)
        assertEquals(Action.START_SCROLL, t.move(0, 120f, 50f))
        assertTrue(t.scrolling)
        assertEquals(Action.SCROLL, t.move(0, 160f, 52f))
        assertEquals(Action.FLING, t.up(0))
        assertFalse(t.scrolling)
    }

    @Test
    fun aScrollCancelsOtherWaitingFingers() {
        val t = StripTouch(slop)
        t.down(0, 100f, 50f, flinging = false)
        t.down(1, 300f, 50f, flinging = false)
        assertEquals(Action.START_SCROLL, t.move(1, 280f, 50f))
        assertFalse(t.isPending(0))
        // The cancelled finger neither types nor takes over the scroll.
        assertEquals(Action.NONE, t.move(0, 150f, 50f))
        assertEquals(Action.NONE, t.up(0))
        assertEquals(Action.FLING, t.up(1))
    }

    @Test
    fun aFingerLandingMidScrollIsIgnored() {
        val t = StripTouch(slop)
        t.down(0, 100f, 50f, flinging = false)
        t.move(0, 150f, 50f)
        assertEquals(Action.NONE, t.down(1, 300f, 50f, flinging = false))
        assertEquals(Action.NONE, t.move(1, 400f, 50f))
        assertEquals(Action.NONE, t.up(1))
    }

    @Test
    fun aTapDuringAFlingOnlyStopsIt() {
        val t = StripTouch(slop)
        assertEquals(Action.STOP_FLING, t.down(0, 100f, 50f, flinging = true))
        assertEquals(Action.NONE, t.up(0))
    }

    @Test
    fun severalTapsTypeOneEachInReleaseOrder() {
        val t = StripTouch(slop)
        t.down(0, 100f, 50f, flinging = false)
        t.down(1, 200f, 50f, flinging = false)
        t.down(2, 300f, 50f, flinging = false)
        assertEquals(Action.COMMIT, t.up(1))
        assertEquals(Action.COMMIT, t.up(0))
        assertEquals(Action.COMMIT, t.up(2))
    }

    @Test
    fun cancelForgetsEverything() {
        val t = StripTouch(slop)
        t.down(0, 100f, 50f, flinging = false)
        t.down(1, 200f, 50f, flinging = false)
        t.move(1, 250f, 50f)
        t.cancel()
        assertFalse(t.scrolling)
        assertEquals(Action.NONE, t.up(0))
        assertEquals(Action.NONE, t.up(1))
    }

    @Test
    fun afterAScrollEndsANewTapTypesAgain() {
        val t = StripTouch(slop)
        t.down(0, 100f, 50f, flinging = false)
        t.move(0, 150f, 50f)
        t.up(0)
        assertEquals(Action.PRESS, t.down(0, 100f, 50f, flinging = false))
        assertEquals(Action.COMMIT, t.up(0))
    }

    @Test
    fun outOfRangePointerIdsAreIgnored() {
        val t = StripTouch(slop)
        assertEquals(Action.NONE, t.down(99, 0f, 0f, flinging = false))
        assertEquals(Action.NONE, t.move(99, 50f, 0f))
        assertEquals(Action.NONE, t.up(99))
    }
}
