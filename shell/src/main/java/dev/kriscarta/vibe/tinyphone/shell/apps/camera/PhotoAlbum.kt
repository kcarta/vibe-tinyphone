package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import java.util.Locale

/**
 * The toddler's album rules (SPEC §4), as pure functions over file names so they're
 * JVM-tested: names sort in time order, the album keeps the newest [CAP], and saves are
 * rate-limited so shutter-mashing doesn't wipe it. [PhotoStore] does the file I/O.
 */
object PhotoAlbum {

    const val CAP = 60
    private val NAME = Regex("""IMG_\d{13}_\d{2}\.jpg""")

    fun isPhoto(name: String) = NAME.matches(name)

    /**
     * A new photo's name: the time in milliseconds, zero-padded so text order is time
     * order, plus a counter for photos taken in the same millisecond.
     */
    fun nameFor(millis: Long, existing: Collection<String>): String {
        var n = 0
        while (true) {
            val name = String.format(Locale.ROOT, "IMG_%013d_%02d.jpg", millis, n)
            if (name !in existing) return name
            n++
        }
    }

    /** Newest first, as My photos shows them. */
    fun newestFirst(names: Collection<String>): List<String> =
        names.filter(::isPhoto).sortedDescending()

    /** Which photos to delete so only the newest [cap] remain. */
    fun overCap(names: Collection<String>, cap: Int = CAP): List<String> =
        names.filter(::isPhoto).sorted().dropLast(cap)

    /**
     * Downsampling for decode: the largest power of two that keeps the image at least
     * [reqW]×[reqH] — BitmapFactory's inSampleSize.
     */
    fun sampleSize(srcW: Int, srcH: Int, reqW: Int, reqH: Int): Int {
        var s = 1
        while (srcW / (s * 2) >= reqW && srcH / (s * 2) >= reqH) s *= 2
        return s
    }
}

/** At most one save per [intervalMs]; everything in between only flashes (SPEC §4). */
class SaveGate(private val intervalMs: Long = 400L) {
    private var last = Long.MIN_VALUE

    fun tryAcquire(now: Long): Boolean {
        if (last != Long.MIN_VALUE && now - last < intervalMs) return false
        last = now
        return true
    }
}
