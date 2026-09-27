package dev.kriscarta.vibe.tinyphone.shell.apps.keyboard

/**
 * The page's text, laid out like a phone text box (SPEC §1): glyphs sit at their natural
 * widths, lines wrap between words, and a word longer than a line breaks mid-word. Pure
 * Kotlin — no Android — so it's simulated in JVM tests; [PageView] draws it and animates
 * the changes. Widths come from [measure] (a Paint in the app, fixed numbers in tests) and
 * are measured once, when a token is added.
 *
 * The content is a list of tokens — a glyph, a space, or a newline. The cursor sits after
 * the last one. Whenever the cursor would land below the last of [rows] lines, the paper
 * feeds: the top line's tokens are dropped and everything slides up — so the page never
 * fills up.
 */
class TypewriterPage(
    val lineWidth: Float,
    val rows: Int,
    private val measure: (String) -> Float,
) {
    init {
        require(lineWidth > 0f && rows > 0) { "page needs room for a line" }
    }

    private val tokens = ArrayList<String>()
    private val widths = ArrayList<Float>()
    private val rowOf = ArrayList<Int>()
    private val xOf = ArrayList<Float>()

    var cursorRow = 0
        private set
    var cursorX = 0f
        private set

    val count: Int get() = tokens.size
    val isEmpty: Boolean get() = tokens.isEmpty()

    /** The glyph token [i] shows, or null for a space or a newline. */
    fun glyph(i: Int): String? = tokens[i].takeIf { it != SPACE && it != NEWLINE }

    fun row(i: Int): Int = rowOf[i]
    fun x(i: Int): Float = xOf[i]
    fun width(i: Int): Float = widths[i]

    /** Types a glyph at the cursor. Returns how many tokens fed off the top (0 if none). */
    fun type(glyph: String): Int {
        require(glyph != SPACE && glyph != NEWLINE) { "use space() / newline()" }
        return append(glyph)
    }

    fun space(): Int = append(SPACE)

    fun newline(): Int = append(NEWLINE)

    /** Removes the last token. False (a no-op) on an empty page. */
    fun backspace(): Boolean {
        if (tokens.isEmpty()) return false
        tokens.removeAt(tokens.size - 1)
        widths.removeAt(widths.size - 1)
        layout()
        return true
    }

    /** The glyph token under a point on [row] at [x], or -1 (a space, past the end, nothing). */
    fun tokenAt(row: Int, x: Float): Int {
        for (i in tokens.indices) {
            if (rowOf[i] != row || glyph(i) == null) continue
            if (x >= xOf[i] && x < xOf[i] + widths[i]) return i
        }
        return -1
    }

    private fun append(token: String): Int {
        tokens.add(token)
        widths.add(if (token == NEWLINE) 0f else measure(token))
        layout()
        var dropped = 0
        while (cursorRow >= rows) dropped += feed()
        return dropped
    }

    /** Drops the top line's tokens (including a newline that ends it) and lays out again. */
    private fun feed(): Int {
        var drop = 0
        while (drop < tokens.size && rowOf[drop] == 0) drop++
        tokens.subList(0, drop).clear()
        widths.subList(0, drop).clear()
        layout()
        return drop
    }

    /**
     * Greedy word wrap from the top, like a real text box.
     * - A glyph that doesn't fit takes its whole word to the next line — unless the word
     *   alone is wider than a line, which then breaks at the glyph.
     * - One space may hang past the line's end; the cursor then waits at the start of the
     *   next line. Any further space starts that line, so held-down space keeps showing.
     */
    private fun layout() {
        rowOf.clear()
        xOf.clear()
        var row = 0
        var x = 0f
        var lineStart = 0
        for (i in tokens.indices) {
            val t = tokens[i]
            if (t == NEWLINE) {
                place(row, x)
                row++
                x = 0f
                lineStart = i + 1
                continue
            }
            val w = widths[i]
            if (t == SPACE) {
                // Only once a space already hangs does the next one start a new line.
                if (x > lineWidth) {
                    row++
                    x = 0f
                    lineStart = i
                }
            } else if (x > 0f && x + w > lineWidth) {
                var wordStart = i
                while (wordStart > lineStart && tokens[wordStart - 1] != SPACE) wordStart--
                var wordW = 0f
                for (k in wordStart..i) wordW += widths[k]
                row++
                x = 0f
                if (wordStart > lineStart && wordW <= lineWidth) {
                    // Carry the word so far down to the new line.
                    for (k in wordStart until i) {
                        rowOf[k] = row
                        xOf[k] = x
                        x += widths[k]
                    }
                    lineStart = wordStart
                } else {
                    lineStart = i
                }
            }
            place(row, x)
            x += w
        }
        if (x > lineWidth) {
            cursorRow = row + 1
            cursorX = 0f
        } else {
            cursorRow = row
            cursorX = x
        }
    }

    private fun place(row: Int, x: Float) {
        rowOf.add(row)
        xOf.add(x)
    }

    private companion object {
        const val SPACE = " "
        const val NEWLINE = "\n"
    }
}
