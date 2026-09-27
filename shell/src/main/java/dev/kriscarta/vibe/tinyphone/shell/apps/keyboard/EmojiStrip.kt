package dev.kriscarta.vibe.tinyphone.shell.apps.keyboard

import kotlin.math.floor

/**
 * Pure geometry of the emoji keyboard's sideways-scrolling strip (SPEC §1): [rows] rows of
 * square cells, filled column by column like the iPhone's, with each category starting on
 * a fresh column. Emoji are addressed by a global index — category by category, in order
 * — and positions are in pixels for a given [cell] size. [KeyboardView] draws it and
 * scrolls it; the JVM tests pin the mapping.
 */
class EmojiStrip(counts: IntArray, val rows: Int, val cell: Float) {

    init {
        require(rows > 0 && cell > 0f) { "strip needs rows and a cell size" }
        require(counts.isNotEmpty() && counts.all { it > 0 }) { "every category needs emoji" }
    }

    private val counts = counts.copyOf()
    val categoryCount: Int = counts.size

    /** First column of each category. */
    private val startCol = IntArray(categoryCount)

    /** Global index of each category's first emoji. */
    private val base = IntArray(categoryCount)

    val totalColumns: Int
    val totalEmoji: Int

    init {
        var col = 0
        var index = 0
        for (c in 0 until categoryCount) {
            startCol[c] = col
            base[c] = index
            col += (counts[c] + rows - 1) / rows
            index += counts[c]
        }
        totalColumns = col
        totalEmoji = index
    }

    val contentWidth: Float get() = totalColumns * cell

    /** How far the strip can scroll in a view [viewWidth] wide. */
    fun maxOffset(viewWidth: Float): Float = (contentWidth - viewWidth).coerceAtLeast(0f)

    /** The scroll offset a category key jumps to: its first column at the left edge. */
    fun offsetFor(category: Int, viewWidth: Float): Float =
        (startCol[category] * cell).coerceAtMost(maxOffset(viewWidth))

    /**
     * The category whose key is highlighted at a scroll offset: the last one whose jump
     * offset has been reached. A category jump therefore always highlights its own key.
     */
    fun categoryAt(offset: Float, viewWidth: Float): Int {
        var result = 0
        for (c in 1 until categoryCount) {
            if (offsetFor(c, viewWidth) <= offset + HALF_PX) result = c
        }
        return result
    }

    /** The category a column belongs to. */
    fun categoryOfColumn(col: Int): Int {
        var result = 0
        for (c in 1 until categoryCount) if (startCol[c] <= col) result = c
        return result
    }

    /** Global index of the emoji in a cell, or -1 for an empty cell or one off the strip. */
    fun indexAtCell(col: Int, row: Int): Int {
        if (col < 0 || col >= totalColumns || row < 0 || row >= rows) return -1
        val c = categoryOfColumn(col)
        val i = (col - startCol[c]) * rows + row
        return if (i < counts[c]) base[c] + i else -1
    }

    /**
     * The emoji under a point ([x], [y] relative to the strip's top-left) at a scroll
     * [offset]. Points beyond the ends or rows clamp in, and an empty cell at the end of a
     * category resolves to that category's last emoji — a touch always lands on one
     * (SPEC constraint 6).
     */
    fun indexAt(x: Float, y: Float, offset: Float): Int {
        val col = floor((x + offset) / cell).toInt().coerceIn(0, totalColumns - 1)
        val row = floor(y / cell).toInt().coerceIn(0, rows - 1)
        val i = indexAtCell(col, row)
        if (i >= 0) return i
        val c = categoryOfColumn(col)
        return base[c] + counts[c] - 1
    }

    /** The column an emoji (by global index) sits in. */
    fun columnOf(index: Int): Int {
        val c = categoryOfIndex(index)
        return startCol[c] + (index - base[c]) / rows
    }

    /** The row an emoji (by global index) sits in. */
    fun rowOf(index: Int): Int = (index - base[categoryOfIndex(index)]) % rows

    fun categoryOfIndex(index: Int): Int {
        var result = 0
        for (c in 1 until categoryCount) if (base[c] <= index) result = c
        return result
    }

    private companion object {
        const val HALF_PX = 0.5f
    }
}
