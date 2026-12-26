package app.windbro

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View

/** The user drags the piece into the gap. Coordinates use the 221-wide units Windscribe expects. */
class CaptchaView(context: Context, private val c: Captcha) : View(context) {
    private fun bitmap(s: String) = android.util.Base64.decode(s, 0).let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    private val bg = bitmap(c.background)
    private val piece = bitmap(c.slider)
    private val scale = 221f / bg.width
    private val h = bg.height * scale
    private var x0 = 0f
    private var grab = 0f
    val trailX = mutableListOf<Int>()
    val trailY = mutableListOf<Int>()
    val solution get() = Math.round(x0 / scale)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(37, 99, 235) }

    override fun onMeasure(w: Int, hs: Int) {
        val width = MeasureSpec.getSize(w)
        setMeasuredDimension(width, ((h + 44) * width / 221f).toInt())
    }
    override fun onDraw(canvas: Canvas) {
        canvas.scale(width / 221f, width / 221f)
        canvas.drawBitmap(bg, null, RectF(0f, 0f, 221f, h), paint)
        val top = c.top * scale
        canvas.drawBitmap(piece, null, RectF(x0, top, x0 + piece.width * scale, top + piece.height * scale), paint)
        canvas.drawCircle(x0 + 16, h + 26, 16f, paint)
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x * 221 / width
        val y = e.y * 221 / width
        if (e.action == MotionEvent.ACTION_DOWN) {
            parent.requestDisallowInterceptTouchEvent(true)
            grab = x - x0; trailX.clear(); trailY.clear()
        } else if (e.action == MotionEvent.ACTION_MOVE) {
            x0 = (x - grab).coerceIn(0f, 221 - piece.width * scale)
            trailX.add(Math.round(x0)); trailY.add(Math.round(y))
            if (trailX.size > 50) { trailX.removeAt(0); trailY.removeAt(0) }
            invalidate()
        }
        return true
    }
}
