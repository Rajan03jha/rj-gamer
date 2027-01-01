package com.rajan03jha.rjgamer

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
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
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
    private var box: FrameLayout? = null
    private var column: LinearLayout? = null
    private var holder: FrameLayout? = null
    private var grip: View? = null
    private var aspect = 1f
    private var imageVersion = -1L
    private var started = false
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key?.startsWith("x") != true && key?.startsWith("y") != true) refresh()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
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

    private fun orientationKey(): String {
        val screen = windows.maximumWindowMetrics.bounds
        return if (screen.width() > screen.height()) "Land" else "Port"
    }

    private fun create(): FrameLayout {
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (8 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        val media = FrameLayout(this)
        inner.addView(label(16f), LinearLayout.LayoutParams(-1, -2))
        inner.addView(media, LinearLayout.LayoutParams(-1, 1))
        inner.addView(label(14f), LinearLayout.LayoutParams(-1, -2))
        val corner = cornerButton(this, "⤡")
        val view = FrameLayout(this).apply {
            addView(inner, FrameLayout.LayoutParams(-1, -2))
            addView(corner, cornerParams(context, Gravity.BOTTOM or Gravity.END))
        }
        val p = WindowManager.LayoutParams(
            1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, BASE_FLAGS, PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        view.layoutParams = p
        floatingTouch(
            view, corner, windows, p, { locked() }, { prefs.getInt("width", 40) },
            { prefs.edit().putInt("width", it).apply() },
        ) { x, y ->
            val key = orientationKey()
            prefs.edit().putFloat("x$key", x).putFloat("y$key", y).apply()
        }
        box = view
        column = inner
        holder = media
        grip = corner
        imageVersion = -1L
        return view
    }

    private fun label(size: Float) = TextView(this).apply {
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = size
    }

    private fun refresh() {
        if (!started) return
        val version = prefs.getLong("image", 0L)
        val view = box ?: create()
        val inner = column ?: return
        val media = holder ?: return
        val top = inner.getChildAt(0) as TextView
        val bottom = inner.getChildAt(2) as TextView
        if (version != imageVersion) {
            imageVersion = version
            media.removeAllViews()
            aspect = 1f
            if (version != 0L) {
                mediaView(this, boxImage(this), prefs.getBoolean("video", false)) {
                    if (aspect != it) {
                        aspect = it
                        main.post { refresh() }
                    }
                }?.let { media.addView(it, FrameLayout.LayoutParams(-1, -1)) }
            }
        }
        media.visibility = if (media.childCount == 0) View.GONE else View.VISIBLE
        val background = prefs.getInt("background", 0)
        val color = if (background == 0) Color.BLACK else Color.WHITE
        for ((view2, key, fallback) in listOf(Triple(top, "top", "SUPPORT • SCAN करें"), Triple(bottom, "bottom", ""))) {
            view2.text = prefs.getString(key, fallback)
            view2.setTextColor(color)
            view2.setShadowLayer(if (background == 2) 8f else 0f, 0f, 0f, Color.BLACK)
            view2.visibility = if (view2.text.isEmpty()) View.GONE else View.VISIBLE
        }
        inner.background = GradientDrawable().apply {
            cornerRadius = 24f
            setColor(listOf(Color.WHITE, 0xEE101426.toInt(), Color.TRANSPARENT)[background])
        }

        val screen = windows.maximumWindowMetrics.bounds
        val width = minOf(screen.width(), screen.height()) * prefs.getInt("width", 40) / 100
        val innerWidth = (width - inner.paddingLeft - inner.paddingRight).coerceAtLeast(1)
        val mediaHeight = (innerWidth / aspect).toInt().coerceIn(1, screen.height() * 3 / 4)
        if (media.layoutParams.height != mediaHeight) {
            media.layoutParams = LinearLayout.LayoutParams(-1, mediaHeight)
        }
        grip?.visibility = if (locked()) View.GONE else View.VISIBLE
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
        p.height = minOf(view.measuredHeight, screen.height())
        val key = if (screen.width() > screen.height()) "Land" else "Port"
        p.x = ((screen.width() - p.width).coerceAtLeast(0) * prefs.getFloat("x$key", 0.97f)).toInt()
        p.y = ((screen.height() - p.height).coerceAtLeast(0) * prefs.getFloat("y$key", 0.2f)).toInt()
        // QR साफ़ scan हो, इसलिए लॉक में भी पूरा गाढ़ा; touch आर-पार चाहिए तभी हल्का पारदर्शी
        val through = locked() && prefs.getBoolean("through", false)
        p.flags = if (through) BASE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else BASE_FLAGS
        p.alpha = if (through) 0.8f else 1f

        if (view.parent == null) windows.addView(view, p) else windows.updateViewLayout(view, p)
        getSystemService(NotificationManager::class.java).notify(5, notification())
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        main.post { refresh() }
    }

    override fun onDestroy() {
        running = false
        if (started) prefs.unregisterOnSharedPreferenceChangeListener(listener)
        started = false
        main.removeCallbacksAndMessages(null)
        box?.let { runCatching { windows.removeViewImmediate(it) } }
        box = null
        column = null
        holder = null
        super.onDestroy()
    }

    companion object {
        const val START = "start"
        const val STOP = "stop"
        const val LOCK = "lock"
        @Volatile var running = false
        private const val BASE_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
    }
}
