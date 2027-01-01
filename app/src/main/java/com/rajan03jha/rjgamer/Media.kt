package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import java.io.File

/** बैनर / बॉक्स की फ़ोटो, GIF या वीडियो */

/** चुनी हुई फ़ाइल जाँचकर ऐप के अंदर रखता है। लौटाता है: वीडियो है या नहीं। background thread से बुलाएँ। */
fun saveMedia(context: Context, uri: Uri, target: File): Boolean {
    val video = context.contentResolver.getType(uri)?.startsWith("video/") == true
    val temp = File(target.path + ".new")
    context.contentResolver.openInputStream(uri)!!.use { from -> temp.outputStream().use { from.copyTo(it) } }
    if (video) {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(temp.path)
            checkNotNull(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH))
        } finally {
            reader.release()
        }
    } else {
        loadPicture(temp) ?: error("image")
    }
    check(temp.renameTo(target))
    return video
}

private fun loadPicture(file: File) = runCatching {
    ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
        val f = minOf(1f, 1280f / maxOf(info.size.width, info.size.height))
        decoder.setTargetSize(maxOf(1, (info.size.width * f).toInt()), maxOf(1, (info.size.height * f).toInt()))
    }
}.getOrNull()

/** aspect = चौड़ाई / ऊँचाई; वीडियो का पता बाद में चलता है। फ़ाइल न खुले तो null */
fun mediaView(context: Context, file: File, video: Boolean, onAspect: (Float) -> Unit): View? {
    if (!file.isFile) return null
    if (video) {
        onAspect(16f / 9f)
        return KeyVideoView(context, file, false, 0, false, { w, h -> onAspect(w.toFloat() / h) }, {})
    }
    val picture = loadPicture(file) ?: return null
    onAspect(picture.intrinsicWidth.toFloat() / maxOf(1, picture.intrinsicHeight))
    (picture as? AnimatedImageDrawable)?.apply {
        repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        start()
    }
    return ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        setImageDrawable(picture)
    }
}

/** कोने का गोल बटन */
fun cornerButton(context: Context, mark: String) = TextView(context).apply {
    text = mark
    textSize = 16f
    gravity = Gravity.CENTER
    setTextColor(Color.WHITE)
    background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(0xAA000000.toInt())
    }
}

fun cornerParams(context: Context, gravity: Int): FrameLayout.LayoutParams {
    val size = (32 * context.resources.displayMetrics.density).toInt()
    return FrameLayout.LayoutParams(size, size, gravity)
}

/**
 * तैरती खिड़की: एक उँगली से खिसकाएँ, ⤡ खींचकर या दो उँगली से छोटा-बड़ा (अनुपात वही रहता है)।
 * size = स्क्रीन की छोटी भुजा का प्रतिशत
 */
@SuppressLint("ClickableViewAccessibility")
fun floatingTouch(
    view: View, grip: View, windows: WindowManager, p: WindowManager.LayoutParams,
    locked: () -> Boolean, size: () -> Int, resize: (Int) -> Unit, moved: (Float, Float) -> Unit,
) {
    fun screen() = windows.maximumWindowMetrics.bounds
    fun clamp(v: Float) = v.toInt().coerceIn(10, 100)
    var startX = 0
    var startY = 0
    var touchX = 0f
    var touchY = 0f
    var dragging = false
    var pinched = false
    var zoom = 40f
    val pinch = ScaleGestureDetector(view.context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            zoom = size().toFloat()
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            zoom = (zoom * detector.scaleFactor).coerceIn(10f, 100f)
            resize(zoom.toInt())
            return true
        }
    })
    view.setOnTouchListener { _, e ->
        if (locked()) return@setOnTouchListener true
        pinch.onTouchEvent(e)
        if (e.pointerCount > 1) pinched = true
        val maxX = (screen().width() - p.width).coerceAtLeast(0)
        val maxY = (screen().height() - p.height).coerceAtLeast(0)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = false
                pinched = false
                startX = p.x; startY = p.y; touchX = e.rawX; touchY = e.rawY
            }
            MotionEvent.ACTION_MOVE -> if (!pinched) {
                dragging = true
                p.x = (startX + (e.rawX - touchX).toInt()).coerceIn(0, maxX)
                p.y = (startY + (e.rawY - touchY).toInt()).coerceIn(0, maxY)
                windows.updateViewLayout(view, p)
            }
            MotionEvent.ACTION_UP -> if (dragging && !pinched) moved(
                if (maxX == 0) 0f else p.x.toFloat() / maxX,
                if (maxY == 0) 0f else p.y.toFloat() / maxY,
            )
        }
        true
    }
    var from = 40
    var gripX = 0f
    var gripY = 0f
    grip.setOnTouchListener { _, e ->
        val short = minOf(screen().width(), screen().height())
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                from = size(); gripX = e.rawX; gripY = e.rawY
            }
            MotionEvent.ACTION_MOVE ->
                resize(clamp(from + ((e.rawX - gripX) + (e.rawY - gripY)) * 100 / short))
        }
        true
    }
}
