package dev.kriscarta.vibe.tinyphone.shell.apps.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The page's text flow (SPEC §1). Widths are made up so the maths is easy: a letter is 1
 * wide, a space ½, an emoji 2; a line is 5 wide and the page 2 lines tall.
 */
class TypewriterPageTest {

    private fun page(lineWidth: Float = 5f, rows: Int = 2) = TypewriterPage(lineWidth, rows) {
        when {
            it == " " -> 0.5f
            it.codePointAt(0) > 0xFFFF -> 2f
            else -> 1f
        }
    }

    /** The text of each line, spaces as '_' and newlines dropped. */
    private fun TypewriterPage.lines(): List<String> = (0 until rows).map { r ->
        (0 until count).filter { row(it) == r }.joinToString("") { i -> glyph(i) ?: if (width(i) > 0f) "_" else "" }
    }

    private fun TypewriterPage.typeAll(text: String) {
        for (ch in text) when (ch) {
            ' ' -> space()
            '\n' -> newline()
            else -> type(ch.toString())
        }
    }

    @Test
    fun glyphsSitSideBySideAtTheirOwnWidths() {
        val p = page()
        p.type("a")
        p.type("🌙")
        p.type("b")
        assertEquals(listOf(0f, 1f, 3f), (0 until 3).map { p.x(it) })
        assertEquals(0, p.cursorRow)
        assertEquals(4f, p.cursorX, 0f)
    }

    @Test
    fun aSpaceIsNarrow() {
        val p = page()
        p.typeAll("a b")
        assertEquals(listOf("a_b", ""), p.lines())
        assertEquals(2.5f, p.cursorX, 0f)
    }

    @Test
    fun aWordThatDoesNotFitMovesToTheNextLine() {
        val p = page()
        p.typeAll("ab cde")
        assertEquals(listOf("ab_", "cde"), p.lines())
        assertEquals(0f, p.x(3), 0f) // "c" starts the new line
        assertEquals(1, p.cursorRow)
        assertEquals(3f, p.cursorX, 0f)
    }

    @Test
    fun aWordLongerThanALineBreaksMidWord() {
        val p = page()
        p.typeAll("abcdefg")
        assertEquals(listOf("abcde", "fg"), p.lines())
    }

    @Test
    fun aLineCanFillExactly() {
        val p = page()
        p.typeAll("abcde")
        assertEquals(0, p.cursorRow)
        assertEquals(5f, p.cursorX, 0f)
    }

    @Test
    fun returnStartsANewLine() {
        val p = page()
        p.typeAll("a\nb")
        assertEquals(listOf("a", "b"), p.lines())
        assertEquals(1f, p.cursorX, 0f)
    }

    @Test
    fun oneSpaceHangsThenMoreSpacesKeepShowing() {
        val p = page(lineWidth = 5f, rows = 4)
        p.typeAll("abcde ")
        assertEquals(1, p.cursorRow) // the cursor waits at the start of the next line
        assertEquals(0f, p.cursorX, 0f)
        p.space()
        assertEquals(1, p.row(p.count - 1))
        assertEquals(0.5f, p.cursorX, 0f)
    }

    @Test
    fun holdingSpaceNeverHidesTheCursor() {
        val p = page(rows = 3)
        repeat(200) {
            p.space()
            assertTrue(p.cursorRow < p.rows)
            assertTrue(p.cursorX <= p.lineWidth)
        }
    }

    @Test
    fun overflowingThePageFeedsTheTopLineAway() {
        val p = page()
        p.typeAll("ab cd ef")
        // "ab_cd_" fills line 0, "ef" wraps to line 1.
        assertEquals(listOf("ab_cd_", "ef"), p.lines())
        val dropped = p.newline()
        assertEquals(6, dropped)
        assertEquals(listOf("ef", ""), p.lines())
        assertEquals(1, p.cursorRow)
    }

    @Test
    fun thePageNeverRefusesInput() {
        val p = page(rows = 3)
        val text = "the quick brown 🦊 jumps\nover 🌙🌙🌙🌙 lazy dogs "
        repeat(40) {
            for (ch in text.codePoints().toArray()) {
                val s = String(Character.toChars(ch))
                when (s) {
                    " " -> p.space()
                    "\n" -> p.newline()
                    else -> p.type(s)
                }
                assertTrue(p.cursorRow < p.rows)
                for (i in 0 until p.count) {
                    assertTrue(p.row(i) in 0 until p.rows)
                    if (p.glyph(i) != null) assertTrue("glyph $i past the edge", p.x(i) + p.width(i) <= p.lineWidth + 1e-4f || p.x(i) == 0f)
                }
            }
        }
    }

    @Test
    fun backspaceRemovesTheLastTokenAndReflows() {
        val p = page()
        p.typeAll("ab cde")
        assertTrue(p.backspace())
        assertTrue(p.backspace())
        assertTrue(p.backspace())
        // With "cde" gone, the cursor is back after the space on line 0.
        assertEquals(listOf("ab_", ""), p.lines())
        assertEquals(0, p.cursorRow)
        assertEquals(2.5f, p.cursorX, 0f)
    }

    @Test
    fun backspaceAcrossAReturnJoinsTheLines() {
        val p = page()
        p.typeAll("a\n")
        assertEquals(1, p.cursorRow)
        p.backspace()
        assertEquals(0, p.cursorRow)
        assertEquals(1f, p.cursorX, 0f)
    }

    @Test
    fun backspaceOnAnEmptyPageIsANoOp() {
        val p = page()
        assertFalse(p.backspace())
        assertTrue(p.isEmpty)
    }

    @Test
    fun tokenAtFindsGlyphsButNotSpaces() {
        val p = page()
        p.typeAll("a 🌙")
        assertEquals(0, p.tokenAt(0, 0.5f))
        assertEquals(-1, p.tokenAt(0, 1.2f))  // the space
        assertEquals(2, p.tokenAt(0, 2.4f))   // the moon, 1.5–3.5
        assertEquals(-1, p.tokenAt(0, 4f))    // past the end
        assertEquals(-1, p.tokenAt(1, 0.5f))  // empty line
    }
}
