package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import dev.kriscarta.vibe.tinyphone.shell.apps.busyboard.BoardLayout.Slot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The board's layout (SPEC §2) at the reference phone, 411×731 dp, 88 dp band, 6 dp gutters. */
class BoardLayoutTest {

    private val rects = BoardLayout.rects(411f, 731f, 88f, 6f)
    private fun r(s: Slot) = rects[s.ordinal]

    @Test
    fun sevenControls() {
        assertEquals(7, Slot.entries.size)
        assertEquals(7, rects.size)
    }

    @Test
    fun panelsNeverOverlap() {
        for (a in rects.indices) for (b in rects.indices) {
            if (a == b) continue
            val p = rects[a]
            val q = rects[b]
            val ox = minOf(p.right, q.right) - maxOf(p.left, q.left)
            val oy = minOf(p.bottom, q.bottom) - maxOf(p.top, q.top)
            assertTrue("${Slot.entries[a]} overlaps ${Slot.entries[b]}", ox <= 0f || oy <= 0f)
        }
    }

    @Test
    fun panelsFillTheBoardBelowTheTopBand() {
        for (p in rects) {
            assertTrue(p.left >= 6f - 0.01f && p.right <= 405f + 0.01f)
            assertTrue(p.top >= 88f && p.bottom <= 731f - 6f + 0.01f)
        }
        assertEquals(731f - 6f, r(Slot.ABACUS).bottom, 0.01f)
        assertEquals(405f, r(Slot.KNOB).right, 0.01f)
        assertEquals(405f, r(Slot.ROLLER).right, 0.01f)
    }

    @Test
    fun nothingSitsUnderTheHomeButton() {
        // The shell's 🏠 button covers 16..72 dp from the top-left corner.
        for (p in rects) assertTrue(p.top > 72f)
    }

    @Test
    fun everyPanelIsBigEnoughForToddlerFingers() {
        for (s in Slot.entries) {
            val p = r(s)
            assertTrue("$s is only ${p.width}×${p.height} dp", minOf(p.width, p.height) >= 100f)
        }
    }

    @Test
    fun theSwitchAndKnobAreTheBiggest() {
        // Measured by their short side: the size a finger and a glance care about.
        val big = minOf(r(Slot.SWITCH).width, r(Slot.SWITCH).height, r(Slot.KNOB).width, r(Slot.KNOB).height)
        assertTrue("switch/knob only $big dp", big >= 190f)
        for (s in Slot.entries) {
            if (s == Slot.SWITCH || s == Slot.KNOB) continue
            assertTrue("$s outgrew the switch", minOf(r(s).width, r(s).height) < big)
        }
    }

    @Test
    fun wideControlsSpanTheBoard() {
        assertEquals(6f, r(Slot.SLIDER).left, 0.01f)
        assertEquals(405f, r(Slot.SLIDER).right, 0.01f)
        assertEquals(6f, r(Slot.ABACUS).left, 0.01f)
        assertEquals(405f, r(Slot.ABACUS).right, 0.01f)
    }
}
