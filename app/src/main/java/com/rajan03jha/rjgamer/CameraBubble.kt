package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import livekit.org.webrtc.EglBase
import livekit.org.webrtc.EglRenderer
import livekit.org.webrtc.GlRectDrawer
import livekit.org.webrtc.VideoFrame
import java.io.File

const val FRAME_FILE = "frame.png"

/**
 * गेम के ऊपर तैरता छोटा कैमरा, सिर्फ़ आपको फ़ोन पर दिखता है।
 * Single-app sharing में यह window capture नहीं होती, इसलिए लाइव पर कैमरा दो बार नहीं दिखता।
 */
class CameraBubble(private val context: Context, egl: EglBase.Context) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val renderer = EglRenderer("rj-bubble")
    private var view: FrameLayout? = null
    private var clip: FrameLayout? = null
    private var back: ShapeBox? = null
    private var backImage: ImageView? = null
    private var frontImage: ImageView? = null
    private var loadedFrame = 0L
    private var params: WindowManager.LayoutParams? = null
    private var layout = FaceLayout()
    private val egl = egl
    @Volatile private var big: BigCamera? = null

    private val prefs = Prefs(context)
    // फ़ोन घुमाने पर उस दिशा की सेव की हुई जगह पर जाएँ
    private val rotation = object : ComponentCallbacks {
        override fun onConfigurationChanged(newConfig: Configuration) {
            root()?.post { if (view != null) show(layout) }
        }
        @Deprecated("Deprecated in Java")
        override fun onLowMemory() {}
    }

    init {
        renderer.init(egl, EglBase.CONFIG_PLAIN, GlRectDrawer())
        context.registerComponentCallbacks(rotation)
    }

    private fun root() = view

    private fun landscape() = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    /** बैनर की तरह: स्क्रीन के अंदर कितनी दूर तक खिसक सकता है */
    private fun range(width: Int, height: Int): Pair<Int, Int> {
        val screen = windows.maximumWindowMetrics.bounds
        return (screen.width() - width).coerceAtLeast(0) to (screen.height() - height).coerceAtLeast(0)
    }

    private fun place(p: WindowManager.LayoutParams) {
        val (maxX, maxY) = range(p.width, p.height)
        val (fx, fy) = prefs.bubblePosition(landscape())
        p.x = (maxX * fx).toInt()
        p.y = (maxY * fy).toInt()
    }

    /** camera thread से */
    fun onFrame(frame: VideoFrame) {
        val large = big
        if (large != null) large.onFrame(frame) else renderer.onFrame(frame)
    }

    private fun sizeFor(l: FaceLayout): Pair<Int, Int> {
        val m = context.resources.displayMetrics
        val h = (minOf(m.widthPixels, m.heightPixels) * l.size * 0.8f).toInt()
        val w = if (l.shape == "rectangle") h * 4 / 3 else h
        return w to h
    }

    /** main thread पर */
    @SuppressLint("ClickableViewAccessibility")
    fun show(l: FaceLayout) {
        layout = l
        if (!Settings.canDrawOverlays(context)) return
        // बड़ा कैमरा चालू हो तो छोटा हटा दें, वरना उल्टा
        if (prefs.big) {
            view?.let { runCatching { windows.removeViewImmediate(it) } }
            view = null
            loadedFrame = 0L
            (big ?: BigCamera(context, egl).also { big = it }).show(l.mirror)
            return
        }
        big?.let {
            big = null
            it.release()
        }
        val (w, h) = sizeFor(l)
        val scale = if (l.frame != 0L) l.frameScale else 1f
        val outerW = (w * scale).toInt()
        val outerH = (h * scale).toInt()
        renderer.setMirror(l.mirror)
        renderer.setLayoutAspectRatio(w.toFloat() / h)

        view?.let {
            val p = params ?: return
            p.width = outerW
            p.height = outerH
            place(p)
            decorate(l, w, h)
            windows.updateViewLayout(it, p)
            return
        }

        val root = FrameLayout(context)
        val behind = ShapeBox()
        val behindImage = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_XY }
        behind.addView(behindImage)
        val box = ShapeBox()
        val above = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_XY }
        root.addView(behind)
        root.addView(box, FrameLayout.LayoutParams(w, h, Gravity.CENTER))
        root.addView(above)
        back = behind
        backImage = behindImage
        clip = box
        frontImage = above

        val texture = TextureView(context)
        texture.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(s: SurfaceTexture, width: Int, height: Int) {
                renderer.createEglSurface(s)
            }
            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, width: Int, height: Int) {}
            override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
            override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean {
                renderer.releaseEglSurface { s.release() }
                return false
            }
        }
        box.addView(texture)

        val p = WindowManager.LayoutParams(
            outerW, outerH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        place(p)

        // उँगली से कहीं भी खींचें
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var dragging = false
        root.setOnTouchListener { _, e ->
            val (maxX, maxY) = range(p.width, p.height)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragging = !prefs.cameraLocked // लॉक हो तो हिले ही नहीं
                    startX = p.x; startY = p.y; touchX = e.rawX; touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> if (dragging) {
                    p.x = (startX + (e.rawX - touchX).toInt()).coerceIn(0, maxX)
                    p.y = (startY + (e.rawY - touchY).toInt()).coerceIn(0, maxY)
                    windows.updateViewLayout(root, p)
                }
                MotionEvent.ACTION_UP -> if (dragging) prefs.saveBubblePosition(
                    landscape(),
                    if (maxX == 0) 0f else p.x.toFloat() / maxX,
                    if (maxY == 0) 0f else p.y.toFloat() / maxY,
                )
            }
            true
        }

        decorate(l, w, h)
        windows.addView(root, p)
        view = root
        params = p
    }

    /** shape के हिसाब से काटने वाला डिब्बा */
    private inner class ShapeBox : FrameLayout(context) {
        override fun dispatchDraw(canvas: Canvas) {
            canvas.clipPath(outline(width.toFloat(), height.toFloat()))
            super.dispatchDraw(canvas)
        }
    }

    private fun decorate(l: FaceLayout, w: Int, h: Int) {
        if (l.frame != loadedFrame) {
            loadedFrame = l.frame
            val bitmap = if (l.frame == 0L) null
            else BitmapFactory.decodeFile(File(context.filesDir, FRAME_FILE).path)
            backImage?.setImageBitmap(bitmap)
            frontImage?.setImageBitmap(bitmap)
        }
        val framed = l.frame != 0L
        back?.visibility = if (framed && !l.frameOnTop) View.VISIBLE else View.GONE
        frontImage?.visibility = if (framed && l.frameOnTop) View.VISIBLE else View.GONE
        clip?.layoutParams = FrameLayout.LayoutParams(w, h, Gravity.CENTER)
        clip?.invalidate()
        back?.invalidate()
    }

    private fun outline(w: Float, h: Float): Path {
        val path = Path()
        when (layout.shape) {
            "circle" -> path.addOval(RectF(0f, 0f, w, h), Path.Direction.CW)
            "rounded" -> path.addRoundRect(RectF(0f, 0f, w, h), h * .18f, h * .18f, Path.Direction.CW)
            "triangle" -> {
                path.moveTo(w / 2, 0f); path.lineTo(w, h); path.lineTo(0f, h); path.close()
            }
            "hexagon" -> {
                path.moveTo(w * .25f, 0f); path.lineTo(w * .75f, 0f); path.lineTo(w, h / 2)
                path.lineTo(w * .75f, h); path.lineTo(w * .25f, h); path.lineTo(0f, h / 2); path.close()
            }
            else -> path.addRect(RectF(0f, 0f, w, h), Path.Direction.CW)
        }
        return path
    }

    /** main thread पर */
    fun release() {
        context.unregisterComponentCallbacks(rotation)
        view?.let { runCatching { windows.removeViewImmediate(it) } }
        view = null
        big?.release()
        big = null
        renderer.release()
    }
}
