package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.floor

/**
 * My photos (SPEC §4): the toddler's pictures, newest first, one at a time full screen.
 * Swipe sideways to move with a snap; a strip of thumbnails along the bottom jumps
 * straight to one. Only the current photo and its neighbours are decoded at full size
 * ([Pager.window]); thumbnails load once per visit. A tap on the photo gives it a little
 * bounce, so every touch answers.
 */
internal class MyPhotosView(
    context: Context,
    private val store: PhotoStore,
    private val sounds: CameraSounds,
    private val onEmptyTap: () -> Unit,
) : View(context) {

    private val names = store.list()
    private val count = names.size
    private val full = HashMap<Int, Bitmap>()
    private val loading = HashSet<Int>()
    private val thumbs = arrayOfNulls<Bitmap>(count)
    private var nextThumb = 0

    private var offset = 0f
    private var current = 0
    private var dragging = false
    private var dragStartPage = 0
    private var lastX = 0f
    private var downX = 0f
    private var fingerId = -1
    private var velocity: VelocityTracker? = null
    private var snapFrom = 0f
    private var snapTo = 0f
    private var snapAt = NEVER
    private var bounceAt = NEVER
    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val flingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity * 4f

    private var strip = Pager.Strip(1f, 1f, 1f)
    private var stripScroll = 0f
    private var stripTop = 0f
    private var item = 0f

    private val photoRect = RectF()
    private val itemRect = RectF()
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val stripBg = Paint().apply { color = 0xFF111111.toInt() }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }
    private val placeholder = Paint().apply { color = 0xFF222222.toInt() }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    init {
        setBackgroundColor(Color.BLACK)
        isHapticFeedbackEnabled = true
        isClickable = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        item = dp(STRIP_ITEM_DP)
        stripTop = h - dp(STRIP_DP)
        strip = Pager.Strip(item, dp(6f), w.toFloat())
        outline.strokeWidth = dp(3f)
        emptyPaint.textSize = minOf(w, h) * 0.3f
        offset = current * pageW()
        stripScroll = strip.centre(current, count)
        requestWindow()
        loadNextThumb()
    }

    private fun pageW() = width.toFloat().coerceAtLeast(1f)

    // ---- Loading ----

    private fun requestWindow() {
        if (count == 0 || width == 0) return
        val keep = Pager.window(current, count)
        full.keys.retainAll { it in keep }
        for (i in keep) {
            if (i in full || i in loading) continue
            loading += i
            store.load(names[i], width, stripTop.toInt()) { bmp ->
                loading -= i
                // A photo that scrolled out of the window meanwhile isn't kept.
                if (bmp != null && i in Pager.window(current, count)) full[i] = bmp
                invalidate()
            }
        }
    }

    /** Thumbnails load one after another, newest first, for the whole visit. */
    private fun loadNextThumb() {
        if (nextThumb >= count || width == 0) return
        val i = nextThumb++
        store.load(names[i], item.toInt(), item.toInt()) { bmp ->
            thumbs[i] = bmp
            invalidate()
            loadNextThumb()
        }
    }

    // ---- Touch ----

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (count == 0) {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                sounds.click()
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onEmptyTap()
            }
            return true
        }
        val vt = velocity ?: VelocityTracker.obtain().also { velocity = it }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                vt.clear()
                vt.addMovement(event)
                fingerId = event.getPointerId(0)
                val x = event.x
                if (event.y >= stripTop) {
                    val i = strip.indexAt(x, stripScroll, count)
                    if (i >= 0) jumpTo(i)
                    fingerId = -1
                    return true
                }
                downX = x
                lastX = x
                dragging = false
                offset = shownOffset()
                snapAt = NEVER
                dragStartPage = Math.round(offset / pageW())
            }
            MotionEvent.ACTION_MOVE -> {
                vt.addMovement(event)
                val i = event.findPointerIndex(fingerId)
                if (fingerId < 0 || i < 0) return true
                val x = event.getX(i)
                if (!dragging && abs(x - downX) > slop) dragging = true
                if (dragging) {
                    offset = (offset - (x - lastX)).coerceIn(-pageW() * 0.25f, (count - 1 + 0.25f) * pageW())
                    invalidate()
                }
                lastX = x
            }
            MotionEvent.ACTION_UP -> {
                vt.addMovement(event)
                if (fingerId < 0) return true
                if (dragging) {
                    vt.computeCurrentVelocity(1000)
                    val v = -vt.getXVelocity(fingerId)
                    val target = Pager.snapTarget(offset, v, pageW(), count, dragStartPage, flingVelocity)
                    settleOn(target)
                } else {
                    bounceAt = SystemClock.uptimeMillis()
                    sounds.pop()
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    settleOn(Math.round(offset / pageW()).coerceIn(0, count - 1))
                }
                fingerId = -1
            }
            MotionEvent.ACTION_CANCEL -> {
                fingerId = -1
                settleOn(Math.round(offset / pageW()).coerceIn(0, count - 1))
            }
        }
        return true
    }

    private fun jumpTo(i: Int) {
        sounds.click()
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        offset = shownOffset()
        settleOn(i)
    }

    private fun settleOn(page: Int) {
        snapFrom = offset
        snapTo = page * pageW()
        snapAt = SystemClock.uptimeMillis()
        if (page != current) {
            current = page
            requestWindow()
        }
        postInvalidateOnAnimation()
    }

    private fun shownOffset(): Float {
        if (snapAt == NEVER) return offset
        val t = ((SystemClock.uptimeMillis() - snapAt).toFloat() / SNAP_MS).coerceIn(0f, 1f)
        val e = 1f - (1f - t) * (1f - t) * (1f - t)
        return snapFrom + (snapTo - snapFrom) * e
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        velocity?.recycle()
        velocity = null
    }

    // ---- Drawing ----

    override fun onDraw(canvas: Canvas) {
        if (count == 0) {
            canvas.drawText("📷", width / 2f, height * 0.45f - (emptyPaint.descent() + emptyPaint.ascent()) / 2f, emptyPaint)
            return
        }
        var animating = false
        val now = SystemClock.uptimeMillis()
        val shown = shownOffset()
        if (snapAt != NEVER) {
            if (now - snapAt < SNAP_MS) animating = true
            else {
                offset = snapTo
                snapAt = NEVER
            }
        }
        val pw = pageW()
        val first = floor(shown / pw).toInt()
        for (p in first..first + 1) {
            if (p < 0 || p >= count) continue
            val left = p * pw - shown
            var scale = 1f
            if (p == current && bounceAt != NEVER) {
                val t = ((now - bounceAt).toFloat() / BOUNCE_MS).coerceIn(0f, 1f)
                if (t < 1f) {
                    scale = 1f - 0.05f * kotlin.math.sin(t * Math.PI.toFloat())
                    animating = true
                }
            }
            val bmp = full[p] ?: thumbs[p]
            if (bmp == null) {
                photoRect.set(left, 0f, left + pw, stripTop)
                photoRect.inset(dp(24f), dp(80f))
                canvas.drawRect(photoRect, placeholder)
                continue
            }
            fit(bmp, left, 0f, pw, stripTop, photoRect)
            canvas.save()
            canvas.scale(scale, scale, photoRect.centerX(), photoRect.centerY())
            canvas.drawBitmap(bmp, null, photoRect, bitmapPaint)
            canvas.restore()
        }

        // The strip, scrolled to keep the current photo in view.
        canvas.drawRect(0f, stripTop, width.toFloat(), height.toFloat(), stripBg)
        val wantScroll = strip.centre(current, count)
        stripScroll += (wantScroll - stripScroll) * 0.25f
        if (abs(wantScroll - stripScroll) > 0.5f) animating = true else stripScroll = wantScroll
        val top = stripTop + (height - stripTop - item) / 2f
        for (i in 0 until count) {
            val l = strip.left(i, stripScroll)
            if (l > width || l + item < 0) continue
            itemRect.set(l, top, l + item, top + item)
            val t = thumbs[i]
            if (t != null) drawCropped(canvas, t, itemRect) else canvas.drawRect(itemRect, placeholder)
            if (i == current) canvas.drawRect(itemRect, outline)
        }
        if (animating) postInvalidateOnAnimation()
    }

    /** Fits a bitmap inside a box, keeping its shape (black bars fill the rest). */
    private fun fit(b: Bitmap, l: Float, t: Float, w: Float, h: Float, out: RectF) {
        val s = minOf(w / b.width, h / b.height)
        val bw = b.width * s
        val bh = b.height * s
        out.set(l + (w - bw) / 2f, t + (h - bh) / 2f, l + (w + bw) / 2f, t + (h + bh) / 2f)
    }

    private val src = android.graphics.Rect()

    /** Draws the middle square of a bitmap into a square box. */
    private fun drawCropped(canvas: Canvas, b: Bitmap, box: RectF) {
        val side = minOf(b.width, b.height)
        val x = (b.width - side) / 2
        val y = (b.height - side) / 2
        src.set(x, y, x + side, y + side)
        canvas.drawBitmap(b, src, box, bitmapPaint)
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    private companion object {
        const val NEVER = Long.MIN_VALUE
        const val STRIP_DP = 150f   // matches the camera's bottom bar
        const val STRIP_ITEM_DP = 56f
        const val SNAP_MS = 240L
        const val BOUNCE_MS = 260L
    }
}
