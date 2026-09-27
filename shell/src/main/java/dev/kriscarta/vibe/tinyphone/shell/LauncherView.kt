package dev.kriscarta.vibe.tinyphone.shell

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import kotlin.math.min

/**
 * Home screen: one big tappable tile per [MiniApp], arranged into a centered grid whose
 * column count fits the screen's shape ([LauncherGrid]) — one tall column for a couple of
 * apps on a portrait phone, more columns as the list grows.
 */
class LauncherView(
    context: Context,
    apps: List<MiniApp>,
    onSelect: (MiniApp) -> Unit,
) : ViewGroup(context) {

    private val gutterPx = dp(GUTTER_DP)

    init {
        setBackgroundColor(Color.WHITE)
        clipChildren = false
        for (app in apps) addView(TileView(context, app) { onSelect(app) })
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val n = childCount
        if (n == 0) return

        val totalW = (r - l).toFloat()
        val totalH = (b - t).toFloat()
        val cols = LauncherGrid.columnsFor(n, totalW, totalH, gutterPx)
        val rows = LauncherGrid.rowsFor(n, cols)
        val lastRowCount = n - cols * (rows - 1)
        val tileSize = LauncherGrid.tileSize(n, cols, totalW, totalH, gutterPx).toInt()
            .coerceAtLeast(1)

        val gridW = cols * tileSize + (cols + 1) * gutterPx
        val gridH = rows * tileSize + (rows + 1) * gutterPx
        val offsetX = (totalW - gridW) / 2f + gutterPx
        val offsetY = (totalH - gridH) / 2f + gutterPx

        for (i in 0 until n) {
            val row = i / cols
            val colInRow = i % cols
            val rowCount = if (row == rows - 1) lastRowCount else cols
            val rowShift = (cols - rowCount) * (tileSize + gutterPx) / 2f
            val x = (offsetX + rowShift + colInRow * (tileSize + gutterPx)).toInt()
            val y = (offsetY + row * (tileSize + gutterPx)).toInt()
            getChildAt(i).layout(x, y, x + tileSize, y + tileSize)
        }
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    private companion object {
        // Space between tiles and around the grid's edge.
        const val GUTTER_DP = 16f
    }

    private class TileView(
        context: Context,
        private val app: MiniApp,
        private val onPress: () -> Unit,
    ) : View(context) {

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = app.tileColor.toInt() }
        private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            color = Color.WHITE
            isFakeBoldText = true
        }
        private val cornerRadiusPx = 28f * resources.displayMetrics.density
        private val rect = RectF()

        private companion object {
            // Tile proportions, as fractions of the tile size.
            const val GLYPH_SIZE = 0.44f
            const val GLYPH_CENTER_Y = 0.46f  // emoji sits a little above center...
            const val LABEL_SIZE = 0.12f
            const val LABEL_CENTER_Y = 0.80f  // ...label below it
        }

        init {
            isClickable = true
            contentDescription = app.title
        }

        override fun onDraw(canvas: Canvas) {
            rect.set(0f, 0f, width.toFloat(), height.toFloat())
            canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, bgPaint)

            val cx = width / 2f
            glyphPaint.textSize = min(width, height) * GLYPH_SIZE
            val gfm = glyphPaint.fontMetrics
            val glyphBaseline = height * GLYPH_CENTER_Y - (gfm.ascent + gfm.descent) / 2f
            canvas.drawText(app.tileEmoji, cx, glyphBaseline, glyphPaint)

            labelPaint.textSize = min(width, height) * LABEL_SIZE
            val lfm = labelPaint.fontMetrics
            val labelBaseline = height * LABEL_CENTER_Y - (lfm.ascent + lfm.descent) / 2f
            canvas.drawText(app.title, cx, labelBaseline, labelPaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                onPress()
                animatePress()
                return true
            }
            return super.onTouchEvent(event)
        }

        private fun animatePress() {
            ValueAnimator.ofFloat(0.92f, 1f).apply {
                duration = 140
                addUpdateListener {
                    val v = it.animatedValue as Float
                    scaleX = v
                    scaleY = v
                }
                start()
            }
        }
    }
}
