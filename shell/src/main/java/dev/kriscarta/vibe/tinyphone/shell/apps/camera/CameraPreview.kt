package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import dev.kriscarta.vibe.tinyphone.shell.apps.camera.PreviewSizing.Dims

/**
 * The camera core shared by the silly mirror (SPEC §3) and the camera (SPEC §4): a
 * full-screen Camera2 preview in a [TextureView], centre-cropped to fill the view.
 *
 * It manages its own lifecycle with no hooks from the shell: the camera is open only
 * while the view is attached, its window is visible, it's [active], and it hasn't been
 * [release]d. Screen off hides the window, which closes the camera; screen on reopens it.
 * All state lives on the main thread; Camera2 calls back on a private background thread
 * and every callback hops back to the main thread, where stale ones (from a camera that
 * has since been closed) are ignored by generation number.
 *
 * It never asks for the CAMERA permission — a toddler would answer the dialog. Without it
 * (or without any camera) it reports [State.NO_PERMISSION] / [State.NO_CAMERA] and the
 * mini-app shows its sleeping-camera face.
 */
internal class CameraPreview(
    context: Context,
    preferFront: Boolean,
    private val onState: (State) -> Unit,
) : FrameLayout(context), TextureView.SurfaceTextureListener {

    enum class State { STARTING, LIVE, NO_PERMISSION, NO_CAMERA, FAILED }

    val texture = TextureView(context)
    private val manager = context.getSystemService(CameraManager::class.java)
    private val thread = HandlerThread("camera").apply { start() }
    private val handler = Handler(thread.looper)

    // Callbacks hop to the main thread through this, not View.post: a detached view's
    // posts can wait forever, and a late "camera opened" must still get closed.
    private val main = Handler(Looper.getMainLooper())

    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var surface: Surface? = null
    private var opening = false
    private var generation = 0
    @Volatile private var released = false
    private var windowShown = false

    /** False while the mini-app shows something else (My photos) — the camera rests. */
    var active = true
        set(value) {
            field = value
            if (value) maybeOpen() else close()
        }

    var state = State.STARTING
        private set

    private var facingFront = preferFront
    private var buffer: Dims? = null
    private var sensorDegrees = 90

    // The shape effects on top of the centre-crop (SPEC §3).
    private var stretchX = 1f
    private var stretchY = 1f
    private var upsideDown = false
    private val matrix = Matrix()

    init {
        texture.surfaceTextureListener = this
        addView(texture, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    /** True when the phone has both a front and a back camera to flip between. */
    val canFlip: Boolean by lazy {
        val facings = cameraIds().mapNotNull { facingOf(it) }.toSet()
        CameraCharacteristics.LENS_FACING_FRONT in facings && CameraCharacteristics.LENS_FACING_BACK in facings
    }

    /** Which camera is showing, for mirroring decisions. */
    val isFront: Boolean get() = facingFront

    fun flip() {
        facingFront = !facingFront
        close()
        maybeOpen()
    }

    /** A colour effect on the live picture (the GPU applies it; null for none). */
    fun setColourEffect(paint: Paint?) {
        texture.setLayerPaint(paint)
    }

    fun setShape(sx: Float, sy: Float, flip: Boolean) {
        stretchX = sx
        stretchY = sy
        upsideDown = flip
        applyTransform()
    }

    /** The picture as it looks on screen right now, or null when there's no picture. */
    fun capture(): Bitmap? = if (state == State.LIVE) texture.bitmap else null

    /** Closes the camera for good and stops its thread (the mini-app's `stop()`). */
    fun release() {
        released = true
        close()
        // Let any in-flight camera callback land (and close its device) before the thread goes.
        handler.postDelayed({ thread.quitSafely() }, QUIT_DELAY_MS)
    }

    // ---- Lifecycle triggers ----

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        windowShown = visibility == View.VISIBLE
        if (windowShown) maybeOpen() else close()
    }

    override fun onDetachedFromWindow() {
        close()
        super.onDetachedFromWindow()
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) = maybeOpen()

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = applyTransform()

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        close()
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}

    // ---- Opening and closing ----

    private fun maybeOpen() {
        if (released || !active || !windowShown || !isAttachedToWindow || !texture.isAvailable) return
        if (device != null || opening) return
        if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            report(State.NO_PERMISSION)
            return
        }
        val id = pickCamera() ?: run {
            report(State.NO_CAMERA)
            return
        }
        try {
            val chars = manager.getCameraCharacteristics(id)
            sensorDegrees = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val sizes = map?.getOutputSizes(SurfaceTexture::class.java)?.map { Dims(it.width, it.height) }
            if (sizes.isNullOrEmpty()) {
                report(State.FAILED)
                return
            }
            val size = PreviewSizing.choose(sizes, width, height, sensorDegrees)
            buffer = size
            texture.surfaceTexture?.setDefaultBufferSize(size.w, size.h)
            applyTransform()
            opening = true
            report(State.STARTING)
            val gen = ++generation
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) {
                    if (released) {
                        d.close()
                        return
                    }
                    main.post {
                        if (gen != generation) d.close()
                        else {
                            device = d
                            opening = false
                            startSession(d, gen)
                        }
                    }
                }

                override fun onDisconnected(d: CameraDevice) {
                    main.post {
                        d.close()
                        if (gen == generation) {
                            device = null
                            opening = false
                            report(State.STARTING)
                        }
                    }
                }

                override fun onError(d: CameraDevice, error: Int) {
                    main.post {
                        d.close()
                        if (gen == generation) {
                            device = null
                            opening = false
                            report(State.FAILED)
                        }
                    }
                }
            }, handler)
        } catch (e: Exception) {
            // CameraAccessException, a camera in use by something else, a HAL hiccup:
            // show the sleeping camera rather than crash.
            opening = false
            report(State.FAILED)
        }
    }

    @Suppress("DEPRECATION") // createCaptureSession(List) is the only form on API 26–27.
    private fun startSession(d: CameraDevice, gen: Int) {
        val st = texture.surfaceTexture ?: return
        val s = Surface(st)
        surface = s
        try {
            d.createCaptureSession(listOf(s), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(cs: CameraCaptureSession) {
                    main.post {
                        if (gen != generation) {
                            cs.close()
                            return@post
                        }
                        session = cs
                        try {
                            val req = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                addTarget(s)
                                set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                                set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                            }
                            cs.setRepeatingRequest(req.build(), null, handler)
                            report(State.LIVE)
                        } catch (e: Exception) {
                            report(State.FAILED)
                        }
                    }
                }

                override fun onConfigureFailed(cs: CameraCaptureSession) {
                    main.post { if (gen == generation) report(State.FAILED) }
                }
            }, handler)
        } catch (e: Exception) {
            report(State.FAILED)
        }
    }

    private fun close() {
        generation++
        opening = false
        runCatching { session?.close() }
        runCatching { device?.close() }
        session = null
        device = null
        surface?.release()
        surface = null
    }

    private fun report(s: State) {
        if (state == s) return
        state = s
        onState(s)
    }

    // ---- Cameras ----

    private fun cameraIds(): List<String> = runCatching { manager.cameraIdList.toList() }.getOrDefault(emptyList())

    private fun facingOf(id: String): Int? =
        runCatching { manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) }.getOrNull()

    /** The preferred facing if the phone has it, else any camera. */
    private fun pickCamera(): String? {
        val ids = cameraIds()
        val want = if (facingFront) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
        return ids.firstOrNull { facingOf(it) == want } ?: ids.firstOrNull()?.also {
            facingFront = facingOf(it) == CameraCharacteristics.LENS_FACING_FRONT
        }
    }

    private fun applyTransform() {
        val b = buffer ?: return
        if (width == 0 || height == 0) return
        val crop = PreviewSizing.cropScale(width, height, PreviewSizing.upright(b, sensorDegrees))
        val flip = if (upsideDown) -1f else 1f
        matrix.setScale(crop.x * stretchX * flip, crop.y * stretchY * flip, width / 2f, height / 2f)
        texture.setTransform(matrix)
    }

    private companion object {
        const val QUIT_DELAY_MS = 1500L
    }
}
