package dev.kriscarta.vibe.tinyphone.shell.apps.keyboard

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import dev.kriscarta.vibe.tinyphone.shell.R

/**
 * The Keyboard's three sounds (synthesized by `tools/gen-keyboard-sounds`) on one
 * [SoundPool]. Created per entry, [release]d in `stop()`. A sound played before its load
 * finishes is silently skipped — only possible in the first instant after entering.
 */
internal class KeyboardSounds(context: Context) {

    private val pool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val click = pool.load(context, R.raw.keyboard_click, 1)
    private val poof = pool.load(context, R.raw.keyboard_poof, 1)
    private val bloop = pool.load(context, R.raw.keyboard_bloop, 1)

    // Tiny LCG for pitch jitter: cheap and allocation-free on the touch path.
    private var seed = 0x2545F491

    /** A key click, pitch-jittered a little so fast typing doesn't sound mechanical. */
    fun click() {
        pool.play(click, CLICK_VOLUME, CLICK_VOLUME, 1, 0, jitter(0.92f, 1.08f))
    }

    fun poof() {
        pool.play(poof, POOF_VOLUME, POOF_VOLUME, 1, 0, jitter(0.9f, 1.1f))
    }

    /** A bloop at [rate] (0.5–2.0, 1 = as recorded), scaled by [loudness] (0–1). */
    fun bloop(rate: Float, loudness: Float = 1f) {
        val v = BLOOP_VOLUME * loudness
        pool.play(bloop, v, v, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    fun release() = pool.release()

    private fun jitter(lo: Float, hi: Float): Float {
        seed = seed * 1103515245 + 12345
        val unit = ((seed ushr 8) and 0xFFFF) / 65535f
        return lo + (hi - lo) * unit
    }

    private companion object {
        const val MAX_STREAMS = 6

        // Modest on purpose (SPEC constraint 7); the WAVs already peak at half scale.
        const val CLICK_VOLUME = 0.6f
        const val POOF_VOLUME = 0.7f
        const val BLOOP_VOLUME = 0.7f
    }
}
