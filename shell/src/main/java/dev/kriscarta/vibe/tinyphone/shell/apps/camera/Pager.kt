package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * My photos' swipe-between-photos maths (SPEC §4): where a swipe settles, which photos to
 * keep decoded, and the thumbnail strip's geometry. Pure, JVM-tested; [MyPhotosView]
 * drives it. Offsets are in pixels, page i starting at i × pageWidth.
 */
object Pager {

    /**
     * The page a swipe settles on. A quick flick goes one page in its direction; a slow
     * drag settles on the nearest page. Never more than one page from where the swipe
     * began, and never off either end. [velocity] is px/s in the offset's direction.
     */
    fun snapTarget(
        offset: Float, velocity: Float, pageWidth: Float, count: Int, startPage: Int,
        flingVelocity: Float,
    ): Int {
        if (count <= 0) return 0
        val pos = offset / pageWidth
        val target = when {
            velocity > flingVelocity -> ceil(pos).toInt()
            velocity < -flingVelocity -> floor(pos).toInt()
            else -> pos.roundToInt()
        }
        return target.coerceIn(startPage - 1, startPage + 1).coerceIn(0, count - 1)
    }

    /** The photos to keep decoded at full size: the current one and its neighbours. */
    fun window(current: Int, count: Int): IntRange =
        if (count <= 0) IntRange.EMPTY else (current - 1).coerceAtLeast(0)..(current + 1).coerceAtMost(count - 1)

    /** Thumbnail strip: items [item] wide with [gap] between, in a [viewWidth]-wide strip. */
    class Strip(val item: Float, val gap: Float, val viewWidth: Float) {
        private val pitch get() = item + gap

        /** Left edge of item [i] at a strip scroll of [scroll]. */
        fun left(i: Int, scroll: Float): Float = gap + i * pitch - scroll

        /** The item under x, or -1 if x falls between items or past the end. */
        fun indexAt(x: Float, scroll: Float, count: Int): Int {
            val rel = x + scroll - gap
            if (rel < 0f) return -1
            val i = floor(rel / pitch).toInt()
            if (i >= count || rel - i * pitch > item) return -1
            return i
        }

        fun maxScroll(count: Int): Float =
            (gap + count * pitch - viewWidth).coerceAtLeast(0f)

        /** The scroll that centres item [i], clamped to the strip's ends. */
        fun centre(i: Int, count: Int): Float =
            (gap + i * pitch + item / 2f - viewWidth / 2f).coerceIn(0f, maxScroll(count))
    }
}
