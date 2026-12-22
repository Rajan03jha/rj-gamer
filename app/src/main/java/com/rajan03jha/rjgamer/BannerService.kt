package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView

/** हर ऐप के ऊपर तैरते बैनर। लॉक होने पर हिलते नहीं और touch नीचे वाले ऐप को जाता है। */
class BannerService : Service() {
    private class Banner(val view: View, val params: WindowManager.LayoutParams, val image: Long)

    private val main = Handler(Looper.getMainLooper())
    private val banners = arrayOfNulls<Banner>(2)
    private lateinit var prefs: BannerPrefs
    private lateinit var windows: WindowManager
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh() }
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = BannerPrefs(this)
        windows = getSystemService(WindowManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        goForeground()
        if (!started) {
            started = true
            running = true
            prefs.store.registerOnSharedPreferenceChangeListener(listener)
        }
        if (intent.action == TOGGLE_LOCK) prefs.locked = !prefs.locked
        refresh()
        return START_NOT_STICKY
    }

    private fun goForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("banner", "RJ Gamer Banner", NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(3, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    private fun action(label: String, name: String, code: Int): Notification.Action {
        val intent = PendingIntent.getService(
            this, code, Intent(this, BannerService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Action.Builder(null, label, intent).build()
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this, 20, Intent(this, BannerActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "banner")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("RJ Gamer बैनर चालू है")
            .setContentText(if (prefs.locked) "🔒 लॉक: बैनर अपनी जगह पर पक्का है" else "🔓 खुला: उँगली से खिसकाएँ, फिर लॉक करें")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(action(if (prefs.locked) "🔓 खोलें" else "🔒 लॉक करें", TOGGLE_LOCK, 21))
            .addAction(action("✖ बंद करें", STOP, 22))
            .build()
    }

    private fun landscape() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private fun refresh() {
        for (slot in 0..1) show(slot)
        getSystemService(NotificationManager::class.java).notify(3, notification())
    }

    private fun show(slot: Int) {
        if (!prefs.on(slot)) return remove(slot)
        val image = if (prefs.mode(slot) == 1) prefs.image(slot) else 0L
        // फ़ोटो बदली तो नया view बनाएँ
        if (banners[slot]?.image != image) remove(slot)
        val banner = banners[slot] ?: create(slot, image)
        val screen = windows.maximumWindowMetrics.bounds
        val width = minOf(screen.width(), screen.height()) * prefs.width(slot) / 100

        val view = banner.view
        if (view is TextView) {
            view.text = prefs.text(slot)
            view.textSize = prefs.textSize(slot).toFloat()
            view.setTextColor(BannerPrefs.TEXT_COLORS[prefs.textColor(slot)])
            view.setBackgroundColor(BannerPrefs.BACKGROUNDS[prefs.background(slot)])
        }
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(screen.height() * 2 / 5, View.MeasureSpec.AT_MOST),
        )

        val p = banner.params
        p.width = width
        p.height = view.measuredHeight
        val (fx, fy) = prefs.position(slot, landscape())
        p.x = ((screen.width() - p.width).coerceAtLeast(0) * fx).toInt()
        p.y = ((screen.height() - p.height).coerceAtLeast(0) * fy).toInt()
        val base = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        p.flags = if (prefs.locked) base or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else base
        // Android 12+ नीचे वाले ऐप को touch तभी देता है जब ऊपर की खिड़की की opacity 0.8 या कम हो
        p.alpha = if (prefs.locked) 0.8f else 1f

        if (view.isAttachedToWindow || view.parent != null) windows.updateViewLayout(view, p)
        else windows.addView(view, p)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun create(slot: Int, image: Long): Banner {
        val bitmap = if (image == 0L) null else BitmapFactory.decodeFile(prefs.imageFile(slot).path)
        val view: View = if (bitmap != null) {
            ImageView(this).apply {
                setImageBitmap(bitmap)
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
        } else {
            TextView(this).apply {
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 3
                val pad = (8 * resources.displayMetrics.density).toInt()
                setPadding(pad, pad, pad, pad)
            }
        }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
        )
        p.gravity = Gravity.TOP or Gravity.START
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        view.setOnTouchListener { v, e ->
            if (!prefs.locked) {
                val screen = windows.maximumWindowMetrics.bounds
                val maxX = (screen.width() - p.width).coerceAtLeast(0)
                val maxY = (screen.height() - p.height).coerceAtLeast(0)
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = p.x; startY = p.y; touchX = e.rawX; touchY = e.rawY
                    }
                    MotionEvent.ACTION_MOVE -> {
                        p.x = (startX + (e.rawX - touchX).toInt()).coerceIn(0, maxX)
                        p.y = (startY + (e.rawY - touchY).toInt()).coerceIn(0, maxY)
                        windows.updateViewLayout(v, p)
                    }
                    MotionEvent.ACTION_UP -> prefs.savePosition(
                        slot, landscape(),
                        if (maxX == 0) 0.5f else p.x.toFloat() / maxX,
                        if (maxY == 0) 0f else p.y.toFloat() / maxY,
                    )
                }
            }
            true
        }
        return Banner(view, p, image).also { banners[slot] = it }
    }

    private fun remove(slot: Int) {
        banners[slot]?.let { runCatching { windows.removeViewImmediate(it.view) } }
        banners[slot] = null
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (started) main.post { if (started) refresh() }
    }

    override fun onDestroy() {
        if (started) prefs.store.unregisterOnSharedPreferenceChangeListener(listener)
        started = false
        running = false
        main.removeCallbacksAndMessages(null)
        remove(0)
        remove(1)
        super.onDestroy()
    }

    companion object {
        const val START = "start"
        const val STOP = "stop"
        const val TOGGLE_LOCK = "lock"

        @Volatile
        var running = false
            private set
    }
}
