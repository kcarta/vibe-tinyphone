package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import kotlin.math.abs
import kotlin.math.min

// The busy board's slide controls (SPEC §2). Each follows one finger at a time — the first
// to land — and answers the moment it lands.

/** Tracks the one finger driving a slide control. */
private class OneFinger {
    var id = -1

    /** Returns the pointer index of the driving finger in [e], or -1. */
    fun index(e: MotionEvent): Int = if (id < 0) -1 else e.findPointerIndex(id)
}

/** The xylophone slider: a knob over five bars; every bar it crosses plays its note. */
internal class SliderControl(context: Context, kit: BoardKit) :
    BoardControl(context, kit, 0xFFFFFFFF.toInt()) {

    private val detents = Detents()
    private val finger = OneFinger()
    private var pos = 0f             // in bar units, 0..4
    private var snapFrom = 0f
    private var snapAt = NEVER
    private val flashAt = LongArray(BARS) { NEVER }
    private val bars = Array(BARS) { RectF() }
    private val barPaints = Array(BARS) { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BAR_COLOURS[it] } }
    private val flashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9E9E9E.toInt() }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knobRim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF424242.toInt() }
    private var railY = 0f
    private var knobR = 0f

    override fun onFaceChanged() {
        val slot = face.width() / BARS
        for (i in 0 until BARS) {
            // Xylophone bars get shorter as the notes go up.
            val h = face.height() * (0.95f - 0.09f * i)
            val cx = face.left + slot * (i + 0.5f)
            val w = slot * 0.62f
            bars[i].set(cx - w / 2f, face.centerY() - h / 2f, cx + w / 2f, face.centerY() + h / 2f)
        }
        railY = face.centerY()
        knobR = min(slot * 0.42f, face.height() * 0.32f)
        knobPaint.shader = LinearGradient(
            0f, railY - knobR, 0f, railY + knobR, 0xFFFAFAFA.toInt(), 0xFFBDBDBD.toInt(), Shader.TileMode.CLAMP,
        )
    }

    private fun posAt(x: Float) = ((x - face.left) / (face.width() / BARS) - 0.5f).coerceIn(0f, BARS - 1f)
    private fun barX(p: Float) = face.left + face.width() / BARS * (p + 0.5f)

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> if (finger.id < 0) {
                val i = event.actionIndex
                finger.id = event.getPointerId(i)
                pos = posAt(event.getX(i))
                detents.reset(pos)
                snapAt = NEVER
                play(detents.index)
                press()
            }
            MotionEvent.ACTION_MOVE -> {
                val i = finger.index(event)
                if (i >= 0) {
                    pos = posAt(event.getX(i))
                    val before = detents.index
                    val d = detents.update(pos)
                    // Replay every bar crossed, in order, even on a fast swipe.
                    val step = if (d > 0) 1 else -1
                    for (k in 1..abs(d)) play(before + k * step)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == finger.id) release()
            }
            MotionEvent.ACTION_CANCEL -> release()
        }
        postInvalidateOnAnimation()
        return true
    }

    private fun release() {
        finger.id = -1
        snapFrom = pos
        snapAt = now()
    }

    private fun play(bar: Int) {
        kit.note(bar)
        flashAt[bar] = now()
        tickHaptic()
    }

    override fun drawFace(canvas: Canvas) {
        var animating = false
        val r = dp(6f)
        for (i in 0 until BARS) {
            canvas.drawRoundRect(bars[i], r, r, barPaints[i])
            val t = progress(flashAt[i], FLASH_MS)
            if (t < 1f) {
                animating = true
                flashPaint.alpha = ((1f - t) * 170).toInt()
                canvas.drawRoundRect(bars[i], r, r, flashPaint)
            }
        }
        canvas.drawRect(face.left + dp(4f), railY - dp(3f), face.right - dp(4f), railY + dp(3f), railPaint)
        val sp = progress(snapAt, SNAP_MS)
        val shown = if (finger.id < 0 && sp < 1f) {
            animating = true
            snapFrom + (detents.index - snapFrom) * (1f - (1f - sp) * (1f - sp))
        } else if (finger.id < 0) detents.index.toFloat() else pos
        val kx = barX(shown)
        canvas.drawCircle(kx, railY + dp(2f), knobR, knobRim)
        canvas.drawCircle(kx, railY, knobR, knobPaint)
        if (animating) postInvalidateOnAnimation()
    }

    private companion object {
        const val BARS = 5
        const val FLASH_MS = 300L
        const val SNAP_MS = 150L
        val BAR_COLOURS = intArrayOf(
            0xFFE53935.toInt(), 0xFFFB8C00.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(), 0xFF1E88E5.toInt(),
        )
    }
}

