package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import dev.kriscarta.vibe.tinyphone.shell.MiniApp
import dev.kriscarta.vibe.tinyphone.shell.apps.busyboard.BoardLayout.Slot

/**
 * The busy board (SPEC §2): seven big, chunky controls on a wooden board. See
 * NOTES.md.
 */
object BusyBoardApp : MiniApp {
    override val title = "Busy board"
    override val tileEmoji = "🎛️"
    override val tileColor = 0xFFB9773A

    override fun start(context: Context): MiniApp.Instance {
        val kit = BoardKit(context)
        val board = BusyBoardView(context, kit)
        return object : MiniApp.Instance {
            override val view: View = board
            override fun stop() = kit.release()
        }
    }
}

/** The wooden board: lays the controls out per [BoardLayout]; bare wood knocks when tapped. */
private class BusyBoardView(context: Context, private val kit: BoardKit) : ViewGroup(context) {

    private val controls: List<View> = Slot.entries.map { slot ->
        when (slot) {
            Slot.SWITCH -> LightSwitchControl(context, kit)
            Slot.KNOB -> KnobControl(context, kit)
            Slot.SLIDER -> SliderControl(context, kit)
            Slot.ZIPPER -> ZipperControl(context, kit)
            Slot.DOOR -> DoorControl(context, kit)
            Slot.ROLLER -> RollerControl(context, kit)
            Slot.ABACUS -> AbacusControl(context, kit)
        }
    }

    private val woodPaint = Paint()
    private val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = GRAIN
    }
    private val grain = Path()

    // Knock rings on bare wood: a fixed pool, oldest recycled.
    private val ringX = FloatArray(RINGS)
    private val ringY = FloatArray(RINGS)
    private val ringAt = LongArray(RINGS) { BoardControl.NEVER }
    private var nextRing = 0
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = RING
    }

    init {
        setWillNotDraw(false)
        isHapticFeedbackEnabled = true
        for (c in controls) addView(c)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val rects = rects(w, h)
        controls.forEachIndexed { i, c ->
            val r = rects[i]
            c.measure(
                MeasureSpec.makeMeasureSpec((r.right - r.left).toInt(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec((r.bottom - r.top).toInt(), MeasureSpec.EXACTLY),
            )
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rects = rects(r - l, b - t)
        controls.forEachIndexed { i, c ->
            val rc = rects[i]
            c.layout(rc.left.toInt(), rc.top.toInt(), rc.right.toInt(), rc.bottom.toInt())
        }
    }

    private fun rects(w: Int, h: Int) =
        BoardLayout.rects(w.toFloat(), h.toFloat(), dp(TOP_BAND_DP), dp(GUTTER_DP))

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        woodPaint.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(), WOOD_LIGHT, WOOD_DARK, Shader.TileMode.CLAMP,
        )
        grainPaint.strokeWidth = dp(1.5f)
        ringPaint.strokeWidth = dp(3f)
        // A few wavy grain lines across the board.
        grain.reset()
        val step = h / 14f
        var y = step / 2f
        var k = 0
        while (y < h) {
            grain.moveTo(0f, y)
            val amp = step * (0.15f + 0.1f * (k % 3))
            grain.cubicTo(w * 0.3f, y - amp, w * 0.6f, y + amp, w.toFloat(), y - amp / 2f)
            y += step * (0.8f + 0.25f * (k % 2))
            k++
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), woodPaint)
        canvas.drawPath(grain, grainPaint)
        var animating = false
        val now = android.os.SystemClock.uptimeMillis()
        for (i in 0 until RINGS) {
            if (ringAt[i] == BoardControl.NEVER) continue
            val t = (now - ringAt[i]).toFloat() / RING_MS
            if (t >= 1f) continue
            animating = true
            ringPaint.alpha = ((1f - t) * 200).toInt()
            canvas.drawCircle(ringX[i], ringY[i], dp(10f + 30f * t), ringPaint)
        }
        if (animating) postInvalidateOnAnimation()
    }

    /** Only touches on bare wood reach here: every touch still answers (SPEC constraint 3). */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val m = event.actionMasked
        if (m == MotionEvent.ACTION_DOWN || m == MotionEvent.ACTION_POINTER_DOWN) {
            val i = event.actionIndex
            val r = nextRing
            nextRing = (nextRing + 1) % RINGS
            ringX[r] = event.getX(i)
            ringY[r] = event.getY(i)
            ringAt[r] = android.os.SystemClock.uptimeMillis()
            kit.play(BoardKit.Sound.KNOCK)
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            postInvalidateOnAnimation()
        }
        return true
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    private companion object {
        // Keep the top band clear of the shell's 🏠 button (SPEC constraint 8).
        const val TOP_BAND_DP = 88f
        const val GUTTER_DP = 6f
        const val WOOD_LIGHT = 0xFFD9A066.toInt()
        const val WOOD_DARK = 0xFFA8693A.toInt()
        const val GRAIN = 0x33663311
        const val RING = 0xFFFFF3E0.toInt()
        const val RINGS = 6
        const val RING_MS = 400L
    }
}
