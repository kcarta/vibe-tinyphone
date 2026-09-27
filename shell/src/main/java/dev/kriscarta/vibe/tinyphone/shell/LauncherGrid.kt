package dev.kriscarta.vibe.tinyphone.shell

import kotlin.math.min

/**
 * Pure layout math for [LauncherView]: how many columns give the biggest square tiles for
 * [n] tiles in a w×h area. A fixed square-ish grid (`ceil(sqrt(n))` columns) wastes most of
 * a tall portrait phone screen; trying every column count and keeping the winner adapts to
 * any aspect ratio. Extracted so it runs on the JVM without a device.
 */
object LauncherGrid {

    /** Columns that maximize tile size; ties go to fewer columns (bigger rows read easier). */
    fun columnsFor(n: Int, w: Float, h: Float, gutter: Float): Int {
        if (n <= 1) return 1
        var best = 1
        var bestSize = tileSize(n, 1, w, h, gutter)
        for (cols in 2..n) {
            val size = tileSize(n, cols, w, h, gutter)
            if (size > bestSize) {
                best = cols
                bestSize = size
            }
        }
        return best
    }

    /** Rows needed for [n] tiles at [cols] per row. */
    fun rowsFor(n: Int, cols: Int): Int = ((n + cols - 1) / cols).coerceAtLeast(1)

    /** Side of each square tile when [n] tiles sit [cols] per row, with [gutter] all round. */
    fun tileSize(n: Int, cols: Int, w: Float, h: Float, gutter: Float): Float {
        val rows = rowsFor(n, cols)
        val cellW = (w - gutter * (cols + 1)) / cols
        val cellH = (h - gutter * (rows + 1)) / rows
        return min(cellW, cellH).coerceAtLeast(0f)
    }
}