/** A zipper: the pull follows the finger, parting the teeth above it; every tooth ticks. */
internal class ZipperControl(context: Context, kit: BoardKit) :
    BoardControl(context, kit, 0xFF3949AB.toInt()) {

    private val detents = Detents(hysteresis = 0.2f)
    private val finger = OneFinger()
    private var pull = 0f            // in teeth, 0 = zipped (pull at the top)
    private var toothH = 0f
    private var toothW = 0f
    private var top = 0f
    private val tape = RectF()
    private val tapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF283593.toInt() }
    private val liningPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFCDD2.toInt() }
    private val toothPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCFD8DC.toInt() }
    private val pullPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tabPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF90A4AE.toInt() }

    override fun onFaceChanged() {
        // The teeth run the full height of the panel; the pull's tab tucks into the plate's
        // bottom border when the zipper is all the way down.
        top = face.top + dp(4f)
        toothH = (face.bottom - dp(4f) - top) / TEETH
        toothW = min(face.width() * 0.2f, toothH * 2.4f)
        tape.set(face.centerX() - face.width() * 0.34f, face.top, face.centerX() + face.width() * 0.34f, face.bottom)
        pullPaint.shader = LinearGradient(
            face.centerX() - toothW * 1.4f, 0f, face.centerX() + toothW * 1.4f, 0f,
            intArrayOf(0xFF78909C.toInt(), 0xFFECEFF1.toInt(), 0xFF78909C.toInt()), null, Shader.TileMode.CLAMP,
        )
    }

    private fun teethAt(y: Float) = ((y - top) / toothH).coerceIn(0f, TEETH.toFloat())

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> if (finger.id < 0) {
                finger.id = event.getPointerId(event.actionIndex)
                kit.play(BoardKit.Sound.TICK)
                press()
                follow(event.getY(event.actionIndex))
            }
            MotionEvent.ACTION_MOVE -> {
                val i = finger.index(event)
                if (i >= 0) follow(event.getY(i))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                if (event.getPointerId(event.actionIndex) == finger.id) finger.id = -1
            MotionEvent.ACTION_CANCEL -> finger.id = -1
        }
        invalidate()
        return true
    }

    private fun follow(y: Float) {
        pull = teethAt(y)
        val d = detents.update(pull)
        if (d != 0) {
            // One tick per tooth, but a big jump plays one louder tick rather than a pile-up.
            kit.play(BoardKit.Sound.TICK, loudness = min(1f, 0.5f + 0.1f * abs(d)), rate = 1.2f)
            tickHaptic()
        }
    }

    override fun drawFace(canvas: Canvas) {
        val cx = face.centerX()
        canvas.drawRect(tape, tapePaint)
        // Above the pull the zipper is open in a V: widest at the top, closed at the pull.
        if (pull > 0f) {
            val gapTop = face.width() * 0.2f
            val bottomY = top + pull * toothH
            canvas.drawRect(cx - gapTop / 2f, face.top, cx + gapTop / 2f, bottomY, liningPaint)
        }
        for (i in 0 until TEETH) {
            val y = top + i * toothH
            val open = i + 0.5f < pull
            val spread = if (open) face.width() * 0.1f * (pull - i) / pull.coerceAtLeast(1f) + toothW * 0.5f else 0f
            val h = toothH * 0.42f
            // Left and right teeth alternate half a tooth apart, meshing when closed.
            canvas.drawRoundRect(cx - toothW - spread, y, cx + toothW * 0.25f - spread, y + h, h / 3f, h / 3f, toothPaint)
            canvas.drawRoundRect(cx - toothW * 0.25f + spread, y + toothH / 2f, cx + toothW + spread, y + toothH / 2f + h, h / 3f, h / 3f, toothPaint)
        }
        val py = top + pull * toothH
        val pw = toothW * 1.5f
        canvas.drawRoundRect(cx - pw, py - dp(14f), cx + pw, py + dp(14f), dp(7f), dp(7f), pullPaint)
        val tabBottom = minOf(py + dp(50f), height - dp(8f))
        if (tabBottom > py + dp(20f)) {
            canvas.drawRoundRect(cx - dp(11f), py + dp(8f), cx + dp(11f), tabBottom, dp(9f), dp(9f), tabPaint)
        }
    }

    private companion object {
        const val TEETH = 18
    }
}
