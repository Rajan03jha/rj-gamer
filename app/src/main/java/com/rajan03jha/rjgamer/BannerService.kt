package com.rajan03jha.rjgamer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

/** हर ऐप के ऊपर तैरते बैनर। लॉक होने पर हिलते नहीं और touch नीचे वाले ऐप को जाता है। */
class BannerService : Service() {
    private class Banner(
        val view: FrameLayout, val content: View, val grip: View, val params: WindowManager.LayoutParams,
        val image: Long,
    ) {
        /** फ़ोटो / वीडियो की चौड़ाई ÷ ऊँचाई; लिखावट में 0 */
        var aspect = 0f
    }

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
        val content = banner.content
        val height: Int
        var boxWidth = width
        if (content is TextView) {
            content.text = prefs.text(slot)
            content.textSize = prefs.textSize(slot).toFloat()
            content.setTextColor(BannerPrefs.TEXT_COLORS[prefs.textColor(slot)])
            content.setBackgroundColor(BannerPrefs.BACKGROUNDS[prefs.background(slot)])
            content.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(screen.height() * 2 / 5, View.MeasureSpec.AT_MOST),
            )
            height = content.measuredHeight
        } else {
            val aspect = banner.aspect.takeIf { it > 0f } ?: (16f / 9f)
            height = (width / aspect).toInt().coerceIn(1, screen.height())
            boxWidth = minOf(width, (height * aspect).toInt().coerceAtLeast(1))
        }
        banner.grip.visibility = if (prefs.locked) View.GONE else View.VISIBLE

        val p = banner.params
        p.width = boxWidth
        p.height = height
        val (fx, fy) = prefs.position(slot, landscape())
        p.x = ((screen.width() - p.width).coerceAtLeast(0) * fx).toInt()
        p.y = ((screen.height() - p.height).coerceAtLeast(0) * fy).toInt()
        val base = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val flags = base or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        p.flags = if (prefs.locked) flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else flags
        // Android 12+ नीचे वाले ऐप को touch तभी देता है जब ऊपर की खिड़की की opacity 0.8 या कम हो
        p.alpha = if (prefs.locked) 0.8f else 1f

        if (view.isAttachedToWindow || view.parent != null) windows.updateViewLayout(view, p)
        else windows.addView(view, p)
    }

    private fun create(slot: Int, image: Long): Banner {
        var aspect = 0f
        var made: Banner? = null
        // पुरानी फ़ोटो भी इसी फ़ाइल में है
        val media = if (image == 0L) null else mediaView(this, prefs.imageFile(slot), prefs.video(slot)) {
            aspect = it
            val current = made
            if (current != null && current.aspect != it) {
                current.aspect = it
                main.post { if (started && banners[slot] === current) show(slot) }
            }
        }
        val content: View = media ?: TextView(this).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 3
            val pad = (8 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        val grip = cornerButton(this, "⤡")
        val view = FrameLayout(this).apply {
            addView(content, FrameLayout.LayoutParams(-1, -1))
            addView(grip, cornerParams(context, Gravity.BOTTOM or Gravity.END))
        }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
        )
        p.gravity = Gravity.TOP or Gravity.START
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        floatingTouch(
            view, grip, windows, p, { prefs.locked }, { prefs.width(slot) }, { prefs.set("width$slot", it) },
        ) { x, y -> prefs.savePosition(slot, landscape(), x, y) }
        return Banner(view, content, grip, p, image).also {
            it.aspect = aspect
            made = it
            banners[slot] = it
        }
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
