package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import dev.kriscarta.vibe.tinyphone.shell.R

/**
 * Everything the board's controls share per entry (SPEC §2): one [SoundPool] with the
 * synthesized sounds (`tools/gen-busyboard-sounds`). Created in `start()`, [release]d in
 * `stop()`.
 */
internal class BoardKit(context: Context) {

    enum class Sound { CLICK, TICK, CREAK, POP, CLUNK, CLACK, KNOCK }

    private val pool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val soundIds = IntArray(Sound.entries.size)
    private val noteIds: IntArray

    init {
        val raw = mapOf(
            Sound.CLICK to R.raw.busy_click, Sound.TICK to R.raw.busy_tick,
            Sound.CREAK to R.raw.busy_creak, Sound.POP to R.raw.busy_pop,
            Sound.CLUNK to R.raw.busy_clunk, Sound.CLACK to R.raw.busy_clack,
            Sound.KNOCK to R.raw.busy_knock,
        )
        for ((s, res) in raw) soundIds[s.ordinal] = pool.load(context, res, 1)
        noteIds = intArrayOf(
            R.raw.busy_note_c, R.raw.busy_note_d, R.raw.busy_note_e,
            R.raw.busy_note_g, R.raw.busy_note_a,
        ).map { pool.load(context, it, 1) }.toIntArray()
    }

    fun play(sound: Sound, loudness: Float = 1f, rate: Float = 1f) {
        val v = VOLUME * loudness.coerceIn(0f, 1f)
        pool.play(soundIds[sound.ordinal], v, v, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    /** Xylophone note [i] (0–4: C D E G A). */
    fun note(i: Int) {
        pool.play(noteIds[i.coerceIn(0, noteIds.size - 1)], VOLUME, VOLUME, 1, 0, 1f)
    }

    fun release() = pool.release()

    private companion object {
        const val MAX_STREAMS = 8
        const val VOLUME = 0.7f       // modest on purpose (SPEC constraint 7)
    }
}
