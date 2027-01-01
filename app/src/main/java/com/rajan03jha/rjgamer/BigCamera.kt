package com.rajan03jha.rjgamer

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.SurfaceTexture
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

const val BIG_BACK_FILE = "big_back.png"
const val BIG_LOGO_FILE = "big_logo.png"

/** चेहरा / पूरा शरीर दिखाने वाला बड़ा कैमरा: साइज़ मनचाहा, पूरी स्क्रीन तक */
class BigCamera(private val context: Context, egl: EglBase.Context) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val prefs = Prefs(context)
    private val renderer = EglRenderer("rj-big")
    private var root: FrameLayout? = null
    private var shaped: Shaped? = null
    private var back: ImageView? = null
    private var texture: TextureView? = null
    private var logo: ImageView? = null
    private var grip: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var loadedBack = -1L
    private var loadedLogo = -1L
    private var shape = "rectangle"
    private var mirror = true
    /** कैमरे की तस्वीर की चौड़ाई ÷ ऊँचाई */
    @Volatile private var frameAspect = 0f

    init {
        renderer.init(egl, EglBase.CONFIG_PLAIN, GlRectDrawer())
    }

    /** camera thread से */
    fun onFrame(frame: VideoFrame) {
        val aspect = frame.rotatedWidth.toFloat() / maxOf(1, frame.rotatedHeight)
        if (aspect != frameAspect) {
            frameAspect = aspect
            root?.post { apply() }
        }
        renderer.onFrame(frame)
    }

    private fun screen() = windows.maximumWindowMetrics.bounds
    private fun landscape() = screen().width() > screen().height()

    /** main thread पर */
    fun show(mirrored: Boolean) {
        mirror = mirrored
        if (root == null) create()
        apply()
    }

    private fun create() {
        val view = FrameLayout(context)
        val inside = Shaped()
        val behind = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        val video = TextureView(context)
        video.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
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
        inside.addView(behind, FrameLayout.LayoutParams(-1, -1))
        inside.addView(video, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        val mark = ImageView(context).apply { adjustViewBounds = true }
        val corner = cornerButton(context, "⤡")
        val full = cornerButton(context, "⛶")
        val close = cornerButton(context, "✖")
        view.addView(inside, FrameLayout.LayoutParams(-1, -1))
        view.addView(mark, FrameLayout.LayoutParams(1, -2))
        view.addView(close, cornerParams(context, Gravity.TOP or Gravity.END))
        view.addView(full, cornerParams(context, Gravity.BOTTOM or Gravity.START))
        view.addView(corner, cornerParams(context, Gravity.BOTTOM or Gravity.END))
        full.setOnClickListener {
            val land = landscape()
            val (w, h) = prefs.bigSize(land)
            if (w >= 0.99f && h >= 0.99f) prefs.resetBigSize(land) else prefs.saveBigSize(land, 1f, 1f)
        }
        close.setOnClickListener { prefs.big = false }

        val p = WindowManager.LayoutParams(
            1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        root = view
        shaped = inside
        back = behind
        texture = video
        logo = mark
        grip = corner
        params = p
        loadedBack = -1L
        loadedLogo = -1L
        touch(view, corner, p)
        place(p)
        windows.addView(view, p)
    }

    private fun place(p: WindowManager.LayoutParams) {
        val screen = screen()
        val (w, h) = prefs.bigSize(landscape())
        p.width = (screen.width() * w).toInt()
        p.height = (screen.height() * h).toInt()
        val (x, y) = prefs.bigPosition(landscape())
        p.x = ((screen.width() - p.width).coerceAtLeast(0) * x).toInt()
        p.y = ((screen.height() - p.height).coerceAtLeast(0) * y).toInt()
    }

    private fun apply() {
        val view = root ?: return
        val p = params ?: return
        val inside = shaped ?: return
        val video = texture ?: return
        place(p)
        shape = prefs.bigShape

        if (prefs.bigBack != loadedBack) {
            loadedBack = prefs.bigBack
            back?.setImageBitmap(picture(BIG_BACK_FILE, loadedBack))
        }
        if (prefs.bigLogo != loadedLogo) {
            loadedLogo = prefs.bigLogo
            logo?.setImageBitmap(picture(BIG_LOGO_FILE, loadedLogo))
        }
        logo?.let {
            val corner = prefs.bigLogoCorner
            val vertical = if (corner < 2) Gravity.TOP else Gravity.BOTTOM
            val side = if (corner % 2 == 0) Gravity.START else Gravity.END
            val width = minOf(p.width, p.height) * prefs.bigLogoSize / 100
            it.layoutParams = FrameLayout.LayoutParams(width, -2, vertical or side).apply {
                val gap = (10 * context.resources.displayMetrics.density).toInt()
                // कोने के बटनों से थोड़ा हटकर
                setMargins(gap, gap * 4, gap, gap * 4)
            }
            it.visibility = if (loadedLogo == 0L) View.GONE else View.VISIBLE
        }

        // "पूरा दिखाओ" = कैमरा कटे नहीं, बची जगह में बैकग्राउंड; वरना डिब्बा भर दो
        var width = p.width
        var height = p.height
        val camera = frameAspect
        if (prefs.bigFit && camera > 0f) {
            if (p.width.toFloat() / p.height > camera) width = (p.height * camera).toInt()
            else height = (p.width / camera).toInt()
        }
        video.layoutParams = FrameLayout.LayoutParams(width, height, Gravity.CENTER)
        renderer.setMirror(mirror)
        renderer.setLayoutAspectRatio(width.toFloat() / maxOf(1, height))
        grip?.visibility = if (prefs.cameraLocked) View.GONE else View.VISIBLE
        inside.invalidate()
        windows.updateViewLayout(view, p)
    }

    private fun picture(name: String, version: Long) =
        if (version == 0L) null else BitmapFactory.decodeFile(File(context.filesDir, name).path)

    /** खिसकाना, और ⤡ से चौड़ाई-ऊँचाई अलग-अलग */
    private fun touch(view: View, corner: View, p: WindowManager.LayoutParams) {
        var startX = 0
        var startY = 0
        var startW = 0
        var startH = 0
        var touchX = 0f
        var touchY = 0f
        fun start(e: MotionEvent) {
            startX = p.x; startY = p.y; startW = p.width; startH = p.height
            touchX = e.rawX; touchY = e.rawY
        }
        view.setOnTouchListener { _, e ->
            if (prefs.cameraLocked) return@setOnTouchListener true
            val maxX = (screen().width() - p.width).coerceAtLeast(0)
            val maxY = (screen().height() - p.height).coerceAtLeast(0)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> start(e)
                MotionEvent.ACTION_MOVE -> {
                    p.x = (startX + (e.rawX - touchX).toInt()).coerceIn(0, maxX)
                    p.y = (startY + (e.rawY - touchY).toInt()).coerceIn(0, maxY)
                    windows.updateViewLayout(view, p)
                }
                MotionEvent.ACTION_UP -> prefs.saveBigPosition(
                    landscape(),
                    if (maxX == 0) 0.5f else p.x.toFloat() / maxX,
                    if (maxY == 0) 0.5f else p.y.toFloat() / maxY,
                )
            }
            true
        }
        corner.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> start(e)
                MotionEvent.ACTION_MOVE -> {
                    val w = (startW + (e.rawX - touchX)) / screen().width()
                    val h = (startH + (e.rawY - touchY)) / screen().height()
                    prefs.saveBigSize(landscape(), w.coerceIn(0.25f, 1f), h.coerceIn(0.2f, 1f))
                    apply()
                }
            }
            true
        }
    }

    private inner class Shaped : FrameLayout(context) {
        override fun dispatchDraw(canvas: Canvas) {
            canvas.clipPath(outline(width.toFloat(), height.toFloat()))
            canvas.drawColor(Color.BLACK)
            super.dispatchDraw(canvas)
        }
    }

    private fun outline(w: Float, h: Float): Path {
        val path = Path()
        val all = RectF(0f, 0f, w, h)
        when (shape) {
            "circle" -> path.addOval(all, Path.Direction.CW)
            "rounded" -> path.addRoundRect(all, minOf(w, h) * .12f, minOf(w, h) * .12f, Path.Direction.CW)
            "triangle" -> {
                path.moveTo(w / 2, 0f); path.lineTo(w, h); path.lineTo(0f, h); path.close()
            }
            "hexagon" -> {
                path.moveTo(w * .25f, 0f); path.lineTo(w * .75f, 0f); path.lineTo(w, h / 2)
                path.lineTo(w * .75f, h); path.lineTo(w * .25f, h); path.lineTo(0f, h / 2); path.close()
            }
            else -> path.addRect(all, Path.Direction.CW)
        }
        return path
    }

    /** main thread पर */
    fun release() {
        root?.let { runCatching { windows.removeViewImmediate(it) } }
        root = null
        renderer.release()
    }
}
