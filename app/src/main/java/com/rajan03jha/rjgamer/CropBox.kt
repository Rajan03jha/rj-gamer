package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.abs

/** पेज के ऊपर खींचने वाला क्रॉप डिब्बा: कोने या किनारे खींचें, बीच से खिसकाएँ */
@SuppressLint("ViewConstructor")
class CropBox(context: Context, private val look: WebLook, private val changed: () -> Unit) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var l = look.left
    private var t = look.top
    private var r = look.right
    private var b = look.bottom
    private var lastX = 0f
    private var lastY = 0f
    private var moveL = false
    private var moveT = false
    private var moveR = false
    private var moveB = false

    /** दो उंगली: डिब्बा बीच से छोटा-बड़ा */
    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val w = ((r - l) * detector.scaleFactor).coerceIn(MIN, 1f)
            val h = ((b - t) * detector.scaleFactor).coerceIn(MIN, 1f)
            l = ((l + r - w) / 2).coerceIn(0f, 1f - w)
            t = ((t + b - h) / 2).coerceIn(0f, 1f - h)
            r = l + w
            b = t + h
            invalidate()
            return true
        }
    })
    private var pinched = false

    fun reset() {
        l = 0f; t = 0f; r = 1f; b = 1f
        save()
    }

    private fun save() {
        look.saveCrop(l, t, r, b)
        invalidate()
        changed()
    }

    override fun onDraw(canvas: Canvas) {
        val x1 = l * width
        val y1 = t * height
        val x2 = r * width
        val y2 = b * height
        paint.style = Paint.Style.FILL
        paint.color = 0x99000000.toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), y1, paint)
        canvas.drawRect(0f, y2, width.toFloat(), height.toFloat(), paint)
        canvas.drawRect(0f, y1, x1, y2, paint)
        canvas.drawRect(x2, y1, width.toFloat(), y2, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * density
        paint.color = Color.YELLOW
        canvas.drawRect(x1, y1, x2, y2, paint)
        paint.style = Paint.Style.FILL
        for (x in listOf(x1, x2)) for (y in listOf(y1, y2)) canvas.drawCircle(x, y, 7 * density, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        pinch.onTouchEvent(e)
        if (e.actionMasked == MotionEvent.ACTION_DOWN) pinched = false
        if (e.pointerCount > 1) pinched = true
        if (pinched) {
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) save()
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                lastX = e.x
                lastY = e.y
                val reach = 28 * density
                moveL = abs(e.x - l * width) < reach
                moveR = !moveL && abs(e.x - r * width) < reach
                moveT = abs(e.y - t * height) < reach
                moveB = !moveT && abs(e.y - b * height) < reach
                // किनारे से दूर: पूरा डिब्बा खिसकाएँ
                if (!(moveL || moveR || moveT || moveB)) {
                    moveL = true; moveR = true; moveT = true; moveB = true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                var dx = (e.x - lastX) / width.coerceAtLeast(1)
                var dy = (e.y - lastY) / height.coerceAtLeast(1)
                lastX = e.x
                lastY = e.y
                if (moveL && moveR) dx = dx.coerceIn(-l, 1f - r)
                if (moveT && moveB) dy = dy.coerceIn(-t, 1f - b)
                val nl = if (moveL) l + dx else l
                val nr = if (moveR) r + dx else r
                val nt = if (moveT) t + dy else t
                val nb = if (moveB) b + dy else b
                l = nl.coerceIn(0f, r - MIN)
                r = nr.coerceIn(l + MIN, 1f)
                t = nt.coerceIn(0f, b - MIN)
                b = nb.coerceIn(t + MIN, 1f)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> save()
        }
        return true
    }

    private companion object {
        const val MIN = 0.05f
    }
}
