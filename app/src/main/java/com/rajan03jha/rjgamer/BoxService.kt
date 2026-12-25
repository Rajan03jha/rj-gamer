package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

fun boxStore(context: Context): SharedPreferences = context.getSharedPreferences("box", Context.MODE_PRIVATE)
fun boxImage(context: Context) = File(context.filesDir, "box.png")

/** QR / पेमेंट या कोई भी तस्वीर वाला तैरता बॉक्स */
class BoxService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var prefs: SharedPreferences
    private lateinit var windows: WindowManager
    private var box: LinearLayout? = null
    private var imageVersion = -1L
    private var started = false
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key?.startsWith("x") != true && key?.startsWith("y") != true) refresh()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = boxStore(this)
        windows = getSystemService(WindowManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("box", "RJ Gamer QR Box", NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(5, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        if (!started) {
            started = true
            running = true
            prefs.registerOnSharedPreferenceChangeListener(listener)
        }
        if (intent.action == LOCK) prefs.edit().putBoolean("locked", !locked()).apply()
        refresh()
        return START_NOT_STICKY
    }

    private fun locked() = prefs.getBoolean("locked", false)

    private fun action(label: String, name: String, code: Int): Notification.Action {
        val intent = PendingIntent.getService(
            this, code, Intent(this, BoxService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Action.Builder(null, label, intent).build()
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this, 40, Intent(this, BoxActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "box")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("RJ Gamer बॉक्स चालू है")
            .setContentText(if (locked()) "🔒 लॉक: बॉक्स अपनी जगह पर" else "🔓 उँगली से खिसकाएँ, फिर लॉक करें")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(action(if (locked()) "🔓 खोलें" else "🔒 लॉक करें", LOCK, 41))
            .addAction(action("✖ बंद करें", STOP, 42))
            .build()
    }

    private fun label(size: Float) = TextView(this).apply {
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = size
    }

    /** कोना खींचकर QR / फ़ोटो का साइज़; लॉक होने पर छुपा रहता है */
    @SuppressLint("ClickableViewAccessibility")
    private fun resizeHandle() = TextView(this).apply {
        text = "◢"
        textSize = 20f
        setTextColor(0xFFFF7A18.toInt())
        setPadding(24, 8, 0, 0)
        var startX = 0f
        var start = 0
        setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = e.rawX
                    start = prefs.getInt("width", 40)
                }
                MotionEvent.ACTION_MOVE -> {
                    val screen = windows.maximumWindowMetrics.bounds
                    val short = minOf(screen.width(), screen.height())
                    val width = (start + (e.rawX - startX) * 100 / short).toInt().coerceIn(20, 100)
                    if (width != prefs.getInt("width", 40)) prefs.edit().putInt("width", width).apply()
                }
            }
            true
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun refresh() {
        if (!started) return
        val version = prefs.getLong("image", 0L)
        val view = box ?: LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (8 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            addView(label(16f), LinearLayout.LayoutParams(-1, -2))
            addView(ImageView(context).apply { adjustViewBounds = true }, LinearLayout.LayoutParams(-1, -2))
            addView(label(14f), LinearLayout.LayoutParams(-1, -2))
            addView(resizeHandle(), LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.END })
            box = this
            imageVersion = -1L
        }
        val top = view.getChildAt(0) as TextView
        val image = view.getChildAt(1) as ImageView
        val bottom = view.getChildAt(2) as TextView
        if (version != imageVersion) {
            imageVersion = version
            image.setImageBitmap(if (version == 0L) null else BitmapFactory.decodeFile(boxImage(this).path))
        }
        image.visibility = if (version == 0L) View.GONE else View.VISIBLE
        view.getChildAt(3).visibility = if (locked()) View.GONE else View.VISIBLE
        val background = prefs.getInt("background", 0)
        val color = if (background == 0) Color.BLACK else Color.WHITE
        for ((view2, key, fallback) in listOf(Triple(top, "top", "SUPPORT • SCAN करें"), Triple(bottom, "bottom", ""))) {
            view2.text = prefs.getString(key, fallback)
            view2.setTextColor(color)
            view2.setShadowLayer(if (background == 2) 8f else 0f, 0f, 0f, Color.BLACK)
            view2.visibility = if (view2.text.isEmpty()) View.GONE else View.VISIBLE
        }
        view.background = GradientDrawable().apply {
            cornerRadius = 24f
            setColor(listOf(Color.WHITE, 0xEE101426.toInt(), Color.TRANSPARENT)[background])
        }

        val screen = windows.maximumWindowMetrics.bounds
        val width = minOf(screen.width(), screen.height()) * prefs.getInt("width", 40) / 100
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(screen.height(), View.MeasureSpec.AT_MOST),
        )
        val p = view.layoutParams as? WindowManager.LayoutParams ?: WindowManager.LayoutParams(
            width, width, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, BASE_FLAGS, PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        p.width = width
        p.height = view.measuredHeight
        val key = if (screen.width() > screen.height()) "Land" else "Port"
        p.x = ((screen.width() - p.width).coerceAtLeast(0) * prefs.getFloat("x$key", 0.97f)).toInt()
        p.y = ((screen.height() - p.height).coerceAtLeast(0) * prefs.getFloat("y$key", 0.2f)).toInt()
        // QR साफ़ scan हो, इसलिए लॉक में भी पूरा गाढ़ा; touch आर-पार चाहिए तभी हल्का पारदर्शी
        val through = locked() && prefs.getBoolean("through", false)
        p.flags = if (through) BASE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else BASE_FLAGS
        p.alpha = if (through) 0.8f else 1f

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var dragging = false
        view.setOnTouchListener { v, e ->
            val maxX = (windows.maximumWindowMetrics.bounds.width() - p.width).coerceAtLeast(0)
            val maxY = (windows.maximumWindowMetrics.bounds.height() - p.height).coerceAtLeast(0)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragging = !locked()
                    startX = p.x; startY = p.y; touchX = e.rawX; touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> if (dragging) {
                    p.x = (startX + (e.rawX - touchX).toInt()).coerceIn(0, maxX)
                    p.y = (startY + (e.rawY - touchY).toInt()).coerceIn(0, maxY)
                    windows.updateViewLayout(v, p)
                }
                MotionEvent.ACTION_UP -> if (dragging) prefs.edit()
                    .putFloat("x$key", if (maxX == 0) 0f else p.x.toFloat() / maxX)
                    .putFloat("y$key", if (maxY == 0) 0f else p.y.toFloat() / maxY)
                    .apply()
            }
            true
        }
        if (view.parent == null) windows.addView(view, p) else windows.updateViewLayout(view, p)
        getSystemService(NotificationManager::class.java).notify(5, notification())
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        main.post { refresh() }
    }

    override fun onDestroy() {
        if (started) prefs.unregisterOnSharedPreferenceChangeListener(listener)
        started = false
        running = false
        main.removeCallbacksAndMessages(null)
        box?.let { runCatching { windows.removeViewImmediate(it) } }
        box = null
        super.onDestroy()
    }

    companion object {
        const val START = "start"
        const val STOP = "stop"
        const val LOCK = "lock"
        @Volatile var running = false
            private set
        private const val BASE_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
    }
}
