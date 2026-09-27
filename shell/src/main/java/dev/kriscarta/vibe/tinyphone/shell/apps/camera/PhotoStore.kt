package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import java.io.File

/**
 * The toddler's album on disk (SPEC §4): `filesDir/photos/`, private to the app, capped by
 * [PhotoAlbum]. Saving and decoding run on one background thread, in order; results come
 * back on the main thread. Created per entry and [release]d in `stop()` — the files stay,
 * nothing else carries over.
 */
internal class PhotoStore(context: Context) {

    val dir = File(context.filesDir, "photos").apply { mkdirs() }
    private val thread = HandlerThread("photos").apply { start() }
    private val worker = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())

    /** Photo names, newest first. Cheap: at most [PhotoAlbum.CAP] names. */
    fun list(): List<String> = PhotoAlbum.newestFirst(dir.list()?.toList() ?: emptyList())

    /**
     * Saves [photo] as JPEG and trims the album to the cap, then calls [done] on the main
     * thread with the new name and a small thumbnail. Writes to a temp file first so a
     * half-written photo never shows up in the album.
     */
    fun save(photo: Bitmap, thumbPx: Int, done: (String, Bitmap?) -> Unit) {
        worker.post {
            val name = PhotoAlbum.nameFor(System.currentTimeMillis(), dir.list()?.toList() ?: emptyList())
            val ok = runCatching {
                val tmp = File(dir, "$name.tmp")
                tmp.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
                check(tmp.renameTo(File(dir, name)))
            }.isSuccess
            for (old in PhotoAlbum.overCap(dir.list()?.toList() ?: emptyList())) File(dir, old).delete()
            // No recycle(): the shutter's fly-in animation may still be drawing this bitmap.
            val thumb = if (ok) scaled(photo, thumbPx) else null
            if (ok) main.post { done(name, thumb) }
        }
    }

    /** Decodes a photo scaled down to about [reqW]×[reqH], in RGB_565 to spare memory. */
    fun load(name: String, reqW: Int, reqH: Int, done: (Bitmap?) -> Unit) {
        worker.post {
            val bmp = decode(File(dir, name), reqW, reqH)
            main.post { done(bmp) }
        }
    }

    fun release() {
        // quitSafely still finishes a save that's already queued.
        thread.quitSafely()
    }

    private fun decode(f: File, reqW: Int, reqH: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        if (bounds.outWidth <= 0) return@runCatching null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = PhotoAlbum.sampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(f.path, opts)
    }.getOrNull()

    private fun scaled(b: Bitmap, px: Int): Bitmap {
        val s = px.toFloat() / minOf(b.width, b.height)
        return Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
    }

    private companion object {
        const val JPEG_QUALITY = 85
    }
}
