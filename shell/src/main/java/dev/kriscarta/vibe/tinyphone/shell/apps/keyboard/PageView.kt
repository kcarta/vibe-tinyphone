package dev.kriscarta.vibe.tinyphone.shell.apps.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * The notes-app page above the keyboard (SPEC §1): big text that flows like a phone text
 * box ([TypewriterPage]), with a blinking cursor. It animates every change — typed glyphs
 * pop in, deleted ones poof out, a paper feed slides the lines up — and answers taps: a
 * glyph jumps with a bloop, an empty spot ripples.
 */
internal class PageView(context: Context, private val sounds: KeyboardSounds) : View(context) {

    private var page: TypewriterPage? = null
    private var left = 0f
    private var top = 0f
    private var lineHeight = 0f

    // Per-token animation start times, kept in step with the page's tokens.
    private val popAt = ArrayList<Long>()
    private val jumpAt = ArrayList<Long>()
    private var feedAt = NEVER
    private var typedAt = 0L

    // Fixed pools (SPEC constraint 6): with every slot busy, the oldest is recycled.
    private val poofGlyph = arrayOfNulls<String>(POOL)
    private val poofX = FloatArray(POOL)
    private val poofY = FloatArray(POOL)
    private val poofAt = LongArray(POOL) { NEVER }
    private var nextPoof = 0

