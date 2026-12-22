package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/** लैपटॉप स्क्रीन का छोटा नमूना: उँगली से फेस कैम खींचकर रखें */
class LayoutPad(context: Context, private val onChange: (FaceLayout) -> Unit) : View(context) {
    var layout = FaceLayout()
        set(v) {
            field = v
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, w * 9 / 16)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.rgb(28, 32, 48))
        paint.style = Paint.Style.FILL
        paint.color = Color.GRAY
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = height / 12f
        canvas.drawText("गेम की स्क्रीन (खींचकर कैमरा रखें)", width / 2f, height / 2f, paint)

        val h = layout.size * height
        val w = if (layout.shape == "rectangle") h * 4 / 3 else h
        val cx = layout.x * width
        val cy = layout.y * height
        val r = RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        val path = Path()
        when (layout.shape) {
            "circle" -> path.addOval(r, Path.Direction.CW)
            "rounded" -> path.addRoundRect(r, h * 0.18f, h * 0.18f, Path.Direction.CW)
            "triangle" -> {
                path.moveTo(cx, r.top); path.lineTo(r.right, r.bottom); path.lineTo(r.left, r.bottom); path.close()
            }
            "hexagon" -> {
                path.moveTo(r.left + w * .25f, r.top); path.lineTo(r.left + w * .75f, r.top)
                path.lineTo(r.right, cy); path.lineTo(r.left + w * .75f, r.bottom)
                path.lineTo(r.left + w * .25f, r.bottom); path.lineTo(r.left, cy); path.close()
            }
            else -> path.addRect(r, Path.Direction.CW)
        }
        paint.color = if (layout.visible) Color.rgb(255, 122, 24) else Color.DKGRAY
        canvas.drawPath(path, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent.requestDisallowInterceptTouchEvent(true)
        layout = layout.copy(
            x = (event.x / width).coerceIn(0f, 1f),
            y = (event.y / height).coerceIn(0f, 1f),
        )
        onChange(layout)
        return true
    }
}
