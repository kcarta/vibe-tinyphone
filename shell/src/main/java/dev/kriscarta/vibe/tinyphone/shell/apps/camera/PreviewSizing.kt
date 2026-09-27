package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import kotlin.math.abs

/**
 * Pure maths for showing a camera preview in a portrait view (SPEC §3): which of the
 * camera's preview sizes to ask for, and how to scale the picture so it fills the view
 * without squashing (centre-crop). JVM-tested; [CameraPreview] applies the numbers.
 *
 * Camera sizes are in the sensor's landscape orientation (w ≥ h). With the phone upright
 * and a sensor mounted at 90° or 270° (almost every phone), the picture shows rotated, so
 * it's [upright] h × w on screen. The system's texture transform does that rotation; we
 * only fix the shape.
 */
object PreviewSizing {

    data class Dims(val w: Int, val h: Int)

    /** Scale factors about the view's centre. */
    data class Scale(val x: Float, val y: Float)

    /** The size the picture has on an upright screen, for a sensor mounted at [sensorDegrees]. */
    fun upright(buffer: Dims, sensorDegrees: Int): Dims =
        if (sensorDegrees % 180 == 90) Dims(buffer.h, buffer.w) else buffer

    /**
     * Picks a preview size for a [viewW]×[viewH] view: the one closest in shape among those
     * that cover the view at least [minCover] of the way (old hardware doesn't need more),
     * smallest first on ties. Sizes above [maxPixels] are skipped unless nothing else is
     * offered. If nothing covers, the closest shape, biggest first.
     */
    fun choose(
        sizes: List<Dims>,
        viewW: Int,
        viewH: Int,
        sensorDegrees: Int,
        minCover: Float = 0.75f,
        maxPixels: Int = 1920 * 1080,
    ): Dims {
        require(sizes.isNotEmpty()) { "camera offers no preview sizes" }
        val want = viewW.toFloat() / viewH
        fun shapeError(d: Dims): Float {
            val u = upright(d, sensorDegrees)
            return abs(u.w.toFloat() / u.h - want)
        }
        fun covers(d: Dims): Boolean {
            val u = upright(d, sensorDegrees)
            return u.w >= viewW * minCover && u.h >= viewH * minCover
        }
        val affordable = sizes.filter { it.w * it.h <= maxPixels }.ifEmpty { sizes }
        val covering = affordable.filter(::covers)
        // Among sizes that cover, the smallest will do; if none cover, the biggest is best.
        return if (covering.isNotEmpty()) {
            covering.minWith(compareBy({ (shapeError(it) * 100).toInt() }, { it.w * it.h }))
        } else {
            affordable.minWith(compareBy({ (shapeError(it) * 100).toInt() }, { -it.w * it.h }))
        }
    }

    /**
     * Centre-crop: the view shows the picture stretched to its own shape by default, so
     * scale one axis up until the picture's real shape fills it and the overflow is
     * cropped equally on both sides.
     */
    fun cropScale(viewW: Int, viewH: Int, picture: Dims): Scale {
        val viewAspect = viewW.toFloat() / viewH
        val picAspect = picture.w.toFloat() / picture.h
        return if (picAspect > viewAspect) Scale(picAspect / viewAspect, 1f)
        else Scale(1f, viewAspect / picAspect)
    }
}
