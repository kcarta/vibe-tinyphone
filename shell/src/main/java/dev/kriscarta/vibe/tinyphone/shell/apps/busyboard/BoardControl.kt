package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * One control on the busy board: a raised coloured plate with a screw in each corner
 * (drawn here) and whatever the control draws on its face (drawn by the subclass, inside
 * [face]). Each control is its own view, so the framework's event splitting gives every
 * finger its own control (SPEC §2).
 */
internal abstract class BoardControl(
    context: Context,
    protected val kit: BoardKit,
    plateColor: Int,
) : View(context) {

    /** Where the control draws, inside the plate's border. */
    protected val face = RectF()

    private val plate = RectF()
    private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = plateColor }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darker(plateColor, 0.72f) }
    private val screwPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SCREW }
    private val slotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SCREW_SLOT
        strokeCap = Paint.Cap.ROUND
    }
    private var radius = 0f
    private var screwR = 0f

    init {
        isHapticFeedbackEnabled = true
    }

    final override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val edge = dp(EDGE_DP)
        plate.set(0f, 0f, w.toFloat(), h - edge)
        radius = dp(RADIUS_DP)
        screwR = dp(SCREW_DP)
        slotPaint.strokeWidth = dp(1.2f)
        val pad = dp(PAD_DP)
        face.set(pad, pad, w - pad, h - edge - pad)
        onFaceChanged()
    }

    /** Called after [face] changes: build gradients, paths and sizes here, not in draw. */
    protected open fun onFaceChanged() {}

    final override fun onDraw(canvas: Canvas) {
        // The plate's darker bottom edge makes it look raised off the wood.
        canvas.drawRoundRect(0f, dp(EDGE_DP), width.toFloat(), height.toFloat(), radius, radius, edgePaint)
        canvas.drawRoundRect(plate, radius, radius, platePaint)
        val inset = screwR * 2.2f
        drawScrew(canvas, plate.left + inset, plate.top + inset)
        drawScrew(canvas, plate.right - inset, plate.top + inset)
        drawScrew(canvas, plate.left + inset, plate.bottom - inset)
        drawScrew(canvas, plate.right - inset, plate.bottom - inset)
        drawFace(canvas)
    }

    protected abstract fun drawFace(canvas: Canvas)

    private fun drawScrew(canvas: Canvas, x: Float, y: Float) {
        canvas.drawCircle(x, y, screwR, screwPaint)
        val s = screwR * 0.6f
        canvas.drawLine(x - s, y - s * 0.4f, x + s, y + s * 0.4f, slotPaint)
    }

    // ---- Helpers for subclasses ----

    protected fun dp(v: Float) = v * resources.displayMetrics.density

    protected fun press() = performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)

    protected fun tickHaptic() = performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    protected fun now(): Long = SystemClock.uptimeMillis()

    /** 0 → 1 over [ms] since [start]; 1 if [start] is [NEVER]. */
    protected fun progress(start: Long, ms: Long): Float =
        if (start == NEVER) 1f else ((now() - start).toFloat() / ms).coerceIn(0f, 1f)

    private var lastFrameNanos = 0L

    /** Seconds since the previous animation frame, capped so a hiccup doesn't teleport. */
    protected fun frameDt(): Float {
        val t = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 1f / 60f else (t - lastFrameNanos) / 1e9f
        lastFrameNanos = t
        return dt.coerceIn(0f, MAX_DT)
    }

    /** Call when an animation starts, so the first [frameDt] isn't the idle gap. */
    protected fun restartFrames() {
        lastFrameNanos = System.nanoTime()
    }

    companion object {
        const val NEVER = Long.MIN_VALUE / 2
        private const val MAX_DT = 1f / 20f

        private const val EDGE_DP = 4f
        private const val RADIUS_DP = 14f
        private const val SCREW_DP = 3.5f
        private const val PAD_DP = 12f
        private const val SCREW = 0xFFB8BCC2.toInt()
        private const val SCREW_SLOT = 0xFF6B7078.toInt()

        fun darker(color: Int, f: Float): Int {
            val r = ((color shr 16) and 0xFF) * f
            val g = ((color shr 8) and 0xFF) * f
            val b = (color and 0xFF) * f
            return (color and 0xFF000000.toInt()) or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
        }
    }
}
