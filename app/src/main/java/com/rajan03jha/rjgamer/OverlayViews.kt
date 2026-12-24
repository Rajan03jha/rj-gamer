package com.rajan03jha.rjgamer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import kotlin.math.sin

/** स्टाइलिश subscriber counter */
class CounterView(context: Context) : View(context) {
    private val prefs = Extras(context)
    private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.15f
    }
    private val box = Paint(Paint.ANTI_ALIAS_FLAG)
    private var text = "—"

    private fun px(): Float {
        val m = resources.displayMetrics
        return minOf(m.widthPixels, m.heightPixels) * prefs.size / 100f
    }

    /** सेटिंग या नंबर बदलने पर; नंबर बदले तो हल्का सा उछाल */
    fun update() {
        val next = prefs.countText()
        if (next != text && text != "—") {
            animate().scaleX(1.12f).scaleY(1.12f).setDuration(160).withEndAction {
                animate().scaleX(1f).scaleY(1f).setDuration(220)
            }
        }
        text = next
        requestLayout()
        invalidate()
    }

    private fun setUpPaints() {
        val size = px()
        number.textSize = size
        number.typeface = when (prefs.font) {
            1 -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
            2 -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            3 -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
            else -> Typeface.create("sans-serif-black", Typeface.NORMAL)
        }
        label.textSize = size * 0.3f
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        setUpPaints()
        val size = px()
        val width = maxOf(number.measureText(text), label.measureText(prefs.label)) + size
        setMeasuredDimension(width.toInt(), (size * 1.85f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        setUpPaints()
        val size = px()
        val cx = width / 2f
        val y = size * 1.12f
        if (prefs.background != 2) {
            box.color = if (prefs.background == 0) 0xCC0B0E1A.toInt() else 0xEEFFFFFF.toInt()
            canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), size * 0.35f, size * 0.35f, box)
        }
        number.shader = null
        number.clearShadowLayer()
        number.style = Paint.Style.FILL
        number.color = prefs.color1
        when (prefs.style) {
            1 -> number.setShadowLayer(size * 0.25f, 0f, 0f, prefs.color1)
            2 -> number.shader = LinearGradient(
                0f, y - size, width.toFloat(), y, prefs.color1, prefs.color2, Shader.TileMode.CLAMP
            )
            3 -> {
                number.style = Paint.Style.STROKE
                number.strokeWidth = size * 0.14f
                number.strokeJoin = Paint.Join.ROUND
                number.color = prefs.color2
                canvas.drawText(text, cx, y, number)
                number.style = Paint.Style.FILL
                number.color = prefs.color1
            }
            4 -> {
                number.color = prefs.color2
                val depth = maxOf(2, (size * 0.08f).toInt())
                for (i in depth downTo 1) canvas.drawText(text, cx + i, y + i, number)
                number.color = prefs.color1
            }
        }
        canvas.drawText(text, cx, y, number)
        if (prefs.style == 1) canvas.drawText(text, cx, y, number)
        label.color = if (prefs.background == 1) Color.BLACK else Color.WHITE
        canvas.drawText(prefs.label, cx, size * 1.62f, label)
    }
}

/** लाइव आने तक उलटी गिनती */
class TimerView(context: Context) : View(context) {
    private val prefs = Extras(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC0B0E1A.toInt() }

    private fun px(): Float {
        val m = resources.displayMetrics
        return minOf(m.widthPixels, m.heightPixels) * prefs.timerSize / 100f
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val size = px()
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.textSize = size
        var width = paint.measureText(prefs.timerText())
        val title = prefs.timerHeading
        val heading = title.isNotEmpty()
        if (heading) {
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textSize = size * 0.4f
            width = maxOf(width, paint.measureText(title))
        }
        setMeasuredDimension((width + size).toInt(), (size * if (heading) 2.05f else 1.45f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val size = px()
        val title = prefs.timerHeading
        val heading = title.isNotEmpty()
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), size * 0.35f, size * 0.35f, box)
        if (heading) {
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textSize = size * 0.4f
            paint.color = 0xFFFFC14D.toInt()
            canvas.drawText(title, width / 2f, size * 0.62f, paint)
        }
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.textSize = size
        paint.color = Color.WHITE
        canvas.drawText(prefs.timerText(), width / 2f, size * if (heading) 1.7f else 1.08f, paint)
        postInvalidateDelayed(200)
    }
}

/** फ़ोन पर पूरी स्क्रीन वाली "इंतज़ार करें" स्क्रीन */
class WaitView(context: Context) : View(context) {
    private val prefs = Extras(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val background = Paint()

    private fun line(canvas: Canvas, value: String, y: Float, size: Float, color: Int) {
        paint.color = color
        paint.textSize = size
        val max = width * 0.92f
        val wide = paint.measureText(value)
        if (wide > max) paint.textSize = size * max / wide
        canvas.drawText(value, width / 2f, y, paint)
    }

    override fun onDraw(canvas: Canvas) {
        val i = prefs.template
        val t = WAIT_TEMPLATES[i]
        val w = width.toFloat()
        val h = height.toFloat()
        val u = minOf(w, h) / 100f
        val time = SystemClock.uptimeMillis()
        background.shader = LinearGradient(0f, 0f, w, h, t.from, t.to, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, background)

        paint.typeface = Typeface.DEFAULT_BOLD
        if (prefs.timerOn) {
            if (prefs.timerHeading.isNotEmpty()) line(canvas, prefs.timerHeading, h * 0.09f, u * 4.5f, 0xFFFFC14D.toInt())
            line(canvas, prefs.timerText(), h * 0.17f, u * 10, Color.WHITE)
        }
        val pulse = 1f + 0.08f * sin(time / 300.0).toFloat()
        line(canvas, t.emoji, h * 0.30f, u * 22 * pulse, Color.WHITE)
        line(canvas, prefs.waitTitle(i), h * 0.46f, u * 11, Color.WHITE)
        line(canvas, prefs.waitSubtitle(i), h * 0.54f, u * 4.5f, 0xFFE6E8F5.toInt())
        for (dot in 0..2) {
            paint.color = if ((time / 350 % 3).toInt() == dot) Color.WHITE else 0x55FFFFFF
            canvas.drawCircle(w / 2 + (dot - 1) * u * 6, h * 0.61f, u * 1.6f, paint)
        }
        if (prefs.counterOn && prefs.source != SOURCE_BROWSER) {
            line(canvas, "${prefs.countText()}  ${prefs.label}", h * 0.70f, u * 6, prefs.color2)
        }
        line(canvas, "RJ GAMER", h * 0.76f, u * 3.5f, 0x99FFFFFF.toInt())
        postInvalidateDelayed(50)
    }
}
