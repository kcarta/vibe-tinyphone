package dev.kriscarta.vibe.tinyphone.shell.apps.keyboard

import dev.kriscarta.vibe.tinyphone.shell.apps.keyboard.KeyboardLayout.Key.Kind
import dev.kriscarta.vibe.tinyphone.shell.apps.keyboard.KeyboardLayout.Page
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Key geometry (SPEC §1) at the reference phone's keyboard (1080×864 px: 45% of a
 * 1080×1920 screen) and a wide tablet-shaped area for contrast.
 */
class KeyboardLayoutTest {

    private val icons = listOf("😀", "👋", "🐶", "🍎", "🚗", "⚽", "💡", "❤️")
    private val sizes = listOf(1080f to 864f, 1280f to 360f)

    private fun each(block: (KeyboardLayout) -> Unit) {
        for ((w, h) in sizes) for (p in Page.entries) block(KeyboardLayout(w, h, p, icons))
    }

    private fun KeyboardLayout.chars() = keys.filter { it.kind == Kind.CHAR }.map { it.label }

    @Test
    fun lettersAreQwerty() {
        val l = KeyboardLayout(1080f, 864f, Page.LETTERS)
        assertEquals("qwertyuiopasdfghjklzxcvbnm".map { it.toString() }, l.chars())
        assertEquals("Q", l.keys.first { it.label == "q" }.shiftedLabel)
        for (k in listOf(Kind.SHIFT, Kind.BACKSPACE, Kind.TO_NUMBERS, Kind.TO_EMOJI, Kind.SPACE, Kind.RETURN)) {
            assertEquals(k.name, 1, l.keys.count { it.kind == k })
        }
    }

    @Test
    fun numbersHaveDigitsAndFriendlySymbols() {
        val l = KeyboardLayout(1080f, 864f, Page.NUMBERS)
        assertEquals("1234567890-/:;()&@\".,?!'".map { it.toString() }, l.chars())
        assertEquals(1, l.keys.count { it.kind == Kind.TO_LETTERS })
    }

    @Test
    fun emojiPageHasAbcCategoriesAndBackspaceBelowTheStrip() {
        val l = KeyboardLayout(1080f, 864f, Page.EMOJI, icons)
        assertEquals(648f, l.stripBottom, 0.01f)
        val kinds = l.keys.map { it.kind }
        assertEquals(Kind.TO_LETTERS, kinds.first())
        assertEquals(Kind.BACKSPACE, kinds.last())
        assertEquals((0 until 8).toList(), l.keys.filter { it.kind == Kind.CATEGORY }.map { it.category })
        assertTrue(l.keys.all { it.top >= l.stripBottom })
    }

    @Test
    fun keysStayInsideTheKeyboardAndNeverOverlap() {
        each { l ->
            for (k in l.keys) {
                assertTrue(k.left >= 0f && k.right <= l.width + 0.01f)
                assertTrue(k.top >= 0f && k.bottom <= l.height + 0.01f)
            }
            for (a in l.keys) for (b in l.keys) {
                if (a === b) continue
                val overlapX = minOf(a.right, b.right) - maxOf(a.left, b.left)
                val overlapY = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
                assertTrue("${a.label} overlaps ${b.label}", overlapX <= 0.01f || overlapY <= 0.01f)
            }
        }
    }

    @Test
    fun fullRowsSpanTheWholeWidth() {
        each { l ->
            val rows = l.keys.groupBy { it.top }
            for ((_, row) in rows) {
                val right = row.maxOf { it.right }
                // Every row reaches the right edge except the offset middle letter row.
                if (row.size != 9) assertEquals(l.width, right, 0.01f)
            }
        }
    }

    @Test
    fun everyPointOnTheKeysHitsAKey() {
        each { l ->
            var y = l.stripBottom
            while (y < l.height) {
                var x = 0f
                while (x < l.width) {
                    assertNotNull("(${x}, ${y}) on ${l.page}", l.hitTest(x, y))
                    x += 7f
                }
                y += 7f
            }
        }
    }

    @Test
    fun pointsInsideAKeyHitThatKey() {
        each { l ->
            for (k in l.keys) assertSame(k, l.hitTest(k.centerX, k.centerY))
        }
    }

    @Test
    fun theGapBesideTheMiddleLetterRowGoesToTheNearestKey() {
        val l = KeyboardLayout(1080f, 864f, Page.LETTERS)
        val y = l.rowHeight * 1.5f
        assertEquals("a", l.hitTest(2f, y)!!.label)
        assertEquals("l", l.hitTest(1078f, y)!!.label)
    }

    @Test
    fun theStripIsNotKeys() {
        val l = KeyboardLayout(1080f, 864f, Page.EMOJI, icons)
        assertNull(l.hitTest(500f, 10f))
        assertNull(l.hitTest(500f, l.stripBottom - 1f))
    }
}
