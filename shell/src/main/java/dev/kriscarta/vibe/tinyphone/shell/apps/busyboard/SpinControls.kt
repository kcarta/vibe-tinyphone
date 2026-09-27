package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.MotionEvent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

// The busy board's turning controls (SPEC §2): the knob, the roller and the abacus.
// Each follows the first finger to land on it.

/**
 * Smooths a finger's speed from its recent moves, for flicks. Units are whatever the
 * caller measures in, per second.
 */
private class Speed {
    private var last = 0L
    var value = 0f
        private set

    fun reset() {
        last = SystemClock.uptimeMillis()
        value = 0f
    }

    fun add(delta: Float) {
        val now = SystemClock.uptimeMillis()
        val dt = ((now - last).coerceAtLeast(1L)) / 1000f
        last = now
        val v = delta / dt
        value = value * 0.4f + v * 0.6f
    }

    /** A finger that stopped before lifting shouldn't fling. */
    fun atRelease(): Float = if (SystemClock.uptimeMillis() - last > 80L) 0f else value
}

/** A ridged dial: 12 detents a turn, each crossed one ticks and lights its dot. */
internal class KnobControl(context: Context, kit: BoardKit) :
    BoardControl(context, kit, 0xFF7B1FA2.toInt()) {

    private val detents = Detents()
    private val rotation = Rotation()
    private var fingerId = -1
    private var angle = 0f           // degrees, unwrapped
    private var grabAngle = 0f
    private var cx = 0f
    private var cy = 0f
    private var r = 0f
    private var flashAt = NEVER
    private val dialPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ridgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x33000000
        strokeCap = Paint.Cap.ROUND
    }
    private val pointerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF7043.toInt()
        strokeCap = Paint.Cap.ROUND
    }
    private val ledOff = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4A148C.toInt() }
    private val ledOn = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF76FF03.toInt() }

    override fun onFaceChanged() {
        cx = face.centerX()
        cy = face.centerY()
        r = min(face.width(), face.height()) * 0.36f
        dialPaint.shader = RadialGradient(
            cx - r * 0.3f, cy - r * 0.3f, r * 1.4f,
            intArrayOf(0xFFF5F5F5.toInt(), 0xFF9E9E9E.toInt(), 0xFF616161.toInt()),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
        )
        ridgePaint.strokeWidth = dp(2f)
        pointerPaint.strokeWidth = dp(5f)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> if (fingerId < 0) {
                val i = event.actionIndex
                fingerId = event.getPointerId(i)
                rotation.start(event.getX(i), event.getY(i), cx, cy)
                grabAngle = angle
                flashAt = now()
                kit.play(BoardKit.Sound.TICK)
                press()
            }
            MotionEvent.ACTION_MOVE -> {
                val i = event.findPointerIndex(fingerId)
                if (fingerId >= 0 && i >= 0) {
                    rotation.move(event.getX(i), event.getY(i), cx, cy)
                    angle = grabAngle + rotation.total
                    val d = detents.update(angle / DETENT_DEG)
                    if (d != 0) {
                        kit.play(BoardKit.Sound.TICK, rate = if (d > 0) 1.1f else 0.9f)
                        tickHaptic()
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                if (event.getPointerId(event.actionIndex) == fingerId) fingerId = -1
            MotionEvent.ACTION_CANCEL -> fingerId = -1
        }
        postInvalidateOnAnimation()
        return true
    }

    override fun drawFace(canvas: Canvas) {
        val lit = Math.floorMod(detents.index, DETENTS)
        val ring = r * 1.28f
        val flash = progress(flashAt, 200L) < 1f
        for (k in 0 until DETENTS) {
            val a = (k * DETENT_DEG - 90f) * PI.toFloat() / 180f
            val paint = if (k == lit || flash) ledOn else ledOff
            canvas.drawCircle(cx + ring * cos(a), cy + ring * sin(a), dp(6f), paint)
        }
        canvas.drawCircle(cx, cy, r, dialPaint)
        canvas.save()
        canvas.rotate(angle, cx, cy)
        for (k in 0 until RIDGES) {
            val a = k * 360f / RIDGES * PI.toFloat() / 180f
            canvas.drawLine(cx + r * 0.82f * cos(a), cy + r * 0.82f * sin(a), cx + r * 0.97f * cos(a), cy + r * 0.97f * sin(a), ridgePaint)
        }
        canvas.drawLine(cx, cy - r * 0.2f, cx, cy - r * 0.7f, pointerPaint)
        canvas.restore()
        if (flash) postInvalidateOnAnimation()
    }

    private companion object {
        const val DETENTS = 12
        const val DETENT_DEG = 360f / DETENTS
        const val RIDGES = 24
    }
}

/** A picture drum behind a window: flick it up or down; it lands squarely on one. */
internal class RollerControl(context: Context, kit: BoardKit) :
    BoardControl(context, kit, 0xFFC62828.toInt()) {

    private val drum = Flywheel(drag = 1.2f, brake = 1.5f, snap = true)
    private val speed = Speed()
    private var fingerId = -1
    private var lastY = 0f
    private var pictureH = 0f
    private val window = RectF()
    private val windowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFD600.toInt() }
    private val picPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var baseSize = 0f

    override fun onFaceChanged() {
        val w = face.width() * 0.72f
        window.set(face.centerX() - w / 2f, face.top + dp(2f), face.centerX() + w / 2f, face.bottom - dp(2f))
        pictureH = window.height() * 0.42f
        baseSize = min(pictureH * 0.9f, w * 0.6f)
        shadePaint.shader = LinearGradient(
            0f, window.top, 0f, window.bottom,
            intArrayOf(0xAA000000.toInt(), 0x00000000, 0x00000000, 0xAA000000.toInt()),
            floatArrayOf(0f, 0.3f, 0.7f, 1f), Shader.TileMode.CLAMP,
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> if (fingerId < 0) {
                val i = event.actionIndex
                fingerId = event.getPointerId(i)
                lastY = event.getY(i)
                drum.hold()
                speed.reset()
                kit.play(BoardKit.Sound.TICK, rate = 0.8f)
                press()
            }
            MotionEvent.ACTION_MOVE -> {
                val i = event.findPointerIndex(fingerId)
                if (fingerId >= 0 && i >= 0) follow(event.getY(i))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                if (event.getPointerId(event.actionIndex) == fingerId) {
                    follow(event.getY(event.actionIndex))
                    fingerId = -1
                    drum.fling(speed.atRelease())
                    restartFrames()
                }
            MotionEvent.ACTION_CANCEL -> fingerId = -1
        }
        postInvalidateOnAnimation()
        return true
    }

    /** Dragging up brings the next picture up into the window. */
    private fun follow(y: Float) {
        val d = (lastY - y) / pictureH
        lastY = y
        speed.add(d)
        if (drum.dragBy(d) > 0) tick()
    }

    private fun tick() {
        kit.play(BoardKit.Sound.TICK)
        tickHaptic()
    }

    override fun drawFace(canvas: Canvas) {
        if (drum.moving && drum.step(frameDt()) > 0) tick()
        val r = dp(8f)
        canvas.drawRoundRect(window, r, r, windowPaint)
        canvas.save()
        canvas.clipRect(window)
        // Pictures sit on a drum: those off-centre curve away, shrinking and fading.
        val p = drum.position
        val first = floor(p).toInt() - 1
        for (k in first..first + 3) {
            val offset = k - p                                // −1.5 … 1.5
            val theta = offset * 0.9f                          // radians round the drum
            if (abs(theta) >= PI / 2) continue
            val y = window.centerY() + sin(theta) * window.height() * 0.55f
            val scale = cos(theta)
            picPaint.textSize = baseSize * scale
            picPaint.alpha = (255 * scale).toInt()
            val pic = PICTURES[Math.floorMod(k, PICTURES.size)]
            canvas.drawText(pic, window.centerX(), y - (picPaint.descent() + picPaint.ascent()) / 2f, picPaint)
        }
        canvas.drawRect(window, shadePaint)
        canvas.restore()
        // Marks either side of the window point at the picture that counts.
        val my = window.centerY()
        canvas.drawRect(face.left, my - dp(3f), window.left - dp(4f), my + dp(3f), markPaint)
        canvas.drawRect(window.right + dp(4f), my - dp(3f), face.right, my + dp(3f), markPaint)
        if (drum.moving) postInvalidateOnAnimation()
    }

    private companion object {
        val PICTURES = arrayOf("🍎", "🚗", "🐶", "🌙", "⭐", "🎈", "🐟", "🌈")
    }
}

/** Five beads on a rod: flick one and they slide, bump, clack and settle. */
internal class AbacusControl(context: Context, kit: BoardKit) :
    BoardControl(context, kit, 0xFF2E7D32.toInt()) {

    private val abacus = Abacus(count = BEADS, length = ROD_BEADS)
    private val speed = Speed()
    private var fingerId = -1
    private var grabOffset = 0f      // in beads
    private var unit = 0f            // px per bead
    private var rodLeft = 0f
    private var rodY = 0f
    private var beadH = 0f
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF8D6E63.toInt() }
    private val rodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCFD8DC.toInt() }
    private val beadPaints = Array(BEADS) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val bead = RectF()

    override fun onFaceChanged() {
        val postW = dp(10f)
        rodLeft = face.left + postW
        unit = (face.width() - postW * 2) / ROD_BEADS
        rodY = face.centerY()
        beadH = min(face.height() * 0.8f, unit * 1.3f)
        for (i in 0 until BEADS) {
            beadPaints[i].shader = RadialGradient(
                0f, -beadH * 0.2f, unit, intArrayOf(Color.WHITE, BEAD_COLOURS[i], darker(BEAD_COLOURS[i], 0.6f)),
                floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP,
            )
        }
    }

    private fun toRod(x: Float) = (x - rodLeft) / unit

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> if (fingerId < 0) {
                val i = event.actionIndex
                fingerId = event.getPointerId(i)
                val pos = toRod(event.getX(i))
                val b = abacus.beadAt(pos)
                abacus.grab(b)
                grabOffset = pos - abacus.x[b]
                speed.reset()
                kit.play(BoardKit.Sound.CLACK, loudness = 0.5f)
                press()
            }
            MotionEvent.ACTION_MOVE -> {
                val i = event.findPointerIndex(fingerId)
                if (fingerId >= 0 && i >= 0) follow(event.getX(i))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                if (event.getPointerId(event.actionIndex) == fingerId) {
                    follow(event.getX(event.actionIndex))
                    fingerId = -1
                    abacus.release(speed.atRelease())
                    restartFrames()
                }
            MotionEvent.ACTION_CANCEL -> {
                fingerId = -1
                abacus.release(0f)
            }
        }
        postInvalidateOnAnimation()
        return true
    }

    private fun follow(x: Float) {
        val b = abacus.held
        if (b < 0) return
        val before = abacus.x[b]
        abacus.dragTo(toRod(x) - grabOffset)
        speed.add(abacus.x[b] - before)
    }

    override fun drawFace(canvas: Canvas) {
        if (!abacus.resting && abacus.held < 0) {
            val clacks = abacus.step(frameDt())
            if (clacks > 0) {
                kit.play(BoardKit.Sound.CLACK, loudness = min(1f, 0.6f + 0.2f * clacks))
                tickHaptic()
            }
        }
        val r = dp(4f)
        canvas.drawRoundRect(face.left, face.top, face.left + dp(10f), face.bottom, r, r, framePaint)
        canvas.drawRoundRect(face.right - dp(10f), face.top, face.right, face.bottom, r, r, framePaint)
        canvas.drawRect(rodLeft, rodY - dp(3f), face.right - dp(10f), rodY + dp(3f), rodPaint)
        for (i in 0 until BEADS) {
            val l = rodLeft + abacus.x[i] * unit
            bead.set(l + dp(1f), rodY - beadH / 2f, l + unit - dp(1f), rodY + beadH / 2f)
            canvas.save()
            canvas.translate(bead.centerX(), rodY)
            bead.offset(-bead.centerX(), -rodY)
            canvas.drawOval(bead, beadPaints[i])
            canvas.restore()
        }
        if (!abacus.resting) postInvalidateOnAnimation()
    }

    private companion object {
        const val BEADS = 5
        const val ROD_BEADS = 9f
        val BEAD_COLOURS = intArrayOf(
            0xFFE53935.toInt(), 0xFFFB8C00.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(), 0xFF1E88E5.toInt(),
        )
    }
}
