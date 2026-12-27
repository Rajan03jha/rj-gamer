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
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.net.Uri
import android.os.IBinder
import android.provider.Settings
import android.text.InputType
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** पेज के ऊपर उंगली से लकीर खींचकर दिखाने के लिए */
private class MarkerView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFFFF2D2D.toInt()
        strokeWidth = 5 * resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    var active = false

    fun clear() {
        path.reset()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) = canvas.drawPath(path, paint)

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!active) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> path.moveTo(e.x, e.y)
            MotionEvent.ACTION_MOVE -> path.lineTo(e.x, e.y)
        }
        invalidate()
        return true
    }
}

/** गेम के ऊपर तैरता छोटा ब्राउज़र */
class BrowserService : Service() {
    private lateinit var windows: WindowManager
    private var root: LinearLayout? = null
    private var web: WebView? = null
    private lateinit var params: WindowManager.LayoutParams
    private val store by lazy { getSharedPreferences("browser", MODE_PRIVATE) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        goForeground()
        running = true
        if (root == null) show()
        return START_NOT_STICKY
    }

    private fun goForeground() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("browser", "RJ Gamer Browser", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 71, Intent(this, BrowserService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, "browser")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("RJ Gamer ब्राउज़र चालू है")
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "✖ बंद करें", stop).build())
            .build()
        startForeground(7, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun screen() = windows.maximumWindowMetrics.bounds

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun show() {
        windows = getSystemService(WindowManager::class.java)
        val context = ContextThemeWrapper(this, android.R.style.Theme_Material)
        val window = object : LinearLayout(context) {
            override fun dispatchTouchEvent(e: MotionEvent): Boolean {
                // खिड़की छूने पर keyboard मिले, बाहर गेम छूने पर वापस गेम को
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    typing(false)
                    return true
                }
                if (e.actionMasked == MotionEvent.ACTION_DOWN) typing(true)
                return super.dispatchTouchEvent(e)
            }
        }
        window.orientation = LinearLayout.VERTICAL
        window.setBackgroundColor(0xFF141828.toInt())
        window.setPadding(dp(2), dp(2), dp(2), dp(2))

        val page = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
        }
        web = page
        val address = EditText(context).apply {
            hint = "Google पर खोजें या लिंक डालें"
            textSize = 14f
            setSingleLine()
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setSelectAllOnFocus(true)
        }
        fun keyboard() = getSystemService(InputMethodManager::class.java)
        fun go() {
            val value = address.text.toString().trim()
            if (value.isEmpty()) return
            page.loadUrl(target(value))
            keyboard().hideSoftInputFromWindow(address.windowToken, 0)
            address.clearFocus()
        }
        address.setOnEditorActionListener { _, _, _ -> go(); true }
        address.setOnClickListener { keyboard().showSoftInput(address, 0) }
        page.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                request.url.scheme != "https" && request.url.scheme != "http"

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                store.edit().putString("url", url).apply()
                if (!address.hasFocus()) address.setText(url)
            }
        }

        val bar = LinearLayout(context)
        val body = FrameLayout(context)
        val marker = MarkerView(context)
        val addressRow = LinearLayout(context)

        fun tool(label: String, click: (TextView) -> Unit) = TextView(context).apply {
            text = label
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setOnClickListener { click(this) }
            bar.addView(this, LinearLayout.LayoutParams(0, dp(36), 1f))
        }
        val handle = tool("✥") {}
        tool("◀") { if (page.canGoBack()) page.goBack() }
        tool("⟳") { page.reload() }
        tool("✏️") {
            marker.active = !marker.active
            it.setBackgroundColor(if (marker.active) 0xFFB3261E.toInt() else Color.TRANSPARENT)
        }
        tool("🧽") { marker.clear() }
        tool("—") {
            val hide = body.visibility == View.VISIBLE
            body.visibility = if (hide) View.GONE else View.VISIBLE
            addressRow.visibility = body.visibility
            params.height = if (hide) WindowManager.LayoutParams.WRAP_CONTENT else savedHeight()
            windows.updateViewLayout(window, params)
        }
        tool("⤡") {}.also { resize(it, body) }
        tool("✖") { stopSelf() }

        addressRow.addView(address, LinearLayout.LayoutParams(0, -2, 1f))
        addressRow.addView(TextView(context).apply {
            text = "🔍"
            textSize = 20f
            gravity = Gravity.CENTER
            setOnClickListener { go() }
        }, LinearLayout.LayoutParams(dp(44), -1))

        body.addView(page, FrameLayout.LayoutParams(-1, -1))
        body.addView(marker, FrameLayout.LayoutParams(-1, -1))
        window.addView(bar, LinearLayout.LayoutParams(-1, -2))
        window.addView(addressRow, LinearLayout.LayoutParams(-1, -2))
        window.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))

        val width = store.getInt("width", minOf(screen().width() * 9 / 10, dp(420)))
        params = WindowManager.LayoutParams(
            width.coerceAtMost(screen().width()), savedHeight(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, IDLE, PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = store.getInt("x", dp(12)).coerceIn(0, maxOf(0, screen().width() - width))
            y = store.getInt("y", dp(80)).coerceIn(0, screen().height() / 2)
        }
        move(handle)
        root = window
        windows.addView(window, params)
        val start = store.getString("url", "https://www.google.com").orEmpty()
        page.loadUrl(start)
    }

    private fun savedHeight() =
        store.getInt("height", screen().height() / 2).coerceIn(dp(160), maxOf(dp(160), screen().height()))

    private fun typing(on: Boolean) {
        val window = root ?: return
        val flags = if (on) ACTIVE else IDLE
        if (params.flags == flags) return
        params.flags = flags
        windows.updateViewLayout(window, params)
    }

    /** ✥ पकड़कर खिड़की कहीं भी ले जाएँ */
    @SuppressLint("ClickableViewAccessibility")
    private fun move(handle: View) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x; startY = params.y; touchX = e.rawX; touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> root?.let {
                    params.x = (startX + (e.rawX - touchX).toInt()).coerceIn(0, maxOf(0, screen().width() - it.width))
                    params.y = (startY + (e.rawY - touchY).toInt()).coerceIn(0, maxOf(0, screen().height() - it.height))
                    windows.updateViewLayout(it, params)
                }
                MotionEvent.ACTION_UP -> store.edit().putInt("x", params.x).putInt("y", params.y).apply()
            }
            true
        }
    }

    /** ⤡ पकड़कर छोटा-बड़ा करें */
    @SuppressLint("ClickableViewAccessibility")
    private fun resize(handle: View, body: View) {
        var startW = 0
        var startH = 0
        var touchX = 0f
        var touchY = 0f
        handle.setOnTouchListener { _, e ->
            if (body.visibility != View.VISIBLE) return@setOnTouchListener true
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startW = params.width; startH = params.height; touchX = e.rawX; touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> root?.let {
                    params.width = (startW + (e.rawX - touchX).toInt()).coerceIn(dp(240), maxOf(dp(240), screen().width()))
                    params.height = (startH + (e.rawY - touchY).toInt()).coerceIn(dp(160), maxOf(dp(160), screen().height()))
                    windows.updateViewLayout(it, params)
                }
                MotionEvent.ACTION_UP ->
                    store.edit().putInt("width", params.width).putInt("height", params.height).apply()
            }
            true
        }
    }

    private fun target(value: String) = when {
        value.startsWith("https://") -> value
        value.startsWith("http://") -> "https://" + value.removePrefix("http://")
        value.contains('.') && !value.contains(' ') -> "https://$value"
        else -> "https://www.google.com/search?q=" + Uri.encode(value)
    }

    override fun onDestroy() {
        running = false
        root?.let { runCatching { windows.removeViewImmediate(it) } }
        root = null
        web?.destroy()
        web = null
        super.onDestroy()
    }

    companion object {
        const val STOP = "stop"
        private const val IDLE = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        private const val ACTIVE = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        @Volatile var running = false
            private set
    }
}
