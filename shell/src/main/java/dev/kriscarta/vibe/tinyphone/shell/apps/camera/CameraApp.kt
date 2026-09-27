package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import dev.kriscarta.vibe.tinyphone.shell.BackNavigator
import dev.kriscarta.vibe.tinyphone.shell.MiniApp

/**
 * The camera (SPEC §4): an iPhone-style camera whose last-photo thumbnail opens My photos.
 * The photos are the one thing in the shell that outlives a visit. See NOTES.md.
 */
object CameraApp : MiniApp {
    override val title = "Camera"
    override val tileEmoji = "📷"
    override val tileColor = 0xFF424242

    override fun start(context: Context): MiniApp.Instance {
        val sounds = CameraSounds(context)
        val store = PhotoStore(context)
        val screen = CameraScreen(context, sounds, store)
        return object : MiniApp.Instance, BackNavigator {
            override val view: View = screen
            override fun stop() {
                screen.preview.release()
                store.release()
                sounds.release()
            }

            override val canGoBack: Boolean get() = screen.showingPhotos
            override fun goBack() = screen.closePhotos()
            override fun observeBackState(onChanged: () -> Unit) {
                screen.onDepthChanged = onChanged
            }
        }
    }
}

private class CameraScreen(
    context: Context,
    private val sounds: CameraSounds,
    private val store: PhotoStore,
) : FrameLayout(context) {

    var onDepthChanged: () -> Unit = {}
    private val sleeping = SleepingCamera(context).apply { visibility = View.GONE }
    val preview = CameraPreview(context, preferFront = false) { state ->
        sleeping.visibility = when (state) {
            CameraPreview.State.LIVE, CameraPreview.State.STARTING -> View.GONE
            else -> View.VISIBLE
        }
    }
    private val flash = FlashLayer(context)
    private val bar = ShutterBar(context, preview.canFlip, ::shoot, ::openPhotos, ::flipCamera)
    private var photos: MyPhotosView? = null
    private val gate = SaveGate()

    val showingPhotos: Boolean get() = photos != null

    init {
        setBackgroundColor(Color.BLACK)
        clipChildren = false // the shutter bar's fly-in starts above the bar
        addView(preview, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(sleeping, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(flash, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, dp(BAR_DP), Gravity.BOTTOM))
        // The newest photo's thumbnail waits in the corner, as on a real camera.
        store.list().firstOrNull()?.let { name ->
            store.load(name, dp(THUMB_DP), dp(THUMB_DP)) { bar.thumb = it }
        }
    }

    private fun shoot() {
        sounds.shutter()
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        flash.flash()
        if (!gate.tryAcquire(SystemClock.uptimeMillis())) return
        val photo = preview.capture() ?: return
        bar.flyIn(photo)
        store.save(photo, dp(THUMB_DP)) { _, thumb -> if (thumb != null) bar.thumb = thumb }
    }

    private fun flipCamera() {
        sounds.click()
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        preview.flip()
    }

    private fun openPhotos() {
        if (photos != null) return
        sounds.click()
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        val v = MyPhotosView(context, store, sounds, onEmptyTap = ::closePhotos)
        photos = v
        addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        preview.active = false // the camera rests while the toddler looks at photos
        onDepthChanged()
    }

    fun closePhotos() {
        val v = photos ?: return
        photos = null
        removeView(v)
        preview.active = true
        onDepthChanged()
    }

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val BAR_DP = 150f
        const val THUMB_DP = 60f
    }
}

/** The white flash over the picture when the shutter fires. */
private class FlashLayer(context: Context) : View(context) {
    private var at = Long.MIN_VALUE

    fun flash() {
        at = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        if (at == Long.MIN_VALUE) return
        val t = (SystemClock.uptimeMillis() - at).toFloat() / FLASH_MS
        if (t >= 1f) return
        canvas.drawColor(Color.argb(((1f - t) * 230).toInt(), 255, 255, 255))
        postInvalidateOnAnimation()
    }

    private companion object {
        const val FLASH_MS = 220L
    }
}

