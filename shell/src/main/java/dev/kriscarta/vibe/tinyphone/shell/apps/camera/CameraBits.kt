package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.media.AudioAttributes
import android.media.SoundPool
import android.view.View
import dev.kriscarta.vibe.tinyphone.shell.R

/** The camera mini-apps' sounds (`tools/gen-camera-sounds`), one pool per entry. */
internal class CameraSounds(context: Context) {

    private val pool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val shutter = pool.load(context, R.raw.camera_shutter, 1)
    private val pop = pool.load(context, R.raw.camera_pop, 1)
    private val boing = pool.load(context, R.raw.camera_boing, 1)
    private val click = pool.load(context, R.raw.camera_click, 1)

    fun shutter() = play(shutter)
    fun pop(rate: Float = 1f) = play(pop, rate)
    fun boing() = play(boing)
    fun click() = play(click)

    private fun play(id: Int, rate: Float = 1f) {
        pool.play(id, VOLUME, VOLUME, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    fun release() = pool.release()

    private companion object {
        const val VOLUME = 0.7f // modest on purpose (SPEC constraint 7)
    }
}

/**
 * What shows instead of the picture when there's no camera to use — no permission, no
 * camera, or a camera that failed (SPEC §3, §4): a sleeping camera on a soft background.
 */
internal class SleepingCamera(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    init {
        setBackgroundColor(0xFF37474F.toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val size = minOf(width, height) * 0.28f
        paint.textSize = size
        val cx = width / 2f
        val cy = height * 0.42f
        canvas.drawText("😴", cx, cy - size * 0.1f, paint)
        paint.textSize = size * 0.6f
        canvas.drawText("📷", cx, cy + size * 0.75f, paint)
    }
}
