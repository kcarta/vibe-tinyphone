package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

/**
 * Where the seven controls sit on the board (SPEC §2): four rows below the top band, each
 * row split across the full width. The big-control rows get the most height, so the switch
 * and knob are the largest things on the board.
 *
 * ```
 * [ switch  ] [  knob   ]    tall row
 * [      slider         ]    short row
 * [zipper][ door ][roller]   tall row
 * [      abacus         ]    short row
 * ```
 *
 * Pure Kotlin: [BusyBoardView] lays its children out from [rects], and the JVM tests check
 * the tiling and the minimum sizes (toddler fingers).
 */
object BoardLayout {

    enum class Slot { SWITCH, KNOB, SLIDER, ZIPPER, DOOR, ROLLER, ABACUS }

    private class Row(val weight: Float, val slots: List<Slot>)

    private val ROWS = listOf(
        Row(3f, listOf(Slot.SWITCH, Slot.KNOB)),
        Row(1.6f, listOf(Slot.SLIDER)),
        Row(3f, listOf(Slot.ZIPPER, Slot.DOOR, Slot.ROLLER)),
        Row(1.6f, listOf(Slot.ABACUS)),
    )

    class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width get() = right - left
        val height get() = bottom - top
    }

    /**
     * Each slot's rect, indexed by [Slot.ordinal], for a [width]×[height] board whose top
     * [topBand] stays empty. [gutter] separates panels and edges.
     */
    fun rects(width: Float, height: Float, topBand: Float, gutter: Float): List<Rect> {
        val out = arrayOfNulls<Rect>(Slot.entries.size)
        val unit = (height - topBand - gutter * ROWS.size) / ROWS.sumOf { it.weight.toDouble() }.toFloat()
        var top = topBand
        for (row in ROWS) {
            val h = row.weight * unit
            val w = (width - gutter * (row.slots.size + 1)) / row.slots.size
            row.slots.forEachIndexed { i, slot ->
                val left = gutter + i * (w + gutter)
                out[slot.ordinal] = Rect(left, top, left + w, top + h)
            }
            top += h + gutter
        }
        return out.map { it!! }
    }
}