/**
 * The black bar under the picture: last-photo thumbnail on the left, the shutter in the
 * middle, the flip button on the right (only when there are two cameras). Everything
 * answers on touch-down (SPEC constraint 3).
 */
private class ShutterBar(
    context: Context,
    private val canFlip: Boolean,
    private val onShutter: () -> Unit,
    private val onThumb: () -> Unit,
    private val onFlip: () -> Unit,
) : View(context) {

    var thumb: Bitmap? = null
        set(value) {
            field = value
            thumbPaint.shader = value?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            invalidate()
        }

    private var pressedShutter = false
    private var flyFrom: Bitmap? = null
    private var flyAt = Long.MIN_VALUE
    private val bg = Paint().apply { color = 0xCC000000.toInt() }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }
    private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbFrame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }
    private val emptyThumb = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF333333.toInt() }
    private val flipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
    }
    private val flipBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FFFFFF }
    private val thumbRect = RectF()
    private val flyRect = RectF()
    private val shaderMatrix = Matrix()
    private var shutterX = 0f
    private var shutterY = 0f
    private var shutterR = 0f
    private var flipX = 0f

    init {
        isHapticFeedbackEnabled = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        shutterX = w / 2f
        shutterY = h * 0.48f
        shutterR = dp(38f)
        ringPaint.strokeWidth = dp(5f)
        thumbFrame.strokeWidth = dp(2f)
        val t = dp(60f)
        val left = w * 0.17f - t / 2f
        thumbRect.set(left, shutterY - t / 2f, left + t, shutterY + t / 2f)
        flipX = w * 0.83f
        flipPaint.textSize = dp(28f)
    }

    /** Shows a shrinking copy of the photo flying into the thumbnail corner. */
    fun flyIn(photo: Bitmap) {
        flyFrom = photo
        flyAt = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val x = event.getX(event.actionIndex)
                val third = width / 3f
                when {
                    x < third -> onThumb()
                    x > third * 2 && canFlip -> onFlip()
                    else -> {
                        pressedShutter = true
                        onShutter()
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> pressedShutter = false
        }
        invalidate()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bg)
        canvas.drawCircle(shutterX, shutterY, shutterR, ringPaint)
        canvas.drawCircle(shutterX, shutterY, shutterR * if (pressedShutter) 0.72f else 0.82f, white)

        val r = dp(8f)
        val b = thumb
        if (b != null) {
            // Centre-crop the thumbnail into its square.
            val s = maxOf(thumbRect.width() / b.width, thumbRect.height() / b.height)
            shaderMatrix.setScale(s, s)
            shaderMatrix.postTranslate(
                thumbRect.centerX() - b.width * s / 2f, thumbRect.centerY() - b.height * s / 2f,
            )
            thumbPaint.shader?.setLocalMatrix(shaderMatrix)
            canvas.drawRoundRect(thumbRect, r, r, thumbPaint)
        } else {
            canvas.drawRoundRect(thumbRect, r, r, emptyThumb)
        }
        canvas.drawRoundRect(thumbRect, r, r, thumbFrame)

        if (canFlip) {
            canvas.drawCircle(flipX, shutterY, dp(28f), flipBg)
            canvas.drawText("🔄", flipX, shutterY - (flipPaint.descent() + flipPaint.ascent()) / 2f, flipPaint)
        }

        val from = flyFrom
        if (from != null && !from.isRecycled) {
            val t = ((SystemClock.uptimeMillis() - flyAt).toFloat() / FLY_MS).coerceIn(0f, 1f)
            if (t < 1f) {
                val e = 1f - (1f - t) * (1f - t)
                val startW = width * 0.5f
                val startH = startW * from.height / from.width
                val cx = shutterX + (thumbRect.centerX() - shutterX) * e
                val cy = -startH / 2f + (thumbRect.centerY() + startH / 2f) * e
                val w = startW + (thumbRect.width() - startW) * e
                val h = startH + (thumbRect.height() - startH) * e
                flyRect.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
                canvas.drawBitmap(from, null, flyRect, null)
                postInvalidateOnAnimation()
            } else {
                flyFrom = null
            }
        }
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    private companion object {
        const val FLY_MS = 320L
    }
}
