package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import dev.kriscarta.vibe.tinyphone.shell.MiniApp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * The silly mirror (SPEC §3): the front camera as a full-screen mirror, a row of funhouse
 * effects, and emoji stickers wherever the toddler taps. See NOTES.md.
 */
object MirrorApp : MiniApp {
    override val title = "Silly mirror"
    override val tileEmoji = "🤪"
    override val tileColor = 0xFFEC407A

    override fun start(context: Context): MiniApp.Instance {
        val sounds = CameraSounds(context)
        val mirror = MirrorView(context, sounds)
        return object : MiniApp.Instance {
            override val view: View = mirror
            override fun stop() {
                mirror.preview.release()
                sounds.release()
            }
        }
    }
}

private class MirrorView(context: Context, private val sounds: CameraSounds) : FrameLayout(context) {

    private val sleeping = SleepingCamera(context).apply { visibility = View.GONE }
    val preview = CameraPreview(context, preferFront = true) { state ->
        sleeping.visibility = when (state) {
            CameraPreview.State.LIVE, CameraPreview.State.STARTING -> View.GONE
            else -> View.VISIBLE
        }
    }
    private val stamps = StampLayer(context, sounds)
    private val effects = EffectBar(context) { effect ->
        sounds.click()
        preview.setColourEffect(effect.colour?.let { Paint().apply { colorFilter = ColorMatrixColorFilter(it) } })
        preview.setShape(effect.stretchX, effect.stretchY, effect.upsideDown)
    }

    init {
        setBackgroundColor(Color.BLACK)
        addView(preview, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(sleeping, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(stamps, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(effects, LayoutParams(LayoutParams.MATCH_PARENT, dp(BAR_DP), Gravity.BOTTOM))
    }

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val BAR_DP = 108f
    }
}

/** Stickers on the glass: a tap drops one, a tap on one jiggles it (SPEC §3). */
private class StampLayer(context: Context, private val sounds: CameraSounds) : View(context) {

    private val pool = StampPool()
    private var lastGlyph = -1
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    init {
        isHapticFeedbackEnabled = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        paint.textSize = dp(STAMP_DP)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val m = event.actionMasked
        if (m != MotionEvent.ACTION_DOWN && m != MotionEvent.ACTION_POINTER_DOWN) return true
        val i = event.actionIndex
        val x = event.getX(i)
        val y = event.getY(i)
        val now = SystemClock.uptimeMillis()
        val hit = pool.hit(x, y, dp(STAMP_DP) * 0.55f, now)
        if (hit >= 0) {
            pool.jiggle(hit, now)
            sounds.boing()
        } else {
            var g = Random.nextInt(GLYPHS.size)
            if (g == lastGlyph) g = (g + 1) % GLYPHS.size
            lastGlyph = g
            pool.add(x, y, g, now)
            sounds.pop(0.9f + Random.nextFloat() * 0.3f)
        }
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        postInvalidateOnAnimation()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        var animating = false
        for (i in 0 until pool.capacity) {
            if (!pool.isUsed(i, now)) continue
            val born = ((now - pool.bornAt[i]).toFloat() / POP_MS).coerceIn(0f, 1f)
            var scale = overshoot(born)
            var alpha = 255
            if (pool.isFading(i, now)) {
                val f = ((now - pool.fadeStart(i)).toFloat() / pool.fadeMs).coerceIn(0f, 1f)
                alpha = ((1f - f) * 255).toInt()
                scale *= 1f - 0.3f * f
                animating = true
            }
            var angle = 0f
            if (pool.jiggleAt[i] != StampPool.NONE) {
                val j = ((now - pool.jiggleAt[i]).toFloat() / JIGGLE_MS).coerceIn(0f, 1f)
                if (j < 1f) {
                    angle = sin(j * PI.toFloat() * 6f) * 20f * (1f - j)
                    scale *= 1f + 0.15f * sin(j * PI.toFloat())
                    animating = true
                }
            }
            if (born < 1f) animating = true
            paint.alpha = alpha
            val cx = pool.x[i]
            val cy = pool.y[i]
            canvas.save()
            canvas.rotate(angle, cx, cy)
            canvas.scale(scale, scale, cx, cy)
            canvas.drawText(GLYPHS[pool.glyph[i]], cx, cy - (paint.descent() + paint.ascent()) / 2f, paint)
            canvas.restore()
        }
        if (animating) {
            postInvalidateOnAnimation()
        } else {
            // Nothing moving: wake up when the next sticker's time is up.
            val next = pool.nextFade(now)
            if (next != StampPool.NONE) postInvalidateDelayed((next - now).coerceAtLeast(1L))
        }
    }

    private fun overshoot(t: Float): Float {
        val u = t - 1f
        return 0.2f + 0.8f * (u * u * (3.5f * u + 2.5f) + 1f)
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    private companion object {
        const val STAMP_DP = 76f
        const val POP_MS = 300L
        const val JIGGLE_MS = 500L
        val GLYPHS = arrayOf("⭐", "❤️", "🌈", "👑", "🎩", "😎", "🌸", "🦋", "🎈", "🐶", "🐱", "🦄", "✨", "🍭")
    }
}

/**
 * The row of effect buttons (SPEC §3). Each button shows a 🙂 put through its own effect,
 * so the buttons explain themselves without words. Buttons answer on touch-down.
 */
private class EffectBar(context: Context, private val onPick: (Effect) -> Unit) : View(context) {

    private val effects = Effect.entries
    private var selected = 0
    private val bgPaint = Paint()
    private val circle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000 }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }
    private val facePaints = effects.map { e ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            e.colour?.let { colorFilter = ColorMatrixColorFilter(it) }
        }
    }

    init {
        isHapticFeedbackEnabled = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        bgPaint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0x00000000, 0xAA000000.toInt(), Shader.TileMode.CLAMP)
        ring.strokeWidth = dp(3f)
        val r = radius()
        for (p in facePaints) p.textSize = r * 1.1f
    }

    private fun slotW() = width.toFloat() / effects.size
    private fun radius() = minOf(slotW(), height.toFloat()) * 0.4f

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val m = event.actionMasked
        if (m == MotionEvent.ACTION_DOWN || m == MotionEvent.ACTION_POINTER_DOWN) {
            val i = (event.getX(event.actionIndex) / slotW()).toInt().coerceIn(0, effects.size - 1)
            selected = i
            onPick(effects[i])
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            invalidate()
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        val r = radius()
        val cy = height * 0.55f
        for (i in effects.indices) {
            val e = effects[i]
            val cx = slotW() * (i + 0.5f)
            canvas.drawCircle(cx, cy, r, circle)
            if (i == selected) canvas.drawCircle(cx, cy, r, ring)
            val p = facePaints[i]
            canvas.save()
            val flip = if (e.upsideDown) -1f else 1f
            canvas.scale(e.stretchX * flip / maxOf(e.stretchX, e.stretchY), e.stretchY * flip / maxOf(e.stretchX, e.stretchY), cx, cy)
            canvas.drawText("🙂", cx, cy - (p.descent() + p.ascent()) / 2f, p)
            canvas.restore()
        }
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density
}