    private val rippleX = FloatArray(POOL)
    private val rippleY = FloatArray(POOL)
    private val rippleAt = LongArray(POOL) { NEVER }
    private var nextRipple = 0

    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_COLOR }
    private var baseline = 0f   // from a line's top
    private val cursorPaint = Paint().apply { color = CURSOR_COLOR }
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = CURSOR_COLOR
    }

    init {
        setBackgroundColor(Color.WHITE)
    }

    // ---- Typing, called by the keyboard ----

    fun type(glyph: String) {
        val p = page ?: return
        afterAppend(p.type(glyph), popNow = true)
    }

    fun space() {
        val p = page ?: return
        afterAppend(p.space(), popNow = false)
    }

    fun newline() {
        val p = page ?: return
        afterAppend(p.newline(), popNow = false)
    }

    fun backspace() {
        val p = page ?: return
        val last = p.count - 1
        val glyph = if (last >= 0) p.glyph(last) else null
        val gx = if (last >= 0) glyphCenterX(p, last) else 0f
        val gy = if (last >= 0) lineCenterY(p.row(last)) else 0f
        if (!p.backspace()) return
        popAt.removeAt(popAt.size - 1)
        jumpAt.removeAt(jumpAt.size - 1)
        typedAt = SystemClock.uptimeMillis()
        if (glyph != null) {
            val i = nextPoof
            nextPoof = (nextPoof + 1) % POOL
            poofGlyph[i] = glyph
            poofX[i] = gx
            poofY[i] = gy
            poofAt[i] = typedAt
            sounds.poof()
        }
        postInvalidateOnAnimation()
    }

    /** Keeps the animation lists in step: one entry per new token, minus any fed away. */
    private fun afterAppend(dropped: Int, popNow: Boolean) {
        typedAt = SystemClock.uptimeMillis()
        popAt.add(if (popNow) typedAt else NEVER)
        jumpAt.add(NEVER)
        if (dropped > 0) {
            popAt.subList(0, dropped).clear()
            jumpAt.subList(0, dropped).clear()
            feedAt = typedAt
        }
        postInvalidateOnAnimation()
    }

    // ---- Layout ----

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val pad = dp(PAD_DP)
        left = pad
        top = dp(TOP_BAND_DP)
        glyphPaint.textSize = dp(TEXT_DP)
        lineHeight = dp(LINE_DP)
        val fm = glyphPaint.fontMetrics
        baseline = (lineHeight - (fm.descent - fm.ascent)) / 2f - fm.ascent
        val rows = floor((h - top - pad) / lineHeight).toInt().coerceAtLeast(1)
        val width = w - 2 * pad
        if (page?.lineWidth != width || page?.rows != rows) {
            page = TypewriterPage(width, rows) { glyphPaint.measureText(it) }
            popAt.clear()
            jumpAt.clear()
        }
        ripplePaint.strokeWidth = dp(RIPPLE_STROKE_DP)
    }

    private fun glyphCenterX(p: TypewriterPage, i: Int) = left + p.x(i) + p.width(i) / 2f
    private fun lineCenterY(row: Int) = top + (row + 0.5f) * lineHeight

    // ---- Touch: glyphs jump, empty spots ripple ----

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val m = event.actionMasked
        if (m != MotionEvent.ACTION_DOWN && m != MotionEvent.ACTION_POINTER_DOWN) return true
        val p = page ?: return true
        val i = event.actionIndex
        val x = event.getX(i)
        val y = event.getY(i)
        val now = SystemClock.uptimeMillis()
        val row = floor((y - top) / lineHeight).toInt()
        val hit = if (row in 0 until p.rows) p.tokenAt(row, x - left) else -1
        if (hit >= 0) {
            jumpAt[hit] = now
            // Higher lines bloop higher.
            val rate = if (p.rows == 1) 1f else BLOOP_HIGH - (BLOOP_HIGH - BLOOP_LOW) * row / (p.rows - 1)
            sounds.bloop(rate)
        } else {
            val r = nextRipple
            nextRipple = (nextRipple + 1) % POOL
            rippleX[r] = x
            rippleY[r] = y
            rippleAt[r] = now
            sounds.bloop(EMPTY_BLOOP_RATE, EMPTY_BLOOP_LOUDNESS)
        }
        postInvalidateOnAnimation()
        return true
    }

    // ---- Drawing ----

    override fun onDraw(canvas: Canvas) {
        val p = page ?: return
        val now = SystemClock.uptimeMillis()
        var animating = false

        // A paper feed slides everything up from one row lower.
        val feedT = progress(now, feedAt, FEED_MS)
        val feedDy = if (feedT < 1f) {
            animating = true
            val e = 1f - feedT
            lineHeight * e * e
        } else 0f

        for (i in 0 until p.count) {
            val glyph = p.glyph(i) ?: continue
            val x = left + p.x(i)
            var y = top + p.row(i) * lineHeight + feedDy
            var scale = 1f
            val popT = progress(now, popAt[i], POP_MS)
            if (popT < 1f) {
                animating = true
                scale = overshoot(popT)
            }
            val jumpT = progress(now, jumpAt[i], JUMP_MS)
            if (jumpT < 1f) {
                animating = true
                y -= sin(PI * jumpT).toFloat() * lineHeight * JUMP_HEIGHT
            }
            drawGlyph(canvas, glyph, x, y, x + p.width(i) / 2f, y + lineHeight / 2f, scale, 255)
        }

        for (i in 0 until POOL) {
            val t = progress(now, poofAt[i], POOF_MS)
            if (t >= 1f) continue
            animating = true
            val glyph = poofGlyph[i] ?: continue
            // Poofs are stored by centre; draw from the centred glyph's left edge.
            val w = glyphPaint.measureText(glyph)
            val cy = poofY[i] - t * lineHeight * 0.3f
            drawGlyph(canvas, glyph, poofX[i] - w / 2f, cy - lineHeight / 2f, poofX[i], cy,
                1f - t * 0.7f, ((1f - t) * 255).toInt())
        }

        for (i in 0 until POOL) {
            val t = progress(now, rippleAt[i], RIPPLE_MS)
            if (t >= 1f) continue
            animating = true
            ripplePaint.alpha = ((1f - t) * 255).toInt()
            canvas.drawCircle(rippleX[i], rippleY[i], lineHeight * (0.15f + 0.45f * t), ripplePaint)
        }

        // The cursor stays solid while typing, then blinks like a real text field.
        val sinceTyped = now - typedAt
        val cursorOn = sinceTyped < BLINK_MS || (sinceTyped / BLINK_MS) % 2 == 0L
        if (cursorOn && feedT >= 1f) {
            val x = left + p.cursorX
            val y = top + p.cursorRow * lineHeight + lineHeight * 0.12f
            canvas.drawRect(x, y, x + dp(CURSOR_DP), y + lineHeight * 0.76f, cursorPaint)
        }

        if (animating) postInvalidateOnAnimation()
        else postInvalidateDelayed(BLINK_MS - sinceTyped % BLINK_MS)
    }

    /** Draws a glyph with its line's top-left at ([x], [lineTop]), scaled about ([cx], [cy]). */
    private fun drawGlyph(
        canvas: Canvas, glyph: String, x: Float, lineTop: Float, cx: Float, cy: Float,
        scale: Float, alpha: Int,
    ) {
        glyphPaint.alpha = alpha
        if (scale != 1f) {
            canvas.save()
            canvas.scale(scale, scale, cx, cy)
            canvas.drawText(glyph, x, lineTop + baseline, glyphPaint)
            canvas.restore()
        } else {
            canvas.drawText(glyph, x, lineTop + baseline, glyphPaint)
        }
    }

    private fun progress(now: Long, start: Long, duration: Long): Float =
        if (start == NEVER) 1f else ((now - start).toFloat() / duration).coerceIn(0f, 1f)

    /** 0 → 1 with a springy overshoot (the OvershootInterpolator curve), from a small start. */
    private fun overshoot(t: Float): Float {
        val u = t - 1f
        val s = u * u * ((OVERSHOOT + 1f) * u + OVERSHOOT) + 1f
        return POP_FROM + (1f - POP_FROM) * s
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    private companion object {
        const val NEVER = Long.MIN_VALUE / 2

        // Text: big (it's for a toddler) but spaced like a real text box. Side padding, and a
        // top band kept clear of the shell's 🏠 button (16dp margin + 56dp button + breathing
        // room; SPEC constraint 8).
        const val TEXT_DP = 40f
        const val LINE_DP = 54f
        const val PAD_DP = 16f
        const val TOP_BAND_DP = 88f

        const val TEXT_COLOR = 0xFF1C1C1E.toInt()
        const val CURSOR_COLOR = 0xFF007AFF.toInt()  // the iOS text-field blue
        const val CURSOR_DP = 3f
        const val BLINK_MS = 530L

        const val POOL = 8
        const val POP_MS = 260L
        const val POP_FROM = 0.3f
        const val OVERSHOOT = 2.5f
        const val FEED_MS = 220L
        const val JUMP_MS = 380L
        const val JUMP_HEIGHT = 0.4f  // in lines
        const val POOF_MS = 240L
        const val RIPPLE_MS = 450L
        const val RIPPLE_STROKE_DP = 4f

        // Bloop pitch runs from high (top row) to low (bottom row); an empty tap is a
        // quieter, lower bloop.
        const val BLOOP_HIGH = 1.6f
        const val BLOOP_LOW = 0.8f
        const val EMPTY_BLOOP_RATE = 0.7f
        const val EMPTY_BLOOP_LOUDNESS = 0.5f
    }
}
