package dev.kriscarta.vibe.tinyphone.shell.apps.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import dev.kriscarta.vibe.tinyphone.shell.apps.keyboard.KeyboardLayout.Key
import dev.kriscarta.vibe.tinyphone.shell.apps.keyboard.KeyboardLayout.Page
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The on-screen keyboard (SPEC §1): letters, 123 and the scrolling emoji strip, drawn to
 * look like a real phone keyboard. Geometry comes from [KeyboardLayout] and [EmojiStrip],
 * tap-vs-drag on the strip from [StripTouch]; this class draws and wires the events.
 *
 * Keys fire on touch-down. Strip emoji highlight on touch-down and type on release, so a
 * drag can scroll instead. Key popovers draw above the view's top edge, over the page —
 * the parent turns off child clipping for that.
 */
internal class KeyboardView(
    context: Context,
    private val categories: List<KeyboardApp.Category>,
    private val sounds: KeyboardSounds,
    private val listener: Listener,
) : View(context) {

    interface Listener {
        fun onGlyph(glyph: String)
        fun onSpace()
        fun onReturn()
        fun onBackspace()
    }

    private var page = Page.LETTERS
    private var shifted = false
    private var layouts: Array<KeyboardLayout>? = null
    private val layout: KeyboardLayout? get() = layouts?.get(page.ordinal)

    // ---- The emoji strip ----
    private val emoji: Array<String> = categories.flatMap { it.emoji }.toTypedArray()
    private var strip: EmojiStrip? = null
    private var offset = 0f
    private val scroller = OverScroller(context)
    private var velocity: VelocityTracker? = null
    private val stripTouch = StripTouch(
        maxOf(ViewConfiguration.get(context).scaledTouchSlop.toFloat(), dp(MIN_SLOP_DP))
    )
    private var scrollLastX = 0f

    // What each finger (by pointer id) is holding: a key, or an emoji in the strip.
    private val pressedKey = arrayOfNulls<Key>(MAX_POINTERS)
    private val stripPressed = IntArray(MAX_POINTERS) { -1 }

    // ---- Paint ----
    private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = KEY_SHADOW }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = LABEL_COLOR
    }
    private val smallLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = LABEL_COLOR
    }
    private val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val popPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = LABEL_COLOR
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = LABEL_COLOR
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val rect = RectF()
    private val path = Path()
    private var radius = 0f

    init {
        setBackgroundColor(KEYBOARD_BG)
        isHapticFeedbackEnabled = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val icons = categories.map { it.icon }
        layouts = Array(Page.entries.size) {
            KeyboardLayout(w.toFloat(), h.toFloat(), Page.entries[it], icons)
        }
        val emojiLayout = layouts!![Page.EMOJI.ordinal]
        strip = EmojiStrip(
            categories.map { it.emoji.size }.toIntArray(), STRIP_ROWS,
            emojiLayout.stripBottom / STRIP_ROWS,
        )
        offset = offset.coerceIn(0f, strip!!.maxOffset(w.toFloat()))

        val rowH = emojiLayout.rowHeight
        labelPaint.textSize = rowH * LABEL_SIZE
        smallLabelPaint.textSize = rowH * SMALL_LABEL_SIZE
        popPaint.textSize = rowH * POPOVER_SIZE
        emojiPaint.textSize = strip!!.cell * STRIP_EMOJI_SIZE
        iconPaint.strokeWidth = dp(ICON_STROKE_DP)
        radius = dp(KEY_RADIUS_DP)
    }

    // ---- Touch ----

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val lay = layout ?: return true
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            velocity?.clear()
        }
        val vt = velocity ?: VelocityTracker.obtain().also { velocity = it }
        vt.addMovement(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = event.actionIndex
                val id = event.getPointerId(i)
                val x = event.getX(i)
                val y = event.getY(i)
                if (id < MAX_POINTERS) {
                    if (page == Page.EMOJI && y < lay.stripBottom) stripDown(id, x, y)
                    else lay.hitTest(x, y)?.let { press(id, it) }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val id = event.getPointerId(i)
                    if (id >= MAX_POINTERS) continue
                    stripMove(id, event.getX(i), event.getY(i))
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = event.getPointerId(event.actionIndex)
                if (id < MAX_POINTERS) release(id)
            }
            MotionEvent.ACTION_CANCEL -> clearTouches()
        }
        invalidate()
        return true
    }

    private fun press(id: Int, key: Key) {
        pressedKey[id] = key
        when (key.kind) {
            Key.Kind.CHAR -> listener.onGlyph(if (shifted) key.shiftedLabel else key.label)
            Key.Kind.SPACE -> listener.onSpace()
            Key.Kind.RETURN -> listener.onReturn()
            Key.Kind.BACKSPACE -> listener.onBackspace()
            Key.Kind.SHIFT -> shifted = !shifted
            Key.Kind.TO_LETTERS -> switchTo(Page.LETTERS)
            Key.Kind.TO_NUMBERS -> switchTo(Page.NUMBERS)
            Key.Kind.TO_EMOJI -> switchTo(Page.EMOJI)
            Key.Kind.CATEGORY -> jumpTo(key.category)
        }
        sounds.click()
        haptic()
    }

    private fun switchTo(p: Page) {
        clearTouches()
        page = p
    }

    private fun jumpTo(category: Int) {
        val s = strip ?: return
        val target = s.offsetFor(category, width.toFloat())
        scroller.forceFinished(true)
        // Rounded, not truncated: landing a pixel short would highlight the previous category.
        val start = offset.roundToInt()
        scroller.startScroll(start, 0, target.roundToInt() - start, 0, JUMP_MS)
        postInvalidateOnAnimation()
    }

    private fun stripDown(id: Int, x: Float, y: Float) {
        val s = strip ?: return
        when (stripTouch.down(id, x, y, flinging = !scroller.isFinished)) {
            StripTouch.Action.STOP_FLING -> scroller.forceFinished(true)
            StripTouch.Action.PRESS -> {
                stripPressed[id] = s.indexAt(x, y, offset)
                haptic()
            }
            else -> {}
        }
    }

    private fun stripMove(id: Int, x: Float, y: Float) {
        val s = strip ?: return
        when (stripTouch.move(id, x, y)) {
            StripTouch.Action.START_SCROLL -> {
                stripPressed.fill(-1)
                scrollLastX = x
            }
            StripTouch.Action.SCROLL -> {
                offset = (offset - (x - scrollLastX)).coerceIn(0f, s.maxOffset(width.toFloat()))
                scrollLastX = x
            }
            else -> {}
        }
    }

    private fun release(id: Int) {
        pressedKey[id] = null
        when (stripTouch.up(id)) {
            StripTouch.Action.COMMIT -> {
                val i = stripPressed[id]
                if (i >= 0) {
                    listener.onGlyph(emoji[i])
                    sounds.click()
                }
            }
            StripTouch.Action.FLING -> fling(id)
            else -> {}
        }
        stripPressed[id] = -1
    }

    private fun fling(id: Int) {
        val s = strip ?: return
        val vt = velocity ?: return
        vt.computeCurrentVelocity(1000)
        val vx = vt.getXVelocity(id)
        scroller.fling(
            offset.toInt(), 0, (-vx).toInt(), 0,
            0, s.maxOffset(width.toFloat()).toInt(), 0, 0,
        )
        postInvalidateOnAnimation()
    }

    private fun clearTouches() {
        pressedKey.fill(null)
        stripPressed.fill(-1)
        stripTouch.cancel()
    }

    private fun haptic() {
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            offset = scroller.currX.toFloat()
            postInvalidateOnAnimation()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        velocity?.recycle()
        velocity = null
    }

    // ---- Drawing ----

    override fun onDraw(canvas: Canvas) {
        val lay = layout ?: return
        if (page == Page.EMOJI) drawEmojiPage(canvas, lay) else drawKeys(canvas, lay)
        drawPopovers(canvas, lay)
    }

    private fun drawKeys(canvas: Canvas, lay: KeyboardLayout) {
        val insetX = dp(KEY_INSET_X_DP)
        val insetY = dp(KEY_INSET_Y_DP)
        for (key in lay.keys) {
            rect.set(key.left + insetX, key.top + insetY, key.right - insetX, key.bottom - insetY)
            val light = key.kind == Key.Kind.CHAR || key.kind == Key.Kind.SPACE ||
                (key.kind == Key.Kind.SHIFT && shifted)
            val down = isPressed(key) && key.kind != Key.Kind.CHAR
            facePaint.color = if (light != down) KEY_LIGHT else KEY_DARK
            rect.offset(0f, dp(1f))
            canvas.drawRoundRect(rect, radius, radius, shadowPaint)
            rect.offset(0f, -dp(1f))
            canvas.drawRoundRect(rect, radius, radius, facePaint)
            drawKeyLabel(canvas, key)
        }
    }

    private fun drawKeyLabel(canvas: Canvas, key: Key) {
        val cx = key.centerX
        val cy = key.centerY
        when (key.kind) {
            Key.Kind.CHAR ->
                drawCentered(canvas, if (shifted) key.shiftedLabel else key.label, cx, cy, labelPaint)
            Key.Kind.CATEGORY -> drawCentered(canvas, key.label, cx, cy, labelPaint)
            Key.Kind.SHIFT -> drawShift(canvas, cx, cy, filled = shifted)
            Key.Kind.BACKSPACE -> drawBackspace(canvas, cx, cy)
            else -> drawCentered(canvas, key.label, cx, cy, smallLabelPaint)
        }
    }

    private fun drawEmojiPage(canvas: Canvas, lay: KeyboardLayout) {
        val s = strip ?: return
        val cell = s.cell
        canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), lay.stripBottom)
        val first = floor(offset / cell).toInt().coerceAtLeast(0)
        val last = minOf(s.totalColumns - 1, ceil((offset + width) / cell).toInt())
        for (col in first..last) {
            val left = col * cell - offset
            for (row in 0 until s.rows) {
                val i = s.indexAtCell(col, row)
                if (i < 0) continue
                if (isStripPressed(i)) {
                    rect.set(left, row * cell, left + cell, (row + 1) * cell)
                    rect.inset(dp(2f), dp(2f))
                    facePaint.color = KEY_DARK
                    canvas.drawRoundRect(rect, radius, radius, facePaint)
                }
                drawCentered(canvas, emoji[i], left + cell / 2f, (row + 0.5f) * cell, emojiPaint)
            }
        }
        canvas.restore()

        // Bottom row: plain icons, as on a real emoji keyboard; the current category's
        // icon sits on a highlight that follows the scroll.
        val current = s.categoryAt(offset, width.toFloat())
        for (key in lay.keys) {
            if ((key.kind == Key.Kind.CATEGORY && key.category == current) || isPressed(key)) {
                val r = minOf(key.right - key.left, key.bottom - key.top) * 0.42f
                facePaint.color = KEY_DARK
                canvas.drawCircle(key.centerX, key.centerY, r, facePaint)
            }
            drawKeyLabel(canvas, key)
        }
    }

    private fun drawPopovers(canvas: Canvas, lay: KeyboardLayout) {
        for (id in 0 until MAX_POINTERS) {
            val key = pressedKey[id]
            if (key != null && key.kind == Key.Kind.CHAR) {
                val faceW = key.right - key.left - 2 * dp(KEY_INSET_X_DP)
                val faceH = key.bottom - key.top - 2 * dp(KEY_INSET_Y_DP)
                drawBalloon(
                    canvas, if (shifted) key.shiftedLabel else key.label, popPaint,
                    key.centerX, key.bottom - dp(KEY_INSET_Y_DP),
                    maxOf(faceW * 1.5f, dp(48f)), faceH * 2.2f,
                )
            }
            val i = stripPressed[id]
            val s = strip
            if (i >= 0 && s != null && page == Page.EMOJI) {
                val cell = s.cell
                val cx = s.columnOf(i) * cell - offset + cell / 2f
                val bottom = (s.rowOf(i) + 1) * cell
                drawBalloon(canvas, emoji[i], emojiPaint, cx, bottom, cell * 1.5f, cell * 2.3f)
            }
        }
    }

    /** A real-keyboard key popover: a rounded balloon rising from the key, glyph enlarged. */
    private fun drawBalloon(
        canvas: Canvas, glyph: String, paint: Paint, cx: Float, bottom: Float, w: Float, h: Float,
    ) {
        val left = (cx - w / 2f).coerceIn(0f, width - w)
        rect.set(left, bottom - h, left + w, bottom)
        rect.offset(0f, dp(1f))
        canvas.drawRoundRect(rect, radius * 2, radius * 2, shadowPaint)
        rect.offset(0f, -dp(1f))
        facePaint.color = KEY_LIGHT
        canvas.drawRoundRect(rect, radius * 2, radius * 2, facePaint)
        val size = paint.textSize
        paint.textSize = size * POPOVER_SCALE
        drawCentered(canvas, glyph, rect.centerX(), rect.top + h * 0.3f, paint)
        paint.textSize = size
    }

    private fun drawCentered(canvas: Canvas, text: String, cx: Float, cy: Float, paint: Paint) {
        // descent + ascent is negative; half of it lifts the baseline to center the glyph.
        val shift = -(paint.descent() + paint.ascent()) / 2f
        canvas.drawText(text, cx, cy + shift, paint)
    }

    /** ⇧ as a drawn outline arrow (filled while Shift is on) — no font dependency. */
    private fun drawShift(canvas: Canvas, cx: Float, cy: Float, filled: Boolean) {
        val u = labelPaint.textSize * 0.45f
        path.reset()
        path.moveTo(cx, cy - u)
        path.lineTo(cx + u, cy)
        path.lineTo(cx + u * 0.45f, cy)
        path.lineTo(cx + u * 0.45f, cy + u * 0.8f)
        path.lineTo(cx - u * 0.45f, cy + u * 0.8f)
        path.lineTo(cx - u * 0.45f, cy)
        path.lineTo(cx - u, cy)
        path.close()
        iconPaint.style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        canvas.drawPath(path, iconPaint)
    }

    /** ⌫ as a drawn tag shape with an ×. */
    private fun drawBackspace(canvas: Canvas, cx: Float, cy: Float) {
        val u = labelPaint.textSize * 0.4f
        path.reset()
        path.moveTo(cx - u * 1.5f, cy)
        path.lineTo(cx - u * 0.7f, cy - u)
        path.lineTo(cx + u * 1.3f, cy - u)
        path.lineTo(cx + u * 1.3f, cy + u)
        path.lineTo(cx - u * 0.7f, cy + u)
        path.close()
        iconPaint.style = Paint.Style.STROKE
        canvas.drawPath(path, iconPaint)
        val xc = cx + u * 0.3f
        val a = u * 0.42f
        canvas.drawLine(xc - a, cy - a, xc + a, cy + a, iconPaint)
        canvas.drawLine(xc - a, cy + a, xc + a, cy - a, iconPaint)
    }

    private fun isPressed(key: Key): Boolean {
        for (k in pressedKey) if (k === key) return true
        return false
    }

    private fun isStripPressed(index: Int): Boolean {
        for (i in stripPressed) if (i == index) return true
        return false
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    private companion object {
        const val MAX_POINTERS = 16
        const val STRIP_ROWS = 5
        const val JUMP_MS = 250
        const val MIN_SLOP_DP = 10f  // small fingers wobble; don't scroll on a wobbly tap

        // The iOS light keyboard palette.
        const val KEYBOARD_BG = 0xFFD1D4DA.toInt()
        const val KEY_LIGHT = 0xFFFFFFFF.toInt()
        const val KEY_DARK = 0xFFABB1BA.toInt()
        const val KEY_SHADOW = 0xFF898A8D.toInt()
        const val LABEL_COLOR = 0xFF000000.toInt()

        const val KEY_INSET_X_DP = 3f
        const val KEY_INSET_Y_DP = 6f
        const val KEY_RADIUS_DP = 5f
        const val ICON_STROKE_DP = 2f

        // Text sizes as fractions of a key row's height.
        const val LABEL_SIZE = 0.36f
        const val SMALL_LABEL_SIZE = 0.24f
        const val POPOVER_SIZE = 0.36f
        const val POPOVER_SCALE = 1.5f
        const val STRIP_EMOJI_SIZE = 0.72f  // of a strip cell
    }
}
