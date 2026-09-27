package dev.kriscarta.vibe.tinyphone.shell.apps.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The emoji strip's geometry (SPEC §1). Small hand-checkable strips use 10 px cells;
 * the roster test runs the real category sizes at the reference phone's size.
 */
class EmojiStripTest {

    // Three categories: 7 emoji (2 columns of 5, the second partly empty), 5 (1), 11 (3).
    private val strip = EmojiStrip(intArrayOf(7, 5, 11), rows = 5, cell = 10f)
    private val view = 30f // three columns visible

    @Test
    fun categoriesStartOnAFreshColumn() {
        assertEquals(6, strip.totalColumns)
        assertEquals(23, strip.totalEmoji)
        assertEquals(listOf(0, 0, 1, 2, 2, 2), (0 until 6).map { strip.categoryOfColumn(it) })
    }

    @Test
    fun cellsFillColumnByColumn() {
        assertEquals(0, strip.indexAtCell(0, 0))
        assertEquals(4, strip.indexAtCell(0, 4))
        assertEquals(5, strip.indexAtCell(1, 0))
        assertEquals(6, strip.indexAtCell(1, 1))
        assertEquals(-1, strip.indexAtCell(1, 2)) // end of the first category
        assertEquals(7, strip.indexAtCell(2, 0))  // second category starts fresh
        assertEquals(12, strip.indexAtCell(3, 0))
        assertEquals(22, strip.indexAtCell(5, 0))
        assertEquals(-1, strip.indexAtCell(5, 1))
        assertEquals(-1, strip.indexAtCell(6, 0))
    }

    @Test
    fun columnAndRowRoundTripEveryIndex() {
        for (i in 0 until strip.totalEmoji) {
            assertEquals(i, strip.indexAtCell(strip.columnOf(i), strip.rowOf(i)))
        }
    }

    @Test
    fun scrollBounds() {
        assertEquals(60f, strip.contentWidth, 0f)
        assertEquals(30f, strip.maxOffset(view), 0f)
        assertEquals(0f, strip.maxOffset(100f), 0f) // a strip narrower than the view never scrolls
    }

    @Test
    fun categoryJumpsPutTheCategoryAtTheLeftEdgeClampedToTheEnd() {
        assertEquals(0f, strip.offsetFor(0, view), 0f)
        assertEquals(20f, strip.offsetFor(1, view), 0f)
        assertEquals(30f, strip.offsetFor(2, view), 0f)
    }

    @Test
    fun theHighlightFollowsTheScroll() {
        assertEquals(0, strip.categoryAt(0f, view))
        assertEquals(0, strip.categoryAt(19f, view))
        assertEquals(1, strip.categoryAt(20f, view))
        assertEquals(1, strip.categoryAt(29f, view))
        assertEquals(2, strip.categoryAt(30f, view))
    }

    @Test
    fun aJumpAlwaysHighlightsItsOwnCategory() {
        for (c in 0 until strip.categoryCount) {
            assertEquals(c, strip.categoryAt(strip.offsetFor(c, view), view))
        }
    }

    @Test
    fun hitTestingAccountsForTheScroll() {
        assertEquals(0, strip.indexAt(5f, 5f, 0f))
        assertEquals(7, strip.indexAt(5f, 5f, 20f))
        assertEquals(8, strip.indexAt(25f, 15f, 0f))  // col 2, row 1
        assertEquals(13, strip.indexAt(5f, 15f, 30f)) // col 3, row 1
    }

    @Test
    fun everyTouchLandsOnAnEmoji() {
        // An empty cell resolves to its category's last emoji; outside points clamp in.
        assertEquals(6, strip.indexAt(15f, 45f, 0f))
        assertEquals(22, strip.indexAt(29f, 45f, 30f))
        assertEquals(0, strip.indexAt(-5f, -5f, 0f))
        assertEquals(22, strip.indexAt(500f, 500f, 30f))
    }

    @Test
    fun theRealRosterAtThePhonesSize() {
        val counts = EmojiRoster.CATEGORIES.map { it.emoji.size }.toIntArray()
        val cell = 648f / 5 // the reference keyboard's strip
        val s = EmojiStrip(counts, rows = 5, cell = cell)
        val w = 1080f
        assertTrue(s.totalColumns > 200)
        for (c in 0 until s.categoryCount) assertEquals(c, s.categoryAt(s.offsetFor(c, w), w))
        for (i in 0 until s.totalEmoji) assertEquals(i, s.indexAtCell(s.columnOf(i), s.rowOf(i)))
    }
}
