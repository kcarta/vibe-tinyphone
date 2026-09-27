package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import kotlin.math.min

// The busy board's tap controls (SPEC §2): each new finger is one press.

private fun isDown(e: MotionEvent) =
    e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_POINTER_DOWN

private fun centeredText(canvas: Canvas, text: String, cx: Float, cy: Float, paint: Paint) {
    canvas.drawText(text, cx, cy - (paint.descent() + paint.ascent()) / 2f, paint)
}

/** A wall rocker switch under a bulb: every touch flips it, and the bulb follows. */
internal class LightSwitchControl(context: Context, kit: BoardKit) :
    BoardControl(context, kit, 0xFF5C6BC0.toInt()) {

    private var on = false
    private var bulbX = 0f
    private var bulbY = 0f
    private var bulbR = 0f
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bulbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x55000000
    }
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9E9E9E.toInt() }
    private val wallPlate = RectF()
    private val lever = RectF()
    private val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFAFAFA.toInt() }
    private val leverPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val leverShade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFBDBDBD.toInt() }

    override fun onFaceChanged() {
        val size = min(face.width(), face.height())
        bulbR = size * 0.22f
        bulbX = face.centerX()
        bulbY = face.top + face.height() * 0.28f
        glowPaint.shader = RadialGradient(
            bulbX, bulbY, bulbR * 2.4f, 0xAAFFE082.toInt(), 0x00FFE082, Shader.TileMode.CLAMP,
        )
        outline.strokeWidth = dp(1.5f)
        val pw = min(face.width() * 0.5f, face.height() * 0.36f)
        val ph = face.height() * 0.44f
        wallPlate.set(bulbX - pw / 2f, face.bottom - ph, bulbX + pw / 2f, face.bottom)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isDown(event)) {
            on = !on
            kit.play(BoardKit.Sound.CLICK)
            press()
            invalidate()
        }
        return true
    }

    override fun drawFace(canvas: Canvas) {
        if (on) canvas.drawCircle(bulbX, bulbY, bulbR * 2.4f, glowPaint)
        bulbPaint.color = if (on) 0xFFFFD54F.toInt() else 0xFFECEFF1.toInt()
        canvas.drawCircle(bulbX, bulbY, bulbR, bulbPaint)
        canvas.drawCircle(bulbX, bulbY, bulbR, outline)
        val bw = bulbR * 0.9f
        canvas.drawRect(bulbX - bw / 2f, bulbY + bulbR * 0.85f, bulbX + bw / 2f, bulbY + bulbR * 1.45f, basePaint)

        val r = dp(6f)
        canvas.drawRoundRect(wallPlate, r, r, wallPaint)
        canvas.drawRoundRect(wallPlate, r, r, outline)
        // The lever: up is on, like a real toggle.
        val lw = wallPlate.width() * 0.56f
        val lh = wallPlate.height() * 0.44f
        val cx = wallPlate.centerX()
        val top = if (on) wallPlate.top + wallPlate.height() * 0.08f else wallPlate.bottom - wallPlate.height() * 0.08f - lh
        lever.set(cx - lw / 2f, top, cx + lw / 2f, top + lh)
        canvas.drawRoundRect(lever, r, r, leverShade)
        leverPaint.color = Color.WHITE
        lever.inset(dp(2f), dp(2f))
        canvas.drawRoundRect(lever, r, r, leverPaint)
    }
}

/** A peekaboo door: taps swing it open onto the next animal and shut again. */
internal class DoorControl(context: Context, kit: BoardKit) :
    BoardControl(context, kit, 0xFF00897B.toInt()) {

    private val animals = Shuffle(ANIMALS)
    private var animal = ANIMALS[0]
    private var open = false
    private var movedAt = NEVER
    private var landed = true
    private val frame = RectF()
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4E342E.toInt() }
    private val insidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFF59D.toInt() }
    private val doorPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x33000000
    }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFC107.toInt() }
    private val animalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val door = Path()

    override fun onFaceChanged() {
        val w = min(face.width() * 0.8f, face.height() * 0.62f)
        val h = w * 1.35f
        frame.set(face.centerX() - w / 2f, face.centerY() - h / 2f, face.centerX() + w / 2f, face.centerY() + h / 2f)
        doorPaint.shader = LinearGradient(
            frame.left, 0f, frame.right, 0f, 0xFFE57373.toInt(), 0xFFC62828.toInt(), Shader.TileMode.CLAMP,
        )
        panelPaint.strokeWidth = dp(2f)
        animalPaint.textSize = w * 0.62f
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isDown(event)) {
            // Tapping mid-swing reverses it from where it is.
            val t = progress(movedAt, SWING_MS)
            open = !open
            movedAt = now() - ((1f - t) * SWING_MS).toLong()
            landed = false
            if (open) {
                if (t >= 1f) animal = animals.next()
                kit.play(BoardKit.Sound.CREAK)
            }
            press()
            postInvalidateOnAnimation()
        }
        return true
    }

    override fun drawFace(canvas: Canvas) {
        val p = progress(movedAt, SWING_MS)
        if (p >= 1f && !landed) {
            landed = true
            kit.play(if (open) BoardKit.Sound.POP else BoardKit.Sound.CLUNK)
        }
        val openness = if (open) p else 1f - p
        val pad = dp(5f)
        canvas.drawRoundRect(frame.left - pad, frame.top - pad, frame.right + pad, frame.bottom + pad, dp(6f), dp(6f), framePaint)
        canvas.drawRect(frame, insidePaint)
        if (openness > 0f) centeredText(canvas, animal, frame.centerX(), frame.centerY(), animalPaint)
        // The door swings on its left hinge: its free edge moves in and grows taller,
        // like a panel turning toward you.
        val eased = openness * openness * (3f - 2f * openness)
        val freeX = frame.right - frame.width() * 0.88f * eased
        val flare = frame.height() * 0.08f * eased
        door.reset()
        door.moveTo(frame.left, frame.top)
        door.lineTo(freeX, frame.top - flare)
        door.lineTo(freeX, frame.bottom + flare)
        door.lineTo(frame.left, frame.bottom)
        door.close()
        canvas.drawPath(door, doorPaint)
        val inset = (freeX - frame.left) * 0.18f
        if (freeX - frame.left > dp(12f)) {
            canvas.drawRect(frame.left + inset, frame.top + frame.height() * 0.1f, freeX - inset, frame.centerY() - dp(4f), panelPaint)
            canvas.drawRect(frame.left + inset, frame.centerY() + dp(4f), freeX - inset, frame.bottom - frame.height() * 0.1f, panelPaint)
            canvas.drawCircle(freeX - inset * 0.9f, frame.centerY(), dp(5f) * (1f + 0.4f * eased), knobPaint)
        }
        if (p < 1f) postInvalidateOnAnimation()
    }

    private companion object {
        const val SWING_MS = 320L
        val ANIMALS = listOf("🐶", "🐱", "🐰", "🐻", "🐸", "🐵", "🐷", "🦁", "🐮", "🐔", "🐟", "🦉")
    }
}
