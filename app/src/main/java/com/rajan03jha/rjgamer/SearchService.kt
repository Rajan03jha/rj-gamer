package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.IBinder
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

private const val HOME = "https://www.google.com/"

/**
 * तैरती Google सर्च खिड़की और उसे दिखाने / छुपाने वाली गोल बॉल।
 * छुपाने पर पेज बंद नहीं होता, इसलिए पहले से सर्च करके रख सकते हैं।
 */
class SearchService : Service() {
    private lateinit var windows: WindowManager
    private var panel: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var web: WebView? = null
    private var query: EditText? = null
    private var ball: TextView? = null
    private var ballParams: WindowManager.LayoutParams? = null
    private var lockButton: Button? = null
    private var grip: TextView? = null
    private var shown = true
    // जगह, साइज़, लॉक और ज़ूम याद रहते हैं
    private val store by lazy { getSharedPreferences("search", MODE_PRIVATE) }

    private fun locked() = store.getBoolean("locked", false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windows = getSystemService(WindowManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val first = panel == null
        if (!first && intent.action == TOGGLE) shown = !shown
        if (intent.action == LOCK) store.edit().putBoolean("locked", !locked()).apply()
        goForeground()
        if (first) {
            createPanel()
            createBall()
        }
        apply()
        return START_NOT_STICKY
    }

    private fun goForeground() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("search", "RJ Gamer Search", NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(6, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    private fun action(label: String, name: String, code: Int): Notification.Action {
        val intent = PendingIntent.getService(
            this, code, Intent(this, SearchService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Action.Builder(null, label, intent).build()
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this, 50, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "search")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("RJ Gamer सर्च चालू है")
            .setContentText(if (shown) "सर्च खिड़की दिख रही है" else "सर्च खिड़की छुपी है")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(action(if (shown) "🙈 छुपाओ" else "👁 दिखाओ", TOGGLE, 51))
            .addAction(action(if (locked()) "🔓 खोलें" else "🔒 लॉक करें", LOCK, 53))
            .addAction(action("✖ बंद करें", STOP, 52))
            .build()
    }

    private fun screen() = windows.maximumWindowMetrics.bounds

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun params(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, IDLE_FLAGS, PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun createPanel() {
        val themed = ContextThemeWrapper(this, android.R.style.Theme_Material_Light)

        val view = WebView(themed).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            // दो उँगलियों से पेज बड़ा / छोटा
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.textZoom = store.getInt("zoom", 100)
            // सिर्फ़ https पेज; कोई दूसरा ऐप अपने-आप न खुले
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                    request.url.scheme != "https"
            }
            // पेज के अंदर लिखना हो तो खिड़की को focus चाहिए
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_DOWN) focusable(true)
                false
            }
            setOnLongClickListener { true } // overlay में text चुनने का menu नहीं खुल पाता
            loadUrl(HOME)
        }
        web = view

        val input = EditText(themed).apply {
            hint = "यहाँ सर्च लिखें"
            setSingleLine()
            textSize = 14f
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setOnEditorActionListener { _, id, event ->
                val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
                if (id == EditorInfo.IME_ACTION_SEARCH || enter) search()
                id == EditorInfo.IME_ACTION_SEARCH || enter
            }
            setOnClickListener { keyboard(this) }
            // पहले खिड़की को focus मिले, तभी keyboard खुलेगा
            setOnTouchListener { v, e ->
                if (e.actionMasked == MotionEvent.ACTION_DOWN) focusable(true)
                if (e.actionMasked == MotionEvent.ACTION_UP) v.post { keyboard(v) }
                false
            }
        }
        query = input

        fun small(label: String, click: () -> Unit) = Button(themed).apply {
            text = label
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            setPadding(0, 0, 0, 0)
            setOnClickListener { click() }
        }
        fun row(vararg views: Pair<View, Float>) = LinearLayout(themed).apply {
            for ((v, weight) in views) {
                addView(v, LinearLayout.LayoutParams(if (weight > 0) 0 else dp(44), dp(40), weight))
            }
        }
        fun zoom(step: Int) {
            val value = (view.settings.textZoom + step).coerceIn(50, 250)
            view.settings.textZoom = value
            store.edit().putInt("zoom", value).apply()
        }

        // ऊपर की पट्टी पकड़कर खिड़की खिसकती है
        val title = TextView(themed).apply {
            text = "✥ पकड़कर खिसकाएँ"
            gravity = Gravity.CENTER_VERTICAL
            textSize = 13f
            setTextColor(Color.DKGRAY)
        }
        drag(title, resize = false)
        val lock = small("🔓") {
            store.edit().putBoolean("locked", !locked()).apply()
            apply()
        }
        lockButton = lock
        // कोना खींचकर हाथ से बड़ा / छोटा
        val corner = TextView(themed).apply {
            text = "◢"
            gravity = Gravity.CENTER
            textSize = 22f
            setTextColor(0xFFFF7A18.toInt())
        }
        drag(corner, resize = true)
        grip = corner

        val box = object : LinearLayout(themed) {
            // खिड़की के बाहर छूते ही focus वापस गेम को
            override fun dispatchTouchEvent(e: MotionEvent): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) focusable(false)
                return super.dispatchTouchEvent(e)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(2), 0xFFFF7A18.toInt())
            }
            addView(row(title to 1f, lock to 0f, small("🙈") { shown = false; apply() } to 0f, small("✖") { stopSelf() } to 0f))
            addView(row(input to 1f, small("🔍") { search() } to 0f))
            addView(view, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(
                row(
                    small("◀") { if (view.canGoBack()) view.goBack() } to 1f,
                    small("🏠") { input.setText(""); view.loadUrl(HOME) } to 1f,
                    small("A−") { zoom(-15) } to 1f,
                    small("A+") { zoom(15) } to 1f,
                    corner to 0f,
                )
            )
        }
        panel = box
        panelParams = params(1, 1)
    }

    private fun createBall() {
        val view = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 20f
            text = "🔍"
        }
        val p = params(dp(52), dp(52))
        p.x = screen().width() - p.width
        p.y = (screen().height() * 0.6f).toInt()

        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = p.x; startY = p.y; touchX = e.rawX; touchY = e.rawY; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - touchX) > slop || abs(e.rawY - touchY) > slop) moved = true
                    if (moved) {
                        p.x = (startX + (e.rawX - touchX).toInt()).coerceIn(0, screen().width() - p.width)
                        p.y = (startY + (e.rawY - touchY).toInt()).coerceIn(0, screen().height() - p.height)
                        windows.updateViewLayout(v, p)
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) {
                    shown = !shown
                    apply()
                }
            }
            true
        }
        ball = view
        ballParams = p
    }

    private fun side() = if (screen().width() > screen().height()) "Land" else "Port"

    /** सेव की हुई जगह और साइज़; सीधे और आड़े फ़ोन की अलग */
    private fun place(p: WindowManager.LayoutParams) {
        val screen = screen()
        val key = side()
        val landscape = key == "Land"
        val w = (screen.width() * store.getFloat("w$key", if (landscape) 0.5f else 0.9f)).toInt()
        val h = (screen.height() * store.getFloat("h$key", if (landscape) 0.8f else 0.5f)).toInt()
        p.width = w.coerceIn(minOf(dp(240), screen.width()), screen.width())
        p.height = h.coerceIn(minOf(dp(200), screen.height()), screen.height())
        p.x = ((screen.width() - p.width) * store.getFloat("x$key", 0.5f)).toInt()
        p.y = ((screen.height() - p.height) * store.getFloat("y$key", 0.08f)).toInt()
    }

    /** resize = false: खिसकाना, true: कोने से बड़ा / छोटा। लॉक में कुछ नहीं हिलता */
    @SuppressLint("ClickableViewAccessibility")
    private fun drag(handle: View, resize: Boolean) {
        var startX = 0
        var startY = 0
        var startW = 0
        var startH = 0
        var touchX = 0f
        var touchY = 0f
        handle.setOnTouchListener { _, e ->
            val box = panel
            val p = panelParams
            if (box == null || p == null || locked()) return@setOnTouchListener true
            val screen = screen()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = p.x; startY = p.y; startW = p.width; startH = p.height
                    touchX = e.rawX; touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - touchX).toInt()
                    val dy = (e.rawY - touchY).toInt()
                    if (resize) {
                        val maxW = (screen.width() - p.x).coerceAtLeast(1)
                        val maxH = (screen.height() - p.y).coerceAtLeast(1)
                        p.width = (startW + dx).coerceIn(minOf(dp(240), maxW), maxW)
                        p.height = (startH + dy).coerceIn(minOf(dp(200), maxH), maxH)
                    } else {
                        p.x = (startX + dx).coerceIn(0, (screen.width() - p.width).coerceAtLeast(0))
                        p.y = (startY + dy).coerceIn(0, (screen.height() - p.height).coerceAtLeast(0))
                    }
                    windows.updateViewLayout(box, p)
                }
                MotionEvent.ACTION_UP -> {
                    val key = side()
                    val freeX = screen.width() - p.width
                    val freeY = screen.height() - p.height
                    store.edit()
                        .putFloat("w$key", p.width.toFloat() / screen.width())
                        .putFloat("h$key", p.height.toFloat() / screen.height())
                        .putFloat("x$key", if (freeX <= 0) 0f else (p.x.toFloat() / freeX).coerceIn(0f, 1f))
                        .putFloat("y$key", if (freeY <= 0) 0f else (p.y.toFloat() / freeY).coerceIn(0f, 1f))
                        .apply()
                }
            }
            true
        }
    }

    /** जगह, साइज़, लॉक, दिखाना / छुपाना और बॉल का रंग */
    private fun apply() {
        val box = panel ?: return
        val p = panelParams ?: return
        val screen = screen()
        place(p)
        lockButton?.text = if (locked()) "🔒" else "🔓"
        grip?.visibility = if (locked()) View.INVISIBLE else View.VISIBLE
        visible = shown
        if (!shown) focusable(false)
        box.visibility = if (shown) View.VISIBLE else View.GONE
        if (box.parent == null) windows.addView(box, p) else windows.updateViewLayout(box, p)

        val round = ball ?: return
        val rp = ballParams ?: return
        rp.x = rp.x.coerceIn(0, screen.width() - rp.width)
        rp.y = rp.y.coerceIn(0, screen.height() - rp.height)
        round.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (shown) 0xEE1F9D55.toInt() else 0xCC333A55.toInt())
        }
        // बॉल खिड़की के ऊपर रहे, इसलिए खिड़की के बाद जोड़ी जाती है
        if (round.parent == null) windows.addView(round, rp) else windows.updateViewLayout(round, rp)
        getSystemService(NotificationManager::class.java).notify(6, notification())
    }

    /** लिखते समय ही खिड़की focus लेती है, बाक़ी समय गेम के पास रहता है */
    private fun focusable(on: Boolean) {
        val box = panel ?: return
        val p = panelParams ?: return
        val flags = if (on) TYPING_FLAGS else IDLE_FLAGS
        if (p.flags == flags) return
        if (!on) {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(box.windowToken, 0)
            query?.clearFocus()
        }
        p.flags = flags
        if (box.parent != null) windows.updateViewLayout(box, p)
    }

    private fun keyboard(view: View) {
        focusable(true)
        view.requestFocus()
        getSystemService(Context.INPUT_METHOD_SERVICE).let { it as InputMethodManager }.showSoftInput(view, 0)
    }

    private fun search() {
        val words = query?.text?.toString()?.trim().orEmpty()
        if (words.isEmpty()) return
        web?.loadUrl("${HOME}search?safe=active&q=${Uri.encode(words)}")
        focusable(false)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        panel?.post { apply() }
    }

    override fun onDestroy() {
        visible = false
        ball?.let { runCatching { windows.removeViewImmediate(it) } }
        panel?.let { runCatching { windows.removeViewImmediate(it) } }
        web?.destroy()
        ball = null
        panel = null
        web = null
        super.onDestroy()
    }

    companion object {
        const val START = "start"
        const val STOP = "stop"
        const val TOGGLE = "toggle"
        const val LOCK = "lock"
        /** menu में ✅ / ⬜ के लिए */
        @Volatile var visible = false
            private set
        private const val IDLE_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        private const val TYPING_FLAGS = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
    }
}
