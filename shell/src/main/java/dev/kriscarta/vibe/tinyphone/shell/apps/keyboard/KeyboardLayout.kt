package dev.kriscarta.vibe.tinyphone.shell.apps.keyboard

/**
 * Pure key geometry for one keyboard page (SPEC §1), in pixels within a [width]×[height]
 * keyboard area. No Android types, so it's tested on the JVM; [KeyboardView] draws the
 * keys (inset for the gaps between them) and routes touches through [hitTest].
 *
 * Widths are in units of a tenth of the keyboard, like a real phone keyboard:
 *
 * ```
 * LETTERS  q w e r t y u i o p      NUMBERS  1 2 3 4 5 6 7 8 9 0
 *           a s d f g h j k l                 - / : ; ( ) & @ "
 *          ⇧  z x c v b n m  ⌫               .   ,   ?   !   '   ⌫
 *          123 😀 [ space ] return            ABC 😀 [ space ] return
 *
 * EMOJI    [ scrolling emoji strip — EmojiStrip, above stripBottom ]
 *          ABC  <one key per category>  ⌫
 * ```
 */
class KeyboardLayout(
    val width: Float,
    val height: Float,
    val page: Page,
    /** Icons for the emoji page's category keys, in strip order. */
    categoryIcons: List<String> = emptyList(),
) {
    enum class Page { LETTERS, NUMBERS, EMOJI }

    class Key(
        val kind: Kind,
        /** What a CHAR key types (and shows); for others, the text drawn on the key, if any. */
        val label: String,
        /** A CHAR key's label while Shift is on; the same as [label] otherwise. */
        val shiftedLabel: String,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        /** Which category a CATEGORY key jumps to; -1 otherwise. */
        val category: Int = -1,
    ) {
        enum class Kind {
            CHAR, SHIFT, BACKSPACE, SPACE, RETURN, TO_LETTERS, TO_NUMBERS, TO_EMOJI, CATEGORY
        }

        val centerX: Float get() = (left + right) / 2f
        val centerY: Float get() = (top + bottom) / 2f

        /** Squared distance from a point to this key's rect; 0 inside it. */
        fun distanceSq(x: Float, y: Float): Float {
            val dx = if (x < left) left - x else if (x > right) x - right else 0f
            val dy = if (y < top) top - y else if (y > bottom) y - bottom else 0f
            return dx * dx + dy * dy
        }
    }

    /** One row of keys is a quarter of the keyboard. */
    val rowHeight = height / ROWS

    /** A tenth of the width. Declared before [keys], which reads it while initializing. */
    private val unit = width / UNITS

    /**
     * On the emoji page, the strip fills 0 until [stripBottom] and the key row sits below
     * it; on the other pages there is no strip and this is 0.
     */
    val stripBottom: Float = if (page == Page.EMOJI) height - rowHeight else 0f

    val keys: List<Key> = when (page) {
        Page.LETTERS -> letters()
        Page.NUMBERS -> numbers()
        Page.EMOJI -> emoji(categoryIcons)
    }

    /**
     * The key under a point, or the nearest one when the point falls in a gap — so a touch
     * anywhere on the keys always types something (SPEC constraint 6). Returns null only
     * for a point inside the emoji strip, which [EmojiStrip] handles.
     */
    fun hitTest(x: Float, y: Float): Key? {
        if (y < stripBottom) return null
        var best: Key? = null
        var bestD = Float.MAX_VALUE
        for (k in keys) {
            val d = k.distanceSq(x, y)
            if (d < bestD) {
                bestD = d
                best = k
            }
        }
        return best
    }

    private fun letters(): List<Key> {
        val out = ArrayList<Key>()
        charRow(out, 0, "qwertyuiop", startUnits = 0f, keyUnits = 1f)
        charRow(out, 1, "asdfghjkl", startUnits = 0.5f, keyUnits = 1f)
        out += key(Key.Kind.SHIFT, "", 2, 0f, 1.5f)
        charRow(out, 2, "zxcvbnm", startUnits = 1.5f, keyUnits = 1f)
        out += key(Key.Kind.BACKSPACE, "", 2, 8.5f, 1.5f)
        bottomRow(out, Key.Kind.TO_NUMBERS, "123")
        return out
    }

    private fun numbers(): List<Key> {
        val out = ArrayList<Key>()
        charRow(out, 0, "1234567890", startUnits = 0f, keyUnits = 1f)
        charRow(out, 1, "-/:;()&@\"", startUnits = 0.5f, keyUnits = 1f)
        charRow(out, 2, ".,?!'", startUnits = 0f, keyUnits = 1.7f)
        out += key(Key.Kind.BACKSPACE, "", 2, 8.5f, 1.5f)
        bottomRow(out, Key.Kind.TO_LETTERS, "ABC")
        return out
    }

    private fun emoji(icons: List<String>): List<Key> {
        // ABC, one key per category and ⌫ share the row equally.
        val slots = icons.size + 2
        val w = width / slots
        val top = stripBottom
        val out = ArrayList<Key>()
        out += Key(Key.Kind.TO_LETTERS, "ABC", "ABC", 0f, top, w, height)
        icons.forEachIndexed { i, icon ->
            val l = (i + 1) * w
            out += Key(Key.Kind.CATEGORY, icon, icon, l, top, l + w, height, category = i)
        }
        out += Key(Key.Kind.BACKSPACE, "", "", (slots - 1) * w, top, width, height)
        return out
    }

    private fun charRow(
        out: MutableList<Key>, row: Int, chars: String, startUnits: Float, keyUnits: Float,
    ) {
        for (i in chars.indices) {
            val s = chars[i].toString()
            out += key(Key.Kind.CHAR, s, row, startUnits + i * keyUnits, keyUnits,
                shifted = s.uppercase())
        }
    }

    private fun bottomRow(out: MutableList<Key>, toggle: Key.Kind, toggleLabel: String) {
        out += key(toggle, toggleLabel, 3, 0f, 1.25f)
        out += key(Key.Kind.TO_EMOJI, "😀", 3, 1.25f, 1.25f)
        out += key(Key.Kind.SPACE, "space", 3, 2.5f, 5f)
        out += key(Key.Kind.RETURN, "return", 3, 7.5f, 2.5f)
    }

    private fun key(
        kind: Key.Kind, label: String, row: Int, startUnits: Float, units: Float,
        shifted: String = label,
    ): Key {
        val top = row * rowHeight
        // The last key in a row snaps to the right edge so float error never leaves a sliver.
        val end = startUnits + units
        val right = if (end >= UNITS - 1e-3f) width else end * unit
        return Key(kind, label, shifted, startUnits * unit, top, right, top + rowHeight)
    }

    private companion object {
        const val ROWS = 4
        const val UNITS = 10f
    }
}
