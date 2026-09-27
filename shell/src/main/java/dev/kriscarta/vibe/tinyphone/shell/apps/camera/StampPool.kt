package dev.kriscarta.vibe.tinyphone.shell.apps.camera

/**
 * The mirror's stickers (SPEC §3). Each one fades out [lifeMs] after it lands. At most
 * [visible] show at once: when one more lands, the oldest starts fading early instead of
 * vanishing. A few extra slots hold the fading ones, so the pool never grows. Pure Kotlin,
 * JVM-tested; [StampLayer] draws it.
 */
class StampPool(
    val visible: Int = 12,
    private val lifeMs: Long = 5_000L,
    val fadeMs: Long = 400L,
) {

    val capacity = visible + FADE_SLOTS

    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val glyph = IntArray(capacity)
    val bornAt = LongArray(capacity) { NONE }
    val jiggleAt = LongArray(capacity) { NONE }

    /** Set when a sticker is pushed out early by the cap; otherwise it fades at end of life. */
    private val pushedAt = LongArray(capacity) { NONE }

    /** When a sticker starts (or started) fading. */
    fun fadeStart(i: Int): Long =
        if (pushedAt[i] != NONE) minOf(pushedAt[i], bornAt[i] + lifeMs) else bornAt[i] + lifeMs

    /** Still on screen: live, or fading but not yet gone. */
    fun isUsed(i: Int, now: Long): Boolean = bornAt[i] != NONE && now - fadeStart(i) < fadeMs

    fun isLive(i: Int, now: Long): Boolean = bornAt[i] != NONE && now < fadeStart(i)

    fun isFading(i: Int, now: Long): Boolean = isUsed(i, now) && !isLive(i, now)

    fun liveCount(now: Long): Int = (0 until capacity).count { isLive(it, now) }

    /** The soonest moment a live sticker starts fading, or [NONE] if none is live. */
    fun nextFade(now: Long): Long {
        var next = NONE
        for (i in 0 until capacity) {
            if (!isLive(i, now)) continue
            val f = fadeStart(i)
            if (next == NONE || f < next) next = f
        }
        return next
    }

    /** Drops a sticker and returns its slot. */
    fun add(px: Float, py: Float, g: Int, now: Long): Int {
        if (liveCount(now) >= visible) {
            val oldest = (0 until capacity).filter { isLive(it, now) }.minBy { bornAt[it] }
            pushedAt[oldest] = now
        }
        val slot = (0 until capacity).firstOrNull { !isUsed(it, now) }
            // Every slot busy (a storm of taps): take the one that started fading first.
            ?: (0 until capacity).minBy { fadeStart(it) }
        x[slot] = px
        y[slot] = py
        glyph[slot] = g
        bornAt[slot] = now
        pushedAt[slot] = NONE
        jiggleAt[slot] = NONE
        return slot
    }

    /** The newest live sticker within [radius] of a point, or -1. */
    fun hit(px: Float, py: Float, radius: Float, now: Long): Int {
        var best = -1
        for (i in 0 until capacity) {
            if (!isLive(i, now)) continue
            val dx = x[i] - px
            val dy = y[i] - py
            if (dx * dx + dy * dy <= radius * radius && (best < 0 || bornAt[i] > bornAt[best])) best = i
        }
        return best
    }

    fun jiggle(i: Int, now: Long) {
        jiggleAt[i] = now
    }

    companion object {
        const val NONE = Long.MIN_VALUE
        private const val FADE_SLOTS = 4
    }
}
