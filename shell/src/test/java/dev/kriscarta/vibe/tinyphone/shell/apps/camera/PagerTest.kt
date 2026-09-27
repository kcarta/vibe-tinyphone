package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class PagerTest {

    private val w = 1000f
    private val fling = 800f

    private fun snap(offset: Float, v: Float, count: Int = 10, start: Int = Math.round(offset / w)) =
        Pager.snapTarget(offset, v, w, count, start, fling)

    @Test
    fun aSlowDragSettlesOnTheNearestPage() {
        assertEquals(3, snap(3300f, 0f, start = 3))
        assertEquals(4, snap(3600f, 100f, start = 3))
    }

    @Test
    fun aFlickGoesOnePageItsWay() {
        assertEquals(4, snap(3100f, 2000f, start = 3))
        assertEquals(2, snap(2900f, -2000f, start = 3))
    }

    @Test
    fun neverMoreThanOnePageFromTheStart() {
        assertEquals(4, snap(4900f, 5000f, start = 3))
    }

    @Test
    fun clampedAtTheEnds() {
        assertEquals(0, snap(-200f, -5000f, start = 0))
        assertEquals(9, snap(9200f, 5000f, start = 9))
    }

    @Test
    fun theDecodeWindowIsTheCurrentAndItsNeighbours() {
        assertEquals(0..1, Pager.window(0, 10))
        assertEquals(4..6, Pager.window(5, 10))
        assertEquals(8..9, Pager.window(9, 10))
        assertEquals(0..0, Pager.window(0, 1))
        assertEquals(IntRange.EMPTY, Pager.window(0, 0))
    }

    @Test
    fun stripGeometry() {
        val s = Pager.Strip(item = 50f, gap = 10f, viewWidth = 400f)
        assertEquals(10f, s.left(0, 0f), 0f)
        assertEquals(70f, s.left(1, 0f), 0f)
        assertEquals(0, s.indexAt(30f, 0f, 20))
        assertEquals(-1, s.indexAt(65f, 0f, 20))  // in the gap
        assertEquals(1, s.indexAt(75f, 0f, 20))
        assertEquals(-1, s.indexAt(5000f, 0f, 20)) // past the end
        assertEquals(2, s.indexAt(75f, 60f, 20))   // scrolled by one item
    }

    @Test
    fun stripCentringIsClamped() {
        val s = Pager.Strip(item = 50f, gap = 10f, viewWidth = 400f)
        assertEquals(0f, s.centre(0, 20), 0f)
        assertEquals(s.maxScroll(20), s.centre(19, 20), 0f)
        assertEquals(10f + 10 * 60f + 25f - 200f, s.centre(10, 20), 0f)
        assertEquals(0f, s.centre(2, 3), 0f) // everything fits: no scrolling
    }
}
